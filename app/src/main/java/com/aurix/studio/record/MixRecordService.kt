package com.aurix.studio.record

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.aurix.studio.AurixApp
import com.aurix.studio.MainActivity
import com.aurix.studio.R
import com.aurix.studio.playback.mashup.AacFile
import com.aurix.studio.tr
import java.text.DateFormat
import java.util.Date
import kotlin.concurrent.thread

/** Writes what this app plays to a file while it runs, with a notification that says so and stops it. */
class MixRecordService : Service() {
    private val recorder get() = (application as AurixApp).container.mixRecorder
    private var projection: MediaProjection? = null
    @Volatile private var going = false
    private var busy = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) { if (busy) going = false else stopSelf(); return START_NOT_STICKY }
        if (busy) return START_NOT_STICKY
        @Suppress("DEPRECATION") val data = intent?.getParcelableExtra<Intent>(DATA)
        if (!MixRecorder.SUPPORTED || data == null) { recorder.said(RecordState.Failed); stopSelf(); return START_NOT_STICKY }
        begin(intent.getIntExtra(CODE, Activity.RESULT_CANCELED), data)
        return START_NOT_STICKY
    }

    @RequiresApi(29)
    private fun begin(code: Int, data: Intent) {
        busy = true
        try {
            // In the foreground before the projection is taken up: Android asks for that order.
            ServiceCompat.startForeground(this, NOTE, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            val p = getSystemService(MediaProjectionManager::class.java).getMediaProjection(code, data) ?: error("no projection")
            p.registerCallback(object : MediaProjection.Callback() { override fun onStop() { going = false } }, Handler(Looper.getMainLooper()))
            projection = p
            val from = open(p)
            going = true
            thread(name = "mix-recorder") { record(from) }
        } catch (t: Throwable) {
            Log.w(MixRecorder.TAG, "recording didn't start: $t")
            recorder.said(RecordState.Failed)
            end()
        }
    }

    // Asked for in MixRecordAskActivity; refused, this throws and is said.
    @SuppressLint("MissingPermission")
    @RequiresApi(29)
    private fun open(p: MediaProjection): AudioRecord {
        val format = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_IN_STEREO).build()
        val least = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        val r = AudioRecord.Builder().setAudioFormat(format)
            // A second's room, for a moment when the phone has no time.
            .setBufferSizeInBytes(maxOf(least * 2, RATE * 4))
            .setAudioPlaybackCaptureConfig(AudioPlaybackCaptureConfiguration.Builder(p).addMatchingUid(Process.myUid()).build())
            .build()
        check(r.state == AudioRecord.STATE_INITIALIZED) { "the recorder wasn't made" }
        return r
    }

    private fun record(from: AudioRecord) {
        val began = System.currentTimeMillis()
        val id = "mix-$began"
        val part = recorder.partFile(id)
        var frames = 0L
        val whole = runCatching {
            AacFile(part, RATE).use { file ->
                from.startRecording()
                check(from.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "the recorder didn't start" }
                recorder.said(RecordState.Recording(SystemClock.elapsedRealtime()))
                val x = ShortArray(4_096)
                while (going && frames < MOST_SECONDS * RATE) {
                    val n = from.read(x, 0, x.size)
                    if (n < 0) error("reading gave $n")
                    if (n > 0) { file.write(FloatArray(n) { x[it] / 32_768f }); frames += n / 2 }
                    if (frames % (RATE * 10L) < x.size / 2 && part.usableSpace < LEAST_ROOM) break
                }
                file.finish()
            }
        }.onFailure { Log.w(MixRecorder.TAG, "recording ended: $it") }.isSuccess
        runCatching { from.stop() }; from.release()
        if (whole && frames >= RATE * LEAST_SECONDS) {
            recorder.keep(id, part, tr(R.string.dj_mix_name, DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(began))), frames.toDouble() / RATE)
            recorder.said(RecordState.Idle)
        } else { part.delete(); recorder.said(if (whole) RecordState.Idle else RecordState.Failed) }
        Handler(Looper.getMainLooper()).post { end() }
    }

    private fun end() {
        projection?.let { runCatching { it.stop() } }; projection = null
        busy = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun note(): android.app.Notification {
        NotificationManagerCompat.from(this).createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW).setName(tr(R.string.dj_record)).build(),
        )
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, MixRecordService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_notification).setContentTitle(tr(R.string.dj_recording))
            .setContentIntent(open).setOngoing(true).setSilent(true).setUsesChronometer(true).addAction(0, tr(R.string.dj_record_stop), stop).build()
    }

    override fun onDestroy() { going = false; super.onDestroy() }

    companion object {
        const val STOP = "com.aurix.studio.record.STOP"
        const val CODE = "code"
        const val DATA = "data"
        private const val CHANNEL = "mix_recorder"
        private const val NOTE = 4_107
        private const val RATE = 44_100
        private const val LEAST_SECONDS = 2
        /** Four hours: about 450 MB. */
        private const val MOST_SECONDS = 4 * 3_600L
        private const val LEAST_ROOM = 200L * 1_048_576
    }
}
