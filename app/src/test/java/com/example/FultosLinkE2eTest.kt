package com.example

import com.example.link.FultosLinkClient
import com.example.link.LinkConnectionPhase
import com.example.link.LinkEndpointConfig
import com.example.link.LinkIncoming
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
                client.connect(
                    LinkEndpointConfig(
                        host = "127.0.0.1",
                        port = server.port,
                        pairingKey = "k7qm-92xd-4t8z",
                        deviceName = "TestPhone",
                        devId = "device-1",
                    )
                )
                val ready = withTimeout(5_000) {
                    client.events.filterIsInstance<LinkIncoming.Ready>().first()
                }
                assertEquals("FultosAgent", ready.serverName)
                assertEquals(LinkConnectionPhase.CONNECTED, client.phase.value)

                // 2) Verify screen frame kind 1 received
                val frame = withTimeout(3_000) { client.latestFrames.receive() }
                assertEquals(320, frame.width)
                assertEquals(180, frame.height)

                // 3) Send audio.start + kind-2 3200-byte chunk + audio.stop
                assertTrue(client.sendAudioStart("u1", "hold", "auto"))
                assertTrue(client.sendAudioChunk(ByteArray(3200) { 0x12 }, isLast = false))
                assertTrue(client.sendAudioChunk(ByteArray(1600) { 0x34 }, isLast = true))
                assertTrue(client.sendAudioStop("u1", "released"))

                val reply = withTimeout(3_000) {
                    client.events.filterIsInstance<LinkIncoming.Reply>().first()
                }
                assertTrue(reply.text.contains("Browser"))
                assertTrue(server.receivedAudioChunks.size >= 2)

                // 4) Send control stop_task
                assertTrue(client.sendControl("stop_task"))
                val stoppedStatus = withTimeout(3_000) {
                    client.events.filterIsInstance<LinkIncoming.Status>().first { it.status.state == "idle" }
                }
                assertEquals("Stopped", stoppedStatus.status.task)

                // 5) Drop link and verify auto-reconnect works
                server.dropActiveConnection()
                val reconnectedReady = withTimeout(6_000) {
                    client.events.filterIsInstance<LinkIncoming.Ready>().first()
                }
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
                client.connect(
                    LinkEndpointConfig(
                        host = "127.0.0.1",
                        port = server.port,
                        pairingKey = "AAAA-BBBB-CCCC",
                        deviceName = "TestPhone",
                        devId = "device-2",
                    )
                )
                val err = withTimeout(5_000) {
                    client.events.filterIsInstance<LinkIncoming.ProtocolError>().first()
                }
                assertEquals("BAD_KEY", err.code)
            } finally {
                client.disconnect()
                scope.cancel()
            }
        }
    }
}
