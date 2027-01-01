package com.aurix.studio.record

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.aurix.studio.AurixApp

/** Nothing of its own to see: Android's questions before a mix is recorded, and then the recorder ([MixRecordService]). */
class MixRecordAskActivity : ComponentActivity() {
    private val recorder get() = (application as AurixApp).container.mixRecorder
    private val manager get() = getSystemService(MediaProjectionManager::class.java)

    private val sound = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) project.launch(manager.createScreenCaptureIntent()) else end(RecordState.Idle) }
    private val project = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val data = r.data
        if (r.resultCode != RESULT_OK || data == null) return@registerForActivityResult end(RecordState.Idle)
        runCatching {
            ContextCompat.startForegroundService(this, Intent(this, MixRecordService::class.java).putExtra(MixRecordService.CODE, r.resultCode).putExtra(MixRecordService.DATA, data))
        }.onSuccess { finish() }.onFailure { end(RecordState.Failed) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) project.launch(manager.createScreenCaptureIntent())
        else sound.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun end(s: RecordState) { recorder.said(s); finish() }
}
