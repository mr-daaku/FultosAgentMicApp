package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val FultosDarkColorScheme = darkColorScheme(
    primary = FultosTokens.Primary,
    onPrimary = FultosTokens.TextPrimary,
    primaryContainer = FultosTokens.PrimaryDeep,
    onPrimaryContainer = FultosTokens.TextPrimary,
    secondary = FultosTokens.AccentLight,
    onSecondary = FultosTokens.BgDeep,
    secondaryContainer = FultosTokens.Surface,
    onSecondaryContainer = FultosTokens.TextPrimary,
    tertiary = FultosTokens.Neutral,
    onTertiary = FultosTokens.TextPrimary,
    background = FultosTokens.BgDeep,
    onBackground = FultosTokens.TextPrimary,
    surface = FultosTokens.Surface,
    onSurface = FultosTokens.TextPrimary,
    surfaceVariant = FultosTokens.Neutral,
    onSurfaceVariant = FultosTokens.TextMuted,
    outline = FultosTokens.Border,
    error = FultosTokens.StatusError,
    onError = FultosTokens.BgDeep,
)

@Composable
fun FultosTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = FultosDarkColorScheme,
        typography = FultosTypography,
        content = content,
    )
}
