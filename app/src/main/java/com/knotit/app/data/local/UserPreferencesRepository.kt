package com.knotit.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.knotDataStore: DataStore<Preferences> by preferencesDataStore(name = "knotit_preferences")

enum class WeekStartDay {
    MONDAY,
    SUNDAY
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

data class UserPreferences(
    val displayName: String = DEFAULT_DISPLAY_NAME,
    val weekStartDay: WeekStartDay = WeekStartDay.MONDAY,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val remindersEnabled: Boolean = true,
    val dailyReminderHour: Int = 20,
    val dailyReminderMinute: Int = 30,
    val photoCloudSyncEnabled: Boolean = true,
    val autoSyncEnabled: Boolean = true,
    val lastSyncTimestamp: Long = 0L,
    val signedInUserId: String? = null,
    val signedInEmail: String? = null,
    val lastSyncMessage: String? = null,
    val hasCompletedOnboarding: Boolean = false,
    val hasSeededInitialDemo: Boolean = false
) {
    val isSignedIn: Boolean get() = !signedInUserId.isNullOrBlank()

    companion object {
        const val DEFAULT_DISPLAY_NAME = "旅人"
    }
}

class UserPreferencesRepository(context: Context) {

    private val dataStore = context.applicationContext.knotDataStore

    private object Keys {
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val WEEK_START_DAY = stringPreferencesKey("week_start_day")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
        val DAILY_REMINDER_HOUR = intPreferencesKey("daily_reminder_hour")
        val DAILY_REMINDER_MINUTE = intPreferencesKey("daily_reminder_minute")
        val PHOTO_CLOUD_SYNC_ENABLED = booleanPreferencesKey("photo_cloud_sync_enabled")
        val AUTO_SYNC_ENABLED = booleanPreferencesKey("auto_sync_enabled")
        val LAST_SYNC_TIMESTAMP = longPreferencesKey("last_sync_timestamp")
        val SIGNED_IN_USER_ID = stringPreferencesKey("signed_in_user_id")
        val SIGNED_IN_EMAIL = stringPreferencesKey("signed_in_email")
        val LAST_SYNC_MESSAGE = stringPreferencesKey("last_sync_message")
        val HAS_COMPLETED_ONBOARDING = booleanPreferencesKey("has_completed_onboarding")
        val HAS_SEEDED_INITIAL_DEMO = booleanPreferencesKey("has_seeded_initial_demo")
    }

    val preferencesFlow: Flow<UserPreferences> = dataStore.data.map { prefs ->
        UserPreferences(
            displayName = prefs[Keys.DISPLAY_NAME]?.takeIf { it.isNotBlank() }
                ?: UserPreferences.DEFAULT_DISPLAY_NAME,
            weekStartDay = prefs[Keys.WEEK_START_DAY]?.let {
                runCatching { WeekStartDay.valueOf(it) }.getOrNull()
            } ?: WeekStartDay.MONDAY,
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { ThemeMode.valueOf(it) }.getOrNull()
            } ?: ThemeMode.SYSTEM,
            remindersEnabled = prefs[Keys.REMINDERS_ENABLED] ?: true,
            dailyReminderHour = prefs[Keys.DAILY_REMINDER_HOUR] ?: 20,
            dailyReminderMinute = prefs[Keys.DAILY_REMINDER_MINUTE] ?: 30,
            photoCloudSyncEnabled = prefs[Keys.PHOTO_CLOUD_SYNC_ENABLED] ?: true,
            autoSyncEnabled = prefs[Keys.AUTO_SYNC_ENABLED] ?: true,
            lastSyncTimestamp = prefs[Keys.LAST_SYNC_TIMESTAMP] ?: 0L,
            signedInUserId = prefs[Keys.SIGNED_IN_USER_ID],
            signedInEmail = prefs[Keys.SIGNED_IN_EMAIL],
            lastSyncMessage = prefs[Keys.LAST_SYNC_MESSAGE],
            hasCompletedOnboarding = prefs[Keys.HAS_COMPLETED_ONBOARDING] ?: false,
            hasSeededInitialDemo = prefs[Keys.HAS_SEEDED_INITIAL_DEMO] ?: false
        )
    }

    suspend fun getPreferences(): UserPreferences = preferencesFlow.first()

    suspend fun setDisplayName(name: String) {
        dataStore.edit { prefs ->
            val trimmed = name.trim()
            if (trimmed.isEmpty()) {
                prefs.remove(Keys.DISPLAY_NAME)
            } else {
                prefs[Keys.DISPLAY_NAME] = trimmed
            }
        }
    }

    suspend fun setWeekStartDay(weekStartDay: WeekStartDay) {
        dataStore.edit { it[Keys.WEEK_START_DAY] = weekStartDay.name }
    }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = themeMode.name }
    }

    suspend fun setRemindersEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.REMINDERS_ENABLED] = enabled }
    }

    suspend fun setDailyReminderTime(hour: Int, minute: Int) {
        dataStore.edit {
            it[Keys.DAILY_REMINDER_HOUR] = hour.coerceIn(0, 23)
            it[Keys.DAILY_REMINDER_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setPhotoCloudSyncEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.PHOTO_CLOUD_SYNC_ENABLED] = enabled }
    }

    suspend fun setAutoSyncEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_SYNC_ENABLED] = enabled }
    }

    suspend fun setLastSyncTimestamp(timestampMs: Long) {
        dataStore.edit { it[Keys.LAST_SYNC_TIMESTAMP] = timestampMs }
    }

    suspend fun setLastSyncMessage(message: String?) {
        dataStore.edit { prefs ->
            if (message == null) {
                prefs.remove(Keys.LAST_SYNC_MESSAGE)
            } else {
                prefs[Keys.LAST_SYNC_MESSAGE] = message
            }
        }
    }

    suspend fun setSignedInAccount(userId: String?, email: String?) {
        dataStore.edit { prefs ->
            if (userId.isNullOrBlank()) {
                prefs.remove(Keys.SIGNED_IN_USER_ID)
                prefs.remove(Keys.SIGNED_IN_EMAIL)
            } else {
                prefs[Keys.SIGNED_IN_USER_ID] = userId
                if (email.isNullOrBlank()) {
                    prefs.remove(Keys.SIGNED_IN_EMAIL)
                } else {
                    prefs[Keys.SIGNED_IN_EMAIL] = email
                }
            }
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[Keys.HAS_COMPLETED_ONBOARDING] = completed }
    }

    suspend fun setInitialDemoSeeded(seeded: Boolean) {
        dataStore.edit { it[Keys.HAS_SEEDED_INITIAL_DEMO] = seeded }
    }

    suspend fun clearSyncAccountState() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.SIGNED_IN_USER_ID)
            prefs.remove(Keys.SIGNED_IN_EMAIL)
            prefs.remove(Keys.LAST_SYNC_TIMESTAMP)
            prefs.remove(Keys.LAST_SYNC_MESSAGE)
        }
    }
}
