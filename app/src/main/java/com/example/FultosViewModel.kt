package com.example

import android.app.Application
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioCaptureEngine
import com.example.audio.VoiceUtteranceController
import com.example.data.FultosSettings
import com.example.data.ScreenQuality
import com.example.data.SettingsRepository
import com.example.data.VoiceLanguage
import com.example.data.VoiceMode
import com.example.link.AgentStatus
import com.example.link.ConnectionEvent
import com.example.link.FultosLinkClient
import com.example.link.LanDiscoveryProbe
import com.example.link.LanProbeResult
import com.example.link.LinkConnectionPhase
import com.example.link.LinkEndpointConfig
import com.example.link.LinkErrorMapper
import com.example.link.LinkFallbackConnector
import com.example.link.LinkIncoming
import com.example.link.MonitorInfo
import com.example.link.PairingUriParser
import com.example.link.PairingUriResult
import com.example.link.PlanItem
import com.example.link.TranscriptEntry
import com.example.ui.home.MicUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

class FultosViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = SettingsRepository(app)
    private val client = FultosLinkClient(viewModelScope)
    private val audioEngine = AudioCaptureEngine(viewModelScope)
    private val voice = VoiceUtteranceController(
        scope = viewModelScope,
        audioEngine = audioEngine,
        sendAudioStart = client::sendAudioStart,
        sendAudioChunk = client::sendAudioChunk,
        sendAudioStop = client::sendAudioStop,
        onToastError = { msg, log -> publishToast(msg, isError = true, logEvent = log) },
        onLogInfo = { msg -> viewModelScope.launch { repo.appendConnectionEvent(ConnectionEvent(System.currentTimeMillis(), msg)) } },
    )

    val settings: StateFlow<FultosSettings> = repo.settingsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, FultosSettings())
    val phase: StateFlow<LinkConnectionPhase> = client.phase
    val micLevel: StateFlow<Float> = audioEngine.level
    val micState: StateFlow<MicUiState> = voice.micState
    val isMicTesting: StateFlow<Boolean> = voice.isMicTesting

    private val _screenFrame = MutableStateFlow<ImageBitmap?>(null); val screenFrame: StateFlow<ImageBitmap?> = _screenFrame.asStateFlow()
    private val _latencyMs = MutableStateFlow(0L); val latencyMs: StateFlow<Long> = _latencyMs.asStateFlow()
    private val _actualFps = MutableStateFlow(0); val actualFps: StateFlow<Int> = _actualFps.asStateFlow()
    private val _agentStatus = MutableStateFlow(AgentStatus()); val agentStatus: StateFlow<AgentStatus> = _agentStatus.asStateFlow()
    private val _history = MutableStateFlow<List<TranscriptEntry>>(emptyList()); val history: StateFlow<List<TranscriptEntry>> = _history.asStateFlow()
    private val _plan = MutableStateFlow<List<PlanItem>>(emptyList()); val plan: StateFlow<List<PlanItem>> = _plan.asStateFlow()
    private val _monitors = MutableStateFlow<List<MonitorInfo>>(emptyList()); val monitors: StateFlow<List<MonitorInfo>> = _monitors.asStateFlow()
    private val _errorBanner = MutableStateFlow<String?>(null); val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()
    private val _toastMessage = MutableStateFlow<String?>(null); val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()
    private val _toastIsError = MutableStateFlow(true); val toastIsError: StateFlow<Boolean> = _toastIsError.asStateFlow()
    private val _probeStatus = MutableStateFlow<LanProbeResult?>(null); val probeStatus: StateFlow<LanProbeResult?> = _probeStatus.asStateFlow()
    private val _scannerError = MutableStateFlow<String?>(null); val scannerError: StateFlow<String?> = _scannerError.asStateFlow()
    private val _isFallbackConnecting = MutableStateFlow(false); val isFallbackConnecting: StateFlow<Boolean> = _isFallbackConnecting.asStateFlow()

    private var frameCountWindow = 0
    private var toastJob: Job? = null
    private var previousPhase = LinkConnectionPhase.DISCONNECTED

    init { viewModelScope.launch { repo.ensureDevId() }; collectLinkEvents(); collectPhaseDrops(); collectScreenFrames(); startFpsCounter() }
    fun dismissToast() { toastJob?.cancel(); _toastMessage.value = null }
    fun clearScannerError() { _scannerError.value = null }

    fun connectFromQrUri(rawUri: String, onConnected: () -> Unit) {
        when (val parsed = PairingUriParser.parse(rawUri)) {
            is PairingUriResult.Invalid -> {
                _scannerError.value = parsed.message
                publishToast(parsed.message, isError = true, logEvent = false)
            }
            is PairingUriResult.Valid -> {
                val p = parsed.payload; _scannerError.value = null; _errorBanner.value = null
                viewModelScope.launch {
                    _isFallbackConnecting.value = true
                    repo.appendConnectionEvent(ConnectionEvent(System.currentTimeMillis(), p.safeScanLog()))
                    repo.saveConnection(p.host, p.port, p.formattedKey)
                    val devId = settings.value.devId.ifBlank { repo.ensureDevId() }
                    val devName = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
                    when (val outcome = LinkFallbackConnector.probeReachableOrConnect(client, p, devName, devId, BuildConfig.VERSION_NAME)) {
                        is LinkFallbackConnector.Outcome.ReadyHost -> {
                            repo.saveConnection(outcome.host, p.port, p.formattedKey)
                            repo.appendConnectionEvent(ConnectionEvent(System.currentTimeMillis(), "Connected to ${p.name} (${outcome.host})"))
                            publishToast("Connected to ${p.name}", isError = false, logEvent = false)
                            _isFallbackConnecting.value = false; onConnected()
                        }
                        is LinkFallbackConnector.Outcome.AuthOrServerError -> {
                            val friendly = LinkErrorMapper.friendlyMessage(outcome.code, outcome.message)
                            _scannerError.value = friendly; publishToast(friendly, isError = true, logEvent = false)
                            _isFallbackConnecting.value = false
                        }
                        LinkFallbackConnector.Outcome.AllUnreachable -> {
                            val msg = "PC unreachable — same Wi-Fi/hotspot? Firewall? PC par 'Allow LAN access' check karo."
                            _scannerError.value = msg; _errorBanner.value = msg
                            publishToast(msg, isError = true, logEvent = true); _isFallbackConnecting.value = false
                        }
                    }
                }
            }
        }
    }

    fun testLinkReachability(ip: String, port: Int) = viewModelScope.launch {
        _probeStatus.value = LanProbeResult(true, message = "Testing $ip:$port…")
        _probeStatus.value = LanDiscoveryProbe.testTcpReachability(ip, port)
    }

    fun scanLanForPc(onFound: (String, Int) -> Unit) = viewModelScope.launch {
        _probeStatus.value = LanProbeResult(true, message = "LAN par PC scan ho raha hai…")
        val found = LanDiscoveryProbe.discoverLanPc()
        _probeStatus.value = if (found != null) {
            onFound(found.ip, found.port)
            LanProbeResult(true, message = "${found.name} mila (${found.ip}:${found.port}) — ab Connect karo.")
        } else LanProbeResult(false, message = "Auto-scan par PC nahi mila — Scan & Connect QR use karo.")
    }

    fun connectWith(ip: String, port: Int, rawKey: String) = viewModelScope.launch {
        _errorBanner.value = null; _probeStatus.value = null; dismissToast()
        val devId = settings.value.devId.ifBlank { repo.ensureDevId() }
        repo.saveConnection(ip, port, rawKey)
        repo.appendConnectionEvent(ConnectionEvent(System.currentTimeMillis(), "Connecting $ip:$port"))
        client.connect(LinkEndpointConfig(ip, port, rawKey, "${Build.MANUFACTURER} ${Build.MODEL}".trim(), devId, BuildConfig.VERSION_NAME))
    }

    fun connectSaved() { settings.value.takeIf { it.hasSavedEndpoint }?.let { connectWith(it.serverIp, it.port, it.pairingKey) } }
    fun disconnect() { voice.disarmAuto(true); client.disconnect(); _screenFrame.value = null; viewModelScope.launch { repo.appendConnectionEvent(ConnectionEvent(System.currentTimeMillis(), "Disconnected")) } }
    fun forgetSavedKey() = viewModelScope.launch { repo.forgetSavedKey() }
    fun saveVoice(mode: VoiceMode, lang: VoiceLanguage) { if (mode != VoiceMode.AUTO) voice.disarmAuto(true); viewModelScope.launch { repo.saveVoice(mode, lang) } }
    fun saveScreen(q: ScreenQuality, fps: Int, w: Int, mon: Int, bg: Boolean) = viewModelScope.launch {
        repo.saveScreen(q, fps, w, mon, bg); if (phase.value == LinkConnectionPhase.CONNECTED) client.sendViewSet(true, fps, q.value, w, mon)
    }

    fun startMicRecording() { if (phase.value == LinkConnectionPhase.CONNECTED) voice.startManual(settings.value.voiceMode, settings.value.voiceLanguage) }
    fun stopMic(cancel: Boolean = false) = voice.stopManual(cancel, settings.value.voiceMode)
    fun toggleMic() { if (phase.value == LinkConnectionPhase.CONNECTED) voice.toggleMic(settings.value.voiceMode, settings.value.voiceLanguage) }
    fun toggleMicTest() = voice.toggleMicTest()
    fun stopMicTest() = voice.stopMicTest()
    fun sendStopTask() { client.sendControl("stop_task") }
    fun setPermissionDeniedError() = publishToast("Mic permission zaroori hai — Settings se allow karo.", isError = true, logEvent = false)

    fun sendTextCommand(text: String) {
        val lang = settings.value.voiceLanguage.wireValue.let { if (it == "auto") "en" else it }
        if (client.sendTextCommand(text, lang)) _history.value = listOf(TranscriptEntry(UUID.randomUUID().toString(), text, false)) + _history.value
    }

    fun onAppBackground() {
        voice.disarmAuto(cancel = true); voice.stopMicTest(); val s = settings.value
        if (s.pauseInBackground && phase.value == LinkConnectionPhase.CONNECTED) client.sendViewSet(false, s.screenFps, s.screenQuality.value, s.screenMaxWidth, s.monitorId)
    }

    fun onAppForeground() {
        val s = settings.value
        if (s.pauseInBackground && phase.value == LinkConnectionPhase.CONNECTED) client.sendViewSet(true, s.screenFps, s.screenQuality.value, s.screenMaxWidth, s.monitorId)
    }

    private fun collectPhaseDrops() = viewModelScope.launch {
        client.phase.collect { current ->
            if (previousPhase == LinkConnectionPhase.CONNECTED && current != LinkConnectionPhase.CONNECTED && voice.onSocketDropped()) {
                publishToast("Connection toot gaya — reconnect ho raha hai, phir se bolo", isError = true, logEvent = true)
            }
            previousPhase = current
        }
    }

    private fun collectLinkEvents() = viewModelScope.launch {
        client.events.collect { event ->
            when (event) {
                is LinkIncoming.Ready -> {
                    _errorBanner.value = null; _monitors.value = event.monitors; val s = settings.value
                    val mon = event.monitors.firstOrNull { it.id == s.monitorId }?.id ?: event.monitors.firstOrNull { it.primary }?.id ?: 1
                    client.sendViewSet(true, s.screenFps, s.screenQuality.value, s.screenMaxWidth, mon)
                    repo.appendConnectionEvent(ConnectionEvent(System.currentTimeMillis(), "Connected (${event.serverName})"))
                }
                is LinkIncoming.Pong -> _latencyMs.value = event.rttMs
                is LinkIncoming.Status -> { _agentStatus.value = event.status; voice.onServerStatus(event.status.state) }
                is LinkIncoming.Transcript -> {
                    if (event.text.isNotBlank()) {
                        val entry = TranscriptEntry(event.utt.ifBlank { UUID.randomUUID().toString() }, event.text, false, lang = event.lang, final = event.final)
                        _history.value = listOf(entry) + _history.value.filterNot { it.id == entry.id && !it.isReply }
                    }
                    if (event.final) voice.onUtteranceCompleted()
                }
                is LinkIncoming.Reply -> {
                    if (event.text.isNotBlank()) _history.value = listOf(TranscriptEntry(UUID.randomUUID().toString(), event.text, true, event.kind)) + _history.value
                    voice.onUtteranceCompleted()
                }
                is LinkIncoming.Plan -> _plan.value = event.items
                is LinkIncoming.Monitors -> _monitors.value = event.items
                is LinkIncoming.ProtocolError -> {
                    val friendly = LinkErrorMapper.friendlyMessage(event.code, event.msg)
                    _errorBanner.value = friendly; voice.onUtteranceCompleted()
                    publishToast(friendly, isError = true, logEvent = false)
                    repo.appendConnectionEvent(ConnectionEvent(System.currentTimeMillis(), "${event.code}: $friendly", isError = true))
                }
            }
        }
    }

    private fun publishToast(message: String, isError: Boolean, logEvent: Boolean) {
        if (isError) _errorBanner.value = message; _toastIsError.value = isError; _toastMessage.value = message
        toastJob?.cancel(); toastJob = viewModelScope.launch { delay(5_000L); _toastMessage.value = null }
        if (logEvent) viewModelScope.launch { repo.appendConnectionEvent(ConnectionEvent(System.currentTimeMillis(), message, isError)) }
    }

    private fun collectScreenFrames() = viewModelScope.launch(Dispatchers.Default) {
        for (f in client.latestFrames) BitmapFactory.decodeByteArray(f.jpegBytes, 0, f.jpegBytes.size)?.let { _screenFrame.value = it.asImageBitmap(); frameCountWindow++ }
    }

    private fun startFpsCounter() = viewModelScope.launch { while (true) { delay(1_000L); _actualFps.value = frameCountWindow; frameCountWindow = 0 } }
    override fun onCleared() { super.onCleared(); audioEngine.stop(); client.disconnect() }
}
