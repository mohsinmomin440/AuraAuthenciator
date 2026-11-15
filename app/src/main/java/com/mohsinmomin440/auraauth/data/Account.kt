package com.mohsinmomin440.auraauth.data

import android.net.Uri
import com.mohsinmomin440.auraauth.totp.TotpGenerator
import java.util.UUID

/**
 * A single TOTP account. The secret lives in a CharArray so it can be WIPED from RAM
 * when the app locks (see AuraViewModel.lock) — secrets as Strings could never be
 * reliably zeroed.
 */
data class AuraAccount(
    val id: String,
    val issuer: String,
    val accountName: String,
    val secret: CharArray,
    val periodSeconds: Int = TotpGenerator.DEFAULT_PERIOD_SECONDS,
    val digits: Int = TotpGenerator.DEFAULT_DIGITS,
    val algorithm: String = "SHA1",
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AuraAccount) return false
        return id == other.id &&
            issuer == other.issuer &&
            accountName == other.accountName &&
            secret.contentEquals(other.secret) &&
            periodSeconds == other.periodSeconds &&
            digits == other.digits &&
            algorithm == other.algorithm
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + issuer.hashCode()
        result = 31 * result + accountName.hashCode()
        result = 31 * result + secret.contentHashCode()
        result = 31 * result + periodSeconds
        result = 31 * result + digits
        result = 31 * result + algorithm.hashCode()
        return result
    }

    /** Current 6-digit code from the DEVICE clock, or null if the secret is invalid. */
    fun code(unixSeconds: Long = System.currentTimeMillis() / 1000L): String? =
        TotpGenerator.generateCode(
            secret = secret,
            periodSeconds = periodSeconds,
            digits = digits,
            algorithm = algorithm,
            unixSeconds = unixSeconds,
        )

    /** Seconds left in this code's cycle. */
    fun secondsRemaining(nowMillis: Long = System.currentTimeMillis()): Long =
        TotpGenerator.secondsRemaining(periodSeconds, nowMillis)

    /** Burn the secret characters out of RAM. */
    fun wipeSecret() {
        secret.fill('0')
    }

    fun displayName(): String = if (accountName.isBlank()) issuer else accountName

    companion object {
        fun newId(): String = UUID.randomUUID().toString()

        /**
         * Parse an otpauth://totp/ URI (Google Authenticator format):
         *   otpauth://totp/ISSUER:NAME?secret=BASE32&issuer=ISSUER&period=30&digits=6&algorithm=SHA1
         *
         * Returns null for anything that is not a usable TOTP key — Opra never stores a
         * secret it cannot generate codes from.
         */
        fun parseOtpAuthUri(rawUri: String): AuraAccount? {
            if (rawUri.isBlank()) return null
            val uri = try {
                Uri.parse(rawUri.trim())
            } catch (t: Throwable) {
                return null
            }
            if (!uri.scheme.equals("otpauth", ignoreCase = true)) return null
            if (!uri.host.equals("totp", ignoreCase = true)) return null // HOTP not supported

            val secretText = uri.getQueryParameter("secret")?.trim().orEmpty()
            if (!TotpGenerator.isValidBase32(secretText)) return null

            // Label: "Issuer:Name" or just "Name" (both parts are URL-encoded by producers).
            val label = uri.path?.removePrefix("/").orEmpty()
            var issuer = ""
            var name = label
            val colon = label.indexOf(':')
            if (colon > 0 && colon < label.length - 1) {
                issuer = label.substring(0, colon).trim()
                name = label.substring(colon + 1).trim()
            }

            // The explicit issuer parameter wins over the label prefix (per RFC 6238 usage).
            uri.getQueryParameter("issuer")?.takeIf { it.isNotBlank() }?.let { issuer = it.trim() }

            val period = uri.getQueryParameter("period")?.toIntOrNull()
                ?.coerceIn(15, 120) ?: TotpGenerator.DEFAULT_PERIOD_SECONDS
            val digits = uri.getQueryParameter("digits")?.toIntOrNull()
                ?.coerceIn(6, 8) ?: TotpGenerator.DEFAULT_DIGITS
            val algorithmRaw = uri.getQueryParameter("algorithm").orEmpty()
            val algorithm = when (algorithmRaw.uppercase()) {
                "SHA1", "" -> "SHA1"
                "SHA256" -> "SHA256"
                "SHA512" -> "SHA512"
                else -> "SHA1"
            }

            val finalName = name.ifBlank { issuer }
            if (issuer.isBlank() && finalName.isBlank()) return null

            return AuraAccount(
                id = newId(),
                issuer = issuer.ifBlank { finalName },
                accountName = finalName,
                secret = secretText.toCharArray(),
                periodSeconds = period,
                digits = digits,
                algorithm = algorithm,
            )
        }
    }
}


typealias OpraAccount = AuraAccount
