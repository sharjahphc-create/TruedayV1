package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Pin
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.security.BiometricAuthHelper
import com.example.data.security.BiometricAvailability
import com.example.domain.model.AccessibilityDescriptions
import com.example.domain.model.CapacityCalculator
import com.example.domain.model.ThemeMode
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.TabularMonoSmall
import com.example.ui.viewmodel.TrueDayUiState
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)

@Composable
fun SettingsScreen(
    uiState: TrueDayUiState,
    onAdjustHoursForDay: (DayOfWeek, Int) -> Unit,
    onCopyMondayToWeekdays: () -> Unit,
    onToggleRealityTax: (Boolean) -> Unit,
    onToggleRoughDayMode: (Boolean) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onRequestEnableBiometricLock: () -> Unit,
    onRequestDisableBiometricLock: () -> Unit,
    onSaveAppPinAndEnableLock: (String) -> Unit,
    onClearAppPin: () -> Unit,
    onLockNow: () -> Unit,
    onBeforeExternalActivity: () -> Unit,
    onExportJson: (Uri) -> Unit,
    onImportJson: (Uri) -> Unit,
    onExportPdf: (Uri) -> Unit,
    onReplayOnboarding: () -> Unit = {},
    onNotifyMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colorScheme = MaterialTheme.colorScheme
    val settings = uiState.settings

    // Refresh biometric availability whenever user returns from Android Security Settings
    var biometricAvailability by remember {
        mutableStateOf(BiometricAuthHelper.checkAvailability(context))
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                biometricAvailability = BiometricAuthHelper.checkAvailability(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showPinSetupDialog by remember { mutableStateOf(false) }

    // Zero-Permission Storage Access Framework launchers
    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportJson(uri)
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportJson(uri)
    }

    val exportPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) onExportPdf(uri)
    }

    val dateStamp = uiState.todayDate.format(DateTimeFormatter.ISO_LOCAL_DATE)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "PREFERENCES & PRIVACY",
                    style = TabularMonoSmall,
                    color = colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium
                )
            }

            if (uiState.isExportingOrImporting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // Capacity & Honesty Settings
            SettingsSectionCard(title = stringResource(R.string.settings_section_capacity)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Available Hours by Weekday", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Set your realistic hours for each day (1h to 16h in 30m steps).",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DayOfWeek.entries.forEach { day ->
                        val dayMinutes = settings.availableMinutesFor(day)
                        val dayName = day.getDisplayName(TextStyle.FULL, Locale.getDefault())
                        val dayKey = day.name.lowercase(Locale.ROOT)
                        val isWeekend = day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_weekday_row_$dayKey"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                Text(
                                    text = dayName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isWeekend) {
                                    Text(
                                        text = "Weekend",
                                        style = TabularMonoSmall,
                                        color = colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onAdjustHoursForDay(day, -CapacityCalculator.STEP_MINUTES) },
                                    enabled = dayMinutes > CapacityCalculator.MIN_AVAILABLE_MINUTES,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("settings_dec_$dayKey")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Remove,
                                        contentDescription = "Decrease $dayName hours by 30 minutes"
                                    )
                                }
                                Text(
                                    text = CapacityCalculator.formatDurationCompact(dayMinutes),
                                    style = TabularMonoMedium,
                                    modifier = Modifier
                                        .semantics {
                                            contentDescription = "$dayName: ${AccessibilityDescriptions.formatSpokenDuration(dayMinutes)}"
                                        }
                                        .testTag("settings_hours_$dayKey")
                                )
                                IconButton(
                                    onClick = { onAdjustHoursForDay(day, CapacityCalculator.STEP_MINUTES) },
                                    enabled = dayMinutes < CapacityCalculator.MAX_AVAILABLE_MINUTES,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("settings_inc_$dayKey")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Add,
                                        contentDescription = "Increase $dayName hours by 30 minutes"
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onCopyMondayToWeekdays,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_copy_monday_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Copy Monday to all weekdays", style = TabularMonoSmall)
                }

                HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.5f))

                SettingsSwitchRow(
                    title = "Reality Tax (+15% Transition Buffer)",
                    subtitle = "Adds realistic breathing room between tasks for context switching.",
                    checked = settings.realityTaxEnabled,
                    onCheckedChange = onToggleRealityTax,
                    testTag = "settings_reality_tax_switch"
                )

                HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.5f))

                SettingsSwitchRow(
                    title = "Rough Day Mode (2h Cap)",
                    subtitle = "Temporarily caps capacity at 2h and focuses solely on Top 3 Priorities.",
                    checked = settings.roughDayModeEnabled,
                    onCheckedChange = onToggleRoughDayMode,
                    testTag = "settings_rough_day_switch"
                )
            }

            // Appearance
            SettingsSectionCard(title = stringResource(R.string.settings_section_appearance)) {
                Text("Monochrome Theme", style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onSelectThemeMode(mode) },
                            label = { Text(mode.label, style = TabularMonoSmall) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("theme_mode_${mode.name.lowercase()}")
                        )
                    }
                }
            }

            // Privacy Lock (System Biometrics / Device PIN + Offline App PIN fallback)
            SettingsSectionCard(title = stringResource(R.string.settings_section_privacy)) {
                val onToggleBiometricLock: (Boolean) -> Unit = { enable ->
                    if (enable) {
                        val availability = BiometricAuthHelper.checkAvailability(context)
                        biometricAvailability = availability
                        if (availability == BiometricAvailability.AVAILABLE) {
                            // Verify with real BiometricPrompt immediately before turning ON
                            onRequestEnableBiometricLock()
                        } else if (settings.hasAppPin) {
                            onRequestEnableBiometricLock()
                        } else {
                            // Offer immediate App PIN setup OR Android Security Settings enrollment
                            showPinSetupDialog = true
                        }
                    } else {
                        onRequestDisableBiometricLock()
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .toggleable(
                            value = settings.biometricLockEnabled,
                            role = Role.Switch,
                            onValueChange = onToggleBiometricLock
                        )
                        .padding(vertical = 4.dp)
                        .testTag("settings_biometric_switch"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Fingerprint,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.settings_biometric_lock),
                                style = MaterialTheme.typography.titleMedium
                            )
                            val subtitle = when {
                                settings.biometricLockEnabled && biometricAvailability == BiometricAvailability.AVAILABLE && settings.hasAppPin ->
                                    "Active: System Biometrics / Device PIN + App PIN"
                                settings.biometricLockEnabled && biometricAvailability == BiometricAvailability.AVAILABLE ->
                                    "Active: System Biometrics / Device PIN"
                                settings.biometricLockEnabled && settings.hasAppPin ->
                                    "Active: TrueDay App PIN"
                                biometricAvailability == BiometricAvailability.AVAILABLE ->
                                    "Ready: Tap to confirm with fingerprint, face, or device PIN"
                                else ->
                                    "No device lock enrolled yet — set a TrueDay PIN or enroll in Android Settings"
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = settings.biometricLockEnabled,
                        onCheckedChange = null
                    )
                }

                // Helpful actions: Lock Now (test immediately) + Set/Change App PIN
                if (settings.biometricLockEnabled) {
                    HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.5f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onLockNow,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_lock_now_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Lock Now", style = TabularMonoSmall)
                        }
                        OutlinedButton(
                            onClick = { showPinSetupDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_set_pin_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Pin,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (settings.hasAppPin) "Change PIN" else "Add Backup PIN",
                                style = TabularMonoSmall
                            )
                        }
                    }
                    if (settings.hasAppPin && biometricAvailability == BiometricAvailability.AVAILABLE) {
                        TextButton(
                            onClick = onClearAppPin,
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("Remove Backup PIN", style = TabularMonoSmall)
                        }
                    }
                } else if (biometricAvailability != BiometricAvailability.AVAILABLE) {
                    OutlinedButton(
                        onClick = {
                            onBeforeExternalActivity()
                            if (!BiometricAuthHelper.openDeviceSecuritySettings(context)) {
                                onNotifyMessage("Open Android Settings → Security to add a fingerprint or screen PIN.")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Android Security Settings", style = TabularMonoSmall)
                    }
                }
            }

            // Zero-Permission Backup & Printable PDF Day Sheet
            SettingsSectionCard(title = stringResource(R.string.settings_section_data)) {
                Text(
                    text = "Uses Android's Storage Access Framework — zero storage permissions required.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = {
                        onBeforeExternalActivity()
                        exportPdfLauncher.launch("TrueDay-$dateStamp.pdf")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_pdf_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PictureAsPdf,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.settings_export_pdf))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onBeforeExternalActivity()
                            exportJsonLauncher.launch("TrueDay-Backup-$dateStamp.json")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_json_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Upload,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export JSON", style = TabularMonoSmall)
                    }

                    OutlinedButton(
                        onClick = {
                            onBeforeExternalActivity()
                            importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_json_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import JSON", style = TabularMonoSmall)
                    }
                }
            }

            // Offline Guarantee & Intro Replay Card
            SettingsSectionCard(title = stringResource(R.string.settings_section_about)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "100% Free, Private & Offline",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.app_tagline),
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurface
                        )
                        Text(
                            text = "TrueDay declares NO INTERNET permission. Zero accounts, zero servers, zero ads, and zero tracking. Everything stays strictly on your device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.5f))

                OutlinedButton(
                    onClick = onReplayOnboarding,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_show_intro_again_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Replay,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.settings_show_intro_again),
                        style = TabularMonoSmall
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showPinSetupDialog) {
        PrivacyPinSetupDialog(
            biometricsAvailable = biometricAvailability == BiometricAvailability.AVAILABLE,
            onSavePin = { pin ->
                showPinSetupDialog = false
                onSaveAppPinAndEnableLock(pin)
            },
            onOpenSecuritySettings = {
                showPinSetupDialog = false
                onBeforeExternalActivity()
                if (!BiometricAuthHelper.openDeviceSecuritySettings(context)) {
                    onNotifyMessage("Open Android Settings → Security to enroll biometrics or a screen PIN.")
                }
            },
            onDismiss = { showPinSetupDialog = false }
        )
    }
}

