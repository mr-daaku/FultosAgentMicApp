package com.example.link

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

data class LinkEndpointConfig(
    val host: String,
    val port: Int,
    val pairingKey: String,
    val deviceName: String,
    val devId: String,
    val appVersion: String = "0.3.0",
)

class FultosLinkClient(
    private val scope: CoroutineScope,
    private val baseClient: OkHttpClient = OkHttpClient.Builder().readTimeout(0, TimeUnit.MILLISECONDS).build(),
) {
    private val _phase = MutableStateFlow(LinkConnectionPhase.DISCONNECTED)
    val phase: StateFlow<LinkConnectionPhase> = _phase.asStateFlow()

    private val _events = MutableSharedFlow<LinkIncoming>(extraBufferCapacity = 64)
    val events: SharedFlow<LinkIncoming> = _events.asSharedFlow()

    val latestFrames = Channel<BinaryFrames.ScreenFrame>(Channel.CONFLATED)

    private val backoff = ReconnectBackoff()
    private val audioSeq = AtomicLong(0L)
    private val audioStreamActive = AtomicBoolean(false)
    private val manualDisconnect = AtomicBoolean(false)
    private var activeConfig: LinkEndpointConfig? = null
    private var activeSocket: WebSocket? = null
    private var handshakeReady = false
    private var wasEverReady = false
    private var serverName = "FultosAgent"
    private var serverVersion = ""
    private var handshakeJob: Job? = null
    private var pingJob: Job? = null
    private var reconnectJob: Job? = null

    fun connect(config: LinkEndpointConfig, connectTimeoutMs: Long = 6_000L, handshakeTimeoutMs: Long = HANDSHAKE_TIMEOUT_MS) {
        disconnectInternal(manual = false)
        activeConfig = config
        manualDisconnect.set(false)
        backoff.reset()
        wasEverReady = false
        _phase.value = LinkConnectionPhase.CONNECTING
        openSocket(config, connectTimeoutMs, handshakeTimeoutMs)
    }

    fun disconnect() {
        disconnectInternal(manual = true)
        _phase.value = LinkConnectionPhase.DISCONNECTED
    }

    fun sendViewSet(on: Boolean, fps: Int, quality: Int, maxW: Int, monitor: Int): Boolean =
        sendText(ProtocolJson.encodeViewSet(OutViewSet(on = on, fps = fps, quality = quality, max_w = maxW, monitor = monitor)))

    fun sendAudioStart(uttId: String, mode: String, lang: String): Boolean {
        audioSeq.set(0L)
        val ok = sendText(ProtocolJson.encodeAudioStart(OutAudioStart(utt = uttId, mode = mode, lang = lang)))
        audioStreamActive.set(ok)
        return ok
    }

    fun sendAudioChunk(pcmBytes: ByteArray, isLast: Boolean): Boolean {
        val ws = activeSocket ?: return false
        if (!handshakeReady || !audioStreamActive.get()) return false
        if (pcmBytes.isEmpty() || pcmBytes.size % 2 != 0) return false
        val frame = BinaryFrames.encodeAudioChunk(audioSeq.incrementAndGet(), pcmBytes, isLast)
        return ws.send(frame.toByteString())
    }

    fun sendAudioStop(uttId: String, reason: String): Boolean {
        audioStreamActive.set(false)
        return sendText(ProtocolJson.encodeAudioStop(OutAudioStop(utt = uttId, reason = reason)))
    }

    fun sendTextCommand(text: String, lang: String): Boolean =
        sendText(ProtocolJson.encodeText(OutTextCommand(text = text, lang = lang)))

    fun sendControl(action: String): Boolean = sendText(ProtocolJson.encodeControl(OutControl(action = action)))

    private fun sendText(json: String): Boolean {
        val ws = activeSocket ?: return false
        return if (handshakeReady) ws.send(json) else false
    }

    private fun openSocket(config: LinkEndpointConfig, connectTimeoutMs: Long, handshakeTimeoutMs: Long) {
        val client = baseClient.newBuilder().connectTimeout(connectTimeoutMs, TimeUnit.MILLISECONDS).build()
        val request = Request.Builder().url("ws://${config.host.trim()}:${config.port}/link").build()
        handshakeReady = false

        val socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (activeSocket !== webSocket) return
                startHandshakeTimer(webSocket, handshakeTimeoutMs)
                webSocket.send(ProtocolJson.encodeHello(OutHello(device = config.deviceName, dev_id = config.devId, app = config.appVersion)))
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (activeSocket === webSocket) handleTextMessage(webSocket, config, text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                if (activeSocket === webSocket && handshakeReady) {
                    BinaryFrames.decodeScreenFrame(bytes.toByteArray())?.let { latestFrames.trySend(it) }
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                if (activeSocket === webSocket) webSocket.close(1000, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (activeSocket === webSocket) handleDrop(unexpected = !manualDisconnect.get())
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (activeSocket !== webSocket) return
                if (!handshakeReady && !wasEverReady) {
                    _events.tryEmit(LinkIncoming.ProtocolError("UNREACHABLE", t.message ?: "Unreachable", fatal = true))
                }
                handleDrop(unexpected = !manualDisconnect.get())
            }
        })
        activeSocket = socket
    }

    private fun handleTextMessage(ws: WebSocket, config: LinkEndpointConfig, text: String) {
        val raw = ProtocolJson.decodeRaw(text) ?: return
        if (!handshakeReady) {
            when (raw.t) {
                "challenge" -> {
                    val nonce = raw.nonce ?: return
                    serverName = raw.server ?: "FultosAgent"
                    serverVersion = raw.ver ?: ""
                    val mac = runCatching { AuthCrypto.computeAuthMac(config.pairingKey, nonce, config.devId) }.getOrElse {
                        _events.tryEmit(LinkIncoming.ProtocolError("BAD_KEY", "Invalid key format", fatal = true))
                        manualDisconnect.set(true)
                        ws.close(1008, "BAD_KEY")
                        return
                    }
                    ws.send(ProtocolJson.encodeAuth(OutAuth(mac = mac)))
                }
                "ready" -> {
                    handshakeReady = true; wasEverReady = true; handshakeJob?.cancel(); backoff.reset()
                    _phase.value = LinkConnectionPhase.CONNECTED
                    _events.tryEmit(LinkIncoming.Ready(raw.session.orEmpty(), serverName, serverVersion, raw.features ?: LinkFeatures(), raw.monitors ?: emptyList()))
                    startPingLoop(ws)
                }
                "error" -> {
                    val code = raw.code ?: "ERROR"
                    if (code in NON_RETRYABLE_CODES) manualDisconnect.set(true)
                    _events.tryEmit(LinkIncoming.ProtocolError(code, raw.msg.orEmpty(), fatal = true))
                    ws.close(1000, code)
                }
            }
            return
        }
        when (raw.t) {
            "pong" -> raw.ts?.let { _events.tryEmit(LinkIncoming.Pong(it, (System.currentTimeMillis() - it).coerceAtLeast(0L))) }
            "status" -> _events.tryEmit(LinkIncoming.Status(AgentStatus(raw.state ?: "idle", raw.task.orEmpty(), raw.step.orEmpty(), raw.detail.orEmpty())))
            "transcript" -> _events.tryEmit(LinkIncoming.Transcript(raw.utt.orEmpty(), raw.text.orEmpty(), raw.final ?: true, raw.lang.orEmpty()))
            "reply" -> _events.tryEmit(LinkIncoming.Reply(raw.text.orEmpty(), raw.kind ?: "info"))
            "plan" -> _events.tryEmit(LinkIncoming.Plan(raw.items ?: emptyList()))
            "monitors" -> _events.tryEmit(LinkIncoming.Monitors(ProtocolJson.decodeMonitors(text)))
            "error" -> _events.tryEmit(LinkIncoming.ProtocolError(raw.code ?: "ERROR", raw.msg.orEmpty(), fatal = false))
        }
    }

    private fun startHandshakeTimer(ws: WebSocket, timeoutMs: Long) {
        handshakeJob?.cancel()
        handshakeJob = scope.launch(Dispatchers.IO) {
            delay(timeoutMs)
            if (!handshakeReady && activeSocket === ws) {
                _events.tryEmit(LinkIncoming.ProtocolError("HANDSHAKE_TIMEOUT", "Handshake timeout", fatal = true))
                ws.close(1000, "Handshake timeout")
            }
        }
    }

    private fun startPingLoop(ws: WebSocket) {
        pingJob?.cancel()
        pingJob = scope.launch(Dispatchers.IO) {
            while (isActive && activeSocket === ws && handshakeReady) {
                ws.send(ProtocolJson.encodePing(OutPing(ts = System.currentTimeMillis())))
                delay(PING_INTERVAL_MS)
            }
        }
    }

    private fun handleDrop(unexpected: Boolean) {
        handshakeJob?.cancel(); pingJob?.cancel()
        activeSocket = null; handshakeReady = false; audioStreamActive.set(false)
        val cfg = activeConfig
        if (!unexpected || manualDisconnect.get() || cfg == null || !wasEverReady) {
            _phase.value = LinkConnectionPhase.DISCONNECTED; return
        }
        _phase.value = LinkConnectionPhase.RECONNECTING
        val waitMs = backoff.nextDelayMs()
        reconnectJob?.cancel()
        reconnectJob = scope.launch(Dispatchers.IO) {
            delay(waitMs)
            if (!manualDisconnect.get() && activeConfig == cfg) openSocket(cfg, 6_000L, HANDSHAKE_TIMEOUT_MS)
        }
    }

    private fun disconnectInternal(manual: Boolean) {
        manualDisconnect.set(manual)
        handshakeJob?.cancel(); pingJob?.cancel(); reconnectJob?.cancel()
        handshakeReady = false; audioStreamActive.set(false)
        activeSocket?.close(1000, "Client disconnect"); activeSocket = null
    }

    companion object {
        const val HANDSHAKE_TIMEOUT_MS = 10_000L
        const val PING_INTERVAL_MS = 5_000L
        private val NON_RETRYABLE_CODES = setOf("BAD_KEY", "DISABLED", "BAD_VERSION")
    }
}
