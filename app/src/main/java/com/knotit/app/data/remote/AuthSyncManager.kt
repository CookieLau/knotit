package com.knotit.app.data.remote

import android.content.Context
import android.content.Intent
import com.knotit.app.BuildConfig
import com.knotit.app.data.local.KnotDatabase
import com.knotit.app.data.local.PhotoCompressor
import com.knotit.app.data.local.SyncStatus
import com.knotit.app.data.local.UserPreferences
import com.knotit.app.data.local.UserPreferencesRepository
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.handleDeeplinks
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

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

sealed interface EmailSignUpOutcome {
    data class SignedIn(val userId: String) : EmailSignUpOutcome
    data class ConfirmationRequired(val email: String) : EmailSignUpOutcome
}

sealed interface AuthEvent {
    data class SignedIn(val message: String) : AuthEvent
    data class Error(val message: String) : AuthEvent
}

class GoogleProviderDisabledException :
    IllegalStateException(AuthErrorMapper.GOOGLE_PROVIDER_DISABLED_MESSAGE)

object AuthErrorMapper {
    const val GOOGLE_PROVIDER_DISABLED_MESSAGE =
        "服务端尚未启用 Google 登录（请在 Supabase 控制台开启 Google Provider），您可先使用下方邮箱登录开启云同步"
    const val OFFLINE_MESSAGE = "云端暂未连接，所有记录已安全保存在本机"
    const val MIN_PASSWORD_LENGTH = 6

    private val EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
    private val json = Json { ignoreUnknownKeys = true }

    fun validateEmailAndPassword(email: String, password: String): String? {
        val trimmed = email.trim()
        if (trimmed.isEmpty()) return "请输入邮箱地址"
        if (!EMAIL_REGEX.matches(trimmed)) return "邮箱格式不正确，请检查后重试"
        if (password.length < MIN_PASSWORD_LENGTH) return "密码长度需至少 $MIN_PASSWORD_LENGTH 位"
        return null
    }

    fun isOAuthCallbackUri(scheme: String?, host: String?): Boolean {
        return scheme.equals(SupabaseClientProvider.OAUTH_SCHEME, ignoreCase = true) &&
            host.equals(SupabaseClientProvider.OAUTH_HOST, ignoreCase = true)
    }

    fun isGoogleProviderEnabledInSettingsJson(jsonText: String): Boolean? {
        return runCatching {
            val root = json.parseToJsonElement(jsonText).jsonObject
            val external = root["external"]?.jsonObject ?: return null
            external["google"]?.jsonPrimitive?.booleanOrNull
        }.getOrNull()
    }

    fun mapError(throwable: Throwable?): String {
        if (throwable == null) return OFFLINE_MESSAGE
        if (throwable is GoogleProviderDisabledException) {
            return GOOGLE_PROVIDER_DISABLED_MESSAGE
        }
        if (throwable is UnknownHostException ||
            throwable is ConnectException ||
            throwable is SocketTimeoutException
        ) {
            return OFFLINE_MESSAGE
        }
        val combined = buildString {
            var cur: Throwable? = throwable
            var depth = 0
            while (cur != null && depth < 5) {
                cur.message?.let { append(it).append(' ') }
                cur = cur.cause
                depth++
            }
        }
        return mapErrorMessage(combined)
    }

    fun mapErrorMessage(rawMessage: String?): String {
        val msg = rawMessage?.trim().orEmpty()
        if (msg.isEmpty()) return OFFLINE_MESSAGE
        val lower = msg.lowercase()

        return when {
            lower.contains("provider is not enabled") ||
                lower.contains("unsupported provider") ||
                msg.contains("服务端尚未启用 Google 登录") ->
                GOOGLE_PROVIDER_DISABLED_MESSAGE

            lower.contains("invalid login credentials") ||
                lower.contains("invalid_credentials") ->
                "邮箱或密码不正确，请检查后重试"

            lower.contains("email not confirmed") ->
                "该邮箱尚未完成验证，请前往邮箱点击验证链接后再登录"

            lower.contains("user already registered") ||
                lower.contains("already been registered") ||
                lower.contains("email_exists") ->
                "该邮箱已注册，请直接切换到邮箱登录"

            lower.contains("password should be at least") ||
                lower.contains("weak_password") ||
                lower.contains("password is too short") ->
                "密码长度需至少 $MIN_PASSWORD_LENGTH 位，请重新设置"

            lower.contains("unable to validate email") ||
                lower.contains("invalid email") ||
                lower.contains("email_address_invalid") ->
                "邮箱格式不正确，请检查后重试"

            lower.contains("rate limit") ||
                lower.contains("over_email_send_rate_limit") ||
                lower.contains("too many requests") ||
                lower.contains("429") ->
                "操作过于频繁，请稍后再试"

            lower.contains("signup is disabled") ||
                lower.contains("signups not allowed") ->
                "服务端暂未开放新账号注册，请稍后再试"

            lower.contains("unable to resolve host") ||
                lower.contains("failed to connect") ||
                lower.contains("timeout") ||
                lower.contains("network") ||
                lower.contains("no address associated") ->
                OFFLINE_MESSAGE

            msg.startsWith("请输入") ||
                msg.startsWith("邮箱格式") ||
                msg.startsWith("密码长度") ||
                msg.startsWith("未配置") ->
                msg

            else -> "登录未能完成，请检查账号信息或网络后重试"
        }
    }
}

