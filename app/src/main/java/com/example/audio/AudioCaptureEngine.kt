package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Captures 16 kHz mono s16le PCM in 100 ms chunks (3200 bytes) with RMS level metering.
 */
class AudioCaptureEngine(private val scope: CoroutineScope) {

    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()

    private val _isCapturing = MutableStateFlow(false)
    val isCapturing: StateFlow<Boolean> = _isCapturing.asStateFlow()

    private var recordJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var aec: AcousticEchoCanceler? = null
    private var ns: NoiseSuppressor? = null

    @SuppressLint("MissingPermission")
    fun start(
        onChunk: (bytes: ByteArray, isLast: Boolean) -> Unit,
        onMaxDurationReached: () -> Unit = {},
        onError: (String) -> Unit = {},
    ): Boolean {
        if (_isCapturing.value) return false
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
        if (minBuf <= 0) {
            onError("Mic hardware initialize nahi ho paaya.")
            return false
        }
        val bufferSize = maxOf(minBuf * 2, CHUNK_BYTES * 4)
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                SAMPLE_RATE,
                CHANNEL_CONFIG,
                AUDIO_FORMAT,
                bufferSize,
            )
        } catch (t: Throwable) {
            onError(t.message ?: "Mic start failed")
            return false
        }
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            onError("AudioRecord initialize nahi hua.")
            return false
        }

        if (AcousticEchoCanceler.isAvailable()) {
            aec = AcousticEchoCanceler.create(recorder.audioSessionId)?.apply { enabled = true }
        }
        if (NoiseSuppressor.isAvailable()) {
            ns = NoiseSuppressor.create(recorder.audioSessionId)?.apply { enabled = true }
        }

        audioRecord = recorder
        _isCapturing.value = true
        recorder.startRecording()

        recordJob = scope.launch(Dispatchers.IO) {
            val chunk = ByteArray(CHUNK_BYTES)
            val startedAt = System.currentTimeMillis()
            try {
                while (isActive && _isCapturing.value) {
                    var offset = 0
                    while (offset < CHUNK_BYTES && isActive && _isCapturing.value) {
                        val read = recorder.read(chunk, offset, CHUNK_BYTES - offset)
                        if (read <= 0) break
                        offset += read
                    }
                    if (offset > 0) {
                        val slice = if (offset == CHUNK_BYTES) chunk.copyOf() else chunk.copyOf(offset)
                        _level.value = computeNormalizedLevel(slice)
                        val elapsed = System.currentTimeMillis() - startedAt
                        val timedOut = elapsed >= MAX_UTTERANCE_MS
                        onChunk(slice, timedOut)
                        if (timedOut) {
                            _isCapturing.value = false
                            onMaxDurationReached()
                            break
                        }
                    }
                }
            } finally {
                releaseHardware()
                _level.value = 0f
            }
        }
        return true
    }

    fun stop(sendFinalMarker: ((ByteArray) -> Unit)? = null) {
        if (!_isCapturing.value) return
        _isCapturing.value = false
        recordJob?.cancel()
        recordJob = null
        releaseHardware()
        _level.value = 0f
        sendFinalMarker?.invoke(ByteArray(0))
    }

    private fun releaseHardware() {
        runCatching { aec?.release() }
        runCatching { ns?.release() }
        aec = null
        ns = null
        audioRecord?.let { rec ->
            runCatching {
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) rec.stop()
            }
            runCatching { rec.release() }
        }
        audioRecord = null
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        const val CHUNK_BYTES = 3200 // 100 ms * 16000 Hz * 2 bytes (mono s16le)
        const val MAX_UTTERANCE_MS = 60_000L
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT

        fun computeNormalizedLevel(pcmS16Le: ByteArray): Float {
            if (pcmS16Le.size < 2) return 0f
            var sumSq = 0.0
            var samples = 0
            var i = 0
            while (i + 1 < pcmS16Le.size) {
                val lo = pcmS16Le[i].toInt() and 0xFF
                val hi = pcmS16Le[i + 1].toInt()
                val sample = ((hi shl 8) or lo).toShort().toDouble()
                sumSq += sample * sample
                samples++
                i += 2
            }
            if (samples == 0) return 0f
            val rms = sqrt(sumSq / samples) / 32768.0
            return (rms * 4.5).toFloat().coerceIn(0f, 1f)
        }
    }
}
