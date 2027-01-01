// The video engine's native side (see build.sh): FFmpeg reads the files Media3 has no reader for, decodes what the phone
// has no decoder for, and OpenGL puts the picture on the screen. Called only from com.aurix.studio.ui.video.engine.
#define _GNU_SOURCE
#include <errno.h>
#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

#include <libavcodec/avcodec.h>
#include <libavcodec/bsf.h>
#include <libavformat/avformat.h>
#include <libavutil/channel_layout.h>
#include <libavutil/opt.h>
#include <libavutil/pixdesc.h>
#include <libswresample/swresample.h>
#include <libswscale/swscale.h>

#define FN(type, name) JNIEXPORT type JNICALL Java_com_aurix_studio_ui_video_engine_NativeVideo_##name
#define P(x) ((jlong) (intptr_t) (x))

static const AVRational US = {1, 1000000};

// ---------------------------------------------------------------- Reading a file

typedef struct {
    AVFormatContext *format;
    AVIOContext *io;
    int fd;
    AVPacket *packet;     // the one being handed over
    int waiting;          // it didn't fit, and is given again
    AVBSFContext **filter; // by stream, where its packets need putting into the form Android's decoders take
    int64_t start;        // what the file's clock begins at (us)
} Reader;

static int io_read(void *o, uint8_t *buf, int size) {
    ssize_t n;
    do n = read(((Reader *) o)->fd, buf, size); while (n < 0 && errno == EINTR);
    return n == 0 ? AVERROR_EOF : n < 0 ? AVERROR(errno) : (int) n;
}

static int64_t io_seek(void *o, int64_t at, int whence) {
    int fd = ((Reader *) o)->fd;
    if (whence & AVSEEK_SIZE) {
        off64_t here = lseek64(fd, 0, SEEK_CUR), end = lseek64(fd, 0, SEEK_END);
        lseek64(fd, here, SEEK_SET);
        return end;
    }
    off64_t r = lseek64(fd, at, whence & ~AVSEEK_FORCE);
    return r < 0 ? AVERROR(errno) : r;
}

static void reader_free(Reader *r) {
    if (!r) return;
    if (r->filter) { for (unsigned i = 0; i < r->format->nb_streams; i++) av_bsf_free(&r->filter[i]); av_free(r->filter); }
    avformat_close_input(&r->format);
    if (r->io) { av_freep(&r->io->buffer); avio_context_free(&r->io); }
    av_packet_free(&r->packet);
    if (r->fd >= 0) close(r->fd);
    av_free(r);
}

/** What a stream's decoder needs to know: the filter's word for it where there's one. */
static AVCodecParameters *params_of(Reader *r, int i) { return r->filter[i] ? r->filter[i]->par_out : r->format->streams[i]->codecpar; }

FN(jlong, openReader)(JNIEnv *env, jclass c, jint fd, jstring name) {
    Reader *r = av_mallocz(sizeof(Reader));
    if (!r) return 0;
    r->fd = dup(fd);
    uint8_t *buffer = av_malloc(1 << 16);
    r->io = avio_alloc_context(buffer, 1 << 16, 0, r, io_read, NULL, io_seek);
    r->packet = av_packet_alloc();
    r->format = avformat_alloc_context();
    if (r->fd < 0 || !r->io || !r->packet || !r->format) { reader_free(r); return 0; }
    lseek64(r->fd, 0, SEEK_SET);
    r->format->pb = r->io;
    r->format->flags |= AVFMT_FLAG_GENPTS | AVFMT_FLAG_CUSTOM_IO;
    const char *n = (*env)->GetStringUTFChars(env, name, NULL);
    int e = avformat_open_input(&r->format, n, NULL, NULL); // the name only helps the guess: nothing is opened by it
    (*env)->ReleaseStringUTFChars(env, name, n);
    if (e < 0) { r->format = NULL; reader_free(r); return 0; }
    avformat_find_stream_info(r->format, NULL);
    r->start = r->format->start_time == AV_NOPTS_VALUE ? 0 : r->format->start_time;
    r->filter = av_calloc(r->format->nb_streams + 1, sizeof(AVBSFContext *));
    for (unsigned i = 0; i < r->format->nb_streams; i++) {
        AVStream *s = r->format->streams[i];
        const char *f = s->codecpar->codec_id == AV_CODEC_ID_H264 ? "h264_mp4toannexb" : s->codecpar->codec_id == AV_CODEC_ID_HEVC ? "hevc_mp4toannexb"
            // Old AVI files hold two pictures in one packet and an empty one after it.
            : s->codecpar->codec_id == AV_CODEC_ID_MPEG4 && !strcmp(r->format->iformat->name, "avi") ? "mpeg4_unpack_bframes" : NULL;
        if (!f || av_bsf_alloc(av_bsf_get_by_name(f), &r->filter[i]) < 0) continue;
        avcodec_parameters_copy(r->filter[i]->par_in, s->codecpar);
        r->filter[i]->time_base_in = s->time_base;
        if (av_bsf_init(r->filter[i]) < 0) av_bsf_free(&r->filter[i]);
    }
    return P(r);
}

