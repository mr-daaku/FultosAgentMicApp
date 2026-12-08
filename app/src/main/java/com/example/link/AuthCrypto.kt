package com.example.link

import java.nio.charset.StandardCharsets
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Pairing key normalization, formatting, validation, and HMAC-SHA256 handshake auth.
 */
object AuthCrypto {
    private const val CROCKFORD_ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private val CROCKFORD_SET = CROCKFORD_ALPHABET.toSet()
    const val KEY_LENGTH = 12

    fun normalizeKey(raw: String): String {
        val sb = StringBuilder(KEY_LENGTH)
        for (ch in raw.uppercase()) {
            when (ch) {
                ' ', '-', '_', '\t', '\n', '\r' -> continue
                'O' -> sb.append('0')
                'I', 'L' -> sb.append('1')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun formatKeyForDisplay(raw: String): String {
        val cleaned = buildString {
            for (ch in raw.uppercase()) {
                when {
                    ch in '0'..'9' || ch in 'A'..'Z' -> {
                        val mapped = when (ch) {
                            'O' -> '0'
                            'I', 'L' -> '1'
                            else -> ch
                        }
                        if (mapped in CROCKFORD_SET && length < KEY_LENGTH) {
                            append(mapped)
                        }
                    }
                }
            }
        }
        return cleaned.chunked(4).joinToString("-")
    }

    fun isValidPairingKey(raw: String): Boolean {
        val normalized = normalizeKey(raw)
        return normalized.length == KEY_LENGTH && normalized.all { it in CROCKFORD_SET }
    }

    fun computeAuthMac(rawKey: String, nonce: String, devId: String): String {
        val normalizedKey = normalizeKey(rawKey)
        require(normalizedKey.length == KEY_LENGTH && normalizedKey.all { it in CROCKFORD_SET }) {
            "Invalid Crockford base32 pairing key"
        }
        val keyBytes = normalizedKey.toByteArray(StandardCharsets.UTF_8)
        val msgBytes = "$nonce:$devId".toByteArray(StandardCharsets.UTF_8)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(keyBytes, "HmacSHA256"))
        val digest = mac.doFinal(msgBytes)
        return digest.joinToString("") { byte -> "%02x".format(byte) }
    }
}
