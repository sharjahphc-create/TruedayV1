package com.elisha.trueday.app.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.elisha.trueday.app.R
import com.elisha.trueday.app.data.reminder.ReminderNotificationHelper
import com.elisha.trueday.app.domain.model.AccessibilityDescriptions
import com.elisha.trueday.app.domain.model.CapacityCalculator
import com.elisha.trueday.app.domain.model.ItemType
import com.elisha.trueday.app.domain.model.Priority
import com.elisha.trueday.app.domain.parser.ParsedQuickAdd
import com.elisha.trueday.app.domain.parser.RapidLogParser
import com.elisha.trueday.app.ui.theme.TabularMonoSmall
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun QuickAddBar(
    defaultDate: LocalDate?,
    todayDate: LocalDate,
    onSubmit: (ParsedQuickAdd) -> Unit,
    onOpenFullEditor: () -> Unit,
    onNotificationPermissionDenied: () -> Unit,
    showQuickAddHint: Boolean = false,
    symbolShortcutUseCount: Int = 0,
    onDismissQuickAddHint: () -> Unit = {},
    onNotifyMessage: (String) -> Unit = {},
    onBeforeExternalActivity: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme

    var rawInput by remember { mutableStateOf("") }

    // User tap-to-override edits on live preview chips
    var overrideType by remember { mutableStateOf<ItemType?>(null) }
    var overrideDateSet by remember { mutableStateOf(false) }
    var overrideDate by remember { mutableStateOf<LocalDate?>(defaultDate) }
    var overrideDuration by remember { mutableStateOf<Int?>(null) }
    var overridePriority by remember { mutableStateOf<Priority?>(null) }

    // Reset chip overrides whenever input is cleared or active selected day changes
    LaunchedEffect(rawInput.isBlank(), defaultDate) {
        if (rawInput.isBlank()) {
            overrideType = null
            overrideDateSet = false
            overrideDate = defaultDate
            overrideDuration = null
            overridePriority = null
        } else if (!overrideDateSet) {
            overrideDate = defaultDate
        }
    }

    val baseParsed = remember(rawInput, defaultDate, todayDate) {
        RapidLogParser.parse(rawInput, defaultDate, todayDate)
    }

    val hasManualOverride = overrideType != null ||
        overrideDateSet ||
        overrideDuration != null ||
        overridePriority != null

    val showPreviewChips = rawInput.isNotBlank() && (baseParsed.hasRecognizedShortcut || hasManualOverride)

    val effectiveType = overrideType ?: baseParsed.type
    val effectiveDate = if (overrideDateSet) overrideDate else baseParsed.dueDate
    val effectiveDuration = if (effectiveType == ItemType.NOTE) {
        0
    } else {
        overrideDuration ?: baseParsed.durationMinutes
    }
    val effectivePriority = overridePriority ?: baseParsed.priority

    val effectiveParsed = baseParsed.copy(
        type = effectiveType,
        dueDate = effectiveDate,
        durationMinutes = effectiveDuration,
        priority = effectivePriority
    )

    var pendingSubmission by remember { mutableStateOf<ParsedQuickAdd?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            onNotificationPermissionDenied()
        }
        pendingSubmission?.let { item ->
            onSubmit(item)
            rawInput = ""
            pendingSubmission = null
        }
    }

    fun triggerSubmit() {
        if (effectiveParsed.title.isBlank()) return
        val needsReminderPermission =
            effectiveParsed.scheduledTime != null &&
                effectiveParsed.dueDate != null &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !ReminderNotificationHelper.hasNotificationPermission(context)

        if (needsReminderPermission) {
            pendingSubmission = effectiveParsed
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onSubmit(effectiveParsed)
            rawInput = ""
        }
    }

    val hintText = when (symbolShortcutUseCount) {
        0 -> stringResource(R.string.quick_add_hint_step_1)
        1 -> stringResource(R.string.quick_add_hint_step_2)
        else -> stringResource(R.string.quick_add_hint_step_3)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("quick_add_bar"),
            color = colorScheme.surface,
            border = BorderStroke(1.dp, colorScheme.outline),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Preview chips appear ONLY when a shortcut/time/date/priority was recognized
                AnimatedVisibility(visible = showPreviewChips) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("quick_add_preview_chips"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Type chip (tap to cycle Task -> Event -> Note)
                        PreviewChip(
                            label = "${effectiveType.symbol} ${effectiveType.label}",
                            spokenDescription = "Item type: ${effectiveType.label}. Tap to switch.",
                            selected = true,
                            testTag = "chip_type",
                            onClick = {
                                overrideType = when (effectiveType) {
                                    ItemType.TASK -> ItemType.EVENT
                                    ItemType.EVENT -> ItemType.NOTE
                                    ItemType.NOTE -> ItemType.TASK
                                }
                            }
                        )

                        // Date chip (tap to cycle active date options -> Inbox)
                        val dateLabel = when (effectiveDate) {
                            null -> "Inbox"
                            todayDate -> "Today"
                            todayDate.plusDays(1) -> "Tomorrow"
                            else -> effectiveDate.format(DateTimeFormatter.ofPattern("MMM d"))
                        }
                        PreviewChip(
                            label = dateLabel,
                            spokenDescription = "Scheduled date: $dateLabel. Tap to change.",
                            selected = effectiveDate != null,
                            testTag = "chip_date",
                            onClick = {
                                val cycleTargets = buildList<LocalDate?> {
                                    if (defaultDate != null) add(defaultDate)
                                    if (todayDate !in this) add(todayDate)
                                    val tomorrow = todayDate.plusDays(1)
                                    if (tomorrow !in this) add(tomorrow)
                                    add(null)
                                }
                                val currentIdx = cycleTargets.indexOf(effectiveDate)
                                val nextIdx = (currentIdx + 1) % cycleTargets.size
                                overrideDateSet = true
                                overrideDate = cycleTargets[nextIdx]
                            }
                        )

                        // Static Time badge (if parsed) — non-clickable so TalkBack doesn't announce a dead button
                        effectiveParsed.scheduledTime?.let { t ->
                            val formattedTime = t.format(DateTimeFormatter.ofPattern("h:mm a"))
                            StaticPreviewPill(
                                label = formattedTime,
                                spokenDescription = "Scheduled time: $formattedTime",
                                testTag = "chip_time"
                            )
                        }

                        // Duration chip (tap to cycle 15m -> 30m -> 1h -> 2h)
                        if (effectiveType != ItemType.NOTE) {
                            val spokenDuration = if (effectiveDuration <= 0) {
                                "Unestimated. Tap to set duration."
                            } else {
                                "Duration: ${AccessibilityDescriptions.formatSpokenDuration(effectiveDuration)}. Tap to change."
                            }
                            PreviewChip(
                                label = if (effectiveDuration <= 0) {
                                    "Set time"
                                } else {
                                    CapacityCalculator.formatDurationCompact(effectiveDuration)
                                },
                                spokenDescription = spokenDuration,
                                selected = effectiveDuration > 0,
                                testTag = "chip_duration",
                                onClick = {
                                    val presets = listOf(15, 30, 60, 120)
                                    val nextIdx = (presets.indexOf(effectiveDuration) + 1) % presets.size
                                    overrideDuration = presets[nextIdx]
                                }
                            )
                        } else {
                            StaticPreviewPill(
                                label = "0m",
                                spokenDescription = "Quick note duration: 0 minutes",
                                testTag = "chip_duration_zero"
                            )
                        }

                        // Priority chip (tap to cycle High -> Medium -> Low)
                        PreviewChip(
                            label = "!${effectivePriority.label}",
                            spokenDescription = "Priority: ${effectivePriority.label}. Tap to change.",
                            selected = effectivePriority == Priority.HIGH,
                            testTag = "chip_priority",
                            onClick = {
                                overridePriority = when (effectivePriority) {
                                    Priority.HIGH -> Priority.MEDIUM
                                    Priority.MEDIUM -> Priority.LOW
                                    Priority.LOW -> Priority.HIGH
                                }
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onOpenFullEditor,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("open_full_editor_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = "Open full task editor",
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    OutlinedTextField(
                        value = rawInput,
                        onValueChange = { rawInput = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.quick_add_placeholder),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colorScheme.onSurfaceVariant
                            )
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colorScheme.secondary,
                            unfocusedBorderColor = colorScheme.outline.copy(alpha = 0.4f),
                            focusedContainerColor = colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            unfocusedContainerColor = colorScheme.surfaceVariant.copy(alpha = 0.25f)
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { triggerSubmit() }),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_add_input")
                    )

                    if (rememberOnDeviceVoiceAvailable()) {
                        VoiceDictationButton(
                            currentText = rawInput,
                            onTextStreamed = { spoken -> rawInput = spoken },
                            onStatusMessage = onNotifyMessage,
                            testTag = "quick_add_voice_button"
                        )
                    }

                    IconButton(
                        onClick = { triggerSubmit() },
                        enabled = effectiveParsed.title.isNotBlank(),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = colorScheme.primary,
                            contentColor = colorScheme.onPrimary,
                            disabledContainerColor = colorScheme.surfaceVariant,
                            disabledContentColor = colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("quick_add_submit_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.quick_add_submit),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Short, friendly, permanently dismissible tip beneath the Quick-Add box
        AnimatedVisibility(visible = showQuickAddHint) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 2.dp)
                    .testTag("quick_add_hint_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = hintText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismissQuickAddHint,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("quick_add_hint_dismiss_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Dismiss tip",
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewChip(
    label: String,
    spokenDescription: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = TabularMonoSmall
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = colorScheme.secondaryContainer,
            selectedLabelColor = colorScheme.onSecondaryContainer,
            containerColor = colorScheme.surfaceVariant,
            labelColor = colorScheme.onSurfaceVariant
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = colorScheme.outline,
            selectedBorderColor = colorScheme.secondary
        ),
        modifier = Modifier
            .semantics { contentDescription = spokenDescription }
            .testTag(testTag)
    )
}

@Composable
private fun StaticPreviewPill(
    label: String,
    spokenDescription: String,
    testTag: String
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, colorScheme.outline),
        modifier = Modifier
            .semantics { contentDescription = spokenDescription }
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = TabularMonoSmall,
            color = colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}
