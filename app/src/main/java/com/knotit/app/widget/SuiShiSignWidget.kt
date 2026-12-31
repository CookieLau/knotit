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
import com.knotit.app.domain.CadenceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class SuiShiFocalDisplay(
    val topLabel: String?,
    val bigNumber: String?,
    val bigUnit: String?,
    val bigText: String?,
    val bottomStatus: String,
)

/** 2×2 岁时签 */
class SuiShiSignWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Single
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetId = runCatching { appWidgetIdOf(context, id) }.getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)
        val initialEventId = WidgetPrefs.getEventId(context, widgetId)
        val initialSnap = initialEventId?.let { runCatching { WidgetData.load(context, it) }.getOrNull() }
        val initialDark = initialSnap?.isDark ?: runCatching { WidgetData.isDark(context) }.getOrDefault(false)
        val initialFeedback = if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            WidgetPrefs.getActiveTieFeedback(context, widgetId)
        } else null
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

            val bitmap = remember(displaySnap, isDark, isDemo) {
                runCatching {
                    val ropeCount = when {
                        isDemo -> 1
                        displaySnap.todayCount > 0 -> displaySnap.todayCount
                        displaySnap.totalLogs > 0 -> 1
                        else -> 0
                    }
                    WidgetBitmapRenderer.renderSuiShiSignRope(
                        widthPx = (40 * renderDensity).toInt(),
                        heightPx = (30 * renderDensity).toInt(),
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
        val focal = resolveFocalDisplay(snap, isDemo)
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
                modifier = GlanceModifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                // Top row: crisp event title + compact hanging hemp-knot badge
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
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
                    if (bitmap != null) {
                        Spacer(GlanceModifier.width(4.dp))
                        Image(
                            provider = ImageProvider(bitmap),
                            contentDescription = null,
                            modifier = GlanceModifier.width(38.dp).height(28.dp),
                            contentScale = ContentScale.Fit,
                        )
                    }
                }

                // Center focal block: contextual label + big serif metric (never a bare "0 天")
                Column(
                    modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!focal.topLabel.isNullOrBlank()) {
                        Text(
                            text = focal.topLabel,
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(colors.textSecondary),
                                fontSize = 11.sp,
                            ),
                        )
                        Spacer(GlanceModifier.height(1.dp))
                    }
                    if (focal.bigNumber != null) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = focal.bigNumber,
                                maxLines = 1,
                                style = TextStyle(
                                    color = ColorProvider(colors.textPrimary),
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 30.sp,
                                ),
                            )
                            if (!focal.bigUnit.isNullOrEmpty()) {
                                Text(
                                    text = focal.bigUnit,
                                    maxLines = 1,
                                    modifier = GlanceModifier.padding(bottom = 3.dp),
                                    style = TextStyle(
                                        color = ColorProvider(colors.textSecondary),
                                        fontSize = 12.sp,
                                    ),
                                )
                            }
                        }
                    } else if (!focal.bigText.isNullOrBlank()) {
                        Text(
                            text = focal.bigText,
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(colors.textPrimary),
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp,
                            ),
                        )
                    }
                }

                // Bottom row: instant feedback + undo OR secondary status + 「系」 stamp
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (feedback != null) {
                        Text(
                            text = "已系 ✓",
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight(),
                            style = TextStyle(
                                color = ColorProvider(colors.sealRed),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                            ),
                        )
                        Spacer(GlanceModifier.width(4.dp))
                        UndoPillButton(
                            logId = feedback.logId,
                            colors = colors,
                            compact = true,
                        )
                    } else {
                        Text(
                            text = focal.bottomStatus,
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight(),
                            style = TextStyle(
                                color = ColorProvider(if (isDemo) colors.textMuted else colors.textSecondary),
                                fontSize = 11.sp,
                            ),
                        )
                        if (!isDemo && snap.canTie) {
                            Spacer(GlanceModifier.width(6.dp))
                            StampButton(
                                eventId = snap.eventId,
                                eventName = snap.name,
                                colors = colors,
                                sizeDp = 34,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun resolveFocalDisplay(snap: WidgetSnapshot, isDemo: Boolean): SuiShiFocalDisplay {
        if (isDemo) {
            return SuiShiFocalDisplay(
                topLabel = "已连续",
                bigNumber = "6",
                bigUnit = " 天",
                bigText = null,
                bottomStatus = "点击配置事项",
            )
        }

        val monthStat = "本月 ${snap.monthKnotCount} 结"

        if (snap.cadenceType == CadenceType.ANNIVERSARY) {
            val until = snap.daysUntilNextAnniversary
            val since = snap.daysSinceAnchor
            return when {
                until == 0 -> SuiShiFocalDisplay(
                    topLabel = "岁时佳期",
                    bigNumber = null,
                    bigUnit = null,
                    bigText = "纪念日当日",
                    bottomStatus = since?.let { "已相伴 $it 天" } ?: "今日纪念日",
                )
                until != null -> SuiShiFocalDisplay(
                    topLabel = "距纪念日",
                    bigNumber = until.toString(),
                    bigUnit = " 天",
                    bigText = null,
                    bottomStatus = since?.let { "已相伴 $it 天" } ?: "静候佳期",
                )
                else -> SuiShiFocalDisplay(
                    topLabel = "纪念日",
                    bigNumber = null,
                    bigUnit = null,
                    bigText = "未设日期",
                    bottomStatus = "点击设置日期",
                )
            }
        }

        if (snap.totalLogs == 0 || snap.daysCount == null) {
            return SuiShiFocalDisplay(
                topLabel = null,
                bigNumber = null,
                bigUnit = null,
                bigText = "尚未系结",
                bottomStatus = "轻点右下系首结",
            )
        }

        val days = snap.daysCount
        if (days == 0) {
            return when (snap.cadenceType) {
                CadenceType.CONTINUOUS, CadenceType.INHERIT -> {
                    val streak = snap.currentStreak.coerceAtLeast(1)
                    SuiShiFocalDisplay(
                        topLabel = "已连续",
                        bigNumber = streak.toString(),
                        bigUnit = " 天",
                        bigText = null,
                        bottomStatus = "今日已系 · $monthStat",
                    )
                }
                CadenceType.PERIODIC -> SuiShiFocalDisplay(
                    topLabel = null,
                    bigNumber = null,
                    bigUnit = null,
                    bigText = "今日已系",
                    bottomStatus = snap.remainingDays?.let { "距下次 $it 天" } ?: monthStat,
                )
                CadenceType.OBSERVATION -> SuiShiFocalDisplay(
                    topLabel = null,
                    bigNumber = null,
                    bigUnit = null,
                    bigText = "今日有记",
                    bottomStatus = monthStat,
                )
                CadenceType.ANNIVERSARY -> SuiShiFocalDisplay(
                    topLabel = "纪念日",
                    bigNumber = null,
                    bigUnit = null,
                    bigText = "今日有记",
                    bottomStatus = monthStat,
                )
            }
        }

        // days > 0
        return when (snap.cadenceType) {
            CadenceType.CONTINUOUS, CadenceType.INHERIT -> {
                if (snap.currentStreak > 0) {
                    SuiShiFocalDisplay(
                        topLabel = "已连续",
                        bigNumber = snap.currentStreak.toString(),
                        bigUnit = " 天",
                        bigText = null,
                        bottomStatus = "距上次 $days 天",
                    )
                } else {
                    SuiShiFocalDisplay(
                        topLabel = "距上次",
                        bigNumber = days.toString(),
                        bigUnit = " 天",
                        bigText = null,
                        bottomStatus = monthStat,
                    )
                }
            }
            CadenceType.PERIODIC -> {
                val overdue = snap.overdueDays
                val remaining = snap.remainingDays
                when {
                    overdue != null && overdue > 0 -> SuiShiFocalDisplay(
                        topLabel = "已超期",
                        bigNumber = overdue.toString(),
                        bigUnit = " 天",
                        bigText = null,
                        bottomStatus = "距上次 $days 天",
                    )
                    remaining == 0 -> SuiShiFocalDisplay(
                        topLabel = "距上次 $days 天",
                        bigNumber = null,
                        bigUnit = null,
                        bigText = "今日到期",
                        bottomStatus = monthStat,
                    )
                    else -> SuiShiFocalDisplay(
                        topLabel = "距上次",
                        bigNumber = days.toString(),
                        bigUnit = " 天",
                        bigText = null,
                        bottomStatus = remaining?.let { "距到期 $it 天" } ?: monthStat,
                    )
                }
            }
            CadenceType.OBSERVATION -> SuiShiFocalDisplay(
                topLabel = "平安度过",
                bigNumber = days.toString(),
                bigUnit = " 天",
                bigText = null,
                bottomStatus = monthStat,
            )
            CadenceType.ANNIVERSARY -> SuiShiFocalDisplay(
                topLabel = "距上次",
                bigNumber = days.toString(),
                bigUnit = " 天",
                bigText = null,
                bottomStatus = monthStat,
            )
        }
    }
}

class SuiShiSignWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SuiShiSignWidget()
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach {
            WidgetFeedbackClearWorker.cancel(context, it)
            WidgetPrefs.remove(context, it)
            WidgetRenderCache.remove(it)
        }
        super.onDeleted(context, appWidgetIds)
    }
}
