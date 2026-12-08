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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.SettingsValidator
import com.example.link.AuthCrypto
import com.example.link.ConnectionEvent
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
    events: List<ConnectionEvent>,
    onIpChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onKeyChange: (String) -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onForgetKey: () -> Unit,
) {
    var showKey by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val ipValid = ipInput.isBlank() || SettingsValidator.isValidIpv4(ipInput)
    val portValid = portInput.isBlank() || SettingsValidator.parsePort(portInput) != null
    val keyValid = keyInput.isBlank() || AuthCrypto.isValidPairingKey(keyInput)
    val canConnect = SettingsValidator.isValidIpv4(ipInput) &&
        SettingsValidator.parsePort(portInput) != null &&
        AuthCrypto.isValidPairingKey(keyInput)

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
        Text("Connection", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = ipInput,
            onValueChange = onIpChange,
            label = { Text("Server IP (e.g. 192.168.1.42)") },
            singleLine = true,
            isError = !ipValid,
            supportingText = if (!ipValid) {
                { Text("Valid IPv4 address daalo", color = FultosTokens.StatusError) }
            } else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = fieldColors,
            shape = RoundedCornerShape(18.dp),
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
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().testTag("settings_port_input"),
        )
        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = keyInput,
            onValueChange = { raw -> onKeyChange(AuthCrypto.formatKeyForDisplay(raw)) },
            label = { Text("Pairing Key (XXXX-XXXX-XXXX)") },
            singleLine = true,
            isError = !keyValid,
            supportingText = if (!keyValid) {
                { Text("12-char Crockford key PC status bar se dekho", color = FultosTokens.StatusError) }
            } else null,
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                Row {
                    IconButton(
                        onClick = {
                            clipboard.getText()?.text?.let { pasted ->
                                onKeyChange(AuthCrypto.formatKeyForDisplay(pasted))
                            }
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
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().testTag("settings_key_input"),
        )

        if (!errorBanner.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(FultosTokens.StatusError.copy(alpha = 0.14f))
                    .border(1.dp, FultosTokens.StatusError.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    .padding(12.dp)
                    .testTag("settings_error_banner"),
            ) {
                Text(errorBanner, style = MaterialTheme.typography.bodyMedium, color = FultosTokens.TextPrimary)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            val isActive = phase == LinkConnectionPhase.CONNECTED || phase == LinkConnectionPhase.RECONNECTING
            GlassyPillButton(
                text = when {
                    isActive -> "Disconnect"
                    phase == LinkConnectionPhase.CONNECTING -> "Connecting…"
                    else -> "Connect"
                },
                onClick = if (isActive) onDisconnect else onConnect,
                enabled = isActive || (canConnect && phase != LinkConnectionPhase.CONNECTING),
                modifier = Modifier.weight(1f),
                testTag = "settings_connect_button",
            )
            GlassyPillButton(
                text = "Forget key",
                onClick = onForgetKey,
                primary = false,
                enabled = keyInput.isNotBlank(),
                modifier = Modifier.weight(1f),
                testTag = "settings_forget_key_button",
            )
        }

        if (events.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            Text("Recent Connection Events", style = MaterialTheme.typography.labelLarge, color = FultosTokens.AccentLight)
            Spacer(modifier = Modifier.height(6.dp))
            val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
            events.take(10).forEach { ev ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 3.dp),
                ) {
                    StatusDot(color = if (ev.isError) FultosTokens.StatusError else FultosTokens.StatusOk)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${fmt.format(Date(ev.timestampMs))} · ${ev.summary}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = FultosTokens.TextMuted,
                    )
                }
            }
        }
    }
}
