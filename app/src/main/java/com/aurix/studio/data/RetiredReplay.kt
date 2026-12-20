package com.aurix.studio.data

import android.content.Context
import androidx.work.WorkManager
import java.io.File

/**
 * Cleans up once after versions that had Replay: its waiting jobs (they would look for classes that are gone), its
 * notification channels and its saved stories. The plays themselves stay: the mixes and the AI DJ learn from them.
 */
object RetiredReplay {
    private const val DONE = "retired_replay"

    fun clear(context: Context) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences("retired", Context.MODE_PRIVATE)
        if (prefs.getBoolean(DONE, false)) return
        // Named by the month and the year they were for; only the next one was ever waiting.
        val now = java.time.YearMonth.now()
        val jobs = (-1L..2L).map { "recap_" + now.plusMonths(it) } + (-1..1).map { "rewind_" + (now.year + it) } + "replay_widget"
        jobs.forEach { WorkManager.getInstance(app).cancelUniqueWork(it) }
        val notifications = androidx.core.app.NotificationManagerCompat.from(app)
        listOf("rewind", "replay_news").forEach { notifications.deleteNotificationChannel(it) }
        File(app.filesDir, "rewind").deleteRecursively()
        listOf("recap", "milestones", "rewind").forEach { app.deleteSharedPreferences(it) }
        prefs.edit().putBoolean(DONE, true).apply()
    }
}
