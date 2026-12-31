package com.knotit.app.data.remote

import com.knotit.app.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.storage.Storage

object SupabaseClientProvider {

    const val OAUTH_SCHEME = "knotit"
    const val OAUTH_HOST = "auth"
    const val OAUTH_REDIRECT_URL = "$OAUTH_SCHEME://$OAUTH_HOST/callback"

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
