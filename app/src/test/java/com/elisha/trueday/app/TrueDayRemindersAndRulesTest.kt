package com.elisha.trueday.app

import android.content.Intent
import com.elisha.trueday.app.data.reminder.ReminderRescheduleReceiver
import com.elisha.trueday.app.data.reminder.ReminderScheduler
import com.elisha.trueday.app.domain.model.CapacityCalculator
import com.elisha.trueday.app.domain.model.DeferredReflectionPolicy
import com.elisha.trueday.app.domain.model.ItemType
import com.elisha.trueday.app.domain.model.PlannerItem
import com.elisha.trueday.app.domain.model.RepeatRule
import com.elisha.trueday.app.domain.model.UserSettings
import com.elisha.trueday.app.domain.model.WeekdayCapacity
import com.elisha.trueday.app.domain.time.MutableTrueDayClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Phase 5 unit tests covering:
 * - Reminder scheduling math with an injected clock (normal, midnight, DST, time-zone shifts,
 *   edit/snooze/complete/delete/inbox cancellation, and reschedule receiver broadcast coverage)
 * - Deferred counter behavior (triggers once at 3 postponements with zero repeated nagging)
 * - Repeating tasks across month ends (including leap years) and weekdays
 * - Reality Tax (+15%) calculations at 0%, 50%, 100%, and 150% load
 */
class TrueDayRemindersAndRulesTest {

    // -------------------------------------------------------------------------
    // 1. Reminder scheduling math with injected clock
    // -------------------------------------------------------------------------

    @Test
    fun `reminder delay math computes exact elapsed ms for future same-day and across midnight`() {
        val nyZone = ZoneId.of("America/New_York")
        val clock = MutableTrueDayClock(
            currentInstant = LocalDateTime.of(2026, 5, 10, 9, 15).atZone(nyZone).toInstant(),
            currentZone = nyZone
        )

        val sameDayTask = PlannerItem(
            id = "rem-1",
            title = "Dentist",
            dueDateIso = "2026-05-10",
            scheduledTimeIso = "11:45"
        )
        assertEquals(
            Duration.ofHours(2).plusMinutes(30).toMillis(),
            ReminderScheduler.computeReminderDelayMillis(sameDayTask, clock)
        )

        val nextMorningTask = PlannerItem(
            id = "rem-2",
            title = "Morning walk",
            dueDateIso = "2026-05-11",
            scheduledTimeIso = "07:15"
        )
        assertEquals(
            Duration.ofHours(22).toMillis(),
            ReminderScheduler.computeReminderDelayMillis(nextMorningTask, clock)
        )
    }

    @Test
    fun `reminder delay math handles DST spring-forward, fall-back, and time-zone changes`() {
        val nyZone = ZoneId.of("America/New_York")

        // Spring forward (2026-03-08: 2:00 AM jumps to 3:00 AM -> 1:00 AM to 4:00 AM is 2 real hours)
        val springClock = MutableTrueDayClock(
            currentInstant = LocalDateTime.of(2026, 3, 8, 1, 0).atZone(nyZone).toInstant(),
            currentZone = nyZone
        )
        val springReminder = PlannerItem(
            id = "dst-spring",
            title = "Flight check-in",
            dueDateIso = "2026-03-08",
            scheduledTimeIso = "04:00"
        )
        assertEquals(
            Duration.ofHours(2).toMillis(),
            ReminderScheduler.computeReminderDelayMillis(springReminder, springClock)
        )

        // Fall back (2026-11-01: 2:00 AM repeats -> 00:30 EDT to 03:30 EST is 4 real hours)
        val fallClock = MutableTrueDayClock(
            currentInstant = LocalDateTime.of(2026, 11, 1, 0, 30).atZone(nyZone).toInstant(),
            currentZone = nyZone
        )
        val fallReminder = PlannerItem(
            id = "dst-fall",
            title = "Early train",
            dueDateIso = "2026-11-01",
            scheduledTimeIso = "03:30"
        )
        assertEquals(
            Duration.ofHours(4).toMillis(),
            ReminderScheduler.computeReminderDelayMillis(fallReminder, fallClock)
        )

        // Time-zone change: user flies from New York (UTC-4) to Los Angeles (UTC-7) at the same instant
        // At 12:00 PM New York (= 9:00 AM Los Angeles), a 2:00 PM local reminder moves from 2h away to 5h away.
        val travelClock = MutableTrueDayClock(
            currentInstant = LocalDateTime.of(2026, 6, 15, 12, 0).atZone(nyZone).toInstant(),
            currentZone = nyZone
        )
        val afternoonItem = PlannerItem(
            id = "tz-item",
            title = "Afternoon review",
            dueDateIso = "2026-06-15",
            scheduledTimeIso = "14:00"
        )
        assertEquals(
            Duration.ofHours(2).toMillis(),
            ReminderScheduler.computeReminderDelayMillis(afternoonItem, travelClock)
        )
        travelClock.setZone(ZoneId.of("America/Los_Angeles"))
        assertEquals(
            Duration.ofHours(5).toMillis(),
            ReminderScheduler.computeReminderDelayMillis(afternoonItem, travelClock)
        )
    }

