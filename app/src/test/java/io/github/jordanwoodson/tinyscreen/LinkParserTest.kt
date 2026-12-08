package io.github.jordanwoodson.tinyscreen

import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.stream.LinkParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LinkParserTest {
    @Test
    fun youtubeHasADomainBoundaryAndKickClipsRetainTheirChannel() {
        assertNull(LinkParser.parse("https://notyoutube.com/watch?v=abc"))
        assertEquals(Embed("youtube", "abc"), LinkParser.parse("https://music.youtube.com/watch?v=abc"))
        val clip = LinkParser.parse("https://kick.com/destiny/clips/clip123")!!
        assertEquals("https://kick.com/destiny/clips/clip123", io.github.jordanwoodson.tinyscreen.ui.platformPageUrl(clip))
        assertEquals(clip, Embed.fromHash(clip.hash))
    }

    @Test
    fun sharedClipsAndKickRecordingsReopenAtTheSavedMoment() {
        val uuid = "01A2477B-CF10-75BA-BD13-93178DA6E5BB"
        for (length in listOf(65, 128)) {
            val slug = "A".repeat(length)
            val clip = LinkParser.parse("https://clips.twitch.tv/$slug")!!
            assertEquals(Embed("twitch-clip", slug, 17), LinkParser.parse(clip.copy(startSeconds = 17).bigscreenUrl))
        }
        val vod = LinkParser.parse("https://kick.com/Destiny/videos/$uuid?t=42")!!
        assertEquals(Embed("kick-vod", "Destiny/$uuid", 42), LinkParser.parse(vod.bigscreenUrl))
        assertNull(Embed.fromHash("#twitch-clip/" + "A".repeat(129)))
        assertNull(Embed.fromHash("#twitch/" + "A".repeat(65)))
        assertNull(Embed.fromHash("#kick-vod/Destiny/invalid"))
    }

    @Test
    fun parsesPlatformLinks() {
        assertEquals(Embed("kick", "destiny"), LinkParser.parse("https://kick.com/Destiny"))
        assertEquals(Embed("youtube", "dQw4w9WgXcQ"), LinkParser.parse("watch https://youtu.be/dQw4w9WgXcQ"))
        assertEquals(Embed("twitch-vod", "123456"), LinkParser.parse("https://www.twitch.tv/videos/123456"))
        assertEquals(Embed("kick", "destiny"), LinkParser.parse("https://www.destiny.gg/bigscreen#kick/destiny"))
    }

    @Test
    fun `Linkers channels open from their hash, channel page and embed player links`() {
        val ozma = Embed("linkers", "ozma")
        assertEquals(ozma, LinkParser.parse("/bigscreen#linkers/ozma"))
        assertEquals(ozma, LinkParser.parse("https://linkers.ooo/streaming/channels/ozma"))
        assertEquals(ozma, LinkParser.parse("https://linkers.ooo/streaming/embed/player/ozma?autoplay=1"))
        assertNull(LinkParser.parse("https://linkers.ooo/streaming"))
        assertEquals("https://linkers.ooo/streaming/embed/player/ozma?autoplay=1&muted=0", ozma.webEmbedUrl())
        assertEquals("https://linkers.ooo/streaming/channels/ozma", io.github.jordanwoodson.tinyscreen.ui.platformPageUrl(ozma))
    }

    @Test
    fun `parses the site's own links to past streams and videos, which leave the host off`() {
        assertEquals(Embed("youtube", "hBCB99pNG4A"), LinkParser.parse("/bigscreen#youtube/hBCB99pNG4A"))
        assertEquals(
            Embed("kick-vod", "Destiny/37d74a91-efc7-4dd2-901d-1c1f178757e6"),
            LinkParser.parse("/bigscreen#kick-vod/Destiny/37d74a91-efc7-4dd2-901d-1c1f178757e6"),
        )
        assertNull(LinkParser.parse("/bigscreen"))
    }

    @Test
    fun keepsTimestamps() {
        assertEquals(Embed("youtube", "dQw4w9WgXcQ", 42), LinkParser.parse("https://youtu.be/dQw4w9WgXcQ?t=42"))
        assertEquals(Embed("youtube", "dQw4w9WgXcQ", 90), LinkParser.parse("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=1m30s"))
        assertEquals(Embed("youtube", "dQw4w9WgXcQ", 15), LinkParser.parse("https://www.youtube.com/watch?v=dQw4w9WgXcQ#t=15"))
        assertEquals(Embed("twitch-vod", "123456", 3723), LinkParser.parse("https://www.twitch.tv/videos/123456?t=01h02m03s"))
        assertEquals(
            Embed("kick-vod", "destiny/489b8b26-8a97-400f-9845-13d8f6fa6d1b", 90),
            LinkParser.parse("https://kick.com/destiny/videos/489b8b26-8a97-400f-9845-13d8f6fa6d1b?t=90"),
        )
        assertEquals(Embed("rumble", "v5qi58n", 30), LinkParser.parse("https://rumble.com/embed/v5qi58n/?start=30"))
        // Channels play live
        assertEquals(Embed("twitch", "destiny"), LinkParser.parse("https://www.twitch.tv/destiny?t=30"))
        assertEquals("#youtube/dQw4w9WgXcQ?t=42s", LinkParser.parse("https://youtu.be/dQw4w9WgXcQ?t=42")!!.hash)
    }

    @Test
    fun readsTimeFormats() {
        assertEquals(90, LinkParser.parseTime("90"))
        assertEquals(90, LinkParser.parseTime("90s"))
        assertEquals(3723, LinkParser.parseTime("1h2m3s"))
        assertEquals(120, LinkParser.parseTime("2m"))
        assertNull(LinkParser.parseTime("0"))
        assertNull(LinkParser.parseTime(""))
        assertNull(LinkParser.parseTime("soon"))
    }

    @Test
    fun rumbleLinks() {
        // Longer ids aren't cut to 7 characters
        assertEquals(Embed("rumble", "v1abcdefg"), LinkParser.parse("https://rumble.com/embed/v1abcdefg/"))
        // A page link's id isn't the embed id: it needs a lookup instead of a guess
        val page = "https://rumble.com/v5sraaz-myron-triggered-rubi-rose-over-this.html"
        assertNull(LinkParser.parse(page))
        assertEquals(page to null, LinkParser.rumblePage("look $page"))
        assertEquals(page to 75, LinkParser.rumblePage("$page?start=75"))
        assertNull(LinkParser.rumblePage("https://rumble.com/c/freshandfit"))
        assertNull(LinkParser.rumblePage("https://kick.com/v5sraaz-x.html"))
    }

    @Test
    fun rejectsTraversalAndEncodedPathSegments() {
        assertNull(LinkParser.parse("https://kick.com/a/videos/..%2F..%2F..%2F..%2Flogout"))
        assertNull(LinkParser.parse("https://kick.com/destiny/videos/..%2F..%2F..%2F..%2Flogout"))
        assertNull(LinkParser.parse("https://kick.com/video/..%2F..%2Flogout"))
        assertNull(LinkParser.parse("https://rumble.com/embed/..%2F..%2Fx"))
        assertNull(LinkParser.parse("https://kick.com/..%2Flogout"))
        assertEquals("https://rumble.com/embed/..%2F..%2Fx", Embed("rumble", "../../x").webEmbedUrl())
        assertEquals("https://rumble.com/embed/v5qi58n/?pub=4abcd", Embed("rumble", "v5qi58n/?pub=4abcd").webEmbedUrl())
    }
}
