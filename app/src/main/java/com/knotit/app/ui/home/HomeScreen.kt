package com.knotit.app.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.knotit.app.core.canvas.WeekRopeCanvas
import com.knotit.app.core.theme.HeroWatermarkBackground
import com.knotit.app.core.theme.KnotPalette
import com.knotit.app.core.theme.KnotTheme
import com.knotit.app.data.local.EventEntity
import com.knotit.app.domain.NarrativePrompt
import com.knotit.app.ui.components.SoftPaperCard
import com.knotit.app.ui.components.UndoKnotToast
import com.knotit.app.ui.sheets.EventEditorSheet
import com.knotit.app.ui.sheets.LogDetailSheet
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

private data class EditorRequest(val eventId: String?, val parentId: String?)

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    contentBottomPadding: Dp = 24.dp,
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.factory(LocalContext.current)),
) {
    val colors = KnotTheme.colors
    val typography = KnotTheme.typography
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val toast by viewModel.toast.collectAsStateWithLifecycle()
    var expandedEventId by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    var editor by remember { mutableStateOf<EditorRequest?>(null) }
    var detailLogId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteEvent by remember { mutableStateOf<EventEntity?>(null) }

    // Local reorderable card list synced with Room state, supporting long-press drag-to-reorder
    var displayCards by remember { mutableStateOf(state.cards) }
    var draggingEventId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(state.cards, draggingEventId) {
        if (draggingEventId == null) {
            displayCards = state.cards
        }
    }

    // Generous ~30% screen height Hero Banner that smoothly shrinks & disappears on scroll
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val expandedHeroContentHeight = (screenHeightDp * 0.30f).dp.coerceIn(220.dp, 300.dp)
    val compactBarContentHeight = 56.dp
    val density = LocalDensity.current
    val statusBarTopDp = WindowInsets.safeDrawing
        .only(WindowInsetsSides.Top)
        .asPaddingValues()
        .calculateTopPadding()
    val defaultHeroTotalHeightPx = with(density) { (statusBarTopDp + expandedHeroContentHeight).toPx() }
    val compactTotalHeightPx = with(density) { (statusBarTopDp + compactBarContentHeight).toPx() }
    var measuredHeroHeightPx by remember(defaultHeroTotalHeightPx) {
        mutableFloatStateOf(defaultHeroTotalHeightPx)
    }
    val collapseRangePx = (measuredHeroHeightPx - compactTotalHeightPx).coerceAtLeast(1f)

    val bannerScrollPx by remember(collapseRangePx) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex == 0) {
                listState.firstVisibleItemScrollOffset.toFloat().coerceAtMost(collapseRangePx)
            } else {
                collapseRangePx
            }
        }
    }
    val collapseProgress by remember(collapseRangePx) {
        derivedStateOf { (bannerScrollPx / collapseRangePx).coerceIn(0f, 1f) }
    }
    val compactHeaderAlpha = ((collapseProgress - 0.55f) / 0.45f).coerceIn(0f, 1f)

    val dateSubtitle = remember(state.today) {
        val weekday = state.today.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.CHINA)
        "${state.today.monthValue}月${state.today.dayOfMonth}日 · $weekday"
    }

    Box(modifier = modifier.fillMaxSize().background(colors.bgPrimary)) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { offset ->
                            val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                val key = item.key as? String
                                key != null &&
                                    key != "hero_banner" &&
                                    key != "empty_state" &&
                                    offset.y.toInt() in item.offset..(item.offset + item.size)
                            }
                            if (hit != null) {
                                draggingEventId = hit.key as String
                                dragOffsetY = 0f
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        },
                        onDrag = { change, dragAmount ->
                            val activeId = draggingEventId ?: return@detectDragGesturesAfterLongPress
                            change.consume()
                            dragOffsetY += dragAmount.y

                            val currentIdx = displayCards.indexOfFirst { it.event.id == activeId }
                            if (currentIdx < 0) return@detectDragGesturesAfterLongPress

                            val currentItemInfo = listState.layoutInfo.visibleItemsInfo
                                .firstOrNull { it.key == activeId }
                            if (currentItemInfo != null) {
                                val draggedCenter = currentItemInfo.offset + currentItemInfo.size / 2f + dragOffsetY
                                val targetInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                    val k = info.key as? String
                                    k != null &&
                                        k != activeId &&
                                        k != "hero_banner" &&
                                        k != "empty_state" &&
                                        draggedCenter.toInt() in info.offset..(info.offset + info.size)
                                }
                                if (targetInfo != null) {
                                    val targetIdx = displayCards.indexOfFirst { it.event.id == targetInfo.key }
                                    if (targetIdx in displayCards.indices && targetIdx != currentIdx) {
                                        val mutable = displayCards.toMutableList()
                                        val moved = mutable.removeAt(currentIdx)
                                        mutable.add(targetIdx, moved)
                                        displayCards = mutable
                                        dragOffsetY += (currentItemInfo.offset - targetInfo.offset)
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }

                                // Auto-scroll near top/bottom viewport edges while dragging
                                val viewportStart = listState.layoutInfo.viewportStartOffset
                                val viewportEnd = listState.layoutInfo.viewportEndOffset
                                val draggedTop = currentItemInfo.offset + dragOffsetY
                                val draggedBottom = draggedTop + currentItemInfo.size
                                when {
                                    draggedTop < viewportStart + 140 -> scope.launch { listState.scrollBy(-18f) }
                                    draggedBottom > viewportEnd - 180 -> scope.launch { listState.scrollBy(18f) }
                                }
                            }
                        },
                        onDragEnd = {
                            if (draggingEventId != null) {
                                val orderedIds = displayCards.map { it.event.id }
                                draggingEventId = null
                                dragOffsetY = 0f
                                viewModel.reorder(orderedIds)
                            }
                        },
                        onDragCancel = {
                            draggingEventId = null
                            dragOffsetY = 0f
                            displayCards = state.cards
                        },
                    )
                },
            contentPadding = PaddingValues(bottom = contentBottomPadding + 72.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "hero_banner") {
                HeroWatermarkBackground(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { size ->
                            if (size.height > 0) measuredHeroHeightPx = size.height.toFloat()
                        },
                    scrollOffsetPx = bannerScrollPx,
                    collapseProgress = collapseProgress,
                ) {
                    HeroPager(
                        today = state.today,
                        prompts = state.prompts,
                        onResolve = viewModel::resolvePending,
                        onTie = viewModel::tie,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = statusBarTopDp + expandedHeroContentHeight)
                            .graphicsLayer {
                                alpha = (1f - collapseProgress * 1.45f).coerceIn(0f, 1f)
                                val scale = 1f - collapseProgress * 0.05f
                                scaleX = scale
                                scaleY = scale
                                translationY = bannerScrollPx * 0.24f
                            }
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                            )
                            .padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 28.dp),
                    )
                }
            }

            if (state.loaded && state.cards.isEmpty()) {
                item(key = "empty_state") {
                    EmptyState(
                        onNew = { editor = EditorRequest(null, null) },
                    )
                }
            }

            items(displayCards, key = { it.event.id }) { card ->
                val isExpanded = expandedEventId == card.event.id
                val isDragging = draggingEventId == card.event.id
                EventCard(
                    card = card,
                    state = state,
                    expanded = isExpanded,
                    isDragging = isDragging,
                    onToggle = {
                        expandedEventId = if (isExpanded) null else card.event.id
                    },
                    onTie = viewModel::tie,
                    onEdit = { editor = EditorRequest(it.id, null) },
                    onDelete = { pendingDeleteEvent = it },
                    onAddChild = { editor = EditorRequest(null, card.event.id) },
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .zIndex(if (isDragging) 5f else 0f)
                        .graphicsLayer {
                            if (isDragging) {
                                translationY = dragOffsetY
                                scaleX = 1.02f
                                scaleY = 1.02f
                                alpha = 0.96f
                            }
                        },
                )
            }
        }

        // Compact top header bar that smoothly fades in as the Hero Banner collapses away
        if (compactHeaderAlpha > 0.01f) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .graphicsLayer { alpha = compactHeaderAlpha }
                    .background(colors.bgPrimary.copy(alpha = 0.96f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                        )
                        .height(compactBarContentHeight)
                        .then(
                            if (compactHeaderAlpha > 0.5f) {
                                Modifier.clickable {
                                    scope.launch { listState.animateScrollToItem(0) }
                                }
                            } else {
                                Modifier
                            }
                        )
                        .padding(start = 20.dp, end = 68.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "结绳记",
                        style = typography.cardTitle,
                        color = colors.textPrimary,
                        maxLines = 1,
                    )
                    Text(
                        text = dateSubtitle,
                        style = typography.caption,
                        color = colors.textMuted,
                        maxLines = 1,
                    )
                }
                HorizontalDivider(
                    thickness = 0.6.dp,
                    color = colors.textPrimary.copy(alpha = 0.06f),
                )
            }
        }

        // Pinned top-right '+' add button — always accessible regardless of banner collapse state
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.End)
                )
                .padding(top = 8.dp, end = 16.dp)
                .size(40.dp)
                .clip(CircleShape)
                .background(colors.surfaceSheet.copy(alpha = 0.90f))
                .border(
                    width = 0.8.dp,
                    color = colors.textPrimary.copy(alpha = 0.06f),
                    shape = CircleShape,
                )
                .clickable { editor = EditorRequest(null, null) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "新增事项",
                tint = colors.textPrimary,
                modifier = Modifier.size(20.dp),
            )
        }

        UndoKnotToast(
            state = toast,
            onUndo = viewModel::undoToast,
            onDismiss = viewModel::dismissToast,
            onAddDetails = {
                val id = viewModel.toastController.lastTiedLogId
                viewModel.dismissToast()
                detailLogId = id
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = contentBottomPadding),
        )
    }

    editor?.let { req ->
        EventEditorSheet(
            repository = viewModel.repository,
            eventId = req.eventId,
            parentId = req.parentId,
            onDismiss = { editor = null },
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
    pendingDeleteEvent?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteEvent = null },
            title = { Text("删除「${target.name}」？") },
            text = {
                Text(
                    if (target.parentId != null) "该子项的所有记录将一并删除。"
                    else "该事项、其子项及所有记录将一并删除。"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteEvent = null
                        if (expandedEventId == target.id) expandedEventId = null
                        viewModel.deleteEvent(target.id)
                    }
                ) {
                    Text("删除", color = colors.sealRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteEvent = null }) {
                    Text("保留")
                }
            },
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Hero
// ---------------------------------------------------------------------------------------------

