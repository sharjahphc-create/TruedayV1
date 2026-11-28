package com.elisha.trueday.app

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.elisha.trueday.app.data.backup.BackupManager
import com.elisha.trueday.app.data.preferences.SettingsDataStore
import com.elisha.trueday.app.data.reminder.ReminderScheduler
import com.elisha.trueday.app.domain.model.CapacityCalculator
import com.elisha.trueday.app.domain.model.PlannerItem
import com.elisha.trueday.app.domain.model.RepeatRule
import com.elisha.trueday.app.domain.model.UserSettings
import com.elisha.trueday.app.domain.time.DayBoundaryPolicy
import com.elisha.trueday.app.domain.time.MutableTrueDayClock
import com.elisha.trueday.app.domain.time.TrueDayClock
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

/**
 * Phase 3 unit tests covering:
 * - Midnight and custom "Day starts at" boundaries (default 4:00 AM, range 0..8)
 * - DST spring-forward and fall-back transitions (logical day rollover & reminder delays)
 * - Time zone changes without app restart
 * - Leap day, month-end, and year-end transitions
 * - Repeating tasks (DAILY, WEEKDAYS, WEEKLY, MONTHLY) across all boundaries
 * - DayBoundaryPolicy selected-date preservation when Today rolls over
 * - Non-destructive DataStore settings v3 -> v4 upgrade and backup compatibility
 * - Codebase invariant: zero direct clock calls outside TrueDayClock.kt
 */
class TrueDayTimeHandlingTest {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `midnight day boundary rolls over cleanly at 00_00_00`() {
        val utc = ZoneId.of("UTC")
        val clock = MutableTrueDayClock(
            currentInstant = LocalDateTime.of(2026, 6, 10, 23, 59, 59).atZone(utc).toInstant(),
            currentZone = utc
        )

        assertEquals(LocalDate.of(2026, 6, 10), clock.currentLogicalDate(dayStartHour = 0))
        assertEquals(1_000L, clock.millisUntilNextDayBoundary(dayStartHour = 0))

        clock.advance(Duration.ofSeconds(1))
        assertEquals(LocalDate.of(2026, 6, 11), clock.currentLogicalDate(dayStartHour = 0))
        assertEquals(Duration.ofHours(24).toMillis(), clock.millisUntilNextDayBoundary(dayStartHour = 0))
    }

    @Test
    fun `custom day start hour keeps late-night hours on yesterday until boundary`() {
        val zone = ZoneId.of("America/Chicago")
        val clock = MutableTrueDayClock(
            currentInstant = LocalDateTime.of(2026, 5, 12, 3, 59, 59).atZone(zone).toInstant(),
            currentZone = zone
        )

        // Default 4:00 AM start: 3:59:59 AM on May 12 is still logical May 11
        assertEquals(LocalDate.of(2026, 5, 11), clock.currentLogicalDate(TrueDayClock.DEFAULT_DAY_START_HOUR))
        assertEquals(1_000L, clock.millisUntilNextDayBoundary(TrueDayClock.DEFAULT_DAY_START_HOUR))

        // 1 second later at 4:00:00 AM -> logical May 12
        clock.advance(Duration.ofSeconds(1))
        assertEquals(LocalDate.of(2026, 5, 12), clock.currentLogicalDate(TrueDayClock.DEFAULT_DAY_START_HOUR))

        // Custom 6:00 AM start: 5:59:59 AM is still May 11; 6:00:00 AM becomes May 12
        clock.setLocal(LocalDateTime.of(2026, 5, 12, 5, 59, 59), zone)
        assertEquals(LocalDate.of(2026, 5, 11), clock.currentLogicalDate(dayStartHour = 6))
        clock.advance(Duration.ofSeconds(1))
        assertEquals(LocalDate.of(2026, 5, 12), clock.currentLogicalDate(dayStartHour = 6))

        // Clamping out-of-range start hours safely stays within 0..8
        assertEquals(0, TrueDayClock.clampDayStartHour(-3))
        assertEquals(8, TrueDayClock.clampDayStartHour(15))
    }

