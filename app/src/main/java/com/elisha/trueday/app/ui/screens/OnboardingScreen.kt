package com.elisha.trueday.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.elisha.trueday.app.R
import com.elisha.trueday.app.domain.model.AccessibilityDescriptions
import com.elisha.trueday.app.domain.model.CapacityCalculator
import com.elisha.trueday.app.ui.theme.TabularMonoLarge
import com.elisha.trueday.app.ui.theme.TabularMonoMedium
import com.elisha.trueday.app.ui.theme.TabularMonoSmall
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private data class DailyCapacityPreset(
    val hours: Int,
    val minutes: Int,
    val caption: String
)

private val OnboardingCapacityPresets = listOf(
    DailyCapacityPreset(hours = 3, minutes = 180, caption = "Light"),
    DailyCapacityPreset(hours = 4, minutes = 240, caption = "Focused"),
    DailyCapacityPreset(hours = 6, minutes = 360, caption = "Balanced"),
    DailyCapacityPreset(hours = 8, minutes = 480, caption = "Full Day")
)

@Composable
fun OnboardingScreen(
    todayDate: LocalDate,
    initialAvailableMinutes: Int,
    isReplay: Boolean = false,
    onSkip: () -> Unit,
    onFinish: (todayAvailableMinutes: Int?, addSampleTasks: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    var currentStep by rememberSaveable { mutableIntStateOf(1) }
    var selectedMinutes by rememberSaveable(initialAvailableMinutes) {
        mutableIntStateOf(
            initialAvailableMinutes.coerceIn(
                CapacityCalculator.MIN_AVAILABLE_MINUTES,
                CapacityCalculator.MAX_AVAILABLE_MINUTES
            )
        )
    }
    var userAdjustedHours by rememberSaveable { mutableStateOf(false) }

    val todayWeekdayName = remember(todayDate) {
        todayDate.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
    }
    val isWeekend = todayDate.dayOfWeek == DayOfWeek.SATURDAY || todayDate.dayOfWeek == DayOfWeek.SUNDAY

    BackHandler(enabled = currentStep > 1 || isReplay) {
        if (currentStep > 1) {
            currentStep -= 1
        } else if (isReplay) {
            onSkip()
        }
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("onboarding_screen"),
        color = colorScheme.background,
        contentColor = colorScheme.onBackground
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 480.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Bar: Brand + Step Indicator + Always-available Skip button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colorScheme.surface,
                            border = BorderStroke(1.dp, colorScheme.outline),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Schedule,
                                    contentDescription = null,
                                    tint = colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "TRUEDAY",
                                style = TabularMonoSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onSurface
                            )
                            Text(
                                text = "STEP $currentStep OF 3",
                                style = TabularMonoSmall,
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("onboarding_step_indicator")
                            )
                        }
                    }

                    TextButton(
                        onClick = onSkip,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("onboarding_skip_button")
                    ) {
                        Text(
                            text = if (isReplay) stringResource(R.string.onboarding_close) else stringResource(R.string.onboarding_skip),
                            style = TabularMonoSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Minimalist 3-segment monochrome progress strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    (1..3).forEach { stepIndex ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    if (stepIndex <= currentStep) colorScheme.primary
                                    else colorScheme.outline
                                )
                        )
                    }
                }

                // Step Content (scrollable so large font sizes never clip)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center
                ) {
                    when (currentStep) {
                        1 -> OnboardingStepWelcome()
                        2 -> OnboardingStepTodayHours(
                            todayWeekdayName = todayWeekdayName,
                            isWeekend = isWeekend,
                            selectedMinutes = selectedMinutes,
                            onSelectMinutes = { mins ->
                                selectedMinutes = mins.coerceIn(
                                    CapacityCalculator.MIN_AVAILABLE_MINUTES,
                                    CapacityCalculator.MAX_AVAILABLE_MINUTES
                                )
                                userAdjustedHours = true
                            }
                        )
                        else -> OnboardingStepSampleTasks()
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Bottom Navigation Actions
                when (currentStep) {
                    1 -> {
                        Button(
                            onClick = { currentStep = 2 },
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colorScheme.primary,
                                contentColor = colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("onboarding_next_button")
                        ) {
                            Text(
                                text = stringResource(R.string.onboarding_next_button),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    2 -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { currentStep = 1 },
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .heightIn(min = 52.dp)
                                    .testTag("onboarding_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Back")
                            }
                            Button(
                                onClick = { currentStep = 3 },
                                shape = MaterialTheme.shapes.medium,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colorScheme.primary,
                                    contentColor = colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .testTag("onboarding_continue_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.onboarding_continue_button),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    else -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val minutesToSave = if (userAdjustedHours || !isReplay) selectedMinutes else null

                            Button(
                                onClick = { onFinish(minutesToSave, true) },
                                shape = MaterialTheme.shapes.medium,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colorScheme.primary,
                                    contentColor = colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("onboarding_add_samples_yes")
                            ) {
                                Text(
                                    text = stringResource(R.string.onboarding_samples_yes),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center
                                )
                            }

                            OutlinedButton(
                                onClick = { onFinish(minutesToSave, false) },
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("onboarding_add_samples_no")
                            ) {
                                Text(
                                    text = stringResource(R.string.onboarding_samples_no),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center
                                )
                            }

                            TextButton(
                                onClick = { currentStep = 2 },
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .minimumInteractiveComponentSize()
                                    .testTag("onboarding_back_button")
                            ) {
                                Text(
                                    text = "Back to today's hours",
                                    style = TabularMonoSmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnboardingStepWelcome() {
    val colorScheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.onboarding_headline),
                style = MaterialTheme.typography.displayMedium,
                color = colorScheme.onBackground,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = stringResource(R.string.onboarding_philosophy),
                style = MaterialTheme.typography.bodyLarge,
                color = colorScheme.onSurfaceVariant
            )
        }

        // Compact monochrome preview of the Realistic Day Bar
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clearAndSetSemantics {
                    contentDescription =
                        "Sample Realistic Day Bar: 6 hours available, 3 hours 30 minutes planned, 58 percent used, 2 hours 30 minutes remaining."
                },
            shape = MaterialTheme.shapes.medium,
            color = colorScheme.surface,
            border = BorderStroke(1.dp, colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "REALISTIC DAY BAR",
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "58%",
                        style = TabularMonoSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(colorScheme.surfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.58f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(5.dp))
                            .background(colorScheme.primary)
                    )
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "3h 30m planned",
                        style = TabularMonoSmall,
                        color = colorScheme.onSurface
                    )
                    Text(
                        text = "6h available · 2h 30m open",
                        style = TabularMonoSmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Text(
            text = "100% offline and private on your device. No account, no cloud, and no tracking.",
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun OnboardingStepTodayHours(
    todayWeekdayName: String,
    isWeekend: Boolean,
    selectedMinutes: Int,
    onSelectMinutes: (Int) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.onboarding_hours_title),
                style = MaterialTheme.typography.headlineMedium,
                color = colorScheme.onBackground,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = "Tap a starting amount for $todayWeekdayName. ${if (isWeekend) "Weekends default to 3h" else "Weekdays default to 6h"}, and you can adjust any weekday anytime in Settings.",
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant
            )
        }

        // One-tap presets in a 2x2 grid so large 200% fonts never wrap mid-word
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OnboardingCapacityPresets.chunked(2).forEach { rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowPresets.forEach { preset ->
                        val isSelected = selectedMinutes == preset.minutes
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (isSelected) colorScheme.inverseSurface else colorScheme.surface,
                            contentColor = if (isSelected) colorScheme.inverseOnSurface else colorScheme.onSurface,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) colorScheme.inverseSurface else colorScheme.outline
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 64.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .selectable(
                                    selected = isSelected,
                                    role = Role.RadioButton,
                                    onClick = { onSelectMinutes(preset.minutes) }
                                )
                                .semantics(mergeDescendants = true) {
                                    contentDescription = "${preset.hours} hours, ${preset.caption}"
                                }
                                .testTag("onboarding_hours_${preset.hours}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 14.dp, horizontal = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "${preset.hours}h",
                                    style = TabularMonoLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) colorScheme.inverseOnSurface else colorScheme.onSurface
                                )
                                Text(
                                    text = preset.caption,
                                    style = TabularMonoSmall,
                                    color = if (isSelected) {
                                        colorScheme.inverseOnSurface.copy(alpha = 0.92f)
                                    } else {
                                        colorScheme.onSurfaceVariant
                                    },
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }

        // Fine 30-minute adjustment row
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = colorScheme.surface,
            border = BorderStroke(1.dp, colorScheme.outline)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Text(
                        text = "$todayWeekdayName capacity",
                        style = MaterialTheme.typography.titleSmall,
                        color = colorScheme.onSurface
                    )
                    Text(
                        text = "Adjust in 30-minute steps",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onSelectMinutes(selectedMinutes - CapacityCalculator.STEP_MINUTES) },
                        enabled = selectedMinutes > CapacityCalculator.MIN_AVAILABLE_MINUTES,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("onboarding_dec_hours")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Remove,
                            contentDescription = "Decrease $todayWeekdayName hours by 30 minutes"
                        )
                    }
                    Text(
                        text = CapacityCalculator.formatDurationCompact(selectedMinutes),
                        style = TabularMonoMedium,
                        modifier = Modifier
                            .semantics {
                                contentDescription = "$todayWeekdayName: ${AccessibilityDescriptions.formatSpokenDuration(selectedMinutes)}"
                            }
                            .testTag("onboarding_selected_hours_value")
                    )
                    IconButton(
                        onClick = { onSelectMinutes(selectedMinutes + CapacityCalculator.STEP_MINUTES) },
                        enabled = selectedMinutes < CapacityCalculator.MAX_AVAILABLE_MINUTES,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("onboarding_inc_hours")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "Increase $todayWeekdayName hours by 30 minutes"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingStepSampleTasks() {
    val colorScheme = MaterialTheme.colorScheme

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.onboarding_samples_title),
                style = MaterialTheme.typography.headlineMedium,
                color = colorScheme.onBackground,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = stringResource(R.string.onboarding_samples_body),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = colorScheme.surface,
            border = BorderStroke(1.dp, colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SamplePreviewRow(title = "Draft weekly priorities", detail = "1h · TOP 3")
                HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.5f))
                SamplePreviewRow(title = "Midday walk & lunch break", detail = "12:30 PM · 30m")
                HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.5f))
                SamplePreviewRow(title = "Reply to quick messages", detail = "15m")
            }
        }

        Text(
            text = "Every sample item is clearly marked SAMPLE, stays out of your templates and future stats, and can be cleared in one tap.",
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SamplePreviewRow(title: String, detail: String) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.CheckCircleOutline,
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurface
                )
                Text(
                    text = detail,
                    style = TabularMonoSmall,
                    color = colorScheme.onSurfaceVariant
                )
            }
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(colorScheme.surfaceVariant)
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                text = "SAMPLE",
                style = TabularMonoSmall,
                color = colorScheme.onSurfaceVariant
            )
        }
    }
}
