package com.knotit.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface KnotLogDao {

    @Query("SELECT * FROM knot_logs WHERE deleted_at IS NULL ORDER BY occurred_at DESC")
    fun observeAllActiveLogs(): Flow<List<KnotLogEntity>>

    @Query(
        """
        SELECT * FROM knot_logs
        WHERE deleted_at IS NULL
          AND local_date >= :startDate
          AND local_date <= :endDate
        ORDER BY occurred_at ASC
        """
    )
    fun observeLogsInDateRange(startDate: String, endDate: String): Flow<List<KnotLogEntity>>

    @Query(
        """
        SELECT * FROM knot_logs
        WHERE deleted_at IS NULL
          AND local_date = :localDate
        ORDER BY occurred_at ASC
        """
    )
    fun observeLogsForDate(localDate: String): Flow<List<KnotLogEntity>>

    @Query(
        """
        SELECT * FROM knot_logs
        WHERE deleted_at IS NULL
          AND pending_sub_selection = 1
        ORDER BY occurred_at DESC
        """
    )
    fun observePendingTriageLogs(): Flow<List<KnotLogEntity>>

    @Query("SELECT COUNT(*) FROM knot_logs WHERE deleted_at IS NULL")
    fun observeTotalActiveCount(): Flow<Int>

    @Query("SELECT * FROM knot_logs WHERE deleted_at IS NULL ORDER BY occurred_at DESC")
    suspend fun getAllActiveLogs(): List<KnotLogEntity>

    @Query(
        """
        SELECT * FROM knot_logs
        WHERE deleted_at IS NULL
          AND local_date >= :startDate
          AND local_date <= :endDate
        ORDER BY occurred_at ASC
        """
    )
    suspend fun getLogsInDateRange(startDate: String, endDate: String): List<KnotLogEntity>

    @Query(
        """
        SELECT * FROM knot_logs
        WHERE deleted_at IS NULL
          AND event_id IN (:eventIds)
        ORDER BY occurred_at DESC
        """
    )
    suspend fun getActiveLogsForEvents(eventIds: List<String>): List<KnotLogEntity>

    @Query("SELECT * FROM knot_logs WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): KnotLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(log: KnotLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(logs: List<KnotLogEntity>)

    @Update
    suspend fun update(log: KnotLogEntity)

    @Query("UPDATE knot_logs SET deleted_at = :deletedAt, updated_at = :deletedAt, sync_status = :syncStatus WHERE id = :id")
    suspend fun markDeleted(
        id: String,
        deletedAt: Long,
        syncStatus: String = SyncStatus.PENDING
    )

    @Query("UPDATE knot_logs SET deleted_at = NULL, updated_at = :updatedAt, sync_status = :syncStatus WHERE id = :id")
    suspend fun restoreLog(
        id: String,
        updatedAt: Long,
        syncStatus: String = SyncStatus.PENDING
    )

    @Query("UPDATE knot_logs SET deleted_at = :deletedAt, updated_at = :deletedAt, sync_status = :syncStatus WHERE event_id IN (:eventIds) AND deleted_at IS NULL")
    suspend fun markDeletedByEventIds(
        eventIds: List<String>,
        deletedAt: Long,
        syncStatus: String = SyncStatus.PENDING
    )

    @Query("SELECT * FROM knot_logs WHERE sync_status = :status ORDER BY created_at ASC")
    suspend fun getBySyncStatus(status: String = SyncStatus.PENDING): List<KnotLogEntity>

    @Query("UPDATE knot_logs SET sync_status = :status WHERE id IN (:ids)")
    suspend fun updateSyncStatus(ids: List<String>, status: String = SyncStatus.SYNCED)

    @Query("UPDATE knot_logs SET user_id = :userId, sync_status = :syncStatus WHERE user_id IS NULL")
    suspend fun backfillUserId(userId: String, syncStatus: String = SyncStatus.PENDING)

    @Query("DELETE FROM knot_logs")
    suspend fun deleteAll()
}
