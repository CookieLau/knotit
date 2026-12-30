package com.knotit.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object SyncStatus {
    const val PENDING = "PENDING"
    const val SYNCED = "SYNCED"
}

@Entity(
    tableName = "events",
    foreignKeys = [
        ForeignKey(
            entity = EventEntity::class,
            parentColumns = ["id"],
            childColumns = ["parent_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["parent_id"]),
        Index(value = ["deleted_at"]),
        Index(value = ["sync_status"]),
        Index(value = ["sort_order"])
    ]
)
data class EventEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "user_id")
    val userId: String? = null,
    @ColumnInfo(name = "parent_id")
    val parentId: String? = null,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "color_key")
    val colorKey: String,
    @ColumnInfo(name = "cadence_type")
    val cadenceType: String,
    @ColumnInfo(name = "threshold_days")
    val thresholdDays: Int? = null,
    @ColumnInfo(name = "anchor_date")
    val anchorDate: String? = null,
    @ColumnInfo(name = "remind_advance_days")
    val remindAdvanceDays: Int = 0,
    @ColumnInfo(name = "reminder_enabled")
    val reminderEnabled: Boolean = false,
    @ColumnInfo(name = "sort_order")
    val sortOrder: Int = 0,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    @ColumnInfo(name = "deleted_at")
    val deletedAt: Long? = null,
    @ColumnInfo(name = "sync_status")
    val syncStatus: String = SyncStatus.PENDING
)

@Entity(
    tableName = "knot_logs",
    foreignKeys = [
        ForeignKey(
            entity = EventEntity::class,
            parentColumns = ["id"],
            childColumns = ["event_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["event_id"]),
        Index(value = ["local_date"]),
        Index(value = ["deleted_at"]),
        Index(value = ["pending_sub_selection"]),
        Index(value = ["sync_status"])
    ]
)
data class KnotLogEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "user_id")
    val userId: String? = null,
    @ColumnInfo(name = "event_id")
    val eventId: String,
    @ColumnInfo(name = "occurred_at")
    val occurredAt: Long,
    @ColumnInfo(name = "ended_at")
    val endedAt: Long? = null,
    @ColumnInfo(name = "local_date")
    val localDate: String,
    @ColumnInfo(name = "pending_sub_selection")
    val pendingSubSelection: Boolean = false,
    @ColumnInfo(name = "note")
    val note: String = "",
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    @ColumnInfo(name = "deleted_at")
    val deletedAt: Long? = null,
    @ColumnInfo(name = "sync_status")
    val syncStatus: String = SyncStatus.PENDING
)

@Entity(
    tableName = "knot_photos",
    foreignKeys = [
        ForeignKey(
            entity = KnotLogEntity::class,
            parentColumns = ["id"],
            childColumns = ["log_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["log_id"]),
        Index(value = ["deleted_at"]),
        Index(value = ["sync_status"])
    ]
)
data class KnotPhotoEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "user_id")
    val userId: String? = null,
    @ColumnInfo(name = "log_id")
    val logId: String,
    @ColumnInfo(name = "local_uri")
    val localUri: String,
    @ColumnInfo(name = "remote_path")
    val remotePath: String = "",
    @ColumnInfo(name = "size_bytes")
    val sizeBytes: Int,
    @ColumnInfo(name = "width")
    val width: Int,
    @ColumnInfo(name = "height")
    val height: Int,
    @ColumnInfo(name = "sort_order")
    val sortOrder: Int = 0,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    @ColumnInfo(name = "deleted_at")
    val deletedAt: Long? = null,
    @ColumnInfo(name = "sync_status")
    val syncStatus: String = SyncStatus.PENDING
)
