package com.knotit.app.ui.sheets

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.knotit.app.core.theme.KnotPalette
import com.knotit.app.core.theme.KnotTheme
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

/**
 * 3rd-stage progressive detail & full edit drawer.
 *
 * - Edit mode: pass [logId].
 * - Backfill (new) mode: pass [newEventId] + [newDate]; the knot is created on first photo,
 *   on `补系一结`, or on dismiss when anything was touched.
 * Auto-saves on scrim tap / swipe down / back. No close / cancel / done buttons.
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
    val context = LocalContext.current
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now() }

    val events by repository.observeAllEvents().collectAsState(initial = emptyList<EventEntity>())

    var currentLogId by remember { mutableStateOf(logId) }
    var loaded by remember { mutableStateOf(logId == null) }
    var eventId by remember { mutableStateOf(newEventId) }
    var date by remember { mutableStateOf(newDate ?: today) }
    var startTime by remember {
        mutableStateOf(
            if (newDate != null && newDate != today) LocalTime.of(12, 0)
            else LocalTime.now().withSecond(0).withNano(0)
        )
    }
    var hasEnd by remember { mutableStateOf(false) }
    var endTime by remember { mutableStateOf(LocalTime.of(0, 0)) }
    var note by remember { mutableStateOf("") }
    var dirty by remember { mutableStateOf(false) }
    var touchedEvent by remember { mutableStateOf(false) }
    var timeExpanded by remember { mutableStateOf(false) }
    var moreExpanded by remember { mutableStateOf(false) }
    var previewPhoto by remember { mutableStateOf<KnotPhotoEntity?>(null) }

    LaunchedEffect(logId) {
        if (logId != null) {
            val log = repository.getLogById(logId)
            if (log != null) {
                eventId = log.eventId
                val start = Instant.ofEpochMilli(log.occurredAt).atZone(zone)
                date = runCatching { LocalDate.parse(log.localDate) }.getOrDefault(start.toLocalDate())
                startTime = start.toLocalTime().withSecond(0).withNano(0)
                log.endedAt?.let {
                    hasEnd = true
                    endTime = Instant.ofEpochMilli(it).atZone(zone).toLocalTime().withSecond(0).withNano(0)
                }
                note = log.note
            }
            loaded = true
        }
    }

    val photoFlow: Flow<List<KnotPhotoEntity>> = remember(currentLogId) {
        currentLogId?.let { repository.observePhotosForLog(it) } ?: flowOf(emptyList())
    }
    val photos by photoFlow.collectAsState(initial = emptyList())

    val endValid = !hasEnd || !endTime.isBefore(startTime)

    fun occurredMillis(): Long = date.atTime(startTime).atZone(zone).toInstant().toEpochMilli()
    fun endedMillis(): Long? =
        if (hasEnd && endValid) date.atTime(endTime).atZone(zone).toInstant().toEpochMilli() else null

    suspend fun ensureLog(): String? {
        currentLogId?.let { return it }
        val eid = eventId ?: return null
        val id = repository.quickTieKnot(
            eventId = eid,
            occurredAt = occurredMillis(),
            localDate = date.toString(),
            endedAt = endedMillis(),
            note = note,
        )
        currentLogId = id
        return id
    }

    suspend fun persist() {
        val id = currentLogId
        if (id == null) {
            if (dirty && eventId != null) ensureLog()
            return
        }
        if (!dirty) return
        repository.updateLogDetails(
            logId = id,
            eventId = eventId,
            occurredAt = occurredMillis(),
            endedAt = endedMillis(),
            clearEndedAt = endedMillis() == null,
            localDate = date.toString(),
            note = note,
            clearPendingSubSelection = touchedEvent,
        )
    }

    fun saveAndDismiss() {
        scope.launch {
            withContext(NonCancellable) { persist() }
            onDismiss()
        }
    }

    val pickLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val id = ensureLog() ?: return@runCatching
                    val result = photoCompressor.compressFromUri(uri)
                    repository.addPhotoToLog(id, result)
                    dirty = true
                }
            }
        }
    }

    KnotBottomSheet(onDismissRequest = { saveAndDismiss() }) {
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

        val datePicker = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        val startPicker = rememberTimePickerState(startTime.hour, startTime.minute, true)
        val endPicker = rememberTimePickerState(endTime.hour, endTime.minute, true)

        LaunchedEffect(datePicker.selectedDateMillis) {
            datePicker.selectedDateMillis?.let {
                val picked = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                if (picked != date) { date = picked; dirty = true }
            }
        }
        LaunchedEffect(startPicker.hour, startPicker.minute) {
            val t = LocalTime.of(startPicker.hour, startPicker.minute)
            if (t != startTime) { startTime = t; dirty = true }
        }
        LaunchedEffect(endPicker.hour, endPicker.minute) {
            val t = LocalTime.of(endPicker.hour, endPicker.minute)
            if (t != endTime) { endTime = t; dirty = true }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header: event name
            if (parentEvent != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ColorBead(
                        KnotPalette.colorFor((currentEvent ?: parentEvent).colorKey, colors.isDark),
                        size = 12.dp,
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = if (currentEvent != null && currentEvent.parentId != null)
                            "${parentEvent.name} · ${currentEvent.name}" else parentEvent.name,
                        style = typography.cardTitle,
                        color = colors.textPrimary,
                    )
                }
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
                        onClick = { eventId = parentEvent?.id; touchedEvent = true; dirty = true },
                    )
                    children.forEach { child ->
                        SoftChip(
                            text = child.name,
                            selected = eventId == child.id,
                            accent = KnotPalette.colorFor(child.colorKey, colors.isDark),
                            onClick = { eventId = child.id; touchedEvent = true; dirty = true },
                        )
                    }
                }
            }

            // Time capsule
            val dateText = if (date == today) "今天" else
                if (date.year == today.year) "${date.monthValue}月${date.dayOfMonth}日"
                else "${date.year}年${date.monthValue}月${date.dayOfMonth}日"
            val capsuleText = buildString {
                append(dateText).append(" · ").append(startTime.fmt())
                if (hasEnd && endValid) {
                    append(" – ").append(endTime.fmt())
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.textPrimary.copy(alpha = 0.06f))
                        .clickable { timeExpanded = !timeExpanded }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(capsuleText, style = typography.body, color = colors.textPrimary)
                }
                if (hasEnd && endValid) {
                    val d = Duration.between(startTime, endTime)
                    val h = d.toHours()
                    val m = d.toMinutes() % 60
                    Text(
                        text = "  " + (if (h > 0) "${h}小时" else "") + (if (m > 0 || h == 0L) "${m}分钟" else ""),
                        style = typography.bodySmall,
                        color = colors.textMuted,
                    )
                }
            }

            AnimatedVisibility(visible = timeExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DatePicker(state = datePicker, title = null, headline = null, showModeToggle = false)
                    SheetLabel("开始时间")
                    TimeInput(state = startPicker)
                    if (hasEnd) {
                        SheetLabel("结束时间")
                        TimeInput(state = endPicker)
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
                            timeExpanded = true
                        }
                        dirty = true
                    }
                    .padding(vertical = 4.dp),
            )
            if (hasEnd && !endValid) {
                Text("结束时间需晚于开始时间", style = typography.caption, color = colors.sealRed)
            }

            // Note
            SoftTextField(
                value = note,
                onValueChange = {
                    note = it.take(KnotRepository.MAX_NOTE_LENGTH)
                    dirty = true
                },
                placeholder = "写点什么…",
                singleLine = false,
                minLines = 2,
                tonal = false,
            )

            // More (photos)
            Text(
                text = if (moreExpanded) "▴ 记录更多（现场照片）" else "▾ 记录更多（现场照片）",
                style = typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { moreExpanded = !moreExpanded }
                    .padding(vertical = 4.dp),
            )
            AnimatedVisibility(visible = moreExpanded) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    photos.forEach { photo ->
                        Box(modifier = Modifier.size(84.dp)) {
                            AsyncImage(
                                model = photoCompressor.resolvePhotoFile(photo.localUri),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { previewPhoto = photo },
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(colors.scrim)
                                    .clickable {
                                        scope.launch { repository.removePhoto(photo.id) }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("×", color = colors.surfaceSheet, style = typography.bodySmall)
                            }
                        }
                    }
                    if (photos.size < KnotRepository.MAX_PHOTOS_PER_LOG) {
                        Box(
                            modifier = Modifier
                                .size(84.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.textPrimary.copy(alpha = 0.05f))
                                .clickable {
                                    if (eventId != null) {
                                        pickLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("+", style = typography.screenTitle, color = colors.textMuted)
                        }
                    }
                }
            }

            if (currentLogId == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            KnotPalette.colorFor(
                                (currentEvent ?: parentEvent)?.colorKey.orEmpty(), colors.isDark
                            ).copy(alpha = 0.2f)
                        )
                        .clickable {
                            dirty = true
                            saveAndDismiss()
                        }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("补系一结", style = typography.body, color = colors.textPrimary)
                }
            }
        }
    }

    previewPhoto?.let { photo ->
        Dialog(onDismissRequest = { previewPhoto = null }) {
            AsyncImage(
                model = photoCompressor.resolvePhotoFile(photo.localUri),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { previewPhoto = null },
            )
        }
    }
}

private fun LocalTime.fmt(): String = "%02d:%02d".format(hour, minute)
