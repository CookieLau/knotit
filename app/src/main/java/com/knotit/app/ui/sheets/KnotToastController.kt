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
    private val _toast = MutableStateFlow<KnotToastState?>(null)
    val toast: StateFlow<KnotToastState?> = _toast

    private var lastLogId: String? = null
    private var lastDeletedAt: Long? = null

    /** LogId of the most recent tie (for `补充细节`). */
    val lastTiedLogId: String? get() = lastLogId

    fun tie(event: EventEntity) {
        scope.launch {
            val logId = repository.quickTieKnot(eventId = event.id)
            lastLogId = logId
            lastDeletedAt = null
            _toast.value = KnotToastState(UUID.randomUUID().toString(), event.name, KnotToastMode.TIE)
        }
    }

    fun untie(log: KnotLogEntity, eventName: String) {
        scope.launch {
            val deletedAt = repository.untieKnot(log.id)
            lastLogId = log.id
            lastDeletedAt = deletedAt
            _toast.value = KnotToastState(UUID.randomUUID().toString(), eventName, KnotToastMode.UNTIE)
        }
    }

    fun undo() {
        val state = _toast.value ?: return
        val logId = lastLogId ?: return
        val deletedAt = lastDeletedAt
        _toast.value = null
        scope.launch {
            when (state.mode) {
                KnotToastMode.TIE -> repository.untieKnot(logId)
                KnotToastMode.UNTIE -> repository.restoreKnot(logId, deletedAt)
            }
        }
    }

    fun dismiss() {
        _toast.value = null
    }
}
