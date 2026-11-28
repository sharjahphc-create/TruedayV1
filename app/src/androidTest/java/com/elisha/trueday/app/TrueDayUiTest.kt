package com.elisha.trueday.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elisha.trueday.app.domain.model.CapacityCalculator
import com.elisha.trueday.app.domain.model.ItemType
import com.elisha.trueday.app.domain.model.PlannerItem
import com.elisha.trueday.app.domain.model.Priority
import com.elisha.trueday.app.domain.model.UserSettings
import com.elisha.trueday.app.domain.model.WeekdayCapacity
import com.elisha.trueday.app.domain.parser.ParsedQuickAdd
import com.elisha.trueday.app.ui.components.RealisticDayBar
import com.elisha.trueday.app.ui.screens.OnboardingScreen
import com.elisha.trueday.app.ui.screens.TodayScreen
import com.elisha.trueday.app.ui.theme.TrueDayTheme
import com.elisha.trueday.app.ui.viewmodel.TrueDayUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * Real Jetpack Compose UI tests (run on an Android phone or emulator via
 * `./gradlew :app:connectedDebugAndroidTest`) verifying the Today screen,
 * the Realistic Day Bar, and the 3-step Onboarding flow.
 */
@RunWith(AndroidJUnit4::class)
class TrueDayUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun todayScreen_displaysTasksAndSubmitsPlainTextQuickAddWithoutSurpriseChips() {
        val today = LocalDate.of(2026, 5, 11)
        val settings = UserSettings(weekdayCapacity = WeekdayCapacity.uniform(360))
        val existingTask = PlannerItem(
            id = "ui-task-1",
            title = "Write project summary",
            type = ItemType.TASK,
            dueDateIso = today.toString(),
            priority = Priority.HIGH,
            durationMinutes = 60,
            isPinnedTop3 = true
        )
        val uiState = TrueDayUiState(
            isSettingsLoaded = true,
            todayDate = today,
            selectedDate = today,
            settings = settings,
            capacity = CapacityCalculator.calculate(listOf(existingTask), settings, today),
            todayItems = listOf(existingTask),
            top3Items = listOf(existingTask)
        )

        var submitted: ParsedQuickAdd? = null
        var roughDayToggledTo: Boolean? = null

        composeRule.setContent {
            TrueDayTheme {
                TodayScreen(
                    uiState = uiState,
                    onSelectDate = {},
                    onJumpToToday = {},
                    onDecrementHours = {},
                    onIncrementHours = {},
                    onToggleRealityTax = {},
                    onToggleRoughDayMode = { roughDayToggledTo = it },
                    onBalanceMyDay = {},
                    onMoveAllUnfinishedToTomorrow = {},
                    onClearCompleted = {},
                    onSaveTemplate = {},
                    onApplyTemplate = {},
                    onQuickAdd = { submitted = it },
                    onOpenFullEditor = {},
                    onEditItem = {},
                    onToggleComplete = {},
                    onDeferToTomorrow = {},
                    onTogglePin = {},
                    onNotificationPermissionDenied = {}
                )
            }
        }

        // Existing pinned task and Top 3 header render visibly
        composeRule.onNodeWithText("TOP 3 PRIORITIES").assertIsDisplayed()
        composeRule.onNodeWithText("Write project summary").assertIsDisplayed()

        // Typing plain natural text keeps preview chips hidden and preserves exact title
        composeRule.onNodeWithTag("quick_add_input").performTextInput("Call mom at 5")
        composeRule.onNodeWithTag("quick_add_preview_chips").assertDoesNotExist()

        composeRule.onNodeWithTag("quick_add_submit_button").performClick()
        assertNotNull(submitted)
        assertEquals("Call mom at 5", submitted?.title)
        assertEquals(ItemType.TASK, submitted?.type)

