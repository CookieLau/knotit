package com.knotit.app

import android.app.Application
import com.knotit.app.data.AppContainer
import com.knotit.app.worker.ReminderWorker
import com.knotit.app.worker.SyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class KnotItApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        val container = AppContainer.getInstance(this)
        runCatching { SyncWorker.enqueuePeriodic(this) }
        appScope.launch {
            runCatching {
                val prefs = container.preferencesRepository.getPreferences()
                if (prefs.remindersEnabled) {
                    ReminderWorker.scheduleDaily(
                        this@KnotItApplication, prefs.dailyReminderHour, prefs.dailyReminderMinute
                    )
                } else {
                    ReminderWorker.cancel(this@KnotItApplication)
                }
            }
        }
    }
}
