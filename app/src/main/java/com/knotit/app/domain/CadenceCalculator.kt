package com.knotit.app.domain

import com.knotit.app.data.local.EventEntity
import com.knotit.app.data.local.KnotLogEntity
import java.time.LocalDate
import java.time.MonthDay
import java.time.Year
import java.time.temporal.ChronoUnit

data class CadenceSummary(
    val effectiveCadence: CadenceType,
    val primaryStatusText: String,
    val daysSinceLast: Int? = null,
    val currentStreak: Int = 0,
    val remainingDays: Int? = null,
    val overdueDays: Int? = null,
    val daysSinceAnchor: Int? = null,
    val daysUntilNextAnniversary: Int? = null,
    val isDueForReminder: Boolean = false,
    val peacefulMilestoneDays: Int? = null
)

object CadenceCalculator {

    val OBSERVATION_MILESTONES: Set<Int> = setOf(30, 60, 100, 365)

    data class EffectiveConfig(
        val cadenceType: CadenceType,
        val thresholdDays: Int?,
        val anchorDate: String?,
        val remindAdvanceDays: Int,
        val reminderEnabled: Boolean
    )

    fun resolveConfig(event: EventEntity, parent: EventEntity? = null): EffectiveConfig {
        val rawCadence = CadenceType.fromString(event.cadenceType)
        if (rawCadence == CadenceType.INHERIT && parent != null) {
            val parentCadence = CadenceType.fromString(parent.cadenceType)
                .let { if (it == CadenceType.INHERIT) CadenceType.NONE else it }
            return EffectiveConfig(
                cadenceType = parentCadence,
                thresholdDays = parent.thresholdDays,
                anchorDate = parent.anchorDate,
                remindAdvanceDays = parent.remindAdvanceDays,
                reminderEnabled = parent.reminderEnabled && parentCadence.supportsReminder
            )
        }
        val effective = if (rawCadence == CadenceType.INHERIT) CadenceType.NONE else rawCadence
        return EffectiveConfig(
            cadenceType = effective,
            thresholdDays = event.thresholdDays,
            anchorDate = event.anchorDate,
            remindAdvanceDays = event.remindAdvanceDays,
            reminderEnabled = event.reminderEnabled && effective.supportsReminder
        )
    }

    fun calculate(
        event: EventEntity,
        logs: List<KnotLogEntity>,
        parent: EventEntity? = null,
        today: LocalDate = LocalDate.now()
    ): CadenceSummary {
        val config = resolveConfig(event, parent)
        val activeDates = logs
            .asSequence()
            .filter { it.deletedAt == null }
            .mapNotNull { parseLocalDate(it.localDate) }
            .filter { !it.isAfter(today) }
            .toSet()

        val lastDate = activeDates.maxOrNull()
        val daysSinceLast = lastDate?.let { ChronoUnit.DAYS.between(it, today).toInt().coerceAtLeast(0) }

        return when (config.cadenceType) {
            CadenceType.NONE, CadenceType.INHERIT, CadenceType.OBSERVATION -> {
                val text = when (daysSinceLast) {
                    null -> "尚未系结"
                    0 -> "今日已系"
                    else -> "距上次 $daysSinceLast 天"
                }
                CadenceSummary(
                    effectiveCadence = CadenceType.NONE,
                    primaryStatusText = text,
                    daysSinceLast = daysSinceLast,
                    isDueForReminder = false,
                    peacefulMilestoneDays = null
                )
            }

            CadenceType.CONTINUOUS -> {
                val streak = computeCurrentStreak(activeDates, today)
                val threshold = config.thresholdDays
                val isDue = config.reminderEnabled &&
                    threshold != null &&
                    threshold > 0 &&
                    daysSinceLast != null &&
                    daysSinceLast >= threshold

                val text = when {
                    lastDate == null -> "尚未系结"
                    streak > 0 && (threshold == null || daysSinceLast == null || daysSinceLast < threshold) ->
                        "已连续 $streak 天"
                    daysSinceLast == 0 -> "已连续 ${streak.coerceAtLeast(1)} 天"
                    else -> "距上次 $daysSinceLast 天"
                }

                CadenceSummary(
                    effectiveCadence = CadenceType.CONTINUOUS,
                    primaryStatusText = text,
                    daysSinceLast = daysSinceLast,
                    currentStreak = streak,
                    isDueForReminder = isDue
                )
            }

            CadenceType.PERIODIC -> {
                val period = (config.thresholdDays ?: 7).coerceAtLeast(1)
                if (daysSinceLast == null) {
                    CadenceSummary(
                        effectiveCadence = CadenceType.PERIODIC,
                        primaryStatusText = "尚未系结",
                        daysSinceLast = null,
                        remainingDays = period,
                        isDueForReminder = false
                    )
                } else {
                    val remaining = period - daysSinceLast
                    val overdue = if (remaining < 0) -remaining else 0
                    val text = when {
                        daysSinceLast == 0 && remaining > 0 -> "今日已系 · 还有 $remaining 天到期"
                        remaining > 0 -> "距上次 $daysSinceLast 天 · 还有 $remaining 天到期"
                        remaining == 0 -> "今日到期"
                        else -> "已超期 $overdue 天"
                    }
                    val isDue = config.reminderEnabled && daysSinceLast >= period
                    CadenceSummary(
                        effectiveCadence = CadenceType.PERIODIC,
                        primaryStatusText = text,
                        daysSinceLast = daysSinceLast,
                        remainingDays = remaining.coerceAtLeast(0),
                        overdueDays = overdue.takeIf { it > 0 },
                        isDueForReminder = isDue
                    )
                }
            }

            CadenceType.ANNIVERSARY -> {
                calculateAnniversary(config, daysSinceLast, today)
            }
        }
    }

