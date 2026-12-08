package io.github.jordanwoodson.tinyscreen

import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.stream.LinkParser
import io.github.jordanwoodson.tinyscreen.ui.canPlayInSecondSlot
import io.github.jordanwoodson.tinyscreen.ui.secondSlotUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SecondSlotTest {
    @Test
    fun offersOnlyWebEmbeds() {
        assertTrue(Embed("youtube", "dQw4w9WgXcQ").canPlayInSecondSlot())
        assertTrue(Embed("twitch", "moonmoon").canPlayInSecondSlot())
        assertTrue(Embed("kick", "destiny").canPlayInSecondSlot())
        assertFalse(Embed("kick-vod", "Destiny/489b8b26-8a97-400f-9845-13d8f6fa6d1b").canPlayInSecondSlot())
        assertFalse(Embed("kick-clip", "destiny/clips/clip_01").canPlayInSecondSlot())
    }

    @Test
    fun kickVodLinkFromPastStreamsIsNotOffered() {
        val embed = LinkParser.parse("https://kick.com/destiny/videos/489b8b26-8a97-400f-9845-13d8f6fa6d1b")
        assertEquals("kick-vod", embed!!.platform)
        assertFalse(embed.canPlayInSecondSlot())
    }

    @Test
    fun providerMuteOnlyWhenTheWebViewCantMute() {
        val yt = Embed("youtube", "dQw4w9WgXcQ")
        assertEquals(yt.webEmbedUrl(), yt.secondSlotUrl(providerMute = false))
        assertTrue(yt.secondSlotUrl(providerMute = true)!!.endsWith("&mute=1"))
        assertTrue(Embed("twitch", "moonmoon").secondSlotUrl(providerMute = true)!!.endsWith("&muted=true"))
        assertNull(Embed("kick-vod", "Destiny/489b8b26-8a97-400f-9845-13d8f6fa6d1b").secondSlotUrl(providerMute = false))
    }
}
