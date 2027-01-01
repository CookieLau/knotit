package com.knotit.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.knotit.app.data.AppContainer
import com.knotit.app.worker.SyncWorker
import java.util.concurrent.TimeUnit

/**
 * Quick-tie action invoked when tapping the 「系」 stamp on any widget.
 * Persists a 10-second ephemeral feedback banner with an inline 「撤销」 pill
 * and schedules [WidgetFeedbackClearWorker] to restore normal state automatically.
 */
class WidgetQuickTieAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext
        val appWidgetId = runCatching {
            GlanceAppWidgetManager(app).getAppWidgetId(glanceId)
        }.getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)

        val eventId = parameters[EventIdKey]
            ?: appWidgetId.takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }
                ?.let { WidgetPrefs.getEventId(app, it) }
            ?: return

        val repo = AppContainer.getInstance(app).knotRepository
        val logId = runCatching { repo.widgetQuickTie(eventId) }.getOrNull()

        if (logId != null && appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val eventName = parameters[EventNameKey]
                ?: runCatching { repo.getEventById(eventId)?.name }.getOrNull().orEmpty()
            val expiresAt = System.currentTimeMillis() + FEEDBACK_DURATION_MS
            WidgetPrefs.saveTieFeedback(app, appWidgetId, logId, eventName, expiresAt)
            WidgetFeedbackClearWorker.schedule(app, appWidgetId, FEEDBACK_DURATION_MS)
        }

        WidgetUpdater.updateAllWidgets(app)
        scheduleAutoSyncAfterWidgetChange(app)
    }

    companion object {
        const val FEEDBACK_DURATION_MS = 10_000L
        val EventIdKey = ActionParameters.Key<String>("event_id")
        val EventNameKey = ActionParameters.Key<String>("event_name")
    }
}

/**
 * Undo action invoked when tapping the 「撤销」 pill within the 10-second feedback window.
 */
class WidgetUndoTieAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext
        val appWidgetId = runCatching {
            GlanceAppWidgetManager(app).getAppWidgetId(glanceId)
        }.getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)

        val logId = parameters[LogIdKey]
            ?: appWidgetId.takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }
                ?.let { WidgetPrefs.getActiveTieFeedback(app, it)?.logId }

        if (logId != null) {
            runCatching { AppContainer.getInstance(app).knotRepository.untieKnot(logId) }
        }

        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            WidgetPrefs.clearTieFeedback(app, appWidgetId)
            WidgetFeedbackClearWorker.cancel(app, appWidgetId)
        }

        WidgetUpdater.updateAllWidgets(app)
        scheduleAutoSyncAfterWidgetChange(app)
    }

    companion object {
        val LogIdKey = ActionParameters.Key<String>("log_id")
    }
}

private suspend fun scheduleAutoSyncAfterWidgetChange(app: Context) {
    runCatching {
        val prefs = AppContainer.getInstance(app).preferencesRepository.getPreferences()
        if (prefs.isSignedIn && prefs.autoSyncEnabled) {
            // Wait slightly past the 10-second widget undo window before flushing to cloud.
            SyncWorker.enqueueOneTime(app, delaySeconds = 12L)
        }
    }
}

/**
 * Lightweight delayed worker that clears ephemeral quick-tie feedback after 10 seconds
 * and refreshes the target widget cleanly back to its resting layout.
 */
class WidgetFeedbackClearWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val appWidgetId = inputData.getInt(KEY_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            return Result.success()
        }
        val active = WidgetPrefs.getActiveTieFeedback(applicationContext, appWidgetId)
        // Only clear if already expired (or within 1s tolerance of expiry) so a rapid second tie isn't cleared early.
        if (active == null || active.expiresAtMillis <= System.currentTimeMillis() + 1_000L) {
            WidgetPrefs.clearTieFeedback(applicationContext, appWidgetId)
            WidgetUpdater.updateWidget(applicationContext, appWidgetId)
        }
        return Result.success()
    }

    companion object {
        private const val KEY_WIDGET_ID = "app_widget_id"
        private fun uniqueWorkName(appWidgetId: Int) = "knotit_widget_feedback_clear_$appWidgetId"

        fun schedule(context: Context, appWidgetId: Int, delayMs: Long = WidgetQuickTieAction.FEEDBACK_DURATION_MS) {
            val request = OneTimeWorkRequestBuilder<WidgetFeedbackClearWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf(KEY_WIDGET_ID to appWidgetId))
                .build()
            runCatching {
                WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                    uniqueWorkName(appWidgetId),
                    ExistingWorkPolicy.REPLACE,
                    request,
                )
            }
        }

        fun cancel(context: Context, appWidgetId: Int) {
            runCatching {
                WorkManager.getInstance(context.applicationContext)
                    .cancelUniqueWork(uniqueWorkName(appWidgetId))
            }
        }
    }
}
