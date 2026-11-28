package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.CapacityCalculator
import com.example.domain.model.DayCapacityMetrics
import com.example.ui.theme.TabularMonoLarge
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.TabularMonoSmall

@Composable
fun RealisticDayBar(
    metrics: DayCapacityMetrics,
    onDecrementHours: () -> Unit,
    onIncrementHours: () -> Unit,
    onToggleRealityTax: (Boolean) -> Unit,
    onBalanceMyDay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val animatedRaw by animateFloatAsState(
        targetValue = metrics.rawFillFraction.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = 380f, dampingRatio = 0.85f),
        label = "raw_capacity_fill"
    )
    val animatedEffective by animateFloatAsState(
        targetValue = metrics.effectiveFillFraction.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = 380f, dampingRatio = 0.85f),
        label = "effective_capacity_fill"
    )

    val borderStroke = if (metrics.isOverloaded) {
        BorderStroke(1.5.dp, colorScheme.onBackground)
    } else {
        BorderStroke(1.dp, colorScheme.outline)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("realistic_day_bar_card"),
        shape = MaterialTheme.shapes.medium,
        color = colorScheme.surface,
        border = borderStroke
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Row: Available hours stepper + Percentage readout
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (metrics.roughDayModeEnabled) {
                            "ROUGH DAY CAP"
                        } else {
                            "AVAILABLE TODAY"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (!metrics.roughDayModeEnabled) {
                            IconButton(
                                onClick = onDecrementHours,
                                enabled = metrics.availableMinutes > CapacityCalculator.MIN_AVAILABLE_MINUTES,
                                modifier = Modifier
                                    .size(36.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("decrease_available_hours_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Remove,
                                    contentDescription = "Decrease available hours by 30 minutes",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Text(
                            text = CapacityCalculator.formatDuration(metrics.availableMinutes),
                            style = TabularMonoLarge,
                            color = colorScheme.onSurface,
                            modifier = Modifier.testTag("available_hours_readout")
                        )

                        if (!metrics.roughDayModeEnabled) {
                            IconButton(
                                onClick = onIncrementHours,
                                enabled = metrics.availableMinutes < CapacityCalculator.MAX_AVAILABLE_MINUTES,
                                modifier = Modifier
                                    .size(36.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("increase_available_hours_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = "Increase available hours by 30 minutes",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Right-aligned tabular capacity badge
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${metrics.percentUsed}%",
                        style = TabularMonoLarge,
                        color = if (metrics.isOverloaded) colorScheme.onSurface else colorScheme.secondary,
                        modifier = Modifier.testTag("capacity_percent_readout")
                    )
                    Text(
                        text = if (metrics.isOverloaded) {
                            "+${CapacityCalculator.formatDurationCompact(metrics.overflowMinutes)} OVER"
                        } else {
                            "${CapacityCalculator.formatDurationCompact(metrics.remainingFreeMinutes)} LEFT"
                        },
                        style = TabularMonoSmall,
                        color = if (metrics.isOverloaded) colorScheme.onSurface else colorScheme.onSurfaceVariant
                    )
                }
            }

            // Monochrome Precision Progress Bar (Planned solid + Reality Tax muted slate)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(colorScheme.surfaceContainerHigh)
                    .border(0.75.dp, colorScheme.outline, RoundedCornerShape(3.dp))
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val width = size.width
                    val height = size.height
                    val corner = CornerRadius(2.dp.toPx(), 2.dp.toPx())

                    // Total effective fill (including +15% Reality Tax in subtle slate)
                    if (animatedEffective > 0f) {
                        drawRoundRect(
                            color = colorScheme.secondary,
                            topLeft = Offset.Zero,
                            size = Size(width * animatedEffective, height),
                            cornerRadius = corner
                        )
                    }
                    // Raw planned time in stark primary ink
                    if (animatedRaw > 0f) {
                        drawRoundRect(
                            color = colorScheme.primary,
                            topLeft = Offset.Zero,
                            size = Size(width * animatedRaw, height),
                            cornerRadius = corner
                        )
                    }
                }
            }

            // Tabular Readout Line + Reality Tax Pill Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val readout = buildString {
                    append("${CapacityCalculator.formatDuration(metrics.availableMinutes)} free")
                    append(" | ")
                    append("${CapacityCalculator.formatDuration(metrics.rawPlannedMinutes)} planned")
                    if (metrics.realityTaxEnabled && metrics.rawPlannedMinutes > 0) {
                        append(" (${CapacityCalculator.formatDuration(metrics.effectivePlannedMinutes)} w/ buffer)")
                    }
                }
                Text(
                    text = readout,
                    style = TabularMonoSmall,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                        .testTag("capacity_summary_readout")
                )

                // Reality Tax (+15%) toggle chip
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (metrics.realityTaxEnabled) {
                        colorScheme.secondaryContainer
                    } else {
                        colorScheme.surfaceVariant
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (metrics.realityTaxEnabled) colorScheme.secondary else colorScheme.outline
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onToggleRealityTax(!metrics.realityTaxEnabled) }
                        .minimumInteractiveComponentSize()
                        .testTag("reality_tax_toggle")
                ) {
                    Text(
                        text = if (metrics.realityTaxEnabled) "+15% TAX ON" else "+15% TAX OFF",
                        style = TabularMonoSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (metrics.realityTaxEnabled) {
                            colorScheme.onSecondaryContainer
                        } else {
                            colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (metrics.completedMinutes > 0) {
                Text(
                    text = "Done today: ${CapacityCalculator.formatDurationCompact(metrics.completedMinutes)}",
                    style = TabularMonoSmall,
                    color = colorScheme.onSurfaceVariant
                )
            }

            // Calm High-Contrast Overload Honesty Card + "Balance My Day" CTA
            AnimatedVisibility(
                visible = metrics.isOverloaded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("overload_honesty_card"),
                    shape = MaterialTheme.shapes.small,
                    color = colorScheme.inverseSurface,
                    contentColor = colorScheme.inverseOnSurface
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = "Over capacity warning",
                                modifier = Modifier.size(18.dp),
                                tint = colorScheme.inverseOnSurface
                            )
                            Text(
                                text = "Honest check: you are ${CapacityCalculator.formatDurationCompact(metrics.overflowMinutes)} over capacity.",
                                style = MaterialTheme.typography.titleSmall,
                                color = colorScheme.inverseOnSurface
                            )
                        }
                        Text(
                            text = "You can keep everything if you choose, or move lower-priority tasks to tomorrow so today stays winnable.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.inverseOnSurface.copy(alpha = 0.8f)
                        )
                        Button(
                            onClick = onBalanceMyDay,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colorScheme.inverseOnSurface,
                                contentColor = colorScheme.inverseSurface
                            ),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("balance_my_day_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Balance,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.today_balance_my_day),
                                style = TabularMonoMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}
