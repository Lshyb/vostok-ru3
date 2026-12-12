package com.vostok.ru3.core.display

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RefreshRateHelperTest {

    @Test
    fun selects120HzAtNativeResolutionForOnePlus13T() {
        val modes = listOf(
            DisplayModeInfo(modeId = 1, width = 1216, height = 2640, refreshRate = 60f),
            DisplayModeInfo(modeId = 2, width = 1216, height = 2640, refreshRate = 90f),
            DisplayModeInfo(modeId = 3, width = 1216, height = 2640, refreshRate = 120f)
        )
        val best = selectBestRefreshRateMode(modes, 1216, 2640)!!
        assertEquals(3, best.modeId)
        assertEquals(120f, best.refreshRate, 0.01f)
    }

    @Test
    fun selects144HzWithoutDowngradingResolutionForXiaomiPad7SPro() {
        val modes = listOf(
            DisplayModeInfo(modeId = 10, width = 1600, height = 1068, refreshRate = 144f),
            DisplayModeInfo(modeId = 11, width = 3200, height = 2136, refreshRate = 60f),
            DisplayModeInfo(modeId = 12, width = 3200, height = 2136, refreshRate = 120f),
            DisplayModeInfo(modeId = 13, width = 3200, height = 2136, refreshRate = 144f)
        )
        val best = selectBestRefreshRateMode(modes, 3200, 2136)!!
        assertEquals(13, best.modeId)
        assertEquals(3200, best.width)
        assertEquals(2136, best.height)
        assertEquals(144f, best.refreshRate, 0.01f)
    }

    @Test
    fun handlesEmptyAndFallbackModes() {
        assertNull(selectBestRefreshRateMode(emptyList(), 1080, 2400))
        val modes = listOf(
            DisplayModeInfo(modeId = 1, width = 1080, height = 2400, refreshRate = 60f),
            DisplayModeInfo(modeId = 2, width = 1440, height = 3200, refreshRate = 120f)
        )
        val fallback = selectBestRefreshRateMode(modes, 999, 999)!!
        assertEquals(2, fallback.modeId)
        assertEquals(120f, fallback.refreshRate, 0.01f)
    }
}
