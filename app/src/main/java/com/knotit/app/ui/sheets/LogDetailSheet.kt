package com.knotit.app.ui.sheets

import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.knotit.app.core.theme.KnotPalette
import com.knotit.app.core.theme.KnotTheme
import com.knotit.app.data.local.CompressedPhotoResult
import com.knotit.app.data.local.EventEntity
import com.knotit.app.data.local.KnotPhotoEntity
import com.knotit.app.data.local.PhotoCompressor
import com.knotit.app.data.repository.KnotRepository
import com.knotit.app.ui.components.KnotBottomSheet
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

private const val LOG_DETAIL_TAG = "LogDetailSheet"

private data class LogDetailSnapshot(
    val eventId: String?,
    val date: LocalDate,
    val startTime: LocalTime,
    val hasEnd: Boolean,
    val endTime: LocalTime,
    val note: String,
)

private data class DisplayPhotoItem(
    val id: String,
    val localUri: String,
    val isPending: Boolean,
)

/**
 * 3rd-stage progressive detail & full edit drawer.
 *
 * - Edit mode: pass [logId]; explicit `保存` button persists changes (including staged photos).
 * - Backfill (new) mode: pass [newEventId] + [newDate]; explicit `补系一结` button creates the knot.
 * - Scrim tap, swipe down, or Back cancels (prompting confirmation when modified, and cleaning up
 *   any staged photo files on discard).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LogDetailSheet(
    repository: KnotRepository,
    photoCompressor: PhotoCompressor,
    onDismiss: () -> Unit,
    logId: String? = null,
    newEventId: String? = null,
    newDate: LocalDate? = null,
) {
    val colors = KnotTheme.colors
    val typography = KnotTheme.typography
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now() }

    val events by repository.observeAllEvents().collectAsState(initial = emptyList<EventEntity>())

    var currentLogId by remember(logId) { mutableStateOf(logId) }
    var loaded by remember(logId) { mutableStateOf(logId == null) }
    var eventId by remember(logId, newEventId) { mutableStateOf(newEventId) }
    var date by remember(logId, newDate) { mutableStateOf(newDate ?: today) }
    var startTime by remember(logId, newDate) {
        mutableStateOf(
            if (newDate != null && newDate != today) LocalTime.of(12, 0)
            else LocalTime.now().withSecond(0).withNano(0)
        )
    }
    var hasEnd by remember(logId) { mutableStateOf(false) }
    var endTime by remember(logId) { mutableStateOf(LocalTime.of(0, 0)) }
    var note by remember(logId) { mutableStateOf("") }
    var touchedEvent by remember(logId) { mutableStateOf(false) }
    var showDateDialog by remember { mutableStateOf(false) }
    var pickingTimeTarget by remember { mutableStateOf<String?>(null) } // "start" | "end"
    var previewPhotoUri by remember { mutableStateOf<String?>(null) }

    var pendingAddedPhotos by remember(logId) { mutableStateOf<List<CompressedPhotoResult>>(emptyList()) }
    var pendingRemovedPhotoIds by remember(logId) { mutableStateOf<Set<String>>(emptySet()) }
    var isCompressingPhoto by remember { mutableStateOf(false) }
    var photoError by remember { mutableStateOf<String?>(null) }

    var initialSnapshot by remember(logId) {
        mutableStateOf(
            if (logId == null) {
                LogDetailSnapshot(
                    eventId = eventId,
                    date = date,
                    startTime = startTime,
                    hasEnd = hasEnd,
                    endTime = endTime,
                    note = note,
                )
            } else {
                null
            }
        )
    }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(logId) {
        if (logId != null) {
            loaded = false
            val log = repository.getLogById(logId)
            if (log != null) {
                eventId = log.eventId
                val start = Instant.ofEpochMilli(log.occurredAt).atZone(zone)
                date = runCatching { LocalDate.parse(log.localDate) }.getOrDefault(start.toLocalDate())
                startTime = start.toLocalTime().withSecond(0).withNano(0)
                if (log.endedAt != null) {
                    hasEnd = true
                    endTime = Instant.ofEpochMilli(log.endedAt).atZone(zone).toLocalTime().withSecond(0).withNano(0)
                } else {
                    hasEnd = false
                    endTime = LocalTime.of(0, 0)
                }
                note = log.note
            }
            initialSnapshot = LogDetailSnapshot(
                eventId = eventId,
                date = date,
                startTime = startTime,
                hasEnd = hasEnd,
                endTime = endTime,
                note = note,
            )
            loaded = true
        }
    }

    val photoFlow: Flow<List<KnotPhotoEntity>> = remember(currentLogId) {
        currentLogId?.let { repository.observePhotosForLog(it) } ?: flowOf(emptyList())
    }
    val persistedPhotos by photoFlow.collectAsState(initial = emptyList())

    val visiblePhotos = remember(persistedPhotos, pendingRemovedPhotoIds, pendingAddedPhotos) {
        val persistedIds = persistedPhotos.mapTo(HashSet()) { it.id }
        buildList {
            persistedPhotos
                .filter { it.id !in pendingRemovedPhotoIds }
                .forEach { add(DisplayPhotoItem(id = it.id, localUri = it.localUri, isPending = false)) }
            pendingAddedPhotos
                .filter { it.id !in persistedIds }
                .forEach { add(DisplayPhotoItem(id = it.id, localUri = it.localUri, isPending = true)) }
        }
    }

    val endValid = !hasEnd || !endTime.isBefore(startTime)

    val hasUnsavedChanges = loaded && (
        initialSnapshot?.let { snap ->
            eventId != snap.eventId ||
                date != snap.date ||
                startTime != snap.startTime ||
                hasEnd != snap.hasEnd ||
                (hasEnd && endTime != snap.endTime) ||
                note != snap.note
        } == true ||
            touchedEvent ||
            pendingAddedPhotos.isNotEmpty() ||
            pendingRemovedPhotoIds.isNotEmpty()
        )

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

    fun discardAndDismiss() {
        val toClean = pendingAddedPhotos
        pendingAddedPhotos = emptyList()
        pendingRemovedPhotoIds = emptySet()
        toClean.forEach { photoCompressor.deletePhotoFile(it.localUri) }
        onDismiss()
    }

    fun requestCancel() {
        if (isSaving) return
        if (hasUnsavedChanges) {
            showDiscardConfirm = true
        } else {
            discardAndDismiss()
        }
    }

    fun occurredMillis(): Long = date.atTime(startTime).atZone(zone).toInstant().toEpochMilli()
    fun endedMillis(): Long? =
        if (hasEnd && endValid) date.atTime(endTime).atZone(zone).toInstant().toEpochMilli() else null

    fun saveAndDismiss() {
        val targetEventId = eventId ?: return
        if (isSaving || isCompressingPhoto || !endValid) return
        isSaving = true
        scope.launch {
            val saved = runCatching {
                withContext(NonCancellable) {
                    val existingId = currentLogId
                    val resolvedLogId = if (existingId == null) {
                        val createdId = repository.quickTieKnot(
                            eventId = targetEventId,
                            occurredAt = occurredMillis(),
                            localDate = date.toString(),
                            endedAt = endedMillis(),
                            note = note,
                        )
                        currentLogId = createdId
                        createdId
                    } else {
                        repository.updateLogDetails(
                            logId = existingId,
                            eventId = targetEventId,
                            occurredAt = occurredMillis(),
                            endedAt = endedMillis(),
                            clearEndedAt = endedMillis() == null,
                            localDate = date.toString(),
                            note = note,
                            clearPendingSubSelection = touchedEvent,
                        )
                        existingId
                    }

                    pendingRemovedPhotoIds.forEach { photoId ->
                        repository.removePhoto(photoId)
                    }
                    pendingAddedPhotos.forEach { compressed ->
                        repository.addPhotoToLog(resolvedLogId, compressed)
                    }
                    pendingAddedPhotos = emptyList()
                    pendingRemovedPhotoIds = emptySet()
                }
            }.onFailure { e ->
                Log.e(LOG_DETAIL_TAG, "Failed to save log details", e)
            }.isSuccess
            isSaving = false
            if (saved) {
                onDismiss()
            }
        }
    }

    val pickLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            if (visiblePhotos.size >= KnotRepository.MAX_PHOTOS_PER_LOG) return@rememberLauncherForActivityResult
            photoError = null
            isCompressingPhoto = true
            scope.launch {
                runCatching {
                    photoCompressor.compressFromUri(uri)
                }.onSuccess { result ->
                    pendingAddedPhotos = pendingAddedPhotos + result
                }.onFailure { e ->
                    Log.e(LOG_DETAIL_TAG, "Failed to compress picked photo: $uri", e)
                    photoError = "图片处理失败，请重试"
                }
                isCompressingPhoto = false
            }
        }
    }

    KnotBottomSheet(
        onDismissRequest = { requestCancel() },
        sheetState = sheetState,
    ) {
        if (!loaded) {
            Spacer(Modifier.height(160.dp))
            return@KnotBottomSheet
        }

        val currentEvent = events.firstOrNull { it.id == eventId }
        val parentEvent = currentEvent?.let { ev ->
            if (ev.parentId == null) ev else events.firstOrNull { it.id == ev.parentId }
        }
        val children = parentEvent?.let { p -> events.filter { it.parentId == p.id }.sortedBy { it.sortOrder } }
            .orEmpty()
        val accentColor = KnotPalette.colorFor((currentEvent ?: parentEvent)?.colorKey.orEmpty(), colors.isDark)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header: event name + cancel
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (parentEvent != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        ColorBead(accentColor, size = 12.dp)
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = if (currentEvent.parentId != null)
                                "${parentEvent.name} · ${currentEvent.name}" else parentEvent.name,
                            style = typography.cardTitle,
                            color = colors.textPrimary,
                        )
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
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

            // Sub-event selector
            if (children.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SoftChip(
                        text = "仅${parentEvent?.name.orEmpty()}",
                        selected = eventId == parentEvent?.id,
                        accent = KnotPalette.colorFor(parentEvent?.colorKey.orEmpty(), colors.isDark),
                        onClick = { eventId = parentEvent?.id; touchedEvent = true },
                    )
                    children.forEach { child ->
                        SoftChip(
                            text = child.name,
                            selected = eventId == child.id,
                            accent = KnotPalette.colorFor(child.colorKey, colors.isDark),
                            onClick = { eventId = child.id; touchedEvent = true },
                        )
                    }
                }
            }

            // Date & time pills (tap to open DatePickerDialog / analog TimePicker dial)
            val dateText = if (date == today) "今天" else
                if (date.year == today.year) "${date.monthValue}月${date.dayOfMonth}日"
                else "${date.year}年${date.monthValue}月${date.dayOfMonth}日"
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.textPrimary.copy(alpha = 0.06f))
                        .clickable { showDateDialog = true }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text(dateText, style = typography.body, color = colors.textPrimary)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.textPrimary.copy(alpha = 0.06f))
                        .clickable { pickingTimeTarget = "start" }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = if (hasEnd) "开始 ${startTime.fmt()}" else startTime.fmt(),
                        style = typography.calendarDigit,
                        color = colors.textPrimary,
                    )
                }
                if (hasEnd) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.textPrimary.copy(alpha = 0.06f))
                            .clickable { pickingTimeTarget = "end" }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Text("结束 ${endTime.fmt()}", style = typography.calendarDigit, color = colors.textPrimary)
                    }
                }
                if (hasEnd && endValid) {
                    val d = Duration.between(startTime, endTime)
                    val h = d.toHours()
                    val m = d.toMinutes() % 60
                    Box(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = (if (h > 0) "${h}小时" else "") + (if (m > 0 || h == 0L) "${m}分钟" else ""),
                            style = typography.bodySmall,
                            color = colors.textMuted,
                        )
                    }
                }
            }

            // Optional end time toggle
            Text(
                text = if (hasEnd) "– 移除结束时间" else "+ 结束时间",
                style = typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        if (hasEnd) {
                            hasEnd = false
                        } else {
                            hasEnd = true
                            endTime = if (startTime.hour < 23) startTime.plusHours(1) else LocalTime.of(23, 59)
                            pickingTimeTarget = "end"
                        }
                    }
                    .padding(vertical = 4.dp),
            )
            if (hasEnd && !endValid) {
                Text("结束时间需晚于开始时间", style = typography.caption, color = colors.sealRed)
            }

            // Note
            SoftTextField(
                value = note,
                onValueChange = { note = it.take(KnotRepository.MAX_NOTE_LENGTH) },
                placeholder = "写点什么…",
                singleLine = false,
                minLines = 2,
                tonal = true,
            )

            // Photos (clean, always visible)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SheetLabel("照片")
                    if (visiblePhotos.isNotEmpty()) {
                        Text(
                            text = "${visiblePhotos.size}/${KnotRepository.MAX_PHOTOS_PER_LOG}",
                            style = typography.caption,
                            color = colors.textMuted,
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    visiblePhotos.forEach { photo ->
                        key(photo.id) {
                            Box(modifier = Modifier.size(84.dp)) {
                                AsyncImage(
                                    model = photoCompressor.resolvePhotoFile(photo.localUri),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(colors.textPrimary.copy(alpha = 0.05f))
                                        .clickable { previewPhotoUri = photo.localUri },
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(colors.scrim)
                                        .clickable {
                                            if (photo.isPending) {
                                                pendingAddedPhotos = pendingAddedPhotos.filterNot { it.id == photo.id }
                                                photoCompressor.deletePhotoFile(photo.localUri)
                                            } else {
                                                pendingRemovedPhotoIds = pendingRemovedPhotoIds + photo.id
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("×", color = colors.surfaceSheet, style = typography.bodySmall)
                                }
                            }
                        }
                    }

                    if (visiblePhotos.size < KnotRepository.MAX_PHOTOS_PER_LOG) {
                        Box(
                            modifier = Modifier
                                .size(84.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.textPrimary.copy(alpha = 0.05f))
                                .clickable(enabled = !isCompressingPhoto && eventId != null) {
                                    pickLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isCompressingPhoto) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.textMuted,
                                )
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text("+", style = typography.sectionTitle, color = colors.textMuted)
                                    Text("添加照片", style = typography.caption, color = colors.textMuted)
                                }
                            }
                        }
                    }
                }

                photoError?.let { err ->
                    Text(err, style = typography.caption, color = colors.sealRed)
                }
            }

            Spacer(Modifier.height(2.dp))

            SheetPrimaryButton(
                text = if (currentLogId == null) "补系一结" else "保存",
                enabled = eventId != null && endValid && !isSaving && !isCompressingPhoto,
                accent = accentColor,
                onClick = { saveAndDismiss() },
            )
        }
    }

    if (showDateDialog) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showDateDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let {
                            date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        showDateDialog = false
                    }
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDateDialog = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = datePickerState, showModeToggle = false)
        }
    }

    pickingTimeTarget?.let { target ->
        val initialTime = if (target == "end") endTime else startTime
        val dialAccent = KnotPalette.colorFor(
            (events.firstOrNull { it.id == eventId }?.colorKey).orEmpty(),
            colors.isDark,
        )
        val timePickerState = rememberTimePickerState(
            initialHour = initialTime.hour,
            initialMinute = initialTime.minute,
            is24Hour = true,
        )
        Dialog(onDismissRequest = { pickingTimeTarget = null }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = colors.surfaceSheet,
                tonalElevation = 0.dp,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = if (target == "end") "选择结束时间" else "选择时间",
                        style = typography.sectionTitle,
                        color = colors.textPrimary,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TimePicker(
                        state = timePickerState,
                        colors = TimePickerDefaults.colors(
                            clockDialColor = colors.surfaceCard,
                            selectorColor = dialAccent,
                            containerColor = colors.surfaceSheet,
                            timeSelectorSelectedContainerColor = dialAccent.copy(alpha = 0.18f),
                            timeSelectorUnselectedContainerColor = colors.surfaceCard,
                            timeSelectorSelectedContentColor = colors.textPrimary,
                            timeSelectorUnselectedContentColor = colors.textSecondary,
                            clockDialSelectedContentColor = colors.surfaceSheet,
                            clockDialUnselectedContentColor = colors.textPrimary,
                        ),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = { pickingTimeTarget = null }) {
                            Text("取消", color = colors.textSecondary)
                        }
                        TextButton(
                            onClick = {
                                val chosen = LocalTime.of(timePickerState.hour, timePickerState.minute)
                                if (target == "end") endTime = chosen else startTime = chosen
                                pickingTimeTarget = null
                            }
                        ) {
                            Text("确定", color = dialAccent)
                        }
                    }
                }
            }
        }
    }

    if (showDiscardConfirm) {
        SheetDiscardDialog(
            onContinueEditing = { showDiscardConfirm = false },
            onDiscard = {
                showDiscardConfirm = false
                discardAndDismiss()
            },
        )
    }

    previewPhotoUri?.let { localUri ->
        Dialog(onDismissRequest = { previewPhotoUri = null }) {
            AsyncImage(
                model = photoCompressor.resolvePhotoFile(localUri),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { previewPhotoUri = null },
            )
        }
    }
}

private fun LocalTime.fmt(): String = "%02d:%02d".format(hour, minute)
