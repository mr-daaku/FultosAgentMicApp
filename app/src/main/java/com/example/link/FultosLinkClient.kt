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
    val appVersion: String = "0.1.0",
)

class FultosLinkClient(
    private val scope: CoroutineScope,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build(),
) {
    private val _phase = MutableStateFlow(LinkConnectionPhase.DISCONNECTED)
    val phase: StateFlow<LinkConnectionPhase> = _phase.asStateFlow()

    private val _events = MutableSharedFlow<LinkIncoming>(extraBufferCapacity = 64)
    val events: SharedFlow<LinkIncoming> = _events.asSharedFlow()

    val latestFrames = Channel<BinaryFrames.ScreenFrame>(Channel.CONFLATED)

    private val backoff = ReconnectBackoff()
    private val audioSeq = AtomicLong(0L)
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

    fun connect(config: LinkEndpointConfig) {
        disconnectInternal(manual = false)
        activeConfig = config
        manualDisconnect.set(false)
        backoff.reset()
        wasEverReady = false
        _phase.value = LinkConnectionPhase.CONNECTING
        openSocket(config)
    }

    fun disconnect() {
        disconnectInternal(manual = true)
        _phase.value = LinkConnectionPhase.DISCONNECTED
    }

    fun sendViewSet(on: Boolean, fps: Int, quality: Int, maxW: Int, monitor: Int): Boolean =
        sendText(ProtocolJson.encodeViewSet(OutViewSet(on = on, fps = fps, quality = quality, max_w = maxW, monitor = monitor)))

    fun sendAudioStart(uttId: String, mode: String, lang: String): Boolean {
        audioSeq.set(0L)
        return sendText(ProtocolJson.encodeAudioStart(OutAudioStart(utt = uttId, mode = mode, lang = lang)))
    }

    fun sendAudioChunk(pcmBytes: ByteArray, isLast: Boolean): Boolean {
        val ws = activeSocket ?: return false
        if (!handshakeReady) return false
        val frame = BinaryFrames.encodeAudioChunk(audioSeq.incrementAndGet(), pcmBytes, isLast)
        return ws.send(frame.toByteString())
    }

    fun sendAudioStop(uttId: String, reason: String): Boolean =
        sendText(ProtocolJson.encodeAudioStop(OutAudioStop(utt = uttId, reason = reason)))

    fun sendTextCommand(text: String, lang: String): Boolean =
        sendText(ProtocolJson.encodeText(OutTextCommand(text = text, lang = lang)))

    fun sendControl(action: String): Boolean =
        sendText(ProtocolJson.encodeControl(OutControl(action = action)))

    private fun sendText(json: String): Boolean {
        val ws = activeSocket ?: return false
        if (!handshakeReady) return false
        return ws.send(json)
    }

    private fun openSocket(config: LinkEndpointConfig) {
        val url = "ws://${config.host.trim()}:${config.port}/link"
        val request = Request.Builder().url(url).build()
        handshakeReady = false

        val socket = httpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (activeSocket !== webSocket) return
                startHandshakeTimer(webSocket)
                val hello = ProtocolJson.encodeHello(
                    OutHello(device = config.deviceName, dev_id = config.devId, app = config.appVersion)
                )
                webSocket.send(hello)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (activeSocket !== webSocket) return
                handleTextMessage(webSocket, config, text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                if (activeSocket !== webSocket || !handshakeReady) return
                BinaryFrames.decodeScreenFrame(bytes.toByteArray())?.let { latestFrames.trySend(it) }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                if (activeSocket !== webSocket) return
                webSocket.close(1000, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (activeSocket !== webSocket) return
                handleDrop(unexpected = !manualDisconnect.get())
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
                    val mac = runCatching {
                        AuthCrypto.computeAuthMac(config.pairingKey, nonce, config.devId)
                    }.getOrElse {
                        _events.tryEmit(LinkIncoming.ProtocolError("BAD_KEY", "Invalid key format", fatal = true))
                        manualDisconnect.set(true)
                        ws.close(1008, "BAD_KEY")
                        return
                    }
                    ws.send(ProtocolJson.encodeAuth(OutAuth(mac = mac)))
                }
                "ready" -> {
                    handshakeReady = true
                    wasEverReady = true
                    handshakeJob?.cancel()
                    backoff.reset()
                    _phase.value = LinkConnectionPhase.CONNECTED
                    _events.tryEmit(
                        LinkIncoming.Ready(
                            session = raw.session.orEmpty(),
                            serverName = serverName,
                            serverVersion = serverVersion,
                            features = raw.features ?: LinkFeatures(),
                            monitors = raw.monitors ?: emptyList(),
                        )
                    )
                    startPingLoop(ws)
                }
                "error" -> {
                    val code = raw.code ?: "ERROR"
                    val fatalStop = code in NON_RETRYABLE_CODES
                    if (fatalStop) manualDisconnect.set(true)
                    _events.tryEmit(LinkIncoming.ProtocolError(code, raw.msg.orEmpty(), fatal = true))
                    ws.close(1000, code)
                }
            }
            return
        }

        when (raw.t) {
            "pong" -> {
                val ts = raw.ts ?: return
                val rtt = (System.currentTimeMillis() - ts).coerceAtLeast(0L)
                _events.tryEmit(LinkIncoming.Pong(ts, rtt))
            }
            "status" -> _events.tryEmit(
                LinkIncoming.Status(
                    AgentStatus(
                        state = raw.state ?: "idle",
                        task = raw.task.orEmpty(),
                        step = raw.step.orEmpty(),
                        detail = raw.detail.orEmpty(),
                    )
                )
            )
            "transcript" -> _events.tryEmit(
                LinkIncoming.Transcript(
                    utt = raw.utt.orEmpty(),
                    text = raw.text.orEmpty(),
                    final = raw.final ?: true,
                    lang = raw.lang.orEmpty(),
                )
            )
            "reply" -> _events.tryEmit(LinkIncoming.Reply(raw.text.orEmpty(), raw.kind ?: "info"))
            "plan" -> _events.tryEmit(LinkIncoming.Plan(raw.items ?: emptyList()))
            "monitors" -> _events.tryEmit(LinkIncoming.Monitors(ProtocolJson.decodeMonitors(text)))
            "error" -> _events.tryEmit(LinkIncoming.ProtocolError(raw.code ?: "ERROR", raw.msg.orEmpty(), fatal = false))
        }
    }

    private fun startHandshakeTimer(ws: WebSocket) {
        handshakeJob?.cancel()
        handshakeJob = scope.launch(Dispatchers.IO) {
            delay(HANDSHAKE_TIMEOUT_MS)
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
        handshakeJob?.cancel()
        pingJob?.cancel()
        activeSocket = null
        handshakeReady = false
        val cfg = activeConfig
        if (!unexpected || manualDisconnect.get() || cfg == null || !wasEverReady) {
            _phase.value = LinkConnectionPhase.DISCONNECTED
            return
        }
        _phase.value = LinkConnectionPhase.RECONNECTING
        val waitMs = backoff.nextDelayMs()
        reconnectJob?.cancel()
        reconnectJob = scope.launch(Dispatchers.IO) {
            delay(waitMs)
            if (!manualDisconnect.get() && activeConfig == cfg) {
                openSocket(cfg)
            }
        }
    }

    private fun disconnectInternal(manual: Boolean) {
        manualDisconnect.set(manual)
        handshakeJob?.cancel()
        pingJob?.cancel()
        reconnectJob?.cancel()
        handshakeReady = false
        activeSocket?.close(1000, "Client disconnect")
        activeSocket = null
    }

    companion object {
        const val HANDSHAKE_TIMEOUT_MS = 10_000L
        const val PING_INTERVAL_MS = 5_000L
        private val NON_RETRYABLE_CODES = setOf("BAD_KEY", "DISABLED", "BAD_VERSION")
    }
}
