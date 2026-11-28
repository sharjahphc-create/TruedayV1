package com.elisha.trueday.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.elisha.trueday.app.R
import com.elisha.trueday.app.domain.model.AccessibilityDescriptions
import com.elisha.trueday.app.domain.model.CapacityCalculator
import com.elisha.trueday.app.domain.model.DayTemplate
import com.elisha.trueday.app.domain.model.ItemType
import com.elisha.trueday.app.domain.model.PlannerItem
import com.elisha.trueday.app.domain.model.Priority
import com.elisha.trueday.app.domain.parser.ParsedQuickAdd
import com.elisha.trueday.app.ui.components.QuickAddBar
import com.elisha.trueday.app.ui.theme.TabularMonoSmall
import com.elisha.trueday.app.ui.viewmodel.TrueDayUiState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(
    uiState: TrueDayUiState,
    onQuickAddToInbox: (ParsedQuickAdd) -> Unit,
    onOpenFullEditor: () -> Unit,
    onMoveToToday: (PlannerItem) -> Unit,
    onScheduleToDate: (PlannerItem, LocalDate) -> Unit,
    onUpdateDuration: (PlannerItem, Int) -> Unit,
    onEditItem: (PlannerItem) -> Unit,
    onApplyTemplate: (DayTemplate) -> Unit,
    onDeleteTemplate: (DayTemplate) -> Unit,
    onSaveTodayAsTemplate: () -> Unit,
    onDismissQuickAddHint: () -> Unit = {},
    onNotificationPermissionDenied: () -> Unit,
    onNotifyMessage: (String) -> Unit = {},
    onBeforeExternalActivity: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme

    // Minimalist effort grouping (strictly unscheduled active items only)
    val quickWins = remember(uiState.inboxItems) {
        uiState.inboxItems.filter { it.type != ItemType.NOTE && it.durationMinutes in 1..15 }
    }
    val focusBlocks = remember(uiState.inboxItems) {
        uiState.inboxItems.filter { it.type != ItemType.NOTE && it.durationMinutes > 15 }
    }
    val unestimated = remember(uiState.inboxItems) {
        uiState.inboxItems.filter { it.type == ItemType.NOTE || it.durationMinutes <= 0 }
    }

    var quickWinsExpanded by rememberSaveable { mutableStateOf(true) }
    var focusBlocksExpanded by rememberSaveable { mutableStateOf(true) }
    var unestimatedExpanded by rememberSaveable { mutableStateOf(true) }

    var itemBeingScheduled by remember { mutableStateOf<PlannerItem?>(null) }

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
            // Minimal editorial header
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
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (uiState.inboxItems.isEmpty()) {
                    item(key = "inbox_empty") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                                .testTag("inbox_empty_state"),
                            shape = MaterialTheme.shapes.medium,
                            color = colorScheme.surface,
                            border = BorderStroke(1.dp, colorScheme.outline)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Inbox,
                                    contentDescription = null,
                                    modifier = Modifier.size(28.dp),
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
                    // Section 1: QUICK WINS (≤ 15m)
                    if (quickWins.isNotEmpty()) {
                        item(key = "header_quick_wins") {
                            CollapsibleEffortHeader(
                                title = "QUICK WINS (≤ 15m)",
                                count = quickWins.size,
                                expanded = quickWinsExpanded,
                                onToggle = { quickWinsExpanded = !quickWinsExpanded },
                                testTag = "inbox_section_quick_wins"
                            )
                        }
                        if (quickWinsExpanded) {
                            items(items = quickWins, key = { it.id }) { item ->
                                MinimalInboxItemRow(
                                    item = item,
                                    onEdit = { onEditItem(item) },
                                    onMoveToToday = { onMoveToToday(item) },
                                    onScheduleClick = { itemBeingScheduled = item },
                                    onUpdateDuration = { mins -> onUpdateDuration(item, mins) }
                                )
                            }
                        }
                    }

                    // Section 2: FOCUS BLOCKS (30m+)
                    if (focusBlocks.isNotEmpty()) {
                        item(key = "header_focus_blocks") {
                            CollapsibleEffortHeader(
                                title = "FOCUS BLOCKS (30m+)",
                                count = focusBlocks.size,
                                expanded = focusBlocksExpanded,
                                onToggle = { focusBlocksExpanded = !focusBlocksExpanded },
                                testTag = "inbox_section_focus_blocks"
                            )
                        }
                        if (focusBlocksExpanded) {
                            items(items = focusBlocks, key = { it.id }) { item ->
                                MinimalInboxItemRow(
                                    item = item,
                                    onEdit = { onEditItem(item) },
                                    onMoveToToday = { onMoveToToday(item) },
                                    onScheduleClick = { itemBeingScheduled = item },
                                    onUpdateDuration = { mins -> onUpdateDuration(item, mins) }
                                )
                            }
                        }
                    }

                    // Section 3: UNESTIMATED
                    if (unestimated.isNotEmpty()) {
                        item(key = "header_unestimated") {
                            CollapsibleEffortHeader(
                                title = "UNESTIMATED",
                                count = unestimated.size,
                                expanded = unestimatedExpanded,
                                onToggle = { unestimatedExpanded = !unestimatedExpanded },
                                testTag = "inbox_section_unestimated"
                            )
                        }
                        if (unestimatedExpanded) {
                            items(items = unestimated, key = { it.id }) { item ->
                                MinimalInboxItemRow(
                                    item = item,
                                    onEdit = { onEditItem(item) },
                                    onMoveToToday = { onMoveToToday(item) },
                                    onScheduleClick = { itemBeingScheduled = item },
                                    onUpdateDuration = { mins -> onUpdateDuration(item, mins) }
                                )
                            }
                        }
                    }
                }

                // Reusable Day Templates Section
                item(key = "templates_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.inbox_templates_section),
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.onSurfaceVariant,
                            modifier = Modifier.semantics { heading() }
                        )
                        OutlinedButton(
                            onClick = onSaveTodayAsTemplate,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("inbox_save_template_button")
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
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .semantics {
                                                contentDescription = "Apply template ${template.name}"
                                            }
                                            .testTag("apply_template_${template.id}")
                                    ) {
                                        Text("Apply", style = TabularMonoSmall)
                                    }
                                    IconButton(
                                        onClick = { onDeleteTemplate(template) },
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

                item(key = "inbox_bottom_spacer") {
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            // Quick-Add Bar defaulting to unscheduled Inbox (defaultDate = null)
            QuickAddBar(
                defaultDate = null,
                todayDate = uiState.todayDate,
                onSubmit = onQuickAddToInbox,
                onOpenFullEditor = onOpenFullEditor,
                onNotificationPermissionDenied = onNotificationPermissionDenied,
                showQuickAddHint = uiState.settings.showQuickAddHint,
                symbolShortcutUseCount = uiState.settings.symbolShortcutUseCount,
                onDismissQuickAddHint = onDismissQuickAddHint,
                onNotifyMessage = onNotifyMessage,
                onBeforeExternalActivity = onBeforeExternalActivity,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }

    // Material 3 DatePickerDialog to schedule an Inbox item to any date
    itemBeingScheduled?.let { item ->
        val initialMillis = remember(uiState.todayDate) {
            uiState.todayDate.plusDays(1)
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

        DatePickerDialog(
            onDismissRequest = { itemBeingScheduled = null },
            colors = DatePickerDefaults.colors(containerColor = colorScheme.surface),
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val pickedDate = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            onScheduleToDate(item, pickedDate)
                        }
                        itemBeingScheduled = null
                    },
                    modifier = Modifier.testTag("inbox_schedule_confirm_button")
                ) {
                    Text(
                        text = "Schedule",
                        color = colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { itemBeingScheduled = null }) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }
        ) {
            DatePicker(
                state = datePickerState,
                colors = DatePickerDefaults.colors(
                    containerColor = colorScheme.surface,
                    titleContentColor = colorScheme.onSurface,
                    headlineContentColor = colorScheme.onSurface,
                    weekdayContentColor = colorScheme.onSurfaceVariant,
                    dayContentColor = colorScheme.onSurface,
                    selectedDayContainerColor = colorScheme.inverseSurface,
                    selectedDayContentColor = colorScheme.inverseOnSurface,
                    todayDateBorderColor = colorScheme.primary,
                    todayContentColor = colorScheme.primary
                )
            )
        }
    }
}

