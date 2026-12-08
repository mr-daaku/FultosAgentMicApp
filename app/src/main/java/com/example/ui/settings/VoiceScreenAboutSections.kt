package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.FultosSettings
import com.example.data.ScreenQuality
import com.example.data.VoiceLanguage
import com.example.data.VoiceMode
import com.example.link.MonitorInfo
import com.example.ui.components.GlassyCard
import com.example.ui.components.GlassyPillButton
import com.example.ui.theme.FultosTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceSection(
    settings: FultosSettings,
    isMicTesting: Boolean,
    micTestLevel: Float,
    onSelectMode: (VoiceMode) -> Unit,
    onSelectLanguage: (VoiceLanguage) -> Unit,
    onToggleMicTest: () -> Unit,
) {
    GlassyCard(modifier = Modifier.fillMaxWidth().testTag("settings_voice_card")) {
        Text("Voice", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(10.dp))

        Text("Talk Mode", style = MaterialTheme.typography.labelLarge, color = FultosTokens.AccentLight)
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            VoiceMode.entries.forEach { mode ->
                val isAuto = mode == VoiceMode.AUTO
                OptionPillChip(
                    label = mode.label,
                    selected = settings.voiceMode == mode,
                    enabled = !isAuto,
                    onClick = { onSelectMode(mode) },
                    testTag = "voice_mode_${mode.wireValue}",
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text("Language", style = MaterialTheme.typography.labelLarge, color = FultosTokens.AccentLight)
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            VoiceLanguage.entries.forEach { lang ->
                OptionPillChip(
                    label = lang.label,
                    selected = settings.voiceLanguage == lang,
                    enabled = true,
                    onClick = { onSelectLanguage(lang) },
                    testTag = "voice_lang_${lang.wireValue}",
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassyPillButton(
                text = if (isMicTesting) "Stop Mic Test" else "Test Mic",
                onClick = onToggleMicTest,
                primary = !isMicTesting,
                testTag = "settings_mic_test_button",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(14.dp)
                    .clip(CircleShape)
                    .background(FultosTokens.BgDeep.copy(alpha = 0.8f))
                    .border(1.dp, FultosTokens.Border, CircleShape)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(micTestLevel.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(FultosTokens.Primary, FultosTokens.StatusOk)))
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScreenSection(
    settings: FultosSettings,
    monitors: List<MonitorInfo>,
    onSelectQuality: (ScreenQuality) -> Unit,
    onSelectFps: (Int) -> Unit,
    onSelectMaxWidth: (Int) -> Unit,
    onSelectMonitor: (Int) -> Unit,
    onTogglePauseBackground: (Boolean) -> Unit,
) {
    GlassyCard(modifier = Modifier.fillMaxWidth().testTag("settings_screen_card")) {
        Text("Screen", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(10.dp))

        Text("Quality", style = MaterialTheme.typography.labelLarge, color = FultosTokens.AccentLight)
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ScreenQuality.entries.forEach { q ->
                OptionPillChip(q.label, settings.screenQuality == q, true, { onSelectQuality(q) }, "screen_q_${q.value}")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text("FPS", style = MaterialTheme.typography.labelLarge, color = FultosTokens.AccentLight)
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(4, 8, 12).forEach { fps ->
                OptionPillChip("$fps fps", settings.screenFps == fps, true, { onSelectFps(fps) }, "screen_fps_$fps")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text("Max Width", style = MaterialTheme.typography.labelLarge, color = FultosTokens.AccentLight)
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(960, 1280, 1600).forEach { w ->
                OptionPillChip("${w}px", settings.screenMaxWidth == w, true, { onSelectMaxWidth(w) }, "screen_w_$w")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text("Monitor", style = MaterialTheme.typography.labelLarge, color = FultosTokens.AccentLight)
        Spacer(modifier = Modifier.height(6.dp))
        val availableMonitors = monitors.ifEmpty { listOf(MonitorInfo(1, 1920, 1080, true)) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            availableMonitors.forEach { m ->
                OptionPillChip(
                    label = "Display ${m.id} (${m.w}×${m.h})",
                    selected = settings.monitorId == m.id,
                    enabled = true,
                    onClick = { onSelectMonitor(m.id) },
                    testTag = "screen_monitor_${m.id}",
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "Pause stream when app is in background",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f).padding(end = 12.dp),
            )
            Switch(
                checked = settings.pauseInBackground,
                onCheckedChange = onTogglePauseBackground,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = FultosTokens.TextPrimary,
                    checkedTrackColor = FultosTokens.Primary,
                    uncheckedThumbColor = FultosTokens.TextMuted,
                    uncheckedTrackColor = FultosTokens.BgDeep,
                ),
                modifier = Modifier.testTag("settings_pause_bg_switch"),
            )
        }
    }
}

@Composable
fun AboutSection() {
    var showGuide by remember { mutableStateOf(false) }

    GlassyCard(modifier = Modifier.fillMaxWidth().testTag("settings_about_card")) {
        Text("About", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Fultos v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.bodyLarge)
        Text("Build date: ${BuildConfig.BUILD_DATE} · Local-only LAN Link v1", style = MaterialTheme.typography.bodyMedium)
        Spacer(modifier = Modifier.height(12.dp))
        GlassyPillButton(
            text = "View Pairing Guide & README Info",
            onClick = { showGuide = true },
            primary = false,
            modifier = Modifier.fillMaxWidth(),
            testTag = "settings_about_readme_button",
        )
    }

    if (showGuide) {
        AlertDialog(
            onDismissRequest = { showGuide = false },
            containerColor = FultosTokens.Surface,
            titleContentColor = FultosTokens.TextPrimary,
            textContentColor = FultosTokens.TextMuted,
            title = { Text("Fultos Pairing Guide") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1. PC par FultosAgent > Settings > Link on karo.")
                    Text("2. PC status bar se IP, Port (8766), aur 12-char Pairing Key dekho.")
                    Text("3. Phone aur PC ko same Wi-Fi ya phone hotspot par rakho.")
                    Text("4. README.md aur docs/PROTOCOL.md repo mein included hain. Zero cloud, sirf local ws:// LAN socket.")
                }
            },
            confirmButton = {
                TextButton(onClick = { showGuide = false }) {
                    Text("OK", color = FultosTokens.AccentLight)
                }
            },
        )
    }
}

@Composable
private fun OptionPillChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val bg = when {
        !enabled -> FultosTokens.Neutral.copy(alpha = 0.55f)
        selected -> FultosTokens.Primary
        else -> FultosTokens.BgDeep.copy(alpha = 0.72f)
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .height(48.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, if (selected) FultosTokens.AccentLight else FultosTokens.Border, CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp)
            .testTag(testTag),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) FultosTokens.TextPrimary else FultosTokens.TextMuted,
        )
    }
}
