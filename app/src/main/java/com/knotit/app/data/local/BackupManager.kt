package com.knotit.app.data.local

import android.content.Context
import androidx.room.withTransaction
import com.knotit.app.BuildConfig
import com.knotit.app.domain.CadenceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class BackupManifest(
    @SerialName("schema_version") val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    @SerialName("exported_at") val exportedAt: String,
    @SerialName("app_version") val appVersion: String = BuildConfig.VERSION_NAME
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

@Serializable
data class BackupEventDto(
    val id: String,
    @SerialName("user_id") val userId: String? = null,
    @SerialName("parent_id") val parentId: String? = null,
    val name: String,
    @SerialName("color_key") val colorKey: String,
    @SerialName("cadence_type") val cadenceType: String,
    @SerialName("threshold_days") val thresholdDays: Int? = null,
    @SerialName("anchor_date") val anchorDate: String? = null,
    @SerialName("remind_advance_days") val remindAdvanceDays: Int = 0,
    @SerialName("reminder_enabled") val reminderEnabled: Boolean = false,
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("created_at") val createdAt: Long,
    @SerialName("updated_at") val updatedAt: Long
)

@Serializable
data class BackupKnotLogDto(
    val id: String,
    @SerialName("user_id") val userId: String? = null,
    @SerialName("event_id") val eventId: String,
    @SerialName("occurred_at") val occurredAt: Long,
    @SerialName("ended_at") val endedAt: Long? = null,
    @SerialName("local_date") val localDate: String,
    @SerialName("pending_sub_selection") val pendingSubSelection: Boolean = false,
    val note: String = "",
    @SerialName("created_at") val createdAt: Long,
    @SerialName("updated_at") val updatedAt: Long
)

@Serializable
data class BackupKnotPhotoDto(
    val id: String,
    @SerialName("user_id") val userId: String? = null,
    @SerialName("log_id") val logId: String,
    @SerialName("local_uri") val localUri: String,
    @SerialName("remote_path") val remotePath: String = "",
    @SerialName("size_bytes") val sizeBytes: Int,
    val width: Int,
    val height: Int,
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("created_at") val createdAt: Long,
    @SerialName("updated_at") val updatedAt: Long
)

@Serializable
data class BackupData(
    val events: List<BackupEventDto> = emptyList(),
    @SerialName("knot_logs") val knotLogs: List<BackupKnotLogDto> = emptyList(),
    @SerialName("knot_photos") val knotPhotos: List<BackupKnotPhotoDto> = emptyList()
)

data class ImportResult(
    val eventsImported: Int,
    val logsImported: Int,
    val photosImported: Int
)

object CsvFormatter {

    const val UTF8_BOM = "\uFEFF"
    const val HEADER = "日期,开始时间,结束时间,事项分类,子项名称,待归类状态,节律类型,文字说明,含图片数量"

    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun format(
        events: List<EventEntity>,
        logs: List<KnotLogEntity>,
        photos: List<KnotPhotoEntity>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val activeEvents = events.filter { it.deletedAt == null }.associateBy { it.id }
        val photoCountByLog = photos
            .filter { it.deletedAt == null }
            .groupingBy { it.logId }
            .eachCount()

        val sortedLogs = logs
            .filter { it.deletedAt == null }
            .sortedWith(compareByDescending<KnotLogEntity> { it.localDate }.thenByDescending { it.occurredAt })

        val sb = StringBuilder()
        sb.append(UTF8_BOM)
        sb.append(HEADER).append("\r\n")

        for (log in sortedLogs) {
            val event = activeEvents[log.eventId] ?: continue
            val parent = event.parentId?.let { activeEvents[it] }

            val topLevelName = parent?.name ?: event.name
            val subLevelName = if (parent != null) event.name else ""
            val startTime = Instant.ofEpochMilli(log.occurredAt).atZone(zoneId).format(timeFormatter)
            val endTime = log.endedAt?.let {
                Instant.ofEpochMilli(it).atZone(zoneId).format(timeFormatter)
            } ?: ""
            val pendingLabel = if (log.pendingSubSelection) "待归类" else ""
            val effectiveCadence = if (event.cadenceType == CadenceType.INHERIT.wireValue && parent != null) {
                CadenceType.fromString(parent.cadenceType)
            } else {
                CadenceType.fromString(event.cadenceType)
            }
            val photoCount = photoCountByLog[log.id] ?: 0

            val row = listOf(
                log.localDate,
                startTime,
                endTime,
                topLevelName,
                subLevelName,
                pendingLabel,
                effectiveCadence.displayNameZh,
                log.note,
                photoCount.toString()
            ).joinToString(",") { escapeField(it) }

            sb.append(row).append("\r\n")
        }

        return sb.toString()
    }

    fun escapeField(raw: String): String {
        val needsQuoting = raw.contains(',') || raw.contains('"') || raw.contains('\n') || raw.contains('\r')
        if (!needsQuoting) return raw
        return "\"${raw.replace("\"", "\"\"")}\""
    }
}

