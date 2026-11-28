package com.elisha.trueday.app.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ScheduleSend
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.elisha.trueday.app.R
import com.elisha.trueday.app.data.reminder.ReminderNotificationHelper
import com.elisha.trueday.app.domain.model.AccessibilityDescriptions
import com.elisha.trueday.app.domain.model.ItemType
import com.elisha.trueday.app.domain.model.PlannerItem
import com.elisha.trueday.app.domain.model.Priority
import com.elisha.trueday.app.domain.model.RepeatRule
import com.elisha.trueday.app.domain.model.SubtaskItem
import com.elisha.trueday.app.ui.theme.TabularMonoMedium
import com.elisha.trueday.app.ui.theme.TabularMonoSmall
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorSheet(
    initialItem: PlannerItem,
    isNew: Boolean,
    todayDate: LocalDate,
    currentLocalTimeProvider: () -> LocalTime,
    onDismiss: () -> Unit,
    onSave: (PlannerItem) -> Unit,
    onDelete: (PlannerItem) -> Unit,
    onMoveToTomorrow: ((PlannerItem) -> Unit)? = null,
    onNotificationPermissionDenied: () -> Unit,
    onNotifyMessage: (String) -> Unit = {},
    onBeforeExternalActivity: () -> Unit = {}
) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var title by remember(initialItem.id) { mutableStateOf(initialItem.title) }
    var titleError by remember { mutableStateOf(false) }
    var notes by remember(initialItem.id) { mutableStateOf(initialItem.notes) }
    var itemType by remember(initialItem.id) { mutableStateOf(initialItem.type) }
    var dueDate by remember(initialItem.id) { mutableStateOf(initialItem.parsedDueDate) }
    var scheduledTime by remember(initialItem.id) { mutableStateOf(initialItem.parsedScheduledTime) }
    var priority by remember(initialItem.id) { mutableStateOf(initialItem.priority) }
    var durationMinutes by remember(initialItem.id) {
        mutableStateOf(if (initialItem.type == ItemType.NOTE) 0 else initialItem.durationMinutes.coerceIn(0, 480))
    }
    var customDurationText by remember(initialItem.id) {
        mutableStateOf(
            if (durationMinutes == 0 || durationMinutes in listOf(15, 30, 60, 120)) "" else durationMinutes.toString()
        )
    }
    var repeatRule by remember(initialItem.id) { mutableStateOf(initialItem.repeatRule) }
    var isPinnedTop3 by remember(initialItem.id) { mutableStateOf(initialItem.isPinnedTop3) }
    var subtasks by remember(initialItem.id) { mutableStateOf(initialItem.subtasks) }
    var newSubtaskTitle by remember { mutableStateOf("") }
    var showTimePicker by remember { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            onNotificationPermissionDenied()
        }
        showTimePicker = true
    }

    fun requestTimePicker() {
        val needsPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !ReminderNotificationHelper.hasNotificationPermission(context)
        if (needsPerm) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            showTimePicker = true
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colorScheme.surface,
        contentColor = colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Text(
                text = if (isNew) "New Entry" else "Edit Entry",
                style = MaterialTheme.typography.headlineSmall
            )

            // Title input (validated non-blank)
            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    if (titleError && it.isNotBlank()) titleError = false
                },
                label = { Text("Title") },
                isError = titleError,
                supportingText = if (titleError) {
                    { Text("Please enter a title.") }
                } else null,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("editor_title_input")
            )

            // Notes input with optional on-device monochrome voice-to-text dictation
            val onDeviceVoiceAvailable = rememberOnDeviceVoiceAvailable()
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (optional)") },
                minLines = 2,
                maxLines = 4,
                trailingIcon = if (onDeviceVoiceAvailable) {
                    {
                        VoiceDictationButton(
                            currentText = notes,
                            onTextStreamed = { spoken -> notes = spoken },
                            onStatusMessage = onNotifyMessage,
                            testTag = "editor_notes_voice_button",
                            modifier = Modifier.padding(end = 4.dp)
                        )
                    }
                } else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("editor_notes_input")
            )

            // Item Type selector
            EditorSectionLabel("TYPE")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ItemType.entries.forEach { type ->
                    FilterChip(
                        selected = itemType == type,
                        onClick = {
                            itemType = type
                            if (type == ItemType.NOTE) {
                                durationMinutes = 0
                            } else if (durationMinutes <= 0) {
                                durationMinutes = 30
                            }
                        },
                        label = { Text("${type.symbol} ${type.label}", style = TabularMonoSmall) },
                        modifier = Modifier.testTag("editor_type_${type.name.lowercase()}")
                    )
                }
            }

            // Schedule Date selector
            EditorSectionLabel("WHEN")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val isPresetDate = dueDate == null ||
                    dueDate == todayDate ||
                    dueDate == todayDate.plusDays(1) ||
                    dueDate == todayDate.plusDays(7)
                if (!isPresetDate && dueDate != null) {
                    val customLabel = dueDate!!.format(DateTimeFormatter.ofPattern("EEE, MMM d"))
                    FilterChip(
                        selected = true,
                        onClick = {},
                        label = { Text(customLabel, style = TabularMonoSmall) },
                        modifier = Modifier.testTag("editor_date_custom_chip")
                    )
                }
                FilterChip(
                    selected = dueDate == todayDate,
                    onClick = { dueDate = todayDate },
                    label = { Text("Today", style = TabularMonoSmall) }
                )
                FilterChip(
                    selected = dueDate == todayDate.plusDays(1),
                    onClick = { dueDate = todayDate.plusDays(1) },
                    label = { Text("Tomorrow", style = TabularMonoSmall) }
                )
                FilterChip(
                    selected = dueDate == todayDate.plusDays(7),
                    onClick = { dueDate = todayDate.plusDays(7) },
                    label = { Text("Next Week", style = TabularMonoSmall) }
                )
                FilterChip(
                    selected = dueDate == null,
                    onClick = {
                        dueDate = null
                        isPinnedTop3 = false
                        repeatRule = RepeatRule.NONE
                    },
                    label = { Text("Brain Dump Inbox", style = TabularMonoSmall) }
                )
            }

            // Clock Time / Reminder (requests POST_NOTIFICATIONS only when user sets a reminder)
            EditorSectionLabel("CLOCK TIME & LOCAL REMINDER")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { requestTimePicker() },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("editor_pick_time_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsActive,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = scheduledTime?.format(DateTimeFormatter.ofPattern("h:mm a"))
                            ?: "Set time & reminder",
                        style = TabularMonoMedium
                    )
                }
                if (scheduledTime != null) {
                    IconButton(
                        onClick = { scheduledTime = null },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Clear reminder time"
                        )
                    }
                }
            }

            // Duration presets + custom minutes (1..480) for Tasks & Events
            if (itemType != ItemType.NOTE) {
                EditorSectionLabel("TIME ESTIMATE (COUNTS TOWARD REALISTIC DAY)")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (dueDate == null) {
                        FilterChip(
                            selected = durationMinutes == 0,
                            onClick = {
                                durationMinutes = 0
                                customDurationText = ""
                            },
                            label = { Text("Unestimated", style = TabularMonoSmall) }
                        )
                    }
                    listOf(15 to "15m", 30 to "30m", 60 to "1h", 120 to "2h").forEach { (mins, label) ->
                        FilterChip(
                            selected = durationMinutes == mins,
                            onClick = {
                                durationMinutes = mins
                                customDurationText = ""
                            },
                            label = { Text(label, style = TabularMonoSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = customDurationText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(3)
                        customDurationText = digits
                        digits.toIntOrNull()?.let { parsed ->
                            if (parsed in 1..480) {
                                durationMinutes = parsed
                            }
                        }
                    },
                    label = { Text("Custom minutes (1–480)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    supportingText = {
                        Text(
                            if (durationMinutes == 0) "Unestimated (0m)"
                            else "Active estimate: ${durationMinutes}m"
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_custom_duration_input")
                )
            } else {
                Text(
                    text = "Quick Notes add 0 minutes to Today's capacity math.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
            }

            // Priority
            EditorSectionLabel("PRIORITY")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Priority.entries.forEach { p ->
                    FilterChip(
                        selected = priority == p,
                        onClick = { priority = p },
                        label = { Text(p.label, style = TabularMonoSmall) }
                    )
                }
            }

            // Repeating Rule
            EditorSectionLabel("REPEAT")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RepeatRule.entries.forEach { rule ->
                    FilterChip(
                        selected = repeatRule == rule,
                        onClick = {
                            repeatRule = rule
                            if (rule != RepeatRule.NONE && dueDate == null) {
                                dueDate = todayDate
                            }
                        },
                        label = { Text(rule.label, style = TabularMonoSmall) }
                    )
                }
            }

            // Pin to Top 3 Toggle (only when scheduled) — single merged toggleable row
            if (dueDate != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = isPinnedTop3,
                                role = Role.Switch,
                                onValueChange = { isPinnedTop3 = it }
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("editor_pin_switch"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        ) {
                            Text("Pin to Top 3 Priorities", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Anchors this item at the top of Today (max 3).",
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isPinnedTop3,
                            onCheckedChange = null
                        )
                    }
                }
            }

            // Subtasks Checklist
            HorizontalDivider(color = colorScheme.outline)
            val doneSubtaskCount = subtasks.count { it.isCompleted }
            Text(
                text = "SUBTASKS / BREAK IT DOWN ($doneSubtaskCount/${subtasks.size})",
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics {
                    heading()
                    contentDescription = "Subtasks, ${AccessibilityDescriptions.subtasksProgressDescription(doneSubtaskCount, subtasks.size)}"
                }
            )
            subtasks.forEach { sub ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            subtasks = subtasks.map {
                                if (it.id == sub.id) it.copy(isCompleted = !it.isCompleted) else it
                            }
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = if (sub.isCompleted) Icons.Filled.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                            contentDescription = if (sub.isCompleted) {
                                "Mark step ${sub.title} active"
                            } else {
                                "Complete step ${sub.title}"
                            }
                        )
                    }
                    Text(
                        text = sub.title,
                        style = MaterialTheme.typography.bodyMedium,
                        textDecoration = if (sub.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { subtasks = subtasks.filterNot { it.id == sub.id } },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Remove step ${sub.title}",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newSubtaskTitle,
                    onValueChange = { newSubtaskTitle = it },
                    placeholder = { Text("Add a smaller step…") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("editor_new_subtask_input")
                )
                IconButton(
                    onClick = {
                        val trimmed = newSubtaskTitle.trim()
                        if (trimmed.isNotEmpty()) {
                            subtasks = subtasks + SubtaskItem(title = trimmed)
                            newSubtaskTitle = ""
                        }
                    },
                    enabled = newSubtaskTitle.isNotBlank(),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("editor_add_subtask_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "Add subtask"
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Save / Cancel Actions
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
                    onClick = {
                        val cleaned = title.trim()
                        if (cleaned.isBlank()) {
                            titleError = true
                            return@Button
                        }
                        val finalDuration = if (itemType == ItemType.NOTE) {
                            0
                        } else {
                            customDurationText.toIntOrNull()?.coerceIn(1, 480)
                                ?: durationMinutes.coerceIn(0, 480)
                        }
                        val resolvedDueDate = if (repeatRule != RepeatRule.NONE && dueDate == null) {
                            todayDate
                        } else {
                            dueDate
                        }
                        val result = initialItem.copy(
                            title = cleaned,
                            notes = notes.trim(),
                            type = itemType,
                            dueDateIso = resolvedDueDate?.toString(),
                            scheduledTimeIso = scheduledTime?.toString(),
                            priority = priority,
                            durationMinutes = finalDuration,
                            subtasks = subtasks,
                            repeatRule = repeatRule,
                            isPinnedTop3 = if (resolvedDueDate == null) false else isPinnedTop3
                        )
                        onSave(result)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("editor_save_button")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }

            // Non-swipe Move to Tomorrow + Delete actions for existing entries
            if (!isNew) {
                if (onMoveToTomorrow != null && initialItem.parsedDueDate != null && !initialItem.isCompleted) {
                    OutlinedButton(
                        onClick = { onMoveToTomorrow(initialItem) },
                        border = BorderStroke(1.dp, colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_move_tomorrow_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ScheduleSend,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Move to Tomorrow")
                    }
                }

                OutlinedButton(
                    onClick = { onDelete(initialItem) },
                    border = BorderStroke(1.dp, colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_delete_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Delete Task")
                }
            }
        }
    }

    if (showTimePicker) {
        val initialTime = remember(showTimePicker, scheduledTime) {
            scheduledTime ?: currentLocalTimeProvider().plusHours(1).withMinute(0)
        }
        val timeState = rememberTimePickerState(
            initialHour = initialTime.hour,
            initialMinute = initialTime.minute
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select Reminder Time") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                Button(
                    onClick = {
                        scheduledTime = LocalTime.of(timeState.hour, timeState.minute)
                        if (dueDate == null) {
                            dueDate = todayDate
                        }
                        showTimePicker = false
                    }
                ) {
                    Text("Set Time")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun EditorSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { heading() }
    )
}