    private fun calculateAnniversary(
        config: EffectiveConfig,
        daysSinceLast: Int?,
        today: LocalDate
    ): CadenceSummary {
        val rawAnchor = config.anchorDate?.trim().orEmpty()
        if (rawAnchor.isEmpty()) {
            return CadenceSummary(
                effectiveCadence = CadenceType.ANNIVERSARY,
                primaryStatusText = "未设置纪念日",
                daysSinceLast = daysSinceLast,
                isDueForReminder = false
            )
        }

        val fullDate = parseLocalDate(rawAnchor)
        val monthDay = fullDate?.let { MonthDay.of(it.monthValue, it.dayOfMonth) }
            ?: parseMonthDay(rawAnchor)

        if (monthDay == null) {
            return CadenceSummary(
                effectiveCadence = CadenceType.ANNIVERSARY,
                primaryStatusText = "未设置纪念日",
                daysSinceLast = daysSinceLast,
                isDueForReminder = false
            )
        }

        val thisYearDate = resolveMonthDayInYear(monthDay, today.year)
        val nextAnniversary = if (!thisYearDate.isBefore(today)) {
            thisYearDate
        } else {
            resolveMonthDayInYear(monthDay, today.year + 1)
        }
        val daysUntilNext = ChronoUnit.DAYS.between(today, nextAnniversary).toInt().coerceAtLeast(0)
        val daysSinceAnchor = fullDate?.let {
            ChronoUnit.DAYS.between(it, today).toInt().coerceAtLeast(0)
        }

        val text = when {
            daysSinceAnchor != null && daysUntilNext == 0 ->
                "距起始日已 $daysSinceAnchor 天 · 今日纪念日"
            daysSinceAnchor != null ->
                "距起始日已 $daysSinceAnchor 天 · 距下个纪念日还有 $daysUntilNext 天"
            daysUntilNext == 0 ->
                "今日纪念日"
            else ->
                "距下个纪念日还有 $daysUntilNext 天"
        }

        val advance = config.remindAdvanceDays.coerceAtLeast(0)
        val isDue = config.reminderEnabled && daysUntilNext <= advance

        return CadenceSummary(
            effectiveCadence = CadenceType.ANNIVERSARY,
            primaryStatusText = text,
            daysSinceLast = daysSinceLast,
            daysSinceAnchor = daysSinceAnchor,
            daysUntilNextAnniversary = daysUntilNext,
            isDueForReminder = isDue
        )
    }

    private fun computeCurrentStreak(activeDates: Set<LocalDate>, today: LocalDate): Int {
        if (activeDates.isEmpty()) return 0
        var cursor = when {
            activeDates.contains(today) -> today
            activeDates.contains(today.minusDays(1)) -> today.minusDays(1)
            else -> return 0
        }
        var streak = 0
        while (activeDates.contains(cursor)) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    private fun resolveMonthDayInYear(monthDay: MonthDay, year: Int): LocalDate {
        return if (monthDay.monthValue == 2 && monthDay.dayOfMonth == 29 && !Year.isLeap(year.toLong())) {
            LocalDate.of(year, 2, 28)
        } else {
            monthDay.atYear(year)
        }
    }

    fun parseLocalDate(raw: String): LocalDate? =
        runCatching { LocalDate.parse(raw) }.getOrNull()

    private fun parseMonthDay(raw: String): MonthDay? {
        val parts = raw.split("-")
        if (parts.size != 2) return null
        val month = parts[0].toIntOrNull() ?: return null
        val day = parts[1].toIntOrNull() ?: return null
        return runCatching { MonthDay.of(month, day) }.getOrNull()
    }
}