class BackupManager(
    private val context: Context,
    private val database: KnotDatabase
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportBackupZip(outputStream: OutputStream) = withContext(Dispatchers.IO) {
        val activeEvents = database.eventDao().getAllActiveEvents()
        val activeLogs = database.knotLogDao().getAllActiveLogs()
        val activePhotos = database.knotPhotoDao().getAllActivePhotos()

        val manifest = BackupManifest(
            schemaVersion = BackupManifest.CURRENT_SCHEMA_VERSION,
            exportedAt = Instant.now().toString(),
            appVersion = BuildConfig.VERSION_NAME
        )

        val backupData = BackupData(
            events = activeEvents.map { it.toBackupDto() },
            knotLogs = activeLogs.map { it.toBackupDto() },
            knotPhotos = activePhotos.map { it.toBackupDto() }
        )

        ZipOutputStream(outputStream).use { zos ->
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write(json.encodeToString(manifest).toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("data.json"))
            zos.write(json.encodeToString(backupData).toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            for (photo in activePhotos) {
                val photoFile = File(context.filesDir, photo.localUri)
                if (photoFile.exists() && photoFile.isFile) {
                    val entryName = "${PhotoCompressor.PHOTOS_DIR}/${photoFile.name}"
                    zos.putNextEntry(ZipEntry(entryName))
                    photoFile.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
            zos.flush()
        }
    }

    suspend fun importBackupZipOrJson(
        inputStream: InputStream,
        isZip: Boolean
    ): ImportResult = withContext(Dispatchers.IO) {
        var manifest: BackupManifest? = null
        var dataJsonText: String? = null
        val photosDir = File(context.filesDir, PhotoCompressor.PHOTOS_DIR).apply { mkdirs() }

        if (isZip) {
            ZipInputStream(inputStream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val name = entry.name
                        when {
                            name == "manifest.json" -> {
                                val text = readEntryBytes(zis).toString(Charsets.UTF_8)
                                manifest = json.decodeFromString<BackupManifest>(text)
                            }
                            name == "data.json" -> {
                                dataJsonText = readEntryBytes(zis).toString(Charsets.UTF_8)
                            }
                            name.startsWith("${PhotoCompressor.PHOTOS_DIR}/") && name.endsWith(".webp") -> {
                                val safeFileName = File(name).name
                                if (safeFileName.isNotBlank() && !safeFileName.contains("..")) {
                                    val dest = File(photosDir, safeFileName)
                                    dest.outputStream().use { out ->
                                        zis.copyTo(out)
                                    }
                                }
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            val parsedManifest = manifest
                ?: throw IllegalArgumentException("备份包缺少 manifest.json")
            require(parsedManifest.schemaVersion <= BackupManifest.CURRENT_SCHEMA_VERSION) {
                "不支持的备份格式版本: ${parsedManifest.schemaVersion}"
            }
        } else {
            dataJsonText = inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        }

        val rawData = dataJsonText
            ?: throw IllegalArgumentException("备份文件缺少 data.json")
        val backupData = json.decodeFromString<BackupData>(rawData)

        mergeBackupData(backupData)
    }

    suspend fun exportCsv(
        outputStream: OutputStream,
        zoneId: ZoneId = ZoneId.systemDefault()
    ) = withContext(Dispatchers.IO) {
        val events = database.eventDao().getAllActiveEvents()
        val logs = database.knotLogDao().getAllActiveLogs()
        val photos = database.knotPhotoDao().getAllActivePhotos()

        val csvContent = CsvFormatter.format(events, logs, photos, zoneId)
        outputStream.write(csvContent.toByteArray(Charsets.UTF_8))
        outputStream.flush()
    }

    private suspend fun mergeBackupData(data: BackupData): ImportResult = database.withTransaction {
        val eventDao = database.eventDao()
        val logDao = database.knotLogDao()
        val photoDao = database.knotPhotoDao()

        var eventsImported = 0
        var logsImported = 0
        var photosImported = 0

        // Parents first, then children to satisfy FK constraints
        val orderedEvents = data.events.sortedBy { if (it.parentId == null) 0 else 1 }
        for (dto in orderedEvents) {
            val existing = eventDao.getById(dto.id)
            if (existing == null || dto.updatedAt >= existing.updatedAt) {
                eventDao.upsert(dto.toEntity())
                eventsImported++
            }
        }

        for (dto in data.knotLogs) {
            if (eventDao.getById(dto.eventId) == null) continue
            val existing = logDao.getById(dto.id)
            if (existing == null || dto.updatedAt >= existing.updatedAt) {
                logDao.upsert(dto.toEntity())
                logsImported++
            }
        }

        for (dto in data.knotPhotos) {
            if (logDao.getById(dto.logId) == null) continue
            val existing = photoDao.getById(dto.id)
            if (existing == null || dto.updatedAt >= existing.updatedAt) {
                photoDao.upsert(dto.toEntity())
                photosImported++
            }
        }

        ImportResult(
            eventsImported = eventsImported,
            logsImported = logsImported,
            photosImported = photosImported
        )
    }

    private fun readEntryBytes(zis: ZipInputStream): ByteArray {
        val buffer = ByteArrayOutputStream()
        zis.copyTo(buffer)
        return buffer.toByteArray()
    }

    private fun EventEntity.toBackupDto() = BackupEventDto(
        id = id,
        userId = userId,
        parentId = parentId,
        name = name,
        colorKey = colorKey,
        cadenceType = cadenceType,
        thresholdDays = thresholdDays,
        anchorDate = anchorDate,
        remindAdvanceDays = remindAdvanceDays,
        reminderEnabled = reminderEnabled,
        sortOrder = sortOrder,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun BackupEventDto.toEntity() = EventEntity(
        id = id,
        userId = userId,
        parentId = parentId,
        name = name,
        colorKey = colorKey,
        cadenceType = cadenceType,
        thresholdDays = thresholdDays,
        anchorDate = anchorDate,
        remindAdvanceDays = remindAdvanceDays,
        reminderEnabled = reminderEnabled,
        sortOrder = sortOrder,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = null,
        syncStatus = SyncStatus.PENDING
    )

    private fun KnotLogEntity.toBackupDto() = BackupKnotLogDto(
        id = id,
        userId = userId,
        eventId = eventId,
        occurredAt = occurredAt,
        endedAt = endedAt,
        localDate = localDate,
        pendingSubSelection = pendingSubSelection,
        note = note,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun BackupKnotLogDto.toEntity() = KnotLogEntity(
        id = id,
        userId = userId,
        eventId = eventId,
        occurredAt = occurredAt,
        endedAt = endedAt,
        localDate = localDate,
        pendingSubSelection = pendingSubSelection,
        note = note,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = null,
        syncStatus = SyncStatus.PENDING
    )

    private fun KnotPhotoEntity.toBackupDto() = BackupKnotPhotoDto(
        id = id,
        userId = userId,
        logId = logId,
        localUri = localUri,
        remotePath = remotePath,
        sizeBytes = sizeBytes,
        width = width,
        height = height,
        sortOrder = sortOrder,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun BackupKnotPhotoDto.toEntity() = KnotPhotoEntity(
        id = id,
        userId = userId,
        logId = logId,
        localUri = localUri,
        remotePath = remotePath,
        sizeBytes = sizeBytes,
        width = width,
        height = height,
        sortOrder = sortOrder,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = null,
        syncStatus = SyncStatus.PENDING
    )
}
