package com.example

import com.example.audio.VadDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VadDetectorTest {

    @Test
    fun `vad triggers start after onset frames and stops with reason vad after trailing silence`() {
        val vad = VadDetector(
            speechThreshold = 0.12f,
            silenceThreshold = 0.06f,
            onsetFrames = 2,
            trailingSilenceFrames = 3,
            preRollFrames = 2,
        )
        val quiet = ByteArray(3200) { 1 }
        val loud = ByteArray(3200) { 2 }

        assertEquals(VadDetector.Action.None, vad.onChunk(quiet, 0.02f))
        assertEquals(VadDetector.Action.None, vad.onChunk(loud, 0.25f))
        val start = vad.onChunk(loud, 0.30f)
        assertTrue(start is VadDetector.Action.StartSpeech)
        assertEquals(2, (start as VadDetector.Action.StartSpeech).preRollChunks.size)
        assertTrue(vad.isSpeechActive)

        assertTrue(vad.onChunk(loud, 0.20f) is VadDetector.Action.SpeechChunk)
        assertTrue(vad.onChunk(quiet, 0.01f) is VadDetector.Action.SpeechChunk)
        assertTrue(vad.onChunk(quiet, 0.01f) is VadDetector.Action.SpeechChunk)
        val stop = vad.onChunk(quiet, 0.01f)
        assertTrue(stop is VadDetector.Action.StopSpeech)
        assertEquals("vad", (stop as VadDetector.Action.StopSpeech).reason)
        assertFalse(vad.isSpeechActive)
    }
}
