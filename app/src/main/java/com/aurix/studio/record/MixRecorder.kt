package com.aurix.studio.record

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** A mix that was recorded: kept in the app until the listener saves, shares or deletes it. */
@Serializable
data class RecordedMix(val id: String, val title: String, val seconds: Double, val madeAt: Long)

/** What recording is doing. */
sealed interface RecordState {
    data object Idle : RecordState
    /** Android is being asked, or the recorder is starting. */
    data object Starting : RecordState
    /** Since [since] ([SystemClock.elapsedRealtime]). */
    data class Recording(val since: Long) : RecordState
    data object Failed : RecordState
}

/**
 * Mix recording: what the app plays, just as it's heard, blends and effects and all, into an .m4a on this phone. Android
 * does the listening ([MixRecordService], its own playback capture, Android 10 on) and asks the listener each time; only
 * this app's sound is taken. Nothing is sent anywhere.
 */
class MixRecorder(private val app: Context) {
    private val dir = File(app.filesDir, "mixes")
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<RecordState>(RecordState.Idle)
    val state: StateFlow<RecordState> = _state
    private val _made = MutableStateFlow<List<RecordedMix>>(emptyList())
    /** The mixes kept, the newest first. */
    val made: StateFlow<List<RecordedMix>> = _made

    init { scope.launch { dir.listFiles { f -> f.name.endsWith(PART) }?.takeIf { _state.value == RecordState.Idle }?.forEach { it.delete() }; refresh() } }

    fun fileOf(m: RecordedMix) = File(dir, "${m.id}.m4a")
    internal fun partFile(id: String) = File(dir.apply { mkdirs() }, id + PART)

    /** Asks Android, and starts once the listener agrees. */
    fun start() {
        if (!SUPPORTED || _state.value is RecordState.Recording || _state.value == RecordState.Starting) return
        _state.value = RecordState.Starting
        runCatching { app.startActivity(Intent(app, MixRecordAskActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { said(RecordState.Failed) }
    }

    fun stop() {
        if (_state.value is RecordState.Recording) runCatching { app.startService(Intent(app, MixRecordService::class.java).setAction(MixRecordService.STOP)) }
    }

    fun delete(m: RecordedMix) {
        _made.value = _made.value - m
        scope.launch { fileOf(m).delete(); File(dir, "${m.id}.json").delete() }
    }

    internal fun said(s: RecordState) { _state.value = s }

    /** [part] is whole: kept under [title]. */
    internal fun keep(id: String, part: File, title: String, seconds: Double) {
        val m = RecordedMix(id, title, seconds, System.currentTimeMillis())
        if (!part.renameTo(fileOf(m))) { Log.w(TAG, "couldn't keep $id"); part.delete(); return }
        File(dir, "$id.json").writeText(json.encodeToString(RecordedMix.serializer(), m))
        refresh()
    }

    private fun refresh() {
        _made.value = dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty()
            .mapNotNull { runCatching { json.decodeFromString(RecordedMix.serializer(), it.readText()) }.getOrNull() }
            .filter { fileOf(it).isFile }.sortedByDescending { it.madeAt }
    }

    companion object {
        internal const val TAG = "AurixMixRecorder"
        private const val PART = ".part"
        /** Android lets an app record what it plays from Android 10 on. */
        val SUPPORTED: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    }
}
