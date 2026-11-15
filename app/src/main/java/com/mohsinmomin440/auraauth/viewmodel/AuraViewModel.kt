package com.mohsinmomin440.auraauth.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mohsinmomin440.auraauth.data.AccountRepository
import com.mohsinmomin440.auraauth.data.AuraAccount
import com.mohsinmomin440.auraauth.data.SettingsRepository
import com.mohsinmomin440.auraauth.security.PinManager
import com.mohsinmomin440.auraauth.security.SecurityManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The single app ViewModel.
 *
 * SECURITY — LOCK / MEMORY HYGIENE contract:
 *  - `accounts` is the ONLY place decrypted secrets live in RAM. When the app locks,
 *    [lock] wipes every CharArray secret with '0' and replaces the list with an empty
 *    list, so no plaintext secret survives the lock, ever.
 *  - The clipboard is cleared if it still holds one of our values.
 *  - Loading (`unlock`) happens only after PIN/biometric verification succeeds.
 */
class AuraViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext

    private val _locked = MutableStateFlow(true)
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    private val _accounts = MutableStateFlow<List<AuraAccount>>(emptyList())
    val accounts: StateFlow<List<AuraAccount>> = _accounts.asStateFlow()

    private val _tick = MutableStateFlow(System.currentTimeMillis())
    val tick: StateFlow<Long> = _tick.asStateFlow()

    private var tickerJob: Job? = null
    private var lastCopiedValue: String? = null

    /**
     * Auto-lock suspension for the system file-picker detour (backup export/import).
     * The picker runs as a separate activity, so opening it stops Opra; while armed,
     * the lock logic treats the detour as "still in the app". One-shot: consumed on
     * the return trip, and self-expires so the app never stays unlocked indefinitely.
     */
    @Volatile private var pickerAutoLockSuspended = false
    @Volatile private var pickerSuspendedAtMs = 0L

    private companion object {
        /** Hard security cap: even a suspended picker detour re-locks after this long. */
        const val PICKER_SUSPENSION_MAX_MS = 5 * 60 * 1000L
    }

    init {
        // Wire the 10-strikes memory wipe (spec: 10 wrong -> 5 min lockout + wipe RAM).
        PinManager.onMemoryWipeRequired = { wipeMemory() }
    }

    /** 4 updates/second while unlocked so the rings stay smooth; nothing while locked. */
    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            while (true) {
                _tick.value = System.currentTimeMillis()
                delay(250L)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    // ------------------------------------------------------------------ lock / unlock

    val settings: StateFlow<SettingsRepository.OpraSettings> = SettingsRepository.settings

    fun isPinSet(): Boolean = PinManager.isPinSet(appContext)

    fun verifyPin(pin: CharArray): Boolean {
        val ok = PinManager.verifyPin(appContext, pin)
        if (ok) unlock()
        return ok
    }

    /** Decrypt the vault into RAM. Called only after a successful PIN/biometric unlock. */
    fun unlock() {
        if (!_locked.value && _accounts.value.isNotEmpty()) return
        _locked.value = false
        startTicker()
        viewModelScope.launch {
            val loaded = AccountRepository.loadAll(appContext)
            if (!_locked.value) {
                _accounts.value = loaded
            } else {
                loaded.forEach { it.wipeSecret() }
            }
        }
    }

    /** Re-decrypt the vault while already unlocked (after an import). */
    fun reload() {
        if (_locked.value) return
        viewModelScope.launch {
            val loaded = AccountRepository.loadAll(appContext)
            if (!_locked.value) {
                _accounts.value = loaded
            } else {
                loaded.forEach { it.wipeSecret() }
            }
        }
    }

    /**
     * Lock NOW: wipe every secret CharArray, drop the list, stop the ticker and clear
     * any clipboard value that is still ours.
     */
    fun lock() {
        if (_locked.value && _accounts.value.isEmpty()) {
            _locked.value = true
            return
        }
        wipeMemory()
        _locked.value = true
    }

    /** Burn all decrypted state out of RAM (lock + 10-strikes path). */
    fun wipeMemory() {
        _accounts.value.forEach { it.wipeSecret() }
        _accounts.value = emptyList() // spec: ViewModel list -> emptyList()
        stopTicker()
        SecurityManager.clearClipboardIfMatches(appContext, lastCopiedValue)
        lastCopiedValue = null
    }

    // ------------------------------------------------------------------ CRUD

    fun addAccount(account: AuraAccount, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            try {
                AccountRepository.upsert(appContext, account)
                if (!_locked.value) {
                    _accounts.value = (_accounts.value + account).sortedWith(
                        compareBy({ it.issuer.lowercase() }, { it.accountName.lowercase() })
                    )
                } else {
                    account.wipeSecret()
                }
                onDone(true)
            } catch (t: Throwable) {
                account.wipeSecret()
                onDone(false)
            }
        }
    }

    fun updateAccount(account: AuraAccount, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            try {
                AccountRepository.upsert(appContext, account)
                if (!_locked.value) {
                    _accounts.value = _accounts.value.map { if (it.id == account.id) account else it }
                        .sortedWith(compareBy({ it.issuer.lowercase() }, { it.accountName.lowercase() }))
                } else {
                    account.wipeSecret()
                }
                onDone(true)
            } catch (t: Throwable) {
                account.wipeSecret()
                onDone(false)
            }
        }
    }

    fun deleteAccount(id: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            try {
                AccountRepository.delete(appContext, id)
                if (!_locked.value) {
                    _accounts.value = _accounts.value.filter { it.id != id }
                }
                onDone(true)
            } catch (t: Throwable) {
                onDone(false)
            }
        }
    }

    fun deleteAllData(onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            try {
                AccountRepository.deleteAll(appContext)
                PinManager.clearPin(appContext)
                wipeMemory()
                onDone(true)
            } catch (t: Throwable) {
                onDone(false)
            }
        }
    }

    fun findAccount(id: String): AuraAccount? = _accounts.value.find { it.id == id }

    // ------------------------------------------------------------------ clipboard

    fun copyCode(account: AuraAccount) {
        val code = account.code() ?: return
        lastCopiedValue = code
        SecurityManager.copySensitive(appContext, "Opra code", code)
        SecurityManager.haptic(appContext)
    }

    fun copySecret(account: AuraAccount) {
        // Transient String copy for the clipboard API; the original CharArray stays live.
        val secret = String(account.secret)
        lastCopiedValue = secret
        SecurityManager.copySensitive(appContext, "Opra secret", secret)
        SecurityManager.haptic(appContext)
    }

    // ------------------------------------------------------------------ lifecycle helpers

    /**
     * Arm the auto-lock suspension. Call immediately before launching a SAF file
     * picker (backup export / import): the picker backgrounds Opra, and this keeps
     * the app unlocked across the detour — and on the way back, instead of demanding
     * the PIN again — as long as the whole detour stayed under
     * [PICKER_SUSPENSION_MAX_MS]. The flag self-expires, so a picker that never
     * actually opened cannot leave auto-lock disabled forever.
     */
    fun suspendAutoLockForPicker() {
        pickerSuspendedAtMs = System.currentTimeMillis()
        pickerAutoLockSuspended = true
    }

    private fun pickerSuspensionActive(): Boolean {
        if (!pickerAutoLockSuspended) return false
        val age = System.currentTimeMillis() - pickerSuspendedAtMs
        return age in 0..PICKER_SUSPENSION_MAX_MS
    }

    /** Called when the activity stops (goes to background). */
    fun onAppBackground() {
        // File-picker detour: stay unlocked (checked against the expiry cap).
        if (pickerSuspensionActive()) return
        val autoLockSeconds = SettingsRepository.settings.value.autoLockSeconds
        if (!SettingsRepository.settings.value.pinLockEnabled) return
        if (autoLockSeconds == 0) {
            lock() // spec default: lock immediately on background
        }
        // For non-zero grace periods, onAppForeground decides based on elapsed time.
    }

    /** Called when the activity starts again. */
    fun onAppForeground(backgroundedAtMs: Long) {
        // Consume the suspension exactly once, whatever happens next.
        val wasSuspendedForPicker = pickerAutoLockSuspended
        pickerAutoLockSuspended = false
        pickerSuspendedAtMs = 0L
        val current = SettingsRepository.settings.value
        if (!current.pinLockEnabled) return
        // Quick round-trip through the file picker: stay unlocked.
        if (wasSuspendedForPicker && backgroundedAtMs > 0 &&
            System.currentTimeMillis() - backgroundedAtMs <= PICKER_SUSPENSION_MAX_MS
        ) {
            return
        }
        val graceMs = current.autoLockSeconds * 1000L
        val elapsed = System.currentTimeMillis() - backgroundedAtMs
        if (backgroundedAtMs > 0 && elapsed >= graceMs) {
            lock()
        }
    }

    override fun onCleared() {
        wipeMemory()
        super.onCleared()
    }
}
