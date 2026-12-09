package com.example

import android.app.Application
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioCaptureEngine
import com.example.audio.VadDetector
import com.example.data.FultosSettings
import com.example.data.ScreenQuality
import com.example.data.SettingsRepository
import com.example.data.VoiceLanguage
import com.example.data.VoiceMode
import com.example.link.AgentStatus
import com.example.link.ConnectionEvent
import com.example.link.FultosLinkClient
import com.example.link.LinkConnectionPhase
import com.example.link.LinkEndpointConfig
import com.example.link.LinkErrorMapper
import com.example.link.LinkIncoming
import com.example.link.MonitorInfo
import com.example.link.PlanItem
import com.example.link.TranscriptEntry
import com.example.ui.home.MicUiState
import kotlinx.coroutines.Dispatchers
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
    private val vad = VadDetector()

    val settings: StateFlow<FultosSettings> = repo.settingsFlow.stateIn(
        scope = viewModelScope, started = SharingStarted.Eagerly, initialValue = FultosSettings(),
    )
    val phase: StateFlow<LinkConnectionPhase> = client.phase
    val micLevel: StateFlow<Float> = audioEngine.level

    private val _screenFrame = MutableStateFlow<ImageBitmap?>(null)
    val screenFrame: StateFlow<ImageBitmap?> = _screenFrame.asStateFlow()
    private val _latencyMs = MutableStateFlow(0L)
    val latencyMs: StateFlow<Long> = _latencyMs.asStateFlow()
    private val _actualFps = MutableStateFlow(0)
    val actualFps: StateFlow<Int> = _actualFps.asStateFlow()
    private val _agentStatus = MutableStateFlow(AgentStatus())
    val agentStatus: StateFlow<AgentStatus> = _agentStatus.asStateFlow()
    private val _history = MutableStateFlow<List<TranscriptEntry>>(emptyList())
    val history: StateFlow<List<TranscriptEntry>> = _history.asStateFlow()
    private val _plan = MutableStateFlow<List<PlanItem>>(emptyList())
    val plan: StateFlow<List<PlanItem>> = _plan.asStateFlow()
    private val _monitors = MutableStateFlow<List<MonitorInfo>>(emptyList())
    val monitors: StateFlow<List<MonitorInfo>> = _monitors.asStateFlow()
    private val _micState = MutableStateFlow(MicUiState.IDLE)
    val micState: StateFlow<MicUiState> = _micState.asStateFlow()
    private val _isMicTesting = MutableStateFlow(false)
    val isMicTesting: StateFlow<Boolean> = _isMicTesting.asStateFlow()
    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    private val _probeStatus = MutableStateFlow<com.example.link.LanProbeResult?>(null)
    val probeStatus: StateFlow<com.example.link.LanProbeResult?> = _probeStatus.asStateFlow()

    private var activeUttId: String? = null
    private var autoArmed = false
    private var frameCountWindow = 0

    init {
        viewModelScope.launch { repo.ensureDevId() }
        collectLinkEvents()
        collectScreenFrames()
        startFpsCounter()
    }

    fun testLinkReachability(ip: String, port: Int) {
        viewModelScope.launch {
            _probeStatus.value = com.example.link.LanProbeResult(reachable = true, message = "Testing $ip:$port…")
            _probeStatus.value = com.example.link.LanDiscoveryProbe.testTcpReachability(ip, port)
        }
    }

    fun scanLanForPc(onFound: (String, Int) -> Unit) {
        viewModelScope.launch {
            _probeStatus.value = com.example.link.LanProbeResult(reachable = true, message = "LAN par PC scan ho raha hai…")
            val found = com.example.link.LanDiscoveryProbe.discoverLanPc()
            if (found != null) {
                onFound(found.ip, found.port)
                _probeStatus.value = com.example.link.LanProbeResult(
                    reachable = true,
                    message = "${found.name} mila (${found.ip}:${found.port}) — ab Pairing key daal kar Connect karo.",
                )
            } else {
                _probeStatus.value = com.example.link.LanProbeResult(
                    reachable = false,
                    message = "Auto-scan par PC nahi mila — PC Link screen se IP:Port copy/type karo.",
                )
            }
        }
    }

    fun connectWith(ip: String, port: Int, rawKey: String) {
        viewModelScope.launch {
            _errorBanner.value = null
            _probeStatus.value = null
            val devId = settings.value.devId.ifBlank { repo.ensureDevId() }
            repo.saveConnection(ip, port, rawKey)
            repo.appendConnectionEvent(ConnectionEvent(System.currentTimeMillis(), "Connecting $ip:$port"))
            client.connect(
                LinkEndpointConfig(ip, port, rawKey, "${Build.MANUFACTURER} ${Build.MODEL}".trim(), devId, BuildConfig.VERSION_NAME)
            )
        }
    }

    fun connectSaved() {
        val s = settings.value
        if (s.hasSavedEndpoint) connectWith(s.serverIp, s.port, s.pairingKey)
    }

    fun disconnect() {
        disarmAutoAndStopMic(cancel = true)
        client.disconnect()
        _screenFrame.value = null
        viewModelScope.launch { repo.appendConnectionEvent(ConnectionEvent(System.currentTimeMillis(), "Disconnected")) }
    }

    fun forgetSavedKey() = viewModelScope.launch { repo.forgetSavedKey() }

    fun saveVoice(mode: VoiceMode, lang: VoiceLanguage) {
        if (mode != VoiceMode.AUTO && autoArmed) disarmAutoAndStopMic(cancel = true)
        viewModelScope.launch { repo.saveVoice(mode, lang) }
    }

    fun saveScreen(quality: ScreenQuality, fps: Int, maxW: Int, monitorId: Int, pauseBg: Boolean) {
        viewModelScope.launch {
            repo.saveScreen(quality, fps, maxW, monitorId, pauseBg)
            if (phase.value == LinkConnectionPhase.CONNECTED) {
                client.sendViewSet(on = true, fps = fps, quality = quality.value, maxW = maxW, monitor = monitorId)
            }
        }
    }

    fun startMicRecording() {
        if (phase.value != LinkConnectionPhase.CONNECTED || _micState.value == MicUiState.RECORDING) return
        stopMicTest()
        val utt = UUID.randomUUID().toString()
        activeUttId = utt
        val s = settings.value
        client.sendAudioStart(utt, s.voiceMode.wireValue, s.voiceLanguage.wireValue)
        val started = audioEngine.start(
            onChunk = { bytes, isLast -> client.sendAudioChunk(bytes, isLast) },
            onMaxDurationReached = { finishManualMicStop("released") },
            onError = { _errorBanner.value = it; _micState.value = MicUiState.IDLE },
        )
        _micState.value = if (started) MicUiState.RECORDING else MicUiState.IDLE
    }

    fun stopMic(cancel: Boolean = false) {
        if (autoArmed) {
            disarmAutoAndStopMic(cancel)
            return
        }
        if (_micState.value != MicUiState.RECORDING) return
        val reason = if (cancel) "cancel" else if (settings.value.voiceMode == VoiceMode.TOGGLE) "toggled" else "released"
        finishManualMicStop(reason)
    }

    private fun finishManualMicStop(reason: String) {
        val utt = activeUttId
        audioEngine.stop { if (reason != "cancel") client.sendAudioChunk(ByteArray(0), isLast = true) }
        if (utt != null) client.sendAudioStop(utt, reason)
        activeUttId = null
        _micState.value = if (reason == "cancel") MicUiState.IDLE else MicUiState.SENDING
    }

    fun toggleMic() {
        if (settings.value.voiceMode == VoiceMode.AUTO) {
            if (autoArmed) disarmAutoAndStopMic(cancel = true) else startAutoVadListening()
        } else {
            if (_micState.value == MicUiState.RECORDING) stopMic(cancel = false) else startMicRecording()
        }
    }

    private fun startAutoVadListening() {
        if (phase.value != LinkConnectionPhase.CONNECTED) return
        stopMicTest()
        vad.reset()
        autoArmed = true
        val ok = audioEngine.start(
            onChunk = { bytes, _ -> handleVadChunk(bytes) },
            onError = { _errorBanner.value = it; autoArmed = false; _micState.value = MicUiState.IDLE },
        )
        if (!ok) autoArmed = false
        _micState.value = if (ok) MicUiState.AUTO_STANDBY else MicUiState.IDLE
    }

    private fun handleVadChunk(bytes: ByteArray) {
        if (!autoArmed) return
        val level = AudioCaptureEngine.computeNormalizedLevel(bytes)
        when (val action = vad.onChunk(bytes, level)) {
            is VadDetector.Action.None -> Unit
            is VadDetector.Action.StartSpeech -> {
                val utt = UUID.randomUUID().toString()
                activeUttId = utt
                client.sendAudioStart(utt, VoiceMode.AUTO.wireValue, settings.value.voiceLanguage.wireValue)
                action.preRollChunks.forEach { client.sendAudioChunk(it, isLast = false) }
                _micState.value = MicUiState.RECORDING
            }
            is VadDetector.Action.SpeechChunk -> client.sendAudioChunk(action.chunk, isLast = false)
            is VadDetector.Action.StopSpeech -> {
                client.sendAudioChunk(action.lastChunk, isLast = true)
                activeUttId?.let { client.sendAudioStop(it, action.reason) }
                activeUttId = null
                _micState.value = MicUiState.SENDING
            }
        }
    }

    private fun disarmAutoAndStopMic(cancel: Boolean) {
        val wasRecording = vad.isSpeechActive || _micState.value == MicUiState.RECORDING
        autoArmed = false
        vad.reset()
        audioEngine.stop { if (!cancel && wasRecording) client.sendAudioChunk(ByteArray(0), isLast = true) }
        if (wasRecording) activeUttId?.let { client.sendAudioStop(it, if (cancel) "cancel" else "vad") }
        activeUttId = null
        _micState.value = MicUiState.IDLE
    }

    fun toggleMicTest() {
        if (_isMicTesting.value) stopMicTest() else {
            disarmAutoAndStopMic(cancel = true)
            _isMicTesting.value = audioEngine.start(onChunk = { _, _ -> }, onError = { _errorBanner.value = it })
        }
    }

    fun stopMicTest() {
        if (_isMicTesting.value) { audioEngine.stop(); _isMicTesting.value = false }
    }

    fun sendStopTask() { client.sendControl("stop_task") }

    fun sendTextCommand(text: String) {
        val lang = settings.value.voiceLanguage.wireValue.let { if (it == "auto") "en" else it }
        if (client.sendTextCommand(text, lang)) {
            _history.value = listOf(TranscriptEntry(UUID.randomUUID().toString(), text, isReply = false)) + _history.value
        }
    }

    fun setPermissionDeniedError() {
        _errorBanner.value = "Mic permission zaroori hai voice commands ke liye. App settings se allow karo."
    }

    fun onAppBackground() {
        disarmAutoAndStopMic(cancel = true)
        stopMicTest()
        if (settings.value.pauseInBackground && phase.value == LinkConnectionPhase.CONNECTED) {
            val s = settings.value
            client.sendViewSet(on = false, fps = s.screenFps, quality = s.screenQuality.value, maxW = s.screenMaxWidth, monitor = s.monitorId)
        }
    }

    fun onAppForeground() {
        val s = settings.value
        if (s.pauseInBackground && phase.value == LinkConnectionPhase.CONNECTED) {
            client.sendViewSet(on = true, fps = s.screenFps, quality = s.screenQuality.value, maxW = s.screenMaxWidth, monitor = s.monitorId)
        }
    }

    private fun collectLinkEvents() {
        viewModelScope.launch {
            client.events.collect { event ->
                when (event) {
                    is LinkIncoming.Ready -> {
                        _errorBanner.value = null
                        _monitors.value = event.monitors
                        val s = settings.value
                        val pickedMon = event.monitors.firstOrNull { it.id == s.monitorId }?.id
                            ?: event.monitors.firstOrNull { it.primary }?.id ?: 1
                        client.sendViewSet(on = true, fps = s.screenFps, quality = s.screenQuality.value, maxW = s.screenMaxWidth, monitor = pickedMon)
                        repo.appendConnectionEvent(ConnectionEvent(System.currentTimeMillis(), "Connected (${event.serverName})"))
                    }
                    is LinkIncoming.Pong -> _latencyMs.value = event.rttMs
                    is LinkIncoming.Status -> {
                        _agentStatus.value = event.status
                        if (!vad.isSpeechActive && !audioEngine.isCapturing.value) {
                            _micState.value = if (event.status.state == "transcribing") MicUiState.TRANSCRIBING else MicUiState.IDLE
                        } else if (autoArmed && !vad.isSpeechActive) {
                            _micState.value = if (event.status.state == "transcribing") MicUiState.TRANSCRIBING else MicUiState.AUTO_STANDBY
                        }
                    }
                    is LinkIncoming.Transcript -> {
                        if (event.text.isNotBlank()) {
                            _history.value = listOf(TranscriptEntry(event.utt.ifBlank { UUID.randomUUID().toString() }, event.text, isReply = false, lang = event.lang, final = event.final)) + _history.value
                        }
                        if (event.final) _micState.value = if (autoArmed) MicUiState.AUTO_STANDBY else MicUiState.IDLE
                    }
                    is LinkIncoming.Reply -> {
                        if (event.text.isNotBlank()) _history.value = listOf(TranscriptEntry(UUID.randomUUID().toString(), event.text, isReply = true, replyKind = event.kind)) + _history.value
                        _micState.value = if (autoArmed) MicUiState.AUTO_STANDBY else MicUiState.IDLE
                    }
                    is LinkIncoming.Plan -> _plan.value = event.items
                    is LinkIncoming.Monitors -> _monitors.value = event.items
                    is LinkIncoming.ProtocolError -> {
                        val friendly = LinkErrorMapper.friendlyMessage(event.code, event.msg)
                        _errorBanner.value = friendly
                        _micState.value = if (autoArmed) MicUiState.AUTO_STANDBY else MicUiState.IDLE
                        repo.appendConnectionEvent(ConnectionEvent(System.currentTimeMillis(), "${event.code}: $friendly", isError = true))
                    }
                }
            }
        }
    }

    private fun collectScreenFrames() {
        viewModelScope.launch(Dispatchers.Default) {
            for (frame in client.latestFrames) {
                BitmapFactory.decodeByteArray(frame.jpegBytes, 0, frame.jpegBytes.size)?.let {
                    _screenFrame.value = it.asImageBitmap()
                    frameCountWindow++
                }
            }
        }
    }

    private fun startFpsCounter() {
        viewModelScope.launch {
            while (true) { delay(1_000L); _actualFps.value = frameCountWindow; frameCountWindow = 0 }
        }
    }

    override fun onCleared() { super.onCleared(); audioEngine.stop(); client.disconnect() }
}
