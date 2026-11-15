package com.mohsinmomin440.auraauth.data

import android.content.Context
import com.mohsinmomin440.auraauth.ui.theme.AuraThemes
import com.mohsinmomin440.auraauth.ui.theme.ThemePalettes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import org.json.JSONObject

/**
 * App settings.
 *
 * SECURITY decision: settings (theme, toggles, auto-lock timeout) are stored INSIDE the
 * encrypted prefs — the spec requires that nothing on disk is plaintext, even though a
 * theme choice is not itself sensitive. The in-memory mirror is fine to keep as plaintext
 * because it never contains secrets.
 */
object SettingsRepository {

    private const val SETTINGS_KEY = "settings.v1"
    private const val AUTO_LOCK_IMMEDIATE = 0
    val AUTO_LOCK_CHOICES = listOf(
        AUTO_LOCK_IMMEDIATE,
        30,      // 30 seconds
        60,      // 1 minute
        300,     // 5 minutes
    )

    data class OpraSettings(
        val themeId: String = ThemePalettes.DEFAULT_ID,
        val pinLockEnabled: Boolean = true,
        val biometricEnabled: Boolean = false,
        val autoLockSeconds: Int = AUTO_LOCK_IMMEDIATE,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _settings = MutableStateFlow(OpraSettings())
    val settings: StateFlow<OpraSettings> = _settings.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    /** Called once from AuraApp.onCreate. */
    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        val loaded = readFromDisk(app)
        _settings.value = loaded
    }

    private fun readFromDisk(context: Context): OpraSettings {
        val raw = try {
            com.mohsinmomin440.auraauth.security.SecurityManager
                .securePrefs(context).getString(SETTINGS_KEY, null)
        } catch (t: Throwable) {
            null
        } ?: return OpraSettings()
        return try {
            val json = JSONObject(raw)
            OpraSettings(
                themeId = AuraThemes.normalize(json.optString("theme", ThemePalettes.DEFAULT_ID)),
                pinLockEnabled = json.optBoolean("pinLock", true),
                biometricEnabled = json.optBoolean("biometric", false),
                autoLockSeconds = json.optInt("autoLock", AUTO_LOCK_IMMEDIATE),
            )
        } catch (t: Throwable) {
            OpraSettings()
        }
    }

    fun update(transform: (OpraSettings) -> OpraSettings) {
        val context = appContext ?: return
        val next = transform(_settings.value)
        _settings.value = next
        scope.launch(Dispatchers.IO) {
            val json = JSONObject()
                .put("theme", next.themeId)
                .put("pinLock", next.pinLockEnabled)
                .put("biometric", next.biometricEnabled)
                .put("autoLock", next.autoLockSeconds)
            try {
                com.mohsinmomin440.auraauth.security.SecurityManager
                    .securePrefs(context).edit().putString(SETTINGS_KEY, json.toString()).apply()
            } catch (t: Throwable) {
                // Settings are non-critical; the in-memory value still applies.
            }
        }
    }
}
