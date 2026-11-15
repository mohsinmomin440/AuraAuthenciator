package com.mohsinmomin440.auraauth.data

import android.content.Context
import com.mohsinmomin440.auraauth.security.EncryptionManager
import com.mohsinmomin440.auraauth.security.SecurityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * The encrypted account vault.
 *
 * STORAGE LAYOUT (defense in depth):
 *  - EncryptedSharedPreferences file (Tink AES-GCM under a Keystore MasterKey) holds a
 *    single JSON document: { "accounts": [ {"id": "...", "env": "iv:ct"}, ... ] }.
 *  - Each account's payload is separately sealed by EncryptionManager as
 *    AES-256-GCM with its own random 12-byte IV, so tampering with any byte of any
 *    entry makes THAT entry fail to decrypt (AEADBadTagException -> dropped), while the
 *    other entries survive.
 *  - Payload JSON contains issuer, accountName, secret, period, digits, algorithm.
 *
 * SECURITY decisions:
 *  - loadAll() decrypts ONLY into caller-provided memory (the ViewModel's list); this
 *    repository keeps no decrypted cache, so a lock (list -> emptyList + wipe) truly
 *    removes all plaintext secrets from the heap.
 *  - Known micro-exposure: org.json materialises payload fields as Strings for a few
 *    microseconds during (de)serialization; they are never logged, copied or cached,
 *    and everything is wiped from the list on lock. Avoiding that entirely would
 *    require a hand-rolled byte-level JSON parser, which adds more risk than it removes.
 *  - All disk I/O happens on Dispatchers.IO.
 */
object AccountRepository {

    private const val VAULT_DOC_KEY = "vault.accounts.v1"

    // ------------------------------------------------------------- serialize

    private fun accountToJson(account: AuraAccount): JSONObject = JSONObject().apply {
        put("issuer", account.issuer)
        put("name", account.accountName)
        put("secret", String(account.secret)) // transient String; never logged or cached
        put("period", account.periodSeconds)
        put("digits", account.digits)
        put("algorithm", account.algorithm)
    }

    private fun accountFromJson(id: String, json: JSONObject): AuraAccount? {
        val secretText = json.optString("secret", "")
        if (!com.mohsinmomin440.auraauth.totp.TotpGenerator.isValidBase32(secretText)) return null
        return AuraAccount(
            id = id,
            issuer = json.optString("issuer", ""),
            accountName = json.optString("name", ""),
            secret = secretText.toCharArray(),
            periodSeconds = json.optInt("period", 30).coerceIn(15, 120),
            digits = json.optInt("digits", 6).coerceIn(6, 8),
            algorithm = json.optString("algorithm", "SHA1"),
        )
    }

    // ------------------------------------------------------------- disk

    private fun readEnvelopes(context: Context): MutableMap<String, String> {
        val doc = SecurityManager.securePrefs(context).getString(VAULT_DOC_KEY, null) ?: return mutableMapOf()
        return try {
            val root = JSONObject(doc)
            val array = root.optJSONArray("accounts") ?: JSONArray()
            val map = mutableMapOf<String, String>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val env = obj.optString("env")
                if (id.isNotBlank() && env.isNotBlank()) map[id] = env
            }
            map
        } catch (t: Throwable) {
            // Corrupt outer doc (should not happen under Tink); start empty, lose nothing readable.
            mutableMapOf()
        }
    }

    private fun writeEnvelopes(context: Context, envelopes: Map<String, String>) {
        val array = JSONArray()
        for ((id, env) in envelopes) {
            array.put(JSONObject().put("id", id).put("env", env))
        }
        val doc = JSONObject().put("accounts", array).toString()
        SecurityManager.securePrefs(context).edit().putString(VAULT_DOC_KEY, doc).apply()
    }

    // ------------------------------------------------------------- api

    /** Decrypt every entry. A tampered/corrupt entry is DROPPED (GCM tag failure), never trusted. */
    suspend fun loadAll(context: Context): List<AuraAccount> = withContext(Dispatchers.IO) {
        val accounts = mutableListOf<AuraAccount>()
        for ((id, env) in readEnvelopes(context)) {
            val plaintext = EncryptionManager.openEntry(context, env) ?: continue
            try {
                val json = JSONObject(String(plaintext))
                accountFromJson(id, json)?.let { accounts.add(it) }
            } catch (t: Throwable) {
                // Entry unreadable -> skip it. Never log content.
            } finally {
                plaintext.fill(0)
            }
        }
        accounts.sortWith(compareBy({ it.issuer.lowercase() }, { it.accountName.lowercase() }))
        accounts
    }

    /** Insert or update one account; only that entry's envelope is re-written. */
    suspend fun upsert(context: Context, account: AuraAccount) = withContext(Dispatchers.IO) {
        val envelopes = readEnvelopes(context)
        val plaintext = accountToJson(account).toString().toByteArray(Charsets.UTF_8)
        try {
            envelopes[account.id] = EncryptionManager.sealEntry(context, plaintext)
            writeEnvelopes(context, envelopes)
        } finally {
            plaintext.fill(0)
        }
    }

    /** Insert many (import). One disk write at the end. */
    suspend fun upsertAll(context: Context, accounts: List<AuraAccount>) = withContext(Dispatchers.IO) {
        val envelopes = readEnvelopes(context)
        for (account in accounts) {
            val plaintext = accountToJson(account).toString().toByteArray(Charsets.UTF_8)
            try {
                envelopes[account.id] = EncryptionManager.sealEntry(context, plaintext)
            } finally {
                plaintext.fill(0)
            }
        }
        writeEnvelopes(context, envelopes)
    }

    suspend fun delete(context: Context, id: String) = withContext(Dispatchers.IO) {
        val envelopes = readEnvelopes(context)
        envelopes.remove(id)
        writeEnvelopes(context, envelopes)
    }

    /** Nuke the vault (Delete All Data). The caller separately clears the PIN + settings. */
    suspend fun deleteAll(context: Context) = withContext(Dispatchers.IO) {
        SecurityManager.securePrefs(context).edit().remove(VAULT_DOC_KEY).apply()
    }

    /** Snapshot of decrypted accounts for the export flow (caller must wipe returned secrets). */
    suspend fun exportSnapshot(context: Context): List<AuraAccount> = loadAll(context)
}
