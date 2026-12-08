package com.example.link

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import java.nio.charset.StandardCharsets

@JsonClass(generateAdapter = true)
data class OutHello(
    val t: String = "hello",
    val v: Int = 1,
    val device: String,
    val dev_id: String,
    val app: String,
)

@JsonClass(generateAdapter = true)
data class OutAuth(val t: String = "auth", val mac: String)

@JsonClass(generateAdapter = true)
data class OutPing(val t: String = "ping", val ts: Long)

@JsonClass(generateAdapter = true)
data class OutViewSet(
    val t: String = "view.set",
    val on: Boolean,
    val fps: Int,
    val quality: Int,
    val max_w: Int,
    val monitor: Int,
)

@JsonClass(generateAdapter = true)
data class OutAudioStart(
    val t: String = "audio.start",
    val utt: String,
    val rate: Int = 16000,
    val ch: Int = 1,
    val fmt: String = "s16le",
    val mode: String,
    val lang: String,
)

@JsonClass(generateAdapter = true)
data class OutAudioStop(val t: String = "audio.stop", val utt: String, val reason: String)

@JsonClass(generateAdapter = true)
data class OutTextCommand(val t: String = "text", val text: String, val lang: String)

@JsonClass(generateAdapter = true)
data class OutControl(val t: String = "control", val action: String)

@JsonClass(generateAdapter = true)
data class RawIncomingPacket(
    val t: String,
    val v: Int? = null,
    val nonce: String? = null,
    val server: String? = null,
    val ver: String? = null,
    val session: String? = null,
    val features: LinkFeatures? = null,
    val monitors: List<MonitorInfo>? = null,
    val items: List<PlanItem>? = null,
    val ts: Long? = null,
    val state: String? = null,
    val task: String? = null,
    val step: String? = null,
    val detail: String? = null,
    val utt: String? = null,
    val text: String? = null,
    val final: Boolean? = null,
    val lang: String? = null,
    val kind: String? = null,
    val code: String? = null,
    val msg: String? = null,
)

@JsonClass(generateAdapter = true)
data class RawMonitorsPacket(val t: String, val items: List<MonitorInfo> = emptyList())

object ProtocolJson {
    private val moshi: Moshi = Moshi.Builder().build()
    private val helloAdapter = moshi.adapter(OutHello::class.java)
    private val authAdapter = moshi.adapter(OutAuth::class.java)
    private val pingAdapter = moshi.adapter(OutPing::class.java)
    private val viewSetAdapter = moshi.adapter(OutViewSet::class.java)
    private val audioStartAdapter = moshi.adapter(OutAudioStart::class.java)
    private val audioStopAdapter = moshi.adapter(OutAudioStop::class.java)
    private val textAdapter = moshi.adapter(OutTextCommand::class.java)
    private val controlAdapter = moshi.adapter(OutControl::class.java)
    private val incomingAdapter = moshi.adapter(RawIncomingPacket::class.java)
    private val monitorsAdapter = moshi.adapter(RawMonitorsPacket::class.java)

    fun encodeHello(msg: OutHello): String = checkedSize(helloAdapter.toJson(msg))
    fun encodeAuth(msg: OutAuth): String = checkedSize(authAdapter.toJson(msg))
    fun encodePing(msg: OutPing): String = checkedSize(pingAdapter.toJson(msg))
    fun encodeViewSet(msg: OutViewSet): String = checkedSize(viewSetAdapter.toJson(msg))
    fun encodeAudioStart(msg: OutAudioStart): String = checkedSize(audioStartAdapter.toJson(msg))
    fun encodeAudioStop(msg: OutAudioStop): String = checkedSize(audioStopAdapter.toJson(msg))
    fun encodeText(msg: OutTextCommand): String = checkedSize(textAdapter.toJson(msg))
    fun encodeControl(msg: OutControl): String = checkedSize(controlAdapter.toJson(msg))

    fun decodeRaw(json: String): RawIncomingPacket? {
        if (json.toByteArray(StandardCharsets.UTF_8).size > BinaryFrames.MAX_JSON_BYTES) return null
        return runCatching { incomingAdapter.fromJson(json) }.getOrNull()
    }

    fun decodeMonitors(json: String): List<MonitorInfo> {
        return runCatching { monitorsAdapter.fromJson(json)?.items ?: emptyList() }.getOrDefault(emptyList())
    }

    private fun checkedSize(json: String): String {
        require(json.toByteArray(StandardCharsets.UTF_8).size <= BinaryFrames.MAX_JSON_BYTES) {
            "Outgoing JSON exceeds ${BinaryFrames.MAX_JSON_BYTES} byte limit"
        }
        return json
    }
}
