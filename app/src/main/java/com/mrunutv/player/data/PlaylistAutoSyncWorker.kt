package com.mrunutv.player.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/** Refreshes all Xtream catalogs in the background when the network is available. */
class PlaylistAutoSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val store = CredentialsStore(applicationContext)
        val credentials = store.load()

        if (credentials.host.isBlank() || credentials.username.isBlank() || credentials.password.isBlank()) {
            return Result.failure()
        }

        val repository = PlaylistRepository(applicationContext)
        for (type in ContentType.values()) {
            // Catch-up refresh of the cached files only; the app parses them when it next opens,
            // and skips that too when nothing changed.
            val refreshResult = repository.refreshSection(credentials, type)
            if (refreshResult.isFailure) {
                // Let WorkManager retry with exponential backoff. Do not advance the sync timestamp.
                return Result.retry()
            }
        }

        store.saveLastSuccessfulSyncMillis(System.currentTimeMillis())
        AutoSyncScheduler.scheduleNextAfterBackgroundSync(applicationContext)
        return Result.success()
    }
}