@Composable
private fun CollapsibleEffortHeader(
    title: String,
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String
) {
    val colorScheme = MaterialTheme.colorScheme
    val itemWord = if (count == 1) "item" else "items"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(
                role = Role.Button,
                onClickLabel = if (expanded) "Collapse $title" else "Expand $title",
                onClick = onToggle
            )
            .semantics(mergeDescendants = true) {
                heading()
                stateDescription = if (expanded) "Expanded" else "Collapsed"
                contentDescription = "$title, $count $itemWord"
            }
            .padding(horizontal = 4.dp, vertical = 8.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.onSurfaceVariant
            )
            Text(
                text = "· $count",
                style = TabularMonoSmall,
                color = colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            contentDescription = null,
            tint = colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun MinimalInboxItemRow(
    item: PlannerItem,
    onEdit: () -> Unit,
    onMoveToToday: () -> Unit,
    onScheduleClick: () -> Unit,
    onUpdateDuration: (Int) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    var durationMenuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(
                onClickLabel = "Edit ${item.title}",
                onClick = onEdit
            )
            .testTag("inbox_item_${item.id}"),
        shape = MaterialTheme.shapes.medium,
        color = colorScheme.surface,
        border = BorderStroke(1.dp, colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Left: Title + subtle duration pill or "Set time" chip
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (item.priority == Priority.HIGH) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = colorScheme.inverseSurface,
                            modifier = Modifier.semantics(mergeDescendants = true) {
                                contentDescription = "High priority"
                            }
                        ) {
                            Text(
                                text = "HIGH",
                                style = TabularMonoSmall,
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.inverseOnSurface,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (item.isSample) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "SAMPLE",
                                style = TabularMonoSmall,
                                color = colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                val isNote = item.type == ItemType.NOTE
                val isUnestimated = !isNote && item.durationMinutes <= 0
                val chipText = when {
                    isNote -> "Note"
                    isUnestimated -> "Set time"
                    else -> CapacityCalculator.formatDurationCompact(item.durationMinutes)
                }
                val durationSpokenLabel = when {
                    isNote -> "Quick note, 0 minutes"
                    isUnestimated -> "Set estimated time for ${item.title}"
                    else -> "Estimated time ${AccessibilityDescriptions.formatSpokenDuration(item.durationMinutes)} for ${item.title}. Tap to change"
                }

                Box(
                    modifier = Modifier
                        .then(
                            if (!isNote) {
                                Modifier
                                    .heightIn(min = 48.dp)
                                    .widthIn(min = 48.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(
                                        role = Role.Button,
                                        onClickLabel = "Set estimated time",
                                        onClick = { durationMenuExpanded = true }
                                    )
                            } else {
                                Modifier.padding(top = 4.dp)
                            }
                        )
                        .semantics(mergeDescendants = true) {
                            contentDescription = durationSpokenLabel
                        }
                        .testTag("inbox_duration_chip_${item.id}"),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = colorScheme.surfaceVariant,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isUnestimated) colorScheme.secondary else colorScheme.outline
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (isUnestimated) {
                                Icon(
                                    imageVector = Icons.Outlined.Schedule,
                                    contentDescription = null,
                                    tint = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                            Text(
                                text = chipText,
                                style = TabularMonoSmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = durationMenuExpanded,
                        onDismissRequest = { durationMenuExpanded = false }
                    ) {
                        listOf(
                            15 to "15m · Quick Win",
                            30 to "30m · Focus Block",
                            60 to "1h · Focus Block",
                            120 to "2h · Deep Work"
                        ).forEach { (mins, label) ->
                            DropdownMenuItem(
                                text = { Text(label, style = TabularMonoSmall) },
                                onClick = {
                                    durationMenuExpanded = false
                                    onUpdateDuration(mins)
                                }
                            )
                        }
                    }
                }
            }

            // Right: One-tap Today icon + Schedule Calendar icon
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onMoveToToday,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("move_to_today_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Today,
                        contentDescription = "Move ${item.title} to Today",
                        tint = colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onScheduleClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("schedule_item_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarMonth,
                        contentDescription = "Schedule date for ${item.title}",
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
