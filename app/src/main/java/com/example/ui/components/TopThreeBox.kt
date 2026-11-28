package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.CapacityCalculator
import com.example.domain.model.ItemType
import com.example.domain.model.PlannerItem
import com.example.ui.theme.TabularMonoSmall

@Composable
fun TopThreeBox(
    pinnedItems: List<PlannerItem>,
    onToggleComplete: (PlannerItem) -> Unit,
    onUnpin: (PlannerItem) -> Unit,
    onItemClick: (PlannerItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("top_three_pin_box"),
        shape = MaterialTheme.shapes.medium,
        color = colorScheme.surface,
        border = BorderStroke(1.5.dp, colorScheme.onSurface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.today_top_three_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.onSurface
                    )
                }
                Text(
                    text = "${pinnedItems.size}/3",
                    style = TabularMonoSmall,
                    color = colorScheme.onSurfaceVariant
                )
            }

            if (pinnedItems.isEmpty()) {
                Text(
                    text = stringResource(R.string.today_top_three_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            } else {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    pinnedItems.forEachIndexed { index, item ->
                        if (index > 0) {
                            HorizontalDivider(
                                thickness = 0.75.dp,
                                color = colorScheme.outline.copy(alpha = 0.6f)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onItemClick(item) }
                                .padding(vertical = 6.dp)
                                .testTag("top_three_item_${item.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = { onToggleComplete(item) },
                                modifier = Modifier
                                    .size(36.dp)
                                    .minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (item.isCompleted) {
                                        Icons.Filled.CheckBox
                                    } else {
                                        Icons.Outlined.CheckBoxOutlineBlank
                                    },
                                    contentDescription = if (item.isCompleted) "Mark active" else "Complete priority",
                                    tint = if (item.isCompleted) colorScheme.onSurfaceVariant else colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${index + 1}. ${item.title}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (item.isCompleted) colorScheme.onSurfaceVariant else colorScheme.onSurface,
                                    textDecoration = if (item.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val meta = buildString {
                                    item.formattedTime()?.let { append("$it • ") }
                                    if (item.type != ItemType.NOTE) {
                                        append(CapacityCalculator.formatDurationCompact(item.effectiveMinutes))
                                    } else {
                                        append("0m note")
                                    }
                                    if (item.deferredCount > 0) {
                                        append(" • ↻${item.deferredCount}")
                                    }
                                }
                                Text(
                                    text = meta,
                                    style = TabularMonoSmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }

                            IconButton(
                                onClick = { onUnpin(item) },
                                modifier = Modifier
                                    .size(36.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("unpin_top_three_${item.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PushPin,
                                    contentDescription = "Unpin from Top 3",
                                    tint = colorScheme.secondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
