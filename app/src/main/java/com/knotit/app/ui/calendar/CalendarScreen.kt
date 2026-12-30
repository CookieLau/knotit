package com.knotit.app.ui.calendar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.knotit.app.core.canvas.MonthMeanderRopeCanvas
import com.knotit.app.core.canvas.WeekRopeCanvas
import com.knotit.app.core.canvas.YearBeadMonthCard
import com.knotit.app.core.theme.KnotPalette
import com.knotit.app.core.theme.KnotTheme
import com.knotit.app.data.local.WeekStartDay
import com.knotit.app.domain.DailyRollup
import com.knotit.app.domain.RollupAggregator
import com.knotit.app.ui.components.SoftPaperCard
import com.knotit.app.ui.components.UndoKnotToast
import com.knotit.app.ui.home.KnotVisualMapper
import com.knotit.app.ui.sheets.DayLogsSheet
import com.knotit.app.ui.sheets.LogDetailSheet
import com.knotit.app.ui.sheets.SoftChip
import java.time.LocalDate
import java.time.YearMonth

private data class DayRequest(val date: LocalDate, val eventIds: Set<String>)
private data class BackfillRequest(val date: LocalDate, val eventId: String)

private fun Modifier.swipeNavigate(onPrev: () -> Unit, onNext: () -> Unit): Modifier =
    this.pointerInput(Unit) {
        var total = 0f
        detectHorizontalDragGestures(
            onDragStart = { total = 0f },
            onDragEnd = {
                if (total > 110f) onPrev() else if (total < -110f) onNext()
            },
            onHorizontalDrag = { _, delta -> total += delta },
        )
    }

