package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val TradingDeskDarkColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = ObsidianBg,
    primaryContainer = TerminalElevated,
    onPrimaryContainer = TextPrimary,
    secondary = EmeraldMint,
    onSecondary = ObsidianBg,
    secondaryContainer = TerminalElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = AmberGold,
    onTertiary = ObsidianBg,
    error = CoralCrimson,
    onError = TextPrimary,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = TerminalSurface,
    onSurface = TextPrimary,
    surfaceVariant = TerminalCard,
    onSurfaceVariant = TextSecondary,
    outline = TerminalBorder,
)

@Composable
fun TradingDeskTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = TradingDeskDarkColorScheme,
        typography = Typography,
        content = content,
    )
}
