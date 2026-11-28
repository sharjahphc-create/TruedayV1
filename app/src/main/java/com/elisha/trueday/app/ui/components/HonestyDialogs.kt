package com.elisha.trueday.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ScheduleSend
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.elisha.trueday.app.R
import com.elisha.trueday.app.domain.model.AccessibilityDescriptions
import com.elisha.trueday.app.domain.model.CapacityCalculator
import com.elisha.trueday.app.domain.model.DayTemplate
import com.elisha.trueday.app.domain.model.PlannerItem
import com.elisha.trueday.app.ui.theme.TabularMonoSmall
import com.elisha.trueday.app.ui.viewmodel.OneInOneOutPrompt

/**
 * "One-In, One-Out" Capacity Guardrail Bottom Sheet.
 * Never blocks the user: lets them swap an existing task to tomorrow OR "Keep Both Anyway".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OneInOneOutBottomSheet(
    prompt: OneInOneOutPrompt,
    onSwapExisting: (PlannerItem) -> Unit,
    onKeepBothAnyway: () -> Unit,
    onDismiss: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "ONE-IN, ONE-OUT",
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.secondary
            )
            Text(
                text = "Adding \"${prompt.incomingItem.title}\" (${CapacityCalculator.formatDurationCompact(prompt.incomingItem.effectiveMinutes)}) puts you over capacity.",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = "Which existing task should we move to tomorrow to make room?",
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(items = prompt.swapCandidates, key = { it.id }) { candidate ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Move ${candidate.title} to tomorrow",
                                onClick = { onSwapExisting(candidate) }
                            )
                            .clearAndSetSemantics {
                                contentDescription = "Move ${candidate.title} to tomorrow, ${AccessibilityDescriptions.formatSpokenDuration(candidate.effectiveMinutes)}, ${candidate.priority.label} priority"
                            }
                            .testTag("swap_candidate_${candidate.id}"),
                        shape = MaterialTheme.shapes.small,
                        color = colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, colorScheme.outline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = candidate.title,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${CapacityCalculator.formatDurationCompact(candidate.effectiveMinutes)} · ${candidate.priority.label}",
                                    style = TabularMonoSmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ScheduleSend,
                                contentDescription = null,
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onKeepBothAnyway,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("one_in_one_out_keep_both_button")
            ) {
                Text(stringResource(R.string.action_keep_both))
            }
        }
    }
}

/**
 * "Balance My Day" Bottom Sheet showing suggested lower-priority tasks to defer to tomorrow.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BalanceMyDayBottomSheet(
    suggestions: List<PlannerItem>,
    onConfirm: (List<PlannerItem>) -> Unit,
    onDismiss: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    var selectedIds by remember(suggestions) {
        mutableStateOf(suggestions.map { it.id }.toSet())
    }

    val selectedItems = suggestions.filter { it.id in selectedIds }
    val freedMinutes = selectedItems.sumOf { it.effectiveMinutes }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "BALANCE MY DAY",
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.secondary
            )
            Text(
                text = "Reclaim ${CapacityCalculator.formatDurationCompact(freedMinutes)} today",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = "Ranked by lowest priority and unpinned flexibility. Uncheck anything you still want to keep today.",
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 240.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(items = suggestions, key = { it.id }) { item ->
                    val checked = item.id in selectedIds
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = checked,
                                role = Role.Checkbox,
                                onValueChange = { isChecked ->
                                    selectedIds = if (isChecked) selectedIds + item.id else selectedIds - item.id
                                }
                            )
                            .semantics {
                                contentDescription = "${item.title}, ${AccessibilityDescriptions.formatSpokenDuration(item.effectiveMinutes)}, ${item.priority.label} priority"
                            },
                        shape = MaterialTheme.shapes.small,
                        color = if (checked) colorScheme.secondaryContainer.copy(alpha = 0.45f) else colorScheme.surface,
                        border = BorderStroke(1.dp, if (checked) colorScheme.secondary else colorScheme.outline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (checked) Icons.Filled.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                                contentDescription = null
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = item.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${CapacityCalculator.formatDurationCompact(item.effectiveMinutes)} · ${item.priority.label}",
                                    style = TabularMonoSmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = { onConfirm(selectedItems) },
                    enabled = selectedItems.isNotEmpty(),
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("confirm_balance_button")
                ) {
                    Text(stringResource(R.string.action_confirm_balance))
                }
            }
        }
    }
}

/**
 * Calm monochrome reflection dialog triggered when a task has been deferred 3+ times (↻3+).
 */
@Composable
fun DeferredReflectionDialog(
    item: PlannerItem,
    onBreakDown: () -> Unit,
    onKeep: () -> Unit,
    onDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onKeep,
        title = {
            Text(
                text = "Postponed ${item.deferredCount} times",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "\"${item.title}\" keeps rolling forward. Usually that means it's too big, unclear, or no longer worth doing.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Would you like to break it into smaller steps, keep it for tomorrow, or let it go?",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onBreakDown,
                modifier = Modifier.testTag("deferred_break_down_button")
            ) {
                Text("Break It Down")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("deferred_delete_button")
                ) {
                    Text(stringResource(R.string.action_delete))
                }
                TextButton(
                    onClick = onKeep,
                    modifier = Modifier.testTag("deferred_keep_button")
                ) {
                    Text("Keep It")
                }
            }
        }
    )
}

@Composable
fun SaveTemplateDialog(
    activeItemCount: Int,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Day as Template") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Saves Today's $activeItemCount active item(s) as a reusable routine you can apply in one tap.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Template name (e.g. Workday, Deep Work)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("template_name_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("save_template_confirm_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApplyTemplateBottomSheet(
    templates: List<DayTemplate>,
    onApply: (DayTemplate) -> Unit,
    onDelete: (DayTemplate) -> Unit,
    onDismiss: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "REUSABLE DAY TEMPLATES",
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.secondary
            )
            if (templates.isEmpty()) {
                Text(
                    text = "No saved templates yet. Build a day you love on Today, then open the top-right menu and choose \"Save today as template\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items = templates, key = { it.id }) { template ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(
                                    onClickLabel = "Apply template ${template.name}",
                                    onClick = { onApply(template) }
                                ),
                            shape = MaterialTheme.shapes.small,
                            color = colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Layers,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = template.name,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = "${template.items.size} items · ${CapacityCalculator.formatDurationCompact(template.totalMinutes)}",
                                            style = TabularMonoSmall,
                                            color = colorScheme.onSurfaceVariant,
                                            modifier = Modifier.semantics {
                                                contentDescription = "${template.items.size} items, ${AccessibilityDescriptions.formatSpokenDuration(template.totalMinutes)}"
                                            }
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onDelete(template) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = "Delete template ${template.name}",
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
}

@Composable
fun ImportErrorDialog(
    errorMessage: String,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Could Not Import Backup") },
        text = {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("OK")
            }
        }
    )
}