    @Test
    fun `dst spring forward rolls over at exact local 4am and measures 23-hour day and reminder delay`() {
        // America/New_York springs forward on Sunday, March 8, 2026: 01:59:59 EST -> 03:00:00 EDT
        val ny = ZoneId.of("America/New_York")
        val clock = MutableTrueDayClock(
            currentInstant = ZonedDateTime.of(2026, 3, 7, 4, 0, 0, 0, ny).toInstant(),
            currentZone = ny
        )

        // Day starting 2026-03-07 04:00 EST ends at 2026-03-08 04:00 EDT (23 physical hours later)
        assertEquals(LocalDate.of(2026, 3, 7), clock.currentLogicalDate(4))
        assertEquals(Duration.ofHours(23).toMillis(), clock.millisUntilNextDayBoundary(4))

        // 01:59 EST -> still March 7
        clock.set(ZonedDateTime.of(2026, 3, 8, 1, 59, 0, 0, ny).toInstant(), ny)
        assertEquals(LocalDate.of(2026, 3, 7), clock.currentLogicalDate(4))

        // 1 minute later is 03:00 EDT (2:00 AM skipped) -> still March 7
        clock.advance(Duration.ofMinutes(1))
        assertEquals(LocalTime.of(3, 0), clock.nowLocalTime())
        assertEquals(LocalDate.of(2026, 3, 7), clock.currentLogicalDate(4))

        // 03:59:59 EDT -> still March 7; 1 second later at 04:00:00 EDT -> March 8
        clock.set(ZonedDateTime.of(2026, 3, 8, 3, 59, 59, 0, ny).toInstant(), ny)
        assertEquals(LocalDate.of(2026, 3, 7), clock.currentLogicalDate(4))
        clock.advance(Duration.ofSeconds(1))
        assertEquals(LocalDate.of(2026, 3, 8), clock.currentLogicalDate(4))

        // Reminder at 08:00 EDT computed from 01:00 EST on spring-forward night is 6 physical hours away
        clock.set(ZonedDateTime.of(2026, 3, 8, 1, 0, 0, 0, ny).toInstant(), ny)
        val morningItem = PlannerItem(
            id = "dst-spring",
            title = "Morning walk",
            dueDateIso = "2026-03-08",
            scheduledTimeIso = "08:00"
        )
        val delayMs = ReminderScheduler.computeReminderDelayMillis(morningItem, clock)
        assertEquals(Duration.ofHours(6).toMillis(), delayMs)
    }

    @Test
    fun `dst fall back rolls over at exact local 4am and measures 25-hour day and reminder delay`() {
        // America/New_York falls back on Sunday, November 1, 2026: 01:59:59 EDT (-04) -> 01:00:00 EST (-05)
        val ny = ZoneId.of("America/New_York")
        val clock = MutableTrueDayClock(
            currentInstant = ZonedDateTime.of(2026, 10, 31, 4, 0, 0, 0, ny).toInstant(),
            currentZone = ny
        )

        // Day starting 2026-10-31 04:00 EDT ends at 2026-11-01 04:00 EST (25 physical hours later)
        assertEquals(LocalDate.of(2026, 10, 31), clock.currentLogicalDate(4))
        assertEquals(Duration.ofHours(25).toMillis(), clock.millisUntilNextDayBoundary(4))

        // Both occurrences of 01:30 AM (EDT -04:00 and EST -05:00) stay on October 31
        val first130Am = ZonedDateTime.ofLocal(LocalDateTime.of(2026, 11, 1, 1, 30), ny, ZoneOffset.ofHours(-4))
        val second130Am = ZonedDateTime.ofLocal(LocalDateTime.of(2026, 11, 1, 1, 30), ny, ZoneOffset.ofHours(-5))
        assertEquals(Duration.ofHours(1), Duration.between(first130Am, second130Am))

        clock.set(first130Am.toInstant(), ny)
        assertEquals(LocalDate.of(2026, 10, 31), clock.currentLogicalDate(4))

        clock.set(second130Am.toInstant(), ny)
        assertEquals(LocalDate.of(2026, 10, 31), clock.currentLogicalDate(4))

        // 03:59:59 EST -> still Oct 31; 04:00:00 EST -> Nov 1
        clock.set(ZonedDateTime.of(2026, 11, 1, 3, 59, 59, 0, ny).toInstant(), ny)
        assertEquals(LocalDate.of(2026, 10, 31), clock.currentLogicalDate(4))
        clock.advance(Duration.ofSeconds(1))
        assertEquals(LocalDate.of(2026, 11, 1), clock.currentLogicalDate(4))

        // Reminder at 08:00 EST computed from 00:30 EDT on fall-back night is 8h 30m physical time away
        clock.set(ZonedDateTime.of(2026, 11, 1, 0, 30, 0, 0, ny).toInstant(), ny)
        val morningItem = PlannerItem(
            id = "dst-fall",
            title = "Coffee",
            dueDateIso = "2026-11-01",
            scheduledTimeIso = "08:00"
        )
        val delayMs = ReminderScheduler.computeReminderDelayMillis(morningItem, clock)
        assertEquals(Duration.ofHours(8).plusMinutes(30).toMillis(), delayMs)
    }