FN(void, closeReader)(JNIEnv *env, jclass c, jlong h) { reader_free((Reader *) (intptr_t) h); }

FN(jlong, durationUs)(JNIEnv *env, jclass c, jlong h) {
    AVFormatContext *f = ((Reader *) (intptr_t) h)->format;
    return f->duration == AV_NOPTS_VALUE ? -1 : f->duration;
}

FN(jstring, formatName)(JNIEnv *env, jclass c, jlong h) { return (*env)->NewStringUTF(env, ((Reader *) (intptr_t) h)->format->iformat->name); }

FN(jint, streams)(JNIEnv *env, jclass c, jlong h) { return (jint) ((Reader *) (intptr_t) h)->format->nb_streams; }

/** kind (1 video, 2 audio, 0 neither), width, height, the shape of a dot (two numbers), rate, channels, frames a second x1000, degrees turned. */
FN(void, stream)(JNIEnv *env, jclass c, jlong h, jint i, jintArray out) {
    Reader *r = (Reader *) (intptr_t) h;
    AVStream *s = r->format->streams[i];
    AVCodecParameters *p = s->codecpar;
    AVRational dot = av_guess_sample_aspect_ratio(r->format, s, NULL), fps = av_guess_frame_rate(r->format, s, NULL);
    int kind = p->codec_type == AVMEDIA_TYPE_VIDEO && !(s->disposition & AV_DISPOSITION_ATTACHED_PIC) && p->width > 0 ? 1 : p->codec_type == AVMEDIA_TYPE_AUDIO && p->sample_rate > 0 ? 2 : 0;
    if (dot.num <= 0 || dot.den <= 0) dot = (AVRational) {1, 1};
    jint v[] = {kind, p->width, p->height, dot.num, dot.den, p->sample_rate, p->ch_layout.nb_channels, fps.num > 0 && fps.den > 0 ? (jint) (1000.0 * fps.num / fps.den) : 0};
    (*env)->SetIntArrayRegion(env, out, 0, 8, v);
}

FN(jstring, codecName)(JNIEnv *env, jclass c, jlong h, jint i) {
    return (*env)->NewStringUTF(env, avcodec_get_name(((Reader *) (intptr_t) h)->format->streams[i]->codecpar->codec_id));
}

FN(jstring, language)(JNIEnv *env, jclass c, jlong h, jint i) {
    AVDictionaryEntry *e = av_dict_get(((Reader *) (intptr_t) h)->format->streams[i]->metadata, "language", NULL, 0);
    for (const char *p = e ? e->value : NULL; p && *p; p++) if (*p & 0x80) return NULL; // not UTF-8 for sure
    return e ? (*env)->NewStringUTF(env, e->value) : NULL;
}

// A stream's parameters as bytes, to travel in Media3's Format from the reader to the decoder.
#define WORDS 14
static jbyteArray bytes_of(JNIEnv *env, const void *a, int n, const void *b, int m) {
    jbyteArray out = (*env)->NewByteArray(env, n + m);
    if (!out) return NULL;
    if (n) (*env)->SetByteArrayRegion(env, out, 0, n, a);
    if (m) (*env)->SetByteArrayRegion(env, out, n, m, b);
    return out;
}

