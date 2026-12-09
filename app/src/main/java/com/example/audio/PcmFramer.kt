package com.example.audio

import com.example.link.BinaryFrames
import java.io.ByteArrayOutputStream

/**
 * Sample-aligned PCM16 (s16le, mono, 16 kHz) chunk framer.
 * Guarantees every emitted chunk is non-empty, even-length, and <= BinaryFrames.MAX_AUDIO_CHUNK_BYTES
 * (normal chunks exactly 3200 bytes = 100 ms).
 */
class PcmFramer(
    private val chunkSizeBytes: Int = AudioCaptureEngine.CHUNK_BYTES,
) {
    init {
        require(chunkSizeBytes >= 2 && chunkSizeBytes % 2 == 0) {
            "chunkSizeBytes must be even and >= 2"
        }
        require(chunkSizeBytes <= BinaryFrames.MAX_AUDIO_CHUNK_BYTES) {
            "chunkSizeBytes exceeds max limit"
        }
    }

    data class EncodedAudioChunk(
        val pcmBytes: ByteArray,
        val isLast: Boolean,
    )

    data class Summary(
        val chunkCount: Int,
        val totalBytes: Int,
        val lastChunkBytes: Int,
    ) {
        fun formatLog(): String = if (chunkCount == 0) {
            "Audio: 0 chunks sent"
        } else {
            val formattedTotal = "%,d".format(totalBytes).replace(',', ' ')
            "sent $chunkCount chunks, $formattedTotal bytes, last=$lastChunkBytes"
        }
    }

    private val lock = Any()
    private val buffer = ByteArrayOutputStream()
    private var active = false
    private var closed = false
    private var chunkCount = 0
    private var totalBytes = 0
    private var lastChunkBytes = 0

    fun beginUtterance() {
        synchronized(lock) {
            buffer.reset()
            active = true
            closed = false
            chunkCount = 0
            totalBytes = 0
            lastChunkBytes = 0
        }
    }

    fun pushPcm(input: ByteArray): List<EncodedAudioChunk> {
        if (input.isEmpty()) return emptyList()
        synchronized(lock) {
            if (!active || closed) return emptyList()
            buffer.write(input)
            val all = buffer.toByteArray()
            if (all.size < chunkSizeBytes) return emptyList()

            val out = mutableListOf<EncodedAudioChunk>()
            var offset = 0
            while (all.size - offset >= chunkSizeBytes) {
                val slice = all.copyOfRange(offset, offset + chunkSizeBytes)
                out += recordChunk(slice, isLast = false)
                offset += chunkSizeBytes
            }
            buffer.reset()
            if (offset < all.size) {
                buffer.write(all, offset, all.size - offset)
            }
            return out
        }
    }

    /**
     * Flushes any even-length non-empty remainder as final chunk with LAST flag.
     * If fewer than 2 bytes remain, returns null (never emits an empty or odd frame).
     */
    fun finishUtterance(): Pair<EncodedAudioChunk?, Summary> {
        synchronized(lock) {
            if (!active || closed) {
                return null to Summary(chunkCount, totalBytes, lastChunkBytes)
            }
            closed = true
            active = false
            val rem = buffer.toByteArray()
            buffer.reset()
            val usableEvenBytes = rem.size - (rem.size % 2)
            val last = if (usableEvenBytes >= 2) {
                recordChunk(rem.copyOf(usableEvenBytes), isLast = true)
            } else {
                null
            }
            return last to Summary(chunkCount, totalBytes, lastChunkBytes)
        }
    }

    fun cancelUtterance(): Summary {
        synchronized(lock) {
            buffer.reset()
            active = false
            closed = true
            return Summary(chunkCount, totalBytes, lastChunkBytes)
        }
    }

    private fun recordChunk(pcm: ByteArray, isLast: Boolean): EncodedAudioChunk {
        chunkCount++
        totalBytes += pcm.size
        lastChunkBytes = pcm.size
        return EncodedAudioChunk(pcmBytes = pcm, isLast = isLast)
    }
}
