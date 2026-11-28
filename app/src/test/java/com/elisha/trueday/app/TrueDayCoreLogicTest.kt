package com.elisha.trueday.app

import com.elisha.trueday.app.data.local.toDomain
import com.elisha.trueday.app.data.local.toEntity
import com.elisha.trueday.app.domain.model.CapacityCalculator
import com.elisha.trueday.app.domain.model.ItemType
import com.elisha.trueday.app.domain.model.PlannerItem
import com.elisha.trueday.app.domain.model.Priority
import com.elisha.trueday.app.domain.model.RepeatRule
import com.elisha.trueday.app.domain.model.UserSettings
import com.elisha.trueday.app.domain.model.excludingSamples
import com.elisha.trueday.app.domain.parser.RapidLogParser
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
            settings = UserSettings(availableMinutes = 0, realityTaxEnabled = true),
            date = baseDate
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
            settings = UserSettings(availableMinutes = 360, realityTaxEnabled = true),
            date = baseDate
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
            settings = UserSettings(availableMinutes = 360, realityTaxEnabled = false, roughDayModeEnabled = true),
            date = baseDate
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
            settings = UserSettings(availableMinutes = 180, realityTaxEnabled = false),
            date = baseDate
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
        assertEquals(com.elisha.trueday.app.domain.model.DayLoadStatus.EMPTY, defaultWindow[0].loadStatus)
        assertEquals(com.elisha.trueday.app.domain.model.DayLoadStatus.BALANCED, defaultWindow[1].loadStatus)
        assertEquals(60, defaultWindow[1].totalPlannedMinutes)
        assertEquals(com.elisha.trueday.app.domain.model.DayLoadStatus.OVERLOADED, defaultWindow[2].loadStatus)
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
        assertEquals(com.elisha.trueday.app.domain.model.DayLoadStatus.BALANCED, jumpedWindow.first().loadStatus)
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

    @Test
    fun `inbox quick add defaults to unestimated 0m unless duration is specified`() {
        val unestimated = RapidLogParser.parse(
            rawInput = "Read design essay",
            defaultDate = null,
            today = baseDate
        )
        assertEquals("Read design essay", unestimated.title)
        assertNull(unestimated.dueDate)
        assertEquals(0, unestimated.durationMinutes)

        val quickWin = RapidLogParser.parse(
            rawInput = "Reply to Alex 10m",
            defaultDate = null,
            today = baseDate
        )
        assertEquals("Reply to Alex", quickWin.title)
        assertNull(quickWin.dueDate)
        assertEquals(10, quickWin.durationMinutes)
    }

    // --- Change C: Available Hours Per Weekday Tests ---

    @Test
    fun `each weekday returns its own default and custom available hours`() {
        val defaultCapacity = com.elisha.trueday.app.domain.model.WeekdayCapacity.default()
        val defaultSettings = UserSettings(weekdayCapacity = defaultCapacity)

        assertEquals(360, defaultSettings.availableMinutesFor(java.time.DayOfWeek.MONDAY))
        assertEquals(360, defaultSettings.availableMinutesFor(java.time.DayOfWeek.TUESDAY))
        assertEquals(360, defaultSettings.availableMinutesFor(java.time.DayOfWeek.WEDNESDAY))
        assertEquals(360, defaultSettings.availableMinutesFor(java.time.DayOfWeek.THURSDAY))
        assertEquals(360, defaultSettings.availableMinutesFor(java.time.DayOfWeek.FRIDAY))
        assertEquals(180, defaultSettings.availableMinutesFor(java.time.DayOfWeek.SATURDAY))
        assertEquals(180, defaultSettings.availableMinutesFor(java.time.DayOfWeek.SUNDAY))

        val custom = defaultCapacity
            .withDay(java.time.DayOfWeek.MONDAY, 450)
            .withDay(java.time.DayOfWeek.WEDNESDAY, 240)
            .withDay(java.time.DayOfWeek.SATURDAY, 120)
        val customSettings = UserSettings(weekdayCapacity = custom)

        assertEquals(450, customSettings.availableMinutesFor(java.time.DayOfWeek.MONDAY))
        assertEquals(360, customSettings.availableMinutesFor(java.time.DayOfWeek.TUESDAY))
        assertEquals(240, customSettings.availableMinutesFor(java.time.DayOfWeek.WEDNESDAY))
        assertEquals(120, customSettings.availableMinutesFor(java.time.DayOfWeek.SATURDAY))

        val copied = custom.copyMondayToAllWeekdays()
        assertEquals(450, copied.monday)
        assertEquals(450, copied.tuesday)
        assertEquals(450, copied.wednesday)
        assertEquals(450, copied.thursday)
        assertEquals(450, copied.friday)
        assertEquals(120, copied.saturday) // Weekend untouched
        assertEquals(180, copied.sunday)   // Weekend untouched
    }

    @Test
    fun `old single available_minutes preference upgrades cleanly to all seven weekdays`() {
        // Brand-new empty preferences -> 6h weekdays, 3h weekends
        val freshPrefs = androidx.datastore.preferences.core.emptyPreferences()
        val freshSettings = com.elisha.trueday.app.data.preferences.SettingsDataStore.fromPreferences(freshPrefs)
        assertEquals(360, freshSettings.availableMinutesFor(java.time.DayOfWeek.MONDAY))
        assertEquals(180, freshSettings.availableMinutesFor(java.time.DayOfWeek.SATURDAY))
        assertEquals(180, freshSettings.availableMinutesFor(java.time.DayOfWeek.SUNDAY))

        // Existing user upgrading from v1 single value (7h 30m = 450m) -> keeps 450m on all 7 days
        val legacyPrefs = androidx.datastore.preferences.core.mutablePreferencesOf(
            com.elisha.trueday.app.data.preferences.SettingsDataStore.Keys.AVAILABLE_MINUTES to 450
        )
        com.elisha.trueday.app.data.preferences.SettingsDataStore.applyUpgradeToPreferences(legacyPrefs)
        val upgraded = com.elisha.trueday.app.data.preferences.SettingsDataStore.fromPreferences(legacyPrefs)

        java.time.DayOfWeek.entries.forEach { day ->
            assertEquals("Expected 450m for $day", 450, upgraded.availableMinutesFor(day))
        }
        assertEquals(
            com.elisha.trueday.app.data.preferences.SettingsDataStore.CURRENT_SETTINGS_VERSION,
            legacyPrefs[com.elisha.trueday.app.data.preferences.SettingsDataStore.Keys.SETTINGS_VERSION]
        )
    }

    @Test
    fun `future day capacity and balance my day use that future weekday value`() {
        val friday = LocalDate.of(2026, 11, 27)   // Friday -> 6h (360m)
        val saturday = LocalDate.of(2026, 11, 28) // Saturday -> 3h (180m)

        val settings = UserSettings(
            weekdayCapacity = com.elisha.trueday.app.domain.model.WeekdayCapacity.default(),
            realityTaxEnabled = false
        )

        val fourHoursOfWork = listOf(
            PlannerItem(id = "1", title = "Project block", durationMinutes = 150, priority = Priority.HIGH, dueDateIso = saturday.toString()),
            PlannerItem(id = "2", title = "Errands", durationMinutes = 90, priority = Priority.LOW, dueDateIso = saturday.toString())
        )

        // Same 4h fits comfortably on Friday (6h), but exceeds Saturday (3h)
        val fridayMetrics = CapacityCalculator.calculate(fourHoursOfWork, settings, date = friday)
        assertEquals(360, fridayMetrics.availableMinutes)
        assertFalse(fridayMetrics.isOverloaded)

        val saturdayMetrics = CapacityCalculator.calculate(fourHoursOfWork, settings, date = saturday)
        assertEquals(180, saturdayMetrics.availableMinutes)
        assertTrue(saturdayMetrics.isOverloaded)

        // Balance My Day on Saturday suggests moving the lower-priority 90m task
        val saturdaySuggestions = CapacityCalculator.suggestItemsToDefer(fourHoursOfWork, settings, date = saturday)
        assertEquals(1, saturdaySuggestions.size)
        assertEquals("2", saturdaySuggestions.first().id)

        // 7-Day Horizon marks Saturday as over capacity using Saturday's 3h limit
        val horizon = CapacityCalculator.calculateHorizonSummaries(
            allItems = fourHoursOfWork,
            selectedDate = friday,
            todayDate = friday,
            settings = settings
        )
        assertEquals(com.elisha.trueday.app.domain.model.DayLoadStatus.EMPTY, horizon[0].loadStatus)
        assertEquals(com.elisha.trueday.app.domain.model.DayLoadStatus.OVERLOADED, horizon[1].loadStatus)
    }

    @Test
    fun `rough day mode overrides any weekday capacity to 2 hours`() {
        val monday = LocalDate.of(2026, 11, 30)   // Monday -> 8h
        val saturday = LocalDate.of(2026, 11, 28) // Saturday -> 3h
        val settings = UserSettings(
            weekdayCapacity = com.elisha.trueday.app.domain.model.WeekdayCapacity.default().withDay(java.time.DayOfWeek.MONDAY, 480),
            realityTaxEnabled = false,
            roughDayModeEnabled = true
        )
        val pinned = listOf(
            PlannerItem(id = "p1", title = "Core anchor", durationMinutes = 90, isPinnedTop3 = true)
        )

        val monMetrics = CapacityCalculator.calculate(pinned, settings, date = monday)
        val satMetrics = CapacityCalculator.calculate(pinned, settings, date = saturday)
        assertEquals(120, monMetrics.availableMinutes)
        assertEquals(120, satMetrics.availableMinutes)
    }

    @Test
    fun `backup manager imports both old v1 single-value backups and new v2 weekday backups with missing fields`() {
        val json = kotlinx.serialization.json.Json {
            prettyPrint = true
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        // 1. Old v1 backup with single availableMinutes and missing newer fields
        val legacyV1Json = """
            {
              "schemaVersion": 1,
              "appIdentifier": "TrueDay",
              "settings": {
                "availableMinutes": 420,
                "realityTaxEnabled": false
              },
              "items": [
                {
                  "id": "task-1",
                  "title": "Legacy task"
                }
              ]
            }
        """.trimIndent()

        val legacyResult = com.elisha.trueday.app.data.backup.BackupManager.parseAndValidateJson(legacyV1Json, json)
        assertTrue(legacyResult.isSuccess)
        val legacyPayload = legacyResult.getOrThrow()
        java.time.DayOfWeek.entries.forEach { day ->
            assertEquals(420, legacyPayload.settings.availableMinutesFor(day))
        }
        assertFalse(legacyPayload.settings.realityTaxEnabled)
        assertEquals(1, legacyPayload.items.size)

        // 2. New v2 backup round-trip with distinct weekday values
        val customCapacity = com.elisha.trueday.app.domain.model.WeekdayCapacity(
            monday = 480,
            tuesday = 420,
            wednesday = 360,
            thursday = 300,
            friday = 240,
            saturday = 180,
            sunday = 120
        )
        val encodedV2 = com.elisha.trueday.app.data.backup.BackupManager.encodeBackup(
            settings = UserSettings(weekdayCapacity = customCapacity),
            items = emptyList(),
            templates = emptyList(),
            json = json
        )
        val v2Result = com.elisha.trueday.app.data.backup.BackupManager.parseAndValidateJson(encodedV2, json)
        assertTrue(v2Result.isSuccess)
        val v2Settings = v2Result.getOrThrow().settings
        assertEquals(480, v2Settings.availableMinutesFor(java.time.DayOfWeek.MONDAY))
        assertEquals(420, v2Settings.availableMinutesFor(java.time.DayOfWeek.TUESDAY))
        assertEquals(360, v2Settings.availableMinutesFor(java.time.DayOfWeek.WEDNESDAY))
        assertEquals(300, v2Settings.availableMinutesFor(java.time.DayOfWeek.THURSDAY))
        assertEquals(240, v2Settings.availableMinutesFor(java.time.DayOfWeek.FRIDAY))
        assertEquals(180, v2Settings.availableMinutesFor(java.time.DayOfWeek.SATURDAY))
        assertEquals(120, v2Settings.availableMinutesFor(java.time.DayOfWeek.SUNDAY))

        // 3. Partial v2 backup with missing weekday fields still imports using defaults
        val partialV2Json = """
            {
              "schemaVersion": 2,
              "appIdentifier": "TrueDay",
              "settings": {
                "weekdayCapacity": {
                  "monday": 510
                }
              }
            }
        """.trimIndent()
        val partialResult = com.elisha.trueday.app.data.backup.BackupManager.parseAndValidateJson(partialV2Json, json)
        assertTrue(partialResult.isSuccess)
        val partialSettings = partialResult.getOrThrow().settings
        assertEquals(510, partialSettings.availableMinutesFor(java.time.DayOfWeek.MONDAY))
        assertEquals(360, partialSettings.availableMinutesFor(java.time.DayOfWeek.TUESDAY))
        assertEquals(180, partialSettings.availableMinutesFor(java.time.DayOfWeek.SATURDAY))
    }

    // --- Change D: Quick-Add, Plain Text First Tests ---

    @Test
    fun `plain text quick add creates clean task with no preview chips triggered`() {
        val parsed = RapidLogParser.parse(
            rawInput = "Buy groceries for dinner",
            defaultDate = baseDate,
            today = baseDate
        )
        assertEquals("Buy groceries for dinner", parsed.title)
        assertEquals(ItemType.TASK, parsed.type)
        assertEquals(baseDate, parsed.dueDate)
        assertNull(parsed.scheduledTime)
        assertEquals(30, parsed.durationMinutes)
        assertEquals(Priority.MEDIUM, parsed.priority)
        assertFalse(parsed.hasRecognizedShortcut)
        assertFalse(parsed.usedSymbolShortcut)
    }

    @Test
    fun `all existing symbols and shortcuts continue working as optional extras`() {
        val taskPrefix = RapidLogParser.parse("[] Write proposal 1.5h !high #top", baseDate, baseDate)
        assertEquals("Write proposal", taskPrefix.title)
        assertEquals(ItemType.TASK, taskPrefix.type)
        assertEquals(90, taskPrefix.durationMinutes)
        assertEquals(Priority.HIGH, taskPrefix.priority)
        assertTrue(taskPrefix.isPinnedTop3)
        assertTrue(taskPrefix.hasRecognizedShortcut)
        assertTrue(taskPrefix.usedSymbolShortcut)

        val event24h = RapidLogParser.parse("@ Dentist appointment 14:30 45m", baseDate, baseDate)
        assertEquals("Dentist appointment", event24h.title)
        assertEquals(ItemType.EVENT, event24h.type)
        assertEquals(LocalTime.of(14, 30), event24h.scheduledTime)
        assertEquals(45, event24h.durationMinutes)
        assertTrue(event24h.hasRecognizedShortcut)
        assertTrue(event24h.usedSymbolShortcut)

        val noteItem = RapidLogParser.parse("- Bring umbrella", baseDate, baseDate)
        assertEquals("Bring umbrella", noteItem.title)
        assertEquals(ItemType.NOTE, noteItem.type)
        assertEquals(0, noteItem.durationMinutes)
        assertTrue(noteItem.hasRecognizedShortcut)
        assertTrue(noteItem.usedSymbolShortcut)

        val repeatItem = RapidLogParser.parse("Water plants 15m #daily", baseDate, baseDate)
        assertEquals("Water plants", repeatItem.title)
        assertEquals(15, repeatItem.durationMinutes)
        assertEquals(RepeatRule.DAILY, repeatItem.repeatRule)
        assertTrue(repeatItem.hasRecognizedShortcut)
        assertTrue(repeatItem.usedSymbolShortcut)

        val inboxTag = RapidLogParser.parse("Read book #inbox", baseDate, baseDate)
        assertEquals("Read book", inboxTag.title)
        assertNull(inboxTag.dueDate)
        assertTrue(inboxTag.hasRecognizedShortcut)
        assertTrue(inboxTag.usedSymbolShortcut)
    }

    @Test
    fun `tricky titles with exclamation marks at-words handles and numbers are never mangled`() {
        val trickyTitles = listOf(
            "Call mom at 5",
            "Wow!",
            "Wow !",
            "Buy milk at the store",
            "Check inbox",
            "Email @alice about slides",
            "@alice follow up",
            "Read John 3:16",
            "Pick up 3 apples and 2 pears",
            "O Canada rehearsal",
            "Wait for package",
            "Tomorrow"
        )

        trickyTitles.forEach { title ->
            val parsed = RapidLogParser.parse(
                rawInput = title,
                defaultDate = baseDate,
                today = baseDate
            )
            assertEquals("Title mangled for input \"$title\"", title, parsed.title)
            assertEquals("Unexpected type for input \"$title\"", ItemType.TASK, parsed.type)
            assertEquals("Unexpected date for input \"$title\"", baseDate, parsed.dueDate)
            assertNull("Unexpected time for input \"$title\"", parsed.scheduledTime)
            assertEquals("Unexpected priority for input \"$title\"", Priority.MEDIUM, parsed.priority)
            assertFalse("Unexpected shortcut flag for input \"$title\"", parsed.hasRecognizedShortcut)
        }
    }

    @Test
    fun `quick add hint hides permanently after dismissal or three symbol uses`() {
        val fresh = UserSettings(symbolShortcutUseCount = 0, quickAddHintDismissed = false)
        assertTrue(fresh.showQuickAddHint)

        val twoUses = UserSettings(symbolShortcutUseCount = 2, quickAddHintDismissed = false)
        assertTrue(twoUses.showQuickAddHint)

        val threeUses = UserSettings(symbolShortcutUseCount = 3, quickAddHintDismissed = false)
        assertFalse(threeUses.showQuickAddHint)

        val dismissedEarly = UserSettings(symbolShortcutUseCount = 0, quickAddHintDismissed = true)
        assertFalse(dismissedEarly.showQuickAddHint)

        // Verify DataStore mapping reads both keys safely
        val prefsAtThree = androidx.datastore.preferences.core.preferencesOf(
            com.elisha.trueday.app.data.preferences.SettingsDataStore.Keys.SYMBOL_SHORTCUT_USE_COUNT to 3
        )
        assertFalse(com.elisha.trueday.app.data.preferences.SettingsDataStore.fromPreferences(prefsAtThree).showQuickAddHint)

        val prefsDismissed = androidx.datastore.preferences.core.preferencesOf(
            com.elisha.trueday.app.data.preferences.SettingsDataStore.Keys.QUICK_ADD_HINT_DISMISSED to true
        )
        assertFalse(com.elisha.trueday.app.data.preferences.SettingsDataStore.fromPreferences(prefsDismissed).showQuickAddHint)
    }

    // --- Change E: First-Launch Onboarding & Sample Tasks Tests ---

    @Test
    fun `onboarding shows once on fresh install and remembers completion or skip`() {
        // Brand-new empty preferences after initial upgrade -> hasCompletedOnboarding stays false
        val freshPrefs = androidx.datastore.preferences.core.mutablePreferencesOf()
        com.elisha.trueday.app.data.preferences.SettingsDataStore.applyUpgradeToPreferences(freshPrefs)
        val freshSettings = com.elisha.trueday.app.data.preferences.SettingsDataStore.fromPreferences(freshPrefs)
        assertFalse(freshSettings.hasCompletedOnboarding)

        assertTrue(
            com.elisha.trueday.app.domain.model.OnboardingPolicy.shouldShowOnboarding(
                hasCompletedOnboarding = freshSettings.hasCompletedOnboarding,
                existingItemCount = 0,
                existingTemplateCount = 0,
                isReplayRequested = false
            )
        )

        // Once skipped or finished -> never shown again automatically
        assertFalse(
            com.elisha.trueday.app.domain.model.OnboardingPolicy.shouldShowOnboarding(
                hasCompletedOnboarding = true,
                existingItemCount = 0,
                existingTemplateCount = 0,
                isReplayRequested = false
            )
        )
    }

    @Test
    fun `existing users upgrading from v1 or v2 or with saved data never see onboarding`() {
        // 1. Existing user upgrading from v1 single available_minutes preference
        val v1Prefs = androidx.datastore.preferences.core.mutablePreferencesOf(
            com.elisha.trueday.app.data.preferences.SettingsDataStore.Keys.AVAILABLE_MINUTES to 420
        )
        com.elisha.trueday.app.data.preferences.SettingsDataStore.applyUpgradeToPreferences(v1Prefs)
        val upgradedV1 = com.elisha.trueday.app.data.preferences.SettingsDataStore.fromPreferences(v1Prefs)
        assertTrue(upgradedV1.hasCompletedOnboarding)
        assertEquals(420, upgradedV1.availableMinutesFor(java.time.DayOfWeek.WEDNESDAY))

        // 2. Existing user upgrading from v2 (Change C/D) with weekday keys already stored
        val v2Prefs = androidx.datastore.preferences.core.mutablePreferencesOf(
            com.elisha.trueday.app.data.preferences.SettingsDataStore.Keys.SETTINGS_VERSION to 2,
            com.elisha.trueday.app.data.preferences.SettingsDataStore.Keys.AVAILABLE_MONDAY to 360,
            com.elisha.trueday.app.data.preferences.SettingsDataStore.Keys.AVAILABLE_SATURDAY to 180
        )
        com.elisha.trueday.app.data.preferences.SettingsDataStore.applyUpgradeToPreferences(v2Prefs)
        val upgradedV2 = com.elisha.trueday.app.data.preferences.SettingsDataStore.fromPreferences(v2Prefs)
        assertTrue(upgradedV2.hasCompletedOnboarding)
        assertEquals(360, upgradedV2.availableMinutesFor(java.time.DayOfWeek.MONDAY))
        assertEquals(180, upgradedV2.availableMinutesFor(java.time.DayOfWeek.SATURDAY))

        // 3. Existing user with items or templates in Room never sees onboarding even if flag was false
        assertFalse(
            com.elisha.trueday.app.domain.model.OnboardingPolicy.shouldShowOnboarding(
                hasCompletedOnboarding = false,
                existingItemCount = 3,
                existingTemplateCount = 0,
                isReplayRequested = false
            )
        )
        assertFalse(
            com.elisha.trueday.app.domain.model.OnboardingPolicy.shouldShowOnboarding(
                hasCompletedOnboarding = false,
                existingItemCount = 0,
                existingTemplateCount = 1,
                isReplayRequested = false
            )
        )
    }

    @Test
    fun `onboarding can always be replayed from settings`() {
        assertTrue(
            com.elisha.trueday.app.domain.model.OnboardingPolicy.shouldShowOnboarding(
                hasCompletedOnboarding = true,
                existingItemCount = 25,
                existingTemplateCount = 4,
                isReplayRequested = true
            )
        )
    }

    @Test
    fun `sample tasks are clearly marked excluded from stats and templates and migrate cleanly`() {
        val samples = com.elisha.trueday.app.domain.model.SampleTasksFactory.createSampleItems(baseDate)
        assertEquals(3, samples.size)
        assertTrue(samples.all { it.isSample })
        assertTrue(samples.all { it.dueDateIso == baseDate.toString() })

        // Deterministic IDs prevent duplicates if onboarding is replayed
        val samplesAgain = com.elisha.trueday.app.domain.model.SampleTasksFactory.createSampleItems(baseDate)
        assertEquals(samples.map { it.id }, samplesAgain.map { it.id })

        // excludingSamples removes all sample tasks while keeping real user tasks untouched
        val realTask = PlannerItem(id = "real-1", title = "Real work", durationMinutes = 45, dueDateIso = baseDate.toString())
        val mixed = samples + realTask
        val nonSamples = mixed.excludingSamples()
        assertEquals(1, nonSamples.size)
        assertEquals("real-1", nonSamples.first().id)

        // Room entity round-trip preserves isSample flag
        val entity = samples.first().toEntity()
        assertTrue(entity.isSample)
        assertTrue(entity.toDomain().isSample)

        // Room non-destructive migration 1 -> 2 metadata and SQL check
        val migration = com.elisha.trueday.app.data.local.TrueDayDatabase.MIGRATION_1_2
        assertEquals(1, migration.startVersion)
        assertEquals(2, migration.endVersion)
        assertTrue(com.elisha.trueday.app.data.local.TrueDayDatabase.MIGRATION_1_2_SQL.contains("ALTER TABLE planner_items ADD COLUMN isSample"))
        assertTrue(com.elisha.trueday.app.data.local.TrueDayDatabase.MIGRATION_1_2_SQL.contains("DEFAULT 0"))
    }

    // --- Change F: Accessibility Pass Tests ---

    @Test
    fun `spoken duration formats singular and plural hours and minutes naturally`() {
        val acc = com.elisha.trueday.app.domain.model.AccessibilityDescriptions
        assertEquals("0 minutes", acc.formatSpokenDuration(0))
        assertEquals("1 minute", acc.formatSpokenDuration(1))
        assertEquals("45 minutes", acc.formatSpokenDuration(45))
        assertEquals("1 hour", acc.formatSpokenDuration(60))
        assertEquals("2 hours", acc.formatSpokenDuration(120))
        assertEquals("1 hour 30 minutes", acc.formatSpokenDuration(90))
        assertEquals("3 hours 1 minute", acc.formatSpokenDuration(181))
    }

    @Test
    fun `realistic day bar spoken summary reads naturally for balanced over-capacity and rough day states`() {
        val acc = com.elisha.trueday.app.domain.model.AccessibilityDescriptions
        val settings = UserSettings(availableMinutes = 300, realityTaxEnabled = false) // 5h available

        // Balanced day: 5h available, 4h planned
        val balancedMetrics = CapacityCalculator.calculate(
            todayItems = listOf(
                PlannerItem(id = "1", title = "Work", durationMinutes = 240, dueDateIso = baseDate.toString())
            ),
            settings = settings,
            date = baseDate
        )
        val balancedSummary = acc.realisticDayBarSummary(balancedMetrics, dayLabel = "TODAY")
        assertTrue(balancedSummary.contains("5 hours available"))
        assertTrue(balancedSummary.contains("4 hours planned"))
        assertTrue(balancedSummary.contains("80 percent used"))
        assertTrue(balancedSummary.contains("1 hour remaining"))

        // Over-capacity day with Reality Tax enabled
        val overMetrics = CapacityCalculator.calculate(
            todayItems = listOf(
                PlannerItem(id = "1", title = "Deep work", durationMinutes = 360, dueDateIso = baseDate.toString())
            ),
            settings = settings.copy(realityTaxEnabled = true),
            date = baseDate
        )
        val overSummary = acc.realisticDayBarSummary(overMetrics, dayLabel = "MONDAY")
        assertTrue(overSummary.contains("Monday"))
        assertTrue(overSummary.contains("15 percent transition buffer"))
        assertTrue(overSummary.contains("over capacity"))

        // Rough Day Mode active
        val roughMetrics = CapacityCalculator.calculate(
            todayItems = listOf(
                PlannerItem(id = "1", title = "Anchor", durationMinutes = 60, isPinnedTop3 = true, dueDateIso = baseDate.toString())
            ),
            settings = settings.copy(roughDayModeEnabled = true),
            date = baseDate
        )
        val roughSummary = acc.realisticDayBarSummary(roughMetrics, dayLabel = "TODAY")
        assertTrue(roughSummary.contains("Rough Day Mode is on"))
        assertTrue(roughSummary.contains("2 hours"))
    }

    @Test
    fun `horizon day and item metadata spoken descriptions avoid raw symbols and banned judging words`() {
        val acc = com.elisha.trueday.app.domain.model.AccessibilityDescriptions
        val saturday = baseDate.plusDays(1)

        val todayDesc = acc.horizonDayDescription(baseDate, isToday = true, status = com.elisha.trueday.app.domain.model.DayLoadStatus.BALANCED, totalPlannedMinutes = 180)
        assertTrue(todayDesc.startsWith("Today,"))
        assertTrue(todayDesc.contains("3 hours planned"))

        val overDesc = acc.horizonDayDescription(saturday, isToday = false, status = com.elisha.trueday.app.domain.model.DayLoadStatus.OVERLOADED, totalPlannedMinutes = 240)
        assertTrue(overDesc.contains("Over capacity"))
        assertTrue(overDesc.contains("4 hours planned"))

        val richItem = PlannerItem(
            id = "rich",
            title = "Prepare report",
            durationMinutes = 90,
            priority = Priority.HIGH,
            dueDateIso = baseDate.minusDays(1).toString(),
            scheduledTimeIso = "14:30",
            repeatRule = RepeatRule.WEEKLY,
            deferredCount = 2,
            isSample = true,
            subtasks = listOf(
                com.elisha.trueday.app.domain.model.SubtaskItem(id = "s1", title = "Outline", isCompleted = true),
                com.elisha.trueday.app.domain.model.SubtaskItem(id = "s2", title = "Draft", isCompleted = false)
            )
        )
        val itemSummary = acc.itemMetadataSummary(richItem, todayDate = baseDate)
        assertTrue(itemSummary.contains("Sample item"))
        assertTrue(itemSummary.contains("1 hour 30 minutes"))
        assertTrue(itemSummary.contains("High priority"))
        assertTrue(itemSummary.contains("Carried over from earlier"))
        assertTrue(itemSummary.contains("1 of 2 steps completed"))
        assertTrue(itemSummary.contains("Repeats weekly"))
        assertTrue(itemSummary.contains("Moved to tomorrow 2 times"))
        assertFalse(itemSummary.contains("↻"))

        assertEquals("2 of 3 priorities pinned", acc.topThreeHeaderDescription(2))

        // Verify warm, non-judging tone: zero banned words in any spoken accessibility string
        val bannedWords = listOf("failed", "overloaded", "behind", "lazy")
        val allSpokenOutputs = listOf(
            todayDesc,
            overDesc,
            itemSummary,
            acc.realisticDayBarSummary(
                CapacityCalculator.calculate(
                    todayItems = listOf(richItem),
                    settings = UserSettings(availableMinutes = 60, realityTaxEnabled = true),
                    date = baseDate
                ),
                dayLabel = "TODAY"
            )
        )
        allSpokenOutputs.forEach { text ->
            val lower = text.lowercase()
            bannedWords.forEach { banned ->
                assertFalse("Banned word '$banned' found in spoken output: $text", lower.contains(banned))
            }
        }
    }

    @Test
    fun `monochrome light and dark text palettes meet WCAG AA 4_5 to 1 contrast ratio`() {
        fun channelLinear(c: Float): Double {
            val d = c.toDouble()
            return if (d <= 0.03928) d / 12.92 else Math.pow((d + 0.055) / 1.055, 2.4)
        }

        fun relativeLuminance(color: androidx.compose.ui.graphics.Color): Double {
            return 0.2126 * channelLinear(color.red) +
                0.7152 * channelLinear(color.green) +
                0.0722 * channelLinear(color.blue)
        }

        fun contrastRatio(fg: androidx.compose.ui.graphics.Color, bg: androidx.compose.ui.graphics.Color): Double {
            val l1 = relativeLuminance(fg)
            val l2 = relativeLuminance(bg)
            val lighter = maxOf(l1, l2)
            val darker = minOf(l1, l2)
            return (lighter + 0.05) / (darker + 0.05)
        }

        val pairs = listOf(
            "Light primary on background" to (com.elisha.trueday.app.ui.theme.LightTextPrimary to com.elisha.trueday.app.ui.theme.LightBackground),
            "Light secondary on surface" to (com.elisha.trueday.app.ui.theme.LightTextSecondary to com.elisha.trueday.app.ui.theme.LightSurface),
            "Light secondary on surfaceVariant" to (com.elisha.trueday.app.ui.theme.LightTextSecondary to com.elisha.trueday.app.ui.theme.LightSurfaceVariant),
            "Light muted on surfaceVariant" to (com.elisha.trueday.app.ui.theme.LightTextMuted to com.elisha.trueday.app.ui.theme.LightSurfaceVariant),
            "Dark primary on background" to (com.elisha.trueday.app.ui.theme.DarkTextPrimary to com.elisha.trueday.app.ui.theme.DarkBackground),
            "Dark secondary on surface" to (com.elisha.trueday.app.ui.theme.DarkTextSecondary to com.elisha.trueday.app.ui.theme.DarkSurface),
            "Dark secondary on surfaceVariant" to (com.elisha.trueday.app.ui.theme.DarkTextSecondary to com.elisha.trueday.app.ui.theme.DarkSurfaceVariant),
            "Dark muted on surfaceVariant" to (com.elisha.trueday.app.ui.theme.DarkTextMuted to com.elisha.trueday.app.ui.theme.DarkSurfaceVariant),
            "Light inverse text" to (com.elisha.trueday.app.ui.theme.TrueWhite to com.elisha.trueday.app.ui.theme.TrueBlack),
            "Dark inverse text" to (com.elisha.trueday.app.ui.theme.TrueBlack to com.elisha.trueday.app.ui.theme.TrueWhite)
        )

        pairs.forEach { (label, pair) ->
            val ratio = contrastRatio(pair.first, pair.second)
            assertTrue("$label contrast ratio was $ratio (expected >= 4.5)", ratio >= 4.5)
        }
    }

    @Test
    fun `compose UI files have no undersized IconButtons and every Icon declares contentDescription`() {
        val candidateDirs = listOf(
            java.io.File("src/main/java/com/elisha/trueday/app/ui"),
            java.io.File("app/src/main/java/com/elisha/trueday/app/ui")
        )
        val uiDir = candidateDirs.firstOrNull { it.exists() && it.isDirectory }
        assertTrue("Expected Compose UI source directory to exist", uiDir != null)

        val ktFiles = uiDir!!.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("Expected Compose UI source files", ktFiles.isNotEmpty())

        val undersizedIconButtonRegex = Regex("""IconButton\s*\([^)]*\.size\(\s*(3[0-9]|4[0-7])\.dp\s*\)""", setOf(RegexOption.DOT_MATCHES_ALL))
        val iconCallRegex = Regex("""\bIcon\s*\(""")

        ktFiles.forEach { file ->
            val content = file.readText()
            assertFalse(
                "Undersized IconButton (< 48dp) found in ${file.name}",
                undersizedIconButtonRegex.containsMatchIn(content)
            )
            // Verify every Icon(...) call explicitly sets contentDescription =
            iconCallRegex.findAll(content).forEach { match ->
                val startIdx = match.range.first
                var depth = 0
                var endIdx = startIdx
                var seenOpen = false
                for (i in startIdx until content.length) {
                    val ch = content[i]
                    if (ch == '(') {
                        depth++
                        seenOpen = true
                    } else if (ch == ')') {
                        depth--
                        if (seenOpen && depth == 0) {
                            endIdx = i + 1
                            break
                        }
                    }
                }
                val callText = content.substring(startIdx, endIdx.coerceAtLeast(startIdx))
                assertTrue(
                    "Icon(...) call without explicit contentDescription in ${file.name}: ${callText.take(100)}",
                    callText.contains("contentDescription =")
                )
            }
        }
    }
}
