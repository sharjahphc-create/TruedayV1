package com.elisha.trueday.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.elisha.trueday.app.domain.model.AccessibilityDescriptions
import com.elisha.trueday.app.domain.model.DayLoadStatus
import com.elisha.trueday.app.domain.model.DaySummary
import com.elisha.trueday.app.ui.theme.TabularMonoMedium
import com.elisha.trueday.app.ui.theme.TabularMonoSmall
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Strict Monochrome 7-Day Future Horizon Strip + Calendar Date Jump.
 *
 * Accessibility features:
 * - Distinct monochrome shapes for status (hollow ring = balanced, bold pill bar = over capacity)
 *   so meaning is never conveyed by shade alone.
 * - Full spoken weekday/date/schedule descriptions for TalkBack.
 * - Minimum 48dp interactive touch targets and heightIn(min = 56.dp) scaling for large fonts.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
        verticalArrangement = Arrangement.spacedBy(6.dp)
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

            // Compact Calendar date-jump trigger (48dp minimum touch width)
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
                    .widthIn(min = 48.dp)
                    .heightIn(min = 56.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("horizon_date_picker_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarMonth,
                        contentDescription = "Jump to any date on calendar",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Subtle "Return to Today" bar whenever viewing a date other than today
        AnimatedVisibility(
            visible = selectedDate != todayDate,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            val selectedFormatted = remember(selectedDate) {
                selectedDate.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault()))
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (selectedDate.isAfter(todayDate)) {
                        "PLANNING AHEAD · ${selectedFormatted.uppercase(Locale.getDefault())}"
                    } else {
                        "PAST DAY · ${selectedFormatted.uppercase(Locale.getDefault())}"
                    },
                    style = TabularMonoSmall,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .padding(end = 8.dp)
                )

                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Button, onClick = onJumpToToday)
                        .testTag("return_to_today_pill"),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colorScheme.secondaryContainer,
                        border = BorderStroke(1.dp, colorScheme.secondary)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Undo,
                                contentDescription = null,
                                tint = colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(14.dp)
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
            "TDY"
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
        colorScheme.inverseOnSurface.copy(alpha = 0.9f)
    } else if (isToday) {
        colorScheme.onSurface
    } else {
        colorScheme.onSurfaceVariant
    }
    val borderColor = when {
        isSelected -> colorScheme.inverseSurface
        isToday -> colorScheme.onSurface
        else -> colorScheme.outline
    }

    val fullSpokenDescription = remember(summary.date, isToday, summary.loadStatus, summary.totalPlannedMinutes) {
        AccessibilityDescriptions.horizonDayDescription(
            date = summary.date,
            isToday = isToday,
            status = summary.loadStatus,
            totalPlannedMinutes = summary.totalPlannedMinutes
        )
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = BorderStroke(width = if (isSelected || isToday) 1.5.dp else 1.dp, color = borderColor),
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                role = Role.Tab
                selected = isSelected
                contentDescription = fullSpokenDescription
            }
            .testTag("horizon_day_pill_${summary.date}")
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
        ) {
            Text(
                text = weekdayLabel,
                style = TabularMonoSmall.copy(
                    fontSize = 9.5.sp,
                    letterSpacing = 0.2.sp,
                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium
                ),
                color = secondaryTextColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = summary.date.dayOfMonth.toString(),
                style = TabularMonoMedium.copy(
                    fontSize = 14.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                ),
                color = primaryTextColor,
                maxLines = 1,
                softWrap = false
            )

            // Distinct monochrome status shapes (never shade-only):
            // EMPTY = blank spacer, BALANCED = crisp hollow ring, OVERLOADED = bold solid pill bar
            when (summary.loadStatus) {
                DayLoadStatus.EMPTY -> {
                    Spacer(modifier = Modifier.height(6.dp))
                }
                DayLoadStatus.BALANCED -> {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .border(
                                width = 1.5.dp,
                                color = if (isSelected) {
                                    colorScheme.inverseOnSurface
                                } else {
                                    colorScheme.onSurfaceVariant
                                },
                                shape = CircleShape
                            )
                            .testTag("horizon_dot_balanced_${summary.date}")
                    )
                }
                DayLoadStatus.OVERLOADED -> {
                    Box(
                        modifier = Modifier
                            .width(14.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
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
