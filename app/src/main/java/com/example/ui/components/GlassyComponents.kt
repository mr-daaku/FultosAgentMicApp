package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.FultosTokens

@Composable
fun BurgundyGlowBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FultosTokens.BgDeep)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(FultosTokens.PrimaryDeep.copy(alpha = 0.34f), Color.Transparent),
                    center = Offset(0f, 0f),
                    radius = size.maxDimension * 0.65f,
                ),
                radius = size.maxDimension * 0.65f,
                center = Offset(0f, 0f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(FultosTokens.Surface.copy(alpha = 0.42f), Color.Transparent),
                    center = Offset(size.width, size.height),
                    radius = size.maxDimension * 0.7f,
                ),
                radius = size.maxDimension * 0.7f,
                center = Offset(size.width, size.height),
            )
        }
        content()
    }
}

@Composable
fun GlassyCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val surfaceGrad = Brush.verticalGradient(
        colors = listOf(
            FultosTokens.PrimaryDeep.copy(alpha = 0.48f),
            FultosTokens.Surface.copy(alpha = 0.85f),
        )
    )
    Column(
        modifier = modifier
            .clip(shape)
            .background(surfaceGrad)
            .border(1.dp, FultosTokens.Border, shape)
            .drawBehind {
                drawLine(
                    color = FultosTokens.TopRim,
                    start = Offset(24f, 1f),
                    end = Offset(size.width - 24f, 1f),
                    strokeWidth = 2f,
                )
            }
            .padding(18.dp),
        content = content,
    )
}

@Composable
fun GlassyPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = true,
    testTag: String = "",
) {
    val bgBrush = if (primary) {
        Brush.verticalGradient(listOf(FultosTokens.Primary, FultosTokens.PrimaryDeep))
    } else {
        Brush.verticalGradient(listOf(FultosTokens.Surface, FultosTokens.BgDeep.copy(alpha = 0.9f)))
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(50.dp)
            .clip(CircleShape)
            .background(if (enabled) bgBrush else Brush.verticalGradient(listOf(FultosTokens.Neutral, FultosTokens.Neutral)))
            .border(1.dp, FultosTokens.Border, CircleShape)
            .drawBehind {
                if (enabled) {
                    drawLine(
                        color = FultosTokens.TopRim,
                        start = Offset(28f, 1f),
                        end = Offset(size.width - 28f, 1f),
                        strokeWidth = 2f,
                    )
                }
            }
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp)
            .let { if (testTag.isNotEmpty()) it.testTag(testTag) else it },
    ) {
        Text(
            text = text,
            maxLines = 1,
            softWrap = false,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) FultosTokens.TextPrimary else FultosTokens.TextMuted,
        )
    }
}

@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(color)
    )
}

enum class FultosTab(val label: String) {
    HOME("Home"),
    SETTINGS("Settings"),
}

@Composable
fun SlidingPillBottomNav(
    selectedTab: FultosTab,
    onSelectTab: (FultosTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.Transparent,
                        FultosTokens.BgDeep.copy(alpha = 0.78f),
                        FultosTokens.BgDeep.copy(alpha = 0.96f),
                    )
                )
            )
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(FultosTokens.Surface.copy(alpha = 0.94f), FultosTokens.BgDeep.copy(alpha = 0.96f))
                    )
                )
                .border(1.dp, FultosTokens.Border, CircleShape)
                .padding(5.dp)
        ) {
            val itemWidth = maxWidth / 2
            val indicatorOffset by animateDpAsState(
                targetValue = if (selectedTab == FultosTab.HOME) 0.dp else itemWidth,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "nav_pill_offset",
            )
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(itemWidth)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(Brush.verticalGradient(listOf(FultosTokens.Primary, FultosTokens.PrimaryDeep)))
                    .border(1.dp, FultosTokens.TopRim, CircleShape)
            )
            Row(modifier = Modifier.fillMaxSize()) {
                FultosTab.entries.forEach { tab ->
                    val selected = tab == selectedTab
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .clickable { onSelectTab(tab) }
                            .testTag("nav_${tab.name.lowercase()}"),
                    ) {
                        Icon(
                            imageVector = when (tab) {
                                FultosTab.HOME -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
                                FultosTab.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
                            },
                            contentDescription = tab.label,
                            tint = if (selected) FultosTokens.TextPrimary else FultosTokens.TextMuted,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (selected) FultosTokens.TextPrimary else FultosTokens.TextMuted,
                        )
                    }
                }
            }
        }
    }
}
