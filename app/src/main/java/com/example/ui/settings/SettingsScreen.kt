package com.example.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.FultosSettings
import com.example.data.ScreenQuality
import com.example.data.SettingsValidator
import com.example.data.VoiceLanguage
import com.example.data.VoiceMode
import com.example.link.LinkConnectionPhase
import com.example.link.MonitorInfo

@Composable
fun SettingsScreen(
    settings: FultosSettings,
    phase: LinkConnectionPhase,
    monitors: List<MonitorInfo>,
    errorBanner: String?,
    isMicTesting: Boolean,
    micTestLevel: Float,
    contentPadding: PaddingValues,
    onConnect: (ip: String, port: Int, key: String) -> Unit,
    onDisconnect: () -> Unit,
    onForgetKey: () -> Unit,
    onSaveVoice: (VoiceMode, VoiceLanguage) -> Unit,
    onSaveScreen: (ScreenQuality, Int, Int, Int, Boolean) -> Unit,
    onToggleMicTest: () -> Unit,
) {
    var ipInput by rememberSaveable { mutableStateOf(settings.serverIp) }
    var portInput by rememberSaveable { mutableStateOf(settings.port.toString()) }
    var keyInput by rememberSaveable { mutableStateOf(settings.pairingKey) }

    LaunchedEffect(settings.serverIp, settings.port, settings.pairingKey) {
        if (ipInput.isBlank() && settings.serverIp.isNotBlank()) ipInput = settings.serverIp
        if (keyInput.isBlank() && settings.pairingKey.isNotBlank()) keyInput = settings.pairingKey
        if (portInput.isBlank()) portInput = settings.port.toString()
    }

    LazyColumn(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 20.dp,
        ),
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("settings_lazy_list"),
    ) {
        item {
            androidx.compose.foundation.layout.Box(modifier = Modifier.widthIn(max = 600.dp)) {
                ConnectionSection(
                    ipInput = ipInput,
                    portInput = portInput,
                    keyInput = keyInput,
                    phase = phase,
                    errorBanner = errorBanner,
                    events = settings.events,
                    onIpChange = { ipInput = it },
                    onPortChange = { portInput = it },
                    onKeyChange = { keyInput = it },
                    onConnect = {
                        val port = SettingsValidator.parsePort(portInput) ?: 8766
                        onConnect(ipInput.trim(), port, keyInput)
                    },
                    onDisconnect = onDisconnect,
                    onForgetKey = {
                        keyInput = ""
                        onForgetKey()
                    },
                )
            }
        }
        item {
            androidx.compose.foundation.layout.Box(modifier = Modifier.widthIn(max = 600.dp)) {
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
            androidx.compose.foundation.layout.Box(modifier = Modifier.widthIn(max = 600.dp)) {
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
            androidx.compose.foundation.layout.Box(modifier = Modifier.widthIn(max = 600.dp)) {
                AboutSection()
            }
        }
    }
}
