package com.example.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.FultosSettings
import com.example.link.LinkConnectionPhase
import com.example.ui.components.GlassyCard
import com.example.ui.components.GlassyPillButton
import com.example.ui.components.StatusDot
import com.example.ui.theme.FultosTokens

@Composable
fun DisconnectedHomeView(
    phase: LinkConnectionPhase,
    settings: FultosSettings,
    errorBanner: String?,
    contentPadding: PaddingValues,
    onConnectSaved: () -> Unit,
    onScanAndConnect: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(contentPadding)
            .padding(horizontal = 24.dp),
    ) {
        GlassyCard(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .testTag("disconnected_hero_card"),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(
                    color = if (phase == LinkConnectionPhase.CONNECTING) FultosTokens.StatusWarn else FultosTokens.TextMuted
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (phase == LinkConnectionPhase.CONNECTING) "Connecting…" else "Not connected",
                    style = MaterialTheme.typography.headlineMedium,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))

            if (settings.hasSavedEndpoint) {
                Text(
                    text = "Saved PC: ${settings.serverIp}:${settings.port}",
                    style = MaterialTheme.typography.titleMedium,
                    color = FultosTokens.AccentLight,
                )
            } else {
                Text(
                    text = "Koi PC saved nahi hai. QR scan karo ya manual setup kholo.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = FultosTokens.TextMuted,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(FultosTokens.BgDeep.copy(alpha = 0.5f))
                    .padding(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Wifi,
                    contentDescription = "Wi-Fi hint",
                    tint = FultosTokens.AccentLight,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Phone aur PC same Wi-Fi/hotspot par hone chahiye",
                    style = MaterialTheme.typography.bodyMedium,
                    color = FultosTokens.TextMuted,
                )
            }

            if (!errorBanner.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(FultosTokens.StatusError.copy(alpha = 0.16f))
                        .border(1.dp, FultosTokens.StatusError.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                        .padding(12.dp)
                        .testTag("home_error_banner"),
                ) {
                    Text(
                        text = errorBanner,
                        style = MaterialTheme.typography.bodyMedium,
                        color = FultosTokens.TextPrimary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            GlassyPillButton(
                text = "Scan & Connect",
                onClick = onScanAndConnect,
                enabled = phase != LinkConnectionPhase.CONNECTING,
                modifier = Modifier.fillMaxWidth(),
                testTag = "hero_scan_connect_button",
            )
            Spacer(modifier = Modifier.height(10.dp))
            if (settings.hasSavedEndpoint) {
                GlassyPillButton(
                    text = if (phase == LinkConnectionPhase.CONNECTING) "Connecting…" else "Connect",
                    onClick = onConnectSaved,
                    primary = false,
                    enabled = phase != LinkConnectionPhase.CONNECTING,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "hero_connect_button",
                )
            } else {
                GlassyPillButton(
                    text = "Set up connection",
                    onClick = onOpenSettings,
                    primary = false,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "hero_setup_button",
                )
            }
        }
    }
}

@Composable
fun FloatingStatusToast(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = if (isError) FultosTokens.StatusError else FultosTokens.StatusOk
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(FultosTokens.Surface.copy(alpha = 0.96f))
            .border(1.2.dp, accent, RoundedCornerShape(18.dp))
            .clickable(onClick = onDismiss)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("home_toast_banner"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatusDot(color = accent)
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = FultosTokens.TextPrimary,
            )
        }
    }
}
