package com.example.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ui.theme.FultosTokens
import kotlin.math.roundToInt

/**
 * Full-bleed live PC screen viewer with fit-to-width, pinch-zoom (1x..4x),
 * pan, double-tap reset, single-tap HUD toggle, and #240A12 letterbox.
 */
@Composable
fun ScreenCanvas(
    frame: ImageBitmap?,
    onSingleTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FultosTokens.BgDeep)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onSingleTap() },
                    onDoubleTap = {
                        scale = 1f
                        pan = Offset.Zero
                    },
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, panChange, zoom, _ ->
                    val nextScale = (scale * zoom).coerceIn(1f, 4f)
                    scale = nextScale
                    if (nextScale <= 1.01f) {
                        pan = Offset.Zero
                    } else {
                        val maxPanX = size.width * (nextScale - 1f) * 0.5f
                        val maxPanY = size.height * (nextScale - 1f) * 0.5f
                        pan = Offset(
                            x = (pan.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                            y = (pan.y + panChange.y).coerceIn(-maxPanY, maxPanY),
                        )
                    }
                }
            }
            .testTag("live_screen_canvas"),
        contentAlignment = Alignment.Center,
    ) {
        if (frame == null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Outlined.Monitor,
                    contentDescription = "Waiting for screen frames",
                    tint = FultosTokens.AccentLight.copy(alpha = 0.7f),
                    modifier = Modifier.size(44.dp),
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Waiting for PC screen stream…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = FultosTokens.TextMuted,
                )
            }
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(color = FultosTokens.BgDeep)
                val imgW = frame.width.toFloat().coerceAtLeast(1f)
                val imgH = frame.height.toFloat().coerceAtLeast(1f)

                // Fit-to-width baseline, clamped if taller than viewport
                val fitWidthScale = size.width / imgW
                val fitHeightScale = size.height / imgH
                val baseScale = minOf(fitWidthScale, fitHeightScale).let {
                    if (imgW / imgH >= size.width / size.height) fitWidthScale else it
                }

                val drawnW = imgW * baseScale * scale
                val drawnH = imgH * baseScale * scale
                val left = ((size.width - drawnW) / 2f + pan.x).roundToInt()
                val top = ((size.height - drawnH) / 2f + pan.y).roundToInt()

                drawImage(
                    image = frame,
                    dstOffset = IntOffset(left, top),
                    dstSize = IntSize(drawnW.roundToInt().coerceAtLeast(1), drawnH.roundToInt().coerceAtLeast(1)),
                )
            }
        }
    }
}
