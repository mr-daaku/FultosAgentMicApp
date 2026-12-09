package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.FultosSettings
import com.example.data.ScreenQuality
import com.example.data.SettingsValidator
import com.example.data.VoiceLanguage
import com.example.data.VoiceMode
import com.example.link.LanProbeResult
import com.example.link.LinkConnectionPhase
import com.example.link.MonitorInfo
import com.example.ui.theme.FultosTokens
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    settings: FultosSettings,
    phase: LinkConnectionPhase,
    monitors: List<MonitorInfo>,
    errorBanner: String?,
    probeStatus: LanProbeResult? = null,
    isMicTesting: Boolean,
    micTestLevel: Float,
    contentPadding: PaddingValues,
    onConnect: (ip: String, port: Int, key: String) -> Unit,
    onDisconnect: () -> Unit,
    onScanAndConnect: () -> Unit = {},
    onTestReachability: (ip: String, port: Int) -> Unit = { _, _ -> },
    onScanLan: (onFound: (String, Int) -> Unit) -> Unit = {},
    onForgetKey: () -> Unit,
    onSaveVoice: (VoiceMode, VoiceLanguage) -> Unit,
    onSaveScreen: (ScreenQuality, Int, Int, Int, Boolean) -> Unit,
    onToggleMicTest: () -> Unit,
) {
    var ipInput by rememberSaveable { mutableStateOf(settings.serverIp) }
    var portInput by rememberSaveable { mutableStateOf(settings.port.toString()) }
    var keyInput by rememberSaveable { mutableStateOf(settings.pairingKey) }
    var activeTab by rememberSaveable { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(settings.serverIp, settings.port, settings.pairingKey) {
        if (ipInput.isBlank() && settings.serverIp.isNotBlank()) ipInput = settings.serverIp
        if (keyInput.isBlank() && settings.pairingKey.isNotBlank()) keyInput = settings.pairingKey
        if (portInput.isBlank()) portInput = settings.port.toString()
    }

    val handleIpPortInput: (String) -> Unit = { raw ->
        val (host, parsedPort) = SettingsValidator.parseHostPortInput(raw)
        ipInput = host
        if (parsedPort != null) portInput = parsedPort.toString()
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            listOf("Link", "Voice", "Screen", "About").forEachIndexed { idx, label ->
                val selected = activeTab == idx
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) Brush.verticalGradient(listOf(FultosTokens.Primary, FultosTokens.PrimaryDeep))
                            else Brush.verticalGradient(listOf(FultosTokens.Surface.copy(alpha = 0.7f), FultosTokens.BgDeep.copy(alpha = 0.8f)))
                        )
                        .border(1.dp, if (selected) FultosTokens.AccentLight else FultosTokens.Border, CircleShape)
                        .clickable {
                            activeTab = idx
                            scope.launch { listState.animateScrollToItem(idx) }
                        }
                        .testTag("settings_tab_${label.lowercase()}"),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) FultosTokens.TextPrimary else FultosTokens.TextMuted,
                    )
                }
            }
        }

        LazyColumn(
            state = listState,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = contentPadding.calculateBottomPadding() + 20.dp,
            ),
            modifier = Modifier.fillMaxSize().testTag("settings_lazy_list"),
        ) {
            item {
                Box(modifier = Modifier.widthIn(max = 600.dp)) {
                    ConnectionSection(
                        ipInput = ipInput,
                        portInput = portInput,
                        keyInput = keyInput,
                        phase = phase,
                        errorBanner = errorBanner,
                        probeStatus = probeStatus,
                        events = settings.events,
                        onIpPortInput = handleIpPortInput,
                        onPortChange = { portInput = it },
                        onKeyChange = { keyInput = it },
                        onConnect = {
                            val port = SettingsValidator.parsePort(portInput) ?: 8766
                            onConnect(ipInput.trim(), port, keyInput)
                        },
                        onDisconnect = onDisconnect,
                        onScanAndConnect = onScanAndConnect,
                        onTestReachability = {
                            val port = SettingsValidator.parsePort(portInput) ?: 8766
                            onTestReachability(ipInput.trim(), port)
                        },
                        onScanLan = {
                            onScanLan { foundIp, foundPort ->
                                ipInput = foundIp
                                portInput = foundPort.toString()
                            }
                        },
                        onForgetKey = {
                            keyInput = ""
                            onForgetKey()
                        },
                    )
                }
            }
            item {
                Box(modifier = Modifier.widthIn(max = 600.dp)) {
                    VoiceSection(
                        settings = settings,
                        isMicTesting = isMicTesting,
                        micTestLevel = micTestLevel,
                        onSelectMode = { onSaveVoice(it, settings.voiceLanguage) },
                        onSelectLanguage = { onSaveVoice(settings.voiceMode, it) },
                        onToggleMicTest = onToggleMicTest,
                    )
                }
            }
            item {
                Box(modifier = Modifier.widthIn(max = 600.dp)) {
                    ScreenSection(
                        settings = settings,
                        monitors = monitors,
                        onSelectQuality = { onSaveScreen(it, settings.screenFps, settings.screenMaxWidth, settings.monitorId, settings.pauseInBackground) },
                        onSelectFps = { onSaveScreen(settings.screenQuality, it, settings.screenMaxWidth, settings.monitorId, settings.pauseInBackground) },
                        onSelectMaxWidth = { onSaveScreen(settings.screenQuality, settings.screenFps, it, settings.monitorId, settings.pauseInBackground) },
                        onSelectMonitor = { onSaveScreen(settings.screenQuality, settings.screenFps, settings.screenMaxWidth, it, settings.pauseInBackground) },
                        onTogglePauseBackground = { onSaveScreen(settings.screenQuality, settings.screenFps, settings.screenMaxWidth, settings.monitorId, it) },
                    )
                }
            }
            item {
                Box(modifier = Modifier.widthIn(max = 600.dp)) {
                    AboutSection()
                }
            }
        }
    }
}
