package com.knotit.app.data.remote

import com.knotit.app.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.serializer.KotlinXSerializer
import io.github.jan.supabase.storage.Storage
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json

object SupabaseClientProvider {

    const val OAUTH_SCHEME = "knotit"
    const val OAUTH_HOST = "auth"
    const val OAUTH_REDIRECT_URL = "$OAUTH_SCHEME://$OAUTH_HOST/callback"

    @OptIn(ExperimentalSerializationApi::class)
    internal val syncJson: Json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        explicitNulls = true
    }

    @Volatile
    private var cachedClient: SupabaseClient? = null

    val isConfigured: Boolean
        get() = BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_ANON_KEY.isNotBlank()

    fun getOrNull(): SupabaseClient? {
        if (!isConfigured) return null
        return cachedClient ?: synchronized(this) {
            cachedClient ?: createSupabaseClient(
                supabaseUrl = BuildConfig.SUPABASE_URL.trim(),
                supabaseKey = BuildConfig.SUPABASE_ANON_KEY.trim()
            ) {
                defaultSerializer = KotlinXSerializer(syncJson)
                install(Auth) {
                    scheme = OAUTH_SCHEME
                    host = OAUTH_HOST
                }
                install(Postgrest)
                install(Storage)
            }.also { cachedClient = it }
        }
    }
}
