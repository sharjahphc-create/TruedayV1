package com.elisha.trueday.app.domain.model

import com.elisha.trueday.app.domain.time.TrueDayClock
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.UUID

@Serializable
enum class ItemType(val label: String, val symbol: String) {
    TASK("Task", "[]"),
    EVENT("Event", "@"),
    NOTE("Note", "-")
}

@Serializable
enum class Priority(val label: String, val sortRank: Int) {
    HIGH("High", 0),
    MEDIUM("Medium", 1),
    LOW("Low", 2)
}

@Serializable
enum class RepeatRule(val label: String) {
    NONE("No repeat"),
    DAILY("Daily"),
    WEEKDAYS("Weekdays"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly")
}

@Serializable
enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

@Serializable
data class SubtaskItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val isCompleted: Boolean = false
)

@Serializable
data class PlannerItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val notes: String = "",
    val type: ItemType = ItemType.TASK,
    /** ISO-8601 LocalDate string ("YYYY-MM-DD"), or null when living in the Brain Dump Inbox. */
    val dueDateIso: String? = null,
    /** 24-hour clock time ("HH:mm") for Fixed Events or local reminders. */
    val scheduledTimeIso: String? = null,
    val priority: Priority = Priority.MEDIUM,
    /** Estimated minutes (1..480 for Tasks/Events, strictly 0 for Notes). */
    val durationMinutes: Int = 30,
    val subtasks: List<SubtaskItem> = emptyList(),
    val repeatRule: RepeatRule = RepeatRule.NONE,
    val isPinnedTop3: Boolean = false,
    val isCompleted: Boolean = false,
    val deferredCount: Int = 0,
    val createdAtEpochMs: Long = 0L,
    val completedAtEpochMs: Long? = null,
    val isSample: Boolean = false,
    val lastModifiedEpochMs: Long = completedAtEpochMs ?: createdAtEpochMs,
    val isDeleted: Boolean = false,
    val actualDurationMinutes: Int? = null,
    val estimateAtCompletionMinutes: Int? = null,
    val isEstimateUserSet: Boolean = true
) {
    val effectiveMinutes: Int
        get() = if (type == ItemType.NOTE) 0 else durationMinutes.coerceIn(0, 480)

    val parsedDueDate: LocalDate?
        get() = dueDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    val parsedScheduledTime: LocalTime?
        get() = scheduledTimeIso?.let { runCatching { LocalTime.parse(it) }.getOrNull() }

    fun formattedTime(): String? = parsedScheduledTime?.let {
        runCatching { it.format(DateTimeFormatter.ofPattern("h:mm a")) }.getOrNull()
    }
}

/** Excludes optional onboarding sample tasks so they never enter templates, learning, or statistics. */
fun List<PlannerItem>.excludingSamples(): List<PlannerItem> = filterNot { it.isSample }

/** Defensive filter ensuring soft-deleted items are hidden from calculations, counts, and exports. */
fun List<PlannerItem>.excludingDeleted(): List<PlannerItem> = filterNot { it.isDeleted }

object OnboardingPolicy {
    fun shouldShowOnboarding(
        hasCompletedOnboarding: Boolean,
        existingItemCount: Int,
        existingTemplateCount: Int,
        isReplayRequested: Boolean
    ): Boolean {
        if (isReplayRequested) return true
        if (hasCompletedOnboarding) return false
        if (existingItemCount > 0 || existingTemplateCount > 0) return false
        return true
    }
}

object SampleTasksFactory {
    const val SAMPLE_ID_1 = "sample_task_1"
    const val SAMPLE_ID_2 = "sample_task_2"
    const val SAMPLE_ID_3 = "sample_task_3"

    fun createSampleItems(today: LocalDate, nowEpochMs: Long = 0L): List<PlannerItem> {
        val todayIso = today.toString()
        val now = nowEpochMs
        return listOf(
            PlannerItem(
                id = SAMPLE_ID_1,
                title = "Draft weekly priorities",
                notes = "Sample task — pinned to Top 3. Tap to edit, or clear all samples in one tap.",
                type = ItemType.TASK,
                dueDateIso = todayIso,
                priority = Priority.HIGH,
                durationMinutes = 60,
                isPinnedTop3 = true,
                createdAtEpochMs = now,
                lastModifiedEpochMs = now,
                isSample = true,
                isDeleted = false,
                isEstimateUserSet = true
            ),
            PlannerItem(
                id = SAMPLE_ID_2,
                title = "Midday walk & lunch break",
                notes = "Sample event — notice how scheduled items fill the Realistic Day Bar.",
                type = ItemType.EVENT,
                dueDateIso = todayIso,
                scheduledTimeIso = "12:30",
                priority = Priority.MEDIUM,
                durationMinutes = 30,
                isPinnedTop3 = false,
                createdAtEpochMs = now + 1,
                lastModifiedEpochMs = now + 1,
                isSample = true,
                isDeleted = false,
                isEstimateUserSet = true
            ),
            PlannerItem(
                id = SAMPLE_ID_3,
                title = "Reply to quick messages",
                notes = "Sample task — swipe right to complete or swipe left to move to tomorrow.",
                type = ItemType.TASK,
                dueDateIso = todayIso,
                priority = Priority.LOW,
                durationMinutes = 15,
                isPinnedTop3 = false,
                createdAtEpochMs = now + 2,
                lastModifiedEpochMs = now + 2,
                isSample = true,
                isDeleted = false,
                isEstimateUserSet = true
            )
        )
    }
}

