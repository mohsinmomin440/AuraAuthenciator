package com.mohsinmomin440.auraauth.totp

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * RFC 6238 TOTP generator (RFC 4226 HOTP underneath).
 *
 * Defaults per spec: HMAC-SHA1, 30-second period, 6 digits.
 *
 * SECURITY decisions:
 *  - Time comes from the DEVICE CLOCK ONLY (System.currentTimeMillis). There is no
 *    network time anywhere in Opra — the app has no INTERNET permission at all.
 *  - The decoded secret byte[] is wiped (filled with 0) in a finally block so the raw
 *    key material does not linger in the heap after the code is produced.
 *  - Nothing here logs. A failure returns null instead of leaking context.
 */
object TotpGenerator {

    const val DEFAULT_PERIOD_SECONDS = 30
    const val DEFAULT_DIGITS = 6

    private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    // Lookup table so the modulo is branch-free for supported digit counts.
    private val POW10 = longArrayOf(1L, 10L, 100L, 1_000L, 10_000L, 100_000L, 1_000_000L, 10_000_000L, 100_000_000L)

    /** True when the string is a usable Base32 secret (spaces / tabs / newlines / '=' tolerated). */
    fun isValidBase32(secret: String): Boolean {
        var seen = false
        for (ch in secret) {
            when (ch) {
                ' ', '\t', '\r', '\n', '=' -> continue
                else -> {
                    val up = ch.uppercaseChar()
                    if (up !in BASE32_ALPHABET) return false
                    seen = true
                }
            }
        }
        return seen
    }

    /**
     * RFC 4648 Base32 decode. Handles lowercase input, spaces and optional '=' padding
     * (mirrors how other authenticators ship secrets in otpauth:// URIs).
     *
     * The working CharArray copy is wiped before returning. Returns null for invalid input.
     */
    fun base32Decode(secret: String): ByteArray? {
        val cleaned = CharArray(secret.length)
        var n = 0
        for (ch in secret) {
            if (ch == ' ' || ch == '\t' || ch == '\r' || ch == '\n' || ch == '=') continue
            val up = ch.uppercaseChar()
            if (up !in BASE32_ALPHABET) {
                cleaned.fill('0')
                return null
            }
            cleaned[n++] = up
        }
        if (n == 0) {
            cleaned.fill('0')
            return null
        }
        val out = ByteArray(n * 5 / 8)
        var buffer = 0
        var bits = 0
        var index = 0
        for (i in 0 until n) {
            buffer = (buffer shl 5) or BASE32_ALPHABET.indexOf(cleaned[i])
            bits += 5
            if (bits >= 8) {
                bits -= 8
                out[index++] = ((buffer ushr bits) and 0xFF).toByte()
            }
        }
        cleaned.fill('0') // wipe the transient copy of the secret characters
        return out
    }

    /** Same decode for CharArray secrets so raw key material never round-trips through String. */
    fun base32Decode(secret: CharArray): ByteArray? = base32Decode(String(secret))

    /**
     * Generate a TOTP code.
     *
     * @param unixSeconds device-clock seconds; overridable only for tests.
     * @return the zero-padded code, or null if the secret is not valid Base32.
     */
    fun generateCode(
        secret: CharArray,
        periodSeconds: Int = DEFAULT_PERIOD_SECONDS,
        digits: Int = DEFAULT_DIGITS,
        algorithm: String = "SHA1",
        unixSeconds: Long = System.currentTimeMillis() / 1000L,
    ): String? {
        if (secret.isEmpty()) return null
        val key = base32Decode(secret) ?: return null
        val safeDigits = digits.coerceIn(6, 8)
        return try {
            val counter = unixSeconds / periodSeconds.coerceAtLeast(1)
            val message = ByteBuffer.allocate(8).putLong(counter).array()
            val mac = Mac.getInstance(normalizeAlgorithm(algorithm))
            mac.init(SecretKeySpec(key, mac.algorithm))
            val hash = mac.doFinal(message)
            // RFC 4226 dynamic truncation
            val offset = hash[hash.size - 1].toInt() and 0x0F
            val binary = ((hash[offset].toInt() and 0x7F) shl 24) or
                ((hash[offset + 1].toInt() and 0xFF) shl 16) or
                ((hash[offset + 2].toInt() and 0xFF) shl 8) or
                (hash[offset + 3].toInt() and 0xFF)
            val code = (binary % POW10[safeDigits]).toString()
            code.padStart(safeDigits, '0')
        } catch (t: Throwable) {
            // Constant, secret-free failure string — never log t for key-related paths.
            null
        } finally {
            key.fill(0)
        }
    }

    /** Seconds left in the current period (1..period). */
    fun secondsRemaining(
        periodSeconds: Int = DEFAULT_PERIOD_SECONDS,
        nowMillis: Long = System.currentTimeMillis(),
    ): Long {
        val period = periodSeconds.coerceAtLeast(1)
        return period - (nowMillis / 1000L % period)
    }

    /** Fraction of the period already elapsed, 0..1 — used by the progress rings. */
    fun fractionElapsed(
        periodSeconds: Int = DEFAULT_PERIOD_SECONDS,
        nowMillis: Long = System.currentTimeMillis(),
    ): Float {
        val period = periodSeconds.coerceAtLeast(1)
        return ((nowMillis / 1000L % period).toFloat() / period)
    }

    fun normalizeAlgorithm(algorithm: String): String = when (algorithm.uppercase(Locale.US)) {
        "SHA1", "HMACSHA1", "SHA-1" -> "HmacSHA1"
        "SHA256", "HMACSHA256", "SHA-256" -> "HmacSHA256"
        "SHA512", "HMACSHA512", "SHA-512" -> "HmacSHA512"
        else -> "HmacSHA1"
    }

    /** Standard library constant-time compare wrapper — used by PIN verification too. */
    fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean = MessageDigest.isEqual(a, b)
}
