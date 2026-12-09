package io.github.jordanwoodson.tinyscreen

import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.stream.EmbedMediaItem
import io.github.jordanwoodson.tinyscreen.stream.EmbedMetadata
import io.github.jordanwoodson.tinyscreen.stream.TopEmbed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EmbedTest {
    @Test
    fun parsesChannelHashes() {
        assertEquals(Embed("kick", "destiny"), Embed.fromHash("#kick/destiny"))
        assertEquals(Embed("twitch", "moonmoon"), Embed.fromHash("#twitch/moonmoon"))
        assertEquals(Embed("rumble", "v5qi58n"), Embed.fromHash("#rumble/v5qi58n"))
        assertEquals(Embed("linkers", "ozma"), Embed.fromHash("#linkers/ozma"))
        assertEquals("Linkers", Embed("linkers", "ozma").platformName)
    }

    @Test
    fun parsesKickVodWithChannelAndUuid() {
        val e = Embed.fromHash("#kick-vod/Destiny/489b8b26-8a97-400f-9845-13d8f6fa6d1b")
        assertEquals(Embed("kick-vod", "Destiny/489b8b26-8a97-400f-9845-13d8f6fa6d1b"), e)
        assertEquals("Destiny", e!!.displayId)
    }

    @Test
    fun parsesStartTimeAndYoutubeLive() {
        assertEquals(Embed("youtube", "dQw4w9WgXcQ", 42), Embed.fromHash("#youtube/dQw4w9WgXcQ?t=42s"))
        assertEquals(Embed("youtube", "dQw4w9WgXcQ"), Embed.fromHash("#youtube-live/dQw4w9WgXcQ"))
    }

    @Test
    fun parsesFacebookAndRumblePub() {
        assertEquals(Embed("facebook", "somepage/videos/1234567890123"), Embed.fromHash("#facebook/somepage/videos/1234567890123"))
        assertEquals(Embed("rumble", "v5qi58n/?pub=4abcd"), Embed.fromHash("#rumble/v5qi58n/?pub=4abcd"))
        assertEquals(Embed("rumble", "v1abcdefg/?pub=4abcd"), Embed.fromHash("#rumble/v1abcdefg/?pub=4abcd"))
    }

    @Test
    fun rejectsUnknownOrShortHashes() {
        assertNull(Embed.fromHash("#notaplatform/whatever"))
        assertNull(Embed.fromHash("#kick/ab"))
        assertNull(Embed.fromHash("kick/destiny"))
    }

    @Test
    fun matchingIsCaseInsensitiveExceptYoutube() {
        assertEquals(true, Embed("kick", "Destiny").matches("kick", "destiny"))
        assertEquals(false, Embed("youtube", "AbCdEfGhIjK").matches("youtube", "abcdefghijk"))
    }

    @Test
    fun topEmbedShowsTheStreamsViewersOnlyWhileLive() {
        fun top(live: Boolean?, viewers: Int?) =
            TopEmbed("kick", "destiny", count = 727, mediaItem = EmbedMediaItem(metadata = EmbedMetadata(live = live, viewers = viewers)))
        assertEquals(3257, top(live = true, viewers = 3257).streamViewers)
        assertNull(top(live = false, viewers = 3257).streamViewers)
        assertNull(top(live = null, viewers = 3257).streamViewers)
        assertNull(top(live = true, viewers = null).streamViewers)
        assertNull(TopEmbed("twitch", "chessclub", count = 12).streamViewers)
    }
}