    @Test
    fun `time zone change updates logical today immediately for the same instant`() {
        // 2026-06-15T06:30:00Z = June 14 23:30 PDT (Los Angeles) = June 15 15:30 JST (Tokyo)
        val instant = Instant.parse("2026-06-15T06:30:00Z")
        val clock = MutableTrueDayClock(instant, ZoneId.of("America/Los_Angeles"))

        assertEquals(LocalDate.of(2026, 6, 14), clock.currentLogicalDate(dayStartHour = 4))

        // Travel to Tokyo -> same instant is now afternoon of June 15
        clock.setZone(ZoneId.of("Asia/Tokyo"))
        assertEquals(LocalDate.of(2026, 6, 15), clock.currentLogicalDate(dayStartHour = 4))

        // In UTC at 06:30 -> June 15 with 4:00 AM start, or June 14 if start hour is 7:00 AM
        clock.setZone(ZoneId.of("UTC"))
        assertEquals(LocalDate.of(2026, 6, 15), clock.currentLogicalDate(dayStartHour = 4))
        assertEquals(LocalDate.of(2026, 6, 14), clock.currentLogicalDate(dayStartHour = 7))
    }

    @Test
    fun `leap day month end and year end boundaries resolve cleanly`() {
        val utc = ZoneId.of("UTC")
        val clock = MutableTrueDayClock(
            currentInstant = LocalDateTime.of(2028, 2, 29, 3, 30).atZone(utc).toInstant(),
            currentZone = utc
        )

        // Leap day 2028-02-29
        assertEquals(LocalDate.of(2028, 2, 28), clock.currentLogicalDate(4))
        clock.setLocal(LocalDateTime.of(2028, 2, 29, 4, 0), utc)
        assertEquals(LocalDate.of(2028, 2, 29), clock.currentLogicalDate(4))
        clock.setLocal(LocalDateTime.of(2028, 3, 1, 3, 30), utc)
        assertEquals(LocalDate.of(2028, 2, 29), clock.currentLogicalDate(4))
        clock.setLocal(LocalDateTime.of(2028, 3, 1, 4, 0), utc)
        assertEquals(LocalDate.of(2028, 3, 1), clock.currentLogicalDate(4))

        // Non-leap February -> March
        clock.setLocal(LocalDateTime.of(2026, 3, 1, 3, 59), utc)
        assertEquals(LocalDate.of(2026, 2, 28), clock.currentLogicalDate(4))
        clock.setLocal(LocalDateTime.of(2026, 3, 1, 4, 0), utc)
        assertEquals(LocalDate.of(2026, 3, 1), clock.currentLogicalDate(4))

        // Month end (March 31 -> April 1)
        clock.setLocal(LocalDateTime.of(2026, 4, 1, 3, 59), utc)
        assertEquals(LocalDate.of(2026, 3, 31), clock.currentLogicalDate(4))
        clock.setLocal(LocalDateTime.of(2026, 4, 1, 4, 0), utc)
        assertEquals(LocalDate.of(2026, 4, 1), clock.currentLogicalDate(4))

        // Year end (Dec 31 -> Jan 1)
        clock.setLocal(LocalDateTime.of(2027, 1, 1, 3, 59), utc)
        assertEquals(LocalDate.of(2026, 12, 31), clock.currentLogicalDate(4))
        clock.setLocal(LocalDateTime.of(2027, 1, 1, 4, 0), utc)
        assertEquals(LocalDate.of(2027, 1, 1), clock.currentLogicalDate(4))
    }

