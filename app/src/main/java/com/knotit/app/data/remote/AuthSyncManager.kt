package com.knotit.app.data.remote

import android.content.Context
import com.knotit.app.data.local.KnotDatabase
import com.knotit.app.data.local.PhotoCompressor
import com.knotit.app.data.local.SyncStatus
import com.knotit.app.data.local.UserPreferencesRepository
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

sealed interface SyncResult {
    data class Success(
        val pushedEvents: Int,
        val pushedLogs: Int,
        val pushedPhotos: Int,
        val pulledEvents: Int,
        val pulledLogs: Int,
        val pulledPhotos: Int
    ) : SyncResult

    data class Skipped(val reason: String) : SyncResult
    data class OfflineOrPaused(val userMessage: String) : SyncResult
}

class AuthSyncManager(
    private val context: Context,
    private val database: KnotDatabase,
    private val preferencesRepository: UserPreferencesRepository
) {
    companion object {
        const val PHOTO_BUCKET = "knot-photos"
        const val OFFLINE_MESSAGE = "云端暂未连接，所有记录已安全保存在本机"
    }

    private val syncMutex = Mutex()

    private fun clientOrNull(): SupabaseClient? = SupabaseClientProvider.getOrNull()

    val isCloudConfigured: Boolean get() = SupabaseClientProvider.isConfigured

    suspend fun signInWithGoogleIdToken(
        idToken: String,
        rawNonce: String? = null,
        fallbackDisplayName: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        val client = clientOrNull()
            ?: return@withContext Result.failure(IllegalStateException("未配置 Supabase 云服务地址"))

        runCatching {
            client.auth.signInWith(IDToken) {
                this.idToken = idToken
                provider = Google
                if (!rawNonce.isNullOrBlank()) {
                    nonce = rawNonce
                }
            }
            val user = client.auth.currentUserOrNull()
                ?: throw IllegalStateException("Google 登录成功但未能读取用户信息")

            preferencesRepository.setSignedInAccount(user.id, user.email)
            val currentPrefs = preferencesRepository.getPreferences()
            if (currentPrefs.displayName == "旅人" && !fallbackDisplayName.isNullOrBlank()) {
                preferencesRepository.setDisplayName(fallbackDisplayName)
            }

            backfillLocalUserId(user.id)
            syncNow()
            user.id
        }
    }

    suspend fun signOut(clearLocalData: Boolean = false): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            clientOrNull()?.let { client ->
                runCatching { client.auth.signOut() }
            }
            if (clearLocalData) {
                database.knotPhotoDao().deleteAll()
                database.knotLogDao().deleteAll()
                database.eventDao().deleteAll()
                File(context.filesDir, PhotoCompressor.PHOTOS_DIR).deleteRecursively()
            }
            preferencesRepository.clearSyncAccountState()
        }
    }

    suspend fun syncNow(): SyncResult = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            val client = clientOrNull()
                ?: return@withContext SyncResult.Skipped("未配置云端服务")

            val prefs = preferencesRepository.getPreferences()
            val userId = client.auth.currentUserOrNull()?.id ?: prefs.signedInUserId
            if (userId.isNullOrBlank()) {
                return@withContext SyncResult.Skipped("未登录账号")
            }

            try {
                // Step 1: Backfill local userId on first sign-in or offline-created rows
                backfillLocalUserId(userId)

                // Step 2: Push profile display_name
                runCatching {
                    client.from("profiles").upsert(
                        RemoteProfile(
                            id = userId,
                            displayName = prefs.displayName,
                            updatedAt = TimestampCodec.toIso(System.currentTimeMillis())
                        )
                    )
                }

                // Step 3: Push PENDING in strict topological order: events -> knot_logs -> knot_photos
                val pendingEvents = database.eventDao().getBySyncStatus(SyncStatus.PENDING)
                var pushedEvents = 0
                if (pendingEvents.isNotEmpty()) {
                    // Parents first, then children
                    val parents = pendingEvents.filter { it.parentId == null }
                    val children = pendingEvents.filter { it.parentId != null }
                    if (parents.isNotEmpty()) {
                        client.from("events").upsert(parents.map { it.toRemote(userId) })
                        database.eventDao().updateSyncStatus(parents.map { it.id }, SyncStatus.SYNCED)
                        pushedEvents += parents.size
                    }
                    if (children.isNotEmpty()) {
                        client.from("events").upsert(children.map { it.toRemote(userId) })
                        database.eventDao().updateSyncStatus(children.map { it.id }, SyncStatus.SYNCED)
                        pushedEvents += children.size
                    }
                }

                val pendingLogs = database.knotLogDao().getBySyncStatus(SyncStatus.PENDING)
                var pushedLogs = 0
                if (pendingLogs.isNotEmpty()) {
                    client.from("knot_logs").upsert(pendingLogs.map { it.toRemote(userId) })
                    database.knotLogDao().updateSyncStatus(pendingLogs.map { it.id }, SyncStatus.SYNCED)
                    pushedLogs = pendingLogs.size
                }

                val pendingPhotos = database.knotPhotoDao().getBySyncStatus(SyncStatus.PENDING)
                var pushedPhotos = 0
                if (pendingPhotos.isNotEmpty() && prefs.photoCloudSyncEnabled) {
                    val bucket = client.storage.from(PHOTO_BUCKET)
                    for (photo in pendingPhotos) {
                        val remotePath = photo.remotePath.ifBlank {
                            "$userId/${photo.logId}/${photo.id}.webp"
                        }
                        if (photo.deletedAt == null) {
                            val localFile = File(context.filesDir, photo.localUri)
                            if (localFile.exists() && localFile.isFile) {
                                bucket.upload(remotePath, localFile.readBytes()) {
                                    upsert = true
                                    contentType = ContentType("image", "webp")
                                }
                            }
                        } else {
                            runCatching { bucket.delete(remotePath) }
                        }
                        client.from("knot_photos").upsert(photo.toRemote(userId, remotePath))
                        database.knotPhotoDao().markSynced(photo.id, remotePath, SyncStatus.SYNCED)
                        pushedPhotos++
                    }
                }

                // Step 4: Pull delta changes (updated_at > lastSyncTimestamp) with LWW
                val sinceIso = TimestampCodec.toIso(prefs.lastSyncTimestamp)

                val remoteEvents = client.from("events").select {
                    filter {
                        eq("user_id", userId)
                        if (prefs.lastSyncTimestamp > 0L) {
                            gt("updated_at", sinceIso)
                        }
                    }
                }.decodeList<RemoteEvent>()

                val orderedRemoteEvents = remoteEvents.sortedBy { if (it.parentId == null) 0 else 1 }
                var pulledEvents = 0
                for (remote in orderedRemoteEvents) {
                    val incoming = remote.toLocal()
                    val existing = database.eventDao().getById(incoming.id)
                    if (existing == null || incoming.updatedAt > existing.updatedAt) {
                        database.eventDao().upsert(incoming)
                        pulledEvents++
                    }
                }

                val remoteLogs = client.from("knot_logs").select {
                    filter {
                        eq("user_id", userId)
                        if (prefs.lastSyncTimestamp > 0L) {
                            gt("updated_at", sinceIso)
                        }
                    }
                }.decodeList<RemoteKnotLog>()

                var pulledLogs = 0
                for (remote in remoteLogs) {
                    val incoming = remote.toLocal()
                    val existing = database.knotLogDao().getById(incoming.id)
                    if (existing == null || incoming.updatedAt > existing.updatedAt) {
                        if (database.eventDao().getById(incoming.eventId) != null) {
                            database.knotLogDao().upsert(incoming)
                            pulledLogs++
                        }
                    }
                }

                val remotePhotos = client.from("knot_photos").select {
                    filter {
                        eq("user_id", userId)
                        if (prefs.lastSyncTimestamp > 0L) {
                            gt("updated_at", sinceIso)
                        }
                    }
                }.decodeList<RemoteKnotPhoto>()

                var pulledPhotos = 0
                for (remote in remotePhotos) {
                    val incoming = remote.toLocal()
                    val existing = database.knotPhotoDao().getById(incoming.id)
                    if (existing == null || incoming.updatedAt > existing.updatedAt) {
                        if (database.knotLogDao().getById(incoming.logId) != null) {
                            database.knotPhotoDao().upsert(incoming)
                            pulledPhotos++
                        }
                    }
                }

                val now = System.currentTimeMillis()
                preferencesRepository.setLastSyncTimestamp(now)
                preferencesRepository.setLastSyncMessage("已同步")

                SyncResult.Success(
                    pushedEvents = pushedEvents,
                    pushedLogs = pushedLogs,
                    pushedPhotos = pushedPhotos,
                    pulledEvents = pulledEvents,
                    pulledLogs = pulledLogs,
                    pulledPhotos = pulledPhotos
                )
            } catch (_: Throwable) {
                // Graceful offline / Supabase free-tier 7-day pause handling:
                // Keep all local PENDING rows intact and surface a gentle message.
                preferencesRepository.setLastSyncMessage(OFFLINE_MESSAGE)
                SyncResult.OfflineOrPaused(OFFLINE_MESSAGE)
            }
        }
    }

    /**
     * Lazy-downloads a remote photo to local sandbox cache if not already present.
     */
    suspend fun ensureLocalPhoto(photoId: String): File? = withContext(Dispatchers.IO) {
        val photo = database.knotPhotoDao().getById(photoId) ?: return@withContext null
        val localFile = File(context.filesDir, photo.localUri)
        if (localFile.exists() && localFile.length() > 0) return@withContext localFile

        val client = clientOrNull() ?: return@withContext null
        if (photo.remotePath.isBlank()) return@withContext null

        runCatching {
            val bytes = client.storage.from(PHOTO_BUCKET).downloadAuthenticated(photo.remotePath)
            localFile.parentFile?.mkdirs()
            localFile.writeBytes(bytes)
            localFile
        }.getOrNull()
    }

    /**
     * Deletes all cloud data for the current signed-in user (Storage objects + tables)
     * and signs out, fulfilling privacy compliance.
     */
    suspend fun deleteCloudAccountData(): Result<Unit> = withContext(Dispatchers.IO) {
        val client = clientOrNull()
            ?: return@withContext Result.failure(IllegalStateException("未配置云端服务"))

        val userId = client.auth.currentUserOrNull()?.id
            ?: preferencesRepository.getPreferences().signedInUserId
            ?: return@withContext Result.failure(IllegalStateException("当前未登录"))

        runCatching {
            // 1. Delete cloud storage photos
            val remotePhotos = runCatching {
                client.from("knot_photos").select {
                    filter { eq("user_id", userId) }
                }.decodeList<RemoteKnotPhoto>()
            }.getOrDefault(emptyList())

            val paths = remotePhotos.mapNotNull { it.remotePath.takeIf { p -> p.isNotBlank() } }
            if (paths.isNotEmpty()) {
                runCatching { client.storage.from(PHOTO_BUCKET).delete(paths) }
            }

            // 2. Delete table rows in reverse FK order
            client.from("knot_photos").delete { filter { eq("user_id", userId) } }
            client.from("knot_logs").delete { filter { eq("user_id", userId) } }
            client.from("events").delete { filter { eq("user_id", userId) } }
            runCatching { client.from("profiles").delete { filter { eq("id", userId) } } }

            // 3. Sign out & clear cloud sync metadata (preserve local data unless user clears it)
            runCatching { client.auth.signOut() }
            preferencesRepository.clearSyncAccountState()
        }
    }

    private suspend fun backfillLocalUserId(userId: String) {
        database.eventDao().backfillUserId(userId, SyncStatus.PENDING)
        database.knotLogDao().backfillUserId(userId, SyncStatus.PENDING)
        database.knotPhotoDao().backfillUserId(userId, SyncStatus.PENDING)
    }
}
