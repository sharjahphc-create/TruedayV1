package com.example.domain.model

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
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val completedAtEpochMs: Long? = null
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
    val createdAtEpochMs: Long = System.currentTimeMillis()
) {
    val totalMinutes: Int
        get() = items.sumOf { if (it.type == ItemType.NOTE) 0 else it.durationMinutes.coerceIn(0, 480) }
}

@Serializable
data class UserSettings(
    val availableMinutes: Int = 360, // Default 6h (60..960 in 30m steps)
    val realityTaxEnabled: Boolean = true,
    val roughDayModeEnabled: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val biometricLockEnabled: Boolean = false,
    val appPinHash: String? = null,
    val appPinSalt: String? = null
) {
    val hasAppPin: Boolean
        get() = !appPinHash.isNullOrBlank() && !appPinSalt.isNullOrBlank()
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
            ((effectivePlannedMinutes.toDouble() / availableMinutes.toDouble()) * 100.0).toInt()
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
