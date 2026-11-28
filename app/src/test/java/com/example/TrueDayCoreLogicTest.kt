package com.example

import com.example.domain.model.CapacityCalculator
import com.example.domain.model.ItemType
import com.example.domain.model.PlannerItem
import com.example.domain.model.Priority
import com.example.domain.model.RepeatRule
import com.example.domain.model.UserSettings
import com.example.domain.parser.RapidLogParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class TrueDayCoreLogicTest {

    private val baseDate = LocalDate.of(2026, 11, 27) // Friday

    @Test
    fun `rapid log parser extracts task title date time duration and high priority`() {
        val parsed = RapidLogParser.parse(
            rawInput = "Call mom tomorrow 5pm 30m !high",
            defaultDate = baseDate,
            today = baseDate
        )
        assertEquals("Call mom", parsed.title)
        assertEquals(ItemType.TASK, parsed.type)
        assertEquals(baseDate.plusDays(1), parsed.dueDate)
        assertEquals(LocalTime.of(17, 0), parsed.scheduledTime)
        assertEquals(30, parsed.durationMinutes)
        assertEquals(Priority.HIGH, parsed.priority)
    }

    @Test
    fun `rapid log parser handles event and quick note prefixes with zero minutes for notes`() {
        val event = RapidLogParser.parse("@ Design review 10:30am 1h", baseDate, baseDate)
        assertEquals(ItemType.EVENT, event.type)
        assertEquals("Design review", event.title)
        assertEquals(LocalTime.of(10, 30), event.scheduledTime)
        assertEquals(60, event.durationMinutes)

        val note = RapidLogParser.parse("- Bring charger 45m", baseDate, baseDate)
        assertEquals(ItemType.NOTE, note.type)
        assertEquals(0, note.durationMinutes)
    }

    @Test
    fun `rapid log parser handles natural spoken dictation phrasing`() {
        val parsed = RapidLogParser.parse(
            rawInput = "Call mom tomorrow 5 p.m. 30 minutes high priority",
            defaultDate = baseDate,
            today = baseDate
        )
        assertEquals("Call mom", parsed.title)
        assertEquals(ItemType.TASK, parsed.type)
        assertEquals(baseDate.plusDays(1), parsed.dueDate)
        assertEquals(LocalTime.of(17, 0), parsed.scheduledTime)
        assertEquals(30, parsed.durationMinutes)
        assertEquals(Priority.HIGH, parsed.priority)

        val spokenHalfHour = RapidLogParser.parse(
            rawInput = "@ Team sync 10:30 a.m. half an hour low priority",
            defaultDate = baseDate,
            today = baseDate
        )
        assertEquals("Team sync", spokenHalfHour.title)
        assertEquals(ItemType.EVENT, spokenHalfHour.type)
        assertEquals(LocalTime.of(10, 30), spokenHalfHour.scheduledTime)
        assertEquals(30, spokenHalfHour.durationMinutes)
        assertEquals(Priority.LOW, spokenHalfHour.priority)
    }

    @Test
    fun `capacity calculator guards against division by zero`() {
        val metrics = CapacityCalculator.calculate(
            todayItems = listOf(
                PlannerItem(id = "1", title = "Deep work", durationMinutes = 60, dueDateIso = baseDate.toString())
            ),
            settings = UserSettings(availableMinutes = 0, realityTaxEnabled = true)
        )
        assertEquals(0, metrics.availableMinutes)
        assertEquals(1f, metrics.rawFillFraction)
        assertTrue(metrics.isOverloaded)
        assertEquals(100, metrics.percentUsed)
    }

    @Test
    fun `capacity calculator applies 15 percent reality tax and excludes quick notes`() {
        val items = listOf(
            PlannerItem(id = "1", title = "Build", durationMinutes = 100, type = ItemType.TASK, dueDateIso = baseDate.toString()),
            PlannerItem(id = "2", title = "Note", durationMinutes = 45, type = ItemType.NOTE, dueDateIso = baseDate.toString())
        )
        val metrics = CapacityCalculator.calculate(
            todayItems = items,
            settings = UserSettings(availableMinutes = 360, realityTaxEnabled = true)
        )
        assertEquals(100, metrics.rawPlannedMinutes)
        assertEquals(15, metrics.realityTaxMinutes)
        assertEquals(115, metrics.effectivePlannedMinutes)
        assertFalse(metrics.isOverloaded)
    }

    @Test
    fun `rough day mode caps available hours to 2h and filters to top 3 only`() {
        val items = listOf(
            PlannerItem(id = "1", title = "Anchor", durationMinutes = 90, isPinnedTop3 = true, dueDateIso = baseDate.toString()),
            PlannerItem(id = "2", title = "Secondary", durationMinutes = 180, isPinnedTop3 = false, dueDateIso = baseDate.toString())
        )
        val metrics = CapacityCalculator.calculate(
            todayItems = items,
            settings = UserSettings(availableMinutes = 360, realityTaxEnabled = false, roughDayModeEnabled = true)
        )
        assertEquals(120, metrics.availableMinutes)
        assertEquals(90, metrics.rawPlannedMinutes)
        assertFalse(metrics.isOverloaded)
    }

    @Test
    fun `balance my day suggests lowest priority unpinned tasks first`() {
        val highPinned = PlannerItem(id = "1", title = "Ship release", durationMinutes = 120, priority = Priority.HIGH, isPinnedTop3 = true)
        val lowTask = PlannerItem(id = "2", title = "Sort emails", durationMinutes = 90, priority = Priority.LOW)
        val medTask = PlannerItem(id = "3", title = "Review docs", durationMinutes = 60, priority = Priority.MEDIUM)

        val suggestions = CapacityCalculator.suggestItemsToDefer(
            todayItems = listOf(highPinned, lowTask, medTask),
            settings = UserSettings(availableMinutes = 180, realityTaxEnabled = false)
        )
        assertEquals(1, suggestions.size)
        assertEquals("2", suggestions.first().id)
    }

    @Test
    fun `weekdays repeat rule skips weekend`() {
        val next = CapacityCalculator.nextOccurrenceDate(baseDate, RepeatRule.WEEKDAYS) // Friday -> Monday
        assertEquals(LocalDate.of(2026, 11, 30), next)
        assertNull(CapacityCalculator.nextOccurrenceDate(baseDate, RepeatRule.NONE))
    }

    @Test
    fun `seven day horizon computes empty balanced and overloaded load statuses and anchors window`() {
        val settings = UserSettings(availableMinutes = 120, realityTaxEnabled = false)
        val day0 = baseDate // Friday
        val day1 = baseDate.plusDays(1) // Saturday (balanced: 60m <= 120m)
        val day2 = baseDate.plusDays(2) // Sunday (overloaded: 180m > 120m)
        val farFuture = baseDate.plusDays(14)

        val items = listOf(
            PlannerItem(id = "a", title = "Sat task", durationMinutes = 60, dueDateIso = day1.toString()),
            PlannerItem(id = "b", title = "Sun marathon", durationMinutes = 180, dueDateIso = day2.toString()),
            PlannerItem(id = "c", title = "Far task", durationMinutes = 90, dueDateIso = farFuture.toString())
        )

        // Selecting a day inside default 7-day window keeps window anchored on baseDate
        val defaultWindow = CapacityCalculator.calculateHorizonSummaries(
            allItems = items,
            selectedDate = day2,
            todayDate = day0,
            settings = settings
        )
        assertEquals(7, defaultWindow.size)
        assertEquals(day0, defaultWindow.first().date)
        assertEquals(com.example.domain.model.DayLoadStatus.EMPTY, defaultWindow[0].loadStatus)
        assertEquals(com.example.domain.model.DayLoadStatus.BALANCED, defaultWindow[1].loadStatus)
        assertEquals(60, defaultWindow[1].totalPlannedMinutes)
        assertEquals(com.example.domain.model.DayLoadStatus.OVERLOADED, defaultWindow[2].loadStatus)
        assertEquals(180, defaultWindow[2].totalPlannedMinutes)

        // Jumping further ahead via DatePicker anchors the 7-day window starting on selectedDate
        val jumpedWindow = CapacityCalculator.calculateHorizonSummaries(
            allItems = items,
            selectedDate = farFuture,
            todayDate = day0,
            settings = settings
        )
        assertEquals(7, jumpedWindow.size)
        assertEquals(farFuture, jumpedWindow.first().date)
        assertEquals(com.example.domain.model.DayLoadStatus.BALANCED, jumpedWindow.first().loadStatus)
        assertEquals(90, jumpedWindow.first().totalPlannedMinutes)
    }

    @Test
    fun `quick add defaults to selected future date unless explicit date token is typed`() {
        val selectedFuture = baseDate.plusDays(4)

        val implicitDate = RapidLogParser.parse(
            rawInput = "Draft roadmap 1h",
            defaultDate = selectedFuture,
            today = baseDate
        )
        assertEquals("Draft roadmap", implicitDate.title)
        assertEquals(selectedFuture, implicitDate.dueDate)

        val explicitTomorrow = RapidLogParser.parse(
            rawInput = "Call mom tomorrow 30m",
            defaultDate = selectedFuture,
            today = baseDate
        )
        assertEquals("Call mom", explicitTomorrow.title)
        assertEquals(baseDate.plusDays(1), explicitTomorrow.dueDate)
    }
}
