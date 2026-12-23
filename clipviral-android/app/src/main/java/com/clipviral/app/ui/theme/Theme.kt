package com.clipviral.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF09090F)
val SurfaceCard = Color(0xFF131320)
val SurfaceCardElevated = Color(0xFF1B1B2E)
val SurfaceStroke = Color(0xFF282842)

val AccentViolet = Color(0xFF7C3AED)
val AccentPink = Color(0xFFEC4899)
val AccentCyan = Color(0xFF06B6D4)
val ScoreEmerald = Color(0xFF10B981)
val ScoreAmber = Color(0xFFF59E0B)
val ScoreRose = Color(0xFFF43F5E)

val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF94A3B8)
val TextMuted = Color(0xFF64748B)

private val ClipViralDarkScheme = darkColorScheme(
    primary = AccentViolet,
    onPrimary = Color.White,
    secondary = AccentPink,
    onSecondary = Color.White,
    tertiary = AccentCyan,
    background = BgDark,
    onBackground = TextPrimary,
    surface = SurfaceCard,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceCardElevated,
    onSurfaceVariant = TextSecondary,
    outline = SurfaceStroke,
    error = ScoreRose,
    onError = Color.White
)

@Composable
fun ClipViralTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ClipViralDarkScheme,
        content = content
    )
}