FN(jbyteArray, parameters)(JNIEnv *env, jclass c, jlong h, jint i) {
    Reader *r = (Reader *) (intptr_t) h;
    AVCodecParameters *p = params_of(r, i);
    int32_t w[WORDS] = {p->codec_id, (int32_t) p->codec_tag, p->width, p->height, p->sample_rate, p->ch_layout.nb_channels, p->block_align, p->bits_per_coded_sample,
        (int32_t) FFMIN(p->bit_rate, INT32_MAX), p->profile, p->level, p->format, p->frame_size, p->color_range};
    return bytes_of(env, w, sizeof w, p->extradata, p->extradata_size);
}

/** The codec's own header, in the form Android's decoders take. */
FN(jbyteArray, header)(JNIEnv *env, jclass c, jlong h, jint i) {
    AVCodecParameters *p = params_of((Reader *) (intptr_t) h, i);
    return bytes_of(env, NULL, 0, p->extradata, p->extradata_size);
}

static int64_t to_us(Reader *r, AVStream *s, int64_t t) { return t == AV_NOPTS_VALUE ? AV_NOPTS_VALUE : av_rescale_q(t, s->time_base, US) - r->start; }

/**
 * The next packet into [into] (a direct buffer). Its size, or -1 at the end, -2 on an error, -3 where the buffer is too
 * small (info[0] is what it takes). info: stream, when it's shown (us), when it's decoded (us), 1 for a key frame.
 */
FN(jint, readPacket)(JNIEnv *env, jclass c, jlong h, jobject into, jlongArray info) {
    Reader *r = (Reader *) (intptr_t) h;
    jlong v[4];
    if (!r->waiting) for (;;) {
        // What a filter still holds comes first.
        int got = 0;
        for (unsigned i = 0; i < r->format->nb_streams && !got; i++) if (r->filter[i] && av_bsf_receive_packet(r->filter[i], r->packet) >= 0) { r->packet->stream_index = (int) i; got = 1; }
        if (got) break;
        int e = av_read_frame(r->format, r->packet);
        if (e == AVERROR(EAGAIN)) continue;
        if (e < 0) return e == AVERROR_EOF || avio_feof(r->io) ? -1 : -2;
        AVBSFContext *f = r->packet->stream_index < (int) r->format->nb_streams ? r->filter[r->packet->stream_index] : NULL;
        if (!f) break;
        if (av_bsf_send_packet(f, r->packet) < 0) av_packet_unref(r->packet); // a damaged one: on to the next
    }
    AVPacket *p = r->packet;
    if (p->size > (*env)->GetDirectBufferCapacity(env, into)) {
        r->waiting = 1; v[0] = p->size;
        (*env)->SetLongArrayRegion(env, info, 0, 1, v);
        return -3;
    }
    r->waiting = 0;
    AVStream *s = r->format->streams[p->stream_index];
    if (p->size) memcpy((*env)->GetDirectBufferAddress(env, into), p->data, p->size);
    v[0] = p->stream_index;
    v[1] = to_us(r, s, p->pts); v[2] = to_us(r, s, p->dts); v[3] = (p->flags & AV_PKT_FLAG_KEY) != 0;
    int size = p->size;
    av_packet_unref(p);
    (*env)->SetLongArrayRegion(env, info, 0, 4, v);
    return size;
}

FN(jboolean, seekReader)(JNIEnv *env, jclass c, jlong h, jlong us) {
    Reader *r = (Reader *) (intptr_t) h;
    av_packet_unref(r->packet); r->waiting = 0;
    for (unsigned i = 0; i < r->format->nb_streams; i++) if (r->filter[i]) av_bsf_flush(r->filter[i]);
    // By the picture's own key frames where there is one: the sound follows it.
    int v = av_find_best_stream(r->format, AVMEDIA_TYPE_VIDEO, -1, -1, NULL, 0);
    int64_t t = us + r->start;
    if (v >= 0 && av_seek_frame(r->format, v, av_rescale_q(t, US, r->format->streams[v]->time_base), AVSEEK_FLAG_BACKWARD) >= 0) return JNI_TRUE;
    if (av_seek_frame(r->format, -1, t, AVSEEK_FLAG_BACKWARD) >= 0) return JNI_TRUE;
    return av_seek_frame(r->format, -1, t, AVSEEK_FLAG_ANY) >= 0;
}

