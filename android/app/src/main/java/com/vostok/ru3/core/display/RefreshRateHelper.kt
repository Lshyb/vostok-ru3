package com.vostok.ru3.core.display

import android.app.Activity
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.WindowManager
import kotlin.math.roundToInt

data class DisplayModeInfo(
    val modeId: Int,
    val width: Int,
    val height: Int,
    val refreshRate: Float
)

/**
 * Picks the highest refresh rate at the display's active native resolution so devices like
 * OnePlus 13T (120Hz LTPO) and Xiaomi Pad 7S Pro (144Hz) never downgrade resolution.
 */
fun selectBestRefreshRateMode(
    modes: List<DisplayModeInfo>,
    currentWidth: Int,
    currentHeight: Int
): DisplayModeInfo? {
    if (modes.isEmpty()) return null
    val sameResolution = modes.filter { it.width == currentWidth && it.height == currentHeight }
    val candidates = sameResolution.ifEmpty { modes }
    return candidates.maxByOrNull { it.refreshRate }
}

private fun Activity.activeDisplay(): Display? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        display
    } else {
        @Suppress("DEPRECATION")
        windowManager?.defaultDisplay
    }

/**
 * Requests the highest native-resolution display mode and configures cutout edge-to-edge layout.
 * Returns the selected refresh rate in Hz.
 */
fun Activity.applyOptimalRefreshRate(): Float {
    val active = activeDisplay() ?: return 60f
    val current = active.mode
    val modes = active.supportedModes.map {
        DisplayModeInfo(
            modeId = it.modeId,
            width = it.physicalWidth,
            height = it.physicalHeight,
            refreshRate = it.refreshRate
        )
    }
    val best = selectBestRefreshRateMode(modes, current.physicalWidth, current.physicalHeight)
    val attrs = window.attributes
    var changed = false

    if (best != null) {
        if (attrs.preferredDisplayModeId != best.modeId) {
            attrs.preferredDisplayModeId = best.modeId
            changed = true
        }
        if (attrs.preferredRefreshRate != best.refreshRate) {
            attrs.preferredRefreshRate = best.refreshRate
            changed = true
        }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        if (attrs.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS) {
            attrs.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            changed = true
        }
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        if (attrs.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES) {
            attrs.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            changed = true
        }
    }

    if (changed) {
        window.attributes = attrs
    }
    return best?.refreshRate ?: current.refreshRate
}

fun Activity.observeDisplayRefreshRate(onRateChanged: (Int) -> Unit): DisplayManager.DisplayListener? {
    val dm = getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager ?: return null
    val listener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            val activeId = activeDisplay()?.displayId
            if (activeId == null || activeId == displayId) {
                val rate = applyOptimalRefreshRate()
                onRateChanged(rate.roundToInt())
            }
        }
    }
    dm.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
    return listener
}

fun Activity.unregisterDisplayRefreshRate(listener: DisplayManager.DisplayListener?) {
    if (listener == null) return
    val dm = getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager ?: return
    dm.unregisterDisplayListener(listener)
}
