package com.example.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.FultosSettings
import com.example.link.AgentStatus
import com.example.link.LinkConnectionPhase
import com.example.link.PlanItem
import com.example.link.TranscriptEntry
import com.example.ui.components.GlassyPillButton
import com.example.ui.components.StatusDot
import com.example.ui.theme.FultosTokens
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    phase: LinkConnectionPhase,
    settings: FultosSettings,
    frame: ImageBitmap?,
    latencyMs: Long,
    actualFps: Int,
    agentStatus: AgentStatus,
    history: List<TranscriptEntry>,
    plan: List<PlanItem>,
    micState: MicUiState,
    micLevel: Float,
    errorBanner: String?,
    toastMessage: String? = null,
    toastIsError: Boolean = true,
    fullscreen: Boolean,
    contentPadding: PaddingValues,
    onConnectSaved: () -> Unit,
    onDisconnect: () -> Unit,
    onScanAndConnect: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onDismissToast: () -> Unit = {},
    onMicPressStart: () -> Unit,
    onMicPressEnd: () -> Unit,
    onMicToggleTap: () -> Unit,
    onStopTask: () -> Unit,
    onSendTextCommand: (String) -> Unit,
) {
    var hudVisible by remember { mutableStateOf(true) }
    var sheetOpen by remember { mutableStateOf(false) }

    LaunchedEffect(phase, hudVisible, micState, sheetOpen) {
        if (phase == LinkConnectionPhase.CONNECTED && hudVisible && micState == MicUiState.IDLE && !sheetOpen) {
            delay(3_000L)
            hudVisible = false
        }
    }

    if (phase == LinkConnectionPhase.DISCONNECTED || phase == LinkConnectionPhase.CONNECTING) {
        Box(modifier = Modifier.fillMaxSize()) {
            DisconnectedHomeView(
                phase = phase,
                settings = settings,
                errorBanner = errorBanner,
                contentPadding = contentPadding,
                onConnectSaved = onConnectSaved,
                onScanAndConnect = onScanAndConnect,
                onOpenSettings = onOpenSettings,
            )
            if (!toastMessage.isNullOrBlank()) {
                FloatingStatusToast(
                    message = toastMessage,
                    isError = toastIsError,
                    onDismiss = onDismissToast,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding(),
                )
            }
        }
    } else {
        Box(modifier = Modifier.fillMaxSize()) {
            ScreenCanvas(
                frame = frame,
                onSingleTap = { hudVisible = !hudVisible },
            )

            ConnectedTopHud(
                visible = hudVisible || phase == LinkConnectionPhase.RECONNECTING,
                phase = phase,
                serverIp = settings.serverIp,
                latencyMs = latencyMs,
                fps = actualFps,
                agentStatus = agentStatus,
                fullscreen = fullscreen,
                onToggleFullscreen = onToggleFullscreen,
                modifier = Modifier.align(Alignment.TopCenter),
            )

            if (!toastMessage.isNullOrBlank()) {
                FloatingStatusToast(
                    message = toastMessage,
                    isError = toastIsError,
                    onDismiss = onDismissToast,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 68.dp),
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .let { if (fullscreen) it.navigationBarsPadding().padding(bottom = 8.dp) else it.padding(bottom = contentPadding.calculateBottomPadding()) },
            ) {
                if (phase == LinkConnectionPhase.RECONNECTING) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .clip(CircleShape)
                            .background(FultosTokens.Surface.copy(alpha = 0.94f))
                            .border(1.dp, FultosTokens.StatusWarn.copy(alpha = 0.6f), CircleShape)
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .testTag("reconnecting_banner"),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusDot(color = FultosTokens.StatusWarn)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Reconnecting…", style = MaterialTheme.typography.labelLarge)
                        }
                        GlassyPillButton(
                            text = "Cancel",
                            onClick = onDisconnect,
                            primary = false,
                        )
                    }
                }

                val lastHeard = history.firstOrNull { !it.isReply }?.text.orEmpty()
                val lastReply = history.firstOrNull { it.isReply }?.text.orEmpty()

                ConnectedBottomDock(
                    lastHeard = lastHeard,
                    lastReply = lastReply,
                    micState = micState,
                    micLevel = micLevel,
                    voiceMode = settings.voiceMode,
                    onOpenSheet = { sheetOpen = true },
                    onMicPressStart = onMicPressStart,
                    onMicPressEnd = onMicPressEnd,
                    onMicToggleTap = onMicToggleTap,
                    onStopTask = onStopTask,
                )
            }
        }
    }

    if (sheetOpen) {
        TranscriptPlanSheet(
            history = history,
            plan = plan,
            onSendTextCommand = onSendTextCommand,
            onDismiss = { sheetOpen = false },
        )
    }
}
