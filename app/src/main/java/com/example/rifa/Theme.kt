package com.example.rifa

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Black = Color(0xFF000000)
private val White = Color(0xFFFFFFFF)
private val DarkGray = Color(0xFF1E1E1E)
private val MidGray = Color(0xFF2A2A2A)
private val LineGray = Color(0xFF666666)

private val RifaColors = darkColorScheme(
    primary = White, onPrimary = Black,
    primaryContainer = MidGray, onPrimaryContainer = White,
    secondary = White, onSecondary = Black,
    secondaryContainer = MidGray, onSecondaryContainer = White,
    background = Black, onBackground = White,
    surface = Black, onSurface = White,
    surfaceVariant = DarkGray, onSurfaceVariant = White,
    surfaceContainer = Black, surfaceContainerLow = Black,
    surfaceContainerHigh = DarkGray, surfaceContainerHighest = DarkGray,
    outline = LineGray, outlineVariant = LineGray
)

@Composable
fun RifaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = RifaColors, content = content)
}

val PaidGreen = Color(0xFF46C001)