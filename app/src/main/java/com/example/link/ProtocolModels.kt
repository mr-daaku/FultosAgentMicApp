package com.example.link

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class MonitorInfo(
    val id: Int,
    val w: Int,
    val h: Int,
    val primary: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class LinkFeatures(
    val view: Boolean = true,
    val audio: Boolean = true,
    val stt: String = "local",
    val pc_mic: Boolean = false,
    val confirm: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class PlanItem(
    val id: Int,
    val goal: String,
    val status: String, // done | doing | pending | failed
)

data class AgentStatus(
    val state: String = "idle", // idle|listening|transcribing|thinking|working|paused|offline
    val task: String = "",
    val step: String = "",
    val detail: String = "",
)

data class TranscriptEntry(
    val id: String,
    val text: String,
    val isReply: Boolean,
    val replyKind: String = "info",
    val lang: String = "",
    val final: Boolean = true,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class ConnectionEvent(
    val timestampMs: Long,
    val summary: String,
    val isError: Boolean = false,
)

enum class LinkConnectionPhase {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
}

sealed class LinkIncoming {
    data class Ready(
        val session: String,
        val serverName: String,
        val serverVersion: String,
        val features: LinkFeatures,
        val monitors: List<MonitorInfo>,
    ) : LinkIncoming()

    data class Pong(val ts: Long, val rttMs: Long) : LinkIncoming()
    data class Status(val status: AgentStatus) : LinkIncoming()
    data class Transcript(val utt: String, val text: String, val final: Boolean, val lang: String) : LinkIncoming()
    data class Reply(val text: String, val kind: String) : LinkIncoming()
    data class Plan(val items: List<PlanItem>) : LinkIncoming()
    data class Monitors(val items: List<MonitorInfo>) : LinkIncoming()
    data class ProtocolError(val code: String, val msg: String, val fatal: Boolean) : LinkIncoming()
}

object LinkErrorMapper {
    fun friendlyMessage(code: String?, detail: String? = null): String = when (code?.uppercase()) {
        "BAD_KEY" -> "Pairing key galat hai — PC status bar par key check karo."
        "DISABLED" -> "PC par Link band hai — FultosAgent Settings mein Link on karo."
        "BUSY" -> "PC par koi aur device pehle se connected hai."
        "RATE_LIMITED" -> "Bahut zyada tries ho gaye — thodi der ruk kar try karo."
        "BAD_VERSION" -> "Protocol version mismatch — phone aur PC app update karo."
        "BAD_MEDIA" -> "BAD_MEDIA: Audio sample format galat tha — dobara bolo."
        "STT_FAILED" -> "STT_FAILED: Voice samajh nahi aayi — dobara bolo ya mic test karo."
        "NO_MIC" -> "NO_MIC: PC/Audio input ready nahi hai."
        "NO_PROVIDER" -> "NO_PROVIDER: PC par speech-to-text provider set nahi hai."
        "NO_SPEECH" -> "NO_SPEECH: Koi awaaz nahi suni — thoda paas se bolo."
        "TIMEOUT" -> "TIMEOUT: PC par voice processing time out ho gayi — dobara bolo."
        "AUDIO_BUSY" -> "AUDIO_BUSY: PC par pehle se ek audio stream chal rahi hai."
        "HANDSHAKE_TIMEOUT" -> "PC se handshake timeout ho gaya (10s). Network check karo."
        "UNREACHABLE" -> "PC tak pahunch nahi paaye — same Wi-Fi/hotspot, firewall, ya PC par 'Allow LAN access' check karo."
        else -> {
            val cleanCode = code?.takeIf { it.isNotBlank() } ?: "ERROR"
            val cleanDetail = detail?.takeIf { it.isNotBlank() }
            if (cleanDetail != null) "$cleanCode: $cleanDetail" else "Connection error ($cleanCode)"
        }
    }
}

