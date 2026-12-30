package com.knotit.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontFamily
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.knotit.app.core.canvas.WidgetBitmapRenderer
import com.knotit.app.core.theme.KnotColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 4×1 / 4×2 七日横绳 */
class WeekRopeWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Single
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetId = runCatching { appWidgetIdOf(context, id) }.getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)
        val initialEventId = WidgetPrefs.getEventId(context, widgetId)
        val initialSnap = initialEventId?.let { runCatching { WidgetData.load(context, it) }.getOrNull() }
        val initialDark = initialSnap?.isDark ?: runCatching { WidgetData.isDark(context) }.getOrDefault(false)
        val renderDensity = context.resources.displayMetrics.density.coerceIn(1f, 2.5f)

        provideContent {
            val prefs = currentState<Preferences>()
            val refreshNonce = prefs[WidgetStateKeys.RefreshNonce] ?: 0L
            val cached = WidgetRenderCache.get(widgetId)
            var reloadedState by remember { mutableStateOf<CachedWidgetState?>(null) }

            LaunchedEffect(refreshNonce) {
                if (refreshNonce != 0L && cached?.nonce != refreshNonce) {
                    val fresh = withContext(Dispatchers.IO) {
                        val eventId = WidgetPrefs.getEventId(context, widgetId)
                        val snap = eventId?.let { runCatching { WidgetData.load(context, it) }.getOrNull() }
                        val dark = snap?.isDark ?: runCatching { WidgetData.isDark(context) }.getOrDefault(false)
                        CachedWidgetState(eventId, snap, dark, refreshNonce)
                    }
                    WidgetRenderCache.put(widgetId, fresh)
                    reloadedState = fresh
                }
            }

            val activeCached = when {
                cached != null && (refreshNonce == 0L || cached.nonce == refreshNonce) -> cached
                reloadedState != null && reloadedState?.nonce == refreshNonce -> reloadedState
                else -> null
            }
            val boundSnap = if (activeCached != null) activeCached.snapshot else initialSnap
            val isDark = activeCached?.isDark ?: initialDark
            val isDemo = boundSnap == null
            val displaySnap = boundSnap ?: remember(isDark) { WidgetData.sampleSnapshot(isDark) }

            val bitmap = remember(displaySnap, isDark) {
                runCatching {
                    WidgetBitmapRenderer.renderWeekRopeBitmap(
                        widthPx = (280 * renderDensity).toInt(),
                        heightPx = (48 * renderDensity).toInt(),
                        density = renderDensity,
                        days = displaySnap.weekDays,
                        isDark = isDark,
                        showHeaders = true,
                        weekdayLabels = displaySnap.weekdayLabels,
                    )
                }.getOrNull()
            }

            Content(
                context = context,
                widgetId = widgetId,
                snap = displaySnap,
                isDemo = isDemo,
                bitmap = bitmap,
                colors = colorsFor(isDark),
            )
        }
    }

    @Composable
    private fun Content(
        context: Context,
        widgetId: Int,
        snap: WidgetSnapshot,
        isDemo: Boolean,
        bitmap: Bitmap?,
        colors: KnotColors,
    ) {
        val root = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(colors.surfaceCard))
            .cornerRadius(24.dp)
            .clickable(
                if (isDemo) configureAction(context, widgetId)
                else openAppAction(context, "calendar_week", snap.eventId)
            )

        val subtitle = when {
            isDemo -> "示例 · 点击配置事件"
            snap.daysCount == null && snap.todayCount == 0 -> "今日可系首结"
            else -> snap.statusText.ifBlank { "今日可系首结" }
        }

        Column(
            modifier = root.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        snap.name,
                        maxLines = 1,
                        style = TextStyle(
                            color = ColorProvider(colors.textPrimary),
                            fontFamily = FontFamily.Serif,
                            fontSize = 15.sp,
                        ),
                    )
                    Text(
                        subtitle,
                        maxLines = 1,
                        style = TextStyle(
                            color = ColorProvider(if (isDemo) colors.textMuted else colors.textSecondary),
                            fontSize = 11.sp,
                        ),
                    )
                }
                if (!isDemo && snap.canTie) {
                    StampButton(snap.eventId, colors, 34)
                }
            }
            Spacer(GlanceModifier.height(4.dp))
            if (bitmap != null) {
                Image(
                    provider = ImageProvider(bitmap),
                    contentDescription = null,
                    modifier = GlanceModifier.fillMaxWidth().height(48.dp),
                    contentScale = ContentScale.Fit,
                )
            }
        }
    }
}

class WeekRopeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeekRopeWidget()
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach {
            WidgetPrefs.remove(context, it)
            WidgetRenderCache.remove(it)
        }
        super.onDeleted(context, appWidgetIds)
    }
}
