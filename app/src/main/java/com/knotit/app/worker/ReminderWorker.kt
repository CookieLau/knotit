package com.knotit.app.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.knotit.app.data.AppContainer
import com.knotit.app.domain.CadenceCalculator
import com.knotit.app.domain.CadenceType
import com.knotit.app.domain.RollupAggregator
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

class ReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val container = AppContainer.getInstance(applicationContext)
        val prefs = container.preferencesRepository.getPreferences()
        if (!prefs.remindersEnabled) return Result.success()

        val allEvents = container.knotRepository.getAllActiveEvents()
        if (allEvents.isEmpty()) return Result.success()

        val allLogs = container.knotRepository.getAllActiveLogs()
        val eventsById = allEvents.associateBy { it.id }
        val today = LocalDate.now()

        val dueMessages = mutableListOf<String>()
        for (event in allEvents) {
            val parent = event.parentId?.let { eventsById[it] }
            val relevantLogs = if (event.parentId == null) {
                RollupAggregator.logsForParentCategory(event.id, allEvents, allLogs)
            } else {
                allLogs.filter { it.eventId == event.id }
            }
            val summary = CadenceCalculator.calculate(
                event = event,
                logs = relevantLogs,
                parent = parent,
                today = today
            )
            if (!summary.isDueForReminder) continue

            val line = when (summary.effectiveCadence) {
                CadenceType.PERIODIC -> "「${event.name}」距上次已 ${summary.daysSinceLast ?: 0} 天"
                CadenceType.CONTINUOUS, CadenceType.INHERIT -> "「${event.name}」已空档 ${summary.daysSinceLast ?: 0} 天"
                CadenceType.ANNIVERSARY -> {
                    val left = summary.daysUntilNextAnniversary ?: 0
                    if (left == 0) "今天是「${event.name}」" else "距「${event.name}」还有 $left 天"
                }
                CadenceType.OBSERVATION -> continue
            }
            dueMessages += line
        }

        if (dueMessages.isNotEmpty()) {
            postGentleNotification(dueMessages)
        }

        return Result.success()
    }

    private fun postGentleNotification(dueLines: List<String>) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "每日温和提醒到期或待续的事件绳结"
        }
        manager.createNotificationChannel(channel)

        val launchIntent = applicationContext.packageManager
            .getLaunchIntentForPackage(applicationContext.packageName)
            ?.apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }

        val pendingIntent = launchIntent?.let {
            PendingIntent.getActivity(
                applicationContext,
                NOTIFICATION_ID,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val title = if (dueLines.size == 1) {
            "结绳记 · 今日温和提醒"
        } else {
            "结绳记 · 有 ${dueLines.size} 项结绳待续"
        }
        val body = dueLines.joinToString("；")

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .apply {
                if (pendingIntent != null) setContentIntent(pendingIntent)
            }
            .build()

        manager.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        const val WORK_NAME = "knotit_daily_reminder"
        const val CHANNEL_ID = "knotit_daily_reminders"
        const val CHANNEL_NAME = "结绳温和提醒"
        const val NOTIFICATION_ID = 1001

        fun scheduleDaily(context: Context, hour: Int, minute: Int) {
            val now = ZonedDateTime.now()
            var nextRun = now
                .withHour(hour.coerceIn(0, 23))
                .withMinute(minute.coerceIn(0, 59))
                .withSecond(0)
                .withNano(0)
            if (!nextRun.isAfter(now)) {
                nextRun = nextRun.plusDays(1)
            }
            val initialDelayMinutes = Duration.between(now, nextRun).toMinutes().coerceAtLeast(1)

            val request = PeriodicWorkRequestBuilder<ReminderWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
        }
    }
}
