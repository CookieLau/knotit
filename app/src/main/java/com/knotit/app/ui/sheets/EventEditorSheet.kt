package com.knotit.app.ui.sheets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.knotit.app.core.theme.KnotPalette
import com.knotit.app.core.theme.KnotTheme
import com.knotit.app.data.local.EventEntity
import com.knotit.app.data.repository.KnotRepository
import com.knotit.app.domain.CadenceType
import com.knotit.app.domain.ColorAllocator
import com.knotit.app.ui.components.EventColorPicker
import com.knotit.app.ui.components.KnotBottomSheet
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Create / edit a 1st-level (parentId == null) or 2nd-level event.
 * Auto-saves on dismiss (blank name on create = discard). Delete asks for confirmation.
 */
@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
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
    var ready by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var colorKey by remember { mutableStateOf("") }
    var cadence by remember { mutableStateOf(if (parentId != null) CadenceType.INHERIT else CadenceType.CONTINUOUS) }
    var threshold by remember { mutableStateOf("") }
    var anchor by remember { mutableStateOf("") }
    var advance by remember { mutableStateOf("") }
    var reminder by remember { mutableStateOf(false) }
    var effectiveParentId by remember { mutableStateOf(parentId) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleted by remember { mutableStateOf(false) }

    LaunchedEffect(eventId) {
        val all = repository.getAllActiveEvents()
        if (eventId != null) {
            repository.getEventById(eventId)?.let { e ->
                existing = e
                effectiveParentId = e.parentId
                name = e.name
                colorKey = e.colorKey
                cadence = CadenceType.fromString(e.cadenceType)
                threshold = e.thresholdDays?.toString().orEmpty()
                anchor = e.anchorDate.orEmpty()
                advance = if (e.remindAdvanceDays > 0) e.remindAdvanceDays.toString() else ""
                reminder = e.reminderEnabled
            }
        } else {
            colorKey = ColorAllocator.allocateNext(all.map { it.colorKey })
        }
        ready = true
    }

    val isChild = effectiveParentId != null
    val cadenceOptions = if (isChild) {
        listOf(CadenceType.INHERIT, CadenceType.CONTINUOUS, CadenceType.PERIODIC, CadenceType.OBSERVATION, CadenceType.ANNIVERSARY)
    } else {
        listOf(CadenceType.CONTINUOUS, CadenceType.PERIODIC, CadenceType.OBSERVATION, CadenceType.ANNIVERSARY)
    }

    fun parsedAnchor(): String? {
        val t = anchor.trim()
        return if (Regex("\\d{2}-\\d{2}").matches(t) || Regex("\\d{4}-\\d{2}-\\d{2}").matches(t)) t else null
    }

    suspend fun persist() {
        if (deleted || !ready || name.isBlank()) return
        val th = threshold.trim().toIntOrNull()?.coerceAtLeast(1)
            ?: when (cadence) {
                CadenceType.CONTINUOUS -> 2
                CadenceType.PERIODIC -> 30
                else -> null
            }
        val adv = advance.trim().toIntOrNull()?.coerceAtLeast(0) ?: 0
        val thFinal = if (cadence == CadenceType.CONTINUOUS || cadence == CadenceType.PERIODIC) th else null
        val e = existing
        if (e == null) {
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
        } else {
            repository.updateEvent(
                e.copy(
                    name = name,
                    colorKey = colorKey.ifBlank { e.colorKey },
                    cadenceType = cadence.wireValue,
                    thresholdDays = thFinal,
                    anchorDate = if (cadence == CadenceType.ANNIVERSARY) parsedAnchor() else null,
                    remindAdvanceDays = adv,
                    reminderEnabled = reminder,
                )
            )
        }
    }

    KnotBottomSheet(
        onDismissRequest = {
            scope.launch {
                withContext(NonCancellable) { persist() }
                onDismiss()
            }
        }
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
            Text(
                text = when {
                    existing != null -> if (isChild) "编辑二级事件" else "编辑事件"
                    isChild -> "新增二级事件"
                    else -> "新增结绳事件"
                },
                style = typography.sectionTitle,
                color = colors.textPrimary,
            )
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
                        accent = KnotPalette.colorFor(colorKey, colors.isDark),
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

            run {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("到期提醒", style = typography.body, color = colors.textPrimary, modifier = Modifier.weight(1f))
                    Switch(checked = reminder, onCheckedChange = { reminder = it })
                }
            }

            if (existing != null) {
                Text(
                    text = "删除此事件",
                    style = typography.bodySmall,
                    color = colors.sealRed,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { confirmDelete = true }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                )
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除「${existing?.name.orEmpty()}」？") },
            text = { Text(if (isChild) "该事件的所有记录将一并删除。" else "该事件、其二级事件及所有记录将一并删除。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    val id = existing?.id ?: return@TextButton
                    deleted = true
                    scope.launch {
                        repository.deleteEvent(id)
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