@Serializable
data class TemplateItemSpec(
    val title: String,
    val notes: String = "",
    val type: ItemType = ItemType.TASK,
    val scheduledTimeIso: String? = null,
    val priority: Priority = Priority.MEDIUM,
    val durationMinutes: Int = 30,
    val subtasks: List<String> = emptyList(),
    val repeatRule: RepeatRule = RepeatRule.NONE,
    val isPinnedTop3: Boolean = false
)

@Serializable
data class DayTemplate(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val items: List<TemplateItemSpec> = emptyList(),
    val createdAtEpochMs: Long = 0L,
    val lastModifiedEpochMs: Long = createdAtEpochMs,
    val isDeleted: Boolean = false
) {
    val totalMinutes: Int
        get() = items.sumOf { if (it.type == ItemType.NOTE) 0 else it.durationMinutes.coerceIn(0, 480) }
}

@Serializable
data class WeekdayCapacity(
    val monday: Int = DEFAULT_WEEKDAY_MINUTES,
    val tuesday: Int = DEFAULT_WEEKDAY_MINUTES,
    val wednesday: Int = DEFAULT_WEEKDAY_MINUTES,
    val thursday: Int = DEFAULT_WEEKDAY_MINUTES,
    val friday: Int = DEFAULT_WEEKDAY_MINUTES,
    val saturday: Int = DEFAULT_WEEKEND_MINUTES,
    val sunday: Int = DEFAULT_WEEKEND_MINUTES
) {
    fun minutesFor(dayOfWeek: java.time.DayOfWeek): Int = when (dayOfWeek) {
        java.time.DayOfWeek.MONDAY -> monday
        java.time.DayOfWeek.TUESDAY -> tuesday
        java.time.DayOfWeek.WEDNESDAY -> wednesday
        java.time.DayOfWeek.THURSDAY -> thursday
        java.time.DayOfWeek.FRIDAY -> friday
        java.time.DayOfWeek.SATURDAY -> saturday
        java.time.DayOfWeek.SUNDAY -> sunday
    }

    fun withDay(dayOfWeek: java.time.DayOfWeek, minutes: Int): WeekdayCapacity = when (dayOfWeek) {
        java.time.DayOfWeek.MONDAY -> copy(monday = minutes)
        java.time.DayOfWeek.TUESDAY -> copy(tuesday = minutes)
        java.time.DayOfWeek.WEDNESDAY -> copy(wednesday = minutes)
        java.time.DayOfWeek.THURSDAY -> copy(thursday = minutes)
        java.time.DayOfWeek.FRIDAY -> copy(friday = minutes)
        java.time.DayOfWeek.SATURDAY -> copy(saturday = minutes)
        java.time.DayOfWeek.SUNDAY -> copy(sunday = minutes)
    }

    fun copyMondayToAllWeekdays(): WeekdayCapacity = copy(
        tuesday = monday,
        wednesday = monday,
        thursday = monday,
        friday = monday
    )

    fun clamped(minMinutes: Int, maxMinutes: Int): WeekdayCapacity = WeekdayCapacity(
        monday = monday.coerceIn(minMinutes, maxMinutes),
        tuesday = tuesday.coerceIn(minMinutes, maxMinutes),
        wednesday = wednesday.coerceIn(minMinutes, maxMinutes),
        thursday = thursday.coerceIn(minMinutes, maxMinutes),
        friday = friday.coerceIn(minMinutes, maxMinutes),
        saturday = saturday.coerceIn(minMinutes, maxMinutes),
        sunday = sunday.coerceIn(minMinutes, maxMinutes)
    )

    companion object {
        const val DEFAULT_WEEKDAY_MINUTES = 360 // 6h Mon-Fri
        const val DEFAULT_WEEKEND_MINUTES = 180 // 3h Sat-Sun

        fun default(): WeekdayCapacity = WeekdayCapacity()

        fun uniform(minutes: Int): WeekdayCapacity = WeekdayCapacity(
            monday = minutes,
            tuesday = minutes,
            wednesday = minutes,
            thursday = minutes,
            friday = minutes,
            saturday = minutes,
            sunday = minutes
        )
    }
}

