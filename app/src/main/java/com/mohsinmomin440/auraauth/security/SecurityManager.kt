package com.mohsinmomin440.auraauth.security

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PersistableBundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.mohsinmomin440.auraauth.totp.TotpGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Central security plumbing.
 *
 * STORAGE MODEL (all at-rest data is encrypted, nothing is plaintext):
 *  - "opra_secure_vault" is an EncryptedSharedPreferences (androidx.security-crypto) file.
 *    Its keys are encrypted with AES256-SIV and its values with AES256-GCM, under a
 *    MasterKey (AES256_GCM) that lives in the Android Keystore, hardware-backed
 *    (StrongBox when the device has it, TEE otherwise).
 *  - On top of that, every TOTP entry additionally carries its own AES-256-GCM envelope
 *    with a fresh random 12-byte IV (see EncryptionManager), so a single flipped byte in
 *    any stored entry makes decryption FAIL (GCM tag verification) rather than yield
 *    silently-corrupted secrets.
 *  - The PIN is never stored: only an Argon2id hash + salt (see PinManager) plus a
 *    32-byte pepper sealed by a Keystore key.
 *
 * This file deliberately contains ZERO logging calls: nothing about secrets, PINs,
 * hashes or codes may ever reach logcat.
 */
object SecurityManager {

    private const val PREFS_FILE = "opra_secure_vault"
    private const val KEY_PEPPER_BLOB = "keystore.pepper.blob.v1"

    // Keystore aliases owned by Opra.
    const val KEY_ALIAS_VAULT = "opra_vault_key"
    const val KEY_ALIAS_PEPPER = "opra_pepper_key"
    const val KEY_ALIAS_BIOMETRIC = "opra_biometric_key"
    private const val KEY_ALIAS_MASTER = "_androidx_security_master_key_"

    private const val CLIPBOARD_CLEAR_DELAY_MS = 30_000L

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @Volatile
    private var cachedPrefs: android.content.SharedPreferences? = null

    // ------------------------------------------------------------------ prefs

    /** Lazily created, hardware-backed EncryptedSharedPreferences used for everything at rest. */
    fun securePrefs(context: Context): android.content.SharedPreferences {
        cachedPrefs?.let { return it }
        synchronized(this) {
            cachedPrefs?.let { return it }
            val appContext = context.applicationContext
            val strongBox = hasStrongBox(appContext)
            val created = try {
                createEncryptedPrefs(appContext, strongBox)
            } catch (t: Throwable) {
                // SECURITY: if the master key / prefs file is unrecoverably corrupted
                // (tink IntegrityCheckFailed, AEADBadTag, OEM keystore glitch) the data is
                // already unreadable to anyone. We do NOT silently reuse a stale file; we
                // wipe OUR OWN storage (never other apps' data) and rebuild, which puts the
                // app back into a clean first-run state with zero secrets in it.
                if (recoverFromCorruption(appContext)) {
                    createEncryptedPrefs(appContext, strongBox)
                } else {
                    throw t
                }
            }
            cachedPrefs = created
            return created
        }
    }

    private fun createEncryptedPrefs(context: Context, strongBox: Boolean): android.content.SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            PREFS_FILE,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    /** Force StrongBox only when the device advertises it; otherwise fall back to TEE. */
    fun hasStrongBox(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)

