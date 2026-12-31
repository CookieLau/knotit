package com.knotit.app

import com.knotit.app.data.remote.AuthErrorMapper
import com.knotit.app.data.remote.AuthSyncManager
import com.knotit.app.data.remote.GoogleProviderDisabledException
import com.knotit.app.data.remote.TimestampCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class AuthSyncManagerTest {

    @Test
    fun mapError_googleProviderDisabled_returnsFriendlyChineseHintWithoutEmailReference() {
        val expected = "Google 登录尚未在云端启用，请稍后再试"
        assertEquals(expected, AuthErrorMapper.GOOGLE_PROVIDER_DISABLED_MESSAGE)
        assertFalse(expected.contains("邮箱"))
        assertEquals(expected, AuthErrorMapper.mapError(GoogleProviderDisabledException()))
        assertEquals(
            expected,
            AuthErrorMapper.mapErrorMessage("Unsupported provider: provider is not enabled")
        )
        assertEquals(
            expected,
            AuthErrorMapper.mapError(RuntimeException("validation_failed: provider is not enabled"))
        )
    }

    @Test
    fun mapError_googleOAuthErrors_mappedToClearChineseMessages() {
        assertEquals(
            "已取消 Google 登录",
            AuthErrorMapper.mapErrorMessage("access_denied: user canceled login")
        )
        assertEquals(
            "操作过于频繁，请稍后再试",
            AuthErrorMapper.mapErrorMessage("429 Too Many Requests")
        )
        assertEquals(
            "服务端暂未开放新账号注册，请稍后再试",
            AuthErrorMapper.mapErrorMessage("Signups not allowed for this instance")
        )
        assertEquals(
            "未配置 Supabase 云服务地址",
            AuthErrorMapper.mapErrorMessage("未配置 Supabase 云服务地址")
        )
        assertEquals(
            "Google 登录未能完成，请检查网络后重试",
            AuthErrorMapper.mapErrorMessage("unexpected_oauth_failure")
        )
    }

    @Test
    fun mapError_networkExceptions_returnOfflineMessage() {
        assertEquals(AuthSyncManager.OFFLINE_MESSAGE, AuthErrorMapper.mapError(UnknownHostException("supabase.co")))
        assertEquals(AuthSyncManager.OFFLINE_MESSAGE, AuthErrorMapper.mapError(SocketTimeoutException("timeout")))
        assertEquals(AuthSyncManager.OFFLINE_MESSAGE, AuthErrorMapper.mapError(null))
        assertEquals(
            AuthSyncManager.OFFLINE_MESSAGE,
            AuthErrorMapper.mapErrorMessage("Unable to resolve host \"pzjnfyimeexvveehqxgs.supabase.co\"")
        )
    }

    @Test
    fun isGoogleProviderEnabledInSettingsJson_parsesSupabaseSettingsPayload() {
        val disabledPayload = """{"external":{"email":true,"google":false,"phone":false}}"""
        val enabledPayload = """{"external":{"email":true,"google":true}}"""
        val missingExternal = """{"disable_signup":false}"""

        assertEquals(false, AuthErrorMapper.isGoogleProviderEnabledInSettingsJson(disabledPayload))
        assertEquals(true, AuthErrorMapper.isGoogleProviderEnabledInSettingsJson(enabledPayload))
        assertNull(AuthErrorMapper.isGoogleProviderEnabledInSettingsJson(missingExternal))
        assertNull(AuthErrorMapper.isGoogleProviderEnabledInSettingsJson("not json"))
    }

    @Test
    fun isOAuthCallbackUri_matchesOnlyKnotitAuthDeepLink() {
        assertTrue(AuthErrorMapper.isOAuthCallbackUri("knotit", "auth"))
        assertTrue(AuthErrorMapper.isOAuthCallbackUri("KNOTIT", "AUTH"))
        assertFalse(AuthErrorMapper.isOAuthCallbackUri("knotit", "home"))
        assertFalse(AuthErrorMapper.isOAuthCallbackUri("https", "auth"))
        assertFalse(AuthErrorMapper.isOAuthCallbackUri(null, "auth"))
        assertFalse(AuthErrorMapper.isOAuthCallbackUri("knotit", null))
    }

    @Test
    fun timestampCodec_roundTripsIsoAndParsesOffsetTimestamps() {
        val epoch = java.time.Instant.parse("2025-12-30T12:00:00Z").toEpochMilli()
        val iso = TimestampCodec.toIso(epoch)
        assertEquals(epoch, TimestampCodec.fromIso(iso))
        assertEquals(epoch, TimestampCodec.fromIso("2025-12-30T20:00:00+08:00"))
        assertNull(TimestampCodec.fromIso(null))
        assertNull(TimestampCodec.fromIso("   "))
        assertNull(TimestampCodec.fromIso("not-a-timestamp"))
    }
}