@Composable
fun CalendarScreen(
    modifier: Modifier = Modifier,
    contentBottomPadding: Dp = 24.dp,
    viewModel: CalendarViewModel = viewModel(factory = CalendarViewModel.factory(LocalContext.current)),
) {
    val colors = KnotTheme.colors
    val typography = KnotTheme.typography
    val data by viewModel.data.collectAsStateWithLifecycle()
    val toast by viewModel.toast.collectAsStateWithLifecycle()
    val weekStartDay = data.weekStartDay
    val today = LocalDate.now()

    var dayRequest by remember { mutableStateOf<DayRequest?>(null) }
    var backfill by remember { mutableStateOf<BackfillRequest?>(null) }
    var detailLogId by remember { mutableStateOf<String?>(null) }

    val tops = remember(data.events) { data.events.filter { it.parentId == null }.sortedBy { it.sortOrder } }
    val selParent = tops.firstOrNull { it.id == viewModel.filterParentId } ?: tops.firstOrNull()
    val selChild = data.events.firstOrNull { it.id == viewModel.filterChildId && it.parentId == selParent?.id }
    val away = viewModel.isAwayFromToday(weekStartDay)

    val onPrev = rememberUpdatedState { viewModel.step(-1) }
    val onNext = rememberUpdatedState { viewModel.step(1) }

    Box(modifier = modifier.fillMaxSize().background(colors.bgPrimary)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar (background flush to top edge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.bgHeroTop)
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val title = when (viewModel.mode) {
                    CalendarMode.WEEK -> {
                        val ws = KnotVisualMapper.weekStartOf(viewModel.weekAnchor, weekStartDay)
                        "${ws.year}年${ws.monthValue}月"
                    }
                    CalendarMode.MONTH -> "${viewModel.month.year}年${viewModel.month.monthValue}月"
                    CalendarMode.YEAR -> "${viewModel.year}年"
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = away) { viewModel.jumpToToday() },
                ) {
                    Text(title, style = typography.screenTitle, color = colors.textPrimary)
                    if (away) Text("点按回到今天", style = typography.caption, color = colors.textMuted)
                }
                ModeSwitcher(viewModel.mode, viewModel::selectMode)
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .swipeNavigate({ onPrev.value() }, { onNext.value() }),
            ) {
                when (viewModel.mode) {
                    CalendarMode.WEEK -> WeekBody(
                        viewModel = viewModel,
                        data = data,
                        tops = tops,
                        today = today,
                        bottomPadding = contentBottomPadding,
                        onDay = { date, ev, hasKnots ->
                            val family = (listOf(ev.id) + data.events.filter { it.parentId == ev.id }.map { it.id }).toSet()
                            if (hasKnots) dayRequest = DayRequest(date, family)
                            else if (!date.isAfter(today)) backfill = BackfillRequest(date, ev.id)
                        },
                    )
                    CalendarMode.MONTH, CalendarMode.YEAR -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = contentBottomPadding + 72.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (selParent == null) {
                            EmptyHint()
                        } else {
                            FilterBar(
                                tops = tops,
                                children = data.events.filter { it.parentId == selParent.id }.sortedBy { it.sortOrder },
                                selParent = selParent.id,
                                selChild = selChild?.id,
                                onParent = viewModel::selectParent,
                                onChild = viewModel::selectChild,
                            )
                            val targetEvent = selChild ?: selParent
                            val rollup: Map<String, DailyRollup> = remember(data, selParent.id, selChild?.id) {
                                if (selChild != null) RollupAggregator.rollupForSingleEvent(selChild.id, data.events, data.logs)
                                else RollupAggregator.rollupForParent(selParent.id, data.events, data.logs)
                            }
                            val familyIds = remember(data.events, selParent.id, selChild?.id) {
                                if (selChild != null) setOf(selChild.id)
                                else (listOf(selParent.id) + data.events.filter { it.parentId == selParent.id }.map { it.id }).toSet()
                            }
                            if (viewModel.mode == CalendarMode.MONTH) {
                                MonthBody(
                                    ym = viewModel.month,
                                    rollup = rollup,
                                    weekStartDay = weekStartDay,
                                    today = today,
                                    onPrev = { viewModel.step(-1) },
                                    onNext = { viewModel.step(1) },
                                    onDay = { date, hasKnots ->
                                        if (hasKnots) dayRequest = DayRequest(date, familyIds)
                                        else if (!date.isAfter(today)) backfill = BackfillRequest(date, targetEvent.id)
                                    },
                                )
                            } else {
                                YearBody(
                                    year = viewModel.year,
                                    rollup = rollup,
                                    weekStartDay = weekStartDay,
                                    today = today,
                                    accent = KnotPalette.colorFor(targetEvent.colorKey, colors.isDark),
                                    onPrev = { viewModel.step(-1) },
                                    onNext = { viewModel.step(1) },
                                    onMonth = viewModel::openMonthFromYear,
                                )
                            }
                        }
                    }
                }
            }
        }

        UndoKnotToast(
            state = toast,
            onUndo = { viewModel.toastController.undo() },
            onDismiss = { viewModel.toastController.dismiss() },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = contentBottomPadding),
        )
    }

    dayRequest?.let { req ->
        DayLogsSheet(
            date = req.date,
            repository = viewModel.repository,
            photoCompressor = viewModel.photoCompressor,
            eventIds = req.eventIds,
            onDismiss = { dayRequest = null },
            onUntieLog = { log ->
                val name = data.events.firstOrNull { it.id == log.eventId }?.name.orEmpty()
                viewModel.toastController.untie(log, name)
            },
        )
    }
    backfill?.let { req ->
        LogDetailSheet(
            repository = viewModel.repository,
            photoCompressor = viewModel.photoCompressor,
            newEventId = req.eventId,
            newDate = req.date,
            onDismiss = { backfill = null },
        )
    }
    detailLogId?.let { id ->
        LogDetailSheet(
            repository = viewModel.repository,
            photoCompressor = viewModel.photoCompressor,
            logId = id,
            onDismiss = { detailLogId = null },
        )
    }
}

