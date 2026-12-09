package com.example.audio

import com.example.data.VoiceLanguage
import com.example.data.VoiceMode
import com.example.ui.home.MicUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Coordinates manual/VAD voice utterances, sample-aligned PCM framing,
 * 20 s transcribing timeout recovery, and socket-drop resets.
 */
class VoiceUtteranceController(
    private val scope: CoroutineScope,
    private val audioEngine: AudioCaptureEngine,
    private val sendAudioStart: (utt: String, mode: String, lang: String) -> Boolean,
    private val sendAudioChunk: (pcm: ByteArray, isLast: Boolean) -> Boolean,
    private val sendAudioStop: (utt: String, reason: String) -> Boolean,
    private val onToastError: (String, logEvent: Boolean) -> Unit,
    private val onLogInfo: (String) -> Unit,
    private val transcribingTimeoutMs: Long = 20_000L,
) {
    private val framer = PcmFramer()
    private val vad = VadDetector()
    private val _micState = MutableStateFlow(MicUiState.IDLE)
    val micState: StateFlow<MicUiState> = _micState.asStateFlow()

    private val _isMicTesting = MutableStateFlow(false)
    val isMicTesting: StateFlow<Boolean> = _isMicTesting.asStateFlow()

    private var activeUttId: String? = null
    private var autoArmed = false
    private var vadSentChunks = 0
    private var vadSentBytes = 0
    private var vadLastChunkBytes = 0
    private var timeoutJob: Job? = null

    fun startManual(voiceMode: VoiceMode, language: VoiceLanguage) {
        if (_micState.value == MicUiState.RECORDING) return
        stopMicTest()
        cancelTimeout()
        val utt = UUID.randomUUID().toString()
        if (!sendAudioStart(utt, voiceMode.wireValue, language.wireValue)) {
            _micState.value = MicUiState.IDLE
            onToastError("PC connected nahi hai — voice start nahi hua.", true)
            return
        }
        activeUttId = utt
        framer.beginUtterance()
        val started = audioEngine.start(
            onPcmRead = { raw ->
                framer.pushPcm(raw).forEach { chunk ->
                    sendAudioChunk(chunk.pcmBytes, chunk.isLast)
                }
            },
            onMaxDurationReached = { stopManual(cancel = false, voiceMode = voiceMode) },
            onError = { msg ->
                activeUttId = null
                framer.cancelUtterance()
                _micState.value = MicUiState.IDLE
                onToastError(msg, true)
            },
        )
        if (!started) {
            framer.cancelUtterance()
            sendAudioStop(utt, "cancel")
            activeUttId = null
            _micState.value = MicUiState.IDLE
        } else {
            _micState.value = MicUiState.RECORDING
        }
    }

    fun stopManual(cancel: Boolean, voiceMode: VoiceMode) {
        if (autoArmed) {
            disarmAuto(cancel = cancel)
            return
        }
        if (_micState.value != MicUiState.RECORDING) return
        val reason = if (cancel) "cancel" else if (voiceMode == VoiceMode.TOGGLE) "toggled" else "released"
        audioEngine.stop()
        val utt = activeUttId
        activeUttId = null
        if (cancel) {
            framer.cancelUtterance()
            if (utt != null) sendAudioStop(utt, "cancel")
            onLogInfo("Audio cancelled")
            _micState.value = MicUiState.IDLE
            return
        }
        val (lastChunk, summary) = framer.finishUtterance()
        if (lastChunk != null) sendAudioChunk(lastChunk.pcmBytes, true)
        if (utt != null) sendAudioStop(utt, reason)
        onLogInfo(summary.formatLog())
        _micState.value = MicUiState.SENDING
        armTranscribingTimeout()
    }

    fun toggleMic(voiceMode: VoiceMode, language: VoiceLanguage) {
        if (voiceMode == VoiceMode.AUTO) {
            if (autoArmed) disarmAuto(cancel = true) else startAutoVad(language)
        } else {
            if (_micState.value == MicUiState.RECORDING) stopManual(false, voiceMode) else startManual(voiceMode, language)
        }
    }

    private fun startAutoVad(language: VoiceLanguage) {
        stopMicTest(); vad.reset(); framer.beginUtterance(); autoArmed = true
        val ok = audioEngine.start(
            onPcmRead = { raw -> framer.pushPcm(raw).forEach { aligned -> handleVadChunk(aligned.pcmBytes, language) } },
            onError = { msg -> autoArmed = false; framer.cancelUtterance(); _micState.value = MicUiState.IDLE; onToastError(msg, true) },
        )
        if (!ok) {
            autoArmed = false; framer.cancelUtterance(); _micState.value = MicUiState.IDLE
        } else {
            _micState.value = MicUiState.AUTO_STANDBY
        }
    }

    private fun handleVadChunk(alignedPcm: ByteArray, language: VoiceLanguage) {
        if (!autoArmed) return
        val level = AudioCaptureEngine.computeNormalizedLevel(alignedPcm)
        when (val action = vad.onChunk(alignedPcm, level)) {
            is VadDetector.Action.None -> Unit
            is VadDetector.Action.StartSpeech -> {
                val utt = UUID.randomUUID().toString()
                if (!sendAudioStart(utt, VoiceMode.AUTO.wireValue, language.wireValue)) return
                activeUttId = utt; vadSentChunks = 0; vadSentBytes = 0; vadLastChunkBytes = 0
                action.preRollChunks.forEach { sendVadChunk(it, false) }
                _micState.value = MicUiState.RECORDING
            }
            is VadDetector.Action.SpeechChunk -> sendVadChunk(action.chunk, false)
            is VadDetector.Action.StopSpeech -> {
                sendVadChunk(action.lastChunk, true)
                activeUttId?.let { sendAudioStop(it, action.reason) }
                activeUttId = null
                onLogInfo(PcmFramer.Summary(vadSentChunks, vadSentBytes, vadLastChunkBytes).formatLog())
                _micState.value = MicUiState.SENDING
                armTranscribingTimeout()
            }
        }
    }

    private fun sendVadChunk(pcm: ByteArray, isLast: Boolean) {
        if (sendAudioChunk(pcm, isLast)) { vadSentChunks++; vadSentBytes += pcm.size; vadLastChunkBytes = pcm.size }
    }

    fun disarmAuto(cancel: Boolean) {
        val wasSpeaking = vad.isSpeechActive || _micState.value == MicUiState.RECORDING
        autoArmed = false; vad.reset(); audioEngine.stop()
        val (lastChunk, _) = framer.finishUtterance()
        val utt = activeUttId; activeUttId = null
        if (wasSpeaking && utt != null) {
            if (!cancel && lastChunk != null) sendVadChunk(lastChunk.pcmBytes, true)
            sendAudioStop(utt, if (cancel) "cancel" else "vad")
            if (!cancel) onLogInfo(PcmFramer.Summary(vadSentChunks, vadSentBytes, vadLastChunkBytes).formatLog())
        }
        cancelTimeout(); _micState.value = MicUiState.IDLE
    }

    fun toggleMicTest() {
        if (_isMicTesting.value) stopMicTest() else {
            disarmAuto(cancel = true)
            _isMicTesting.value = audioEngine.start(onPcmRead = {}, onError = { onToastError(it, true) })
        }
    }

    fun stopMicTest() { if (_isMicTesting.value) { audioEngine.stop(); _isMicTesting.value = false } }

    fun onServerStatus(state: String) {
        when (state) {
            "transcribing" -> if (!vad.isSpeechActive && !audioEngine.isCapturing.value) {
                _micState.value = MicUiState.TRANSCRIBING
                if (timeoutJob == null) armTranscribingTimeout()
            }
            "idle", "working", "thinking", "paused" -> if (!audioEngine.isCapturing.value) {
                cancelTimeout()
                _micState.value = if (autoArmed) MicUiState.AUTO_STANDBY else MicUiState.IDLE
            }
        }
    }

    fun onUtteranceCompleted() {
        cancelTimeout()
        if (!audioEngine.isCapturing.value || autoArmed) {
            _micState.value = if (autoArmed && !vad.isSpeechActive) MicUiState.AUTO_STANDBY else if (!audioEngine.isCapturing.value) MicUiState.IDLE else _micState.value
        }
    }

    fun onSocketDropped(): Boolean {
        val wasBusy = _micState.value in setOf(MicUiState.RECORDING, MicUiState.SENDING, MicUiState.TRANSCRIBING) || autoArmed
        autoArmed = false; vad.reset(); audioEngine.stop(); framer.cancelUtterance(); cancelTimeout(); activeUttId = null
        _micState.value = MicUiState.IDLE
        return wasBusy
    }

    private fun armTranscribingTimeout() {
        cancelTimeout()
        timeoutJob = scope.launch {
            delay(transcribingTimeoutMs); timeoutJob = null
            if (_micState.value == MicUiState.SENDING || _micState.value == MicUiState.TRANSCRIBING) {
                _micState.value = if (autoArmed) MicUiState.AUTO_STANDBY else MicUiState.IDLE
                onToastError("PC ne jawab nahi diya — dobara bolo", true)
            }
        }
    }

    private fun cancelTimeout() { timeoutJob?.cancel(); timeoutJob = null }
}
