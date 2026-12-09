package com.example

import com.example.link.AuthCrypto
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight RFC-6455 WebSocket mock server implementing Fultos Link Protocol v1 for JVM E2E tests.
 */
class MockPcServer(
    private val expectedKey: String = "K7QM92XD4T8Z",
    private val errorOnStopCode: String? = null,
    private val dropAfterAudioChunks: Int = 0,
    private val hangOnStop: Boolean = false,
) : AutoCloseable {
    private val server = ServerSocket(0)
    val port: Int get() = server.localPort

    private val running = AtomicBoolean(true)
    val receivedAudioChunks = CopyOnWriteArrayList<ByteArray>()
    val receivedTexts = CopyOnWriteArrayList<String>()
    val connectedLatch = CountDownLatch(1)
    private var currentOut: OutputStream? = null
    private var currentSocket: Socket? = null

    private val thread = Thread {
        while (running.get()) {
            val socket = runCatching { server.accept() }.getOrNull() ?: break
            Thread { handleClient(socket) }.start()
        }
    }.apply { isDaemon = true; start() }

    private fun handleClient(socket: Socket) {
        socket.use { sock ->
            currentSocket = sock
            val input = sock.getInputStream()
            val out = sock.getOutputStream()
            currentOut = out
            if (!performUpgrade(input, out)) return

            val dis = DataInputStream(input)
            var devId = ""
            val nonce = "00112233445566778899aabbccddeeff"
            var ready = false

            while (running.get() && !sock.isClosed) {
                val frame = readFrame(dis) ?: break
                if (frame.opcode == 8) break
                if (frame.opcode == 2) {
                    if (frame.payload.size < 6 || (frame.payload[0].toInt() and 0xFF) == 2) {
                        val pcmLen = frame.payload.size - 6
                        if (pcmLen <= 0 || pcmLen % 2 != 0 || pcmLen > 65536) {
                            sendText(out, """{"t":"error","code":"BAD_MEDIA","msg":"Invalid PCM16 sample length."}""")
                            sendClose(out)
                            break
                        }
                        receivedAudioChunks.add(frame.payload)
                        if (dropAfterAudioChunks > 0 && receivedAudioChunks.size >= dropAfterAudioChunks) {
                            sock.close()
                            break
                        }
                    }
                    continue
                }
                if (frame.opcode != 1) continue
                val msg = frame.payload.toString(StandardCharsets.UTF_8)
                receivedTexts.add(msg)
                when {
                    !ready && msg.contains("\"t\":\"hello\"") -> {
                        devId = extractJsonString(msg, "dev_id")
                        sendText(out, """{"t":"challenge","v":1,"nonce":"$nonce","server":"FultosAgent","ver":"0.5.0"}""")
                    }
                    !ready && msg.contains("\"t\":\"auth\"") -> {
                        val mac = extractJsonString(msg, "mac")
                        val expected = AuthCrypto.computeAuthMac(expectedKey, nonce, devId)
                        if (mac == expected) {
                            ready = true
                            sendText(out, """{"t":"ready","session":"s-1","features":{"view":true,"audio":true,"stt":"local","pc_mic":false,"confirm":false},"monitors":[{"id":1,"w":1920,"h":1080,"primary":true}]}""")
                            sendScreenFrame(out, seq = 1, w = 320, h = 180)
                            connectedLatch.countDown()
                        } else {
                            sendText(out, """{"t":"error","code":"BAD_KEY","msg":"Bad pairing key"}""")
                            sendClose(out)
                            break
                        }
                    }
                    ready && msg.contains("\"t\":\"ping\"") -> {
                        val ts = Regex("\"ts\":(\\d+)").find(msg)?.groupValues?.get(1) ?: "0"
                        sendText(out, """{"t":"pong","ts":$ts}""")
                    }
                    ready && msg.contains("\"t\":\"audio.stop\"") -> when {
                        hangOnStop -> sendText(out, """{"t":"status","state":"transcribing","task":"Voice","step":"1/2","detail":"Stuck"}""")
                        errorOnStopCode != null -> {
                            sendText(out, """{"t":"error","code":"$errorOnStopCode","msg":"Simulated $errorOnStopCode"}""")
                            sendText(out, """{"t":"status","state":"idle","task":"Ready","step":"0/0","detail":""}""")
                        }
                        else -> {
                            sendText(out, """{"t":"transcript","utt":"u1","text":"Open browser","final":true,"lang":"en","source":"phone"}""")
                            sendText(out, """{"t":"status","state":"working","task":"Opening browser","step":"2/4","detail":"Running"}""")
                            sendText(out, """{"t":"plan","items":[{"id":1,"goal":"Listen","status":"done"},{"id":2,"goal":"Open browser","status":"doing"}]}""")
                            sendText(out, """{"t":"reply","text":"Browser khol diya.","kind":"done"}""")
                        }
                    }
                    ready && msg.contains("\"action\":\"stop_task\"") -> {
                        sendText(out, """{"t":"status","state":"idle","task":"Stopped","step":"0/0","detail":""}""")
                    }
                }
            }
        }
    }

    fun dropActiveConnection() {
        runCatching { currentOut?.let { sendClose(it) } }
        runCatching { currentSocket?.close() }
    }

    private fun performUpgrade(input: InputStream, out: OutputStream): Boolean {
        val headers = StringBuilder()
        while (true) {
            val line = readAsciiLine(input) ?: return false
            if (line.isEmpty()) break
            headers.append(line).append("\r\n")
        }
        val key = Regex("Sec-WebSocket-Key:\\s*(\\S+)", RegexOption.IGNORE_CASE)
            .find(headers)?.groupValues?.get(1) ?: return false
        val acceptBytes = MessageDigest.getInstance("SHA-1")
            .digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray(StandardCharsets.US_ASCII))
        val accept = Base64.getEncoder().encodeToString(acceptBytes)
        val resp = "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: $accept\r\n\r\n"
        out.write(resp.toByteArray(StandardCharsets.US_ASCII))
        out.flush()
        return true
    }

    private fun sendScreenFrame(out: OutputStream, seq: Int, w: Int, h: Int) {
        val fakeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0xFF.toByte(), 0xD9.toByte())
        val payload = ByteBuffer.allocate(10 + fakeJpeg.size).order(ByteOrder.LITTLE_ENDIAN)
            .put(1.toByte()).put(1.toByte()).putInt(seq).putShort(w.toShort()).putShort(h.toShort())
            .put(fakeJpeg).array()
        sendFrame(out, opcode = 2, payload = payload)
    }

    private fun sendText(out: OutputStream, json: String) =
        sendFrame(out, opcode = 1, payload = json.toByteArray(StandardCharsets.UTF_8))

    private fun sendClose(out: OutputStream) = sendFrame(out, opcode = 8, payload = ByteArray(0))

    @Synchronized
    private fun sendFrame(out: OutputStream, opcode: Int, payload: ByteArray) {
        val header = ByteArrayOutputStream()
        header.write(0x80 or opcode)
        when {
            payload.size <= 125 -> header.write(payload.size)
            payload.size <= 65535 -> {
                header.write(126)
                header.write((payload.size shr 8) and 0xFF)
                header.write(payload.size and 0xFF)
            }
            else -> error("Payload too large for test server")
        }
        out.write(header.toByteArray())
        out.write(payload)
        out.flush()
    }

    private data class WsFrame(val opcode: Int, val payload: ByteArray)

    private fun readFrame(dis: DataInputStream): WsFrame? = runCatching {
        val b1 = dis.readUnsignedByte()
        val b2 = dis.readUnsignedByte()
        val opcode = b1 and 0x0F
        val masked = (b2 and 0x80) != 0
        var len = (b2 and 0x7F)
        if (len == 126) len = dis.readUnsignedShort()
        val mask = if (masked) ByteArray(4).also { dis.readFully(it) } else null
        val payload = ByteArray(len)
        dis.readFully(payload)
        if (mask != null) {
            for (i in payload.indices) payload[i] = (payload[i].toInt() xor mask[i % 4].toInt()).toByte()
        }
        WsFrame(opcode, payload)
    }.getOrNull()

    private fun readAsciiLine(input: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val c = input.read()
            if (c == -1) return null
            if (c == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(c.toChar())
        }
    }

    private fun extractJsonString(json: String, field: String): String =
        Regex("\"$field\"\\s*:\\s*\"([^\"]*)\"").find(json)?.groupValues?.get(1).orEmpty()

    override fun close() {
        running.set(false)
        runCatching { server.close() }
        thread.interrupt()
    }
}
