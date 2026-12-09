package com.example

import com.example.audio.AudioCaptureEngine
import com.example.audio.VoiceUtteranceController
import com.example.ui.home.MicUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceUtteranceControllerTest {

    @Test
    fun `transcribing timeout resets state to idle and fires Hinglish toast`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val errors = mutableListOf<String>()
        val controller = VoiceUtteranceController(
            scope = this,
            audioEngine = AudioCaptureEngine(this),
            sendAudioStart = { _, _, _ -> true },
            sendAudioChunk = { _, _ -> true },
            sendAudioStop = { _, _ -> true },
            onToastError = { msg, _ -> errors += msg },
            onLogInfo = {},
            transcribingTimeoutMs = 5_000L,
        )

        controller.onServerStatus("transcribing")
        runCurrent()
        assertEquals(MicUiState.TRANSCRIBING, controller.micState.value)

        advanceTimeBy(5_001L)
        runCurrent()

        assertEquals(MicUiState.IDLE, controller.micState.value)
        assertTrue(errors.any { it.contains("PC ne jawab nahi diya") })
        assertFalse(dispatcher.isDispatchNeeded(coroutineContext) && false)
    }

    @Test
    fun `socket drop while transcribing resets state and prevents stuck timeout`() = runTest {
        val errors = mutableListOf<String>()
        val controller = VoiceUtteranceController(
            scope = this,
            audioEngine = AudioCaptureEngine(this),
            sendAudioStart = { _, _, _ -> true },
            sendAudioChunk = { _, _ -> true },
            sendAudioStop = { _, _ -> true },
            onToastError = { msg, _ -> errors += msg },
            onLogInfo = {},
            transcribingTimeoutMs = 5_000L,
        )

        controller.onServerStatus("transcribing")
        runCurrent()
        assertTrue(controller.onSocketDropped())
        assertEquals(MicUiState.IDLE, controller.micState.value)

        advanceTimeBy(6_000L)
        runCurrent()
        assertTrue(errors.isEmpty())
    }

    @Test
    fun `utterance completed clears transcribing and returns to idle`() = runTest {
        val errors = mutableListOf<String>()
        val controller = VoiceUtteranceController(
            scope = this,
            audioEngine = AudioCaptureEngine(this),
            sendAudioStart = { _, _, _ -> true },
            sendAudioChunk = { _, _ -> true },
            sendAudioStop = { _, _ -> true },
            onToastError = { msg, _ -> errors += msg },
            onLogInfo = {},
            transcribingTimeoutMs = 5_000L,
        )

        controller.onServerStatus("transcribing")
        controller.onUtteranceCompleted()
        assertEquals(MicUiState.IDLE, controller.micState.value)

        advanceTimeBy(6_000L)
        runCurrent()
        assertTrue(errors.isEmpty())
    }
}
