package com.knotit.app.domain

import com.knotit.app.data.local.EventEntity
import com.knotit.app.data.local.KnotLogEntity
import java.time.LocalDate

enum class NarrativePriority(val rank: Int) {
    P0_PENDING_SUB_SELECTION(0),
    P1_REMINDER_DUE(1),
    P2_MILESTONE(2),
    P3_WELCOME(3)
}

sealed interface NarrativePrompt {
    val priority: NarrativePriority
    val message: String

    data class PendingSubSelection(
        val logId: String,
        val parentEvent: EventEntity,
        val childOptions: List<EventEntity>,
        override val message: String
    ) : NarrativePrompt {
        override val priority: NarrativePriority = NarrativePriority.P0_PENDING_SUB_SELECTION
    }

    data class ReminderDue(
        val event: EventEntity,
        val summary: CadenceSummary,
        override val message: String
    ) : NarrativePrompt {
        override val priority: NarrativePriority = NarrativePriority.P1_REMINDER_DUE
    }

    data class Milestone(
        val event: EventEntity? = null,
        val milestoneValue: Int,
        override val message: String
    ) : NarrativePrompt {
        override val priority: NarrativePriority = NarrativePriority.P2_MILESTONE
    }

    data class Welcome(
        val displayName: String,
        val totalKnots: Int,
        override val message: String
    ) : NarrativePrompt {
        override val priority: NarrativePriority = NarrativePriority.P3_WELCOME
    }
}

object NarrativeEngine {

    /**
     * Generates prioritized Home hero prompts:
     * P0: Pending sub-selection from widget (with parent + child choices)
     * P1: Due/overdue/streak reminders
     * P2: Observation peaceful milestones & total knot count milestones
     * P3: Warm welcome with total knot count (always present at end)
     */
    fun generatePrompts(
        displayName: String,
        allEvents: List<EventEntity>,
        allLogs: List<KnotLogEntity>,
        today: LocalDate = LocalDate.now()
    ): List<NarrativePrompt> {
        val activeEvents = allEvents.filter { it.deletedAt == null }
        val activeLogs = allLogs.filter { it.deletedAt == null }
        val eventsById = activeEvents.associateBy { it.id }
        val childrenByParent = activeEvents
            .filter { it.parentId != null }
            .groupBy { it.parentId!! }

        val prompts = mutableListOf<NarrativePrompt>()

        // P0: Pending sub-selection from widget
        val pendingLogs = activeLogs
            .filter { it.pendingSubSelection }
            .sortedByDescending { it.occurredAt }

        for (log in pendingLogs) {
            val parent = eventsById[log.eventId] ?: continue
            val children = childrenByParent[parent.id].orEmpty().sortedBy { it.sortOrder }
            if (children.isNotEmpty()) {
                prompts += NarrativePrompt.PendingSubSelection(
                    logId = log.id,
                    parentEvent = parent,
                    childOptions = children,
                    message = "刚才在桌面为「${parent.name}」系了一结，属于哪一项？"
                )
            }
        }

        // Evaluate cadence summaries for all active events
        val summaries = activeEvents.map { event ->
            val parent = event.parentId?.let { eventsById[it] }
            val relevantLogs = if (event.parentId == null) {
                RollupAggregator.logsForParentCategory(event.id, activeEvents, activeLogs)
            } else {
                activeLogs.filter { it.eventId == event.id }
            }
            event to CadenceCalculator.calculate(
                event = event,
                logs = relevantLogs,
                parent = parent,
                today = today
            )
        }

        // P1: Due/overdue/streak reminders
        for ((event, summary) in summaries) {
            if (!summary.isDueForReminder) continue
            val msg = when (summary.effectiveCadence) {
                CadenceType.PERIODIC -> {
                    val days = summary.daysSinceLast ?: 0
                    "距离上一次「${event.name}」已经 $days 天了，今天要系个新结吗？"
                }
                CadenceType.CONTINUOUS, CadenceType.INHERIT -> {
                    val days = summary.daysSinceLast ?: 0
                    "「${event.name}」的绳子空了 $days 天，今天动一动吧。"
                }
                CadenceType.ANNIVERSARY -> {
                    val daysUntil = summary.daysUntilNextAnniversary ?: 0
                    if (daysUntil == 0) {
                        "今天是「${event.name}」，系上一结留作纪念吧。"
                    } else {
                        "距离「${event.name}」还有 $daysUntil 天，别忘了准备一份心意。"
                    }
                }
                CadenceType.OBSERVATION -> continue
            }
            prompts += NarrativePrompt.ReminderDue(
                event = event,
                summary = summary,
                message = msg
            )
        }

        // P2: Observation peaceful milestones
        for ((event, summary) in summaries) {
            val milestoneDays = summary.peacefulMilestoneDays ?: continue
            prompts += NarrativePrompt.Milestone(
                event = event,
                milestoneValue = milestoneDays,
                message = "好消息，距离上一次「${event.name}」已平安度过 $milestoneDays 天。"
            )
        }

        // P2: Total knot count milestone (10, 20, ..., 90, 100, 200, ...)
        val totalKnots = activeLogs.size
        if (isTotalKnotMilestone(totalKnots)) {
            prompts += NarrativePrompt.Milestone(
                event = null,
                milestoneValue = totalKnots,
                message = "时光绳上已系下第 $totalKnots 个结，每一步都算数。"
            )
        }

        // P3: Warm welcome fallback
        val safeName = displayName.ifBlank { "旅人" }
        prompts += NarrativePrompt.Welcome(
            displayName = safeName,
            totalKnots = totalKnots,
            message = "欢迎回来，$safeName · 时光绳上已系下 $totalKnots 个结。"
        )

        return prompts
    }

    private fun isTotalKnotMilestone(total: Int): Boolean {
        if (total < 10) return false
        return if (total < 100) {
            total % 10 == 0
        } else {
            total % 100 == 0
        }
    }
}
