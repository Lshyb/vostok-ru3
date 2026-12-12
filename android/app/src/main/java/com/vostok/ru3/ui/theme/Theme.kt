package com.vostok.ru3.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF1A3A6E),
    onPrimary = Color.White,
    secondary = Color(0xFFC62828),
    onSecondary = Color.White,
    background = Color(0xFFF8F9FC),
    surface = Color.White
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF90B4F8),
    onPrimary = Color(0xFF0E2244),
    secondary = Color(0xFFFF8A80),
    onSecondary = Color(0xFF4B0C0C)
)

@Composable
fun VostokRu3Theme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
