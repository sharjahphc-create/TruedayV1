package com.elisha.trueday.app.data.security

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.MessageDigest
import java.security.SecureRandom

enum class BiometricAvailability {
    AVAILABLE,
    NOT_ENROLLED,
    UNAVAILABLE
}

object BiometricAuthHelper {

    /**
     * Checks device biometric and/or screen-lock credential availability safely across API 26–36.
     */
    fun checkAvailability(context: Context): BiometricAvailability {
        return runCatching {
            val manager = BiometricManager.from(context)
            val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            val hasDeviceSecure = keyguard?.isDeviceSecure == true

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val combined = manager.canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
                when {
                    combined == BiometricManager.BIOMETRIC_SUCCESS -> BiometricAvailability.AVAILABLE
                    hasDeviceSecure -> BiometricAvailability.AVAILABLE
                    combined == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricAvailability.NOT_ENROLLED
                    else -> BiometricAvailability.UNAVAILABLE
                }
            } else {
                val weakOnly = manager.canAuthenticate(BIOMETRIC_WEAK)
                when {
                    weakOnly == BiometricManager.BIOMETRIC_SUCCESS -> BiometricAvailability.AVAILABLE
                    hasDeviceSecure -> BiometricAvailability.AVAILABLE
                    weakOnly == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricAvailability.NOT_ENROLLED
                    else -> BiometricAvailability.UNAVAILABLE
                }
            }
        }.getOrDefault(BiometricAvailability.UNAVAILABLE)
    }

    /**
     * Launches AndroidX BiometricPrompt posted onto the activity's decorView so the window
     * is guaranteed to be attached and focused. Branches authenticator flags safely by API level.
     */
    fun authenticate(
        activity: FragmentActivity,
        title: String = "Unlock TrueDay",
        subtitle: String = "Confirm your identity to access your private day plan.",
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
        onCancel: (() -> Unit)? = null
    ) {
        if (activity.isFinishing || activity.isDestroyed) {
            onError("Unable to open authentication prompt right now.")
            return
        }

        activity.window.decorView.post {
            runCatching {
                if (activity.isFinishing || activity.isDestroyed) return@runCatching

                val executor = ContextCompat.getMainExecutor(activity)
                val callback = object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        super.onAuthenticationSucceeded(result)
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        super.onAuthenticationError(errorCode, errString)
                        when (errorCode) {
                            BiometricPrompt.ERROR_USER_CANCELED,
                            BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                            BiometricPrompt.ERROR_CANCELED -> {
                                onCancel?.invoke() ?: onError("Authentication canceled.")
                            }
                            else -> onError(errString.toString().ifBlank { "Authentication unavailable." })
                        }
                    }

                    override fun onAuthenticationFailed() {
                        super.onAuthenticationFailed()
                        // Prompt stays open so the user can retry; only notify gently
                        onError("Not recognized. Try again.")
                    }
                }

                val builder = BiometricPrompt.PromptInfo.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    // Android 11+ (API 30+): BIOMETRIC_WEAK | DEVICE_CREDENTIAL is fully supported
                    builder.setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
                } else {
                    // Android 8–10 (API 26–29): avoid unsupported flag combinations
                    val manager = BiometricManager.from(activity)
                    val keyguard = activity.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                    val canUseWeak = manager.canAuthenticate(BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
                    if (keyguard?.isDeviceSecure == true && Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
                        @Suppress("DEPRECATION")
                        builder.setDeviceCredentialAllowed(true)
                    } else if (canUseWeak) {
                        builder.setAllowedAuthenticators(BIOMETRIC_WEAK)
                        builder.setNegativeButtonText("Cancel")
                    } else if (keyguard?.isDeviceSecure == true) {
                        @Suppress("DEPRECATION")
                        builder.setDeviceCredentialAllowed(true)
                    } else {
                        builder.setNegativeButtonText("Cancel")
                    }
                }

                BiometricPrompt(activity, executor, callback).authenticate(builder.build())
            }.onFailure { err ->
                onError(err.localizedMessage ?: "Unable to start biometric authentication.")
            }
        }
    }

    /**
     * Opens Android's official biometric / screen lock enrollment screen.
     */
    fun openDeviceSecuritySettings(context: Context): Boolean {
        val enrollIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
                putExtra(
                    Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
                    BIOMETRIC_WEAK or DEVICE_CREDENTIAL
                )
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }

        return runCatching {
            enrollIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(enrollIntent)
            true
        }.recoverCatching {
            val fallback = Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
            true
        }.getOrDefault(false)
    }

    // --- Offline Salted SHA-256 App PIN Helpers (Fallback when no system lock is enrolled) ---

    fun generatePinSalt(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun hashPin(pin: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = "$salt:$pin".toByteArray(Charsets.UTF_8)
        return Base64.encodeToString(digest.digest(input), Base64.NO_WRAP)
    }

    fun verifyPin(pin: String, expectedHash: String?, salt: String?): Boolean {
        if (expectedHash.isNullOrBlank() || salt.isNullOrBlank() || pin.isBlank()) return false
        val actual = hashPin(pin, salt)
        return MessageDigest.isEqual(
            actual.toByteArray(Charsets.UTF_8),
            expectedHash.toByteArray(Charsets.UTF_8)
        )
    }
}
