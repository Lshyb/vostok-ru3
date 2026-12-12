package com.vostok.ru3.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vostok.ru3.BuildConfig
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Motion tokens tuned for 120Hz (OnePlus 13T) and 144Hz (Xiaomi Pad 7S Pro) displays.
 * All transforms operate on GPU layers (translation / alpha / scale) without layout thrashing.
 */
object EditorialMotion {
    val EditorialEasing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)

    val SnappySpring = spring<Float>(
        dampingRatio = 0.88f,
        stiffness = 620f
    )

    val GentleIntSizeSpring = spring<IntSize>(
        dampingRatio = 0.90f,
        stiffness = 460f
    )

    val ColorSpec = tween<Color>(
        durationMillis = 190,
        easing = FastOutSlowInEasing
    )

    const val TAB_DURATION_MS = 210
    const val CARD_DURATION_MS = 240
}

fun Modifier.editorialPressScale(pressedScale: Float = 0.97f): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = EditorialMotion.SnappySpring,
        label = "editorialPressScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    waitForUpOrCancellation()
                    pressed = false
                }
            }
        }
}

/**
 * Silky cold-launch Editorial reveal matching the Oxide Crimson & Gold Star app icon,
 * running concurrently while SQLite finishes loading underneath.
 */
@Composable
fun VostokLaunchOverlay(onFinished: () -> Unit) {
    val titleAlpha = remember { Animatable(0f) }
    val titleShiftPx = remember { Animatable(22f) }
    val starScale = remember { Animatable(0.6f) }
    val starRotation = remember { Animatable(-48f) }
    val ruleProgress = remember { Animatable(0f) }
    val overlayAlpha = remember { Animatable(1f) }
    val overlayScale = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        coroutineScope {
            launch {
                titleAlpha.animateTo(1f, tween(240, easing = EditorialMotion.EditorialEasing))
            }
            launch {
                titleShiftPx.animateTo(0f, tween(280, easing = EditorialMotion.EditorialEasing))
            }
            launch {
                starScale.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 420f))
            }
            launch {
                starRotation.animateTo(0f, tween(340, easing = EditorialMotion.EditorialEasing))
            }
            launch {
                delay(70)
                ruleProgress.animateTo(1f, tween(280, easing = EditorialMotion.EditorialEasing))
            }
        }
        delay(230)
        coroutineScope {
            launch {
                overlayAlpha.animateTo(0f, tween(230, easing = EditorialMotion.EditorialEasing))
            }
            launch {
                overlayScale.animateTo(1.035f, tween(230, easing = EditorialMotion.EditorialEasing))
            }
        }
        onFinished()
    }

    val crimsonCenter = Color(0xFF9E3A31)
    val crimsonEdge = Color(0xFF70211A)
    val ivory = Color(0xFFFAF6EE)
    val paleGold = Color(0xFFEBD4AC)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = overlayAlpha.value
                scaleX = overlayScale.value
                scaleY = overlayScale.value
            }
            .background(Brush.radialGradient(colors = listOf(crimsonCenter, crimsonEdge))),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.graphicsLayer {
                    alpha = titleAlpha.value
                    translationY = titleShiftPx.value
                }
            ) {
                Text(
                    text = "Восток",
                    fontFamily = FontFamily.Serif,
                    fontSize = 44.sp,
                    color = ivory,
                    letterSpacing = 0.5.sp
                )
                Spacer(Modifier.width(12.dp))
                Canvas(
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            scaleX = starScale.value
                            scaleY = starScale.value
                            rotationZ = starRotation.value
                        }
                ) {
                    val r = size.width / 2f
                    drawPath(
                        Path().apply {
                            moveTo(r, 0f)
                            lineTo(1.18f * r, 0.82f * r)
                            lineTo(2f * r, r)
                            lineTo(1.18f * r, 1.18f * r)
                            lineTo(r, 2f * r)
                            lineTo(0.82f * r, 1.18f * r)
                            lineTo(0f, r)
                            lineTo(0.82f * r, 0.82f * r)
                            close()
                        },
                        color = paleGold
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .width(148.dp)
                    .height(1.dp)
                    .graphicsLayer {
                        scaleX = ruleProgress.value
                    }
                    .background(paleGold.copy(alpha = 0.72f))
            )
            Spacer(Modifier.height(12.dp))

            Text(
                text = "东方大学俄语 · 第 3 册 · v${BuildConfig.VERSION_NAME}",
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Normal,
                fontSize = 13.sp,
                letterSpacing = 1.2.sp,
                color = ivory.copy(alpha = 0.84f),
                modifier = Modifier.graphicsLayer {
                    alpha = ruleProgress.value
                }
            )
        }
    }
}
