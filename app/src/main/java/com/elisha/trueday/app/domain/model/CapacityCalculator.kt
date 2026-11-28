package com.elisha.trueday.app.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Pure, deterministic capacity engine behind TrueDay's "honesty" math.
 * Always guards against division-by-zero and negative values.
 */
object CapacityCalculator {

    const val ROUGH_DAY_MINUTES = 120 // 2h cap in Rough Day Mode
    const val MIN_AVAILABLE_MINUTES = 60 // 1h
    const val MAX_AVAILABLE_MINUTES = 960 // 16h
    const val STEP_MINUTES = 30
    const val REALITY_TAX_MULTIPLIER = 0.15

    fun calculate(
        todayItems: List<PlannerItem>,
        settings: UserSettings,
        date: LocalDate
    ): DayCapacityMetrics {
        val available = if (settings.roughDayModeEnabled) {
            ROUGH_DAY_MINUTES
        } else {
            settings.availableMinutesFor(date).coerceAtLeast(0)
        }

        val activeItems = todayItems.filterNot { it.isDeleted }

        // In Rough Day Mode, focus strictly on Top 3 Priorities
        val relevantItems = if (settings.roughDayModeEnabled) {
            activeItems.filter { it.isPinnedTop3 }
        } else {
            activeItems
        }

        val rawPlanned = relevantItems
            .filter { !it.isCompleted && it.type != ItemType.NOTE }
            .sumOf { it.effectiveMinutes }

        val completed = relevantItems
            .filter { it.isCompleted && it.type != ItemType.NOTE }
            .sumOf { it.effectiveMinutes }

        val tax = if (settings.realityTaxEnabled && rawPlanned > 0) {
            (rawPlanned * REALITY_TAX_MULTIPLIER).roundToInt()
        } else {
            0
        }

        return DayCapacityMetrics(
            availableMinutes = available,
            rawPlannedMinutes = rawPlanned,
            realityTaxMinutes = tax,
            effectivePlannedMinutes = rawPlanned + tax,
            completedMinutes = completed,
            realityTaxEnabled = settings.realityTaxEnabled,
            roughDayModeEnabled = settings.roughDayModeEnabled
        )
    }

    /**
     * Suggests which active tasks to move to Tomorrow to resolve overload.
     * Ranks candidates by:
     * 1. Non-pinned before pinned (protects Top 3 anchors)
     * 2. Tasks before Fixed Events (events are time-anchored)
     * 3. Lowest priority first (LOW -> MEDIUM -> HIGH)
     * 4. Furthest due date first
     * 5. Shortest/newest tie-breaker for clean relief
     */
    fun suggestItemsToDefer(
        todayItems: List<PlannerItem>,
        settings: UserSettings,
        date: LocalDate
    ): List<PlannerItem> {
        val currentMetrics = calculate(todayItems, settings, date)
        if (!currentMetrics.isOverloaded) return emptyList()

        val candidates = todayItems
            .filter { !it.isDeleted && !it.isCompleted && it.type != ItemType.NOTE && it.effectiveMinutes > 0 }
            .sortedWith(
                compareBy<PlannerItem>(
                    { it.isPinnedTop3 }, // false first (defer unpinned first)
                    { it.type == ItemType.EVENT }, // false first (defer flexible tasks before fixed events)
                    { -it.priority.sortRank }, // LOW (2 -> -2) first, HIGH (0 -> 0) last
                    { -(it.parsedDueDate?.toEpochDay() ?: Long.MIN_VALUE) }, // furthest due date first
                    { -it.effectiveMinutes } // meaningful chunks relieve overload cleanly
                )
            )

        val suggested = mutableListOf<PlannerItem>()
        var remainingRaw = currentMetrics.rawPlannedMinutes

        for (candidate in candidates) {
            val tax = if (settings.realityTaxEnabled && remainingRaw > 0) {
                (remainingRaw * REALITY_TAX_MULTIPLIER).roundToInt()
            } else {
                0
            }
            if (remainingRaw + tax <= currentMetrics.availableMinutes) break
            suggested.add(candidate)
            remainingRaw = (remainingRaw - candidate.effectiveMinutes).coerceAtLeast(0)
        }

        return suggested
    }

