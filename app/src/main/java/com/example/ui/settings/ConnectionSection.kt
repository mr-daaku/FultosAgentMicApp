package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.SettingsValidator
import com.example.link.AuthCrypto
import com.example.link.ConnectionEvent
import com.example.link.LanProbeResult
import com.example.link.LinkConnectionPhase
import com.example.ui.components.GlassyCard
import com.example.ui.components.GlassyPillButton
import com.example.ui.components.StatusDot
import com.example.ui.theme.FultosTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ConnectionSection(
    ipInput: String,
    portInput: String,
    keyInput: String,
    phase: LinkConnectionPhase,
    errorBanner: String?,
    probeStatus: LanProbeResult?,
    events: List<ConnectionEvent>,
    onIpPortInput: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onKeyChange: (String) -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onTestReachability: () -> Unit,
    onScanLan: () -> Unit,
    onForgetKey: () -> Unit,
) {
    var showKey by remember { mutableStateOf(true) }
    val clipboard = LocalClipboardManager.current
    val ipValid = ipInput.isBlank() || SettingsValidator.isValidIpv4(ipInput)
    val portValid = portInput.isBlank() || SettingsValidator.parsePort(portInput) != null
    val keyValid = keyInput.isBlank() || AuthCrypto.isValidPairingKey(keyInput)
    val canTest = SettingsValidator.isValidIpv4(ipInput) && SettingsValidator.parsePort(portInput) != null
    val canConnect = canTest && AuthCrypto.isValidPairingKey(keyInput)

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = FultosTokens.AccentLight,
        unfocusedBorderColor = FultosTokens.Border,
        errorBorderColor = FultosTokens.StatusError,
        focusedTextColor = FultosTokens.TextPrimary,
        unfocusedTextColor = FultosTokens.TextPrimary,
        focusedLabelColor = FultosTokens.AccentLight,
        unfocusedLabelColor = FultosTokens.TextMuted,
    )

    GlassyCard(modifier = Modifier.fillMaxWidth().testTag("settings_connection_card")) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Link", style = MaterialTheme.typography.titleLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val (dot, label) = when (phase) {
                    LinkConnectionPhase.CONNECTED -> FultosTokens.StatusOk to "Connected"
                    LinkConnectionPhase.CONNECTING -> FultosTokens.StatusWarn to "Connecting…"
                    LinkConnectionPhase.RECONNECTING -> FultosTokens.StatusWarn to "Reconnecting…"
                    LinkConnectionPhase.DISCONNECTED -> FultosTokens.TextMuted to "Waiting for PC"
                }
                StatusDot(color = dot)
                Spacer(modifier = Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.bodyMedium, color = FultosTokens.TextMuted)
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = ipInput,
            onValueChange = onIpPortInput,
            label = { Text("LAN address (IP or IP:Port, e.g. 10.23.38.230:8766)") },
            singleLine = true,
            isError = !ipValid,
            supportingText = if (!ipValid) {
                { Text("Valid IPv4 ya IP:Port daalo", color = FultosTokens.StatusError) }
            } else null,
            trailingIcon = {
                Row {
                    IconButton(
                        onClick = { clipboard.getText()?.text?.let(onIpPortInput) },
                        modifier = Modifier.size(48.dp).testTag("settings_paste_ip"),
                    ) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = "Paste IP", tint = FultosTokens.AccentLight)
                    }
                    IconButton(
                        onClick = onScanLan,
                        modifier = Modifier.size(48.dp).testTag("settings_scan_lan"),
                    ) {
                        Icon(Icons.Filled.Radar, contentDescription = "Scan LAN for PC", tint = FultosTokens.AccentLight)
                    }
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            colors = fieldColors,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("settings_ip_input"),
        )
        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = portInput,
            onValueChange = { onPortChange(it.filter(Char::isDigit).take(5)) },
            label = { Text("Port (default 8766)") },
            singleLine = true,
            isError = !portValid,
            supportingText = if (!portValid) {
                { Text("Port 1–65535 ke beech hona chahiye", color = FultosTokens.StatusError) }
            } else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = fieldColors,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("settings_port_input"),
        )
        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = keyInput,
            onValueChange = { raw -> onKeyChange(AuthCrypto.formatKeyForDisplay(raw)) },
            label = { Text("Pairing key (e.g. QHXC-2D0B-4Y66)") },
            singleLine = true,
            isError = !keyValid,
            textStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            supportingText = if (!keyValid) {
                { Text("PC Link screen se 12-char key copy karo", color = FultosTokens.StatusError) }
            } else null,
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                Row {
                    IconButton(
                        onClick = {
                            clipboard.getText()?.text?.let { onKeyChange(AuthCrypto.formatKeyForDisplay(it)) }
                        },
                        modifier = Modifier.size(48.dp).testTag("settings_paste_key"),
                    ) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = "Paste key", tint = FultosTokens.AccentLight)
                    }
                    IconButton(
                        onClick = { showKey = !showKey },
                        modifier = Modifier.size(48.dp).testTag("settings_toggle_key_visibility"),
                    ) {
                        Icon(
                            imageVector = if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (showKey) "Hide key" else "Show key",
                            tint = FultosTokens.AccentLight,
                        )
                    }
                }
            },
            colors = fieldColors,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("settings_key_input"),
        )

        val bannerText = errorBanner ?: probeStatus?.message
        val isBannerOk = errorBanner == null && probeStatus?.reachable == true
        if (!bannerText.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            val accent = if (isBannerOk) FultosTokens.StatusOk else FultosTokens.StatusError
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = 0.14f))
                    .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    .padding(12.dp)
                    .testTag("settings_error_banner"),
            ) {
                Text(bannerText, style = MaterialTheme.typography.bodyMedium, color = FultosTokens.TextPrimary)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            val isActive = phase == LinkConnectionPhase.CONNECTED || phase == LinkConnectionPhase.RECONNECTING
            GlassyPillButton(
                text = when {
                    isActive -> "Disconnect"
                    phase == LinkConnectionPhase.CONNECTING -> "Connecting…"
                    else -> "Connect"
                },
                onClick = if (isActive) onDisconnect else onConnect,
                enabled = isActive || (canConnect && phase != LinkConnectionPhase.CONNECTING),
                modifier = Modifier.weight(1.25f),
                testTag = "settings_connect_button",
            )
            GlassyPillButton(
                text = "Test",
                onClick = onTestReachability,
                primary = false,
                enabled = canTest,
                modifier = Modifier.weight(0.8f),
                testTag = "settings_test_button",
            )
            GlassyPillButton(
                text = "Forget",
                onClick = onForgetKey,
                primary = false,
                enabled = keyInput.isNotBlank(),
                modifier = Modifier.weight(0.95f),
                testTag = "settings_forget_key_button",
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Test checks PC reachability. Windows hotspots Public ho sakte hain — PC par 'Allow LAN access' click karo.",
            style = MaterialTheme.typography.labelSmall,
            color = FultosTokens.TextMuted,
        )

        if (events.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            Text("Recent Connection Events", style = MaterialTheme.typography.labelLarge, color = FultosTokens.AccentLight)
            Spacer(modifier = Modifier.height(6.dp))
            val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
            events.take(10).forEach { ev ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
                    StatusDot(color = if (ev.isError) FultosTokens.StatusError else FultosTokens.StatusOk)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("${fmt.format(Date(ev.timestampMs))} · ${ev.summary}", style = MaterialTheme.typography.bodyMedium, color = FultosTokens.TextMuted)
                }
            }
        }
    }
}
