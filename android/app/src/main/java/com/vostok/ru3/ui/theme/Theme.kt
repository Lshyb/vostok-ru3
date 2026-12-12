package com.vostok.ru3.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

object VostokColors {
    val Paper = Color(0xFFF9F6F0)
    val Ink = Color(0xFF23211F)
    val Oxide = Color(0xFF93382F)
    val SuccessSage = Color(0xFF33604D)
    val SuccessContainer = Color(0xFFE3ECE2)
    val ErrorContainer = Color(0xFFF6E3DE)
}

private val light = lightColorScheme(
    background = VostokColors.Paper, surface = VostokColors.Paper,
    onBackground = VostokColors.Ink, onSurface = VostokColors.Ink,
    primary = VostokColors.Oxide, onPrimary = Color.White,
    secondary = VostokColors.Oxide, onSecondary = Color.White,
    primaryContainer = Color(0xFFF2E4DC), onPrimaryContainer = Color(0xFF69261F),
    secondaryContainer = Color(0xFFF2E4DC), onSecondaryContainer = Color(0xFF69261F),
    surfaceVariant = Color(0xFFEEEAE1), onSurfaceVariant = Color(0xFF605B55),
    surfaceContainer = Color(0xFFF4F0E8), surfaceContainerHigh = Color(0xFFF0ECE4),
    surfaceContainerLow = Color(0xFFF6F2EB), surfaceContainerHighest = Color(0xFFEBE6DB),
    surfaceTint = Color.Transparent, outline = Color(0xFF857F77),
    outlineVariant = Color(0xFFC9C3B9), error = VostokColors.Oxide,
    errorContainer = VostokColors.ErrorContainer
)

private val dark = darkColorScheme(
    primary = Color(0xFFFFB4A8), secondary = Color(0xFFFFB4A8),
    onPrimary = Color(0xFF511B15), onSecondary = Color(0xFF511B15),
    primaryContainer = Color(0xFF582B24), onPrimaryContainer = Color(0xFFFFE1D9),
    secondaryContainer = Color(0xFF582B24), onSecondaryContainer = Color(0xFFFFE1D9),
    background = Color(0xFF1B1917), surface = Color(0xFF1B1917),
    onBackground = VostokColors.Paper, onSurface = VostokColors.Paper,
    surfaceVariant = Color(0xFF322E2A), onSurfaceVariant = Color(0xFFD3CCC2),
    outlineVariant = Color(0xFF564F47)
)

private val type = Typography().let {
    it.copy(
        headlineMedium = it.headlineMedium.copy(fontFamily = FontFamily.Serif),
        headlineSmall = it.headlineSmall.copy(fontFamily = FontFamily.Serif),
        displaySmall = it.displaySmall.copy(fontFamily = FontFamily.Serif)
    )
}

@Composable
fun VostokRu3Theme(darkTheme: Boolean = false, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) dark else light,
        typography = type,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(2.dp),
            small = RoundedCornerShape(3.dp),
            medium = RoundedCornerShape(4.dp),
            large = RoundedCornerShape(6.dp)
        ),
        content = content
    )
}
