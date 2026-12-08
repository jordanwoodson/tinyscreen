package io.github.jordanwoodson.tinyscreen

import android.app.Application
import androidx.media3.common.Format
import androidx.media3.common.TrackGroup
import io.github.jordanwoodson.tinyscreen.player.PlayIntent
import io.github.jordanwoodson.tinyscreen.player.QualityOption
import io.github.jordanwoodson.tinyscreen.player.nearestQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Media3's Format needs Android's TextUtils
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class PlaybackIntentAndQualityTest {
    private fun option(height: Int, fps: Float = 30f, bitrate: Int = height * 4_000, label: String = "${height}p") =
        QualityOption(label, height, bitrate, TrackGroup(format(height, fps)), 0, fps)

    private fun format(height: Int, fps: Float) = Format.Builder()
        .setHeight(if (height > 0) height else Format.NO_VALUE)
        .setFrameRate(if (fps > 0) fps else Format.NO_VALUE.toFloat())
        .build()

    private val kick = listOf(option(1080, 60f), option(720, 60f), option(480), option(360), option(160))

    @Test
    fun aHandPickFindsTheSameRenditionInANewMaster() {
        val picked = option(720, 60f, label = "720p60")
        assertEquals(720, nearestQuality(kick, picked)?.height)
        assertEquals(60f, nearestQuality(kick, picked)?.frameRate)
    }

    @Test
    fun theClosestHeightWinsThenTheLowerOneOnATie() {
        // A Twitch preroll master only had up to 480p; the full one has 1080p60, 720p60 and 480p
        assertEquals(480, nearestQuality(listOf(option(1080), option(480), option(160)), option(720))?.height)
        assertEquals(600, nearestQuality(listOf(option(840), option(600)), option(720))?.height)
        assertEquals(1080, nearestQuality(listOf(option(1080), option(160)), option(900))?.height)
    }

    @Test
    fun frameRateDecidesBetweenRenditionsOfTheSameHeight() {
        val both = listOf(option(720, 30f), option(720, 60f), option(480))
        assertEquals(60f, nearestQuality(both, option(720, 60f))?.frameRate)
        assertEquals(30f, nearestQuality(both, option(720, 30f))?.frameRate)
        // Same height and frame rate: the better bitrate
        val twins = listOf(option(720, 60f, bitrate = 2_000_000), option(720, 60f, bitrate = 3_400_000))
        assertEquals(3_400_000, nearestQuality(twins, option(720, 60f))?.bitrate)
    }

    @Test
    fun renditionsWithoutAHeightMatchByBitrate() {
        val audioLike = listOf(option(0, 0f, bitrate = 160_000), option(0, 0f, bitrate = 64_000))
        assertEquals(160_000, nearestQuality(audioLike, option(0, 0f, bitrate = 150_000))?.bitrate)
        assertNull(nearestQuality(emptyList(), option(720)))
        // A picked height never matches a rendition that has none
        assertNull(nearestQuality(audioLike, option(720)))
    }

    @Test
    fun aPauseWhileResolvingWinsOverWhatWasWantedWhenItStarted() {
        val intent = PlayIntent()
        val mark = intent.mark()
        intent.record(false) // notification pause, sleep timer or leaving the app
        assertFalse(intent.resolve(mark, requested = true))
    }

    @Test
    fun withoutPlayOrPauseMeanwhileTheRequestStands() {
        val intent = PlayIntent()
        intent.record(false) // the previous stream was paused before this one was opened
        val mark = intent.mark()
        assertTrue(intent.resolve(mark, requested = true))
        assertFalse(intent.resolve(mark, requested = false))
    }

    @Test
    fun playPressedWhileResolvingAPausedReloadPlays() {
        val intent = PlayIntent()
        val mark = intent.mark()
        intent.record(false)
        intent.record(true)
        assertTrue(intent.resolve(mark, requested = false))
    }
}
