package com.example.ui.qr

import androidx.camera.core.Camera
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.example.ui.components.GlassyCard
import com.example.ui.components.GlassyPillButton
import com.example.ui.theme.FultosTokens

@Composable
fun QrScannerScreen(
    hasCameraPermission: Boolean,
    isConnecting: Boolean,
    scannerError: String?,
    previewForceTorch: Boolean = false,
    onRequestPermission: () -> Unit,
    onUriScanned: (String) -> Unit,
    onCancel: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var hasTorch by remember(previewForceTorch) { mutableStateOf(previewForceTorch) }
    var torchEnabled by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize().background(FultosTokens.BgDeep).testTag("qr_scanner_screen")) {
        CameraQrPreviewSurface(
            hasCameraPermission = hasCameraPermission,
            isConnecting = isConnecting,
            torchEnabled = torchEnabled,
            onTorchSupported = { hasTorch = it || previewForceTorch },
            onCameraBound = { cam ->
                if (cam == null) boundCamera?.cameraControl?.enableTorch(false)
                boundCamera = cam
            },
            onDecodedUri = onUriScanned,
            modifier = Modifier.fillMaxSize(),
        )

        Box(modifier = Modifier.fillMaxSize().background(FultosTokens.BgDeep.copy(alpha = if (hasCameraPermission) 0.45f else 0.92f)))

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            val frameSize = min(min(maxWidth * 0.68f, maxHeight * 0.42f), 252.dp)

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxSize(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = "Scan & Connect", tint = FultosTokens.AccentLight)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Scan & Connect", style = MaterialTheme.typography.titleLarge, color = FultosTokens.TextPrimary)
                    }
                    if (hasTorch && hasCameraPermission) {
                        GlassyPillButton(
                            text = if (torchEnabled) "Torch On" else "Torch",
                            onClick = {
                                torchEnabled = !torchEnabled
                                boundCamera?.cameraControl?.enableTorch(torchEnabled)
                            },
                            primary = torchEnabled,
                            testTag = "scanner_torch_button",
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 360.dp)) {
                    if (hasCameraPermission) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(frameSize)
                                .clip(RoundedCornerShape(44.dp))
                                .background(Color.Transparent)
                                .border(2.5.dp, FultosTokens.AccentLight, RoundedCornerShape(44.dp))
                                .testTag("scanner_viewfinder"),
                        ) {
                            if (isConnecting) {
                                Text("Connecting…", style = MaterialTheme.typography.titleMedium, color = FultosTokens.TextPrimary)
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    } else {
                        GlassyCard(modifier = Modifier.fillMaxWidth().testTag("scanner_permission_card")) {
                            Text("Camera permission needed", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("QR scan karne ke liye Camera allow karo — ya neeche Paste link use karo.", style = MaterialTheme.typography.bodyMedium, color = FultosTokens.TextMuted)
                            Spacer(modifier = Modifier.height(10.dp))
                            GlassyPillButton(text = "Allow Camera", onClick = onRequestPermission, modifier = Modifier.fillMaxWidth(), testTag = "scanner_allow_camera_button")
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(FultosTokens.Surface.copy(alpha = 0.88f))
                            .border(1.dp, FultosTokens.Border, CircleShape)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = "PC par Settings > Link > Show QR kholo",
                            style = MaterialTheme.typography.bodyMedium,
                            color = FultosTokens.TextPrimary,
                            textAlign = TextAlign.Center,
                        )
                    }

                    if (!scannerError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(FultosTokens.StatusError.copy(alpha = 0.22f))
                                .border(1.dp, FultosTokens.StatusError, RoundedCornerShape(16.dp))
                                .padding(10.dp)
                                .testTag("scanner_error_banner"),
                        ) {
                            Text(scannerError, style = MaterialTheme.typography.bodyMedium, color = FultosTokens.TextPrimary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp)) {
                    GlassyPillButton(
                        text = "Paste link",
                        onClick = { clipboard.getText()?.text?.let(onUriScanned) },
                        primary = false,
                        enabled = !isConnecting,
                        modifier = Modifier.weight(1f),
                        testTag = "scanner_paste_link_button",
                    )
                    GlassyPillButton(
                        text = "Cancel",
                        onClick = onCancel,
                        primary = true,
                        modifier = Modifier.weight(1f),
                        testTag = "scanner_cancel_button",
                    )
                }
            }
        }
    }
}
