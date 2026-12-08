package io.github.jordanwoodson.tinyscreen

import androidx.media3.common.C
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.stream.resolvers.TwitchResolver
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TwitchClipTest {
    @Test
    fun clipPlaybackUsesTheSharedOrSavedPosition() {
        val response = """{"data":{"clip":{"playbackAccessToken":{"signature":"sig","value":"token"},
            "videoQualities":[{"quality":"720","frameRate":60,"sourceURL":"https://example.org/clip.mp4"}]}}}"""
        val resolver = TwitchResolver()
        val embed = Embed("twitch-clip", "TestClip")
        assertEquals(C.TIME_UNSET, resolver.parseClip(response, embed).startPositionMs)
        assertEquals(17_000L, resolver.parseClip(response, embed.copy(startSeconds = 17)).startPositionMs)
    }
}
