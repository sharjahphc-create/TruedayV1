package com.elisha.trueday.app.ui.components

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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.elisha.trueday.app.R
import com.elisha.trueday.app.domain.model.AccessibilityDescriptions
import com.elisha.trueday.app.domain.model.CapacityCalculator
import com.elisha.trueday.app.domain.model.ItemType
import com.elisha.trueday.app.domain.model.PlannerItem
import com.elisha.trueday.app.ui.theme.TabularMonoSmall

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
                        color = colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() }
                    )
                }
                Text(
                    text = "${pinnedItems.size}/3",
                    style = TabularMonoSmall,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics {
                        contentDescription = AccessibilityDescriptions.topThreeHeaderDescription(pinnedItems.size)
                    }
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
                                .clickable(
                                    onClickLabel = "Edit priority ${item.title}",
                                    onClick = { onItemClick(item) }
                                )
                                .padding(vertical = 4.dp)
                                .testTag("top_three_item_${item.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = { onToggleComplete(item) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (item.isCompleted) {
                                        Icons.Filled.CheckBox
                                    } else {
                                        Icons.Outlined.CheckBoxOutlineBlank
                                    },
                                    contentDescription = if (item.isCompleted) {
                                        "Mark priority ${item.title} active"
                                    } else {
                                        "Complete priority ${item.title}"
                                    },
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
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val meta = buildString {
                                    if (item.isSample) {
                                        append("SAMPLE • ")
                                    }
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
                                val spokenMeta = buildString {
                                    if (item.isSample) {
                                        append("Sample item, ")
                                    }
                                    item.formattedTime()?.let { append("at $it, ") }
                                    if (item.type != ItemType.NOTE) {
                                        append(AccessibilityDescriptions.formatSpokenDuration(item.effectiveMinutes))
                                    } else {
                                        append("Quick note, 0 minutes")
                                    }
                                    if (item.deferredCount > 0) {
                                        append(", ${AccessibilityDescriptions.deferredCountDescription(item.deferredCount)}")
                                    }
                                }
                                Text(
                                    text = meta,
                                    style = TabularMonoSmall,
                                    color = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.semantics {
                                        contentDescription = spokenMeta
                                    }
                                )
                            }

                            IconButton(
                                onClick = { onUnpin(item) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("unpin_top_three_${item.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PushPin,
                                    contentDescription = "Unpin ${item.title} from Top 3",
                                    tint = colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
