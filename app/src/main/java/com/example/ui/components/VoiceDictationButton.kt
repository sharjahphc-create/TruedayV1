package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.speech.VoiceDictationController

/**
 * Monochrome animated voice-to-text dictation button.
 * - Requests RECORD_AUDIO only when tapped.
 * - Prefers on-device SpeechRecognizer with live partial word streaming.
 * - Falls back safely to RecognizerIntent.ACTION_RECOGNIZE_SPEECH if needed.
 * - Animates a concentric breathing pulse ring + live RMS voice-volume ring
 *   and smoothly morphs between Mic and Stop icons.
 */
@Composable
fun VoiceDictationButton(
    currentText: String,
    promptHint: String,
    onTextStreamed: (String) -> Unit,
    onStatusMessage: (String) -> Unit,
    onBeforeExternalActivity: () -> Unit = {},
    testTag: String = "voice_dictation_button",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme

    var isListening by remember { mutableStateOf(false) }
    var rmsLevel by remember { mutableFloatStateOf(0f) }
    var baseTextBeforeDictation by remember { mutableStateOf("") }

    val latestCurrentText by rememberUpdatedState(currentText)
    val latestOnTextStreamed by rememberUpdatedState(onTextStreamed)
    val latestOnStatusMessage by rememberUpdatedState(onStatusMessage)
    val latestOnBeforeExternal by rememberUpdatedState(onBeforeExternalActivity)

    fun mergeDictatedText(prefix: String, spoken: String): String {
        val trimmedSpoken = spoken.trim()
        if (trimmedSpoken.isEmpty()) return prefix
        val trimmedPrefix = prefix.trimEnd()
        return if (trimmedPrefix.isEmpty()) {
            trimmedSpoken
        } else {
            "$trimmedPrefix $trimmedSpoken"
        }
    }

    // Safe fallback Activity launcher when SpeechRecognizer service isn't directly available
    val speechIntentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isListening = false
        rmsLevel = 0f
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotBlank()) {
                latestOnTextStreamed(mergeDictatedText(baseTextBeforeDictation, spoken))
            }
        }
    }

    fun launchIntentFallbackOrNotify() {
        if (VoiceDictationController.canHandleSpeechIntent(context)) {
            val intent = VoiceDictationController.buildRecognizerIntent(prompt = promptHint)
            val launched = runCatching {
                latestOnBeforeExternal()
                speechIntentLauncher.launch(intent)
                true
            }.getOrDefault(false)
            if (!launched) {
                latestOnStatusMessage("Speech recognition is unavailable on this device.")
            }
        } else {
            latestOnStatusMessage("Speech recognition service is unavailable on this device.")
        }
    }

    val controller = remember(context) {
        VoiceDictationController(
            context = context,
            onListeningChanged = { listening -> isListening = listening },
            onRmsNormalized = { level -> rmsLevel = level },
            onPartialText = { partial ->
                latestOnTextStreamed(mergeDictatedText(baseTextBeforeDictation, partial))
            },
            onFinalText = { finalSpoken ->
                latestOnTextStreamed(mergeDictatedText(baseTextBeforeDictation, finalSpoken))
            },
            onErrorMessage = { msg -> latestOnStatusMessage(msg) },
            onRequestIntentFallback = { launchIntentFallbackOrNotify() }
        )
    }

    DisposableEffect(controller) {
        onDispose { controller.destroy() }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            baseTextBeforeDictation = latestCurrentText
            controller.startListening()
        } else {
            latestOnStatusMessage("Microphone permission denied — you can still type anytime.")
        }
    }

    fun handleTap() {
        if (isListening) {
            controller.stopListening()
            return
        }

        val hasAudioPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (hasAudioPermission) {
            baseTextBeforeDictation = latestCurrentText
            controller.startListening()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Concentric monochrome breathing pulse ring
    val infiniteTransition = rememberInfiniteTransition(label = "voice_pulse_transition")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.38f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "voice_pulse_scale"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.36f,
        targetValue = 0.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "voice_pulse_alpha"
    )

    // Live voice-volume ring driven by RecognitionListener.onRmsChanged()
    val animatedRmsScale by animateFloatAsState(
        targetValue = if (isListening) 1.06f + (rmsLevel * 0.42f) else 1.0f,
        animationSpec = spring(stiffness = 500f, dampingRatio = 0.7f),
        label = "voice_rms_scale"
    )

    val ringSlateColor = colorScheme.secondary
    val ringNeutralColor = colorScheme.onSurface

    Box(
        modifier = modifier
            .size(48.dp)
            .minimumInteractiveComponentSize()
            .clickable(
                role = Role.Button,
                onClickLabel = if (isListening) "Stop voice dictation" else "Start voice dictation",
                onClick = ::handleTap
            )
            .semantics {
                contentDescription = if (isListening) {
                    "Stop voice dictation"
                } else {
                    "Start voice dictation"
                }
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        if (isListening) {
            Canvas(modifier = Modifier.size(48.dp)) {
                val baseRadius = 17.dp.toPx()
                // Outer breathing gray/slate pulse ring
                drawCircle(
                    color = ringSlateColor.copy(alpha = pulseAlpha),
                    radius = (baseRadius * pulseScale).coerceAtMost(size.minDimension / 2f),
                    style = Stroke(width = 1.5.dp.toPx())
                )
                // Inner live voice-volume ring scaled by RMS audio level
                drawCircle(
                    color = ringNeutralColor.copy(alpha = 0.22f + (rmsLevel * 0.25f)),
                    radius = (baseRadius * animatedRmsScale).coerceAtMost(size.minDimension / 2f)
                )
            }
        }

        Surface(
            shape = CircleShape,
            color = if (isListening) colorScheme.inverseSurface else colorScheme.surfaceVariant,
            contentColor = if (isListening) colorScheme.inverseOnSurface else colorScheme.onSurface,
            border = BorderStroke(
                width = 1.dp,
                color = if (isListening) colorScheme.secondary else colorScheme.outline
            ),
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                AnimatedContent(
                    targetState = isListening,
                    transitionSpec = {
                        (fadeIn(tween(180)) + scaleIn(initialScale = 0.78f, animationSpec = tween(180)))
                            .togetherWith(
                                fadeOut(tween(150)) + scaleOut(targetScale = 0.78f, animationSpec = tween(150))
                            )
                    },
                    label = "mic_stop_icon_morph"
                ) { recording ->
                    Icon(
                        imageVector = if (recording) Icons.Filled.Stop else Icons.Outlined.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
