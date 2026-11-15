package com.mohsinmomin440.auraauth.security

import android.content.Context

/**
 * Per-entry encryption for the TOTP vault.
 *
 * Each account is sealed individually:
 *   envelope = base64(12-byte random IV) : base64(AES-256-GCM ciphertext + 128-bit tag)
 *
 * SECURITY properties:
 *  - 256-bit key generated inside AndroidKeyStore (StrongBox when available, TEE otherwise);
 *    the key material never leaves secure hardware.
 *  - A fresh 12-byte random IV per entry per write (Keystore `randomizedEncryptionRequired`).
 *  - GCM tag verification: flipping even ONE bit of a stored envelope makes decryption
 *    throw AEADBadTagException, which surfaces as `null` — never as silently-corrupted data.
 *  - The envelopes themselves live inside EncryptedSharedPreferences, so the storage is
 *    double-encrypted (Tink AES-GCM under the MasterKey, plus this per-entry layer).
 */
object EncryptionManager {

    /** Seal [plaintext]; returns the "iv:ct" envelope string. */
    fun sealEntry(context: Context, plaintext: ByteArray): String =
        SecurityManager.encryptWithKey(context, SecurityManager.KEY_ALIAS_VAULT, plaintext)

    /** Open an envelope; returns null when the tag check fails (tamper / corruption). */
    fun openEntry(context: Context, envelope: String): ByteArray? =
        SecurityManager.decryptWithKey(context, SecurityManager.KEY_ALIAS_VAULT, envelope)
}
