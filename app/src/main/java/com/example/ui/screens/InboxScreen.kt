package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.CapacityCalculator
import com.example.domain.model.DayTemplate
import com.example.domain.model.PlannerItem
import com.example.domain.parser.ParsedQuickAdd
import com.example.ui.components.PlannerItemCardContent
import com.example.ui.components.QuickAddBar
import com.example.ui.theme.TabularMonoSmall
import com.example.ui.viewmodel.TrueDayUiState
import java.time.format.DateTimeFormatter

@Composable
fun InboxScreen(
    uiState: TrueDayUiState,
    onQuickAddToInbox: (ParsedQuickAdd) -> Unit,
    onOpenFullEditor: () -> Unit,
    onMoveToToday: (PlannerItem) -> Unit,
    onToggleComplete: (PlannerItem) -> Unit,
    onEditItem: (PlannerItem) -> Unit,
    onApplyTemplate: (DayTemplate) -> Unit,
    onDeleteTemplate: (DayTemplate) -> Unit,
    onSaveTodayAsTemplate: () -> Unit,
    onNotificationPermissionDenied: () -> Unit,
    onNotifyMessage: (String) -> Unit = {},
    onBeforeExternalActivity: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .imePadding()
        ) {
            // Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "UNSCHEDULED THOUGHTS",
                    style = TabularMonoSmall,
                    color = colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.inbox_title),
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = stringResource(R.string.inbox_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("inbox_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Inbox Items
                if (uiState.inboxItems.isEmpty()) {
                    item(key = "inbox_empty") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = colorScheme.surface,
                            border = BorderStroke(1.dp, colorScheme.outline)
                        ) {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Inbox,
                                    contentDescription = null,
                                    modifier = Modifier.size(30.dp),
                                    tint = colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(R.string.inbox_empty_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = stringResource(R.string.inbox_empty_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    item(key = "inbox_section_header") {
                        Text(
                            text = "INBOX (${uiState.inboxItems.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                    items(items = uiState.inboxItems, key = { it.id }) { item ->
                        PlannerItemCardContent(
                            item = item,
                            todayDate = uiState.todayDate,
                            showPinAction = false,
                            onToggleComplete = { onToggleComplete(item) },
                            onClick = { onEditItem(item) },
                            trailingAction = {
                                OutlinedButton(
                                    onClick = { onMoveToToday(item) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .padding(start = 6.dp)
                                        .testTag("move_to_today_${item.id}")
                                ) {
                                    Text(
                                        text = "Today",
                                        style = TabularMonoSmall
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                        contentDescription = stringResource(R.string.inbox_move_to_today),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        )
                    }
                }

                // Tomorrow & Upcoming Queue (so deferred items are always visible & retrievable)
                if (uiState.upcomingItems.isNotEmpty()) {
                    item(key = "upcoming_header") {
                        Text(
                            text = "TOMORROW & UPCOMING (${uiState.upcomingItems.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 10.dp)
                        )
                    }
                    items(items = uiState.upcomingItems, key = { "upcoming_${it.id}" }) { item ->
                        val dateBadge = item.parsedDueDate?.let { d ->
                            if (d == uiState.todayDate.plusDays(1)) "TOMORROW"
                            else d.format(DateTimeFormatter.ofPattern("MMM d")).uppercase()
                        } ?: ""

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = dateBadge,
                                style = TabularMonoSmall,
                                color = colorScheme.secondary,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                            PlannerItemCardContent(
                                item = item,
                                todayDate = uiState.todayDate,
                                showPinAction = false,
                                onToggleComplete = { onToggleComplete(item) },
                                onClick = { onEditItem(item) },
                                trailingAction = {
                                    OutlinedButton(
                                        onClick = { onMoveToToday(item) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.padding(start = 6.dp)
                                    ) {
                                        Text(text = "Today", style = TabularMonoSmall)
                                    }
                                }
                            )
                        }
                    }
                }

                // Reusable Day Templates Section
                item(key = "templates_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.inbox_templates_section),
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onSaveTodayAsTemplate,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("inbox_save_template_button")
                        ) {
                            Text("Save Today", style = TabularMonoSmall)
                        }
                    }
                }

                if (uiState.templates.isEmpty()) {
                    item(key = "templates_empty") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            border = BorderStroke(1.dp, colorScheme.outline)
                        ) {
                            Text(
                                text = "Save your Today list as a reusable template (e.g. \"Workday\" or \"Deep Work\") and apply it in one tap.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(items = uiState.templates, key = { "tpl_${it.id}" }) { template ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("template_card_${template.id}"),
                            shape = MaterialTheme.shapes.medium,
                            color = colorScheme.surface,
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
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                                            color = colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Button(
                                        onClick = { onApplyTemplate(template) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("apply_template_${template.id}")
                                    ) {
                                        Text("Apply", style = TabularMonoSmall)
                                    }
                                    IconButton(
                                        onClick = { onDeleteTemplate(template) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = "Delete template",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "inbox_bottom_spacer") {
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            // Quick-Add Bar defaulting to Brain Dump Inbox (defaultDate = null)
            QuickAddBar(
                defaultDate = null,
                todayDate = uiState.todayDate,
                onSubmit = onQuickAddToInbox,
                onOpenFullEditor = onOpenFullEditor,
                onNotificationPermissionDenied = onNotificationPermissionDenied,
                onNotifyMessage = onNotifyMessage,
                onBeforeExternalActivity = onBeforeExternalActivity,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }
}