// ---------------------------------------------------------------- Decoding

typedef struct {
    AVCodecContext *codec;
    AVPacket *packet;
    AVFrame *frame;
    SwrContext *sound;
    int rate, channels; // what the sound is made into
    AVChannelLayout from;
    int from_rate, from_format;
} Decoder;

static void decoder_free(Decoder *d) {
    if (!d) return;
    avcodec_free_context(&d->codec);
    av_packet_free(&d->packet);
    av_frame_free(&d->frame);
    swr_free(&d->sound);
    av_channel_layout_uninit(&d->from);
    av_free(d);
}

/** By its own name, or by what it decodes ("flv1" is decoded by "flv"). */
static const AVCodec *decoder_named(const char *s) {
    const AVCodec *c = avcodec_find_decoder_by_name(s);
    const AVCodecDescriptor *d = c ? NULL : avcodec_descriptor_get_by_name(s);
    return d ? avcodec_find_decoder(d->id) : c;
}

/** [params] as parameters() made them, or null: then the codec by its [name], with its [header]. */
FN(jlong, openDecoder)(JNIEnv *env, jclass c, jbyteArray params, jstring name, jbyteArray header, jint rate, jint channels, jint threads) {
    Decoder *d = av_mallocz(sizeof(Decoder));
    if (!d) return 0;
    AVCodecParameters *p = avcodec_parameters_alloc();
    const AVCodec *codec = NULL;
    jbyteArray extra = params ? params : header;
    int skip = 0, n = extra ? (*env)->GetArrayLength(env, extra) : 0;
    if (params && n >= (int) (WORDS * 4)) {
        int32_t w[WORDS];
        (*env)->GetByteArrayRegion(env, params, 0, sizeof w, (jbyte *) w);
        skip = sizeof w;
        p->codec_id = w[0]; p->codec_tag = (uint32_t) w[1]; p->width = w[2]; p->height = w[3]; p->sample_rate = w[4];
        av_channel_layout_default(&p->ch_layout, w[5]);
        p->block_align = w[6]; p->bits_per_coded_sample = w[7]; p->bit_rate = w[8]; p->profile = w[9]; p->level = w[10]; p->format = w[11]; p->frame_size = w[12]; p->color_range = w[13];
        codec = avcodec_find_decoder(p->codec_id);
    } else if (name) {
        const char *s = (*env)->GetStringUTFChars(env, name, NULL);
        codec = decoder_named(s);
        (*env)->ReleaseStringUTFChars(env, name, s);
        if (codec) p->codec_id = codec->id;
        p->sample_rate = rate;
        if (channels > 0) av_channel_layout_default(&p->ch_layout, channels);
    }
    if (codec) p->codec_type = codec->type;
    if (n > skip) {
        p->extradata = av_mallocz(n - skip + AV_INPUT_BUFFER_PADDING_SIZE);
        p->extradata_size = n - skip;
        (*env)->GetByteArrayRegion(env, extra, skip, n - skip, (jbyte *) p->extradata);
    }
    d->codec = codec ? avcodec_alloc_context3(codec) : NULL;
    d->packet = av_packet_alloc(); d->frame = av_frame_alloc();
    int ok = d->codec && d->packet && d->frame && avcodec_parameters_to_context(d->codec, p) >= 0;
    avcodec_parameters_free(&p);
    if (ok) {
        d->codec->pkt_timebase = US;
        d->codec->thread_count = threads;
        d->codec->thread_type = FF_THREAD_FRAME | FF_THREAD_SLICE;
        d->codec->err_recognition = 0;
        ok = avcodec_open2(d->codec, codec, NULL) >= 0;
    }
    if (!ok) { decoder_free(d); return 0; }
    return P(d);
}

