package com.knotit.app.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
import com.knotit.app.ui.sheets.SoftChip
import java.time.LocalTime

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
    val expanded = remember { mutableStateMapOf<String, Boolean>() }

    var editor by remember { mutableStateOf<EditorRequest?>(null) }
    var detailLogId by remember { mutableStateOf<String?>(null) }

    Box(modifier = modifier.fillMaxSize().background(colors.bgPrimary)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = contentBottomPadding + 72.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                HeroWatermarkBackground(modifier = Modifier.fillMaxWidth()) {
                    HeroPager(
                        prompts = state.prompts,
                        onResolve = viewModel::resolvePending,
                        onTie = viewModel::tie,
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                            )
                            .padding(horizontal = 20.dp, vertical = 20.dp),
                    )
                }
            }

            if (state.loaded && state.cards.isEmpty()) {
                item { EmptyState(onTemplate = viewModel::addTemplate, onNew = { editor = EditorRequest(null, null) }) }
            }

            items(state.cards, key = { it.event.id }) { card ->
                val isExpanded = expanded[card.event.id] == true
                EventCard(
                    card = card,
                    state = state,
                    expanded = isExpanded,
                    onToggle = { if (card.children.isNotEmpty()) expanded[card.event.id] = !isExpanded },
                    onTie = viewModel::tie,
                    onEdit = { editor = EditorRequest(it.id, null) },
                    onAddChild = { editor = EditorRequest(null, card.event.id) },
                    onMove = viewModel::move,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            if (state.cards.isNotEmpty()) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "+ 新增结绳事件",
                            style = typography.body,
                            color = colors.textSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.textPrimary.copy(alpha = 0.05f))
                                .clickable { editor = EditorRequest(null, null) }
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                        )
                    }
                }
            }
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
}

// ---------------------------------------------------------------------------------------------
// Hero
// ---------------------------------------------------------------------------------------------

@Composable
private fun HeroPager(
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
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(greeting, style = typography.heroGreeting, color = colors.textSecondary)
        if (prompts.isEmpty()) {
            Spacer(Modifier.height(64.dp))
        } else {
            val pagerState = rememberPagerState(pageCount = { prompts.size })
            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth()) { page ->
                PromptPage(prompts[page], onResolve, onTie)
            }
            if (prompts.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(prompts.size) { i ->
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (i == pagerState.currentPage) colors.textPrimary.copy(alpha = 0.6f)
                                    else colors.textPrimary.copy(alpha = 0.15f)
                                )
                        )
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
        Text(prompt.message, style = typography.heroNarrative, color = colors.textPrimary)
        when (prompt) {
            is NarrativePrompt.PendingSubSelection -> FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                prompt.childOptions.forEach { child ->
                    SoftChip(
                        text = child.name,
                        selected = false,
                        accent = KnotPalette.colorFor(child.colorKey, colors.isDark),
                        onClick = { onResolve(prompt.logId, child.id) },
                    )
                }
                SoftChip(
                    text = "仅记为${prompt.parentEvent.name}",
                    selected = false,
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
fun TieButton(label: String, accent: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(accent.copy(alpha = 0.18f))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = KnotTheme.typography.bodySmall, color = KnotTheme.colors.textPrimary)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EventCard(
    card: EventCardState,
    state: HomeUiState,
    expanded: Boolean,
    onToggle: () -> Unit,
    onTie: (EventEntity) -> Unit,
    onEdit: (EventEntity) -> Unit,
    onAddChild: () -> Unit,
    onMove: (EventEntity, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KnotTheme.colors
    val typography = KnotTheme.typography
    val accent = KnotPalette.colorFor(card.event.colorKey, colors.isDark)
    var menuOpen by remember { mutableStateOf(false) }
    val slots = remember(card.weekRollup, state.weekStart, state.weekStartDay, colors.isDark) {
        KnotVisualMapper.weekSlots(state.weekStart, card.weekRollup, state.weekStartDay, colors.isDark, state.today)
    }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .combinedClickable(onClick = onToggle, onLongClick = { menuOpen = true })
        ) {
            SoftPaperCard(modifier = Modifier.fillMaxWidth().animateContentSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(accent))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(card.event.name, style = typography.cardTitle, color = colors.textPrimary, maxLines = 1)
                        Text(card.status, style = typography.bodySmall, color = colors.textMuted, maxLines = 1)
                    }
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
                        card.children.forEach { child ->
                            val childAccent = KnotPalette.colorFor(child.event.colorKey, colors.isDark)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(onClick = {}, onLongClick = { onEdit(child.event) })
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(9.dp).clip(CircleShape).background(childAccent))
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(child.event.name, style = typography.body, color = colors.textPrimary, maxLines = 1)
                                    Text(child.status, style = typography.caption, color = colors.textMuted, maxLines = 1)
                                }
                                TieButton("系结", childAccent, onClick = { onTie(child.event) })
                            }
                        }
                        Text(
                            text = "+ 添加二级事件",
                            style = typography.caption,
                            color = colors.textMuted,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onAddChild)
                                .padding(vertical = 8.dp),
                        )
                    }
                }
            }
        }

        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(text = { Text("编辑") }, onClick = { menuOpen = false; onEdit(card.event) })
            DropdownMenuItem(text = { Text("添加二级事件") }, onClick = { menuOpen = false; onAddChild() })
            DropdownMenuItem(text = { Text("上移") }, onClick = { menuOpen = false; onMove(card.event, -1) })
            DropdownMenuItem(text = { Text("下移") }, onClick = { menuOpen = false; onMove(card.event, 1) })
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Empty state
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyState(onTemplate: (StarterTemplate) -> Unit, onNew: () -> Unit) {
    val colors = KnotTheme.colors
    val typography = KnotTheme.typography
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("一根空绳，等你系上第一结", style = typography.sectionTitle, color = colors.textPrimary)
        Text("挑一个模板快速开始，或自己新建", style = typography.bodySmall, color = colors.textMuted)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SoftChip("健身", false, { onTemplate(StarterTemplate.FITNESS) })
            SoftChip("生病/过敏", false, { onTemplate(StarterTemplate.SICK) })
            SoftChip("生活/换猫砂", false, { onTemplate(StarterTemplate.LIFE) })
            SoftChip("伴侣/纪念日", false, { onTemplate(StarterTemplate.PARTNER) })
        }
        Text(
            text = "+ 新增结绳事件",
            style = typography.body,
            color = colors.textSecondary,
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(colors.textPrimary.copy(alpha = 0.05f))
                .clickable(onClick = onNew)
                .padding(horizontal = 24.dp, vertical = 12.dp),
        )
    }
}
