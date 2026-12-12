package com.vostok.ru3.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object VostokColors {
    val VolgaNavy = Color(0xFF14315C)
    val VolgaNavyLight = Color(0xFF284D88)
    val StressCrimson = Color(0xFFC62828)
    val StressCrimsonDark = Color(0xFFFF8A80)
    val WarmParchment = Color(0xFFFAF8F4)
    val CardWhite = Color(0xFFFFFFFF)
    val SurfaceTint = Color(0xFFF0F4FA)
    val SuccessSage = Color(0xFF2E7D32)
    val SuccessContainer = Color(0xFFE8F5E9)
    val WarningAmber = Color(0xFFD97706)
    val WarningContainer = Color(0xFFFEF3C7)
    val ErrorContainer = Color(0xFFFFEBEE)
}

private val LightColors = lightColorScheme(
    primary = VostokColors.VolgaNavy,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6F7),
    onPrimaryContainer = VostokColors.VolgaNavy,
    secondary = VostokColors.StressCrimson,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDAD6),
    onSecondaryContainer = Color(0xFF410002),
    background = VostokColors.WarmParchment,
    onBackground = Color(0xFF1B1C1F),
    surface = VostokColors.CardWhite,
    onSurface = Color(0xFF1B1C1F),
    surfaceVariant = VostokColors.SurfaceTint,
    onSurfaceVariant = Color(0xFF49505C),
    outline = Color(0xFFD5DCE6)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9AB9F5),
    onPrimary = Color(0xFF0A2246),
    primaryContainer = Color(0xFF1C3A6B),
    onPrimaryContainer = Color(0xFFDCE6F7),
    secondary = VostokColors.StressCrimsonDark,
    onSecondary = Color(0xFF4B0C0C),
    background = Color(0xFF121418),
    surface = Color(0xFF1B1E24),
    surfaceVariant = Color(0xFF252A33)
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
