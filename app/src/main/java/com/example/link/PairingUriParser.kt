package com.example.link

import com.example.data.SettingsValidator
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

data class PairingQrPayload(
    val version: Int,
    val host: String,
    val port: Int,
    val formattedKey: String,
    val name: String,
    val altHosts: List<String>,
) {
    val candidateHosts: List<String> get() = (listOf(host) + altHosts).distinct()
    fun safeScanLog(): String = "Scanned PC $name"
}

sealed class PairingUriResult {
    data class Valid(val payload: PairingQrPayload) : PairingUriResult()
    data class Invalid(val message: String) : PairingUriResult()
}

/**
 * Parses `fultos://pair?v=1&host=<ipv4>&port=<1-65535>&key=<XXXX-XXXX-XXXX>&name=<encoded>[&alt=<ipv4>,...]`
 * without using android.net.Uri so it stays 100% pure-JVM unit-testable.
 */
object PairingUriParser {

    fun parse(rawInput: String): PairingUriResult {
        val raw = rawInput.trim()
        if (raw.isEmpty()) return PairingUriResult.Invalid("QR code khaali hai.")

        val uri = runCatching { URI(raw) }.getOrNull()
            ?: return PairingUriResult.Invalid("Ye Fultos pairing QR nahi hai.")

        if (!uri.scheme.equals("fultos", ignoreCase = true) || !uri.host.equals("pair", ignoreCase = true)) {
            return PairingUriResult.Invalid("Ye Fultos pairing QR nahi hai (fultos://pair expected).")
        }

        val params = parseQueryParams(uri.rawQuery.orEmpty())
        val vRaw = params["v"]?.trim().orEmpty()
        if (vRaw != "1") {
            return PairingUriResult.Invalid("Wrong protocol version (v=${vRaw.ifEmpty { "?" }}) — sirf v=1 supported hai.")
        }

        val host = params["host"]?.trim().orEmpty()
        if (!SettingsValidator.isValidIpv4(host)) {
            return PairingUriResult.Invalid("QR mein valid IPv4 host nahi hai.")
        }

        val portRaw = params["port"]?.trim().orEmpty()
        val port = SettingsValidator.parsePort(portRaw)
            ?: return PairingUriResult.Invalid("QR mein valid port (1–65535) nahi hai.")

        val keyRaw = params["key"]?.trim().orEmpty()
        if (!AuthCrypto.isValidPairingKey(keyRaw)) {
            return PairingUriResult.Invalid("QR mein valid 12-char pairing key nahi hai.")
        }
        val formattedKey = AuthCrypto.formatKeyForDisplay(keyRaw)

        val altRaw = params["alt"]?.trim().orEmpty()
        val alts = if (altRaw.isEmpty()) {
            emptyList()
        } else {
            val parts = altRaw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val badAlt = parts.firstOrNull { !SettingsValidator.isValidIpv4(it) }
            if (badAlt != null) {
                return PairingUriResult.Invalid("QR mein invalid alt IPv4 address hai.")
            }
            parts.filter { it != host }.distinct()
        }

        val decodedName = params["name"]?.trim()?.takeIf { it.isNotEmpty() } ?: "PC"

        return PairingUriResult.Valid(
            PairingQrPayload(
                version = 1,
                host = host,
                port = port,
                formattedKey = formattedKey,
                name = decodedName,
                altHosts = alts,
            )
        )
    }

    private fun parseQueryParams(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        val out = linkedMapOf<String, String>()
        rawQuery.split('&').forEach { pair ->
            if (pair.isBlank()) return@forEach
            val eq = pair.indexOf('=')
            val key = if (eq >= 0) decodeComponent(pair.substring(0, eq)) else decodeComponent(pair)
            val value = if (eq >= 0) decodeComponent(pair.substring(eq + 1)) else ""
            if (key.isNotEmpty()) out[key] = value
        }
        return out
    }

    private fun decodeComponent(raw: String): String =
        runCatching { URLDecoder.decode(raw, StandardCharsets.UTF_8.name()) }.getOrDefault(raw)
}
