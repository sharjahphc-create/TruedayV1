package com.elisha.trueday.app.domain.parser

import com.elisha.trueday.app.domain.model.ItemType
import com.elisha.trueday.app.domain.model.Priority
import com.elisha.trueday.app.domain.model.RepeatRule
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/**
 * Structured preview produced live as the user types or dictates in the Quick-Add bar.
 * Plain text always works first; optional shortcuts set [hasRecognizedShortcut] and [usedSymbolShortcut].
 */
data class ParsedQuickAdd(
    val title: String,
    val type: ItemType,
    val dueDate: LocalDate?,
    val scheduledTime: LocalTime?,
    val durationMinutes: Int,
    val priority: Priority,
    val repeatRule: RepeatRule = RepeatRule.NONE,
    val isPinnedTop3: Boolean = false,
    val hasRecognizedShortcut: Boolean = false,
    val usedSymbolShortcut: Boolean = false
)

/**
 * 100% offline, deterministic, plain-text-first Quick-Add parser.
 * Zero AI APIs, zero network calls, crash-safe on arbitrary typed or spoken input.
 *
 * Plain text first:
 * - Any ordinary text ("Call mom at 5", "Wow!", "Check inbox") becomes a clean Task with
 *   that exact title, default date, and no mangling.
 *
 * Optional shortcuts (case-insensitive, anywhere in text — typed or dictated):
 * - Prefixes: "[] " -> Task, "@ " or lowercase "o " -> Fixed Event, "- " -> Quick Note (0 min)
 * - Dates: today, tomorrow/tmr, mon..sun, monday..sunday, #inbox/#someday, YYYY-MM-DD
 * - Times: 5pm, 5 p.m., 5:30pm, 9am, 14:30 (2-digit 24h hours so "John 3:16" stays intact)
 * - Durations: 15m, 30min, 30 minutes, 1h, 2 hours, 1.5h, 1h30m, half an hour, an hour
 * - Priorities: !high, !h, !!!, "high priority", !med, !!, "medium priority", !low, !l, "low priority"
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
    // Strict 2-digit 24-hour clock (00:00..23:59) so references like "John 3:16" or "score 2:10" are not mangled
    private val time24hRegex = Regex("""\b([01]\d|2[0-3]):([0-5]\d)\b""")
    private val isoDateRegex = Regex("""\b(\d{4}-\d{2}-\d{2})\b""")
    // Note: lone "!" is intentionally excluded so plain titles like "Wow !" or "Wow!" are never mangled
    private val prioritySymbolRegex = Regex("""(?i)(?:^|\s)(!high|!h|!!!|!medium|!med|!m|!!|!low|!l)(?=\s|$)""")
    private val prioritySpokenRegex = Regex(
        """(?i)\b(?:(high|medium|low)\s+priority|priority\s+(high|medium|low))\b"""
    )
    private val repeatRegex = Regex("""(?i)(?:^|\s)(#daily|#weekdays|#weekly|#monthly)(?=\s|$)""")
    private val pinRegex = Regex("""(?i)(?:^|\s)(#top3|#top)(?=\s|$)""")
    private val compactDurationSymbolRegex = Regex("""(?i)^\d+(?:\.\d+)?\s*(?:h|hr|hrs|m|min|mins)(?:\s*\d+\s*m(?:in|ins)?)?$""")

    fun parse(
        rawInput: String,
        defaultDate: LocalDate?,
        today: LocalDate
    ): ParsedQuickAdd {
        val originalTrimmed = rawInput.trim()
        var working = originalTrimmed

        var recognizedShortcut = false
        var usedSymbolShortcut = false
        var prefixMatched = false
        var timeExtracted = false
        var durationExtracted = false

        // 1. Detect optional Bullet-Journal prefix (require space after @ / o / - so handles like "@alice" or "O Canada" stay intact)
        var itemType = ItemType.TASK
        when {
            working == "[]" || working.startsWith("[] ") -> {
                itemType = ItemType.TASK
                working = working.removePrefix("[]").trimStart()
                recognizedShortcut = true
                usedSymbolShortcut = true
                prefixMatched = true
            }
            working == "@" || working.startsWith("@ ") -> {
                itemType = ItemType.EVENT
                working = working.removePrefix("@").trimStart()
                recognizedShortcut = true
                usedSymbolShortcut = true
                prefixMatched = true
            }
            working.startsWith("o ") -> {
                itemType = ItemType.EVENT
                working = working.drop(2).trimStart()
                recognizedShortcut = true
                usedSymbolShortcut = true
                prefixMatched = true
            }
            working.startsWith("- ") || working == "-" -> {
                itemType = ItemType.NOTE
                working = working.removePrefix("-").trimStart()
                recognizedShortcut = true
                usedSymbolShortcut = true
                prefixMatched = true
            }
        }

        // 2. Priority extraction (symbol shorthand first, then spoken phrase)
        var priority = Priority.MEDIUM
        val symbolPriorityMatch = prioritySymbolRegex.find(working)
        if (symbolPriorityMatch != null) {
            val token = symbolPriorityMatch.groupValues[1].lowercase(Locale.ROOT)
            priority = when (token) {
                "!high", "!h", "!!!" -> Priority.HIGH
                "!low", "!l" -> Priority.LOW
                else -> Priority.MEDIUM
            }
            working = working.removeRange(symbolPriorityMatch.range).trim()
            recognizedShortcut = true
            usedSymbolShortcut = true
        } else {
            prioritySpokenRegex.find(working)?.let { match ->
                val word = match.groupValues[1].ifEmpty { match.groupValues[2] }.lowercase(Locale.ROOT)
                priority = when (word) {
                    "high" -> Priority.HIGH
                    "low" -> Priority.LOW
                    else -> Priority.MEDIUM
                }
                working = working.removeRange(match.range).trim()
                recognizedShortcut = true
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
            recognizedShortcut = true
            usedSymbolShortcut = true
        }

        // 4. Top 3 pin shortcut
        var isPinned = false
        pinRegex.find(working)?.let { match ->
            isPinned = true
            working = working.removeRange(match.range).trim()
            recognizedShortcut = true
            usedSymbolShortcut = true
        }

        // 5. Date extraction
        var dueDate: LocalDate? = defaultDate
        var explicitDateFound = false

        isoDateRegex.find(working)?.let { match ->
            val parsed = runCatching { LocalDate.parse(match.groupValues[1]) }.getOrNull()
            if (parsed != null) {
                dueDate = parsed
                explicitDateFound = true
                recognizedShortcut = true
                usedSymbolShortcut = true
                working = working.removeRange(match.range).trim()
            }
        }

        if (!explicitDateFound && working.isNotBlank()) {
            val tokens = working.split(Regex("""\s+""")).toMutableList()
            val removeIndices = mutableListOf<Int>()
            for (i in tokens.indices) {
                val clean = tokens[i].lowercase(Locale.ROOT).trimEnd(',', '.')
                val matchedDate: Triple<Boolean, LocalDate?, Boolean> = when (clean) {
                    "today", "tod" -> Triple(true, today, false)
                    "tomorrow", "tmr", "tmrw" -> Triple(true, today.plusDays(1), false)
                    "#inbox", "#someday" -> Triple(true, null, true)
                    "mon", "monday" -> Triple(true, nextDay(today, DayOfWeek.MONDAY), false)
                    "tue", "tues", "tuesday" -> Triple(true, nextDay(today, DayOfWeek.TUESDAY), false)
                    "wed", "wednesday" -> Triple(true, nextDay(today, DayOfWeek.WEDNESDAY), false)
                    "thu", "thur", "thurs", "thursday" -> Triple(true, nextDay(today, DayOfWeek.THURSDAY), false)
                    "fri", "friday" -> Triple(true, nextDay(today, DayOfWeek.FRIDAY), false)
                    "sat", "saturday" -> Triple(true, nextDay(today, DayOfWeek.SATURDAY), false)
                    "sun", "sunday" -> Triple(true, nextDay(today, DayOfWeek.SUNDAY), false)
                    else -> Triple(false, null, false)
                }
                if (matchedDate.first) {
                    // Only treat as a date token if other words remain for the task title
                    val remainingIfRemoved = tokens.filterIndexed { idx, _ -> idx != i }.joinToString(" ").trim()
                    if (remainingIfRemoved.isNotBlank()) {
                        dueDate = matchedDate.second
                        removeIndices.add(i)
                        recognizedShortcut = true
                        if (matchedDate.third) usedSymbolShortcut = true
                    }
                    break
                }
            }
            if (removeIndices.isNotEmpty()) {
                working = tokens.filterIndexed { idx, _ -> idx !in removeIndices }.joinToString(" ").trim()
            }
        }

        // 6. Clock time extraction (12h including "a.m."/"p.m." first, then strict 2-digit 24h)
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
                val candidateWorking = working.removeRange(match12h.range).trim()
                if (candidateWorking.isNotBlank() || prefixMatched) {
                    scheduledTime = runCatching { LocalTime.of(hour24, rawMin) }.getOrNull()
                    working = candidateWorking
                    recognizedShortcut = true
                    timeExtracted = true
                }
            }
        } else {
            val match24h = time24hRegex.find(working)
            if (match24h != null) {
                val hour = match24h.groupValues[1].toIntOrNull()
                val min = match24h.groupValues[2].toIntOrNull()
                if (hour != null && min != null && hour in 0..23 && min in 0..59) {
                    val candidateWorking = working.removeRange(match24h.range).trim()
                    if (candidateWorking.isNotBlank() || prefixMatched) {
                        scheduledTime = runCatching { LocalTime.of(hour, min) }.getOrNull()
                        working = candidateWorking
                        recognizedShortcut = true
                        usedSymbolShortcut = true
                        timeExtracted = true
                    }
                }
            }
        }

        // 7. Duration extraction (ignored for Notes; unscheduled Inbox captures default to 0m / Unestimated)
        var durationMinutes = if (itemType == ItemType.NOTE || dueDate == null) 0 else 30
        if (itemType != ItemType.NOTE) {
            fun applyDurationMatch(range: IntRange, mins: Int, matchedText: String) {
                val candidateWorking = working.removeRange(range).trim()
                if (candidateWorking.isNotBlank() || prefixMatched) {
                    durationMinutes = mins.coerceIn(1, 480)
                    working = candidateWorking
                    recognizedShortcut = true
                    durationExtracted = true
                    if (compactDurationSymbolRegex.matches(matchedText.trim())) {
                        usedSymbolShortcut = true
                    }
                }
            }

            val combinedMatch = durationCombinedRegex.find(working)
            if (combinedMatch != null) {
                val h = combinedMatch.groupValues[1].toIntOrNull() ?: 0
                val m = combinedMatch.groupValues[2].toIntOrNull() ?: 0
                applyDurationMatch(combinedMatch.range, h * 60 + m, combinedMatch.value)
            } else {
                val hourMatch = durationDecimalHourRegex.find(working)
                if (hourMatch != null) {
                    val h = hourMatch.groupValues[1].toDoubleOrNull() ?: 0.5
                    applyDurationMatch(hourMatch.range, (h * 60.0).toInt(), hourMatch.value)
                } else {
                    val minMatch = durationMinRegex.find(working)
                    if (minMatch != null) {
                        val m = minMatch.groupValues[1].toIntOrNull() ?: 30
                        applyDurationMatch(minMatch.range, m, minMatch.value)
                    } else {
                        val halfHourMatch = durationHalfHourRegex.find(working)
                        if (halfHourMatch != null) {
                            applyDurationMatch(halfHourMatch.range, 30, halfHourMatch.value)
                        } else {
                            durationOneHourRegex.find(working)?.let { oneHourMatch ->
                                applyDurationMatch(oneHourMatch.range, 60, oneHourMatch.value)
                            }
                        }
                    }
                }
            }
        }

        // 8. Plain-text-first cleanup:
        // If no shortcut was recognized at all, return the exact trimmed plain text untouched.
        val cleanedTitle = if (!recognizedShortcut) {
            originalTrimmed
        } else {
            var cleaned = working.replace(Regex("""\s{2,}"""), " ").trim()
            if (timeExtracted) {
                cleaned = cleaned.replace(Regex("""(?i)\s+\bat\s*$"""), "").trim()
            }
            if (durationExtracted) {
                cleaned = cleaned.replace(Regex("""(?i)\s+\bfor\s*$"""), "").trim()
            }
            cleaned.trimEnd(',', ';').trim()
        }

        return ParsedQuickAdd(
            title = cleanedTitle,
            type = itemType,
            dueDate = dueDate,
            scheduledTime = scheduledTime,
            durationMinutes = if (itemType == ItemType.NOTE) 0 else durationMinutes,
            priority = priority,
            repeatRule = repeatRule,
            isPinnedTop3 = isPinned,
            hasRecognizedShortcut = recognizedShortcut,
            usedSymbolShortcut = usedSymbolShortcut
        )
    }

    private fun nextDay(today: LocalDate, target: DayOfWeek): LocalDate {
        return today.with(TemporalAdjusters.next(target))
    }
}
