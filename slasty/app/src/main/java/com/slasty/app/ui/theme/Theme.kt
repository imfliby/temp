package com.slasty.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val DarkBackground = Color(0xFF0D0D0D)
val DarkSurface = Color(0xFF171717)
val DarkSurfaceHigh = Color(0xFF242424)
val DarkBubble = Color(0xFF2F2F2F)
val CodeBackground = Color(0xFF1B1B1B)
val CodeHeader = Color(0xFF242424)
val TextPrimary = Color(0xFFECECEC)
val TextSecondary = Color(0xFF9B9B9B)
val ErrorTint = Color(0xFF3A2323)

private val SlastyColorScheme = darkColorScheme(
    background = DarkBackground,
    onBackground = TextPrimary,
    surface = DarkSurface,
    onSurface = TextPrimary,
    surfaceVariant = DarkSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    primary = Color.White,
    onPrimary = Color.Black,
    secondary = DarkBubble,
    onSecondary = TextPrimary,
    outline = Color(0xFF2E2E2E),
    error = Color(0xFFE57373),
)

@Composable
fun SlastyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SlastyColorScheme,
        content = content,
    )
}