@Serializable
data class UserSettings(
    val availableMinutes: Int = WeekdayCapacity.DEFAULT_WEEKDAY_MINUTES, // Legacy single-value field for backward compatibility
    val weekdayCapacity: WeekdayCapacity? = null,
    val realityTaxEnabled: Boolean = true,
    val roughDayModeEnabled: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val biometricLockEnabled: Boolean = false,
    val appPinHash: String? = null,
    val appPinSalt: String? = null,
    val hasCompletedOnboarding: Boolean = false,
    val symbolShortcutUseCount: Int = 0,
    val quickAddHintDismissed: Boolean = false,
    val dayStartHour: Int = TrueDayClock.DEFAULT_DAY_START_HOUR
) {
    val effectiveDayStartHour: Int
        get() = TrueDayClock.clampDayStartHour(dayStartHour)
    val effectiveWeekdayCapacity: WeekdayCapacity
        get() = weekdayCapacity ?: WeekdayCapacity.uniform(availableMinutes)

    fun availableMinutesFor(dayOfWeek: java.time.DayOfWeek): Int =
        effectiveWeekdayCapacity.minutesFor(dayOfWeek)

    fun availableMinutesFor(date: LocalDate): Int =
        availableMinutesFor(date.dayOfWeek)

    val hasAppPin: Boolean
        get() = !appPinHash.isNullOrBlank() && !appPinSalt.isNullOrBlank()

    val showQuickAddHint: Boolean
        get() = !quickAddHintDismissed && symbolShortcutUseCount < QUICK_ADD_HINT_MAX_SYMBOL_USES

    companion object {
        const val QUICK_ADD_HINT_MAX_SYMBOL_USES = 3
    }
}

data class DayCapacityMetrics(
    val availableMinutes: Int,
    val rawPlannedMinutes: Int,
    val realityTaxMinutes: Int,
    val effectivePlannedMinutes: Int,
    val completedMinutes: Int,
    val realityTaxEnabled: Boolean,
    val roughDayModeEnabled: Boolean
) {
    /** Safely guarded against division-by-zero if availableMinutes is 0. */
    val rawFillFraction: Float
        get() = if (availableMinutes <= 0) {
            if (rawPlannedMinutes > 0) 1f else 0f
        } else {
            (rawPlannedMinutes.toFloat() / availableMinutes.toFloat()).coerceIn(0f, 1.5f)
        }

    val effectiveFillFraction: Float
        get() = if (availableMinutes <= 0) {
            if (effectivePlannedMinutes > 0) 1f else 0f
        } else {
            (effectivePlannedMinutes.toFloat() / availableMinutes.toFloat()).coerceIn(0f, 1.5f)
        }

    val overflowMinutes: Int
        get() = (effectivePlannedMinutes - availableMinutes).coerceAtLeast(0)

    val remainingFreeMinutes: Int
        get() = (availableMinutes - effectivePlannedMinutes).coerceAtLeast(0)

    val isAtOrOverCapacity: Boolean
        get() = availableMinutes <= 0 || effectivePlannedMinutes >= availableMinutes

    val isOverloaded: Boolean
        get() = effectivePlannedMinutes > availableMinutes

    val percentUsed: Int
        get() = if (availableMinutes <= 0) {
            if (effectivePlannedMinutes > 0) 100 else 0
        } else {
            ((effectivePlannedMinutes.toLong() * 100L) / availableMinutes.toLong()).toInt()
        }
}

enum class DayLoadStatus {
    EMPTY,
    BALANCED,
    OVERLOADED
}

data class DaySummary(
    val date: LocalDate,
    val totalPlannedMinutes: Int,
    val loadStatus: DayLoadStatus
)

/**
 * Triggers a gentle reflection prompt ONCE when an item reaches 3 postponements,
 * avoiding repeated nagging on subsequent postponements (4, 5, 6...).
 */
object DeferredReflectionPolicy {
    const val REFLECTION_THRESHOLD = 3

    fun shouldPromptReflection(
        previousDeferredCount: Int,
        newDeferredCount: Int
    ): Boolean {
        return previousDeferredCount < REFLECTION_THRESHOLD &&
            newDeferredCount >= REFLECTION_THRESHOLD
    }
}