@Composable
private fun HeroPager(
    today: LocalDate,
    prompts: List<NarrativePrompt>,
    onResolve: (String, String) -> Unit,
    onTie: (EventEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KnotTheme.colors
    val typography = KnotTheme.typography
    val hour = remember { LocalTime.now().hour }
    val greeting = when (hour) {
        in 5..10 -> "早安"
        in 11..13 -> "午安"
        in 14..18 -> "下午好"
        else -> "晚安"
    }
    val dateLabel = remember(today) {
        val weekday = today.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.CHINA)
        "${today.monthValue}月${today.dayOfMonth}日 · $weekday"
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 52.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = dateLabel,
                style = typography.caption.copy(
                    fontSize = 12.sp,
                    letterSpacing = 0.8.sp,
                ),
                color = colors.textMuted,
            )
            Text(
                text = greeting,
                style = typography.heroGreeting.copy(
                    fontSize = 28.sp,
                    lineHeight = 36.sp,
                ),
                color = colors.textPrimary,
            )
        }

        Spacer(Modifier.height(18.dp))

        if (prompts.isEmpty()) {
            Spacer(Modifier.height(64.dp))
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val pagerState = rememberPagerState(pageCount = { prompts.size })
                HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth()) { page ->
                    PromptPage(prompts[page], onResolve, onTie)
                }
                if (prompts.size > 1) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        repeat(prompts.size) { i ->
                            val selected = i == pagerState.currentPage
                            val dotWidth by animateDpAsState(
                                targetValue = if (selected) 16.dp else 5.dp,
                                label = "hero_pager_dot",
                            )
                            Box(
                                Modifier
                                    .height(5.dp)
                                    .width(dotWidth)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) colors.textPrimary.copy(alpha = 0.55f)
                                        else colors.textPrimary.copy(alpha = 0.16f)
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PromptPage(
    prompt: NarrativePrompt,
    onResolve: (String, String) -> Unit,
    onTie: (EventEntity) -> Unit,
) {
    val colors = KnotTheme.colors
    val typography = KnotTheme.typography
    Column(
        modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = prompt.message,
            style = typography.heroNarrative.copy(
                fontSize = 16.5.sp,
                lineHeight = 26.sp,
            ),
            color = colors.textPrimary.copy(alpha = 0.90f),
        )
        when (prompt) {
            is NarrativePrompt.PendingSubSelection -> FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                prompt.childOptions.forEach { child ->
                    HomePill(
                        text = child.name,
                        accent = KnotPalette.colorFor(child.colorKey, colors.isDark),
                        height = 32.dp,
                        onClick = { onResolve(prompt.logId, child.id) },
                    )
                }
                HomePill(
                    text = "仅记为${prompt.parentEvent.name}",
                    accent = colors.textPrimary,
                    height = 32.dp,
                    showDot = false,
                    onClick = { onResolve(prompt.logId, prompt.parentEvent.id) },
                )
            }
            is NarrativePrompt.ReminderDue -> TieButton(
                label = "系一结",
                accent = KnotPalette.colorFor(prompt.event.colorKey, colors.isDark),
                onClick = { onTie(prompt.event) },
            )
            else -> Unit
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Cards
// ---------------------------------------------------------------------------------------------

@Composable
fun TieButton(
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 34.dp,
) {
    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(accent.copy(alpha = 0.18f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = KnotTheme.typography.bodySmall.copy(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = KnotTheme.colors.textPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun HomePill(
    text: String,
    accent: Color,
    height: Dp,
    onClick: () -> Unit,
    showDot: Boolean = true,
) {
    val colors = KnotTheme.colors
    Row(
        modifier = Modifier
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(colors.textPrimary.copy(alpha = 0.05f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (showDot) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.85f))
            )
        }
        Text(
            text = text,
            style = if (height >= 36.dp) {
                KnotTheme.typography.sectionTitle.copy(fontSize = 13.5.sp)
            } else {
                KnotTheme.typography.bodySmall.copy(fontSize = 12.5.sp)
            },
            color = colors.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun EventCard(
    card: EventCardState,
    state: HomeUiState,
    expanded: Boolean,
    isDragging: Boolean,
    onToggle: () -> Unit,
    onTie: (EventEntity) -> Unit,
    onEdit: (EventEntity) -> Unit,
    onDelete: (EventEntity) -> Unit,
    onAddChild: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KnotTheme.colors
    val typography = KnotTheme.typography
    val accent = KnotPalette.colorFor(card.event.colorKey, colors.isDark)
    val slots = remember(card.weekRollup, state.weekStart, state.weekStartDay, colors.isDark, state.today) {
        KnotVisualMapper.weekSlots(state.weekStart, card.weekRollup, state.weekStartDay, colors.isDark, state.today)
    }

    Box(
        modifier = modifier
            .then(
                if (isDragging) {
                    Modifier.shadow(
                        elevation = 10.dp,
                        shape = RoundedCornerShape(20.dp),
                        ambientColor = colors.textPrimary.copy(alpha = 0.14f),
                        spotColor = colors.textPrimary.copy(alpha = 0.18f),
                    )
                } else {
                    Modifier
                }
            )
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onToggle),
    ) {
        SoftPaperCard(modifier = Modifier.fillMaxWidth().animateContentSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(accent))
                Spacer(Modifier.width(10.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = card.event.name,
                            style = typography.cardTitle,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (card.children.isNotEmpty()) {
                            Text(
                                text = if (expanded) "${card.children.size}项 ▴" else "${card.children.size}项 ▾",
                                style = typography.caption,
                                color = colors.textMuted,
                                maxLines = 1,
                            )
                        }
                    }
                    Text(
                        text = card.status,
                        style = typography.bodySmall,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(10.dp))
                TieButton("系结", accent, onClick = { onTie(card.event) })
            }
            Spacer(Modifier.height(12.dp))
            WeekRopeCanvas(slots = slots, showHeader = false, backgroundColor = Color.Transparent)

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.textPrimary.copy(alpha = 0.04f))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    card.children.forEachIndexed { idx, child ->
                        val childAccent = KnotPalette.colorFor(child.event.colorKey, colors.isDark)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onEdit(child.event) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(9.dp).clip(CircleShape).background(childAccent))
                            Spacer(Modifier.width(10.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(1.dp),
                            ) {
                                Text(
                                    text = child.event.name,
                                    style = typography.body,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = child.status,
                                    style = typography.caption,
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            TieButton("系结", childAccent, onClick = { onTie(child.event) }, height = 30.dp)
                        }
                        if (idx < card.children.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = colors.cardHairline,
                            )
                        }
                    }
                    if (card.children.isNotEmpty()) {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = colors.cardHairline,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onAddChild)
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                text = "+ 添加子项",
                                style = typography.bodySmall.copy(fontSize = 12.5.sp),
                                color = colors.textSecondary,
                                maxLines = 1,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable { onEdit(card.event) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "编辑事项",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable { onDelete(card.event) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "删除事项",
                                tint = colors.sealRed.copy(alpha = 0.85f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Empty state
// ---------------------------------------------------------------------------------------------

@Composable
private fun EmptyState(onNew: () -> Unit) {
    val colors = KnotTheme.colors
    val typography = KnotTheme.typography
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("时光绳已清空", style = typography.sectionTitle, color = colors.textPrimary)
        Text("点击右上角「+」随时开启新事项", style = typography.bodySmall, color = colors.textMuted)
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .height(44.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(colors.textPrimary.copy(alpha = 0.05f))
                .clickable(onClick = onNew)
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "+ 新增事项",
                style = typography.body.copy(fontWeight = FontWeight.Medium),
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
    }
}