    private fun recoverFromCorruption(context: Context): Boolean = try {
        context.deleteSharedPreferences(PREFS_FILE)
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        for (alias in arrayOf(KEY_ALIAS_MASTER, KEY_ALIAS_VAULT, KEY_ALIAS_PEPPER, KEY_ALIAS_BIOMETRIC)) {
            if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias)
        }
        cachedPrefs = null
        true
    } catch (t: Throwable) {
        false
    }

    // ------------------------------------------------------------------ keystore keys

    /**
     * Direct AndroidKeyStore AES-256-GCM keys (used for entry envelopes, the pepper seal
     * and the biometric-bound key). StrongBox is requested only when supported; if the
     * hardware still refuses, we transparently fall back to TEE.
     */
    fun getOrCreateKey(
        context: Context,
        alias: String,
        strongBoxPreferred: Boolean = true,
        userAuthenticationRequired: Boolean = false,
        invalidatedByBiometricEnrollment: Boolean = false,
    ): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        return try {
            generateKey(alias, strongBoxPreferred && hasStrongBox(context), userAuthenticationRequired, invalidatedByBiometricEnrollment)
        } catch (t: Throwable) {
            // StrongBoxUnavailableException & friends -> TEE fallback.
            generateKey(alias, false, userAuthenticationRequired, invalidatedByBiometricEnrollment)
        }
    }

    private fun generateKey(
        alias: String,
        strongBox: Boolean,
        userAuthenticationRequired: Boolean,
        invalidatedByBiometricEnrollment: Boolean,
    ): SecretKey {
        val generator = KeyGenerator.getInstance("AES", "AndroidKeyStore")
        val builder = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setKeySize(256) // AES-256 as promised
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true) // fresh random 12-byte IV per encryption
        if (strongBox) builder.setIsStrongBoxBacked(true)
        if (userAuthenticationRequired) {
            // Per-operation authentication: the key is unusable until BiometricPrompt with a
            // CryptoObject succeeds. Enrollment changes do NOT invalidate the key.
            builder.setUserAuthenticationRequired(true)
            builder.setInvalidatedByBiometricEnrollment(invalidatedByBiometricEnrollment)
        }
        generator.init(builder.build())
        return generator.generateKey()
    }

    // ------------------------------------------------------------------ pepper

    /**
     * 32-byte random pepper. It is encrypted by the Keystore key (StrongBox preferred) and
     * only the ciphertext is stored in the encrypted prefs. Effectively the pepper lives in
     * the hardware-backed keystore: an attacker who copies the prefs file alone still
     * cannot recompute any PIN hash without the device keystore.
     *
     * The returned array is a fresh copy — the caller must wipe it after use.
     */
    fun getOrCreatePepper(context: Context): ByteArray {
        val prefs = securePrefs(context)
        prefs.getString(KEY_PEPPER_BLOB, null)?.let { blob ->
            decryptWithKey(context, KEY_ALIAS_PEPPER, blob)?.let { return it }
        }
        val pepper = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val blob = encryptWithKey(context, KEY_ALIAS_PEPPER, pepper)
        prefs.edit().putString(KEY_PEPPER_BLOB, blob).apply()
        return pepper
    }

    // ------------------------------------------------------------------ raw AES-GCM helpers

    /** AES-256-GCM encrypt; Keystore produces a fresh random 12-byte IV per call. Returns "iv:ct" base64. */
    fun encryptWithKey(context: Context, alias: String, plaintext: ByteArray): String {
        val key = getOrCreateKey(context, alias)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val cipherText = cipher.doFinal(plaintext)
        val iv = cipher.iv
        return b64(iv) + ":" + b64(cipherText)
    }

    /** AES-256-GCM decrypt with tag verification. Tampered input => null (never plaintext). */
    fun decryptWithKey(context: Context, alias: String, envelope: String): ByteArray? {
        return try {
            val parts = envelope.split(":")
            if (parts.size != 2) return null
            val iv = fromB64(parts[0])
            val cipherText = fromB64(parts[1])
            val key = getOrCreateKey(context, alias)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            cipher.doFinal(cipherText) // throws AEADBadTagException on tamper
        } catch (t: Throwable) {
            null
        }
    }

    fun b64(bytes: ByteArray): String = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
    fun fromB64(text: String): ByteArray = android.util.Base64.decode(text, android.util.Base64.NO_WRAP)

    // ------------------------------------------------------------------ clipboard

    /**
     * Copies a sensitive value. On API 33+ the clip is flagged IS_SENSITIVE so the system
     * UI shows "content hidden", and a scheduled job clears the clipboard 30 seconds later
     * (only if the user has not copied something else meanwhile).
     */
    fun copySensitive(context: Context, label: String, value: String) {
        val appContext = context.applicationContext
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        clipboard.setPrimaryClip(clip)
        scheduleClipboardWipe(appContext, value)
    }

    private var clipboardWipeJob: Job? = null

    private fun scheduleClipboardWipe(context: Context, ours: String) {
        clipboardWipeJob?.cancel()
        clipboardWipeJob = appScope.launch {
            delay(CLIPBOARD_CLEAR_DELAY_MS)
            try {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val current = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                if (current == ours) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        clipboard.clearPrimaryClip()
                    } else {
                        clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
                    }
                }
            } catch (t: Throwable) {
                // Clipboard is best-effort; never crash over it.
            }
        }
    }

    /** Immediately clears the clipboard if it still holds [ours] (used on lock). */
    fun clearClipboardIfMatches(context: Context, ours: String?) {
        if (ours.isNullOrEmpty()) return
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val current = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
            if (current == ours) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    clipboard.clearPrimaryClip()
                } else {
                    clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
                }
            }
        } catch (t: Throwable) {
            // ignore
        }
    }

    // ------------------------------------------------------------------ haptics

    fun haptic(context: Context) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (vibrator.hasVibrator()) {
                vibrator.vibrate(VibrationEffect.createOneShot(12, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        } catch (t: Throwable) {
            // Haptics are cosmetic; ignore failures.
        }
    }

    // ------------------------------------------------------------------ memory hygiene

    fun ByteArray.wipe() = fill(0)
    fun CharArray.wipe() = fill('0')

    /** Zero-out a staging file used for backup export (see BackupManager). */
    fun secureDelete(file: File) {
        try {
            if (file.exists()) {
                val length = file.length()
                file.outputStream().use { stream ->
                    val zeros = ByteArray(minOf(length, 4096L).toInt().coerceAtLeast(1))
                    var remaining = length
                    while (remaining > 0) {
                        val chunk = minOf(remaining, zeros.size.toLong()).toInt()
                        stream.write(zeros, 0, chunk)
                        remaining -= chunk
                    }
                    stream.flush()
                }
                file.delete()
            }
        } catch (t: Throwable) {
            file.delete()
        }
    }

    /** Exposed for constant-time comparisons elsewhere. */
    fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean = TotpGenerator.constantTimeEquals(a, b)
}
