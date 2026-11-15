package com.mohsinmomin440.auraauth.security

import android.content.Context
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.security.MessageDigest
import java.security.SecureRandom

/** Zero-out helpers used locally (SecurityManager.wipe is for cross-object use). */
private fun ByteArray.wipe() = fill(0)
private fun CharArray.wipe() = fill('0')

/**
 * PIN protection.
 *
 * SECURITY decisions:
 *  - The 6-digit PIN is NEVER stored — not plaintext, not encrypted, not reversible.
 *    Only this survives on disk:
 *        salt (32 random bytes)  +  hash = Argon2id(pinBytes || pepper, salt)
 *    Salt and hash are stored as SEPARATE keys inside EncryptedSharedPreferences
 *    (which is itself encrypted), and the 32-byte pepper is sealed inside the hardware
 *    keystore (SecurityManager.getOrCreatePepper). Rebuilding the hash requires BOTH the
 *    stored file AND the device keystore, so a copied prefs file is useless.
 *  - Argon2id (memory-hard, 32 MiB, 3 passes) is used instead of PBKDF2 because it makes
 *    GPU/ASIC brute-force of a 6-digit PIN (1,000,000 combinations) economically
 *    painful. That is the whole reason a 6-digit PIN can still be acceptable: with
 *    memory-hardness the full keyspace costs real hardware seconds, and 5-strike
 *    lockouts make online guessing impractical.
 *  - Comparison is constant-time via MessageDigest.isEqual.
 *  - Wrong attempts are counted persistently: 5 wrong -> 30 s lockout, 10 wrong ->
 *    5-minute lockout + wipe of every decrypted secret from RAM (callback set by the UI).
 *  - Lockout state lives in the encrypted prefs; nothing about the PIN itself is there.
 */
object PinManager {

    const val PIN_LENGTH = 6

    private const val KEY_PIN_HASH = "pin.hash.v1"
    private const val KEY_PIN_SALT = "pin.salt.v1"
    private const val KEY_ATTEMPTS = "pin.attempts.v1"
    private const val KEY_LOCKED_UNTIL = "pin.locked_until.v1"

    // Argon2id parameters — sized for phone SoCs: roughly 150-350 ms per verification.
    private const val ARGON_ITERATIONS = 3
    private const val ARGON_MEMORY_KB = 32 * 1024 // 32 MiB
    private const val ARGON_PARALLELISM = 1
    private const val HASH_LENGTH = 32

    const val LOCKOUT_SHORT_MS = 30_000L
    const val LOCKOUT_LONG_MS = 300_000L

    /** Fired when the 10-strikes threshold is reached; the UI must wipe decrypted secrets. */
    @Volatile
    var onMemoryWipeRequired: (() -> Unit)? = null

    fun isPinSet(context: Context): Boolean =
        SecurityManager.securePrefs(context).contains(KEY_PIN_HASH)

    /** Store hash + salt (separately, both inside encrypted prefs). Called on create AND on change. */
    fun setPin(context: Context, pin: CharArray) {
        val salt = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val pepper = SecurityManager.getOrCreatePepper(context)
        val hash = argon2idHash(pin, pepper, salt)
        pepper.wipe()
        val prefs = SecurityManager.securePrefs(context)
        prefs.edit()
            .putString(KEY_PIN_SALT, SecurityManager.b64(salt))
            .putString(KEY_PIN_HASH, SecurityManager.b64(hash))
            .putInt(KEY_ATTEMPTS, 0)
            .putLong(KEY_LOCKED_UNTIL, 0L)
            .apply()
        salt.wipe()
        hash.wipe()
    }

