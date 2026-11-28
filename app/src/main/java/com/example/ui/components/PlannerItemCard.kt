package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.automirrored.outlined.ScheduleSend
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.CapacityCalculator
import com.example.domain.model.ItemType
import com.example.domain.model.PlannerItem
import com.example.domain.model.Priority
import com.example.domain.model.RepeatRule
import com.example.ui.theme.TabularMonoSmall
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SwipeablePlannerItemCard(
    item: PlannerItem,
    todayDate: LocalDate,
    onToggleComplete: () -> Unit,
    onDeferToTomorrow: () -> Unit,
    onTogglePin: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme

    val swipeState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    onToggleComplete()
                    false // Snap back smoothly while state updates reactively
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    onDeferToTomorrow()
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    SwipeToDismissBox(
        state = swipeState,
        modifier = modifier.testTag("planner_item_card_${item.id}"),
        backgroundContent = {
            val direction = swipeState.dismissDirection
            val isStartToEnd = direction == SwipeToDismissBoxValue.StartToEnd
            val bgColor = if (isStartToEnd) {
                colorScheme.inverseSurface
            } else {
                colorScheme.secondaryContainer
            }
            val contentColor = if (isStartToEnd) {
                colorScheme.inverseOnSurface
            } else {
                colorScheme.onSecondaryContainer
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(MaterialTheme.shapes.medium)
                    .background(bgColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = if (isStartToEnd) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isStartToEnd) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = "Complete",
                            tint = contentColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (item.isCompleted) "RESTORE" else "COMPLETE",
                            style = TabularMonoSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = contentColor
                        )
                    } else if (direction == SwipeToDismissBoxValue.EndToStart) {
                        Text(
                            text = "TOMORROW",
                            style = TabularMonoSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = contentColor
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ScheduleSend,
                            contentDescription = "Move to tomorrow",
                            tint = contentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    ) {
        PlannerItemCardContent(
            item = item,
            todayDate = todayDate,
            showPinAction = true,
            onToggleComplete = onToggleComplete,
            onTogglePin = onTogglePin,
            onClick = onClick
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlannerItemCardContent(
    item: PlannerItem,
    todayDate: LocalDate,
    showPinAction: Boolean,
    onToggleComplete: () -> Unit,
    onTogglePin: (() -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val isOverdue = item.parsedDueDate?.isBefore(todayDate) == true && !item.isCompleted

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = if (item.isCompleted) colorScheme.surfaceVariant.copy(alpha = 0.7f) else colorScheme.surface,
        border = BorderStroke(
            width = if (item.priority == Priority.HIGH && !item.isCompleted) 1.25.dp else 1.dp,
            color = if (item.priority == Priority.HIGH && !item.isCompleted) {
                colorScheme.onSurface.copy(alpha = 0.7f)
            } else {
                colorScheme.outline
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top
        ) {
            // Left Leading Control (Task checkbox / Event clock / Note dash)
            IconButton(
                onClick = onToggleComplete,
                modifier = Modifier
                    .size(40.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("toggle_complete_${item.id}")
            ) {
                val icon = when {
                    item.type == ItemType.NOTE -> Icons.AutoMirrored.Outlined.Notes
                    item.isCompleted -> Icons.Filled.CheckBox
                    item.type == ItemType.EVENT -> Icons.Outlined.Event
                    else -> Icons.Outlined.CheckBoxOutlineBlank
                }
                Icon(
                    imageVector = icon,
                    contentDescription = when (item.type) {
                        ItemType.NOTE -> "Quick note"
                        ItemType.EVENT -> if (item.isCompleted) "Event done" else "Complete event"
                        ItemType.TASK -> if (item.isCompleted) "Mark incomplete" else "Complete task"
                    },
                    tint = if (item.isCompleted) colorScheme.onSurfaceVariant else colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (item.isCompleted) colorScheme.onSurfaceVariant else colorScheme.onSurface,
                    textDecoration = if (item.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (item.notes.isNotBlank()) {
                    Text(
                        text = item.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Compact Monochrome Metadata Badges
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Duration or 0m Note badge
                    MetaPill(
                        text = if (item.type == ItemType.NOTE) {
                            "NOTE · 0m"
                        } else {
                            CapacityCalculator.formatDurationCompact(item.effectiveMinutes)
                        },
                        emphasized = item.type != ItemType.NOTE && !item.isCompleted
                    )

                    // Clock time badge
                    item.formattedTime()?.let { timeStr ->
                        MetaPill(text = "@ $timeStr", emphasized = item.type == ItemType.EVENT)
                    }

                    // Priority badge
                    if (item.priority != Priority.MEDIUM) {
                        MetaPill(
                            text = item.priority.label.uppercase(),
                            emphasized = item.priority == Priority.HIGH
                        )
                    }

                    // Overdue indicator
                    if (isOverdue) {
                        MetaPill(text = "CARRIED OVER", emphasized = true)
                    }

                    // Subtasks counter
                    if (item.subtasks.isNotEmpty()) {
                        val doneCount = item.subtasks.count { it.isCompleted }
                        MetaPill(text = "STEPS $doneCount/${item.subtasks.size}")
                    }

                    // Repeat badge
                    if (item.repeatRule != RepeatRule.NONE) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(colorScheme.surfaceVariant)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Repeat,
                                contentDescription = "Repeating",
                                modifier = Modifier.size(11.dp),
                                tint = colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = item.repeatRule.label.uppercase(),
                                style = TabularMonoSmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Deferred counter (↻)
                    if (item.deferredCount > 0) {
                        MetaPill(
                            text = "↻${item.deferredCount}",
                            emphasized = item.deferredCount >= 3
                        )
                    }
                }
            }

            if (trailingAction != null) {
                trailingAction()
            } else if (showPinAction && onTogglePin != null && !item.isCompleted) {
                IconButton(
                    onClick = onTogglePin,
                    modifier = Modifier
                        .size(40.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("pin_button_${item.id}")
                ) {
                    Icon(
                        imageVector = if (item.isPinnedTop3) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        contentDescription = if (item.isPinnedTop3) "Unpin from Top 3" else "Pin to Top 3",
                        tint = if (item.isPinnedTop3) colorScheme.secondary else colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MetaPill(
    text: String,
    emphasized: Boolean = false
) {
    val colorScheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(
                if (emphasized) colorScheme.secondaryContainer else colorScheme.surfaceVariant
            )
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            style = TabularMonoSmall,
            color = if (emphasized) colorScheme.onSecondaryContainer else colorScheme.onSurfaceVariant
        )
    }
}
