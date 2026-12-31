package com.knotit.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

internal object WidgetStateKeys {
    val RefreshNonce = longPreferencesKey("refresh_nonce")
    val EventId = stringPreferencesKey("event_id")
}

internal data class CachedWidgetState(
    val eventId: String?,
    val snapshot: WidgetSnapshot?,
    val isDark: Boolean,
    val nonce: Long,
    val feedback: WidgetTieFeedback? = null,
)

/**
 * In-memory snapshot cache shared between [WidgetUpdater] and active Glance sessions so that
 * recomposition inside `provideContent` renders fresh data on the very first frame without
 * waiting for the ~45-60s Glance SessionWorker idle timeout.
 */
internal object WidgetRenderCache {
    private val map = ConcurrentHashMap<Int, CachedWidgetState>()

    fun put(appWidgetId: Int, state: CachedWidgetState) {
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            map[appWidgetId] = state
        }
    }

    fun get(appWidgetId: Int): CachedWidgetState? = map[appWidgetId]

    fun remove(appWidgetId: Int) {
        map.remove(appWidgetId)
    }
}

object WidgetUpdater {

    /**
     * Synchronously pre-loads data, bumps Glance state nonce, and awaits the exact
     * `widget.update(app, glanceId)` for a single configured widget before returning.
     */
    suspend fun updateWidget(context: Context, appWidgetId: Int) {
        val app = context.applicationContext
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            updateAllWidgets(app)
            return
        }
        withContext(NonCancellable + Dispatchers.IO) {
            val manager = GlanceAppWidgetManager(app)
            val glanceId = runCatching { manager.getGlanceIdBy(appWidgetId) }.getOrNull()
            val widget = resolveWidgetForId(app, appWidgetId)
            if (glanceId != null && widget != null) {
                refreshSingle(app, widget, glanceId, appWidgetId)
            } else {
                updateAllWidgets(app)
            }
        }
    }

    /** Refreshes all 3 Glance widgets (after tie/untie, theme or week-start change, etc.). */
    suspend fun updateAllWidgets(context: Context) {
        val app = context.applicationContext
        withContext(NonCancellable + Dispatchers.IO) {
            val manager = GlanceAppWidgetManager(app)
            val widgets: List<GlanceAppWidget> = listOf(
                SuiShiSignWidget(),
                WeekRopeWidget(),
                MonthMeanderWidget(),
            )
            for (widget in widgets) {
                val ids = runCatching { manager.getGlanceIds(widget.javaClass) }.getOrDefault(emptyList())
                for (glanceId in ids) {
                    val appWidgetId = runCatching { manager.getAppWidgetId(glanceId) }
                        .getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)
                    refreshSingle(app, widget, glanceId, appWidgetId)
                }
            }
        }
    }

    private suspend fun refreshSingle(
        app: Context,
        widget: GlanceAppWidget,
        glanceId: GlanceId,
        appWidgetId: Int,
    ) {
        val eventId = if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            WidgetPrefs.getEventId(app, appWidgetId)
        } else null
        val snap = eventId?.let { runCatching { WidgetData.load(app, it) }.getOrNull() }
        val isDark = snap?.isDark ?: runCatching { WidgetData.isDark(app) }.getOrDefault(false)
        val feedback = if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            WidgetPrefs.getActiveTieFeedback(app, appWidgetId)
        } else null
        val nonce = System.nanoTime()

        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            WidgetRenderCache.put(
                appWidgetId,
                CachedWidgetState(
                    eventId = eventId,
                    snapshot = snap,
                    isDark = isDark,
                    nonce = nonce,
                    feedback = feedback,
                ),
            )
        }

        runCatching {
            updateAppWidgetState(app, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                prefs.toMutablePreferences().apply {
                    this[WidgetStateKeys.RefreshNonce] = nonce
                    this[WidgetStateKeys.EventId] = eventId.orEmpty()
                }
            }
        }
        runCatching { widget.update(app, glanceId) }
    }

    private fun resolveWidgetForId(app: Context, appWidgetId: Int): GlanceAppWidget? {
        val className = runCatching {
            AppWidgetManager.getInstance(app).getAppWidgetInfo(appWidgetId)?.provider?.className
        }.getOrNull()
        return when (className) {
            SuiShiSignWidgetReceiver::class.java.name -> SuiShiSignWidget()
            WeekRopeWidgetReceiver::class.java.name -> WeekRopeWidget()
            MonthMeanderWidgetReceiver::class.java.name -> MonthMeanderWidget()
            else -> null
        }
    }
}
