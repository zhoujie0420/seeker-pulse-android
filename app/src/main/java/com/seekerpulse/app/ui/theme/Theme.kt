package com.seekerpulse.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val SeekerPulseColorScheme = darkColorScheme(
    primary = SolanaMint,
    onPrimary = ObsidianBg,
    secondary = SolanaPurple,
    onSecondary = TextPrimary,
    tertiary = GeckoLime,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = CardSurface,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedSurface,
    onSurfaceVariant = TextSecondary,
    outline = CardBorder,
    error = RiskCrimson,
)

@Composable
fun SeekerPulseTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = SeekerPulseColorScheme,
        typography = Typography,
        content = content,
    )
}
