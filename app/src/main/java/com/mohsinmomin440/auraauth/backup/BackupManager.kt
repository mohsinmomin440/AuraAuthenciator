package com.mohsinmomin440.auraauth.backup

import android.content.Context
import androidx.security.crypto.EncryptedFile
import androidx.security.crypto.MasterKey
import com.mohsinmomin440.auraauth.data.AuraAccount
import com.mohsinmomin440.auraauth.security.SecurityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-protected encrypted backups (.opra files).
 *
 * FILE FORMAT (magic + salt + iv + ciphertext, AES-256-GCM):
 *   bytes 0..4   : "OPRA1"      (format/version marker)
 *   bytes 5..20  : 16-byte KDF salt
 *   bytes 21..32 : 12-byte random IV
 *   bytes 33..   : ciphertext + 128-bit GCM tag
 *
 * SECURITY decisions:
 *  - The key is derived from the USER'S password with PBKDF2-HMAC-SHA256, 300,000
 *    iterations (OWASP-recommended ballpark for SHA-256) and a random 16-byte salt.
 *    The password is never stored anywhere; losing it means losing the backup — by design.
 *  - AES-256-GCM: any tampering with the file (or wrong password) fails tag verification
 *    and the import is rejected — corrupted backups never produce garbage secrets.
 *  - While the backup bytes are staged inside the app sandbox before the user chooses a
 *    destination, they sit in an EncryptedFile (androidx security-crypto) so the file at
 *    rest is double-protected: password AES-GCM inside, device-MasterKey AES-GCM outside.
 *  - Backups are the ONLY place a secret legitimately leaves the vault, through a SAF
 *    stream the user picks. There is no INTERNET permission, so "export" can never
 *    leave the device except into a file the user explicitly chose.
 */
object BackupManager {

    private const val MAGIC = "AURA1"
    private const val LEGACY_MAGIC = "OPRA1"
    private const val PBKDF2_ITERATIONS = 300_000
    private const val KEY_BITS = 256
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val STAGING_FILE = "aura_export_staging"

    // ------------------------------------------------------------ payload

    private fun payloadToJson(accounts: List<AuraAccount>): ByteArray {
        val array = JSONArray()
        for (account in accounts) {
            array.put(
                JSONObject()
                    .put("issuer", account.issuer)
                    .put("name", account.accountName)
                    .put("secret", String(account.secret)) // transient; wiped in caller's list
                    .put("period", account.periodSeconds)
                    .put("digits", account.digits)
                    .put("algorithm", account.algorithm)
            )
        }
        return JSONObject()
            .put("version", 1)
            .put("exportedAt", System.currentTimeMillis())
            .put("accounts", array)
            .toString()
            .toByteArray(Charsets.UTF_8)
    }

    private fun payloadFromJson(plaintext: ByteArray): List<AuraAccount> {
        val root = JSONObject(String(plaintext))
        val array = root.optJSONArray("accounts") ?: JSONArray()
        val accounts = mutableListOf<AuraAccount>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val secretText = obj.optString("secret", "")
            if (!com.mohsinmomin440.auraauth.totp.TotpGenerator.isValidBase32(secretText)) continue
            accounts.add(
                AuraAccount(
                    id = AuraAccount.newId(),
                    issuer = obj.optString("issuer", ""),
                    accountName = obj.optString("name", ""),
                    secret = secretText.toCharArray(),
                    periodSeconds = obj.optInt("period", 30).coerceIn(15, 120),
                    digits = obj.optInt("digits", 6).coerceIn(6, 8),
                    algorithm = obj.optString("algorithm", "SHA1"),
                )
            )
        }
        return accounts
    }

    // ------------------------------------------------------------ crypto

    private fun deriveKey(password: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password, salt, PBKDF2_ITERATIONS, KEY_BITS)
        try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            return factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /** Build the full .opra byte payload. Returns null on failure. */
    fun buildBackupBytes(context: Context, accounts: List<AuraAccount>, password: CharArray): ByteArray? {
        val payload = payloadToJson(accounts)
        try {
            val salt = ByteArray(SALT_LEN).also { SecureRandom().nextBytes(it) }
            val key = deriveKey(password, salt)
            var result: ByteArray? = null
            key.use { k ->
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(k, "AES"))
                val iv = cipher.iv
                require(iv.size == IV_LEN) { "unexpected IV length" }
                val cipherText = cipher.doFinal(payload)
                val out = ByteArrayOutputStream(MAGIC.length + SALT_LEN + IV_LEN + cipherText.size)
                out.write(MAGIC.toByteArray(Charsets.US_ASCII))
                out.write(salt)
                out.write(iv)
                out.write(cipherText)
                result = out.toByteArray()
            }
            return result
        } catch (t: Throwable) {
            return null
        } finally {
            payload.fill(0)
        }
}

    /** Parse + decrypt a .opra payload. Wrong password / tampering => null. */
    fun parseBackupBytes(bytes: ByteArray, password: CharArray): List<AuraAccount>? {
        try {
            val magicLen = MAGIC.length
            if (bytes.size < magicLen + SALT_LEN + IV_LEN + 16) return null
            val magic = String(bytes, 0, magicLen, Charsets.US_ASCII)
            if (magic != MAGIC && magic != LEGACY_MAGIC) return null
            val salt = bytes.copyOfRange(magicLen, magicLen + SALT_LEN)
            val iv = bytes.copyOfRange(magicLen + SALT_LEN, magicLen + SALT_LEN + IV_LEN)
            val cipherText = bytes.copyOfRange(magicLen + SALT_LEN + IV_LEN, bytes.size)
            val key = deriveKey(password, salt)
            var result: List<AuraAccount>? = null
            key.use { k ->
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(k, "AES"), GCMParameterSpec(128, iv))
                val plaintext = cipher.doFinal(cipherText) // AEADBadTagException on tamper/wrong pw
                result = payloadFromJson(plaintext)
                plaintext.fill(0)
            }
            return result
        } catch (t: Throwable) {
            return null
        }
    }

    // ------------------------------------------------------------ staging (EncryptedFile)

    private fun stagedEncryptedFile(context: Context): EncryptedFile {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        val file = File(context.cacheDir, STAGING_FILE)
        if (file.exists()) file.delete()
        return EncryptedFile.Builder(
            context,
            file,
            masterKey,
            EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB
        ).build()
    }

    /**
     * Stage the backup inside an EncryptedFile and hand the caller the DECRYPTED input
     * stream to copy into its destination (a SAF output stream the user selected).
     * The staging file is securely zeroed afterwards.
     */
    suspend fun exportThroughStaging(
        context: Context,
        backupBytes: ByteArray,
        destination: (java.io.InputStream) -> Unit,
    ): Boolean = withContext(Dispatchers.IO) {
        var stagingFile: File? = null
        try {
            val encrypted = stagedEncryptedFile(context)
            stagingFile = File(context.cacheDir, STAGING_FILE)
            encrypted.openFileOutput().use { it.write(backupBytes) }
            encrypted.openFileInput().use { input ->
                destination(input)
            }
            true
        } catch (t: Throwable) {
            false
        } finally {
            stagingFile?.let { SecurityManager.secureDelete(it) }
        }
    }

    /** Read a .opra file from a SAF input stream (small files, so in-memory is fine). */
    suspend fun readBackupBytes(input: java.io.InputStream): ByteArray? = withContext(Dispatchers.IO) {
        try {
            input.use { stream ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            }
        } catch (t: Throwable) {
            null
        }
    }
}

private inline fun ByteArray.use(block: (ByteArray) -> Unit) {
    try {
        block(this)
    } finally {
        fill(0)
    }
}


