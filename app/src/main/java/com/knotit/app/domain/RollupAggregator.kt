package com.knotit.app.domain

import com.knotit.app.data.local.EventEntity
import com.knotit.app.data.local.KnotLogEntity

data class DayKnotInfo(
    val logId: String,
    val eventId: String,
    val eventName: String,
    val parentEventId: String?,
    val colorKey: String,
    val occurredAt: Long,
    val endedAt: Long?,
    val localDate: String,
    val pendingSubSelection: Boolean,
    val note: String
)

data class DailyRollup(
    val localDate: String,
    val knots: List<DayKnotInfo>,
    val count: Int = knots.size,
    val visualTier: Int = knots.size.coerceIn(0, 3),
    val colorKeys: List<String> = knots.map { it.colorKey },
    val hasPendingSubSelection: Boolean = knots.any { it.pendingSubSelection }
)

object RollupAggregator {

    /**
     * Rolls up logs belonging to a parent event and all of its child events,
     * preserving each log's actual event color (sub-event color if logged on child,
     * parent color if logged on parent) and tracking pendingSubSelection.
     */
    fun rollupForParent(
        parentEventId: String,
        allEvents: List<EventEntity>,
        allLogs: List<KnotLogEntity>
    ): Map<String, DailyRollup> {
        val activeEventsById = allEvents
            .filter { it.deletedAt == null }
            .associateBy { it.id }

        val targetEventIds = buildSet {
            if (activeEventsById.containsKey(parentEventId)) {
                add(parentEventId)
            }
            activeEventsById.values
                .filter { it.parentId == parentEventId }
                .forEach { add(it.id) }
        }

        return buildDailyMap(
            logs = allLogs.filter { it.deletedAt == null && it.eventId in targetEventIds },
            eventsById = activeEventsById
        )
    }

    /**
     * Aggregates logs for a single specific event (either a child event or a parent event directly).
     */
    fun rollupForSingleEvent(
        eventId: String,
        allEvents: List<EventEntity>,
        allLogs: List<KnotLogEntity>
    ): Map<String, DailyRollup> {
        val activeEventsById = allEvents
            .filter { it.deletedAt == null }
            .associateBy { it.id }

        return buildDailyMap(
            logs = allLogs.filter { it.deletedAt == null && it.eventId == eventId },
            eventsById = activeEventsById
        )
    }

    /**
     * Returns all active logs belonging to a parent category (direct logs + all child logs).
     */
    fun logsForParentCategory(
        parentEventId: String,
        allEvents: List<EventEntity>,
        allLogs: List<KnotLogEntity>
    ): List<KnotLogEntity> {
        val childIds = allEvents
            .asSequence()
            .filter { it.deletedAt == null && it.parentId == parentEventId }
            .map { it.id }
            .toSet()

        return allLogs.filter {
            it.deletedAt == null && (it.eventId == parentEventId || it.eventId in childIds)
        }
    }

    private fun buildDailyMap(
        logs: List<KnotLogEntity>,
        eventsById: Map<String, EventEntity>
    ): Map<String, DailyRollup> {
        return logs
            .sortedBy { it.occurredAt }
            .mapNotNull { log ->
                val event = eventsById[log.eventId] ?: return@mapNotNull null
                DayKnotInfo(
                    logId = log.id,
                    eventId = event.id,
                    eventName = event.name,
                    parentEventId = event.parentId,
                    colorKey = event.colorKey,
                    occurredAt = log.occurredAt,
                    endedAt = log.endedAt,
                    localDate = log.localDate,
                    pendingSubSelection = log.pendingSubSelection,
                    note = log.note
                )
            }
            .groupBy { it.localDate }
            .mapValues { (date, dayKnots) ->
                DailyRollup(
                    localDate = date,
                    knots = dayKnots
                )
            }
    }
}
