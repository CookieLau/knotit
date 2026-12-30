package com.knotit.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface KnotPhotoDao {

    @Query("SELECT * FROM knot_photos WHERE deleted_at IS NULL ORDER BY sort_order ASC, created_at ASC")
    fun observeAllActivePhotos(): Flow<List<KnotPhotoEntity>>

    @Query("SELECT * FROM knot_photos WHERE log_id = :logId AND deleted_at IS NULL ORDER BY sort_order ASC, created_at ASC")
    fun observePhotosForLog(logId: String): Flow<List<KnotPhotoEntity>>

    @Query("SELECT * FROM knot_photos WHERE deleted_at IS NULL ORDER BY sort_order ASC, created_at ASC")
    suspend fun getAllActivePhotos(): List<KnotPhotoEntity>

    @Query("SELECT * FROM knot_photos WHERE log_id = :logId AND deleted_at IS NULL ORDER BY sort_order ASC, created_at ASC")
    suspend fun getPhotosForLog(logId: String): List<KnotPhotoEntity>

    @Query("SELECT * FROM knot_photos WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): KnotPhotoEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(photo: KnotPhotoEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(photos: List<KnotPhotoEntity>)

    @Query("UPDATE knot_photos SET deleted_at = :deletedAt, updated_at = :deletedAt, sync_status = :syncStatus WHERE id = :id")
    suspend fun markDeleted(
        id: String,
        deletedAt: Long,
        syncStatus: String = SyncStatus.PENDING
    )

    @Query("UPDATE knot_photos SET deleted_at = :deletedAt, updated_at = :deletedAt, sync_status = :syncStatus WHERE log_id = :logId AND deleted_at IS NULL")
    suspend fun markDeletedByLogId(
        logId: String,
        deletedAt: Long,
        syncStatus: String = SyncStatus.PENDING
    )

    @Query("UPDATE knot_photos SET deleted_at = NULL, updated_at = :updatedAt, sync_status = :syncStatus WHERE log_id = :logId AND deleted_at = :deletedAt")
    suspend fun restoreByLogId(
        logId: String,
        deletedAt: Long,
        updatedAt: Long,
        syncStatus: String = SyncStatus.PENDING
    )

    @Query("SELECT * FROM knot_photos WHERE sync_status = :status ORDER BY created_at ASC")
    suspend fun getBySyncStatus(status: String = SyncStatus.PENDING): List<KnotPhotoEntity>

    @Query("UPDATE knot_photos SET sync_status = :status, remote_path = :remotePath WHERE id = :id")
    suspend fun markSynced(id: String, remotePath: String, status: String = SyncStatus.SYNCED)

    @Query("UPDATE knot_photos SET sync_status = :status WHERE id IN (:ids)")
    suspend fun updateSyncStatus(ids: List<String>, status: String = SyncStatus.SYNCED)

    @Query("UPDATE knot_photos SET user_id = :userId, sync_status = :syncStatus WHERE user_id IS NULL")
    suspend fun backfillUserId(userId: String, syncStatus: String = SyncStatus.PENDING)

    @Query("DELETE FROM knot_photos")
    suspend fun deleteAll()
}
