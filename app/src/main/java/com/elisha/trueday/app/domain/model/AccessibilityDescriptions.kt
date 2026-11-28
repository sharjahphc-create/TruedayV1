package com.elisha.trueday.app.domain.model

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Plain-English spoken descriptions for TalkBack and screen readers.
 * Keeps announcements warm, non-judgmental, and free of raw punctuation/symbols.
 */
object AccessibilityDescriptions {

    fun formatSpokenDuration(minutes: Int): String {
        val safe = minutes.coerceAtLeast(0)
        val hours = safe / 60
        val mins = safe % 60
        return when {
            hours > 0 && mins > 0 -> {
                val hWord = if (hours == 1) "hour" else "hours"
                val mWord = if (mins == 1) "minute" else "minutes"
                "$hours $hWord $mins $mWord"
            }
            hours > 0 -> {
                val hWord = if (hours == 1) "hour" else "hours"
                "$hours $hWord"
            }
            else -> {
                val mWord = if (mins == 1) "minute" else "minutes"
                "$mins $mWord"
            }
        }
    }

    fun readableDayLabel(dayLabel: String): String {
        val trimmed = dayLabel.trim()
        if (trimmed.equals("TODAY", ignoreCase = true)) return "today"
        return trimmed.lowercase(Locale.getDefault()).replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
        }
    }

    fun realisticDayBarSummary(metrics: DayCapacityMetrics, dayLabel: String = "TODAY"): String {
        val day = readableDayLabel(dayLabel)
        val available = formatSpokenDuration(metrics.availableMinutes)
        val planned = formatSpokenDuration(metrics.rawPlannedMinutes)

        return buildString {
            append("Realistic Day Bar for $day. ")
            if (metrics.roughDayModeEnabled) {
                append("Rough Day Mode is on, capped at $available. ")
            } else {
                append("$available available. ")
            }
            append("$planned planned")
            if (metrics.realityTaxEnabled && metrics.realityTaxMinutes > 0) {
                append(", or ${formatSpokenDuration(metrics.effectivePlannedMinutes)} including the 15 percent transition buffer")
            }
            append(". ${metrics.percentUsed} percent used. ")
            if (metrics.isOverloaded) {
                append("${formatSpokenDuration(metrics.overflowMinutes)} over capacity.")
            } else {
                append("${formatSpokenDuration(metrics.remainingFreeMinutes)} remaining.")
            }
        }
    }

    fun horizonDayDescription(
        date: LocalDate,
        isToday: Boolean,
        status: DayLoadStatus,
        totalPlannedMinutes: Int
    ): String {
        val formattedDate = date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault()))
        val prefix = if (isToday) "Today, $formattedDate" else formattedDate
        val statusText = when (status) {
            DayLoadStatus.EMPTY -> "No tasks planned"
            DayLoadStatus.BALANCED -> "Balanced schedule, ${formatSpokenDuration(totalPlannedMinutes)} planned"
            DayLoadStatus.OVERLOADED -> "Over capacity schedule, ${formatSpokenDuration(totalPlannedMinutes)} planned"
        }
        return "$prefix. $statusText."
    }

    fun topThreeHeaderDescription(pinnedCount: Int): String {
        return "$pinnedCount of 3 priorities pinned"
    }

    fun subtasksProgressDescription(doneCount: Int, totalCount: Int): String {
        return "$doneCount of $totalCount steps completed"
    }

    fun deferredCountDescription(deferredCount: Int): String {
        val times = if (deferredCount == 1) "1 time" else "$deferredCount times"
        return "Moved to tomorrow $times"
    }

    fun itemMetadataSummary(item: PlannerItem, todayDate: LocalDate): String {
        val parts = mutableListOf<String>()
        if (item.isSample) {
            parts += "Sample item"
        }
        if (item.type == ItemType.NOTE) {
            parts += "Quick note, 0 minutes"
        } else {
            parts += formatSpokenDuration(item.effectiveMinutes)
        }
        item.formattedTime()?.let { timeStr ->
            parts += "at $timeStr"
        }
        if (item.priority != Priority.MEDIUM) {
            parts += "${item.priority.label} priority"
        }
        val isCarriedOver = item.parsedDueDate?.isBefore(todayDate) == true && !item.isCompleted
        if (isCarriedOver) {
            parts += "Carried over from earlier"
        }
        if (item.subtasks.isNotEmpty()) {
            val done = item.subtasks.count { it.isCompleted }
            parts += subtasksProgressDescription(done, item.subtasks.size)
        }
        if (item.repeatRule != RepeatRule.NONE) {
            parts += "Repeats ${item.repeatRule.label.lowercase(Locale.getDefault())}"
        }
        if (item.deferredCount > 0) {
            parts += deferredCountDescription(item.deferredCount)
        }
        return parts.joinToString(", ")
    }
}
