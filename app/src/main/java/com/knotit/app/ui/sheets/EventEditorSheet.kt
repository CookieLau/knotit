package com.knotit.app.ui.sheets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.knotit.app.core.theme.KnotPalette
import com.knotit.app.core.theme.KnotTheme
import com.knotit.app.data.local.EventEntity
import com.knotit.app.data.repository.ChildEventInput
import com.knotit.app.data.repository.KnotRepository
import com.knotit.app.domain.CadenceType
import com.knotit.app.domain.ColorAllocator
import com.knotit.app.ui.components.EventColorPicker
import com.knotit.app.ui.components.KnotBottomSheet
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

private data class SubEventDraft(
    val key: String,
    val existingId: String? = null,
    val name: String = "",
    val colorKey: String = "",
)

private data class EventEditorSnapshot(
    val name: String,
    val colorKey: String,
    val cadence: CadenceType,
    val threshold: String,
    val anchor: String,
    val advance: String,
    val reminder: Boolean,
    val subEvents: List<SubEventDraft>,
)

/**
 * Create / edit a 1st-level (`parentId == null`) or 2nd-level event.
 *
 * - Explicit primary confirmation button (`确认创建` / `确认保存`).
 * - Scrim tap, swipe down, or Back cancels (with unsaved-changes confirmation when modified).
 * - For top-level events, includes an inline expandable **子项** section so users can add/edit
 *   child items and persist them atomically with the parent event.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun EventEditorSheet(
    repository: KnotRepository,
    onDismiss: () -> Unit,
    eventId: String? = null,
    parentId: String? = null,
) {
    val colors = KnotTheme.colors
    val typography = KnotTheme.typography
    val scope = rememberCoroutineScope()

    var existing by remember { mutableStateOf<EventEntity?>(null) }
    var allEventColors by remember { mutableStateOf<List<String>>(emptyList()) }
    var ready by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var colorKey by remember { mutableStateOf("") }
    var cadence by remember { mutableStateOf(if (parentId != null) CadenceType.INHERIT else CadenceType.CONTINUOUS) }
    var threshold by remember { mutableStateOf("") }
    var anchor by remember { mutableStateOf("") }
    var advance by remember { mutableStateOf("") }
    var reminder by remember { mutableStateOf(false) }
    var effectiveParentId by remember { mutableStateOf(parentId) }

    var subEventDrafts by remember { mutableStateOf<List<SubEventDraft>>(emptyList()) }
    var removedChildIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var subEventsExpanded by remember { mutableStateOf(true) }
    var pickingColorForSubKey by remember { mutableStateOf<String?>(null) }

    var initialSnapshot by remember { mutableStateOf<EventEditorSnapshot?>(null) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(eventId, parentId) {
        ready = false
        val all = repository.getAllActiveEvents()
        allEventColors = all.map { it.colorKey }
        if (eventId != null) {
            val loadedEvent = repository.getEventById(eventId)
            if (loadedEvent != null) {
                existing = loadedEvent
                effectiveParentId = loadedEvent.parentId
                name = loadedEvent.name
                colorKey = loadedEvent.colorKey
                cadence = CadenceType.fromString(loadedEvent.cadenceType)
                threshold = loadedEvent.thresholdDays?.toString().orEmpty()
                anchor = loadedEvent.anchorDate.orEmpty()
                advance = if (loadedEvent.remindAdvanceDays > 0) loadedEvent.remindAdvanceDays.toString() else ""
                reminder = loadedEvent.reminderEnabled

                val loadedChildren = if (loadedEvent.parentId == null) {
                    repository.getChildEvents(loadedEvent.id).map { child ->
                        SubEventDraft(
                            key = child.id,
                            existingId = child.id,
                            name = child.name,
                            colorKey = child.colorKey,
                        )
                    }
                } else {
                    emptyList()
                }
                subEventDrafts = loadedChildren
                removedChildIds = emptySet()
                subEventsExpanded = loadedChildren.isNotEmpty()
            }
        } else {
            existing = null
            effectiveParentId = parentId
            name = ""
            colorKey = ColorAllocator.allocateNext(allEventColors)
            cadence = if (parentId != null) CadenceType.INHERIT else CadenceType.CONTINUOUS
            threshold = ""
            anchor = ""
            advance = ""
            reminder = false
            subEventDrafts = emptyList()
            removedChildIds = emptySet()
            subEventsExpanded = true
        }
        initialSnapshot = EventEditorSnapshot(
            name = name,
            colorKey = colorKey,
            cadence = cadence,
            threshold = threshold,
            anchor = anchor,
            advance = advance,
            reminder = reminder,
            subEvents = subEventDrafts,
        )
        ready = true
    }

    val isChild = effectiveParentId != null
    val cadenceOptions = if (isChild) {
        listOf(CadenceType.INHERIT, CadenceType.CONTINUOUS, CadenceType.PERIODIC, CadenceType.OBSERVATION, CadenceType.ANNIVERSARY)
    } else {
        listOf(CadenceType.CONTINUOUS, CadenceType.PERIODIC, CadenceType.OBSERVATION, CadenceType.ANNIVERSARY)
    }

    val hasUnsavedChanges = ready && initialSnapshot?.let { snap ->
        name != snap.name ||
            colorKey != snap.colorKey ||
            cadence != snap.cadence ||
            threshold != snap.threshold ||
            anchor != snap.anchor ||
            advance != snap.advance ||
            reminder != snap.reminder ||
            subEventDrafts != snap.subEvents ||
            removedChildIds.isNotEmpty()
    } == true

    val currentHasUnsaved by rememberUpdatedState(hasUnsavedChanges)
    val currentIsSaving by rememberUpdatedState(isSaving)

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target ->
            if (target == SheetValue.Hidden) {
                if (currentIsSaving) return@rememberModalBottomSheetState false
                if (currentHasUnsaved) {
                    showDiscardConfirm = true
                    return@rememberModalBottomSheetState false
                }
            }
            true
        },
    )

    fun requestCancel() {
        if (isSaving) return
        if (hasUnsavedChanges) {
            showDiscardConfirm = true
        } else {
            onDismiss()
        }
    }

    fun parsedAnchor(): String? {
        val t = anchor.trim()
        return if (Regex("\\d{2}-\\d{2}").matches(t) || Regex("\\d{4}-\\d{2}-\\d{2}").matches(t)) t else null
    }

    fun confirmAndSave() {
        if (isSaving || !ready || name.isBlank()) return
        isSaving = true
        scope.launch {
            val saved = runCatching {
                withContext(NonCancellable) {
                    val th = threshold.trim().toIntOrNull()?.coerceAtLeast(1)
                        ?: when (cadence) {
                            CadenceType.CONTINUOUS -> 2
                            CadenceType.PERIODIC -> 30
                            else -> null
                        }
                    val adv = advance.trim().toIntOrNull()?.coerceAtLeast(0) ?: 0
                    val thFinal = if (cadence == CadenceType.CONTINUOUS || cadence == CadenceType.PERIODIC) th else null
                    val childInputs = subEventDrafts
                        .filter { it.name.isNotBlank() }
                        .map { ChildEventInput(existingId = it.existingId, name = it.name, colorKey = it.colorKey) }
                    val e = existing
                    if (e == null) {
                        if (!isChild) {
                            repository.createEventWithChildren(
                                name = name,
                                colorKey = colorKey.ifBlank { null },
                                cadenceType = cadence,
                                thresholdDays = thFinal,
                                anchorDate = if (cadence == CadenceType.ANNIVERSARY) parsedAnchor() else null,
                                remindAdvanceDays = adv,
                                reminderEnabled = reminder,
                                children = childInputs,
                            )
                        } else {
                            repository.createEvent(
                                name = name,
                                parentId = effectiveParentId,
                                colorKey = colorKey.ifBlank { null },
                                cadenceType = cadence,
                                thresholdDays = thFinal,
                                anchorDate = if (cadence == CadenceType.ANNIVERSARY) parsedAnchor() else null,
                                remindAdvanceDays = adv,
                                reminderEnabled = reminder,
                            )
                        }
                    } else {
                        val updatedParent = e.copy(
                            name = name,
                            colorKey = colorKey.ifBlank { e.colorKey },
                            cadenceType = cadence.wireValue,
                            thresholdDays = thFinal,
                            anchorDate = if (cadence == CadenceType.ANNIVERSARY) parsedAnchor() else null,
                            remindAdvanceDays = adv,
                            reminderEnabled = reminder,
                        )
                        if (!isChild) {
                            repository.updateEventWithChildren(
                                event = updatedParent,
                                children = childInputs,
                                removedChildIds = removedChildIds,
                            )
                        } else {
                            repository.updateEvent(updatedParent)
                        }
                    }
                }
            }.isSuccess
            isSaving = false
            if (saved) {
                onDismiss()
            }
        }
    }

    val accentColor = KnotPalette.colorFor(colorKey, colors.isDark)

    KnotBottomSheet(
        onDismissRequest = { requestCancel() },
        sheetState = sheetState,
    ) {
        if (!ready) {
            Spacer(Modifier.height(160.dp))
            return@KnotBottomSheet
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = when {
                        existing != null -> if (isChild) "编辑子项" else "编辑事项"
                        isChild -> "新建子项"
                        else -> "新增事项"
                    },
                    style = typography.sectionTitle,
                    color = colors.textPrimary,
                )
                Text(
                    text = "取消",
                    style = typography.bodySmall,
                    color = colors.textMuted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = !isSaving) { requestCancel() }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }

            SoftTextField(
                value = name,
                onValueChange = { name = it.take(20) },
                placeholder = if (isChild) "例如：胸部训练" else "例如：健身",
            )

            SheetLabel("颜色")
            EventColorPicker(
                selectedColorKey = colorKey,
                onSelectColorKey = { colorKey = it },
                showNames = false,
            )

            SheetLabel("节律")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                cadenceOptions.forEach { type ->
                    SoftChip(
                        text = type.displayNameZh,
                        selected = cadence == type,
                        accent = accentColor,
                        onClick = { cadence = type },
                    )
                }
            }

            when (cadence) {
                CadenceType.CONTINUOUS -> SoftTextField(
                    value = threshold,
                    onValueChange = { threshold = it.filter(Char::isDigit).take(3) },
                    placeholder = "断签阈值（天，默认 2）",
                    keyboardType = KeyboardType.Number,
                )
                CadenceType.PERIODIC -> SoftTextField(
                    value = threshold,
                    onValueChange = { threshold = it.filter(Char::isDigit).take(3) },
                    placeholder = "周期天数（默认 30）",
                    keyboardType = KeyboardType.Number,
                )
                CadenceType.ANNIVERSARY -> {
                    SoftTextField(
                        value = anchor,
                        onValueChange = { anchor = it.filter { c -> c.isDigit() || c == '-' }.take(10) },
                        placeholder = "锚点日期 MM-DD 或 YYYY-MM-DD",
                    )
                    SoftTextField(
                        value = advance,
                        onValueChange = { advance = it.filter(Char::isDigit).take(2) },
                        placeholder = "提前提醒天数（默认 0）",
                        keyboardType = KeyboardType.Number,
                    )
                }
                else -> Unit
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("到期提醒", style = typography.body, color = colors.textPrimary, modifier = Modifier.weight(1f))
                Switch(checked = reminder, onCheckedChange = { reminder = it })
            }

            // 2nd-level sub-events section for 1st-level events
            if (!isChild) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.textPrimary.copy(alpha = 0.035f))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { subEventsExpanded = !subEventsExpanded }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "子项",
                                style = typography.body,
                                color = colors.textPrimary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (subEventDrafts.isEmpty()) "可选" else "${subEventDrafts.size} 项",
                                style = typography.caption,
                                color = colors.textMuted,
                            )
                        }
                        Text(
                            text = if (subEventsExpanded) "收起" else "展开",
                            style = typography.caption,
                            color = colors.textSecondary,
                        )
                    }

                    AnimatedVisibility(visible = subEventsExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            subEventDrafts.forEach { draft ->
                                val draftColor = KnotPalette.colorFor(draft.colorKey, colors.isDark)
                                val isPickingColor = pickingColorForSubKey == draft.key

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .border(
                                                    width = if (isPickingColor) 1.8.dp else 1.dp,
                                                    color = if (isPickingColor) draftColor else colors.cardHairline,
                                                    shape = CircleShape,
                                                )
                                                .clickable {
                                                    pickingColorForSubKey = if (isPickingColor) null else draft.key
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clip(CircleShape)
                                                    .background(draftColor),
                                            )
                                        }

                                        SoftTextField(
                                            value = draft.name,
                                            onValueChange = { updatedText ->
                                                val limited = updatedText.take(20)
                                                subEventDrafts = subEventDrafts.map { item ->
                                                    if (item.key == draft.key) item.copy(name = limited) else item
                                                }
                                            },
                                            placeholder = "子项名称，如：胸部训练",
                                            modifier = Modifier.weight(1f),
                                        )

                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .clickable {
                                                    if (draft.existingId != null) {
                                                        removedChildIds = removedChildIds + draft.existingId
                                                    }
                                                    if (pickingColorForSubKey == draft.key) {
                                                        pickingColorForSubKey = null
                                                    }
                                                    subEventDrafts = subEventDrafts.filterNot { it.key == draft.key }
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text("×", style = typography.body, color = colors.textMuted)
                                        }
                                    }

                                    AnimatedVisibility(visible = isPickingColor) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(colors.surfaceSheet)
                                                .padding(horizontal = 8.dp, vertical = 8.dp),
                                        ) {
                                            EventColorPicker(
                                                selectedColorKey = draft.colorKey,
                                                onSelectColorKey = { picked ->
                                                    subEventDrafts = subEventDrafts.map { item ->
                                                        if (item.key == draft.key) item.copy(colorKey = picked) else item
                                                    }
                                                    pickingColorForSubKey = null
                                                },
                                                showNames = false,
                                            )
                                        }
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.textPrimary.copy(alpha = 0.05f))
                                    .clickable {
                                        val usedColors = buildList {
                                            addAll(allEventColors)
                                            if (colorKey.isNotBlank()) add(colorKey)
                                            addAll(subEventDrafts.map { it.colorKey })
                                        }
                                        val nextColor = ColorAllocator.allocateNext(usedColors)
                                        val newKey = UUID.randomUUID().toString()
                                        subEventDrafts = subEventDrafts + SubEventDraft(
                                            key = newKey,
                                            existingId = null,
                                            name = "",
                                            colorKey = nextColor,
                                        )
                                    }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "+ 添加子项",
                                    style = typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(2.dp))

            SheetPrimaryButton(
                text = if (existing == null) "确认创建" else "确认保存",
                enabled = name.isNotBlank() && !isSaving,
                accent = accentColor,
                onClick = { confirmAndSave() },
            )

            if (existing != null) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isChild) "删除此子项" else "删除此事项",
                        style = typography.bodySmall,
                        color = colors.sealRed,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !isSaving) { confirmDelete = true }
                            .padding(vertical = 8.dp, horizontal = 14.dp),
                    )
                }
            }
        }
    }

    if (showDiscardConfirm) {
        SheetDiscardDialog(
            onContinueEditing = { showDiscardConfirm = false },
            onDiscard = {
                showDiscardConfirm = false
                onDismiss()
            },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除「${existing?.name.orEmpty()}」？") },
            text = { Text(if (isChild) "该子项的所有记录将一并删除。" else "该事项、其子项及所有记录将一并删除。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    val id = existing?.id ?: return@TextButton
                    isSaving = true
                    scope.launch {
                        withContext(NonCancellable) {
                            repository.deleteEvent(id)
                        }
                        isSaving = false
                        onDismiss()
                    }
                }) { Text("删除", color = colors.sealRed) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("保留") }
            },
        )
    }
}