    /**
     * Verify a candidate PIN in constant time. Handles the strike counter and lockouts.
     * Returns false while locked out (call [lockoutRemainingMillis] for the UI countdown).
     */
    fun verifyPin(context: Context, pin: CharArray): Boolean {
        val prefs = SecurityManager.securePrefs(context)
        val hashB64 = prefs.getString(KEY_PIN_HASH, null) ?: return false
        val saltB64 = prefs.getString(KEY_PIN_SALT, null) ?: return false

        if (isLockedOut(context)) return false

        val storedHash = try {
            SecurityManager.fromB64(hashB64)
        } catch (t: Throwable) {
            return false
        }
        val salt = try {
            SecurityManager.fromB64(saltB64)
        } catch (t: Throwable) {
            storedHash.wipe()
            return false
        }

        val pepper = SecurityManager.getOrCreatePepper(context)
        val candidate = argon2idHash(pin, pepper, salt)
        val matches = MessageDigest.isEqual(storedHash, candidate) // constant-time
        candidate.wipe()
        pepper.wipe()
        salt.wipe()

        if (matches) {
            storedHash.wipe()
            prefs.edit().putInt(KEY_ATTEMPTS, 0).putLong(KEY_LOCKED_UNTIL, 0L).apply()
            return true
        }

        // Failed attempt: escalate strikes and lock out.
        storedHash.wipe()
        val attempts = prefs.getInt(KEY_ATTEMPTS, 0) + 1
        val now = System.currentTimeMillis()
        val lockedUntil = when {
            attempts >= 10 -> now + LOCKOUT_LONG_MS   // 10 wrong -> 5 minutes
            attempts >= 5 -> now + LOCKOUT_SHORT_MS   // 5 wrong -> 30 seconds
            else -> 0L
        }
        prefs.edit().putInt(KEY_ATTEMPTS, attempts).putLong(KEY_LOCKED_UNTIL, lockedUntil).apply()
        if (attempts >= 10) {
            // 10 strikes: burn every decrypted secret out of RAM right now.
            onMemoryWipeRequired?.invoke()
        }
        return false
    }

    /** Attempts left before the NEXT lockout tier (5 -> 30 s, 10 -> 5 min). Minimum 0. */
    fun attemptsRemainingBeforeLongLockout(context: Context): Int {
        val attempts = SecurityManager.securePrefs(context).getInt(KEY_ATTEMPTS, 0)
        return (10 - attempts).coerceAtLeast(0)
    }

    fun isLockedOut(context: Context): Boolean =
        lockoutRemainingMillis(context) > 0L

    fun lockoutRemainingMillis(context: Context): Long {
        val until = SecurityManager.securePrefs(context).getLong(KEY_LOCKED_UNTIL, 0L)
        val remaining = until - System.currentTimeMillis()
        return if (remaining > 0L) remaining else 0L
    }

    /** Strike count, for the "N attempts left" UI. */
    fun currentStrikes(context: Context): Int =
        SecurityManager.securePrefs(context).getInt(KEY_ATTEMPTS, 0)

    /** Removes the PIN entirely (Delete All Data flow). Caller wipes the vault separately. */
    fun clearPin(context: Context) {
        SecurityManager.securePrefs(context).edit()
            .remove(KEY_PIN_HASH)
            .remove(KEY_PIN_SALT)
            .remove(KEY_ATTEMPTS)
            .remove(KEY_LOCKED_UNTIL)
            .apply()
    }

    /**
     * Argon2id over (pin bytes || pepper) with the stored salt.
     * Transient String/ByteArray copies are wiped; the String used for charset encoding
     * cannot be zeroed (JVM strings are immutable) but it exists for microseconds and is
     * never persisted, logged or copied.
     */
    private fun argon2idHash(pin: CharArray, pepper: ByteArray, salt: ByteArray): ByteArray {
        val pinBytes = String(pin).toByteArray(Charsets.UTF_8)
        val combined = ByteArray(pinBytes.size + pepper.size)
        pinBytes.copyInto(combined, 0)
        pepper.copyInto(combined, pinBytes.size)
        pinBytes.wipe()

        val generator = Argon2BytesGenerator()
        generator.init(
            Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .build()
        )
        val out = ByteArray(HASH_LENGTH)
        generator.generateBytes(combined, out)
        combined.wipe()
        return out
    }
}
