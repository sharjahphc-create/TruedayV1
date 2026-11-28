package com.example.domain.parser

import com.example.domain.model.ItemType
import com.example.domain.model.Priority
import com.example.domain.model.RepeatRule
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/**
 * Structured preview produced live as the user types or dictates in the Rapid-Logging bar.
 */
data class ParsedQuickAdd(
    val title: String,
    val type: ItemType,
    val dueDate: LocalDate?,
    val scheduledTime: LocalTime?,
    val durationMinutes: Int,
    val priority: Priority,
    val repeatRule: RepeatRule = RepeatRule.NONE,
    val isPinnedTop3: Boolean = false
)

/**
 * 100% offline, deterministic, rule-based Bullet-Journal Quick-Add parser.
 * Zero AI APIs, zero network calls, crash-safe on arbitrary typed or spoken input.
 *
 * Supported prefixes:
 * - Plain text or "[]"  -> Task
 * - "@" or "o "         -> Fixed Event
 * - "- "                -> Quick Note (0 min)
 *
 * Supported tokens (case-insensitive, anywhere in text — typed or dictated):
 * - Dates: today, tomorrow/tmr, mon..sun, monday..sunday, inbox/someday, YYYY-MM-DD
 * - Times: 5pm, 5 p.m., 5:30pm, 9am, 14:30
 * - Durations: 15m, 30min, 30 minutes, 1h, 2 hours, 1.5h, 1h30m, half an hour, an hour
 * - Priorities: !high, !h, !!!, "high priority", "priority high", !med, "medium priority", !low, "low priority"
 * - Repeats: #daily, #weekdays, #weekly, #monthly
 * - Pin: #top, #top3
 */
object RapidLogParser {

    private val durationCombinedRegex = Regex("""(?i)\b(\d+)\s*h(?:r|rs|our|ours)?\s*(?:and\s+)?(\d+)\s*m(?:in|ins|inute|inutes)?\b""")
    private val durationDecimalHourRegex = Regex("""(?i)\b(\d+(?:\.\d+)?)\s*(?:h|hr|hrs|hour|hours)\b""")
    private val durationMinRegex = Regex("""(?i)\b(\d+)\s*m(?:in|ins|inute|inutes)?\b""")
    private val durationHalfHourRegex = Regex("""(?i)\bhalf\s+an?\s+hour\b""")
    private val durationOneHourRegex = Regex("""(?i)\b(?:an|one)\s+hour\b""")
    private val time12hRegex = Regex("""(?i)\b(1[0-2]|0?[1-9])(?::([0-5]\d))?\s*(a\.?m\.?|p\.?m\.?)(?![a-z0-9])""")
    private val time24hRegex = Regex("""\b([01]?\d|2[0-3]):([0-5]\d)\b""")
    private val isoDateRegex = Regex("""\b(\d{4}-\d{2}-\d{2})\b""")
    private val prioritySymbolRegex = Regex("""(?i)(?:^|\s)(!high|!h|!!!|!medium|!med|!m|!!|!low|!l|!)(?=\s|$)""")
    private val prioritySpokenRegex = Regex(
        """(?i)\b(?:(high|medium|low)\s+priority|priority\s+(high|medium|low))\b"""
    )
    private val repeatRegex = Regex("""(?i)(?:^|\s)(#daily|#weekdays|#weekly|#monthly)(?=\s|$)""")
    private val pinRegex = Regex("""(?i)(?:^|\s)(#top3|#top)(?=\s|$)""")

