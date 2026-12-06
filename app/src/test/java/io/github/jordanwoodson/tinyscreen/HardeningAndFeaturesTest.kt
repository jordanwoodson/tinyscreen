package io.github.jordanwoodson.tinyscreen

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import io.github.jordanwoodson.tinyscreen.chat.ChatAssets
import io.github.jordanwoodson.tinyscreen.chat.ChatFilter
import io.github.jordanwoodson.tinyscreen.chat.ChatLine
import io.github.jordanwoodson.tinyscreen.chat.ChatRepository
import io.github.jordanwoodson.tinyscreen.chat.ChatUser
import io.github.jordanwoodson.tinyscreen.chat.Emote
import io.github.jordanwoodson.tinyscreen.chat.EmoteSet
import io.github.jordanwoodson.tinyscreen.chat.HighlightRules
import io.github.jordanwoodson.tinyscreen.chat.LinkTag
import io.github.jordanwoodson.tinyscreen.chat.MessageFormatter
import io.github.jordanwoodson.tinyscreen.chat.Segment
import io.github.jordanwoodson.tinyscreen.chat.Subscription
import io.github.jordanwoodson.tinyscreen.chat.platform.ChatTab
import io.github.jordanwoodson.tinyscreen.chat.platform.PlatformChats
import io.github.jordanwoodson.tinyscreen.chat.ui.isDirectImageUrl
import io.github.jordanwoodson.tinyscreen.chat.ui.tagColors
import io.github.jordanwoodson.tinyscreen.chat.ui.tagNotes
import io.github.jordanwoodson.tinyscreen.net.Http
import io.github.jordanwoodson.tinyscreen.player.ContinueWatching
import io.github.jordanwoodson.tinyscreen.player.SponsorBlock
import io.github.jordanwoodson.tinyscreen.player.VodBookmarks
import io.github.jordanwoodson.tinyscreen.settings.SettingsRepository
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.stream.StreamInfo
import io.github.jordanwoodson.tinyscreen.stream.resolvers.TwitchAdFilter
import io.github.jordanwoodson.tinyscreen.stream.resolvers.YouTubeResolver
import io.github.jordanwoodson.tinyscreen.ui.Content
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class HardeningAndFeaturesTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun sponsorBlockParsesAndSortsValidSegments() {
        val body = """
            [
              {"category":"intro","segment":[30.5, 45.0]},
              {"category":"sponsor","segment":[10.0, 20.0]},
              {"category":"sponsor","segment":[50.0, 40.0]}
            ]
        """.trimIndent()
        val segments = SponsorBlock.parseSegments(body)
        assertEquals(2, segments.size)
        assertEquals(10_000L, segments[0].startMs)
        assertEquals(20_000L, segments[0].endMs)
        assertEquals("sponsor", segments[0].label)
        assertEquals(30_500L, segments[1].startMs)
        assertEquals("intro", segments[1].label)
    }

    @Test
    fun youTubePickAudioPrefersDefaultOriginalTrackOverHigherBitrateDub() {
        val json = Http.json.parseToJsonElement(
            """
            [
              {"mimeType":"audio/mp4; codecs=\"mp4a.40.2\"","bitrate":256000,"url":"https://dub","audioTrack":{"id":"es.1","displayName":"Spanish (dubbed)","audioIsDefault":false}},
              {"mimeType":"audio/mp4; codecs=\"mp4a.40.2\"","bitrate":128000,"url":"https://orig","audioTrack":{"id":"en.4","displayName":"English (original)","audioIsDefault":true}}
            ]
            """.trimIndent(),
        ).jsonArray
        val picked = YouTubeResolver().pickAudio(json)
        assertNotNull(picked)
        assertTrue(picked.toString().contains("https://orig"))
    }

    @Test
    fun twitchAdFilterServesPrefetchedMasterExactlyOnce() {
        val url = "https://usher.ttvnw.net/api/v2/channel/hls/destiny.m3u8?sig=abc"
        val filter = TwitchAdFilter("destiny", prefetchedMasterUrl = url, prefetchedMasterText = "#EXTM3U\n#MOCK\n")
        assertEquals("#EXTM3U\n#MOCK\n", filter.cached(Uri.parse(url)))
        assertNull(filter.cached(Uri.parse(url)))
    }

    @Test
    fun chatAssetsParsesEightDigitCssRgbaHex() {
        // #11223380 -> alpha 0x80, rgb 0x112233 -> 0x80112233
        assertEquals(0x80112233L, ChatAssets.parseColor("#11223380"))
        assertEquals(0xFF112233L, ChatAssets.parseColor("#112233"))
    }

    @Test
    fun messageFormatterPrependsHttpsToHttpPrefixBareDomains() {
        val formatter = MessageFormatter({ EmoteSet() }, { false })
        val formatted = formatter.format("check httpbin.org/get now", null)
        val link = formatted.segments.filterIsInstance<Segment.Link>().single()
        assertEquals("https://httpbin.org/get", link.url)
    }

    @Test
    fun highlightRulesMatchesPunctuationWords() {
        val rules = HighlightRules(words = setOf("c++", "\$100"))
        fun line(text: String) = ChatLine.User(1, 1, ChatUser(nick = "bob"), text, listOf(Segment.Text(text)), false, false, false, null, emptySet(), "")
        assertTrue(rules.matches(line("learning c++ today")))
        assertTrue(rules.matches(line("costs \$100.")))
        assertFalse(rules.matches(line("nothing here")))
    }

    @Test
    fun chatFilterDistinguishesNsfwAndNsfl() {
        fun line(tag: LinkTag) = ChatLine.User(1, 1, ChatUser(nick = "bob"), "x", emptyList(), false, false, false, tag, emptySet(), "")
        val nsfwOnly = ChatFilter(hideNsfw = true, hideNsfl = false)
        assertTrue(nsfwOnly.hidesText(line(LinkTag.Nsfw)))
        assertFalse(nsfwOnly.hidesText(line(LinkTag.Nsfl)))

        val nsflOnly = ChatFilter(hideNsfw = false, hideNsfl = true)
        assertFalse(nsflOnly.hidesText(line(LinkTag.Nsfw)))
        assertTrue(nsflOnly.hidesText(line(LinkTag.Nsfl)))
    }

    @Test
    fun chatUserChecksPatreonAndSubscriptionTier() {
        val patreonEmote = Emote("BlueWave", "https://x", "image/png", 28, 28, 28, 0, twitch = false, patreon = true, creator = null, sprite = null)
        val tier2Emote = Emote("SubT2", "https://x", "image/png", 28, 28, 28, 2, twitch = false, patreon = false, creator = null, sprite = null)
        val regular = ChatUser(nick = "pleb")
        val patreon = ChatUser(nick = "donor", subscription = Subscription(tier = 2, source = "patreon"))
        assertFalse(regular.canUse(patreonEmote))
        assertFalse(regular.canUse(tier2Emote))
        assertTrue(patreon.canUse(patreonEmote))
        assertTrue(patreon.canUse(tier2Emote))
    }

    @Test
    fun hiddenPollUsesPollStopFinalTotals() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        try {
            val settings = SettingsRepository(app, scope)
            val chat = ChatRepository(app, scope, settings, ChatAssets(app))
            chat.receive("""POLLSTART {"question":"Hidden?","options":["A","B"],"totals":[0,0],"totalvotes":0,"hidden":true,"weighted":false,"nick":"Destiny","time":30000}""")
            assertTrue(chat.poll.value!!.hidden)
            chat.receive("""POLLSTOP {"totals":[12,38],"totalvotes":50}""")
            val ended = chat.poll.value!!
            assertTrue(ended.ended)
            assertEquals(listOf(12L, 38L), ended.totals)
            assertEquals(50L, ended.totalVotes)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun tagColorsAndNotesParseBackwardCompatibly() {
        val tags = setOf("alice=blue", "bob=red|good takes")
        val colors = tagColors(tags)
        val notes = tagNotes(tags)
        assertTrue("alice" in colors && "bob" in colors)
        assertNull(notes["alice"])
        assertEquals("good takes", notes["bob"])
    }

    @Test
    fun continueWatchingDeduplicatesCaseInsensitivelyAndBookmarksStore() {
        val cw = ContinueWatching(app)
        cw.clear()
        cw.record(Embed("kick-vod", "Destiny/11111111-2222-3333-4444-555555555555"), "First", 10_000, ended = false)
        cw.record(Embed("kick-vod", "destiny/11111111-2222-3333-4444-555555555555"), "Updated", 20_000, ended = false)
        assertEquals(1, cw.recent.value.size)
        assertEquals(20_000L, cw.recent.value.single().positionMs)

        val bm = VodBookmarks(app)
        bm.clear()
        bm.add(Embed("youtube", "abc123def45"), "Debate VOD", 125_000, "Key moment")
        assertEquals(1, bm.bookmarks.value.size)
        assertEquals("Key moment", bm.bookmarks.value.single().note)
        bm.remove(bm.bookmarks.value.single().id)
        assertTrue(bm.bookmarks.value.isEmpty())
    }

    @Test
    fun directImageUrlDetectionAndVodReplayTab() {
        assertTrue(isDirectImageUrl("https://i.imgur.com/abc123.png"))
        assertTrue(isDirectImageUrl("https://pbs.twimg.com/media/xyz?format=jpg"))
        assertFalse(isDirectImageUrl("https://www.youtube.com/watch?v=abc12345678"))

        val tabs = PlatformChats.tabs(StreamInfo(), Content.Offline, emptyMap(), vodStartMs = 1_700_000_000_000L).tabs
        assertTrue(tabs.any { it is ChatTab.VodReplay && it.vodStartMs == 1_700_000_000_000L })
    }
}