@Composable
private fun ModeSwitcher(mode: CalendarMode, onSelect: (CalendarMode) -> Unit) {
    val colors = KnotTheme.colors
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.textPrimary.copy(alpha = 0.05f))
            .padding(3.dp),
    ) {
        CalendarMode.entries.forEach { m ->
            val selected = m == mode
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (selected) colors.surfaceCard else Color.Transparent)
                    .clickable { onSelect(m) }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    m.label,
                    style = KnotTheme.typography.bodySmall,
                    color = if (selected) colors.textPrimary else colors.textMuted,
                )
            }
        }
    }
}

@Composable
private fun EmptyHint() {
    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
        Text("先在首页新增一个结绳事件吧", style = KnotTheme.typography.body, color = KnotTheme.colors.textMuted)
    }
}

@Composable
private fun NavRow(title: String, onPrev: () -> Unit, onNext: () -> Unit, modifier: Modifier = Modifier) {
    val colors = KnotTheme.colors
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            "‹", style = KnotTheme.typography.screenTitle, color = colors.textSecondary,
            modifier = Modifier.clip(CircleShape).clickable(onClick = onPrev).padding(horizontal = 14.dp, vertical = 2.dp),
        )
        Text(title, style = KnotTheme.typography.sectionTitle, color = colors.textPrimary, textAlign = TextAlign.Center)
        Text(
            "›", style = KnotTheme.typography.screenTitle, color = colors.textSecondary,
            modifier = Modifier.clip(CircleShape).clickable(onClick = onNext).padding(horizontal = 14.dp, vertical = 2.dp),
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Week
// ---------------------------------------------------------------------------------------------

private val CardHorizontalPadding = 12.dp
private val ScreenHorizontalPadding = 16.dp

@Composable
private fun WeekBody(
    viewModel: CalendarViewModel,
    data: CalendarData,
    tops: List<com.knotit.app.data.local.EventEntity>,
    today: LocalDate,
    bottomPadding: Dp,
    onDay: (LocalDate, com.knotit.app.data.local.EventEntity, Boolean) -> Unit,
) {
    val colors = KnotTheme.colors
    val typography = KnotTheme.typography
    val start = data.weekStartDay
    val weekStart = KnotVisualMapper.weekStartOf(viewModel.weekAnchor, start)
    val labels = KnotVisualMapper.weekdayLabels(start)

    Column(modifier = Modifier.fillMaxSize()) {
        val weekEnd = weekStart.plusDays(6)
        NavRow(
            title = "${weekStart.monthValue}月${weekStart.dayOfMonth}日 – ${weekEnd.monthValue}月${weekEnd.dayOfMonth}日",
            onPrev = { viewModel.step(-1) },
            onNext = { viewModel.step(1) },
        )
        // Fixed 7-column strip: same horizontal inset as the card rope canvas below (pixel-aligned).
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ScreenHorizontalPadding + CardHorizontalPadding)
                .padding(top = 6.dp, bottom = 10.dp),
        ) {
            for (i in 0 until 7) {
                val d = weekStart.plusDays(i.toLong())
                val isToday = d == today
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(labels[i], style = typography.calendarWeekday, color = colors.textMuted)
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (isToday) colors.textPrimary else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            d.dayOfMonth.toString(),
                            style = typography.calendarDigit,
                            color = if (isToday) colors.bgPrimary else colors.textSecondary,
                        )
                    }
                }
            }
        }

        if (tops.isEmpty()) {
            EmptyHint()
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = ScreenHorizontalPadding, end = ScreenHorizontalPadding,
                    bottom = bottomPadding + 72.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(tops, key = { it.id }) { ev ->
                    val rollup = remember(data, ev.id) { RollupAggregator.rollupForParent(ev.id, data.events, data.logs) }
                    val slots = remember(rollup, weekStart, start, colors.isDark) {
                        KnotVisualMapper.weekSlots(weekStart, rollup, start, colors.isDark, today)
                    }
                    val weekCount = slots.sumOf { it.knot?.count ?: 0 }
                    SoftPaperCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = CardHorizontalPadding, vertical = 14.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(11.dp).clip(CircleShape)
                                    .background(KnotPalette.colorFor(ev.colorKey, colors.isDark))
                            )
                            Spacer(Modifier.size(10.dp))
                            Text(ev.name, style = typography.cardTitle, color = colors.textPrimary, modifier = Modifier.weight(1f))
                            Text("本周 $weekCount 结", style = typography.caption, color = colors.textMuted)
                        }
                        Spacer(Modifier.height(10.dp))
                        WeekRopeCanvas(
                            slots = slots,
                            showHeader = false,
                            backgroundColor = Color.Transparent,
                            onDayClick = { ds ->
                                val date = LocalDate.parse(ds)
                                onDay(date, ev, (rollup[ds]?.count ?: 0) > 0)
                            },
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Filter
// ---------------------------------------------------------------------------------------------

@Composable
private fun FilterBar(
    tops: List<com.knotit.app.data.local.EventEntity>,
    children: List<com.knotit.app.data.local.EventEntity>,
    selParent: String,
    selChild: String?,
    onParent: (String) -> Unit,
    onChild: (String?) -> Unit,
) {
    val colors = KnotTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            tops.forEach {
                SoftChip(
                    text = it.name,
                    selected = it.id == selParent,
                    accent = KnotPalette.colorFor(it.colorKey, colors.isDark),
                    onClick = { onParent(it.id) },
                )
            }
        }
        AnimatedVisibility(
            visible = children.isNotEmpty(),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.textPrimary.copy(alpha = 0.04f))
                    .horizontalScroll(rememberScrollState())
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SoftChip("全部", selChild == null, { onChild(null) })
                children.forEach {
                    SoftChip(
                        text = it.name,
                        selected = it.id == selChild,
                        accent = KnotPalette.colorFor(it.colorKey, colors.isDark),
                        onClick = { onChild(it.id) },
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Month / Year
// ---------------------------------------------------------------------------------------------

@Composable
private fun MonthBody(
    ym: YearMonth,
    rollup: Map<String, DailyRollup>,
    weekStartDay: WeekStartDay,
    today: LocalDate,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onDay: (LocalDate, Boolean) -> Unit,
) {
    val colors = KnotTheme.colors
    NavRow("${ym.year}年 ${ym.monthValue}月", onPrev, onNext)
    val cells = remember(ym, rollup, weekStartDay, colors.isDark) {
        KnotVisualMapper.monthCells(ym, rollup, weekStartDay, colors.isDark, today)
    }
    SoftPaperCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        MonthMeanderRopeCanvas(
            cells = cells,
            weekdayLabels = KnotVisualMapper.weekdayLabels(weekStartDay),
            backgroundColor = Color.Transparent,
            onDayClick = { ds, hasKnots -> onDay(LocalDate.parse(ds), hasKnots) },
        )
    }
}

@Composable
private fun YearBody(
    year: Int,
    rollup: Map<String, DailyRollup>,
    weekStartDay: WeekStartDay,
    today: LocalDate,
    accent: Color,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onMonth: (YearMonth) -> Unit,
) {
    val colors = KnotTheme.colors
    NavRow("${year}年", onPrev, onNext)
    val lastMonth = if (year == today.year) today.monthValue else 12
    val months = (1..lastMonth).toList()
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        months.chunked(3).forEach { rowMonths ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                rowMonths.forEach { m ->
                    val ym = YearMonth.of(year, m)
                    val cells = remember(ym, rollup, weekStartDay, colors.isDark) {
                        KnotVisualMapper.monthCells(ym, rollup, weekStartDay, colors.isDark, today)
                    }
                    YearBeadMonthCard(
                        monthTitle = "${m}月",
                        cells = cells,
                        accentColor = accent,
                        modifier = Modifier.weight(1f),
                        onClick = { onMonth(ym) },
                    )
                }
                repeat(3 - rowMonths.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