FN(jboolean, hasDecoder)(JNIEnv *env, jclass c, jstring name) {
    const char *s = (*env)->GetStringUTFChars(env, name, NULL);
    int ok = decoder_named(s) != NULL;
    (*env)->ReleaseStringUTFChars(env, name, s);
    return ok;
}

FN(void, closeDecoder)(JNIEnv *env, jclass c, jlong h) { decoder_free((Decoder *) (intptr_t) h); }
FN(void, flushDecoder)(JNIEnv *env, jclass c, jlong h) { avcodec_flush_buffers(((Decoder *) (intptr_t) h)->codec); }

/** A packet in ([size] 0 with no [data]: the end). [decodeOnly]: [us] is when it's decoded, as in files that don't say when it's shown. 0 taken, 1 first take what's ready, -1 can't go on. */
FN(jint, send)(JNIEnv *env, jclass c, jlong h, jobject data, jint size, jlong us, jboolean decodeOnly) {
    Decoder *d = (Decoder *) (intptr_t) h;
    int e;
    if (!data) e = avcodec_send_packet(d->codec, NULL);
    else {
        // A copy with the room behind it that the decoders read into.
        if (av_new_packet(d->packet, size) < 0) return -1;
        memcpy(d->packet->data, (*env)->GetDirectBufferAddress(env, data), size);
        d->packet->pts = decodeOnly ? AV_NOPTS_VALUE : us; d->packet->dts = decodeOnly ? us : AV_NOPTS_VALUE;
        e = avcodec_send_packet(d->codec, d->packet);
        av_packet_unref(d->packet);
    }
    // A damaged packet costs its picture, not the film.
    return e == AVERROR(EAGAIN) ? 1 : e == AVERROR(ENOMEM) ? -1 : 0;
}

/** The next picture: 0 and info (its handle, its time in us, how wide and high it's shown, the dots' size), 1 none yet, 2 that was the last. */
FN(jint, receivePicture)(JNIEnv *env, jclass c, jlong h, jlongArray info) {
    Decoder *d = (Decoder *) (intptr_t) h;
    AVFrame *f = av_frame_alloc();
    int e = avcodec_receive_frame(d->codec, f);
    if (e < 0) { av_frame_free(&f); return e == AVERROR_EOF ? 2 : 1; }
    AVRational dot = f->sample_aspect_ratio;
    jlong v[] = {P(f), f->best_effort_timestamp, f->width, f->height, dot.num, dot.den};
    (*env)->SetLongArrayRegion(env, info, 0, 6, v);
    return 0;
}

FN(void, freePicture)(JNIEnv *env, jclass c, jlong h) { AVFrame *f = (AVFrame *) (intptr_t) h; av_frame_free(&f); }

