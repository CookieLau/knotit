package com.knotit.app.ui.profile

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.knotit.app.data.AppContainer
import com.knotit.app.data.local.ThemeMode
import com.knotit.app.data.local.UserPreferences
import com.knotit.app.data.local.WeekStartDay
import com.knotit.app.data.remote.AuthErrorMapper
import com.knotit.app.data.remote.AuthEvent
import com.knotit.app.data.remote.EmailSignUpOutcome
import com.knotit.app.data.remote.SyncResult
import com.knotit.app.widget.WidgetUpdater
import com.knotit.app.worker.ReminderWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProfileViewModel(app: Application) : AndroidViewModel(app) {
    private val container = AppContainer.getInstance(app)
    private val prefsRepo = container.preferencesRepository

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences())

    /** One-shot friendly message (snackbar-style line shown in the UI). */
    val message = MutableStateFlow<String?>(null)
    val busy = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            container.authSyncManager.authEvents.collect { event ->
                when (event) {
                    is AuthEvent.SignedIn -> {
                        WidgetUpdater.updateAllWidgets(getApplication())
                        message.value = event.message
                    }
                    is AuthEvent.Error -> {
                        message.value = event.message
                    }
                }
            }
        }
    }

    fun consumeMessage() { message.value = null }

    fun setNickname(name: String) = viewModelScope.launch { prefsRepo.setDisplayName(name) }

    fun setWeekStart(day: WeekStartDay) = viewModelScope.launch {
        prefsRepo.setWeekStartDay(day)
        WidgetUpdater.updateAllWidgets(getApplication())
    }

    fun setTheme(mode: ThemeMode) = viewModelScope.launch {
        prefsRepo.setThemeMode(mode)
        WidgetUpdater.updateAllWidgets(getApplication())
    }

    fun setRemindersEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setRemindersEnabled(enabled)
        val p = prefsRepo.getPreferences()
        if (enabled) ReminderWorker.scheduleDaily(getApplication(), p.dailyReminderHour, p.dailyReminderMinute)
        else ReminderWorker.cancel(getApplication())
    }

    fun setReminderTime(hour: Int, minute: Int) = viewModelScope.launch {
        prefsRepo.setDailyReminderTime(hour, minute)
        if (prefsRepo.getPreferences().remindersEnabled) {
            ReminderWorker.scheduleDaily(getApplication(), hour, minute)
        }
    }

    fun setPhotoSync(enabled: Boolean) = viewModelScope.launch { prefsRepo.setPhotoCloudSyncEnabled(enabled) }

    fun signInWithIdToken(idToken: String, nonce: String?, fallbackName: String?) = viewModelScope.launch {
        busy.value = true
        try {
            val result = container.authSyncManager.signInWithGoogleIdToken(idToken, nonce, fallbackName)
            message.value = result.fold(
                onSuccess = {
                    WidgetUpdater.updateAllWidgets(getApplication())
                    "登录成功，云端已同步"
                },
                onFailure = { AuthErrorMapper.mapError(it) },
            )
        } finally {
            busy.value = false
        }
    }

    fun signInWithGoogleOAuth() = viewModelScope.launch {
        busy.value = true
        try {
            val result = container.authSyncManager.signInWithGoogleOAuth()
            result.onFailure {
                message.value = AuthErrorMapper.mapError(it)
            }
        } finally {
            busy.value = false
        }
    }

    fun signInWithEmail(email: String, password: String) = viewModelScope.launch {
        busy.value = true
        try {
            val result = container.authSyncManager.signInWithEmail(email, password)
            message.value = result.fold(
                onSuccess = {
                    WidgetUpdater.updateAllWidgets(getApplication())
                    "邮箱登录成功，云端已同步"
                },
                onFailure = { AuthErrorMapper.mapError(it) },
            )
        } finally {
            busy.value = false
        }
    }

    fun signUpWithEmail(email: String, password: String) = viewModelScope.launch {
        busy.value = true
        try {
            val result = container.authSyncManager.signUpWithEmail(email, password)
            message.value = result.fold(
                onSuccess = { outcome ->
                    when (outcome) {
                        is EmailSignUpOutcome.SignedIn -> {
                            WidgetUpdater.updateAllWidgets(getApplication())
                            "注册并登录成功，云端已同步"
                        }
                        is EmailSignUpOutcome.ConfirmationRequired ->
                            "注册成功，已向 ${outcome.email} 发送验证邮件，验证后即可登录开启云同步"
                    }
                },
                onFailure = { AuthErrorMapper.mapError(it) },
            )
        } finally {
            busy.value = false
        }
    }

    fun reportSignInProblem(text: String) { message.value = text }

    fun syncNow() = viewModelScope.launch {
        busy.value = true
        try {
            val r = runCatching { container.authSyncManager.syncNow() }.getOrNull()
            message.value = when (r) {
                is SyncResult.Success -> "同步完成"
                is SyncResult.OfflineOrPaused -> r.userMessage
                is SyncResult.Skipped -> "云端暂未连接，所有记录已安全保存在本机"
                null -> "云端暂未连接，所有记录已安全保存在本机"
            }
        } finally {
            busy.value = false
        }
    }

    fun signOut(clearLocal: Boolean) = viewModelScope.launch {
        busy.value = true
        try {
            val r = runCatching { container.authSyncManager.signOut(clearLocal) }.getOrNull()
            message.value = if (r?.isSuccess == true) "已登出" else "登出时遇到问题，本地记录不受影响"
            WidgetUpdater.updateAllWidgets(getApplication())
        } finally {
            busy.value = false
        }
    }

    fun deleteCloudAccount() = viewModelScope.launch {
        busy.value = true
        try {
            val r = runCatching { container.authSyncManager.deleteCloudAccountData() }.getOrNull()
            message.value = if (r?.isSuccess == true) "云端数据已永久删除并已注销" else "暂时无法删除云端数据，请联网后重试"
        } finally {
            busy.value = false
        }
    }

    fun exportBackup(uri: Uri) = io("备份已导出", "导出失败，请换个位置重试") {
        getApplication<Application>().contentResolver.openOutputStream(uri)!!.use {
            container.backupManager.exportBackupZip(it)
        }
    }

    fun exportCsv(uri: Uri) = io("表格已导出", "导出失败，请换个位置重试") {
        getApplication<Application>().contentResolver.openOutputStream(uri)!!.use {
            container.backupManager.exportCsv(it)
        }
    }

    fun importBackup(uri: Uri) = viewModelScope.launch {
        busy.value = true
        try {
            val app = getApplication<Application>()
            message.value = runCatching {
                val isZip = (app.contentResolver.getType(uri)?.contains("zip") == true) ||
                    (uri.toString().lowercase().contains("zip") && !uri.toString().lowercase().endsWith("json"))
                val res = app.contentResolver.openInputStream(uri)!!.use {
                    container.backupManager.importBackupZipOrJson(it, isZip)
                }
                WidgetUpdater.updateAllWidgets(app)
                "已导入 ${res.eventsImported} 个事项、${res.logsImported} 条结绳记录"
            }.getOrElse { "导入失败，文件格式似乎不正确" }
        } finally {
            busy.value = false
        }
    }

    private fun io(ok: String, fail: String, block: suspend () -> Unit) = viewModelScope.launch {
        busy.value = true
        try {
            message.value = runCatching { block() }.fold({ ok }, { fail })
        } finally {
            busy.value = false
        }
    }
}
