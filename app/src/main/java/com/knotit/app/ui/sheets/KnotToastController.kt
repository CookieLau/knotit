package com.knotit.app.ui.sheets

import com.knotit.app.data.local.EventEntity
import com.knotit.app.data.local.KnotLogEntity
import com.knotit.app.data.repository.KnotRepository
import com.knotit.app.ui.components.KnotToastMode
import com.knotit.app.ui.components.KnotToastState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Shared Tie / Untie + symmetric 3s undo logic used by Home and Calendar.
 */
class KnotToastController(
    private val repository: KnotRepository,
    private val scope: CoroutineScope,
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

    /** LogId of the most recent tie (for `补充细节`). */
    val lastTiedLogId: String? get() = activeAction?.logId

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
            _toast.value = KnotToastState(toastId, event.name, KnotToastMode.TIE)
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
            _toast.value = KnotToastState(toastId, eventName, KnotToastMode.UNTIE)
        }
    }

    fun undo() {
        val state = _toast.value ?: return
        val action = activeAction?.takeIf { it.toastId == state.id } ?: return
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
        _toast.value = null
    }
}
