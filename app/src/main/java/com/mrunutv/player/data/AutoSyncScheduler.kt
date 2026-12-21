package com.mrunutv.player.data

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/** Schedules catalog refreshes 12 hours after the last successful sync. */
object AutoSyncScheduler {
    const val UNIQUE_WORK_NAME = "mrunutv_catalog_auto_sync"
    const val SYNC_INTERVAL_HOURS = 12L
    private val syncIntervalMillis = TimeUnit.HOURS.toMillis(SYNC_INTERVAL_HOURS)

    private fun request(delayMillis: Long) =
        OneTimeWorkRequestBuilder<PlaylistAutoSyncWorker>()
            .setInitialDelay(delayMillis.coerceAtLeast(0L), TimeUnit.MILLISECONDS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
            .build()

    /** Adds a schedule only when one is not already pending or running. */
    fun ensureScheduled(context: Context, lastSuccessfulSyncMillis: Long) {
        val delay = if (lastSuccessfulSyncMillis > 0L) {
            syncIntervalMillis - (System.currentTimeMillis() - lastSuccessfulSyncMillis)
        } else {
            syncIntervalMillis
        }
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            UNIQUE_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request(delay)
        )
    }

    /** Resets the 12-hour countdown after a successful foreground refresh. */
    fun scheduleFromNow(context: Context) {
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request(syncIntervalMillis)
        )
    }

    /** Appends the next run to the currently executing worker's unique-work chain. */
    fun scheduleNextAfterBackgroundSync(context: Context) {
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            UNIQUE_WORK_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request(syncIntervalMillis)
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
    }
}
