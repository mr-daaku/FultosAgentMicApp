package com.example.audio

/**
 * Pure state machine for Voice Activity Detection (VAD) on 100 ms PCM chunks.
 * Keeps a short pre-roll buffer so speech onset isn't clipped, triggers start after
 * consecutive active frames, and triggers stop ("vad") after trailing silence.
 */
class VadDetector(
    private val speechThreshold: Float = 0.12f,
    private val silenceThreshold: Float = 0.06f,
    private val onsetFrames: Int = 2,
    private val trailingSilenceFrames: Int = 12, // 12 * 100ms = 1.2s
    private val preRollFrames: Int = 3,
    private val maxUtteranceFrames: Int = 600, // 60s
) {
    sealed class Action {
        data object None : Action()
        data class StartSpeech(val preRollChunks: List<ByteArray>) : Action()
        data class SpeechChunk(val chunk: ByteArray) : Action()
        data class StopSpeech(val lastChunk: ByteArray, val reason: String = "vad") : Action()
    }

    private val preRoll = ArrayDeque<ByteArray>(preRollFrames + 1)
    private var activeSpeech = false
    private var consecutiveSpeech = 0
    private var consecutiveSilence = 0
    private var activeFrameCount = 0

    val isSpeechActive: Boolean get() = activeSpeech

    fun reset() {
        preRoll.clear()
        activeSpeech = false
        consecutiveSpeech = 0
        consecutiveSilence = 0
        activeFrameCount = 0
    }

    fun onChunk(chunk: ByteArray, level: Float): Action {
        if (!activeSpeech) {
            if (preRoll.size >= preRollFrames) preRoll.removeFirst()
            preRoll.addLast(chunk)

            if (level >= speechThreshold) {
                consecutiveSpeech++
                if (consecutiveSpeech >= onsetFrames) {
                    activeSpeech = true
                    consecutiveSilence = 0
                    activeFrameCount = preRoll.size
                    val buffered = preRoll.toList()
                    preRoll.clear()
                    return Action.StartSpeech(buffered)
                }
            } else {
                consecutiveSpeech = 0
            }
            return Action.None
        }

        activeFrameCount++
        if (activeFrameCount >= maxUtteranceFrames) {
            reset()
            return Action.StopSpeech(chunk, reason = "vad")
        }

        if (level < silenceThreshold) {
            consecutiveSilence++
            if (consecutiveSilence >= trailingSilenceFrames) {
                reset()
                return Action.StopSpeech(chunk, reason = "vad")
            }
        } else {
            consecutiveSilence = 0
        }
        return Action.SpeechChunk(chunk)
    }
}