@Composable
private fun PrivacyPinSetupDialog(
    biometricsAvailable: Boolean,
    onSavePin: (String) -> Unit,
    onOpenSecuritySettings: () -> Unit,
    onDismiss: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (biometricsAvailable) "Set Backup App PIN" else "Set Up Privacy Lock",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (biometricsAvailable) {
                        "Add a 4–6 digit offline TrueDay PIN as a secondary way to unlock."
                    } else {
                        "No system fingerprint or screen lock is enrolled on this device yet. Set a 4–6 digit TrueDay PIN now, or enroll biometrics in Android Settings."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = pin,
                    onValueChange = { raw ->
                        pin = raw.filter { it.isDigit() }.take(6)
                        error = null
                    },
                    label = { Text("Enter 4–6 digit PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pin_setup_input")
                )

                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { raw ->
                        confirmPin = raw.filter { it.isDigit() }.take(6)
                        error = null
                    },
                    label = { Text("Confirm PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pin_confirm_input")
                )

                if (error != null) {
                    Text(
                        text = error.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                if (!biometricsAvailable) {
                    OutlinedButton(
                        onClick = onOpenSecuritySettings,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Android Security Settings", style = TabularMonoSmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        pin.length !in 4..6 -> error = "PIN must be 4 to 6 digits."
                        pin != confirmPin -> error = "PINs do not match."
                        else -> onSavePin(pin)
                    }
                },
                modifier = Modifier.testTag("pin_setup_save_button")
            ) {
                Text("Save & Enable")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { heading() }
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = colorScheme.surface,
            border = BorderStroke(1.dp, colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(vertical = 4.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null
        )
    }
}
