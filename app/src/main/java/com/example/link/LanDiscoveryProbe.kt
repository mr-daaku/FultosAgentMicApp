package com.example.link

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

data class LanProbeResult(
    val reachable: Boolean,
    val latencyMs: Long = 0L,
    val message: String,
)

data class DiscoveredPc(
    val name: String,
    val ip: String,
    val port: Int,
)

object LanDiscoveryProbe {

    suspend fun testTcpReachability(host: String, port: Int, timeoutMs: Int = 2500): LanProbeResult =
        withContext(Dispatchers.IO) {
            val start = System.currentTimeMillis()
            runCatching {
                Socket().use { sock ->
                    sock.connect(InetSocketAddress(host.trim(), port), timeoutMs)
                }
                val ms = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                LanProbeResult(
                    reachable = true,
                    latencyMs = ms,
                    message = "PC reachable hai ($host:$port · ${ms}ms) — Pairing key daal kar Connect karo.",
                )
            }.getOrElse {
                LanProbeResult(
                    reachable = false,
                    message = "PC tak reach nahi ho raha ($host:$port). Same Wi-Fi/hotspot, Link ON, aur PC par 'Allow LAN access' check karo.",
                )
            }
        }

    suspend fun discoverLanPc(discoveryPort: Int = 8767, timeoutMs: Int = 1500): DiscoveredPc? =
        withContext(Dispatchers.IO) {
            runCatching {
                DatagramSocket().use { sock ->
                    sock.broadcast = true
                    sock.soTimeout = timeoutMs
                    val query = "FULTOS?".toByteArray(Charsets.UTF_8)
                    val packet = DatagramPacket(
                        query,
                        query.size,
                        InetAddress.getByName("255.255.255.255"),
                        discoveryPort,
                    )
                    sock.send(packet)
                    val buf = ByteArray(1024)
                    val resp = DatagramPacket(buf, buf.size)
                    sock.receive(resp)
                    val text = String(resp.data, 0, resp.length, Charsets.UTF_8)
                    val ip = Regex("\"ip\"\\s*:\\s*\"([^\"]+)\"").find(text)?.groupValues?.get(1)
                        ?: resp.address.hostAddress.orEmpty()
                    val port = Regex("\"port\"\\s*:\\s*(\\d+)").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 8766
                    val name = Regex("\"name\"\\s*:\\s*\"([^\"]+)\"").find(text)?.groupValues?.get(1) ?: "FultosAgent"
                    if (ip.isNotBlank()) DiscoveredPc(name, ip, port) else null
                }
            }.getOrNull()
        }
}