    @Test
    fun `repeating tasks advance accurately across dst leap day month end and year end`() {
        // DAILY across DST, leap day, month end, year end
        assertEquals(LocalDate.of(2026, 3, 8), CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 3, 7), RepeatRule.DAILY))
        assertEquals(LocalDate.of(2028, 2, 29), CapacityCalculator.nextOccurrenceDate(LocalDate.of(2028, 2, 28), RepeatRule.DAILY))
        assertEquals(LocalDate.of(2028, 3, 1), CapacityCalculator.nextOccurrenceDate(LocalDate.of(2028, 2, 29), RepeatRule.DAILY))
        assertEquals(LocalDate.of(2026, 4, 1), CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 3, 31), RepeatRule.DAILY))
        assertEquals(LocalDate.of(2027, 1, 1), CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 12, 31), RepeatRule.DAILY))

        // WEEKDAYS skips weekend across DST spring-forward, leap year, and year end
        assertEquals(LocalDate.of(2026, 3, 9), CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 3, 6), RepeatRule.WEEKDAYS))
        assertEquals(LocalDate.of(2028, 2, 28), CapacityCalculator.nextOccurrenceDate(LocalDate.of(2028, 2, 25), RepeatRule.WEEKDAYS))
        assertEquals(LocalDate.of(2028, 2, 29), CapacityCalculator.nextOccurrenceDate(LocalDate.of(2028, 2, 28), RepeatRule.WEEKDAYS))
        assertEquals(LocalDate.of(2028, 1, 3), CapacityCalculator.nextOccurrenceDate(LocalDate.of(2027, 12, 31), RepeatRule.WEEKDAYS))

        // WEEKLY across DST, leap day, and year end
        assertEquals(LocalDate.of(2026, 3, 12), CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 3, 5), RepeatRule.WEEKLY))
        assertEquals(LocalDate.of(2028, 3, 2), CapacityCalculator.nextOccurrenceDate(LocalDate.of(2028, 2, 24), RepeatRule.WEEKLY))
        assertEquals(LocalDate.of(2027, 1, 4), CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 12, 28), RepeatRule.WEEKLY))

        // MONTHLY handles non-leap Feb 28, leap Feb 29, 31 -> 30 clamping, and Dec -> Jan
        assertEquals(LocalDate.of(2026, 2, 28), CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 1, 31), RepeatRule.MONTHLY))
        assertEquals(LocalDate.of(2028, 2, 29), CapacityCalculator.nextOccurrenceDate(LocalDate.of(2028, 1, 31), RepeatRule.MONTHLY))
        assertEquals(LocalDate.of(2028, 3, 29), CapacityCalculator.nextOccurrenceDate(LocalDate.of(2028, 2, 29), RepeatRule.MONTHLY))
        assertEquals(LocalDate.of(2026, 4, 30), CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 3, 31), RepeatRule.MONTHLY))
        assertEquals(LocalDate.of(2027, 1, 31), CapacityCalculator.nextOccurrenceDate(LocalDate.of(2026, 12, 31), RepeatRule.MONTHLY))
    }

    @Test
    fun `day boundary policy advances selection when viewing today and preserves other dates`() {
        val oldToday = LocalDate.of(2026, 6, 10)
        val newToday = LocalDate.of(2026, 6, 11)
        val futureDate = LocalDate.of(2026, 6, 14)

        // User left app open on Today -> advances to new Today automatically
        assertEquals(
            newToday,
            DayBoundaryPolicy.reconcileSelectedDate(
                currentSelectedDate = oldToday,
                previousTodayDate = oldToday,
                newTodayDate = newToday
            )
        )

        // User was planning a future date -> keep them on that future date
        assertEquals(
            futureDate,
            DayBoundaryPolicy.reconcileSelectedDate(
                currentSelectedDate = futureDate,
                previousTodayDate = oldToday,
                newTodayDate = newToday
            )
        )
    }

    @Test
    fun `settings upgrade v3 to v4 and backups preserve dayStartHour with safe defaults`() {
        // Existing v3 user prefs (without dayStartHour key) -> upgraded cleanly to v4 with default 4 AM
        val v3Prefs = mutablePreferencesOf(
            SettingsDataStore.Keys.SETTINGS_VERSION to 3,
            SettingsDataStore.Keys.AVAILABLE_MONDAY to 450,
            SettingsDataStore.Keys.AVAILABLE_SATURDAY to 180,
            SettingsDataStore.Keys.HAS_COMPLETED_ONBOARDING to true
        )
        SettingsDataStore.applyUpgradeToPreferences(v3Prefs)
        val upgraded = SettingsDataStore.fromPreferences(v3Prefs)

        assertEquals(SettingsDataStore.CURRENT_SETTINGS_VERSION, v3Prefs[SettingsDataStore.Keys.SETTINGS_VERSION])
        assertEquals(TrueDayClock.DEFAULT_DAY_START_HOUR, upgraded.dayStartHour)
        assertEquals(450, upgraded.availableMinutesFor(DayOfWeek.MONDAY))
        assertEquals(180, upgraded.availableMinutesFor(DayOfWeek.SATURDAY))
        assertTrue(upgraded.hasCompletedOnboarding)

        // Backup round-trip preserves custom dayStartHour = 2 (2:00 AM)
        val customSettings = UserSettings(dayStartHour = 2)
        val encoded = BackupManager.encodeBackup(
            settings = customSettings,
            items = emptyList(),
            templates = emptyList(),
            json = json,
            exportedAtEpochMs = 1_780_000_000_000L
        )
        val decoded = BackupManager.parseAndValidateJson(encoded, json).getOrThrow()
        assertEquals(2, decoded.settings.dayStartHour)

        // Legacy backup without dayStartHour defaults cleanly to 4:00 AM
        val legacyJson = """{"schemaVersion": 2, "appIdentifier": "TrueDay", "settings": {}}"""
        val legacyDecoded = BackupManager.parseAndValidateJson(legacyJson, json).getOrThrow()
        assertEquals(TrueDayClock.DEFAULT_DAY_START_HOUR, legacyDecoded.settings.dayStartHour)
    }

    @Test
    fun `production code contains zero direct system clock calls outside TrueDayClock`() {
        val srcRoot = listOf(
            File("src/main/java/com/elisha/trueday/app"),
            File("app/src/main/java/com/elisha/trueday/app")
        ).firstOrNull { it.exists() && it.isDirectory }
        assertNotNull("Expected production Kotlin source directory to exist", srcRoot)

        val forbiddenPatterns = listOf(
            "LocalDate.now(",
            "LocalTime.now(",
            "LocalDateTime.now(",
            "Instant.now(",
            "ZonedDateTime.now(",
            "System.currentTimeMillis(",
            "ZoneId.systemDefault("
        )

        val violations = mutableListOf<String>()
        srcRoot!!.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.name != "TrueDayClock.kt" }
            .forEach { file ->
                val text = file.readText()
                forbiddenPatterns.forEach { pattern ->
                    if (text.contains(pattern)) {
                        violations.add("${file.name}: found forbidden direct clock call '$pattern'")
                    }
                }
            }

        assertTrue(
            "Direct clock calls must go through TrueDayClock. Violations:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }
}
