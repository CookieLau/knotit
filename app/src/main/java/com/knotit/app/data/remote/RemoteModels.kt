package com.knotit.app.data.remote

import com.knotit.app.data.local.EventEntity
import com.knotit.app.data.local.KnotLogEntity
import com.knotit.app.data.local.KnotPhotoEntity
import com.knotit.app.data.local.PhotoCompressor
import com.knotit.app.data.local.SyncStatus
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.OffsetDateTime

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RemoteProfile(
    val id: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("updated_at") val updatedAt: String
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RemoteEvent(
    val id: String,
    @SerialName("user_id") val userId: String,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) @SerialName("parent_id") val parentId: String? = null,
    val name: String,
    @SerialName("color_key") val colorKey: String,
    @SerialName("cadence_type") val cadenceType: String,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) @SerialName("threshold_days") val thresholdDays: Int? = null,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) @SerialName("anchor_date") val anchorDate: String? = null,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) @SerialName("remind_advance_days") val remindAdvanceDays: Int = 0,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) @SerialName("reminder_enabled") val reminderEnabled: Boolean = false,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) @SerialName("deleted_at") val deletedAt: String? = null
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RemoteKnotLog(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("event_id") val eventId: String,
    @SerialName("occurred_at") val occurredAt: String,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) @SerialName("ended_at") val endedAt: String? = null,
    @SerialName("local_date") val localDate: String,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) @SerialName("pending_sub_selection") val pendingSubSelection: Boolean = false,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) val note: String = "",
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) @SerialName("deleted_at") val deletedAt: String? = null
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RemoteKnotPhoto(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("log_id") val logId: String,
    @SerialName("remote_path") val remotePath: String,
    @SerialName("size_bytes") val sizeBytes: Int,
    val width: Int,
    val height: Int,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) @SerialName("deleted_at") val deletedAt: String? = null
)

internal object TimestampCodec {
    fun toIso(epochMillis: Long): String = Instant.ofEpochMilli(epochMillis).toString()

    fun fromIso(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        return runCatching { Instant.parse(iso).toEpochMilli() }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(iso).toInstant().toEpochMilli() }.getOrNull()
    }
}

internal fun EventEntity.toRemote(userId: String): RemoteEvent = RemoteEvent(
    id = id,
    userId = this.userId ?: userId,
    parentId = parentId,
    name = name,
    colorKey = colorKey,
    cadenceType = cadenceType,
    thresholdDays = thresholdDays,
    anchorDate = anchorDate,
    remindAdvanceDays = remindAdvanceDays,
    reminderEnabled = reminderEnabled,
    sortOrder = sortOrder,
    createdAt = TimestampCodec.toIso(createdAt),
    updatedAt = TimestampCodec.toIso(updatedAt),
    deletedAt = deletedAt?.let { TimestampCodec.toIso(it) }
)

internal fun RemoteEvent.toLocal(): EventEntity = EventEntity(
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
    createdAt = TimestampCodec.fromIso(createdAt) ?: System.currentTimeMillis(),
    updatedAt = TimestampCodec.fromIso(updatedAt) ?: System.currentTimeMillis(),
    deletedAt = TimestampCodec.fromIso(deletedAt),
    syncStatus = SyncStatus.SYNCED
)

internal fun KnotLogEntity.toRemote(userId: String): RemoteKnotLog = RemoteKnotLog(
    id = id,
    userId = this.userId ?: userId,
    eventId = eventId,
    occurredAt = TimestampCodec.toIso(occurredAt),
    endedAt = endedAt?.let { TimestampCodec.toIso(it) },
    localDate = localDate,
    pendingSubSelection = pendingSubSelection,
    note = note,
    createdAt = TimestampCodec.toIso(createdAt),
    updatedAt = TimestampCodec.toIso(updatedAt),
    deletedAt = deletedAt?.let { TimestampCodec.toIso(it) }
)

internal fun RemoteKnotLog.toLocal(): KnotLogEntity = KnotLogEntity(
    id = id,
    userId = userId,
    eventId = eventId,
    occurredAt = TimestampCodec.fromIso(occurredAt) ?: System.currentTimeMillis(),
    endedAt = TimestampCodec.fromIso(endedAt),
    localDate = localDate,
    pendingSubSelection = pendingSubSelection,
    note = note,
    createdAt = TimestampCodec.fromIso(createdAt) ?: System.currentTimeMillis(),
    updatedAt = TimestampCodec.fromIso(updatedAt) ?: System.currentTimeMillis(),
    deletedAt = TimestampCodec.fromIso(deletedAt),
    syncStatus = SyncStatus.SYNCED
)

internal fun KnotPhotoEntity.toRemote(userId: String, resolvedRemotePath: String): RemoteKnotPhoto =
    RemoteKnotPhoto(
        id = id,
        userId = this.userId ?: userId,
        logId = logId,
        remotePath = resolvedRemotePath,
        sizeBytes = sizeBytes,
        width = width,
        height = height,
        sortOrder = sortOrder,
        createdAt = TimestampCodec.toIso(createdAt),
        updatedAt = TimestampCodec.toIso(updatedAt),
        deletedAt = deletedAt?.let { TimestampCodec.toIso(it) }
    )

internal fun RemoteKnotPhoto.toLocal(): KnotPhotoEntity = KnotPhotoEntity(
    id = id,
    userId = userId,
    logId = logId,
    localUri = "${PhotoCompressor.PHOTOS_DIR}/$id.webp",
    remotePath = remotePath,
    sizeBytes = sizeBytes,
    width = width,
    height = height,
    sortOrder = sortOrder,
    createdAt = TimestampCodec.fromIso(createdAt) ?: System.currentTimeMillis(),
    updatedAt = TimestampCodec.fromIso(updatedAt) ?: System.currentTimeMillis(),
    deletedAt = TimestampCodec.fromIso(deletedAt),
    syncStatus = SyncStatus.SYNCED
)
