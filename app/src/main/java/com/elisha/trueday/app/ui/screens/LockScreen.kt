package com.elisha.trueday.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.elisha.trueday.app.R

@Composable
fun LockScreen(
    canUseBiometrics: Boolean,
    hasAppPin: Boolean,
    errorMessage: String?,
    onBiometricUnlockClick: () -> Unit,
    onVerifyAppPin: (String) -> Boolean,
    onOpenSecuritySettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    fun submitPin() {
        if (pinInput.length < 4) {
            pinError = "Enter your 4–6 digit TrueDay PIN."
            return
        }
        val ok = onVerifyAppPin(pinInput)
        if (!ok) {
            pinError = "Incorrect PIN. Try again."
            pinInput = ""
        } else {
            pinError = null
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 400.dp),
                shape = MaterialTheme.shapes.large,
                color = colorScheme.surface,
                border = BorderStroke(1.5.dp, colorScheme.onSurface)
            ) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = if (canUseBiometrics) Icons.Outlined.Fingerprint else Icons.Outlined.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(38.dp),
                        tint = colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.lock_title),
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.lock_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    val displayError = pinError ?: errorMessage
                    if (!displayError.isNullOrBlank()) {
                        Text(
                            text = displayError,
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.secondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("lock_error_message")
                        )
                    }

                    if (canUseBiometrics) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Button(
                            onClick = {
                                pinError = null
                                onBiometricUnlockClick()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("unlock_trueday_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Fingerprint,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.lock_unlock_button))
                        }
                    }

                    if (canUseBiometrics && hasAppPin) {
                        HorizontalDivider(
                            color = colorScheme.outline,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }

                    if (hasAppPin) {
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = { raw ->
                                pinInput = raw.filter { it.isDigit() }.take(6)
                                if (pinError != null) pinError = null
                            },
                            label = { Text("TrueDay App PIN") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.NumberPassword,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { submitPin() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("lock_pin_input")
                        )

                        if (canUseBiometrics) {
                            OutlinedButton(
                                onClick = { submitPin() },
                                enabled = pinInput.length >= 4,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("unlock_pin_button")
                            ) {
                                Text("Unlock with App PIN")
                            }
                        } else {
                            Button(
                                onClick = { submitPin() },
                                enabled = pinInput.length >= 4,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("unlock_pin_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Unlock with PIN")
                            }
                        }
                    }

                    if (!canUseBiometrics && !hasAppPin) {
                        Text(
                            text = "Device biometrics or screen lock were disabled in Android Settings. Re-enable a screen lock to unlock TrueDay.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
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
                            Text("Open Security Settings")
                        }
                    }
                }
            }
        }
    }
}
