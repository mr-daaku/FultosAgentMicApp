package com.example.link

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Tries candidate IPv4 hosts in order (`host` first, then each `alt`), each with a 2.5 s timeout,
 * before handing the winning address to [FultosLinkClient].
 */
object LinkFallbackConnector {

    const val PER_HOST_TIMEOUT_MS = 2_500L

    sealed class Outcome {
        data class ReadyHost(val host: String) : Outcome()
        data class AuthOrServerError(val code: String, val message: String) : Outcome()
        data object AllUnreachable : Outcome()
    }

    suspend fun probeReachableOrConnect(
        client: FultosLinkClient,
        payload: PairingQrPayload,
        deviceName: String,
        devId: String,
        appVersion: String,
        perHostTimeoutMs: Long = PER_HOST_TIMEOUT_MS,
    ): Outcome {
        for (candidate in payload.candidateHosts) {
            val attempt = trySingleHost(
                client = client,
                config = LinkEndpointConfig(
                    host = candidate,
                    port = payload.port,
                    pairingKey = payload.formattedKey,
                    deviceName = deviceName,
                    devId = devId,
                    appVersion = appVersion,
                ),
                timeoutMs = perHostTimeoutMs,
            )
            when (attempt) {
                is Outcome.ReadyHost -> return attempt
                is Outcome.AuthOrServerError -> return attempt
                Outcome.AllUnreachable -> Unit // try next alt IP
            }
        }
        client.disconnect()
        return Outcome.AllUnreachable
    }

    private suspend fun trySingleHost(
        client: FultosLinkClient,
        config: LinkEndpointConfig,
        timeoutMs: Long,
    ): Outcome = coroutineScope {
        val result = CompletableDeferred<Outcome>()
        val listener = launch {
            val event = client.events.first { it is LinkIncoming.Ready || it is LinkIncoming.ProtocolError }
            when (event) {
                is LinkIncoming.Ready -> result.complete(Outcome.ReadyHost(config.host))
                is LinkIncoming.ProtocolError -> {
                    if (event.code == "UNREACHABLE" || event.code == "HANDSHAKE_TIMEOUT") {
                        result.complete(Outcome.AllUnreachable)
                    } else {
                        result.complete(Outcome.AuthOrServerError(event.code, event.msg))
                    }
                }
                else -> result.complete(Outcome.AllUnreachable)
            }
        }
        client.connect(config, connectTimeoutMs = timeoutMs, handshakeTimeoutMs = timeoutMs)
        val outcome = withTimeoutOrNull(timeoutMs + 250L) { result.await() } ?: Outcome.AllUnreachable
        listener.cancel()
        if (outcome !is Outcome.ReadyHost) {
            client.disconnect()
        }
        outcome
    }
}
