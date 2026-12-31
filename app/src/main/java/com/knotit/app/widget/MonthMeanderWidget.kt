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
import androidx.glance.LocalSize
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
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.knotit.app.core.canvas.WidgetBitmapRenderer
import com.knotit.app.core.theme.KnotColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import kotlin.math.sqrt

/** 4×2 / 4×3 旬月蜿蜒谱 */
class MonthMeanderWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetId = runCatching { appWidgetIdOf(context, id) }.getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)
        val initialEventId = WidgetPrefs.getEventId(context, widgetId)
        val initialSnap = initialEventId?.let { runCatching { WidgetData.load(context, it) }.getOrNull() }
        val initialDark = initialSnap?.isDark ?: runCatching { WidgetData.isDark(context) }.getOrDefault(false)
        val initialFeedback = if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            WidgetPrefs.getActiveTieFeedback(context, widgetId)
        } else null
        // Cap render density to 2.0f so ARGB_8888 bitmap (~788 KB) stays safely below RemoteViews 1 MB Binder limit.
        val renderDensity = context.resources.displayMetrics.density.coerceIn(1f, 2.0f)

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
                        val fb = if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                            WidgetPrefs.getActiveTieFeedback(context, widgetId)
                        } else null
                        CachedWidgetState(eventId, snap, dark, refreshNonce, fb)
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
            val activeFeedback = (if (activeCached != null) activeCached.feedback else initialFeedback)
                ?.takeIf { it.expiresAtMillis > System.currentTimeMillis() }
            val isDemo = boundSnap == null
            val displaySnap = boundSnap ?: remember(isDark) { WidgetData.sampleSnapshot(isDark) }

            val widgetSize = LocalSize.current
            val availWidthDp = (widgetSize.width.value - 24f).takeIf { it > 140f } ?: 320f
            val availHeightDp = (widgetSize.height.value - 52f).takeIf { it > 80f } ?: 132f
            // Dynamically cap render density so ARGB_8888 bitmap stays strictly <= 760 KB (< 1 MB Binder limit)
            // while matching the exact widget aspect ratio edge-to-edge with zero side gaps!
            val maxDensityByBytes = sqrt(760_000f / (4f * availWidthDp * availHeightDp))
            val effectiveDensity = minOf(renderDensity, maxDensityByBytes).coerceIn(1.0f, 2.2f)

            val bitmap = remember(displaySnap, isDark, availWidthDp.toInt(), availHeightDp.toInt()) {
                runCatching {
                    WidgetBitmapRenderer.renderMonthMeanderBitmap(
                        widthPx = (availWidthDp * effectiveDensity).toInt().coerceAtLeast(160),
                        heightPx = (availHeightDp * effectiveDensity).toInt().coerceAtLeast(96),
                        density = effectiveDensity,
                        cells = displaySnap.monthCells,
                        weekdayLabels = displaySnap.weekdayLabels,
                        isDark = isDark,
                    )
                }.getOrNull()
            }

            Content(
                context = context,
                widgetId = widgetId,
                snap = displaySnap,
                isDemo = isDemo,
                feedback = if (isDemo) null else activeFeedback,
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
        feedback: WidgetTieFeedback?,
        bitmap: Bitmap?,
        colors: KnotColors,
    ) {
        val root = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(colors.surfaceCard))
            .cornerRadius(24.dp)
            .clickable(
                if (isDemo) configureAction(context, widgetId)
                else openAppAction(context, "calendar_month", snap.eventId)
            )

        val rightMeta = when {
            isDemo -> "示例 · 点击配置事项"
            snap.monthKnotCount == 0 -> "${snap.monthNumber}月 · 尚未系结"
            else -> "${snap.monthNumber}月 · ${snap.monthKnotCount} 结"
        }

        Column(modifier = root.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = snap.name,
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight(),
                    style = TextStyle(
                        color = ColorProvider(colors.textPrimary),
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    ),
                )
                if (feedback != null) {
                    Spacer(GlanceModifier.width(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "已系一结 ✓",
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(colors.sealRed),
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                            ),
                        )
                        Spacer(GlanceModifier.width(6.dp))
                        UndoPillButton(
                            logId = feedback.logId,
                            colors = colors,
                            compact = true,
                        )
                    }
                } else {
                    Spacer(GlanceModifier.width(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = rightMeta,
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(if (isDemo) colors.textMuted else colors.textSecondary),
                                fontSize = 11.sp,
                            ),
                        )
                        if (!isDemo && snap.canTie) {
                            Spacer(GlanceModifier.width(8.dp))
                            StampButton(
                                eventId = snap.eventId,
                                eventName = snap.name,
                                colors = colors,
                                sizeDp = 30,
                            )
                        }
                    }
                }
            }
            Spacer(GlanceModifier.height(4.dp))
            if (bitmap != null) {
                Image(
                    provider = ImageProvider(bitmap),
                    contentDescription = null,
                    modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                    contentScale = ContentScale.Fit,
                )
            }
        }
    }
}

class MonthMeanderWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MonthMeanderWidget()
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach {
            WidgetFeedbackClearWorker.cancel(context, it)
            WidgetPrefs.remove(context, it)
            WidgetRenderCache.remove(it)
        }
        super.onDeleted(context, appWidgetIds)
    }
}
