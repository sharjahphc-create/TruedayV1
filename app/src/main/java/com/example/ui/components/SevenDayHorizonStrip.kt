package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.DayLoadStatus
import com.example.domain.model.DaySummary
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.TabularMonoSmall
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Strict Monochrome 7-Day Future Horizon Strip + Calendar Date Jump.
 *
 * Placed directly beneath the TopAppBar and above the Realistic Day Bar.
 * - Shows 7 equal-width day pills (weekday label + tabular day-of-month + workload dot).
 * - Compact Calendar icon button at the end opens a Material 3 DatePickerDialog.
 * - Subtle "Return to Today" pill animates in whenever [selectedDate] != [todayDate].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SevenDayHorizonStrip(
    horizonSummaries: List<DaySummary>,
    selectedDate: LocalDate,
    todayDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
    onJumpToToday: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    var showDatePicker by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("seven_day_horizon_strip"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // 7 equal-width monochrome day pills
            horizonSummaries.forEach { summary ->
                val isSelected = summary.date == selectedDate
                val isToday = summary.date == todayDate

                HorizonDayPill(
                    summary = summary,
                    isSelected = isSelected,
                    isToday = isToday,
                    onClick = { onSelectDate(summary.date) },
                    modifier = Modifier.weight(1f)
                )
            }

            // Compact Calendar date-jump trigger
            Surface(
                onClick = { showDatePicker = true },
                shape = RoundedCornerShape(10.dp),
                color = if (selectedDate != todayDate && horizonSummaries.none { it.date == selectedDate }) {
                    colorScheme.inverseSurface
                } else {
                    colorScheme.surface
                },
                contentColor = if (selectedDate != todayDate && horizonSummaries.none { it.date == selectedDate }) {
                    colorScheme.inverseOnSurface
                } else {
                    colorScheme.onSurface
                },
                border = BorderStroke(1.dp, colorScheme.outline),
                modifier = Modifier
                    .size(width = 40.dp, height = 56.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("horizon_date_picker_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarMonth,
                        contentDescription = "Jump to any date",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Subtle "Return to Today" pill whenever viewing a date other than today
        AnimatedVisibility(
            visible = selectedDate != todayDate,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            val selectedFormatted = remember(selectedDate) {
                selectedDate.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault()))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (selectedDate.isAfter(todayDate)) {
                        "PLANNING AHEAD · ${selectedFormatted.uppercase(Locale.getDefault())}"
                    } else {
                        "PAST DAY · ${selectedFormatted.uppercase(Locale.getDefault())}"
                    },
                    style = TabularMonoSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, colorScheme.secondary),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onJumpToToday)
                        .testTag("return_to_today_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Undo,
                            contentDescription = "Return to Today",
                            tint = colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Return to Today",
                            style = TabularMonoSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = remember(selectedDate) {
            selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            colors = DatePickerDefaults.colors(
                containerColor = colorScheme.surface
            ),
            confirmButton = {
                TextButton(
                    onClick = {
                        val pickedMillis = datePickerState.selectedDateMillis
                        if (pickedMillis != null) {
                            val pickedDate = runCatching {
                                Instant.ofEpochMilli(pickedMillis)
                                    .atZone(ZoneOffset.UTC)
                                    .toLocalDate()
                            }.getOrNull()
                            if (pickedDate != null) {
                                onSelectDate(pickedDate)
                            }
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.testTag("date_picker_confirm_button")
                ) {
                    Text(
                        text = "Jump",
                        style = TabularMonoMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDatePicker = false },
                    modifier = Modifier.testTag("date_picker_cancel_button")
                ) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(
                state = datePickerState,
                colors = DatePickerDefaults.colors(
                    containerColor = colorScheme.surface,
                    titleContentColor = colorScheme.onSurfaceVariant,
                    headlineContentColor = colorScheme.onSurface,
                    weekdayContentColor = colorScheme.onSurfaceVariant,
                    dayContentColor = colorScheme.onSurface,
                    selectedDayContainerColor = colorScheme.inverseSurface,
                    selectedDayContentColor = colorScheme.inverseOnSurface,
                    todayDateBorderColor = colorScheme.secondary,
                    todayContentColor = colorScheme.onSurface
                )
            )
        }
    }
}

@Composable
private fun HorizonDayPill(
    summary: DaySummary,
    isSelected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val weekdayLabel = remember(summary.date, isToday) {
        if (isToday) {
            "TODAY"
        } else {
            summary.date.dayOfWeek
                .getDisplayName(TextStyle.SHORT, Locale.getDefault())
                .take(3)
                .uppercase(Locale.getDefault())
        }
    }

    val containerColor = if (isSelected) colorScheme.inverseSurface else colorScheme.surface
    val primaryTextColor = if (isSelected) colorScheme.inverseOnSurface else colorScheme.onSurface
    val secondaryTextColor = if (isSelected) {
        colorScheme.inverseOnSurface.copy(alpha = 0.78f)
    } else if (isToday) {
        colorScheme.secondary
    } else {
        colorScheme.onSurfaceVariant
    }
    val borderColor = when {
        isSelected -> colorScheme.inverseSurface
        isToday -> colorScheme.secondary
        else -> colorScheme.outline
    }

    val statusDescription = when (summary.loadStatus) {
        DayLoadStatus.EMPTY -> "no tasks planned"
        DayLoadStatus.BALANCED -> "balanced schedule"
        DayLoadStatus.OVERLOADED -> "overloaded schedule"
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = BorderStroke(width = if (isSelected) 1.5.dp else 1.dp, color = borderColor),
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Tab
                selected = isSelected
                contentDescription = "$weekdayLabel ${summary.date.dayOfMonth}, $statusDescription"
            }
            .testTag("horizon_day_pill_${summary.date}")
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = weekdayLabel,
                style = TabularMonoSmall.copy(
                    fontSize = if (isToday) 8.5.sp else 9.5.sp,
                    letterSpacing = if (isToday) 0.sp else 0.3.sp,
                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium
                ),
                color = secondaryTextColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip
            )

            Text(
                text = summary.date.dayOfMonth.toString(),
                style = TabularMonoMedium.copy(
                    fontSize = 14.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                ),
                color = primaryTextColor,
                maxLines = 1
            )

            // Monochrome workload indicator dot
            when (summary.loadStatus) {
                DayLoadStatus.EMPTY -> {
                    Spacer(modifier = Modifier.size(5.dp))
                }
                DayLoadStatus.BALANCED -> {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) {
                                    colorScheme.inverseOnSurface.copy(alpha = 0.65f)
                                } else {
                                    colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                }
                            )
                            .testTag("horizon_dot_balanced_${summary.date}")
                    )
                }
                DayLoadStatus.OVERLOADED -> {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) {
                                    colorScheme.inverseOnSurface
                                } else {
                                    colorScheme.onBackground
                                }
                            )
                            .testTag("horizon_dot_overloaded_${summary.date}")
                    )
                }
            }
        }
    }
}
