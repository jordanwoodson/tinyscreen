package io.github.jordanwoodson.tinyscreen

import android.app.Application
import io.github.jordanwoodson.tinyscreen.player.PlaybackCheckpoint
import io.github.jordanwoodson.tinyscreen.player.Recovery
import io.github.jordanwoodson.tinyscreen.player.ResolvedStream
import io.github.jordanwoodson.tinyscreen.player.StreamKind
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.ui.Playback
import io.github.jordanwoodson.tinyscreen.ui.SecondaryPlayback
import io.github.jordanwoodson.tinyscreen.ui.canFallBackToWeb
import io.github.jordanwoodson.tinyscreen.ui.pendingCheckpoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class PlaybackTransitionsTest {
    private val embed = Embed("youtube", "video", 7)

    @Test fun exhaustedVodNeedsAnAvailableWebPlayer() {
        val vod = Playback.Native(embed, ResolvedStream("https://example.com/test", StreamKind.Hls, isLive = false))
        assertTrue(vod.canFallBackToWeb(Recovery.GaveUp))
        assertFalse(vod.canFallBackToWeb(Recovery.Retrying))
        assertFalse(vod.canFallBackToWeb(Recovery.Offline))
        assertFalse(vod.copy(stream = vod.stream.copy(isLive = true)).canFallBackToWeb(Recovery.GaveUp))
        assertFalse(vod.copy(embed = Embed("kick-vod", "test")).canFallBackToWeb(Recovery.GaveUp))
    }

    @Test fun pausedRestoreSurvivesResolutionAndWebPlayerStartup() {
        val paused = PlaybackCheckpoint(46_789L, false)
        val resolving = Playback.Resolving(embed, paused)
        val web = Playback.Web(embed, embed.webEmbedUrl()!!, restore = resolving.pendingCheckpoint(embed))
        assertEquals(paused, web.pendingCheckpoint(embed))
        assertNull(resolving.pendingCheckpoint(embed.copy(id = "another")))
        assertNull(web.pendingCheckpoint(embed.copy(startSeconds = 42)))
    }

    @Test fun swapCarriesTheCurrentPositionAndPauseIntoTheSecondPlayer() {
        val checkpoint = PlaybackCheckpoint(24_567, false)
        val swapped = SecondaryPlayback.fromMain(embed, checkpoint)
        assertEquals(embed.copy(startSeconds = 24), swapped.embed)
        assertEquals(checkpoint, swapped.restore)
        assertEquals(embed, SecondaryPlayback.fromMain(embed, null).embed)
    }
}
