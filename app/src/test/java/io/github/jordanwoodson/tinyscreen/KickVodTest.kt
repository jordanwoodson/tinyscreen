package io.github.jordanwoodson.tinyscreen

import io.github.jordanwoodson.tinyscreen.net.Http
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.stream.LatestVod
import io.github.jordanwoodson.tinyscreen.stream.LinkParser
import io.github.jordanwoodson.tinyscreen.stream.kickVodIdChanges
import io.github.jordanwoodson.tinyscreen.stream.resolvers.KickVodNotFoundException
import io.github.jordanwoodson.tinyscreen.stream.resolvers.KickVodResolver
import io.github.jordanwoodson.tinyscreen.ui.platformPageUrl
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Kick's VODs moved to new (UUIDv7) ids; fixtures are trimmed answers from Kick and live.destiny.gg, December 2026. */
@RunWith(RobolectricTestRunner::class)
class KickVodTest {
    private fun fixture(name: String) = requireNotNull(javaClass.getResource("/kick/$name")) { name }.readText()

    private fun feed() = Http.json.decodeFromString(ListSerializer(LatestVod.serializer()), fixture("feed_vods.json"))

    @Test
    fun `a web kick video plays its recording with its title`() {
        val vod = KickVodResolver.parseVideo(fixture("web_video.json"))
        assertEquals(
            "https://stream.kick.com/3c81249a5ce0/ivs/v1/196233775518/0PMYoN0I2p4i/2026/12/5/18/33/lXAAb49ZTtz8/media/hls/master.m3u8",
            vod.recordingUrl,
        )
        assertEquals("bing chilling! streamin' and memein'", vod.title)
        assertEquals("destiny", vod.channel)
    }

    @Test
    fun `a video Kick doesn't know, or one without a recording, is not found`() {
        assertThrows(KickVodNotFoundException::class.java) { KickVodResolver.parseVideo(fixture("web_video_not_found.json")) }
        // As the channel's list has them, with recording_url empty
        val unrecorded = """{"data":{"id":"01a24d31-5f38-7053-a932-fe6e07512325","recording_url":"","title":"wow hi"},"message":"Success"}"""
        assertThrows(KickVodNotFoundException::class.java) { KickVodResolver.parseVideo(unrecorded) }
    }

    @Test
    fun `new ids are version 7 UUIDs and old ones are not`() {
        assertTrue(KickVodResolver.isCurrentId("01a2477b-cf10-75ba-bd13-93178da6e5bb"))
        assertFalse(KickVodResolver.isCurrentId("19aa4598-a14b-469c-a0b3-49c9732374b6"))
    }

    @Test
    fun `an old id maps to the new one with the same start time`() {
        val old = fixture("v2_videos.json")
        val new = fixture("web_videos.json")
        assertEquals("01a2477b-cf10-75ba-bd13-93178da6e5bb", KickVodResolver.newIdByStartTime("19aa4598-a14b-469c-a0b3-49c9732374b6", old, new))
        assertEquals("01a24d31-5f38-7053-a932-fe6e07512325", KickVodResolver.newIdByStartTime("9AF6D0F5-14BE-46A2-A3C3-5FF75F39BAF6", old, new))
        assertNull(KickVodResolver.newIdByStartTime("00000000-0000-4000-8000-000000000000", old, new))
        // Nothing in the new list started then
        assertNull(KickVodResolver.newIdByStartTime("19aa4598-a14b-469c-a0b3-49c9732374b6", old, """{"data":[]}"""))
    }

    @Test
    fun `the feed's Kick VODs open, link and list by their new ids`() {
        val vods = feed().map { it.withCurrentKickId() }
        val bing = vods.single { it.id == "19aa4598-a14b-469c-a0b3-49c9732374b6" }
        assertEquals("/bigscreen#kick-vod/Destiny/01a2477b-cf10-75ba-bd13-93178da6e5bb", bing.embedUrl)
        assertEquals("/bigscreen#kick-vod/Destiny/19aa4598-a14b-469c-a0b3-49c9732374b6", bing.previousEmbedUrl)
        assertEquals("bing chilling! streamin' and memein'", bing.title)
        val embed = LinkParser.parse(bing.embedUrl!!)!!
        assertEquals(Embed("kick-vod", "Destiny/01a2477b-cf10-75ba-bd13-93178da6e5bb"), embed)
        assertEquals("https://kick.com/Destiny/videos/01a2477b-cf10-75ba-bd13-93178da6e5bb", platformPageUrl(embed))
        // Already current: unchanged
        assertEquals(bing, bing.withCurrentKickId())
        // Not Kick: unchanged
        val youtube = LatestVod(id = "abc", platform = "youtube", url = "https://www.youtube.com/watch?v=abc", embedUrl = "/bigscreen#youtube/abc")
        assertEquals(youtube, youtube.withCurrentKickId())
    }

    @Test
    fun `old ids resolve through the feed, and old links point at the new id`() {
        val changes = feed().map { it.withCurrentKickId() }.kickVodIdChanges()
        assertEquals("01a2477b-cf10-75ba-bd13-93178da6e5bb", changes["19aa4598-a14b-469c-a0b3-49c9732374b6"])
        assertEquals(changes, feed().kickVodIdChanges())
        KickVodResolver.learnFromFeed(feed())
        assertEquals("Destiny/01a2477b-cf10-75ba-bd13-93178da6e5bb", KickVodResolver.currentEmbedId("Destiny/19aa4598-a14b-469c-a0b3-49c9732374b6"))
        assertEquals("01a2477b-cf10-75ba-bd13-93178da6e5bb", KickVodResolver.currentEmbedId("19aa4598-a14b-469c-a0b3-49c9732374b6"))
        assertEquals("Destiny/01a2477b-cf10-75ba-bd13-93178da6e5bb", KickVodResolver.currentEmbedId("Destiny/01a2477b-cf10-75ba-bd13-93178da6e5bb"))
        assertEquals(
            "https://kick.com/Destiny/videos/01a2477b-cf10-75ba-bd13-93178da6e5bb",
            platformPageUrl(Embed("kick-vod", "Destiny/19aa4598-a14b-469c-a0b3-49c9732374b6")),
        )
    }

    @Test
    fun `VOD chat replay finds a Kick VOD open under its new or its old id`() {
        val bing = feed().map { it.withCurrentKickId() }.single { it.id == "19aa4598-a14b-469c-a0b3-49c9732374b6" }
        assertTrue(bing.plays(Embed("kick-vod", "Destiny/01a2477b-cf10-75ba-bd13-93178da6e5bb")))
        assertTrue(bing.plays(Embed("kick-vod", "destiny/01A2477B-CF10-75BA-BD13-93178DA6E5BB")))
        assertTrue(bing.plays(Embed("kick-vod", "Destiny/19aa4598-a14b-469c-a0b3-49c9732374b6")))
        // kick.com/video/<id> links carry no channel
        assertTrue(bing.plays(Embed("kick-vod", "19aa4598-a14b-469c-a0b3-49c9732374b6", startSeconds = 90)))
        assertFalse(bing.plays(Embed("kick-vod", "Destiny/01a24d31-5f38-7053-a932-fe6e07512325")))
        assertFalse(bing.plays(Embed("kick", "destiny")))
        val youtube = LatestVod(id = "abc", platform = "youtube", embedUrl = "/bigscreen#youtube/abc")
        assertTrue(youtube.plays(Embed("youtube", "abc")))
        assertFalse(youtube.plays(Embed("youtube", "abd")))
    }
}
