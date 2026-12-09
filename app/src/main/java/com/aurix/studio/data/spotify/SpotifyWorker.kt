package com.aurix.studio.data.spotify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * Compatibility stub for WorkManager jobs persisted by versions that supported Spotify account sync.
 *
 * The integration is retired. Old jobs must complete harmlessly if they start before the app's migration cancels them.
 */
class SpotifyWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = Result.success()
}
