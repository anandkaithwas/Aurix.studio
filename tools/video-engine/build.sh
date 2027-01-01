#!/usr/bin/env bash
# Builds the video engine's native library (app/src/main/jniLibs/*/libaurixvideo.so): FFmpeg's readers and decoders, and
# aurixvideo.c, which hands them to the app. Needs the Android NDK (r28c: $ANDROID_NDK_HOME) and nasm.
#
#   tools/video-engine/build.sh [abi...]        arm64-v8a armeabi-v7a x86_64 (all by default); host: a desktop copy for tests
#
# FFmpeg is taken unchanged from its own repository at the version below, without its GPL or non-free parts (LGPL 2.1+), no
# encoders, no network. Only what's listed here is built.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"; root="$here/../.."
VERSION=n7.1.1
SHA256=f117507dc501f2a6c11f9241d8d0c3213846cfad91764361af37befd6b6c523d
API=26
work="${WORK:-$root/build/video-engine}"; mkdir -p "$work"
src="$work/ffmpeg-$VERSION"
if [ ! -d "$src" ]; then
  [ -f "$work/ffmpeg.tgz" ] || curl -fsSL -o "$work/ffmpeg.tgz" "https://codeload.github.com/FFmpeg/FFmpeg/tar.gz/refs/tags/$VERSION"
  echo "$SHA256  $work/ffmpeg.tgz" | sha256sum -c -
  mkdir -p "$src.part" && tar xzf "$work/ffmpeg.tgz" -C "$src.part" --strip-components=1 && mv "$src.part" "$src"
fi

DEMUXERS=avi,asf,asf_o,rm,mpegps,mpegvideo,mpegts,matroska,mov,flv,ogg,h264,hevc,m4v,dv,nut,wtv,mxf,nsv,ivf,mjpeg
VIDEO=h264,hevc,vp8,vp9,mpeg4,msmpeg4v1,msmpeg4v2,msmpeg4v3,wmv1,wmv2,wmv3,vc1,mpeg1video,mpeg2video,mpegvideo,h263,h263i,h263p,flv,vp3,vp4,theora,vp5,vp6,vp6a,vp6f,vp7,rv10,rv20,rv30,rv40,mjpeg,mjpegb,amv,dvvideo,svq1,svq3,cinepak,indeo2,indeo3,indeo4,indeo5,msvideo1,msrle,rawvideo,huffyuv,ffvhuff,ffv1,prores,dnxhd
AUDIO=aac,aac_latm,ac3,eac3,dca,truehd,mlp,mp1float,mp2float,mp3float,vorbis,opus,flac,alac,ape,wavpack,tta,wmav1,wmav2,wmapro,wmavoice,wmalossless,cook,ra_144,ra_288,sipr,atrac3,atrac3p,ralf,amrnb,amrwb,nellymoser,qdm2,qcelp,gsm,gsm_ms,adpcm_ms,adpcm_ima_wav,adpcm_ima_qt,adpcm_ima_amv,adpcm_swf,adpcm_yamaha,pcm_s16le,pcm_s16be,pcm_u8,pcm_s24le,pcm_s24be,pcm_s32le,pcm_f32le,pcm_alaw,pcm_mulaw,pcm_dvd,pcm_bluray
PARSERS=aac,aac_latm,ac3,cook,dca,dnxhd,dvbsub,flac,gsm,h263,h264,hevc,mjpeg,mlp,mpeg4video,mpegaudio,mpegvideo,opus,rv34,sipr,vc1,vorbis,vp3,vp8,vp9
FILTERS=h264_mp4toannexb,hevc_mp4toannexb,mpeg4_unpack_bframes,vp9_superframe_split,vp9_superframe

build() {
  local abi=$1 out="$work/$1" cc arch extra=() ldextra=()
  if [ "$abi" = host ]; then cc="${CC:-cc}"; extra=(--disable-vulkan --disable-vaapi --disable-vdpau)
  else
    local bin="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin" triple
    case $abi in
      arm64-v8a) arch=aarch64 triple=aarch64-linux-android ;;
      armeabi-v7a) arch=arm triple=armv7a-linux-androideabi; extra=(--cpu=armv7-a --enable-neon --enable-thumb) ;;
      x86_64) arch=x86_64 triple=x86_64-linux-android ;;
      *) echo "unknown: $abi"; exit 1 ;;
    esac
    cc="$bin/$triple$API-clang"
    extra+=(--target-os=android --enable-cross-compile --arch=$arch --cc="$cc" --cxx="$cc++" --ar="$bin/llvm-ar" --nm="$bin/llvm-nm" --ranlib="$bin/llvm-ranlib" --strip="$bin/llvm-strip")
  fi
  mkdir -p "$out/build"
  if [ ! -f "$out/lib/libavcodec.a" ]; then
    ( cd "$out/build"
      "$src/configure" --prefix="$out" "${extra[@]}" --enable-pic --enable-static --disable-shared --disable-programs --disable-doc \
        --disable-debug --disable-autodetect --disable-everything --disable-network --disable-avdevice --disable-avfilter --disable-postproc \
        --enable-swscale --enable-swresample --enable-pthreads --disable-hwaccels --disable-mediacodec --disable-jni \
        --enable-demuxer=$DEMUXERS --enable-decoder=$VIDEO,$AUDIO --enable-parser=$PARSERS --enable-bsf=$FILTERS > configure.log || { tail -40 ffbuild/config.log; exit 1; }
      make -j"$(nproc)" > make.log 2>&1 || { tail -40 make.log; exit 1; }
      make install > /dev/null )
  fi
  local libs=(-Wl,--start-group "$out/lib/libavformat.a" "$out/lib/libavcodec.a" "$out/lib/libswscale.a" "$out/lib/libswresample.a" "$out/lib/libavutil.a" -Wl,--end-group -lm)
  local lib="$root/app/src/main/jniLibs/$abi/libaurixvideo.so"
  if [ "$abi" = host ]; then
    lib="$out/libaurixvideo.so"; extra=(-I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" -DNO_SCREEN); ldextra=(-lpthread)
  else extra=(); ldextra=(-landroid -lEGL -lGLESv3 -llog); fi
  mkdir -p "$(dirname "$lib")"
  "$cc" -O2 -Wall -Wextra -Wno-unused-parameter -fPIC -fvisibility=hidden -shared -I"$out/include" "${extra[@]}" "$here/aurixvideo.c" -o "$lib" \
    "${libs[@]}" "${ldextra[@]}" -Wl,--gc-sections -Wl,--exclude-libs,ALL -Wl,-Bsymbolic -Wl,-z,max-page-size=16384 -s
  ls -l "$lib"
}

for abi in "${@:-arm64-v8a armeabi-v7a x86_64}"; do for a in $abi; do build "$a"; done; done
