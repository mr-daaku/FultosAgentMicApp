package com.example

import com.example.link.FultosLinkClient
import com.example.link.LinkConnectionPhase
import com.example.link.LinkEndpointConfig
import com.example.link.LinkErrorMapper
import com.example.link.LinkFallbackConnector
import com.example.link.LinkIncoming
import com.example.link.PairingQrPayload
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FultosLinkE2eTest {

    @Test
    fun `handshake screen frames audio chunks stop control and reconnect work end to end`() = runBlocking {
        MockPcServer(expectedKey = "K7QM92XD4T8Z").use { server ->
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val client = FultosLinkClient(scope)

            try {
                // 1) Connect with valid key
                val readyDeferred = async(start = CoroutineStart.UNDISPATCHED) {
                    client.events.filterIsInstance<LinkIncoming.Ready>().first()
                }
                client.connect(
                    LinkEndpointConfig(
                        host = "127.0.0.1",
                        port = server.port,
                        pairingKey = "k7qm-92xd-4t8z",
                        deviceName = "TestPhone",
                        devId = "device-1",
                    )
                )
                val ready = withTimeout(5_000) { readyDeferred.await() }
                assertEquals("FultosAgent", ready.serverName)
                assertEquals(LinkConnectionPhase.CONNECTED, client.phase.value)

                // 2) Verify screen frame kind 1 received
                val frame = withTimeout(3_000) { client.latestFrames.receive() }
                assertEquals(320, frame.width)
                assertEquals(180, frame.height)

                // 3) Send audio.start + kind-2 3200-byte chunk + audio.stop
                val replyDeferred = async(start = CoroutineStart.UNDISPATCHED) {
                    client.events.filterIsInstance<LinkIncoming.Reply>().first()
                }
                assertTrue(client.sendAudioStart("u1", "hold", "auto"))
                assertTrue(client.sendAudioChunk(ByteArray(3200) { 0x12 }, isLast = false))
                assertTrue(client.sendAudioChunk(ByteArray(1600) { 0x34 }, isLast = true))
                assertTrue(client.sendAudioStop("u1", "released"))

                val reply = withTimeout(3_000) { replyDeferred.await() }
                assertTrue(reply.text.contains("Browser"))
                assertTrue(server.receivedAudioChunks.size >= 2)

                // 4) Send control stop_task
                val stoppedDeferred = async(start = CoroutineStart.UNDISPATCHED) {
                    client.events.filterIsInstance<LinkIncoming.Status>().first { it.status.state == "idle" }
                }
                assertTrue(client.sendControl("stop_task"))
                val stoppedStatus = withTimeout(3_000) { stoppedDeferred.await() }
                assertEquals("Stopped", stoppedStatus.status.task)

                // 5) Drop link and verify auto-reconnect works
                val reconnectDeferred = async(start = CoroutineStart.UNDISPATCHED) {
                    client.events.filterIsInstance<LinkIncoming.Ready>().first()
                }
                server.dropActiveConnection()
                val reconnectedReady = withTimeout(6_000) { reconnectDeferred.await() }
                assertNotNull(reconnectedReady.session)
            } finally {
                client.disconnect()
                scope.cancel()
            }
        }
    }

    @Test
    fun `bad pairing key produces BAD_KEY protocol error and stops`() = runBlocking {
        MockPcServer(expectedKey = "K7QM92XD4T8Z").use { server ->
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val client = FultosLinkClient(scope)
            try {
                val errDeferred = async(start = CoroutineStart.UNDISPATCHED) {
                    client.events.filterIsInstance<LinkIncoming.ProtocolError>().first()
                }
                client.connect(
                    LinkEndpointConfig(
                        host = "127.0.0.1",
                        port = server.port,
                        pairingKey = "AAAA-BBBB-CCCC",
                        deviceName = "TestPhone",
                        devId = "device-2",
                    )
                )
                val err = withTimeout(5_000) { errDeferred.await() }
                assertEquals("BAD_KEY", err.code)
            } finally {
                client.disconnect()
                scope.cancel()
            }
        }
    }

    @Test
    fun `audio chunks blocked before start and after stop plus NO_PROVIDER error and alt host fallback work`() = runBlocking {
        MockPcServer(expectedKey = "K7QM92XD4T8Z", errorOnStopCode = "NO_PROVIDER").use { server ->
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val client = FultosLinkClient(scope)
            try {
                val payload = PairingQrPayload(
                    version = 1,
                    host = "192.0.2.1",
                    port = server.port,
                    formattedKey = "K7QM-92XD-4T8Z",
                    name = "Studio PC",
                    altHosts = listOf("127.0.0.1"),
                )
                val outcome = LinkFallbackConnector.probeReachableOrConnect(
                    client = client,
                    payload = payload,
                    deviceName = "TestPhone",
                    devId = "device-3",
                    appVersion = "0.3.0",
                    perHostTimeoutMs = 500L,
                )
                assertTrue(outcome is LinkFallbackConnector.Outcome.ReadyHost)
                assertEquals("127.0.0.1", (outcome as LinkFallbackConnector.Outcome.ReadyHost).host)

                assertEquals(false, client.sendAudioChunk(ByteArray(3200), isLast = false))

                val errDeferred = async(start = CoroutineStart.UNDISPATCHED) {
                    client.events.filterIsInstance<LinkIncoming.ProtocolError>().first()
                }
                assertTrue(client.sendAudioStart("u-err", "hold", "auto"))
                assertTrue(client.sendAudioChunk(ByteArray(3200) { 0x05 }, isLast = true))
                assertTrue(client.sendAudioStop("u-err", "released"))
                assertEquals(false, client.sendAudioChunk(ByteArray(3200), isLast = false))

                val err = withTimeout(3_000) { errDeferred.await() }
                assertEquals("NO_PROVIDER", err.code)
                assertTrue(LinkErrorMapper.friendlyMessage(err.code, err.msg).contains("speech-to-text provider set nahi hai"))
            } finally {
                client.disconnect()
                scope.cancel()
            }
        }
    }

    @Test
    fun `mock server rejects empty kind-2 audio payload with BAD_MEDIA`() = runBlocking {
        MockPcServer(expectedKey = "K7QM92XD4T8Z").use { server ->
            val okClient = okhttp3.OkHttpClient()
            val errorDeferred = kotlinx.coroutines.CompletableDeferred<String>()
            val ws = okClient.newWebSocket(
                okhttp3.Request.Builder().url("ws://127.0.0.1:${server.port}/link").build(),
                object : okhttp3.WebSocketListener() {
                    override fun onOpen(webSocket: okhttp3.WebSocket, response: okhttp3.Response) {
                        val headerOnly = byteArrayOf(2, 2, 1, 0, 0, 0)
                        webSocket.send(okio.ByteString.of(*headerOnly))
                    }

                    override fun onMessage(webSocket: okhttp3.WebSocket, text: String) {
                        if (text.contains("BAD_MEDIA")) errorDeferred.complete(text)
                    }
                },
            )
            val errJson = withTimeout(3_000) { errorDeferred.await() }
            assertTrue(errJson.contains("Invalid PCM16 sample length."))
            ws.close(1000, null)
            okClient.dispatcher.executorService.shutdown()
        }
    }
}


