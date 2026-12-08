package com.example

import android.app.Application
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioCaptureEngine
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

    val settings: StateFlow<FultosSettings> = repo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = FultosSettings(),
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

    private var activeUttId: String? = null
    private var frameCountWindow = 0

    init {
        viewModelScope.launch { repo.ensureDevId() }
        collectLinkEvents()
        collectScreenFrames()
        startFpsCounter()
    }

    fun connectWith(ip: String, port: Int, rawKey: String) {
        viewModelScope.launch {
            _errorBanner.value = null
            val devId = settings.value.devId.ifBlank { repo.ensureDevId() }
            repo.saveConnection(ip, port, rawKey)
            repo.appendConnectionEvent(ConnectionEvent(System.currentTimeMillis(), "Connecting $ip:$port"))
            client.connect(
                LinkEndpointConfig(
                    host = ip,
                    port = port,
                    pairingKey = rawKey,
                    deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
                    devId = devId,
                    appVersion = BuildConfig.VERSION_NAME,
                )
            )
        }
    }

    fun connectSaved() {
        val s = settings.value
        if (s.hasSavedEndpoint) connectWith(s.serverIp, s.port, s.pairingKey)
    }

    fun disconnect() {
        stopMic(cancel = true)
        client.disconnect()
        _screenFrame.value = null
        viewModelScope.launch {
            repo.appendConnectionEvent(ConnectionEvent(System.currentTimeMillis(), "Disconnected"))
        }
    }

    fun forgetSavedKey() {
        viewModelScope.launch { repo.forgetSavedKey() }
    }

    fun saveVoice(mode: VoiceMode, lang: VoiceLanguage) {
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
            onMaxDurationReached = { finishMicStop("released") },
            onError = { msg ->
                _errorBanner.value = msg
                _micState.value = MicUiState.IDLE
            },
        )
        _micState.value = if (started) MicUiState.RECORDING else MicUiState.IDLE
    }

    fun stopMic(cancel: Boolean = false) {
        if (_micState.value != MicUiState.RECORDING) return
        val reason = if (cancel) "cancel" else if (settings.value.voiceMode == VoiceMode.TOGGLE) "toggled" else "released"
        finishMicStop(reason)
    }

    private fun finishMicStop(reason: String) {
        val utt = activeUttId
        audioEngine.stop {
            if (reason != "cancel") client.sendAudioChunk(ByteArray(0), isLast = true)
        }
        if (utt != null) client.sendAudioStop(utt, reason)
        activeUttId = null
        _micState.value = if (reason == "cancel") MicUiState.IDLE else MicUiState.SENDING
    }

    fun toggleMic() {
        if (_micState.value == MicUiState.RECORDING) stopMic(cancel = false) else startMicRecording()
    }

    fun toggleMicTest() {
        if (_isMicTesting.value) {
            stopMicTest()
        } else {
            stopMic(cancel = true)
            val ok = audioEngine.start(onChunk = { _, _ -> }, onError = { _errorBanner.value = it })
            _isMicTesting.value = ok
        }
    }

    fun stopMicTest() {
        if (_isMicTesting.value) {
            audioEngine.stop()
            _isMicTesting.value = false
        }
    }

    fun sendStopTask() {
        client.sendControl("stop_task")
    }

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
        stopMic(cancel = true)
        stopMicTest()
        if (settings.value.pauseInBackground && phase.value == LinkConnectionPhase.CONNECTED) {
            client.sendViewSet(on = false, fps = settings.value.screenFps, quality = settings.value.screenQuality.value, maxW = settings.value.screenMaxWidth, monitor = settings.value.monitorId)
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
                        _micState.value = when (event.status.state) {
                            "transcribing" -> MicUiState.TRANSCRIBING
                            "listening" -> if (audioEngine.isCapturing.value) MicUiState.RECORDING else MicUiState.IDLE
                            else -> if (!audioEngine.isCapturing.value) MicUiState.IDLE else _micState.value
                        }
                    }
                    is LinkIncoming.Transcript -> {
                        if (event.text.isNotBlank()) {
                            _history.value = listOf(TranscriptEntry(event.utt.ifBlank { UUID.randomUUID().toString() }, event.text, isReply = false, lang = event.lang, final = event.final)) + _history.value
                        }
                        if (event.final) _micState.value = MicUiState.IDLE
                    }
                    is LinkIncoming.Reply -> {
                        if (event.text.isNotBlank()) {
                            _history.value = listOf(TranscriptEntry(UUID.randomUUID().toString(), event.text, isReply = true, replyKind = event.kind)) + _history.value
                        }
                        _micState.value = MicUiState.IDLE
                    }
                    is LinkIncoming.Plan -> _plan.value = event.items
                    is LinkIncoming.Monitors -> _monitors.value = event.items
                    is LinkIncoming.ProtocolError -> {
                        val friendly = LinkErrorMapper.friendlyMessage(event.code, event.msg)
                        _errorBanner.value = friendly
                        _micState.value = MicUiState.IDLE
                        repo.appendConnectionEvent(ConnectionEvent(System.currentTimeMillis(), "${event.code}: $friendly", isError = true))
                    }
                }
            }
        }
    }

    private fun collectScreenFrames() {
        viewModelScope.launch(Dispatchers.Default) {
            for (frame in client.latestFrames) {
                val bmp = BitmapFactory.decodeByteArray(frame.jpegBytes, 0, frame.jpegBytes.size)
                if (bmp != null) {
                    _screenFrame.value = bmp.asImageBitmap()
                    frameCountWindow++
                }
            }
        }
    }

    private fun startFpsCounter() {
        viewModelScope.launch {
            while (true) {
                delay(1_000L)
                _actualFps.value = frameCountWindow
                frameCountWindow = 0
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioEngine.stop()
        client.disconnect()
    }
}