    fun parse(
        rawInput: String,
        defaultDate: LocalDate?,
        today: LocalDate = LocalDate.now()
    ): ParsedQuickAdd {
        var working = rawInput.trim()

        // 1. Detect Bullet-Journal prefix
        var itemType = ItemType.TASK
        when {
            working.startsWith("[]") -> {
                itemType = ItemType.TASK
                working = working.removePrefix("[]").trimStart()
            }
            working.startsWith("@") -> {
                itemType = ItemType.EVENT
                working = working.removePrefix("@").trimStart()
            }
            working.startsWith("o ", ignoreCase = true) -> {
                itemType = ItemType.EVENT
                working = working.drop(2).trimStart()
            }
            working.startsWith("- ") || working == "-" -> {
                itemType = ItemType.NOTE
                working = working.removePrefix("-").trimStart()
            }
        }

        // 2. Priority extraction (symbol shorthand first, then spoken phrase)
        var priority = Priority.MEDIUM
        val symbolPriorityMatch = prioritySymbolRegex.find(working)
        if (symbolPriorityMatch != null) {
            val token = symbolPriorityMatch.groupValues[1].lowercase(Locale.ROOT)
            priority = when (token) {
                "!high", "!h", "!!!" -> Priority.HIGH
                "!low", "!l", "!" -> Priority.LOW
                else -> Priority.MEDIUM
            }
            working = working.removeRange(symbolPriorityMatch.range).trim()
        } else {
            prioritySpokenRegex.find(working)?.let { match ->
                val word = match.groupValues[1].ifEmpty { match.groupValues[2] }.lowercase(Locale.ROOT)
                priority = when (word) {
                    "high" -> Priority.HIGH
                    "low" -> Priority.LOW
                    else -> Priority.MEDIUM
                }
                working = working.removeRange(match.range).trim()
            }
        }

        // 3. Repeat rule extraction
        var repeatRule = RepeatRule.NONE
        repeatRegex.find(working)?.let { match ->
            repeatRule = when (match.groupValues[1].lowercase(Locale.ROOT)) {
                "#daily" -> RepeatRule.DAILY
                "#weekdays" -> RepeatRule.WEEKDAYS
                "#weekly" -> RepeatRule.WEEKLY
                "#monthly" -> RepeatRule.MONTHLY
                else -> RepeatRule.NONE
            }
            working = working.removeRange(match.range).trim()
        }

        // 4. Top 3 pin shortcut
        var isPinned = false
        pinRegex.find(working)?.let { match ->
            isPinned = true
            working = working.removeRange(match.range).trim()
        }

        // 5. Date extraction
        var dueDate: LocalDate? = defaultDate
        var explicitDateFound = false

        isoDateRegex.find(working)?.let { match ->
            val parsed = runCatching { LocalDate.parse(match.groupValues[1]) }.getOrNull()
            if (parsed != null) {
                dueDate = parsed
                explicitDateFound = true
                working = working.removeRange(match.range).trim()
            }
        }

        if (!explicitDateFound) {
            val tokens = working.split(Regex("""\s+""")).toMutableList()
            val removeIndices = mutableListOf<Int>()
            for (i in tokens.indices) {
                val clean = tokens[i].lowercase(Locale.ROOT).trimEnd(',', '.')
                val matchedDate: Pair<Boolean, LocalDate?> = when (clean) {
                    "today", "tod" -> true to today
                    "tomorrow", "tmr", "tmrw" -> true to today.plusDays(1)
                    "inbox", "someday" -> true to null
                    "mon", "monday" -> true to nextDay(today, DayOfWeek.MONDAY)
                    "tue", "tues", "tuesday" -> true to nextDay(today, DayOfWeek.TUESDAY)
                    "wed", "wednesday" -> true to nextDay(today, DayOfWeek.WEDNESDAY)
                    "thu", "thur", "thurs", "thursday" -> true to nextDay(today, DayOfWeek.THURSDAY)
                    "fri", "friday" -> true to nextDay(today, DayOfWeek.FRIDAY)
                    "sat", "saturday" -> true to nextDay(today, DayOfWeek.SATURDAY)
                    "sun", "sunday" -> true to nextDay(today, DayOfWeek.SUNDAY)
                    else -> false to null
                }
                if (matchedDate.first) {
                    dueDate = matchedDate.second
                    removeIndices.add(i)
                    break
                }
            }
            if (removeIndices.isNotEmpty()) {
                working = tokens.filterIndexed { idx, _ -> idx !in removeIndices }.joinToString(" ").trim()
            }
        }

        // 6. Clock time extraction (12h including "a.m."/"p.m." first, then 24h)
        var scheduledTime: LocalTime? = null
        val match12h = time12hRegex.find(working)
        if (match12h != null) {
            val rawHour = match12h.groupValues[1].toIntOrNull()
            val rawMin = match12h.groupValues[2].ifEmpty { "0" }.toIntOrNull() ?: 0
            val amPm = match12h.groupValues[3].replace(".", "").lowercase(Locale.ROOT)
            if (rawHour != null && rawHour in 1..12 && rawMin in 0..59) {
                val hour24 = when {
                    amPm == "am" && rawHour == 12 -> 0
                    amPm == "pm" && rawHour != 12 -> rawHour + 12
                    else -> rawHour
                }
                scheduledTime = runCatching { LocalTime.of(hour24, rawMin) }.getOrNull()
                working = working.removeRange(match12h.range).trim()
            }
        } else {
            val match24h = time24hRegex.find(working)
            if (match24h != null) {
                val hour = match24h.groupValues[1].toIntOrNull()
                val min = match24h.groupValues[2].toIntOrNull()
                if (hour != null && min != null && hour in 0..23 && min in 0..59) {
                    scheduledTime = runCatching { LocalTime.of(hour, min) }.getOrNull()
                    working = working.removeRange(match24h.range).trim()
                }
            }
        }

        // 7. Duration extraction (ignored for Notes, which always add 0 minutes)
        var durationMinutes = if (itemType == ItemType.NOTE) 0 else 30
        if (itemType != ItemType.NOTE) {
            val combinedMatch = durationCombinedRegex.find(working)
            if (combinedMatch != null) {
                val h = combinedMatch.groupValues[1].toIntOrNull() ?: 0
                val m = combinedMatch.groupValues[2].toIntOrNull() ?: 0
                durationMinutes = (h * 60 + m).coerceIn(1, 480)
                working = working.removeRange(combinedMatch.range).trim()
            } else {
                val hourMatch = durationDecimalHourRegex.find(working)
                if (hourMatch != null) {
                    val h = hourMatch.groupValues[1].toDoubleOrNull() ?: 0.5
                    durationMinutes = (h * 60.0).toInt().coerceIn(1, 480)
                    working = working.removeRange(hourMatch.range).trim()
                } else {
                    val minMatch = durationMinRegex.find(working)
                    if (minMatch != null) {
                        val m = minMatch.groupValues[1].toIntOrNull() ?: 30
                        durationMinutes = m.coerceIn(1, 480)
                        working = working.removeRange(minMatch.range).trim()
                    } else {
                        val halfHourMatch = durationHalfHourRegex.find(working)
                        if (halfHourMatch != null) {
                            durationMinutes = 30
                            working = working.removeRange(halfHourMatch.range).trim()
                        } else {
                            durationOneHourRegex.find(working)?.let { oneHourMatch ->
                                durationMinutes = 60
                                working = working.removeRange(oneHourMatch.range).trim()
                            }
                        }
                    }
                }
            }
        }

        // Clean leftover trailing prepositions/punctuation from natural voice dictation
        val cleanedTitle = working
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
            .replace(Regex("""(?i)(?:\s+\b(?:at|for)\b)+\s*$"""), "")
            .trimEnd(',', ';')
            .trim()

        return ParsedQuickAdd(
            title = cleanedTitle,
            type = itemType,
            dueDate = dueDate,
            scheduledTime = scheduledTime,
            durationMinutes = if (itemType == ItemType.NOTE) 0 else durationMinutes,
            priority = priority,
            repeatRule = repeatRule,
            isPinnedTop3 = isPinned
        )
    }

    private fun nextDay(today: LocalDate, target: DayOfWeek): LocalDate {
        return today.with(TemporalAdjusters.next(target))
    }
}
