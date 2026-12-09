package com.example

import com.example.audio.AudioCaptureEngine
import com.example.audio.PcmFramer
import com.example.audio.VoiceUtteranceController
import com.example.ui.home.MicUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import kotlin.random.Random

class PcmFramerTest {

    @Test
    fun `random unaligned reads produce 3200-byte aligned chunks and byte-identical PCM`() {
        val framer = PcmFramer()
        val rng = Random(42)
        val totalInput = ByteArray(13_450) { (it * 7 + 3).toByte() }
        val emitted = mutableListOf<PcmFramer.EncodedAudioChunk>()

        framer.beginUtterance()
        var pos = 0
        while (pos < totalInput.size) {
            val step = rng.nextInt(1, 900).coerceAtMost(totalInput.size - pos)
            emitted += framer.pushPcm(totalInput.copyOfRange(pos, pos + step))
            pos += step
        }
        val (last, summary) = framer.finishUtterance()
        if (last != null) emitted += last

        assertTrue(emitted.dropLast(1).all { it.pcmBytes.size == 3200 && !it.isLast })
        assertNotNull(last)
        assertTrue(last!!.isLast)
        assertEquals(650, last.pcmBytes.size) // 13450 = 4*3200 + 650

        val reassembled = ByteArrayOutputStream()
        emitted.forEach { chunk ->
            assertTrue(chunk.pcmBytes.isNotEmpty())
            assertEquals(0, chunk.pcmBytes.size % 2)
            reassembled.write(chunk.pcmBytes)
        }
        assertArrayEquals(totalInput, reassembled.toByteArray())
        assertEquals("sent 5 chunks, 13 450 bytes, last=650", summary.formatLog())
    }

    @Test
    fun `exact multiple does not emit empty trailing frame on finish`() {
        val framer = PcmFramer()
        framer.beginUtterance()
        val first = framer.pushPcm(ByteArray(6400) { 0x11 })
        assertEquals(2, first.size)
        val (last, summary) = framer.finishUtterance()
        assertNull(last)
        assertEquals(2, summary.chunkCount)
        assertEquals(6400, summary.totalBytes)
        assertEquals(3200, summary.lastChunkBytes)
    }

    @Test
    fun `nothing left or 1 odd trailing byte emits no empty or odd frame`() {
        val framer = PcmFramer()
        framer.beginUtterance()
        assertTrue(framer.pushPcm(byteArrayOf(0x01)).isEmpty())
        val (last, summary) = framer.finishUtterance()
        assertNull(last)
        assertEquals(0, summary.chunkCount)
    }

    @Test
    fun `cancel discards buffered bytes and blocks subsequent pushes`() {
        val framer = PcmFramer()
        framer.beginUtterance()
        assertTrue(framer.pushPcm(ByteArray(1000) { 0x22 }).isEmpty())
        framer.cancelUtterance()
        assertTrue(framer.pushPcm(ByteArray(5000) { 0x33 }).isEmpty())
        val (lastAfterCancel, _) = framer.finishUtterance()
        assertNull(lastAfterCancel)
    }

    @Test
    fun `transcribing timeout resets mic state and drop resets controller`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        var toastMsg: String? = null
        val controller = VoiceUtteranceController(
            scope = scope,
            audioEngine = AudioCaptureEngine(scope),
            sendAudioStart = { _, _, _ -> true },
            sendAudioChunk = { _, _ -> true },
            sendAudioStop = { _, _ -> true },
            onToastError = { msg, _ -> toastMsg = msg },
            onLogInfo = {},
            transcribingTimeoutMs = 120L,
        )
        try {
            controller.onServerStatus("transcribing")
            assertEquals(MicUiState.TRANSCRIBING, controller.micState.value)
            delay(250L)
            assertEquals(MicUiState.IDLE, controller.micState.value)
            assertEquals("PC ne jawab nahi diya — dobara bolo", toastMsg)

            controller.onServerStatus("transcribing")
            assertTrue(controller.onSocketDropped())
            assertEquals(MicUiState.IDLE, controller.micState.value)
        } finally {
            scope.cancel()
        }
    }
}