    @Test
    fun `reminder delay returns null for past, completed, deleted, or unscheduled items and updates on edit or snooze`() {
        val utc = ZoneId.of("UTC")
        val clock = MutableTrueDayClock(
            currentInstant = LocalDateTime.of(2026, 8, 12, 10, 0).atZone(utc).toInstant(),
            currentZone = utc
        )

        val base = PlannerItem(
            id = "rem-edit",
            title = "Take medication",
            dueDateIso = "2026-08-12",
            scheduledTimeIso = "11:00"
        )
        // Active future item -> 1h
        assertEquals(Duration.ofHours(1).toMillis(), ReminderScheduler.computeReminderDelayMillis(base, clock))

        // Edited to 13:30 -> 3h 30m
        val edited = base.copy(scheduledTimeIso = "13:30")
        assertEquals(
            Duration.ofHours(3).plusMinutes(30).toMillis(),
            ReminderScheduler.computeReminderDelayMillis(edited, clock)
        )

        // Snoozed / deferred to tomorrow at same time -> 25h
        val snoozed = base.copy(dueDateIso = "2026-08-13")
        assertEquals(Duration.ofHours(25).toMillis(), ReminderScheduler.computeReminderDelayMillis(snoozed, clock))

        // Completed, soft-deleted, Inbox (no date), no clock time, exact current time, or past -> null (cancels reminder)
        assertNull(ReminderScheduler.computeReminderDelayMillis(base.copy(isCompleted = true), clock))
        assertNull(ReminderScheduler.computeReminderDelayMillis(base.copy(isDeleted = true), clock))
        assertNull(ReminderScheduler.computeReminderDelayMillis(base.copy(dueDateIso = null), clock))
        assertNull(ReminderScheduler.computeReminderDelayMillis(base.copy(scheduledTimeIso = null), clock))
        assertNull(ReminderScheduler.computeReminderDelayMillis(base.copy(scheduledTimeIso = "10:00"), clock))
        assertNull(ReminderScheduler.computeReminderDelayMillis(base.copy(scheduledTimeIso = "09:59"), clock))
    }

    @Test
    fun `reschedule receiver listens for boot, app update, clock set, and time-zone changes`() {
        assertEquals(
            setOf(
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_MY_PACKAGE_REPLACED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED
            ),
            ReminderRescheduleReceiver.SUPPORTED_ACTIONS
        )
    }

    // -------------------------------------------------------------------------
    // 2. Deferred counter (3 postponements, NO repeated nagging)
    // -------------------------------------------------------------------------

    @Test
    fun `deferred reflection prompts once on third postponement and never nags on 4th 5th or 6th`() {
        assertEquals(3, DeferredReflectionPolicy.REFLECTION_THRESHOLD)

        // 0 -> 1: too early
        assertFalse(DeferredReflectionPolicy.shouldPromptReflection(previousDeferredCount = 0, newDeferredCount = 1))
        // 1 -> 2: too early
        assertFalse(DeferredReflectionPolicy.shouldPromptReflection(previousDeferredCount = 1, newDeferredCount = 2))
        // 2 -> 3: exact threshold crossing -> prompt ONCE
        assertTrue(DeferredReflectionPolicy.shouldPromptReflection(previousDeferredCount = 2, newDeferredCount = 3))

        // Subsequent postponements after the user decided to keep the task must NOT nag again
        assertFalse(DeferredReflectionPolicy.shouldPromptReflection(previousDeferredCount = 3, newDeferredCount = 4))
        assertFalse(DeferredReflectionPolicy.shouldPromptReflection(previousDeferredCount = 4, newDeferredCount = 5))
        assertFalse(DeferredReflectionPolicy.shouldPromptReflection(previousDeferredCount = 5, newDeferredCount = 6))
        assertFalse(DeferredReflectionPolicy.shouldPromptReflection(previousDeferredCount = 10, newDeferredCount = 11))

        // No-op / reset guard
        assertFalse(DeferredReflectionPolicy.shouldPromptReflection(previousDeferredCount = 3, newDeferredCount = 3))
        assertFalse(DeferredReflectionPolicy.shouldPromptReflection(previousDeferredCount = 3, newDeferredCount = 0))
    }

