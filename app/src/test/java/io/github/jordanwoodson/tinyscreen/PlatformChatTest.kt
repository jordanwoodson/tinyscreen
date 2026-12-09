package io.github.jordanwoodson.tinyscreen

import io.github.jordanwoodson.tinyscreen.chat.platform.ChatLookup
import io.github.jordanwoodson.tinyscreen.chat.platform.ChatLookupResult
import io.github.jordanwoodson.tinyscreen.chat.platform.ChatStripFit
import io.github.jordanwoodson.tinyscreen.chat.platform.ChatTab
import io.github.jordanwoodson.tinyscreen.chat.platform.ChatTabOptions
import io.github.jordanwoodson.tinyscreen.chat.platform.ChatUrls
import io.github.jordanwoodson.tinyscreen.chat.platform.ChatUrls.Navigation
import io.github.jordanwoodson.tinyscreen.chat.platform.PlatformChats
import io.github.jordanwoodson.tinyscreen.chat.platform.fitChatStrip
import io.github.jordanwoodson.tinyscreen.stream.EmbedMediaItem
import io.github.jordanwoodson.tinyscreen.stream.EmbedMetadata
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.stream.Hosting
import io.github.jordanwoodson.tinyscreen.stream.StreamEntry
import io.github.jordanwoodson.tinyscreen.stream.StreamInfo
import io.github.jordanwoodson.tinyscreen.stream.TopEmbed
import io.github.jordanwoodson.tinyscreen.ui.Content
import io.github.jordanwoodson.tinyscreen.stream.playableEntries
import io.github.jordanwoodson.tinyscreen.stream.liveEmbed
import io.github.jordanwoodson.tinyscreen.ui.BigscreenViewModel
import io.github.jordanwoodson.tinyscreen.settings.PlatformPreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformChatTest {
    private val kickChat = "https://kick.com/popout/destiny/chat"

    /** What live.destiny.gg sends while Destiny is offline: a stale YouTube entry and nulls. */
    private val offline = StreamInfo(
        mapOf(
            "twitch" to null,
            "youtube" to StreamEntry(live = false, statusText = "old title", platform = "youtube", type = "livestream"),
            "facebook" to null,
            "rumble" to null,
            "kick" to null,
        ),
    )

    private fun destinations(tabs: List<ChatTab>) = tabs.map { (it as? ChatTab.Platform)?.chatUrl ?: it.key }

    private fun platform(tabs: List<ChatTab>, i: Int) = tabs[i] as ChatTab.Platform

    @Test
    fun offlineShowsDggAndDestinysKickChat() {
        val result = PlatformChats.tabs(offline, Content.Offline, emptyMap())
        assertEquals(listOf("dgg", kickChat), destinations(result.tabs))
        assertEquals("Kick", platform(result.tabs, 1).label)
        assertEquals("https://kick.com/destiny", platform(result.tabs, 1).watchUrl)
        assertTrue(result.lookups.isEmpty())
    }

    @Test
    fun liveOnKickAndYoutubeAddsYoutubeChat() {
        // A live Kick entry's id is the IVS playback URL, not the channel
        val kick = StreamEntry(live = true, id = "https://abc.us-west-2.playback.live-video.net/api/video/v1/x.m3u8", platform = "kick")
        val youtube = StreamEntry(live = true, id = "wIKpoCsSA7E", platform = "youtube")
        val info = StreamInfo(mapOf("youtube" to youtube, "kick" to kick))
        val entries = info.playableEntries()
        val selected = BigscreenViewModel.selectLive(entries, null, PlatformPreference.Auto, emptySet())
        assertEquals(kick.id, selected.id)
        val identity = selected.liveEmbed()!!
        assertEquals(Embed("kick", "destiny"), identity)
        assertEquals(youtube, BigscreenViewModel.selectLive(entries, null, PlatformPreference.Auto, setOf(identity)))
        assertEquals(listOf(youtube), StreamInfo(mapOf("kick" to kick.copy(id = ""), "youtube" to youtube)).playableEntries())
        val content = Content.Live(selected, entries, identity)
        val tabs = PlatformChats.tabs(info, content, emptyMap()).tabs
        assertEquals(
            listOf("dgg", kickChat, "https://www.youtube.com/live_chat?is_popout=1&dark_theme=1&v=wIKpoCsSA7E"),
            destinations(tabs),
        )
        assertEquals("https://www.youtube.com/watch?v=wIKpoCsSA7E", platform(tabs, 2).watchUrl)
    }

    @Test
    fun liveYoutubeWithoutIdFallsBackToChatUrlOrNothing() {
        val noId = StreamInfo(mapOf("youtube" to StreamEntry(live = true, platform = "youtube")))
        assertEquals(listOf("dgg", kickChat), destinations(PlatformChats.tabs(noId, Content.Offline, emptyMap()).tabs))
        val withChatUrl = StreamInfo(mapOf("youtube" to StreamEntry(live = true, chatUrl = "https://www.youtube.com/live_chat?v=x", platform = "youtube")))
        assertEquals("https://www.youtube.com/live_chat?v=x", destinations(PlatformChats.tabs(withChatUrl, Content.Offline, emptyMap()).tabs)[2])
    }

    @Test
    fun liveTwitchUsesTheChannelOrDestiny() {
        val named = StreamInfo(mapOf("twitch" to StreamEntry(live = true, id = "destiny", platform = "twitch")))
        assertEquals("https://www.twitch.tv/popout/destiny/chat?darkpopout", destinations(PlatformChats.tabs(named, Content.Offline, emptyMap()).tabs)[2])
        val odd = StreamInfo(mapOf("twitch" to StreamEntry(live = true, id = "https://example.com/x", platform = "twitch")))
        assertEquals("https://www.twitch.tv/popout/destiny/chat?darkpopout", destinations(PlatformChats.tabs(odd, Content.Offline, emptyMap()).tabs)[2])
    }

    @Test
    fun liveRumbleNeedsTheNumericVideoId() {
        val info = StreamInfo(mapOf("rumble" to StreamEntry(live = true, id = "v6abcde", platform = "rumble")))
        val pending = PlatformChats.tabs(info, Content.Offline, emptyMap())
        assertEquals(listOf("dgg", kickChat), destinations(pending.tabs))
        assertEquals(setOf(ChatLookup("rumble", "v6abcde")), pending.lookups)

        val found = mapOf(ChatLookup("rumble", "v6abcde") to ChatLookupResult("https://rumble.com/chat/popup/359281535", "https://rumble.com/v60552h-x.html"))
        val done = PlatformChats.tabs(info, Content.Offline, found)
        assertEquals(listOf("dgg", kickChat, "https://rumble.com/chat/popup/359281535"), destinations(done.tabs))
        assertEquals("https://rumble.com/v60552h-x.html", platform(done.tabs, 2).watchUrl)
        assertTrue(done.lookups.isEmpty())

        val numeric = StreamInfo(mapOf("rumble" to StreamEntry(live = true, id = "359281535", platform = "rumble")))
        assertEquals("https://rumble.com/chat/popup/359281535", destinations(PlatformChats.tabs(numeric, Content.Offline, emptyMap()).tabs)[2])
    }

    @Test
    fun liveFacebookShowsTheVideoComments() {
        val info = StreamInfo(mapOf("facebook" to StreamEntry(live = true, id = "destiny/videos/1234567890123", platform = "facebook")))
        assertEquals("https://www.facebook.com/destiny/videos/1234567890123", destinations(PlatformChats.tabs(info, Content.Offline, emptyMap()).tabs)[2])
        val noId = StreamInfo(mapOf("facebook" to StreamEntry(live = true, platform = "facebook")))
        assertEquals(2, PlatformChats.tabs(noId, Content.Offline, emptyMap()).tabs.size)
    }

    @Test
    fun hostedKickStreamGetsALabelledTab() {
        val hosting = Hosting(id = "anythingelse", platform = "kick", displayName = "anythingelse", live = true)
        val tabs = PlatformChats.tabs(offline, Content.Host(hosting, Embed("kick", "anythingelse")), emptyMap()).tabs
        assertEquals(listOf("dgg", kickChat, "https://kick.com/popout/anythingelse/chat"), destinations(tabs))
        assertEquals("Kick · anythingelse", platform(tabs, 2).label)
    }

    @Test
    fun changingThemeKeepsTheSameChannelOrVideoTab() {
        val info = StreamInfo(mapOf("youtube" to StreamEntry(live = true, id = "CaseSensitive", platform = "youtube")))
        val content = Content.Embedded(Embed("twitch", "xQc"), null)
        val dark = PlatformChats.tabs(info, content, emptyMap(), dark = true)
        val light = PlatformChats.tabs(info, content, emptyMap(), dark = false)
        assertEquals(dark.tabs.map { it.key }, light.tabs.map { it.key })
        assertEquals("twitch:xqc", light.otherStream)
        assertEquals("youtube:CaseSensitive", platform(light.tabs, 2).key)
        assertTrue(platform(dark.tabs, 2).chatUrl != platform(light.tabs, 2).chatUrl)
        assertTrue(platform(dark.tabs, 3).chatUrl != platform(light.tabs, 3).chatUrl)
        val other = PlatformChats.tabs(info, Content.Embedded(Embed("twitch", "destiny"), null), emptyMap())
        assertTrue(other.otherStream != light.otherStream)
    }

    @Test
    fun embeddedTwitchChannelGetsPopoutChat() {
        val tabs = PlatformChats.tabs(offline, Content.Embedded(Embed("twitch", "xQc"), null), emptyMap()).tabs
        assertEquals("https://www.twitch.tv/popout/xqc/chat?darkpopout", platform(tabs, 2).chatUrl)
        assertEquals("Twitch · xQc", platform(tabs, 2).label)
        assertEquals("https://www.twitch.tv/xqc", platform(tabs, 2).watchUrl)
    }

    @Test
    fun embeddingDestinysOwnKickDoesNotDuplicateTheTab() {
        val tabs = PlatformChats.tabs(offline, Content.Embedded(Embed("kick", "Destiny"), null), emptyMap()).tabs
        assertEquals(listOf("dgg", kickChat), destinations(tabs))
    }

    @Test
    fun vodsAndUnsupportedEmbedsHaveNoChat() {
        listOf(Embed("kick-vod", "Destiny/489b8b26-8a97-400f-9845-13d8f6fa6d1b"), Embed("twitch-vod", "123"), Embed("vimeo", "1234"))
            .forEach { embed ->
                val result = PlatformChats.tabs(offline, Content.Embedded(embed, null), emptyMap())
                assertEquals(listOf("dgg", kickChat), destinations(result.tabs))
                assertTrue(result.lookups.isEmpty())
            }
    }

    @Test
    fun embeddedYoutubeIsLookedUpUnlessKnownLive() {
        val unknown = PlatformChats.tabs(offline, Content.Embedded(Embed("youtube", "fgASZeqF_cQ"), null), emptyMap())
        assertEquals(setOf(ChatLookup("youtube", "fgASZeqF_cQ")), unknown.lookups)
        assertEquals(2, unknown.tabs.size)

        val notLive = mapOf(ChatLookup("youtube", "fgASZeqF_cQ") to ChatLookupResult(null))
        assertEquals(2, PlatformChats.tabs(offline, Content.Embedded(Embed("youtube", "fgASZeqF_cQ"), null), notLive).tabs.size)

        val meta = TopEmbed("youtube", "fgASZeqF_cQ", mediaItem = EmbedMediaItem(metadata = EmbedMetadata(displayName = "Sky News", live = true)))
        val known = PlatformChats.tabs(offline, Content.Embedded(Embed("youtube", "fgASZeqF_cQ"), meta), emptyMap())
        assertTrue(known.lookups.isEmpty())
        assertEquals("YouTube · Sky News", platform(known.tabs, 2).label)
        assertEquals(ChatUrls.youtube("fgASZeqF_cQ"), platform(known.tabs, 2).chatUrl)
        assertEquals(platform(known.tabs, 2).key, known.otherStream)
        // Waiting on the lookup, there's no tab for the stream yet
        assertEquals(null, unknown.otherStream)
    }

    @Test
    fun destinysOwnStreamOnBigscreenIsNotAnOtherStream() {
        val content = Content.Embedded(Embed("kick", "destiny"), null)
        val tabs = PlatformChats.tabs(offline, content, emptyMap())
        assertEquals(listOf("dgg", kickChat), destinations(tabs.tabs))
        assertEquals(null, tabs.otherStream)
    }

    @Test
    fun embeddedRumbleUsesTheLookedUpChannel() {
        val content = Content.Embedded(Embed("rumble", "v5qi58n/?pub=4abcd"), null)
        assertEquals(setOf(ChatLookup("rumble", "v5qi58n")), PlatformChats.tabs(offline, content, emptyMap()).lookups)
        val found = mapOf(ChatLookup("rumble", "v5qi58n") to ChatLookupResult("https://rumble.com/chat/popup/1", null, "Newsmax"))
        assertEquals("Rumble · Newsmax", platform(PlatformChats.tabs(offline, content, found).tabs, 2).label)
    }

    @Test
    fun settingsHidePlatformsAndOtherStreams() {
        val hosting = Hosting(id = "anythingelse", platform = "kick", displayName = "anythingelse", live = true)
        val content = Content.Host(hosting, Embed("kick", "anythingelse"))
        assertEquals(listOf("dgg"), destinations(PlatformChats.tabs(offline, content, emptyMap(), ChatTabOptions(hidden = setOf("kick"))).tabs))
        assertEquals(listOf("dgg", kickChat), destinations(PlatformChats.tabs(offline, content, emptyMap(), ChatTabOptions(otherStreams = false)).tabs))
        val youtube = PlatformChats.tabs(offline, Content.Embedded(Embed("youtube", "abcdefghijk"), null), emptyMap(), ChatTabOptions(hidden = setOf("youtube")))
        assertTrue(youtube.lookups.isEmpty())
    }

    @Test
    fun buildsPopoutAndSignInUrls() {
        assertEquals("https://kick.com/popout/anythingelse/chat", ChatUrls.kick("AnythingElse"))
        assertEquals("https://www.twitch.tv/popout/xqc/chat?darkpopout", ChatUrls.twitch("xqc"))
        assertEquals("https://www.twitch.tv/popout/xqc/chat", ChatUrls.twitch("xqc", dark = false))
        assertEquals("https://www.youtube.com/live_chat?is_popout=1&dark_theme=1&v=fgASZeqF_cQ", ChatUrls.youtube("fgASZeqF_cQ"))
        assertEquals("https://www.youtube.com/live_chat?is_popout=1&dark_theme=0&v=fgASZeqF_cQ", ChatUrls.youtube("fgASZeqF_cQ", dark = false))
        assertEquals(
            "https://www.youtube.com/live_chat?is_popout=1&dark_theme=0&v=fgASZeqF_cQ",
            ChatUrls.withTheme("https://www.youtube.com/live_chat?is_popout=1&dark_theme=1&v=fgASZeqF_cQ", dark = false),
        )
        assertEquals("https://rumble.com/chat/popup/359281535", ChatUrls.rumble("359281535"))
        assertEquals("https://kick.com/login", ChatUrls.signIn("kick"))
        assertTrue(ChatUrls.signIn("youtube")!!.startsWith("https://accounts.google.com/"))
    }

    @Test
    fun linksInsideAChatOpenOutside() {
        val kick = ChatUrls.kick("destiny")
        assertEquals(Navigation.Stay, ChatUrls.navigation(kick, "https://kick.com/popout/destiny/chat?x=1"))
        assertEquals(Navigation.Stay, ChatUrls.navigation(kick, "https://kick.com/cdn-cgi/challenge-platform/h/b"))
        assertEquals(Navigation.Open("https://kick.com/xqc"), ChatUrls.navigation(kick, "https://kick.com/xqc"))
        assertEquals(Navigation.Open("https://example.com/a"), ChatUrls.navigation(kick, "https://example.com/a"))
        assertEquals(Navigation.SignIn("https://kick.com/login"), ChatUrls.navigation(kick, "https://kick.com/login"))
        assertEquals(Navigation.Ignore, ChatUrls.navigation(kick, "intent://kick.com#Intent;end"))

        val yt = ChatUrls.youtube("fgASZeqF_cQ")
        assertEquals(Navigation.Stay, ChatUrls.navigation(yt, "https://www.youtube.com/live_chat?continuation=abc"))
        assertEquals(
            Navigation.Open("https://example.com/a?b=c"),
            ChatUrls.navigation(yt, "https://www.youtube.com/redirect?event=live_chat&q=https%3A%2F%2Fexample.com%2Fa%3Fb%3Dc"),
        )
        assertEquals(Navigation.Ignore, ChatUrls.navigation(yt, "https://www.youtube.com/redirect?q=tel:123"))
        assertEquals(Navigation.Ignore, ChatUrls.navigation(yt, "https://www.youtube.com/redirect?q=intent%3A%2F%2Ffoo%23Intent%3Bend"))
        assertEquals(Navigation.Ignore, ChatUrls.navigation(yt, "https://www.youtube.com/redirect?q=javascript%3Aalert(1)"))
        val signIn = "https://accounts.google.com/ServiceLogin?service=youtube&continue=x"
        assertEquals(Navigation.SignIn(signIn), ChatUrls.navigation(yt, signIn))
        assertEquals(Navigation.Open("https://www.youtube.com/watch?v=abc"), ChatUrls.navigation(yt, "https://www.youtube.com/watch?v=abc"))

        val twitch = ChatUrls.twitch("xqc")
        assertEquals(Navigation.Stay, ChatUrls.navigation(twitch, "https://m.twitch.tv/popout/xqc/chat"))
        assertEquals(Navigation.SignIn("https://www.twitch.tv/login?popup=true"), ChatUrls.navigation(twitch, "https://www.twitch.tv/login?popup=true"))
    }

    @Test
    fun selectLiveHonoursSessionPlatformIncludingFacebook() {
        val kick = StreamEntry(live = true, id = "https://abc.live-video.net/x.m3u8", platform = "kick")
        val facebook = StreamEntry(live = true, id = "destiny/videos/1234567890123", platform = "facebook")
        val entries = listOf(kick, facebook)
        assertEquals(facebook, BigscreenViewModel.selectLive(entries, "facebook", PlatformPreference.Auto, emptySet()))
        assertEquals(facebook, BigscreenViewModel.selectLive(entries, "facebook", PlatformPreference.Kick, emptySet()))
        // Automatic failover still moves off the session platform if it fails
        assertEquals(kick, BigscreenViewModel.selectLive(entries, "facebook", PlatformPreference.Auto, setOf(facebook.liveEmbed()!!)))
    }

    @Test
    fun chatStripKeepsEveryTabInSight() {
        fun fit(width: Float, full: Float, compact: Float, canInline: Boolean = true) =
            fitChatStrip(width, full, compact, gaps = 8f, fixedActions = 80f, dggActions = 80f, canInline = canInline)
        // A phone: DGG, Kick and "YouTube · Studio" with their labels beside Whispers and Users
        assertEquals(ChatStripFit(inlineActions = true, compactTabs = false), fit(width = 443f, full = 260f, compact = 160f))
        // The cover screen: the tabs that aren't open shrink to their icons, the actions stay
        assertEquals(ChatStripFit(inlineActions = true, compactTabs = true), fit(width = 400f, full = 260f, compact = 160f))
        // Chat beside the video unfolded (310dp): even icons don't fit beside Whispers and Users, so
        // those move into the ⋮ menu rather than a tab sliding under them
        assertEquals(ChatStripFit(inlineActions = false, compactTabs = true), fit(width = 310f, full = 260f, compact = 160f))
        // With the actions in the menu, labels come back when they fit
        assertEquals(ChatStripFit(inlineActions = false, compactTabs = false), fit(width = 310f, full = 200f, compact = 200f))
        // Under 300dp the actions are always in the menu
        assertEquals(ChatStripFit(inlineActions = false, compactTabs = false), fit(width = 290f, full = 100f, compact = 100f, canInline = false))
    }
}
