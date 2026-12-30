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
import androidx.glance.layout.Box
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

/** 2×2 岁时签 */
class SuiShiSignWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Single
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetId = runCatching { appWidgetIdOf(context, id) }.getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)
        val initialEventId = WidgetPrefs.getEventId(context, widgetId)
        val initialSnap = initialEventId?.let { runCatching { WidgetData.load(context, it) }.getOrNull() }
        val initialDark = initialSnap?.isDark ?: runCatching { WidgetData.isDark(context) }.getOrDefault(false)
        val renderDensity = context.resources.displayMetrics.density.coerceIn(1f, 3f)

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

            val bitmap = remember(displaySnap, isDark, isDemo) {
                runCatching {
                    val ropeCount = when {
                        isDemo -> 1
                        displaySnap.todayCount > 0 -> displaySnap.todayCount
                        displaySnap.daysCount != null -> 1
                        else -> 0
                    }
                    WidgetBitmapRenderer.renderSuiShiSignRope(
                        widthPx = (60 * renderDensity).toInt(),
                        heightPx = (36 * renderDensity).toInt(),
                        density = renderDensity,
                        knotColorInt = displaySnap.knotColorInt,
                        isDark = isDark,
                        count = ropeCount,
                        hasPendingSubSelection = displaySnap.todayPending,
                        knotColorInts = displaySnap.todayColorInts.ifEmpty { listOf(displaySnap.knotColorInt) },
                        backgroundColorInt = null,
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
                else openAppAction(context, null, snap.eventId)
            )

        Box(modifier = root) {
            Column(
                modifier = GlanceModifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (bitmap != null) {
                    Image(
                        provider = ImageProvider(bitmap),
                        contentDescription = null,
                        modifier = GlanceModifier.width(60.dp).height(36.dp),
                        contentScale = ContentScale.Fit,
                    )
                }
                if (!isDemo && snap.daysCount == null) {
                    Spacer(GlanceModifier.height(4.dp))
                    Text(
                        text = "今日可系首结",
                        maxLines = 1,
                        style = TextStyle(
                            color = ColorProvider(colors.textPrimary),
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                        ),
                    )
                    Spacer(GlanceModifier.height(4.dp))
                } else {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = snap.daysCount?.toString() ?: "0",
                            style = TextStyle(
                                color = ColorProvider(colors.textPrimary),
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                fontSize = 32.sp,
                            ),
                        )
                        Text(
                            text = " 天",
                            style = TextStyle(color = ColorProvider(colors.textSecondary), fontSize = 12.sp),
                        )
                    }
                }
                Spacer(GlanceModifier.defaultWeight())
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            text = snap.name,
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(colors.textSecondary),
                                fontFamily = FontFamily.Serif,
                                fontSize = 13.sp,
                            ),
                        )
                        if (isDemo) {
                            Text(
                                text = "点击配置事件",
                                maxLines = 1,
                                style = TextStyle(
                                    color = ColorProvider(colors.textMuted),
                                    fontSize = 10.sp,
                                ),
                            )
                        }
                    }
                    if (!isDemo && snap.canTie) {
                        Spacer(GlanceModifier.width(4.dp))
                        StampButton(snap.eventId, colors, 32)
                    }
                }
            }
        }
    }
}

class SuiShiSignWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SuiShiSignWidget()
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach {
            WidgetPrefs.remove(context, it)
            WidgetRenderCache.remove(it)
        }
        super.onDeleted(context, appWidgetIds)
    }
}
