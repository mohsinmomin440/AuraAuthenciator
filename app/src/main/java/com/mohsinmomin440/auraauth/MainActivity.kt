package com.mohsinmomin440.auraauth

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import com.mohsinmomin440.auraauth.ui.root.AuraRoot
import com.mohsinmomin440.auraauth.ui.theme.AuraTheme
import com.mohsinmomin440.auraauth.data.SettingsRepository

/**
 * Single Activity, Compose-only.
 *
 * SECURITY decisions made here:
 *  - FLAG_SECURE is set for the WHOLE window before any content is drawn, so screenshots
 *    and screen recording are blocked on every screen (PIN, vault, scanner — everywhere).
 *  - FragmentActivity (not ComponentActivity) is required by androidx.biometric for
 *    BiometricPrompt with CryptoObject.
 *  - Edge-to-edge with a transparent system bar treatment; the app draws its own glass
 *    surfaces under the status bar, iOS style.
 */
class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Block screenshots / screen recording / recents thumbnail for ALL screens.
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE,
        )

        enableEdgeToEdge()

        setContent {
            val settings by SettingsRepository.settings.collectAsState()
            AuraTheme(themeId = settings.themeId) {
                AuraRoot()
            }
        }
    }
}
