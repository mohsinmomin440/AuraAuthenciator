package com.mohsinmomin440.auraauth.security

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import android.content.Context
import java.util.concurrent.Executor

/**
 * Biometric unlock gate using standard Android BiometricPrompt API.
 *
 * Works like the device lock screen - uses the system's built-in biometric authentication
 * that's already enrolled on the device.
 */
object BiometricUnlock {

    private const val KEY_BIOMETRIC_ENABLED = "biometric.enabled.v1"

    fun isHardwareAvailable(activity: FragmentActivity): Boolean =
        BiometricManager.from(activity)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS

    /** True when biometric unlock has been enabled in settings. */
    fun isEnabled(context: Context): Boolean =
        SecurityManager.securePrefs(context).getBoolean(KEY_BIOMETRIC_ENABLED, false)

    /**
     * True when strong biometric hardware is present AND the user has fingerprints /
     * face enrolled on the device.
     *
     * Takes ANY Context: BiometricManager.from() accepts the application context.
     * There is deliberately NO "context as FragmentActivity" cast here — casting the
     * application context threw ClassCastException and crashed the app on every lock
     * screen once biometric unlock was enabled.
     */
    fun isEnrolled(context: Context): Boolean =
        BiometricManager.from(context)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS

    /** Enable biometric unlock. */
    fun enable(context: Context) {
        SecurityManager.securePrefs(context).edit().putBoolean(KEY_BIOMETRIC_ENABLED, true).apply()
    }

    /** Disable biometric unlock. */
    fun disable(context: Context) {
        SecurityManager.securePrefs(context).edit().putBoolean(KEY_BIOMETRIC_ENABLED, false).apply()
    }

    /**
     * Show the biometric unlock prompt. Uses standard BiometricPrompt like device lock screen.
     * onSuccess is called when biometric authentication succeeds.
     */
    fun authenticate(
        activity: FragmentActivity,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        val context = activity.applicationContext
        val executor: Executor = ContextCompat.getMainExecutor(activity)

        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    // User canceled, lockout, or hardware issue
                    onFailure()
                }

                override fun onAuthenticationFailed() {
                    // Biometric didn't match
                    onFailure()
                }
            },
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Aura Authenticator")
            .setSubtitle("Use fingerprint or face to unlock")
            .setNegativeButtonText("Use PIN")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setConfirmationRequired(false)
            .build()

        try {
            prompt.authenticate(promptInfo)
        } catch (t: Throwable) {
            onFailure()
        }
    }
}