/** The sound ready, as 16-bit samples for one or two ears, into [out] from [at]. What was written, 0 for none yet; -n: it takes n bytes (given again). */
FN(jint, receiveSound)(JNIEnv *env, jclass c, jlong h, jobject out, jint at) {
    Decoder *d = (Decoder *) (intptr_t) h;
    AVFrame *f = d->frame;
    if (!f->nb_samples && avcodec_receive_frame(d->codec, f) < 0) return 0;
    if (!d->sound || d->from_rate != f->sample_rate || d->from_format != f->format || av_channel_layout_compare(&d->from, &f->ch_layout)) {
        swr_free(&d->sound);
        AVChannelLayout in = {0}, to;
        if (f->ch_layout.order == AV_CHANNEL_ORDER_UNSPEC) av_channel_layout_default(&in, f->ch_layout.nb_channels); else av_channel_layout_copy(&in, &f->ch_layout);
        av_channel_layout_default(&to, f->ch_layout.nb_channels == 1 ? 1 : 2);
        int e = swr_alloc_set_opts2(&d->sound, &to, AV_SAMPLE_FMT_S16, f->sample_rate, &in, f->format, f->sample_rate, 0, NULL);
        av_channel_layout_uninit(&in);
        if (e >= 0 && f->ch_layout.nb_channels > 2) {
            // Made for a room of speakers, voices come from the middle one: all of it, and not turned down for the sake of a
            // moment when every speaker is as loud as it goes.
            av_opt_set_double(d->sound, "center_mix_level", 1.0, 0);
            av_opt_set_double(d->sound, "surround_mix_level", 0.5, 0);
            av_opt_set_double(d->sound, "rematrix_maxval", 1.5, 0);
        }
        if (e < 0 || swr_init(d->sound) < 0) { swr_free(&d->sound); av_frame_unref(f); return 0; }
        av_channel_layout_uninit(&d->from); av_channel_layout_copy(&d->from, &f->ch_layout);
        d->from_rate = f->sample_rate; d->from_format = f->format;
        d->rate = f->sample_rate; d->channels = to.nb_channels;
    }
    int need = f->nb_samples * d->channels * 2;
    if (at + need > (*env)->GetDirectBufferCapacity(env, out)) return -need;
    uint8_t *to = (uint8_t *) (*env)->GetDirectBufferAddress(env, out) + at;
    int n = swr_convert(d->sound, &to, f->nb_samples, (const uint8_t **) f->extended_data, f->nb_samples);
    av_frame_unref(f);
    return n > 0 ? n * d->channels * 2 : 0;
}

FN(jint, soundRate)(JNIEnv *env, jclass c, jlong h) { return ((Decoder *) (intptr_t) h)->rate; }
FN(jint, soundChannels)(JNIEnv *env, jclass c, jlong h) { return ((Decoder *) (intptr_t) h)->channels; }

// ---------------------------------------------------------------- The picture on the screen

/** [f] as three planes of 8 bits, as the screen takes them: itself, or a copy made by [scale]. */
static AVFrame *plain(AVFrame *f, struct SwsContext **scale, AVFrame **copy) {
    const AVPixFmtDescriptor *d = av_pix_fmt_desc_get(f->format);
    if (d && d->nb_components >= 3 && (d->flags & AV_PIX_FMT_FLAG_PLANAR) && !(d->flags & (AV_PIX_FMT_FLAG_RGB | AV_PIX_FMT_FLAG_BE)) && d->comp[0].depth == 8 && d->comp[1].plane == 1 && d->comp[2].plane == 2
        && f->linesize[0] >= f->width) return f; // (some decoders give a picture from its foot up: that's turned over below)
    AVFrame *o = *copy;
    if (!o || o->width != f->width || o->height != f->height) {
        av_frame_free(copy);
        o = *copy = av_frame_alloc();
        if (!o) return NULL;
        o->format = AV_PIX_FMT_YUV420P; o->width = f->width; o->height = f->height;
        if (av_frame_get_buffer(o, 32) < 0) { av_frame_free(copy); return NULL; }
    }
    *scale = sws_getCachedContext(*scale, f->width, f->height, f->format, o->width, o->height, AV_PIX_FMT_YUV420P, SWS_BILINEAR, NULL, NULL, NULL);
    if (!*scale || sws_scale(*scale, (const uint8_t *const *) f->data, f->linesize, 0, f->height, o->data, o->linesize) < 0) return NULL;
    o->colorspace = (d && (d->flags & AV_PIX_FMT_FLAG_RGB)) || (d && d->nb_components < 3) ? AVCOL_SPC_SMPTE170M : f->colorspace;
    o->color_range = d && (d->flags & AV_PIX_FMT_FLAG_RGB) ? AVCOL_RANGE_MPEG : f->color_range;
    return o;
}

/** [picture] made [w] by [h] in [out], four bytes a dot (red, green, blue, 255), as an Android bitmap has them. */
FN(jboolean, pixels)(JNIEnv *env, jclass c, jlong picture, jobject out, jint w, jint h) {
    AVFrame *f = (AVFrame *) (intptr_t) picture;
    uint8_t *to[4] = {(*env)->GetDirectBufferAddress(env, out)};
    int line[4] = {w * 4};
    if (!to[0] || (*env)->GetDirectBufferCapacity(env, out) < (jlong) w * h * 4) return JNI_FALSE;
    struct SwsContext *s = sws_getContext(f->width, f->height, f->format, w, h, AV_PIX_FMT_RGBA, SWS_BILINEAR, NULL, NULL, NULL);
    int n = s ? sws_scale(s, (const uint8_t *const *) f->data, f->linesize, 0, f->height, to, line) : -1;
    sws_freeContext(s);
    return n > 0;
}