        // Rough Day Mode switch invokes callback
        composeRule.onNodeWithTag("rough_day_toggle").performClick()
        assertEquals(true, roughDayToggledTo)
    }

    @Test
    fun realisticDayBar_rendersBalancedStateAndHidesOverCapacityCard() {
        val monday = LocalDate.of(2026, 5, 11)
        val settings = UserSettings(
            weekdayCapacity = WeekdayCapacity.uniform(360),
            realityTaxEnabled = true
        )
        val task = PlannerItem(
            id = "bar-1",
            title = "Focus block",
            dueDateIso = monday.toString(),
            durationMinutes = 180
        )
        val metrics = CapacityCalculator.calculate(listOf(task), settings, monday)

        var toggledTaxTo: Boolean? = null
        var incremented = false

        composeRule.setContent {
            TrueDayTheme {
                RealisticDayBar(
                    metrics = metrics,
                    dayLabel = "TODAY",
                    onDecrementHours = {},
                    onIncrementHours = { incremented = true },
                    onToggleRealityTax = { toggledTaxTo = it },
                    onBalanceMyDay = {}
                )
            }
        }

        composeRule.onNodeWithTag("realistic_day_bar_card").assertIsDisplayed()
        composeRule.onNodeWithTag("available_hours_readout").assertTextContains("6h 00m")
        composeRule.onNodeWithTag("capacity_percent_readout").assertTextContains("57%")
        composeRule.onNodeWithTag("overload_honesty_card").assertDoesNotExist()
        composeRule.onNodeWithTag("balance_my_day_button").assertDoesNotExist()

        composeRule.onNodeWithTag("reality_tax_toggle").performClick()
        assertEquals(false, toggledTaxTo)

        composeRule.onNodeWithTag("increase_available_hours_button").performClick()
        assertTrue(incremented)
    }

    @Test
    fun realisticDayBar_showsOverCapacityCardAndInvokesBalanceMyDay() {
        val monday = LocalDate.of(2026, 5, 11)
        val settings = UserSettings(
            weekdayCapacity = WeekdayCapacity.uniform(240), // 4h available
            realityTaxEnabled = true
        )
        val heavyTask = PlannerItem(
            id = "bar-heavy",
            title = "Deep work marathon",
            dueDateIso = monday.toString(),
            durationMinutes = 300 // 5h raw -> 5h 45m effective (143%)
        )
        val metrics = CapacityCalculator.calculate(listOf(heavyTask), settings, monday)

        var balanceClicked = false

        composeRule.setContent {
            TrueDayTheme {
                RealisticDayBar(
                    metrics = metrics,
                    dayLabel = "TODAY",
                    onDecrementHours = {},
                    onIncrementHours = {},
                    onToggleRealityTax = {},
                    onBalanceMyDay = { balanceClicked = true }
                )
            }
        }

        composeRule.onNodeWithTag("overload_honesty_card").assertIsDisplayed()
        composeRule.onNodeWithTag("balance_my_day_button").assertIsDisplayed().performClick()
        assertTrue(balanceClicked)
    }

    @Test
    fun onboardingScreen_stepsThroughHoursAndSampleSelectionCleanly() {
        val monday = LocalDate.of(2026, 5, 11)
        var finishedMinutes: Int? = null
        var finishedWithSamples: Boolean? = null

        composeRule.setContent {
            TrueDayTheme {
                OnboardingScreen(
                    todayDate = monday,
                    initialAvailableMinutes = 360,
                    isReplay = false,
                    onSkip = {},
                    onFinish = { mins, addSamples ->
                        finishedMinutes = mins
                        finishedWithSamples = addSamples
                    }
                )
            }
        }

        // Step 1: Calm tagline + Step indicator
        composeRule.onNodeWithText("A calmer way to plan a realistic day.").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_step_indicator").assertTextContains("STEP 1 OF 3")
        composeRule.onNodeWithTag("onboarding_next_button").performClick()

        // Step 2: Pick 4h preset, then bump +30m to 4h 30m (270m)
        composeRule.onNodeWithTag("onboarding_step_indicator").assertTextContains("STEP 2 OF 3")
        composeRule.onNodeWithTag("onboarding_hours_4").performClick()
        composeRule.onNodeWithTag("onboarding_inc_hours").performClick()
        composeRule.onNodeWithTag("onboarding_selected_hours_value").assertTextContains("4h 30m")
        composeRule.onNodeWithTag("onboarding_continue_button").performClick()

        // Step 3: Choose to include sample tasks
        composeRule.onNodeWithTag("onboarding_step_indicator").assertTextContains("STEP 3 OF 3")
        composeRule.onNodeWithTag("onboarding_add_samples_yes").performClick()

        assertEquals(270, finishedMinutes)
        assertEquals(true, finishedWithSamples)
    }

    @Test
    fun onboardingScreen_skipButtonExitsImmediately() {
        var skipped = false

        composeRule.setContent {
            TrueDayTheme {
                OnboardingScreen(
                    todayDate = LocalDate.of(2026, 5, 11),
                    initialAvailableMinutes = 360,
                    isReplay = false,
                    onSkip = { skipped = true },
                    onFinish = { _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("onboarding_skip_button").performClick()
        assertTrue(skipped)
    }
}
