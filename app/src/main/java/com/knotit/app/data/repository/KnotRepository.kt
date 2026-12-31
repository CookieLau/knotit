package com.knotit.app.data.repository

import androidx.room.withTransaction
import com.knotit.app.data.local.CompressedPhotoResult
import com.knotit.app.data.local.EventEntity
import com.knotit.app.data.local.KnotDatabase
import com.knotit.app.data.local.KnotLogEntity
import com.knotit.app.data.local.KnotPhotoEntity
import com.knotit.app.data.local.SyncStatus
import com.knotit.app.data.local.UserPreferencesRepository
import com.knotit.app.domain.CadenceType
import com.knotit.app.domain.ColorAllocator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

data class ChildEventInput(
    val existingId: String? = null,
    val name: String,
    val colorKey: String
)

class KnotRepository(
    private val database: KnotDatabase,
    private val preferencesRepository: UserPreferencesRepository
) {
    private val eventDao = database.eventDao()
    private val logDao = database.knotLogDao()
    private val photoDao = database.knotPhotoDao()
    private val seedMutex = Mutex()

    data class InitialDemoSeedData(
        val events: List<EventEntity>,
        val logs: List<KnotLogEntity>
    )

    companion object {
        const val MAX_NOTE_LENGTH = 500
        const val MAX_PHOTOS_PER_LOG = 3
        private val LOCAL_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

        fun formatLocalDate(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
            return Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate().format(LOCAL_DATE_FORMATTER)
        }

        internal fun shouldSeedInitialDemo(hasSeededInitialDemo: Boolean, activeEventCount: Int): Boolean {
            return !hasSeededInitialDemo && activeEventCount == 0
        }

        /**
         * Builds the 4 intuitive first-launch demo events covering all four cadence types
         * and multi-color child-event aggregation, together with realistic recent knots.
         */
        internal fun buildInitialDemoSeedData(
            today: LocalDate = LocalDate.now(),
            zoneId: ZoneId = ZoneId.systemDefault(),
            userId: String? = null,
            nowMillis: Long = System.currentTimeMillis()
        ): InitialDemoSeedData {
            fun epochOf(date: LocalDate, hour: Int, minute: Int = 0): Long =
                date.atTime(hour, minute).atZone(zoneId).toInstant().toEpochMilli()

            val fitnessId = UUID.randomUUID().toString()
            val strengthId = UUID.randomUUID().toString()
            val cardioId = UUID.randomUUID().toString()
            val catLitterId = UUID.randomUUID().toString()
            val allergyId = UUID.randomUUID().toString()
            val anniversaryId = UUID.randomUUID().toString()

            val anniversaryAnchor = today.minusYears(1).plusDays(52).format(LOCAL_DATE_FORMATTER)

            val events = listOf(
                EventEntity(
                    id = fitnessId,
                    userId = userId,
                    parentId = null,
                    name = "健身",
                    colorKey = "01", // 赭石
                    cadenceType = CadenceType.CONTINUOUS.wireValue,
                    thresholdDays = 2,
                    reminderEnabled = true,
                    sortOrder = 0,
                    createdAt = nowMillis,
                    updatedAt = nowMillis,
                    syncStatus = SyncStatus.PENDING
                ),
                EventEntity(
                    id = strengthId,
                    userId = userId,
                    parentId = fitnessId,
                    name = "力量训练",
                    colorKey = "03", // 靛青
                    cadenceType = CadenceType.INHERIT.wireValue,
                    sortOrder = 0,
                    createdAt = nowMillis,
                    updatedAt = nowMillis,
                    syncStatus = SyncStatus.PENDING
                ),
                EventEntity(
                    id = cardioId,
                    userId = userId,
                    parentId = fitnessId,
                    name = "有氧跑步",
                    colorKey = "02", // 竹青
                    cadenceType = CadenceType.INHERIT.wireValue,
                    sortOrder = 1,
                    createdAt = nowMillis,
                    updatedAt = nowMillis,
                    syncStatus = SyncStatus.PENDING
                ),
                EventEntity(
                    id = catLitterId,
                    userId = userId,
                    parentId = null,
                    name = "换猫砂",
                    colorKey = "05", // 姜黄
                    cadenceType = CadenceType.PERIODIC.wireValue,
                    thresholdDays = 14,
                    reminderEnabled = true,
                    sortOrder = 1,
                    createdAt = nowMillis,
                    updatedAt = nowMillis,
                    syncStatus = SyncStatus.PENDING
                ),
                EventEntity(
                    id = allergyId,
                    userId = userId,
                    parentId = null,
                    name = "皮肤过敏",
                    colorKey = "06", // 藕荷
                    cadenceType = CadenceType.OBSERVATION.wireValue,
                    reminderEnabled = false,
                    sortOrder = 2,
                    createdAt = nowMillis,
                    updatedAt = nowMillis,
                    syncStatus = SyncStatus.PENDING
                ),
                EventEntity(
                    id = anniversaryId,
                    userId = userId,
                    parentId = null,
                    name = "纪念日",
                    colorKey = "04", // 胭脂
                    cadenceType = CadenceType.ANNIVERSARY.wireValue,
                    anchorDate = anniversaryAnchor,
                    remindAdvanceDays = 3,
                    reminderEnabled = true,
                    sortOrder = 3,
                    createdAt = nowMillis,
                    updatedAt = nowMillis,
                    syncStatus = SyncStatus.PENDING
                )
            )

            val dayMinus2 = today.minusDays(2)
            val dayMinus1 = today.minusDays(1)
            val dayMinus5 = today.minusDays(5)
            val dayMinus18 = today.minusDays(18)

            val logs = listOf(
                // 健身子项：最近 3 天内 4 个不同颜色的示例结（含今日双色聚合与备注）
                KnotLogEntity(
                    id = UUID.randomUUID().toString(),
                    userId = userId,
                    eventId = strengthId,
                    occurredAt = epochOf(dayMinus2, 19, 0),
                    localDate = dayMinus2.format(LOCAL_DATE_FORMATTER),
                    createdAt = nowMillis,
                    updatedAt = nowMillis,
                    syncStatus = SyncStatus.PENDING
                ),
                KnotLogEntity(
                    id = UUID.randomUUID().toString(),
                    userId = userId,
                    eventId = cardioId,
                    occurredAt = epochOf(dayMinus1, 18, 30),
                    localDate = dayMinus1.format(LOCAL_DATE_FORMATTER),
                    createdAt = nowMillis,
                    updatedAt = nowMillis,
                    syncStatus = SyncStatus.PENDING
                ),
                KnotLogEntity(
                    id = UUID.randomUUID().toString(),
                    userId = userId,
                    eventId = strengthId,
                    occurredAt = epochOf(today, 8, 0),
                    localDate = today.format(LOCAL_DATE_FORMATTER),
                    createdAt = nowMillis,
                    updatedAt = nowMillis,
                    syncStatus = SyncStatus.PENDING
                ),
                KnotLogEntity(
                    id = UUID.randomUUID().toString(),
                    userId = userId,
                    eventId = cardioId,
                    occurredAt = epochOf(today, 8, 45),
                    localDate = today.format(LOCAL_DATE_FORMATTER),
                    note = "核心 + 慢跑 5 公里",
                    createdAt = nowMillis,
                    updatedAt = nowMillis,
                    syncStatus = SyncStatus.PENDING
                ),
                // 换猫砂：5 天前 1 结 -> 距上次 5 天 · 还有 9 天到期
                KnotLogEntity(
                    id = UUID.randomUUID().toString(),
                    userId = userId,
                    eventId = catLitterId,
                    occurredAt = epochOf(dayMinus5, 10, 0),
                    localDate = dayMinus5.format(LOCAL_DATE_FORMATTER),
                    createdAt = nowMillis,
                    updatedAt = nowMillis,
                    syncStatus = SyncStatus.PENDING
                ),
                // 皮肤过敏：18 天前 1 结 -> 距上次已平安度过 18 天
                KnotLogEntity(
                    id = UUID.randomUUID().toString(),
                    userId = userId,
                    eventId = allergyId,
                    occurredAt = epochOf(dayMinus18, 21, 0),
                    localDate = dayMinus18.format(LOCAL_DATE_FORMATTER),
                    createdAt = nowMillis,
                    updatedAt = nowMillis,
                    syncStatus = SyncStatus.PENDING
                )
            )

            return InitialDemoSeedData(events = events, logs = logs)
        }
    }

    /**
     * Idempotently seeds 4 intuitive demo events and recent example knots on first launch.
     * Runs at most once when `!prefs.hasSeededInitialDemo` and the local database has no active events.
     */
    suspend fun seedInitialDemoDataIfNeeded(
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean = seedMutex.withLock {
        val prefs = preferencesRepository.getPreferences()
        if (prefs.hasSeededInitialDemo) return@withLock false

        var didSeed = false
        database.withTransaction {
            val activeEvents = eventDao.getAllActiveEvents()
            if (shouldSeedInitialDemo(hasSeededInitialDemo = false, activeEventCount = activeEvents.size)) {
                val seed = buildInitialDemoSeedData(
                    today = today,
                    zoneId = zoneId,
                    userId = prefs.signedInUserId
                )
                eventDao.upsertAll(seed.events)
                logDao.upsertAll(seed.logs)
                didSeed = true
            }
        }
        preferencesRepository.setInitialDemoSeeded(true)
        didSeed
    }

    // ---- Reactive Flows ----

    fun observeAllEvents(): Flow<List<EventEntity>> = eventDao.observeAllActiveEvents()

    fun observeTopLevelEvents(): Flow<List<EventEntity>> = eventDao.observeTopLevelEvents()

    fun observeChildEvents(parentId: String): Flow<List<EventEntity>> = eventDao.observeChildEvents(parentId)

    fun observeAllLogs(): Flow<List<KnotLogEntity>> = logDao.observeAllActiveLogs()

    fun observeLogsInDateRange(startDate: String, endDate: String): Flow<List<KnotLogEntity>> =
        logDao.observeLogsInDateRange(startDate, endDate)

    fun observeLogsForDate(localDate: String): Flow<List<KnotLogEntity>> =
        logDao.observeLogsForDate(localDate)

    fun observePendingTriageLogs(): Flow<List<KnotLogEntity>> = logDao.observePendingTriageLogs()

    fun observeTotalActiveCount(): Flow<Int> = logDao.observeTotalActiveCount()

    fun observePhotosForLog(logId: String): Flow<List<KnotPhotoEntity>> =
        photoDao.observePhotosForLog(logId)

    fun observeAllActivePhotos(): Flow<List<KnotPhotoEntity>> = photoDao.observeAllActivePhotos()

    // ---- One-shot Reads ----

    suspend fun getEventById(eventId: String): EventEntity? = eventDao.getById(eventId)

    suspend fun getAllActiveEvents(): List<EventEntity> = eventDao.getAllActiveEvents()

    suspend fun getChildEvents(parentId: String): List<EventEntity> = eventDao.getChildEvents(parentId)

    suspend fun getLogById(logId: String): KnotLogEntity? = logDao.getById(logId)

    suspend fun getAllActiveLogs(): List<KnotLogEntity> = logDao.getAllActiveLogs()

    suspend fun getLogsInDateRange(startDate: String, endDate: String): List<KnotLogEntity> =
        logDao.getLogsInDateRange(startDate, endDate)

    suspend fun getPhotosForLog(logId: String): List<KnotPhotoEntity> = photoDao.getPhotosForLog(logId)

    // ---- Event Management ----

    suspend fun createEvent(
        name: String,
        parentId: String? = null,
        colorKey: String? = null,
        cadenceType: CadenceType = if (parentId != null) CadenceType.INHERIT else CadenceType.CONTINUOUS,
        thresholdDays: Int? = null,
        anchorDate: String? = null,
        remindAdvanceDays: Int = 0,
        reminderEnabled: Boolean = false
    ): EventEntity {
        val now = System.currentTimeMillis()
        val userId = preferencesRepository.getPreferences().signedInUserId
        val activeEvents = eventDao.getAllActiveEvents()
        val resolvedColor = colorKey?.takeIf { it.isNotBlank() }
            ?: ColorAllocator.allocateNext(activeEvents.map { it.colorKey })
        val nextSortOrder = if (parentId == null) {
            eventDao.getMaxTopLevelSortOrder() + 1
        } else {
            eventDao.getMaxChildSortOrder(parentId) + 1
        }

        val entity = EventEntity(
            id = UUID.randomUUID().toString(),
            userId = userId,
            parentId = parentId,
            name = name.trim(),
            colorKey = resolvedColor,
            cadenceType = cadenceType.wireValue,
            thresholdDays = thresholdDays,
            anchorDate = anchorDate?.takeIf { it.isNotBlank() },
            remindAdvanceDays = remindAdvanceDays.coerceAtLeast(0),
            reminderEnabled = reminderEnabled,
            sortOrder = nextSortOrder,
            createdAt = now,
            updatedAt = now,
            deletedAt = null,
            syncStatus = SyncStatus.PENDING
        )
        eventDao.upsert(entity)
        return entity
    }

    suspend fun createEventWithChildren(
        name: String,
        colorKey: String? = null,
        cadenceType: CadenceType = CadenceType.CONTINUOUS,
        thresholdDays: Int? = null,
        anchorDate: String? = null,
        remindAdvanceDays: Int = 0,
        reminderEnabled: Boolean = false,
        children: List<ChildEventInput> = emptyList()
    ): EventEntity = database.withTransaction {
        val parent = createEvent(
            name = name,
            parentId = null,
            colorKey = colorKey,
            cadenceType = cadenceType,
            thresholdDays = thresholdDays,
            anchorDate = anchorDate,
            remindAdvanceDays = remindAdvanceDays,
            reminderEnabled = reminderEnabled
        )
        children
            .filter { it.name.isNotBlank() }
            .forEach { child ->
                createEvent(
                    name = child.name,
                    parentId = parent.id,
                    colorKey = child.colorKey.ifBlank { null },
                    cadenceType = CadenceType.INHERIT
                )
            }
        parent
    }

    suspend fun updateEvent(event: EventEntity): EventEntity {
        val now = System.currentTimeMillis()
        val updated = event.copy(
            name = event.name.trim(),
            updatedAt = now,
            syncStatus = SyncStatus.PENDING
        )
        eventDao.upsert(updated)
        return updated
    }

    suspend fun updateEventWithChildren(
        event: EventEntity,
        children: List<ChildEventInput>,
        removedChildIds: Set<String> = emptySet()
    ): EventEntity = database.withTransaction {
        val updatedParent = updateEvent(event)
        val existingById = eventDao.getChildEvents(updatedParent.id).associateBy { it.id }

        removedChildIds.forEach { childId ->
            if (childId in existingById) {
                deleteEvent(childId)
            }
        }

        children
            .filter { it.name.isNotBlank() }
            .forEach { child ->
                val existingChild = child.existingId?.let { existingById[it] }
                if (existingChild != null) {
                    val trimmed = child.name.trim()
                    val resolvedColor = child.colorKey.ifBlank { existingChild.colorKey }
                    if (existingChild.name != trimmed || existingChild.colorKey != resolvedColor) {
                        updateEvent(
                            existingChild.copy(
                                name = trimmed,
                                colorKey = resolvedColor
                            )
                        )
                    }
                } else {
                    createEvent(
                        name = child.name,
                        parentId = updatedParent.id,
                        colorKey = child.colorKey.ifBlank { null },
                        cadenceType = CadenceType.INHERIT
                    )
                }
            }
        updatedParent
    }

    suspend fun reorderEvents(orderedIds: List<String>) = database.withTransaction {
        val now = System.currentTimeMillis()
        orderedIds.forEachIndexed { index, id ->
            eventDao.updateSortOrder(
                id = id,
                sortOrder = index,
                updatedAt = now,
                syncStatus = SyncStatus.PENDING
            )
        }
    }

    suspend fun deleteEvent(eventId: String) = database.withTransaction {
        val now = System.currentTimeMillis()
        val childIds = eventDao.getChildEvents(eventId).map { it.id }
        val allEventIds = listOf(eventId) + childIds
        logDao.markDeletedByEventIds(allEventIds, deletedAt = now, syncStatus = SyncStatus.PENDING)
        eventDao.markDeletedWithChildren(eventId, deletedAt = now, syncStatus = SyncStatus.PENDING)
    }

    // ---- Knot Logging, Editing & 3s Undo ----

    /**
     * Quick-ties a knot on the given event and returns the new logId (for 3s undo / detail edit).
     */
    suspend fun quickTieKnot(
        eventId: String,
        occurredAt: Long = System.currentTimeMillis(),
        localDate: String? = null,
        endedAt: Long? = null,
        note: String = "",
        pendingSubSelection: Boolean = false
    ): String {
        val now = System.currentTimeMillis()
        val userId = preferencesRepository.getPreferences().signedInUserId
        val resolvedDate = localDate?.takeIf { it.length == 10 } ?: formatLocalDate(occurredAt)
        val safeEndedAt = endedAt?.takeIf { it >= occurredAt }
        val logId = UUID.randomUUID().toString()

        val log = KnotLogEntity(
            id = logId,
            userId = userId,
            eventId = eventId,
            occurredAt = occurredAt,
            endedAt = safeEndedAt,
            localDate = resolvedDate,
            pendingSubSelection = pendingSubSelection,
            note = note.take(MAX_NOTE_LENGTH),
            createdAt = now,
            updatedAt = now,
            deletedAt = null,
            syncStatus = SyncStatus.PENDING
        )
        logDao.upsert(log)
        return logId
    }

    /**
     * Widget quick-tie: automatically sets `pendingSubSelection = true` when the target event
     * is a top-level parent event that has one or more active child events.
     */
    suspend fun widgetQuickTie(
        eventId: String,
        occurredAt: Long = System.currentTimeMillis()
    ): String {
        val target = eventDao.getById(eventId)
        val isParentWithChildren = target != null &&
            target.parentId == null &&
            eventDao.countActiveChildren(target.id) > 0

        return quickTieKnot(
            eventId = eventId,
            occurredAt = occurredAt,
            pendingSubSelection = isParentWithChildren
        )
    }

    /**
     * Resolves a pending widget knot by assigning it to the chosen sub-event (or keeping parent)
     * and clearing `pendingSubSelection`.
     */
    suspend fun resolvePendingSubSelection(logId: String, chosenEventId: String) {
        val existing = logDao.getById(logId) ?: return
        val now = System.currentTimeMillis()
        logDao.upsert(
            existing.copy(
                eventId = chosenEventId,
                pendingSubSelection = false,
                updatedAt = now,
                syncStatus = SyncStatus.PENDING
            )
        )
    }

    /**
     * Updates log details (sub-event, date/occurredAt/endedAt, note, clearing pendingSubSelection).
     */
    suspend fun updateLogDetails(
        logId: String,
        eventId: String? = null,
        occurredAt: Long? = null,
        endedAt: Long? = null,
        clearEndedAt: Boolean = false,
        localDate: String? = null,
        note: String? = null,
        clearPendingSubSelection: Boolean = false
    ): KnotLogEntity? {
        val existing = logDao.getById(logId) ?: return null
        val now = System.currentTimeMillis()
        val newOccurredAt = occurredAt ?: existing.occurredAt
        val newEndedAt = when {
            clearEndedAt -> null
            endedAt != null -> endedAt.takeIf { it >= newOccurredAt }
            else -> existing.endedAt?.takeIf { it >= newOccurredAt }
        }
        val newLocalDate = when {
            !localDate.isNullOrBlank() -> localDate
            occurredAt != null -> formatLocalDate(newOccurredAt)
            else -> existing.localDate
        }
        val newPending = if (clearPendingSubSelection || (eventId != null && eventId != existing.eventId)) {
            false
        } else {
            existing.pendingSubSelection
        }

        val updated = existing.copy(
            eventId = eventId ?: existing.eventId,
            occurredAt = newOccurredAt,
            endedAt = newEndedAt,
            localDate = newLocalDate,
            pendingSubSelection = newPending,
            note = note?.take(MAX_NOTE_LENGTH) ?: existing.note,
            updatedAt = now,
            syncStatus = SyncStatus.PENDING
        )
        logDao.upsert(updated)
        return updated
    }

    suspend fun addPhotoToLog(logId: String, compressed: CompressedPhotoResult): KnotPhotoEntity? =
        database.withTransaction {
            val existingPhotos = photoDao.getPhotosForLog(logId)
            if (existingPhotos.size >= MAX_PHOTOS_PER_LOG) return@withTransaction null

            val now = System.currentTimeMillis()
            val userId = preferencesRepository.getPreferences().signedInUserId
            val nextSortOrder = (existingPhotos.maxOfOrNull { it.sortOrder } ?: -1) + 1

            val photo = KnotPhotoEntity(
                id = compressed.id,
                userId = userId,
                logId = logId,
                localUri = compressed.localUri,
                remotePath = userId?.let { "$it/$logId/${compressed.id}.webp" } ?: "",
                sizeBytes = compressed.sizeBytes,
                width = compressed.width,
                height = compressed.height,
                sortOrder = nextSortOrder,
                createdAt = now,
                updatedAt = now,
                deletedAt = null,
                syncStatus = SyncStatus.PENDING
            )
            photoDao.upsert(photo)
            photo
        }

    suspend fun removePhoto(photoId: String) {
        val now = System.currentTimeMillis()
        photoDao.markDeleted(photoId, deletedAt = now, syncStatus = SyncStatus.PENDING)
    }

    /**
     * Soft-deletes (unties) a knot and its photos. Returns the `deletedAt` timestamp
     * so [restoreKnot] can losslessly undo both log and photos within the 3-second window.
     */
    suspend fun untieKnot(logId: String): Long = database.withTransaction {
        val deletedAt = System.currentTimeMillis()
        logDao.markDeleted(logId, deletedAt = deletedAt, syncStatus = SyncStatus.PENDING)
        photoDao.markDeletedByLogId(logId, deletedAt = deletedAt, syncStatus = SyncStatus.PENDING)
        deletedAt
    }

    /**
     * Restores a soft-deleted knot (and its photos if [deletedAt] is provided) within the 3s undo window.
     */
    suspend fun restoreKnot(logId: String, deletedAt: Long? = null) = database.withTransaction {
        val now = System.currentTimeMillis()
        logDao.restoreLog(logId, updatedAt = now, syncStatus = SyncStatus.PENDING)
        if (deletedAt != null) {
            photoDao.restoreByLogId(
                logId = logId,
                deletedAt = deletedAt,
                updatedAt = now,
                syncStatus = SyncStatus.PENDING
            )
        }
    }
}
