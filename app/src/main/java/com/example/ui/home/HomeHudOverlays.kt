package com.example.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.VoiceMode
import com.example.link.AgentStatus
import com.example.link.LinkConnectionPhase
import com.example.ui.components.StatusDot
import com.example.ui.theme.FultosTokens

enum class MicUiState(val label: String) {
    IDLE("Hold to talk"),
    RECORDING("Listening…"),
    SENDING("Sending…"),
    TRANSCRIBING("Transcribing…"),
}

@Composable
fun ConnectedTopHud(
    visible: Boolean,
    phase: LinkConnectionPhase,
    serverIp: String,
    latencyMs: Long,
    fps: Int,
    agentStatus: AgentStatus,
    fullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(FultosTokens.AnimFastMs)),
        exit = fadeOut(tween(FultosTokens.AnimFastMs)),
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(FultosTokens.BgDeep.copy(alpha = 0.84f))
                    .border(1.dp, FultosTokens.Border, RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val dotColor = when (phase) {
                        LinkConnectionPhase.CONNECTED -> FultosTokens.StatusOk
                        LinkConnectionPhase.RECONNECTING, LinkConnectionPhase.CONNECTING -> FultosTokens.StatusWarn
                        LinkConnectionPhase.DISCONNECTED -> FultosTokens.StatusError
                    }
                    StatusDot(color = dotColor)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "$serverIp · ${latencyMs}ms · ${fps}fps",
                        style = MaterialTheme.typography.labelSmall,
                        color = FultosTokens.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val stepPart = if (agentStatus.step.isNotBlank() && agentStatus.step != "0/0") " • ${agentStatus.step}" else ""
                val titlePart = agentStatus.task.ifBlank { agentStatus.state.replaceFirstChar { it.uppercase() } }
                Text(
                    text = "$titlePart$stepPart",
                    style = MaterialTheme.typography.bodyMedium,
                    color = FultosTokens.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            IconButton(
                onClick = onToggleFullscreen,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(FultosTokens.BgDeep.copy(alpha = 0.84f))
                    .border(1.dp, FultosTokens.Border, CircleShape)
                    .testTag("fullscreen_toggle_button"),
            ) {
                Icon(
                    imageVector = if (fullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    contentDescription = if (fullscreen) "Exit fullscreen" else "Enter fullscreen",
                    tint = FultosTokens.TextPrimary,
                )
            }
        }
    }
}

@Composable
fun ConnectedBottomDock(
    lastHeard: String,
    lastReply: String,
    micState: MicUiState,
    micLevel: Float,
    voiceMode: VoiceMode,
    onOpenSheet: () -> Unit,
    onMicPressStart: () -> Unit,
    onMicPressEnd: () -> Unit,
    onMicToggleTap: () -> Unit,
    onStopTask: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 2-line transcript + reply strip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(FultosTokens.Surface.copy(alpha = 0.88f))
                .border(1.dp, FultosTokens.Border, RoundedCornerShape(20.dp))
                .clickable(onClick = onOpenSheet)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("transcript_strip"),
        ) {
            Text(
                text = if (lastHeard.isNotBlank()) "You: $lastHeard" else "Tap mic & speak (tap strip for plan/history)",
                style = MaterialTheme.typography.bodyMedium,
                color = FultosTokens.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (lastReply.isNotBlank()) "Fultos: $lastReply" else "Agent ready.",
                style = MaterialTheme.typography.bodyMedium,
                color = FultosTokens.AccentLight,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Spacer(modifier = Modifier.width(68.dp))
            MicControlButton(
                micState = micState,
                level = micLevel,
                voiceMode = voiceMode,
                onPressStart = onMicPressStart,
                onPressEnd = onMicPressEnd,
                onToggleTap = onMicToggleTap,
            )
            Spacer(modifier = Modifier.width(18.dp))
            IconButton(
                onClick = onStopTask,
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(Brush.verticalGradient(listOf(FultosTokens.Surface, FultosTokens.BgDeep)))
                    .border(1.dp, FultosTokens.Border, CircleShape)
                    .testTag("stop_task_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Stop,
                    contentDescription = "Stop agent task",
                    tint = FultosTokens.StatusError,
                )
            }
        }
        if (micState == MicUiState.RECORDING) {
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .width(160.dp)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(FultosTokens.BgDeep.copy(alpha = 0.85f))
                    .border(0.5.dp, FultosTokens.Border, CircleShape)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(micLevel.coerceIn(0.08f, 1f))
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(FultosTokens.Primary, FultosTokens.StatusOk)))
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (micState == MicUiState.IDLE && voiceMode == VoiceMode.TOGGLE) "Tap to talk" else micState.label,
            style = MaterialTheme.typography.labelSmall,
            color = FultosTokens.TextMuted,
        )
    }
}

@Composable
private fun MicControlButton(
    micState: MicUiState,
    level: Float,
    voiceMode: VoiceMode,
    onPressStart: () -> Unit,
    onPressEnd: () -> Unit,
    onToggleTap: () -> Unit,
) {
    val isRecording = micState == MicUiState.RECORDING
    val isPreview = LocalInspectionMode.current

    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(84.dp)) {
        if (isRecording) {
            val pulse = if (isPreview) 1.14f else {
                val pulseTransition = rememberInfiniteTransition(label = "mic_pulse")
                val animated by pulseTransition.animateFloat(
                    initialValue = 1f,
                    targetValue = 1.22f,
                    animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
                    label = "mic_pulse_val",
                )
                animated
            }
            val ringScale = pulse + level * 0.25f
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .scale(ringScale)
                    .clip(CircleShape)
                    .background(FultosTokens.Primary.copy(alpha = 0.34f))
                    .border(1.5.dp, FultosTokens.AccentLight.copy(alpha = 0.7f), CircleShape)
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(66.dp)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        if (isRecording) listOf(FultosTokens.AccentLight, FultosTokens.Primary)
                        else listOf(FultosTokens.Primary, FultosTokens.PrimaryDeep)
                    )
                )
                .border(1.dp, FultosTokens.TopRim, CircleShape)
                .pointerInput(voiceMode) {
                    detectTapGestures(
                        onPress = {
                            if (voiceMode == VoiceMode.HOLD) {
                                onPressStart()
                                tryAwaitRelease()
                                onPressEnd()
                            }
                        },
                        onTap = {
                            if (voiceMode == VoiceMode.TOGGLE) {
                                onToggleTap()
                            }
                        },
                    )
                }
                .testTag("mic_button"),
        ) {
            Icon(
                imageVector = Icons.Filled.Mic,
                contentDescription = "Microphone",
                tint = FultosTokens.TextPrimary,
                modifier = Modifier.size(30.dp),
            )
        }
    }
}
