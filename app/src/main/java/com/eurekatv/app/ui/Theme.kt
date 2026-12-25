package com.eurekatv.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object EurekaTvColors {
    val Background = Color(0xFF070B14)
    val Surface = Color(0xFF101828)
    val SurfaceElevated = Color(0xFF182235)
    val Border = Color(0xFF28354D)
    val FocusRing = Color(0xFF38BDF8)
    val AccentIndigo = Color(0xFF6366F1)
    val AccentCyan = Color(0xFF38BDF8)
    val AccentEmerald = Color(0xFF34D399)
    val AccentAmber = Color(0xFFFBBF24)
    val AccentRose = Color(0xFFFB7185)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
}

private val EurekaTvDarkScheme = darkColorScheme(
    primary = EurekaTvColors.AccentCyan,
    onPrimary = Color(0xFF04101C),
    secondary = EurekaTvColors.AccentIndigo,
    onSecondary = Color.White,
    background = EurekaTvColors.Background,
    onBackground = EurekaTvColors.TextPrimary,
    surface = EurekaTvColors.Surface,
    onSurface = EurekaTvColors.TextPrimary,
    surfaceVariant = EurekaTvColors.SurfaceElevated,
    onSurfaceVariant = EurekaTvColors.TextSecondary,
    outline = EurekaTvColors.Border
)

@Composable
fun EurekaTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = EurekaTvDarkScheme,
        content = content
    )
}
