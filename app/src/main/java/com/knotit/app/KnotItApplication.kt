package com.knotit.app

import android.app.Application
import com.knotit.app.data.AppContainer
import com.knotit.app.data.remote.SyncResult
import com.knotit.app.widget.WidgetUpdater
import com.knotit.app.worker.ReminderWorker
import com.knotit.app.worker.SyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class KnotItApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        val container = AppContainer.getInstance(this)
        appScope.launch {
            runCatching {
                val prefs = container.preferencesRepository.getPreferences()
                if (prefs.autoSyncEnabled) {
                    SyncWorker.enqueuePeriodic(this@KnotItApplication)
                } else {
                    SyncWorker.cancelPeriodic(this@KnotItApplication)
                }
                if (prefs.remindersEnabled) {
                    ReminderWorker.scheduleDaily(
                        this@KnotItApplication, prefs.dailyReminderHour, prefs.dailyReminderMinute
                    )
                } else {
                    ReminderWorker.cancel(this@KnotItApplication)
                }
            }
        }

        // Automatic debounced cloud sync whenever local events, logs, or photos change.
        // Uses a 4-second debounce so the 3-second tie/untie undo completes first, and checks
        // `hasPendingChanges()` so remote pulls never re-trigger a sync loop.
        appScope.launch {
            combine(
                container.knotRepository.observeAllEvents(),
                container.knotRepository.observeAllLogs(),
                container.knotRepository.observeAllActivePhotos(),
            ) { events, logs, photos -> Triple(events, logs, photos) }
                .drop(1)
                .debounce(4_000L)
                .collect {
                    runCatching {
                        val prefs = container.preferencesRepository.getPreferences()
                        if (!prefs.isSignedIn || !prefs.autoSyncEnabled) return@runCatching
                        if (!container.authSyncManager.hasPendingChanges()) return@runCatching
                        when (val result = container.authSyncManager.syncNow()) {
                            is SyncResult.Success -> {
                                if (result.pulledEvents + result.pulledLogs + result.pulledPhotos > 0) {
                                    WidgetUpdater.updateAllWidgets(this@KnotItApplication)
                                }
                            }
                            is SyncResult.OfflineOrPaused -> {
                                // Queue a network-constrained worker so changes flush as soon as online.
                                SyncWorker.enqueueOneTime(this@KnotItApplication)
                            }
                            is SyncResult.Skipped -> Unit
                        }
                    }
                }
        }

        // Sync display name edits when signed in & auto-sync is enabled.
        appScope.launch {
            container.preferencesRepository.preferencesFlow
                .map { it.displayName }
                .distinctUntilChanged()
                .drop(1)
                .debounce(2_000L)
                .collect {
                    runCatching {
                        val prefs = container.preferencesRepository.getPreferences()
                        if (prefs.isSignedIn && prefs.autoSyncEnabled) {
                            container.authSyncManager.syncNow()
                        }
                    }
                }
        }
    }
}