    // -------------------------------------------------------------------------
    // 3. Repeating tasks across month ends and weekdays
    // -------------------------------------------------------------------------

    @Test
    fun `monthly repeating tasks handle every short month end and leap year safely`() {
        // Non-leap year (2026): Jan 31 -> Feb 28
        assertEquals(
            LocalDate.of(2026, 2, 28),
            CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 1, 31), RepeatRule.MONTHLY)
        )
        // Leap year (2028): Jan 31 -> Feb 29, and Jan 30 -> Feb 29
        assertEquals(
            LocalDate.of(2028, 2, 29),
            CapacityCalculator.nextOccurrenceDate(LocalDate.of(2028, 1, 31), RepeatRule.MONTHLY)
        )
        assertEquals(
            LocalDate.of(2028, 2, 29),
            CapacityCalculator.nextOccurrenceDate(LocalDate.of(2028, 1, 30), RepeatRule.MONTHLY)
        )
        // 31-day -> 30-day month transitions
        assertEquals(
            LocalDate.of(2026, 4, 30),
            CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 3, 31), RepeatRule.MONTHLY)
        )
        assertEquals(
            LocalDate.of(2026, 6, 30),
            CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 5, 31), RepeatRule.MONTHLY)
        )
        assertEquals(
            LocalDate.of(2026, 9, 30),
            CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 8, 31), RepeatRule.MONTHLY)
        )
        assertEquals(
            LocalDate.of(2026, 11, 30),
            CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 10, 31), RepeatRule.MONTHLY)
        )
        // Year-end rollover: Dec 31 -> Jan 31 next year
        assertEquals(
            LocalDate.of(2027, 1, 31),
            CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 12, 31), RepeatRule.MONTHLY)
        )
    }

    @Test
    fun `weekday repeating tasks skip Saturday and Sunday across every day of week and month ends`() {
        // Monday 2026-06-01 -> Tuesday 2026-06-02
        assertEquals(
            LocalDate.of(2026, 6, 2),
            CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 6, 1), RepeatRule.WEEKDAYS)
        )
        // Tuesday -> Wednesday
        assertEquals(
            LocalDate.of(2026, 6, 3),
            CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 6, 2), RepeatRule.WEEKDAYS)
        )
        // Wednesday -> Thursday
        assertEquals(
            LocalDate.of(2026, 6, 4),
            CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 6, 3), RepeatRule.WEEKDAYS)
        )
        // Thursday -> Friday
        assertEquals(
            LocalDate.of(2026, 6, 5),
            CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 6, 4), RepeatRule.WEEKDAYS)
        )
        // Friday -> Monday (skips Sat + Sun)
        val afterFriday = CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 6, 5), RepeatRule.WEEKDAYS)
        assertEquals(LocalDate.of(2026, 6, 8), afterFriday)
        assertEquals(DayOfWeek.MONDAY, afterFriday?.dayOfWeek)

        // Saturday -> Monday
        assertEquals(
            LocalDate.of(2026, 6, 8),
            CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 6, 6), RepeatRule.WEEKDAYS)
        )
        // Sunday -> Monday
        assertEquals(
            LocalDate.of(2026, 6, 8),
            CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 6, 7), RepeatRule.WEEKDAYS)
        )

        // Friday at month-end crosses into next month's Monday (Fri Jan 30 2026 -> Mon Feb 2 2026)
        assertEquals(
            LocalDate.of(2026, 2, 2),
            CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 1, 30), RepeatRule.WEEKDAYS)
        )
        // Friday Jul 31 2026 -> Monday Aug 3 2026
        assertEquals(
            LocalDate.of(2026, 8, 3),
            CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 7, 31), RepeatRule.WEEKDAYS)
        )
        // Non-repeating returns null
        assertNull(CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 6, 5), RepeatRule.NONE))
    }

    // -------------------------------------------------------------------------
    // 4. Reality Tax (+15%) at 0%, 50%, 100%, and 150% load
    // -------------------------------------------------------------------------

    @Test
    fun `reality tax calculates accurately at 0 percent 50 percent 100 percent and 150 percent load`() {
        val monday = LocalDate.of(2026, 5, 11) // Monday -> 360 min (6h) available
        val settingsTaxOn = UserSettings(
            weekdayCapacity = WeekdayCapacity.uniform(360),
            realityTaxEnabled = true,
            roughDayModeEnabled = false
        )
        val settingsTaxOff = settingsTaxOn.copy(realityTaxEnabled = false)

        fun taskOf(id: String, minutes: Int) = PlannerItem(
            id = id,
            title = "Task $id",
            type = ItemType.TASK,
            dueDateIso = monday.toString(),
            durationMinutes = minutes
        )

        // 0% load (0m of 360m)
        val load0 = CapacityCalculator.calculate(emptyList(), settingsTaxOn, monday)
        assertEquals(360, load0.availableMinutes)
        assertEquals(0, load0.rawPlannedMinutes)
        assertEquals(0, load0.realityTaxMinutes)
        assertEquals(0, load0.effectivePlannedMinutes)
        assertEquals(0, load0.percentUsed)
        assertEquals(360, load0.remainingFreeMinutes)
        assertEquals(0, load0.overflowMinutes)
        assertFalse(load0.isOverloaded)
        assertFalse(load0.isAtOrOverCapacity)
        assertEquals(0f, load0.rawFillFraction, 0.001f)
        assertEquals(0f, load0.effectiveFillFraction, 0.001f)

        // 50% raw load (180m of 360m): +15% tax = +27m -> 207m effective (57% used, still balanced)
        val load50 = CapacityCalculator.calculate(listOf(taskOf("t50", 180)), settingsTaxOn, monday)
        assertEquals(180, load50.rawPlannedMinutes)
        assertEquals(27, load50.realityTaxMinutes)
        assertEquals(207, load50.effectivePlannedMinutes)
        assertEquals(57, load50.percentUsed)
        assertEquals(153, load50.remainingFreeMinutes)
        assertEquals(0, load50.overflowMinutes)
        assertFalse(load50.isOverloaded)
        assertFalse(load50.isAtOrOverCapacity)
        assertEquals(0.5f, load50.rawFillFraction, 0.001f)
        assertEquals(207f / 360f, load50.effectiveFillFraction, 0.001f)

        val load50NoTax = CapacityCalculator.calculate(listOf(taskOf("t50", 180)), settingsTaxOff, monday)
        assertEquals(0, load50NoTax.realityTaxMinutes)
        assertEquals(50, load50NoTax.percentUsed)

        // 100% raw load (360m of 360m): +15% tax = +54m -> 414m effective (115% used, over capacity by 54m)
        val load100 = CapacityCalculator.calculate(listOf(taskOf("t100", 360)), settingsTaxOn, monday)
        assertEquals(360, load100.rawPlannedMinutes)
        assertEquals(54, load100.realityTaxMinutes)
        assertEquals(414, load100.effectivePlannedMinutes)
        assertEquals(115, load100.percentUsed)
        assertEquals(0, load100.remainingFreeMinutes)
        assertEquals(54, load100.overflowMinutes)
        assertTrue(load100.isOverloaded)
        assertTrue(load100.isAtOrOverCapacity)

        // Without Reality Tax, 100% raw load is exactly at capacity (100%) and NOT overloaded
        val load100NoTax = CapacityCalculator.calculate(listOf(taskOf("t100", 360)), settingsTaxOff, monday)
        assertEquals(0, load100NoTax.realityTaxMinutes)
        assertEquals(360, load100NoTax.effectivePlannedMinutes)
        assertEquals(100, load100NoTax.percentUsed)
        assertFalse(load100NoTax.isOverloaded)
        assertTrue(load100NoTax.isAtOrOverCapacity)

        // 150% raw load (540m of 360m): +15% tax = +81m -> 621m effective (172% used, over capacity by 261m)
        val load150 = CapacityCalculator.calculate(
            listOf(taskOf("t150a", 300), taskOf("t150b", 240)),
            settingsTaxOn,
            monday
        )
        assertEquals(540, load150.rawPlannedMinutes)
        assertEquals(81, load150.realityTaxMinutes)
        assertEquals(621, load150.effectivePlannedMinutes)
        assertEquals(172, load150.percentUsed)
        assertEquals(0, load150.remainingFreeMinutes)
        assertEquals(261, load150.overflowMinutes)
        assertTrue(load150.isOverloaded)
        assertTrue(load150.isAtOrOverCapacity)
        // Fill fractions stay safely clamped at 1.5f max
        assertEquals(1.5f, load150.rawFillFraction, 0.001f)
        assertEquals(1.5f, load150.effectiveFillFraction, 0.001f)

        val load150NoTax = CapacityCalculator.calculate(
            listOf(taskOf("t150a", 300), taskOf("t150b", 240)),
            settingsTaxOff,
            monday
        )
        assertEquals(0, load150NoTax.realityTaxMinutes)
        assertEquals(540, load150NoTax.effectivePlannedMinutes)
        assertEquals(150, load150NoTax.percentUsed)
        assertEquals(180, load150NoTax.overflowMinutes)
        assertTrue(load150NoTax.isOverloaded)
        assertNotNull(load150NoTax)
    }
}
