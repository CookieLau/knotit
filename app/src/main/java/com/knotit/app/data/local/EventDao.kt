package com.knotit.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface EventDao {

    @Query("SELECT * FROM events WHERE deleted_at IS NULL ORDER BY sort_order ASC, created_at ASC")
    fun observeAllActiveEvents(): Flow<List<EventEntity>>

    @Query("SELECT * FROM events WHERE parent_id IS NULL AND deleted_at IS NULL ORDER BY sort_order ASC, created_at ASC")
    fun observeTopLevelEvents(): Flow<List<EventEntity>>

    @Query("SELECT * FROM events WHERE parent_id = :parentId AND deleted_at IS NULL ORDER BY sort_order ASC, created_at ASC")
    fun observeChildEvents(parentId: String): Flow<List<EventEntity>>

    @Query("SELECT * FROM events WHERE deleted_at IS NULL ORDER BY sort_order ASC, created_at ASC")
    suspend fun getAllActiveEvents(): List<EventEntity>

    @Query("SELECT * FROM events WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): EventEntity?

    @Query("SELECT * FROM events WHERE parent_id = :parentId AND deleted_at IS NULL ORDER BY sort_order ASC, created_at ASC")
    suspend fun getChildEvents(parentId: String): List<EventEntity>

    @Query("SELECT COUNT(*) FROM events WHERE parent_id = :parentId AND deleted_at IS NULL")
    suspend fun countActiveChildren(parentId: String): Int

    @Query("SELECT COALESCE(MAX(sort_order), -1) FROM events WHERE parent_id IS NULL AND deleted_at IS NULL")
    suspend fun getMaxTopLevelSortOrder(): Int

    @Query("SELECT COALESCE(MAX(sort_order), -1) FROM events WHERE parent_id = :parentId AND deleted_at IS NULL")
    suspend fun getMaxChildSortOrder(parentId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(event: EventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(events: List<EventEntity>)

    @Update
    suspend fun update(event: EventEntity)

    @Query("UPDATE events SET sort_order = :sortOrder, updated_at = :updatedAt, sync_status = :syncStatus WHERE id = :id")
    suspend fun updateSortOrder(
        id: String,
        sortOrder: Int,
        updatedAt: Long,
        syncStatus: String = SyncStatus.PENDING
    )

    @Query("UPDATE events SET deleted_at = :deletedAt, updated_at = :deletedAt, sync_status = :syncStatus WHERE id = :id OR parent_id = :id")
    suspend fun markDeletedWithChildren(
        id: String,
        deletedAt: Long,
        syncStatus: String = SyncStatus.PENDING
    )

    @Query("SELECT * FROM events WHERE sync_status = :status ORDER BY CASE WHEN parent_id IS NULL THEN 0 ELSE 1 END, created_at ASC")
    suspend fun getBySyncStatus(status: String = SyncStatus.PENDING): List<EventEntity>

    @Query("UPDATE events SET sync_status = :status WHERE id IN (:ids)")
    suspend fun updateSyncStatus(ids: List<String>, status: String = SyncStatus.SYNCED)

    @Query("UPDATE events SET user_id = :userId, sync_status = :syncStatus WHERE user_id IS NULL")
    suspend fun backfillUserId(userId: String, syncStatus: String = SyncStatus.PENDING)

    @Query("DELETE FROM events")
    suspend fun deleteAll()
}
