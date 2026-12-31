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
    fun validateEmailAndPassword_checksBlankFormatAndPasswordLength() {
        assertEquals("请输入邮箱地址", AuthErrorMapper.validateEmailAndPassword("   ", "123456"))
        assertEquals("邮箱格式不正确，请检查后重试", AuthErrorMapper.validateEmailAndPassword("not-an-email", "123456"))
        assertEquals("邮箱格式不正确，请检查后重试", AuthErrorMapper.validateEmailAndPassword("a@b", "123456"))
        assertEquals("密码长度需至少 6 位", AuthErrorMapper.validateEmailAndPassword("user@example.com", "12345"))
        assertNull(AuthErrorMapper.validateEmailAndPassword(" user@example.com ", "123456"))
    }

    @Test
    fun mapError_googleProviderDisabled_returnsFriendlyChineseHint() {
        val expected = "服务端尚未启用 Google 登录（请在 Supabase 控制台开启 Google Provider），您可先使用下方邮箱登录开启云同步"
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
    fun mapError_emailAuthErrors_mappedToClearChineseMessages() {
        assertEquals(
            "邮箱或密码不正确，请检查后重试",
            AuthErrorMapper.mapErrorMessage("Invalid login credentials")
        )
        assertEquals(
            "该邮箱尚未完成验证，请前往邮箱点击验证链接后再登录",
            AuthErrorMapper.mapErrorMessage("Email not confirmed")
        )
        assertEquals(
            "该邮箱已注册，请直接切换到邮箱登录",
            AuthErrorMapper.mapErrorMessage("User already registered")
        )
        assertEquals(
            "密码长度需至少 6 位，请重新设置",
            AuthErrorMapper.mapErrorMessage("Password should be at least 6 characters")
        )
        assertEquals(
            "操作过于频繁，请稍后再试",
            AuthErrorMapper.mapErrorMessage("over_email_send_rate_limit")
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