    /**
     * Computes the next occurrence date when a repeating item is completed.
     */
    fun nextOccurrenceDate(currentDueDate: LocalDate, rule: RepeatRule): LocalDate? {
        return when (rule) {
            RepeatRule.NONE -> null
            RepeatRule.DAILY -> currentDueDate.plusDays(1)
            RepeatRule.WEEKDAYS -> {
                var next = currentDueDate.plusDays(1)
                while (next.dayOfWeek == DayOfWeek.SATURDAY || next.dayOfWeek == DayOfWeek.SUNDAY) {
                    next = next.plusDays(1)
                }
                next
            }
            RepeatRule.WEEKLY -> currentDueDate.plusWeeks(1)
            RepeatRule.MONTHLY -> currentDueDate.plusMonths(1)
        }
    }

    /**
     * Returns items belonging to [targetDate].
     * When viewing [todayDate], includes overdue items carried forward (dueDate <= todayDate).
     * When viewing any other date, shows items scheduled specifically for that date.
     */
    fun itemsForDate(
        allItems: List<PlannerItem>,
        targetDate: LocalDate,
        todayDate: LocalDate
    ): List<PlannerItem> {
        return allItems.filter { item ->
            if (item.isDeleted) return@filter false
            val due = item.parsedDueDate ?: return@filter false
            if (targetDate == todayDate) {
                !due.isAfter(todayDate)
            } else {
                due == targetDate
            }
        }
    }

    /**
     * Resolves the 7-day horizon start date:
     * - If [selectedDate] falls within [todayDate]..[todayDate]+6, anchors the window at [todayDate]
     *   so tapping any pill inside the default week does not shift the strip.
     * - If the user jumps further ahead (or earlier) via the date picker, anchors the 7-day window
     *   starting at [selectedDate].
     */
    fun horizonWindowStart(
        selectedDate: LocalDate,
        todayDate: LocalDate
    ): LocalDate {
        val defaultEnd = todayDate.plusDays(6)
        return if (!selectedDate.isBefore(todayDate) && !selectedDate.isAfter(defaultEnd)) {
            todayDate
        } else {
            selectedDate
        }
    }

    /**
     * Computes a 7-day workload summary list comparing each day's planned minutes
     * against the user's realistic capacity settings.
     */
    fun calculateHorizonSummaries(
        allItems: List<PlannerItem>,
        selectedDate: LocalDate,
        todayDate: LocalDate,
        settings: UserSettings,
        days: Int = 7
    ): List<DaySummary> {
        val windowStart = horizonWindowStart(selectedDate = selectedDate, todayDate = todayDate)
        return (0 until days).map { offset ->
            val day = windowStart.plusDays(offset.toLong())
            val dayItems = itemsForDate(allItems = allItems, targetDate = day, todayDate = todayDate)
            val metrics = calculate(todayItems = dayItems, settings = settings, date = day)
            val status = when {
                metrics.rawPlannedMinutes <= 0 -> DayLoadStatus.EMPTY
                metrics.isOverloaded -> DayLoadStatus.OVERLOADED
                else -> DayLoadStatus.BALANCED
            }
            DaySummary(
                date = day,
                totalPlannedMinutes = metrics.rawPlannedMinutes,
                loadStatus = status
            )
        }
    }

    fun formatDuration(totalMinutes: Int): String {
        val safe = totalMinutes.coerceAtLeast(0)
        val hours = safe / 60
        val mins = safe % 60
        return when {
            hours > 0 && mins > 0 -> "${hours}h ${mins.toString().padStart(2, '0')}m"
            hours > 0 -> "${hours}h 00m"
            else -> "${mins}m"
        }
    }

    fun formatDurationCompact(totalMinutes: Int): String {
        val safe = totalMinutes.coerceAtLeast(0)
        val hours = safe / 60
        val mins = safe % 60
        return when {
            hours > 0 && mins > 0 -> "${hours}h ${mins}m"
            hours > 0 -> "${hours}h"
            else -> "${mins}m"
        }
    }
}