#ifndef NO_SCREEN
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GLES3/gl3.h>
#include <android/log.h>
#include <android/native_window_jni.h>

#define LOG(...) __android_log_print(ANDROID_LOG_WARN, "AurixVideos", __VA_ARGS__)

typedef struct {
    EGLDisplay display;
    EGLContext context;
    EGLSurface surface;
    ANativeWindow *window;
    GLuint program, textures[3];
    GLint matrix, offset;
    struct SwsContext *scale;
    AVFrame *copy;
} Screen;

static void screen_free(Screen *s) {
    if (!s) return;
    if (s->display != EGL_NO_DISPLAY) {
        // Let go of the surface altogether: the phone's own decoder may want it next.
        eglMakeCurrent(s->display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
        if (s->surface != EGL_NO_SURFACE) eglDestroySurface(s->display, s->surface);
        if (s->context != EGL_NO_CONTEXT) eglDestroyContext(s->display, s->context);
        eglReleaseThread();
    }
    if (s->window) ANativeWindow_release(s->window);
    sws_freeContext(s->scale);
    av_frame_free(&s->copy);
    free(s);
}

static GLuint shader(GLenum kind, const char *text) {
    GLuint s = glCreateShader(kind);
    glShaderSource(s, 1, &text, NULL);
    glCompileShader(s);
    return s;
}

FN(jlong, openScreen)(JNIEnv *env, jclass c, jobject surface) {
    Screen *s = calloc(1, sizeof(Screen));
    if (!s) return 0;
    s->window = ANativeWindow_fromSurface(env, surface);
    s->display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    EGLConfig config; EGLint n = 0;
    const EGLint want[] = {EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT_KHR, EGL_SURFACE_TYPE, EGL_WINDOW_BIT, EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_NONE};
    const EGLint version[] = {EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE};
    if (!s->window || !eglInitialize(s->display, NULL, NULL) || !eglChooseConfig(s->display, want, &config, 1, &n) || !n
        || (s->context = eglCreateContext(s->display, config, EGL_NO_CONTEXT, version)) == EGL_NO_CONTEXT
        || (s->surface = eglCreateWindowSurface(s->display, config, s->window, NULL)) == EGL_NO_SURFACE
        || !eglMakeCurrent(s->display, s->surface, s->surface, s->context)) {
        LOG("no screen to draw on: EGL 0x%x", eglGetError());
        screen_free(s);
        return 0;
    }
    eglSwapInterval(s->display, 0); // when it's shown is the player's business: never wait here
    s->program = glCreateProgram();
    glAttachShader(s->program, shader(GL_VERTEX_SHADER,
        "#version 300 es\nout vec2 at;void main(){vec2 p=vec2(float((gl_VertexID<<1)&2),float(gl_VertexID&2));at=vec2(p.x,1.0-p.y);gl_Position=vec4(p*2.0-1.0,0.0,1.0);}"));
    glAttachShader(s->program, shader(GL_FRAGMENT_SHADER,
        "#version 300 es\nprecision highp float;in vec2 at;out vec4 color;uniform sampler2D y,u,v;uniform mat3 m;uniform vec3 o;"
        "void main(){color=vec4(clamp(m*(vec3(texture(y,at).r,texture(u,at).r,texture(v,at).r)-o),0.0,1.0),1.0);}"));
    glLinkProgram(s->program);
    GLint ok = 0;
    glGetProgramiv(s->program, GL_LINK_STATUS, &ok);
    if (!ok) { LOG("the shader doesn't link"); screen_free(s); return 0; }
    glUseProgram(s->program);
    glUniform1i(glGetUniformLocation(s->program, "y"), 0);
    glUniform1i(glGetUniformLocation(s->program, "u"), 1);
    glUniform1i(glGetUniformLocation(s->program, "v"), 2);
    s->matrix = glGetUniformLocation(s->program, "m"); s->offset = glGetUniformLocation(s->program, "o");
    glGenTextures(3, s->textures);
    for (int i = 0; i < 3; i++) {
        glActiveTexture(GL_TEXTURE0 + i);
        glBindTexture(GL_TEXTURE_2D, s->textures[i]);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    }
    glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
    glDisable(GL_DITHER);
    return P(s);
}

FN(void, closeScreen)(JNIEnv *env, jclass c, jlong h) { screen_free((Screen *) (intptr_t) h); }

FN(jboolean, draw)(JNIEnv *env, jclass c, jlong h, jlong picture) {
    Screen *s = (Screen *) (intptr_t) h;
    AVFrame *f = plain((AVFrame *) (intptr_t) picture, &s->scale, &s->copy);
    if (!f || !eglMakeCurrent(s->display, s->surface, s->surface, s->context)) return JNI_FALSE;
    const AVPixFmtDescriptor *d = av_pix_fmt_desc_get(f->format);
    int full = f->color_range == AVCOL_RANGE_JPEG || f->format == AV_PIX_FMT_YUVJ420P || f->format == AV_PIX_FMT_YUVJ422P || f->format == AV_PIX_FMT_YUVJ444P;
    int space = f->colorspace == AVCOL_SPC_UNSPECIFIED ? (f->height >= 720 ? AVCOL_SPC_BT709 : AVCOL_SPC_SMPTE170M) : f->colorspace;
    float kr = 0.299f, kb = 0.114f;
    if (space == AVCOL_SPC_BT709) { kr = 0.2126f; kb = 0.0722f; } else if (space == AVCOL_SPC_BT2020_NCL || space == AVCOL_SPC_BT2020_CL) { kr = 0.2627f; kb = 0.0593f; }
    float kg = 1 - kr - kb, y = full ? 1 : 255.0f / 219, u = full ? 1 : 255.0f / 224;
    const float m[9] = {y, y, y, 0, -u * 2 * kb * (1 - kb) / kg, u * 2 * (1 - kb), u * 2 * (1 - kr), -u * 2 * kr * (1 - kr) / kg, 0};
    glUniformMatrix3fv(s->matrix, 1, GL_FALSE, m);
    glUniform3f(s->offset, full ? 0 : 16.0f / 255, 128.0f / 255, 128.0f / 255);
    for (int i = 0; i < 3; i++) {
        int w = i ? AV_CEIL_RSHIFT(f->width, d->log2_chroma_w) : f->width, high = i ? AV_CEIL_RSHIFT(f->height, d->log2_chroma_h) : f->height;
        glActiveTexture(GL_TEXTURE0 + i);
        glPixelStorei(GL_UNPACK_ROW_LENGTH, f->linesize[i]);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_R8, w, high, 0, GL_RED, GL_UNSIGNED_BYTE, f->data[i]);
    }
    EGLint w = 0, high = 0;
    eglQuerySurface(s->display, s->surface, EGL_WIDTH, &w); eglQuerySurface(s->display, s->surface, EGL_HEIGHT, &high);
    glViewport(0, 0, w, high);
    glDrawArrays(GL_TRIANGLES, 0, 3);
    return eglSwapBuffers(s->display, s->surface);
}
#else
/** On a desktop, for the tests: how light the picture is in its middle (0 to 255), -1 if it can't be drawn. */
FN(jint, lightness)(JNIEnv *env, jclass c, jlong picture) {
    struct SwsContext *scale = NULL; AVFrame *copy = NULL;
    AVFrame *f = plain((AVFrame *) (intptr_t) picture, &scale, &copy);
    int v = f ? f->data[0][f->height / 2 * f->linesize[0] + f->width / 2] : -1;
    sws_freeContext(scale); av_frame_free(&copy);
    return v;
}
#endif

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) { av_log_set_level(AV_LOG_QUIET); return JNI_VERSION_1_6; }
