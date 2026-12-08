package io.github.jordanwoodson.tinyscreen

import io.github.jordanwoodson.tinyscreen.player.PinchResize
import io.github.jordanwoodson.tinyscreen.settings.CustomPlayerPreset
import io.github.jordanwoodson.tinyscreen.settings.PlayerPreset
import io.github.jordanwoodson.tinyscreen.settings.VideoResizeMode
import io.github.jordanwoodson.tinyscreen.settings.matchPlayerPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerControlsTest {
    @Test
    fun slowPinchOutSwitchesToFillOnce() {
        val pinch = PinchResize()
        var mode = VideoResizeMode.Fit
        val switches = mutableListOf<VideoResizeMode>()
        // 30 small steps of 1% each: no single event passes the threshold
        repeat(30) {
            pinch.onZoom(1.01f, mode)?.let { mode = it; switches += it }
        }
        assertEquals(listOf(VideoResizeMode.Fill), switches)
    }

    @Test
    fun slowPinchInSwitchesBackToFit() {
        val pinch = PinchResize()
        var mode = VideoResizeMode.Fill
        val switches = mutableListOf<VideoResizeMode>()
        repeat(30) {
            pinch.onZoom(0.99f, mode)?.let { mode = it; switches += it }
        }
        assertEquals(listOf(VideoResizeMode.Fit), switches)
    }

    @Test
    fun jitterAroundOneDoesNotSwitch() {
        val pinch = PinchResize()
        repeat(50) { i ->
            assertNull(pinch.onZoom(if (i % 2 == 0) 1.03f else 0.97f, VideoResizeMode.Fit))
        }
    }

    @Test
    fun ignoresInvalidZoom() {
        val pinch = PinchResize()
        assertNull(pinch.onZoom(Float.NaN, VideoResizeMode.Fit))
        assertNull(pinch.onZoom(0f, VideoResizeMode.Fit))
        assertEquals(VideoResizeMode.Fill, pinch.onZoom(1.2f, VideoResizeMode.Fit))
    }

    @Test
    fun savedPresetWithStatsWinsOverTheBuiltInItCameFrom() {
        val withStats = PlayerPreset.Xtra.config.copy(showStatsOverlay = true)
        val saved = CustomPlayerPreset("a", "Xtra with stats", withStats)
        val match = matchPlayerPreset(withStats, listOf(saved))
        assertEquals(saved, match.custom)
        assertNull(match.builtIn)
    }

    @Test
    fun builtInStillMatchesWithoutTheSavedPresetsExtras() {
        val saved = CustomPlayerPreset("a", "Xtra with stats", PlayerPreset.Xtra.config.copy(showStatsOverlay = true))
        val match = matchPlayerPreset(PlayerPreset.Xtra.config, listOf(saved))
        assertEquals(PlayerPreset.Xtra, match.builtIn)
        assertNull(match.custom)
    }

    @Test
    fun flippingStatsKeepsTheCorePresetSelected() {
        val saved = CustomPlayerPreset("a", "Mine", PlayerPreset.Vod.config.copy(seekStepSeconds = 60))
        val toggled = saved.config.copy(showStatsOverlay = true, resizeMode = VideoResizeMode.Fill)
        assertEquals(saved, matchPlayerPreset(toggled, listOf(saved)).custom)
        val builtIn = PlayerPreset.Live.config.copy(showStatsOverlay = true)
        assertEquals(PlayerPreset.Live, matchPlayerPreset(builtIn, listOf(saved)).builtIn)
    }

    @Test
    fun noMatchForAnUnsavedConfig() {
        val match = matchPlayerPreset(PlayerPreset.Xtra.config.copy(seekStepSeconds = 60), emptyList())
        assertNull(match.builtIn)
        assertNull(match.custom)
    }
}
