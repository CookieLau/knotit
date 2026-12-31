package com.knotit.app.ui.sheets

import android.os.SystemClock
import com.knotit.app.data.local.EventEntity
import com.knotit.app.data.local.KnotLogEntity
import com.knotit.app.data.repository.KnotRepository
import com.knotit.app.ui.components.KnotToastMode
import com.knotit.app.ui.components.KnotToastState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Shared Tie / Untie + symmetric 3s undo logic used by Home and Calendar.
 * Owns its own real-time 3000ms auto-dismiss timer so switching bottom tabs
 * never resets or resurrects an expired toast.
 */
class KnotToastController(
    private val repository: KnotRepository,
    private val scope: CoroutineScope,
    private val durationMs: Long = 3000L,
) {
    private data class ToastAction(
        val toastId: String,
        val logId: String,
        val deletedAt: Long?,
        val mode: KnotToastMode,
    )

    private val _toast = MutableStateFlow<KnotToastState?>(null)
    val toast: StateFlow<KnotToastState?> = _toast

    @Volatile
    private var activeAction: ToastAction? = null

    private var autoDismissJob: Job? = null

    /** LogId of the most recent tie (for `补充细节`). */
    val lastTiedLogId: String? get() = activeAction?.logId

    private fun showToast(toastId: String, eventName: String, mode: KnotToastMode) {
        autoDismissJob?.cancel()
        val expiresAt = SystemClock.elapsedRealtime() + durationMs
        _toast.value = KnotToastState(
            id = toastId,
            eventName = eventName,
            mode = mode,
            durationMs = durationMs,
            expiresAtElapsedMs = expiresAt,
        )
        autoDismissJob = scope.launch {
            delay(durationMs)
            if (_toast.value?.id == toastId) {
                _toast.value = null
            }
        }
    }

    fun tie(event: EventEntity) {
        scope.launch {
            val logId = repository.quickTieKnot(eventId = event.id)
            val toastId = UUID.randomUUID().toString()
            activeAction = ToastAction(
                toastId = toastId,
                logId = logId,
                deletedAt = null,
                mode = KnotToastMode.TIE,
            )
            showToast(toastId, event.name, KnotToastMode.TIE)
        }
    }

    fun untie(log: KnotLogEntity, eventName: String) {
        scope.launch {
            val deletedAt = repository.untieKnot(log.id)
            val toastId = UUID.randomUUID().toString()
            activeAction = ToastAction(
                toastId = toastId,
                logId = log.id,
                deletedAt = deletedAt,
                mode = KnotToastMode.UNTIE,
            )
            showToast(toastId, eventName, KnotToastMode.UNTIE)
        }
    }

    fun undo() {
        val state = _toast.value ?: return
        val action = activeAction?.takeIf { it.toastId == state.id } ?: return
        autoDismissJob?.cancel()
        _toast.value = null
        activeAction = null
        scope.launch {
            when (action.mode) {
                KnotToastMode.TIE -> repository.untieKnot(action.logId)
                KnotToastMode.UNTIE -> repository.restoreKnot(action.logId, action.deletedAt)
            }
        }
    }

    fun dismiss() {
        autoDismissJob?.cancel()
        _toast.value = null
    }
}
