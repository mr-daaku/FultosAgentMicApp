package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Single source of truth for Fultos dark-only design tokens.
 */
object FultosTokens {
    val BgDeep = Color(0xFF240A12)
    val Surface = Color(0xFF4A1020)
    val PrimaryDeep = Color(0xFF7A1F3D)
    val Primary = Color(0xFFA83D5A)
    val AccentLight = Color(0xFFD98A9B)
    val Neutral = Color(0xFF4A3A40)

    val TextPrimary = Color(0xFFFBEFF3)
    val TextMuted = Color(0xFFC9A9B3)
    val Border = Color(0x47D98A9B) // rgba(217, 138, 155, 0.28)
    val TopRim = Color(0x38FBEFF3)

    // Status dots only
    val StatusOk = Color(0xFF7BE0A8)
    val StatusWarn = Color(0xFFF5C774)
    val StatusError = Color(0xFFFF6B8A)

    val MinTouchTarget = 48.dp
    const val AnimFastMs = 180
    const val AnimSmoothMs = 240
}
