package com.knotit.app.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.knotit.app.data.AppContainer
import com.knotit.app.data.remote.SyncResult
import com.knotit.app.widget.WidgetUpdater
import java.util.concurrent.TimeUnit

class SyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val container = AppContainer.getInstance(applicationContext)
        val prefs = container.preferencesRepository.getPreferences()
        if (!prefs.isSignedIn || !prefs.autoSyncEnabled) {
            return Result.success()
        }
        return when (val res = container.authSyncManager.syncNow()) {
            is SyncResult.Success -> {
                if (res.pulledEvents + res.pulledLogs + res.pulledPhotos > 0) {
                    runCatching { WidgetUpdater.updateAllWidgets(applicationContext) }
                }
                Result.success()
            }
            is SyncResult.Skipped,
            is SyncResult.OfflineOrPaused -> Result.success()
        }
    }

    companion object {
        const val PERIODIC_WORK_NAME = "knotit_periodic_sync"
        const val ONE_TIME_WORK_NAME = "knotit_one_time_sync"

        fun enqueuePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<SyncWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun cancelPeriodic(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(PERIODIC_WORK_NAME)
        }

        fun enqueueOneTime(context: Context, delaySeconds: Long = 0L) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val builder = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(constraints)
            if (delaySeconds > 0L) {
                builder.setInitialDelay(delaySeconds, TimeUnit.SECONDS)
            }

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                ONE_TIME_WORK_NAME,
                if (delaySeconds > 0L) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                builder.build()
            )
        }
    }
}