class AuthSyncManager(
    private val context: Context,
    private val database: KnotDatabase,
    private val preferencesRepository: UserPreferencesRepository
) {
    companion object {
        const val PHOTO_BUCKET = "knot-photos"
        const val OFFLINE_MESSAGE = AuthErrorMapper.OFFLINE_MESSAGE
    }

    private val syncMutex = Mutex()
    private val authScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _authEvents = MutableSharedFlow<AuthEvent>(
        replay = 0,
        extraBufferCapacity = 4
    )
    val authEvents: SharedFlow<AuthEvent> = _authEvents.asSharedFlow()

    private fun clientOrNull(): SupabaseClient? = SupabaseClientProvider.getOrNull()

    val isCloudConfigured: Boolean get() = SupabaseClientProvider.isConfigured

    /**
     * Handles `knotit://auth` OAuth PKCE deep-link callbacks forwarded from `MainActivity.onCreate`
     * and `MainActivity.onNewIntent`. Safely ignores unrelated intents.
     */
    fun handleOAuthIntent(intent: Intent?) {
        val safeIntent = intent ?: return
        val data = safeIntent.data ?: return
        if (!AuthErrorMapper.isOAuthCallbackUri(data.scheme, data.host)) return

        val oauthError = data.getQueryParameter("error_description")
            ?: data.getQueryParameter("error")
        if (!oauthError.isNullOrBlank()) {
            val friendly = AuthErrorMapper.mapErrorMessage(oauthError)
            authScope.launch {
                preferencesRepository.setLastSyncMessage(friendly)
                _authEvents.tryEmit(AuthEvent.Error(friendly))
            }
            return
        }

        val client = clientOrNull() ?: return
        runCatching {
            client.handleDeeplinks(safeIntent) { session ->
                authScope.launch {
                    val user = session.user ?: client.auth.currentUserOrNull()
                    if (user != null) {
                        val fallbackName = extractDisplayName(user.userMetadata)
                        completeSignedInSession(
                            userId = user.id,
                            email = user.email,
                            fallbackDisplayName = fallbackName
                        )
                        _authEvents.tryEmit(AuthEvent.SignedIn("登录成功，云端已同步"))
                    } else {
                        val msg = "登录回调已完成，但未能读取账号信息，请重试"
                        preferencesRepository.setLastSyncMessage(msg)
                        _authEvents.tryEmit(AuthEvent.Error(msg))
                    }
                }
            }
        }.onFailure { err ->
            val friendly = AuthErrorMapper.mapError(err)
            authScope.launch {
                preferencesRepository.setLastSyncMessage(friendly)
                _authEvents.tryEmit(AuthEvent.Error(friendly))
            }
        }
    }

    /**
     * Initiates Google OAuth via Supabase Browser/PKCE flow when native Credential Manager
     * (`GOOGLE_WEB_CLIENT_ID`) is not configured. Pre-checks Supabase auth settings so a disabled
     * Google provider produces a friendly in-app hint instead of opening a raw JSON error page.
     */
    suspend fun signInWithGoogleOAuth(): Result<Unit> = withContext(Dispatchers.IO) {
        val client = clientOrNull()
            ?: return@withContext Result.failure(IllegalStateException("未配置 Supabase 云服务地址"))

        runCatching {
            val googleEnabled = checkGoogleProviderEnabled()
            if (googleEnabled == false) {
                throw GoogleProviderDisabledException()
            }
            client.auth.signInWith(Google)
        }
    }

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

            completeSignedInSession(
                userId = user.id,
                email = user.email,
                fallbackDisplayName = fallbackDisplayName ?: extractDisplayName(user.userMetadata)
            )
            user.id
        }
    }

    suspend fun signInWithEmail(
        email: String,
        password: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val validationError = AuthErrorMapper.validateEmailAndPassword(email, password)
        if (validationError != null) {
            return@withContext Result.failure(IllegalArgumentException(validationError))
        }
        val client = clientOrNull()
            ?: return@withContext Result.failure(IllegalStateException("未配置 Supabase 云服务地址"))

        val trimmedEmail = email.trim()
        runCatching {
            client.auth.signInWith(Email) {
                this.email = trimmedEmail
                this.password = password
            }
            val user = client.auth.currentUserOrNull()
                ?: throw IllegalStateException("邮箱登录成功但未能读取用户信息")

            completeSignedInSession(
                userId = user.id,
                email = user.email ?: trimmedEmail,
                fallbackDisplayName = extractDisplayName(user.userMetadata)
            )
            user.id
        }
    }

    suspend fun signUpWithEmail(
        email: String,
        password: String
    ): Result<EmailSignUpOutcome> = withContext(Dispatchers.IO) {
        val validationError = AuthErrorMapper.validateEmailAndPassword(email, password)
        if (validationError != null) {
            return@withContext Result.failure(IllegalArgumentException(validationError))
        }
        val client = clientOrNull()
            ?: return@withContext Result.failure(IllegalStateException("未配置 Supabase 云服务地址"))

        val trimmedEmail = email.trim()
        runCatching {
            val createdUser = client.auth.signUpWith(Email) {
                this.email = trimmedEmail
                this.password = password
            }
            val session = client.auth.currentSessionOrNull()
            val activeUser = client.auth.currentUserOrNull()

            if (session != null && activeUser != null) {
                completeSignedInSession(
                    userId = activeUser.id,
                    email = activeUser.email ?: trimmedEmail,
                    fallbackDisplayName = extractDisplayName(activeUser.userMetadata)
                )
                EmailSignUpOutcome.SignedIn(activeUser.id)
            } else {
                // Supabase returns an obfuscated UserInfo with an empty identities list when
                // email confirmation is on and the email is already registered.
                if (createdUser != null && createdUser.identities?.isEmpty() == true) {
                    throw IllegalStateException("User already registered")
                }
                EmailSignUpOutcome.ConfirmationRequired(trimmedEmail)
            }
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

    private suspend fun completeSignedInSession(
        userId: String,
        email: String?,
        fallbackDisplayName: String?
    ) {
        preferencesRepository.setSignedInAccount(userId, email)
        val currentPrefs = preferencesRepository.getPreferences()
        if (currentPrefs.displayName == UserPreferences.DEFAULT_DISPLAY_NAME &&
            !fallbackDisplayName.isNullOrBlank()
        ) {
            preferencesRepository.setDisplayName(fallbackDisplayName)
        }
        backfillLocalUserId(userId)
        syncNow()
    }

    private fun extractDisplayName(metadata: JsonObject?): String? {
        if (metadata == null) return null
        return metadata["full_name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: metadata["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
    }

    private fun checkGoogleProviderEnabled(): Boolean? {
        val baseUrl = BuildConfig.SUPABASE_URL.trim().trimEnd('/')
        val anonKey = BuildConfig.SUPABASE_ANON_KEY.trim()
        if (baseUrl.isBlank() || anonKey.isBlank()) return null

        val conn = (URL("$baseUrl/auth/v1/settings").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5_000
            readTimeout = 5_000
            setRequestProperty("apikey", anonKey)
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = conn.responseCode
            if (code in 200..299) {
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                AuthErrorMapper.isGoogleProviderEnabledInSettingsJson(body)
            } else {
                null
            }
        } catch (e: IOException) {
            throw e
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun backfillLocalUserId(userId: String) {
        database.eventDao().backfillUserId(userId, SyncStatus.PENDING)
        database.knotLogDao().backfillUserId(userId, SyncStatus.PENDING)
        database.knotPhotoDao().backfillUserId(userId, SyncStatus.PENDING)
    }
}
