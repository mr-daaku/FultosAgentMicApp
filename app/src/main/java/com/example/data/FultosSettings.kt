package com.example.data

import com.example.link.AuthCrypto
import com.example.link.ConnectionEvent

enum class VoiceMode(val wireValue: String, val label: String) {
    HOLD("hold", "Hold to talk"),
    TOGGLE("toggle", "Tap to toggle"),
    AUTO("auto", "Auto (coming soon)"),
}

enum class VoiceLanguage(val wireValue: String, val label: String) {
    AUTO("auto", "Auto"),
    HI("hi", "Hindi"),
    EN("en", "English"),
}

enum class ScreenQuality(val value: Int, val label: String) {
    LOW(40, "Low (40)"),
    MEDIUM(55, "Medium (55)"),
    HIGH(75, "High (75)"),
}

data class FultosSettings(
    val serverIp: String = "",
    val port: Int = 8766,
    val pairingKey: String = "",
    val devId: String = "",
    val voiceMode: VoiceMode = VoiceMode.HOLD,
    val voiceLanguage: VoiceLanguage = VoiceLanguage.AUTO,
    val screenQuality: ScreenQuality = ScreenQuality.MEDIUM,
    val screenFps: Int = 8,
    val screenMaxWidth: Int = 1280,
    val monitorId: Int = 1,
    val pauseInBackground: Boolean = true,
    val events: List<ConnectionEvent> = emptyList(),
) {
    val hasSavedEndpoint: Boolean
        get() = SettingsValidator.isValidIpv4(serverIp) &&
            SettingsValidator.isValidPort(port) &&
            AuthCrypto.isValidPairingKey(pairingKey)
}

object SettingsValidator {
    private val IPV4_PART = Regex("^(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$")

    fun isValidIpv4(ip: String): Boolean {
        val trimmed = ip.trim()
        if (trimmed.isEmpty()) return false
        val parts = trimmed.split('.')
        return parts.size == 4 && parts.all { IPV4_PART.matches(it) }
    }

    fun isValidPort(port: Int): Boolean = port in 1..65535

    fun parsePort(raw: String): Int? {
        val num = raw.trim().toIntOrNull() ?: return null
        return if (isValidPort(num)) num else null
    }
}
