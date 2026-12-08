package io.github.jordanwoodson.tinyscreen

import io.github.jordanwoodson.tinyscreen.chat.ChatFilter
import io.github.jordanwoodson.tinyscreen.chat.ChatUser
import io.github.jordanwoodson.tinyscreen.chat.EmoteSet
import io.github.jordanwoodson.tinyscreen.chat.LoggedLine
import io.github.jordanwoodson.tinyscreen.chat.MessageFormatter
import io.github.jordanwoodson.tinyscreen.chat.ReplaySlice
import io.github.jordanwoodson.tinyscreen.chat.replayLineContext
import io.github.jordanwoodson.tinyscreen.chat.replayPositionMs
import io.github.jordanwoodson.tinyscreen.player.PlaybackCheckpoint
import io.github.jordanwoodson.tinyscreen.player.ResolvedStream
import io.github.jordanwoodson.tinyscreen.player.StreamKind
import io.github.jordanwoodson.tinyscreen.settings.AppSettings
import io.github.jordanwoodson.tinyscreen.settings.ChatDensity
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.ui.Playback
import io.github.jordanwoodson.tinyscreen.web.WebMediaState
import io.github.jordanwoodson.tinyscreen.chat.VodChatLogApi
import io.github.jordanwoodson.tinyscreen.chat.VodChatWindows
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertSame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant

/**
 * VOD chat replay reads archived DGG chat from RustleSearch. Fixtures are real answers for 2026-12-05 22:06Z and the two
 * pages before it (December 2026), each trimmed to 8 of its 100 messages, its oldest one kept.
 */
class VodChatReplayTest {
    private fun fixture(name: String) = requireNotNull(javaClass.getResource("/rustlesearch/$name")) { name }.readText()

    private fun ms(iso: String) = Instant.parse(iso).toEpochMilli()

    private val pages = mapOf(
        ms("2026-12-05T22:06:00Z") to "page1.json",
        ms("2026-12-05T22:04:32.918Z") + 1 to "page2.json",
        ms("2026-12-05T22:03:22.345Z") + 1 to "page3.json",
    )

    /** Answers like the API: the page for the `search_after` asked for, nothing older than the fixtures. */
    private fun fakeApi(asked: MutableList<String>): suspend (String) -> String = { url ->
        asked += url
        val after = url.substringAfter("search_after=").toLong()
        pages[after]?.let(::fixture) ?: """{"type":"Success","error":null,"data":{"count":0,"countLimit":false,"messages":[]}}"""
    }

    @Test
    fun `the request asks for whole UTC days and pages back from the window's end`() {
        assertEquals(
            "https://api-v2.rustlesearch.dev/anon/search?channel=Destinygg&start_date=2026-12-05&end_date=2026-12-05" +
                "&search_after=1796508360000",
            VodChatLogApi.searchUrl(ms("2026-12-05T22:03:00Z"), ms("2026-12-05T22:06:00Z"), ms("2026-12-05T22:06:00Z")),
        )
        // A window across midnight spans both days; one ending exactly at midnight stays on its own day.
        val across = VodChatLogApi.searchUrl(ms("2026-12-05T23:59:00Z"), ms("2026-12-06T00:02:00Z"), 1)
        assertTrue(across, "start_date=2026-12-05&end_date=2026-12-06" in across)
        val toMidnight = VodChatLogApi.searchUrl(ms("2026-12-05T23:57:00Z"), ms("2026-12-06T00:00:00Z"), 1)
        assertTrue(toMidnight, "start_date=2026-12-05&end_date=2026-12-05" in toMidnight)
    }

    @Test
    fun `a page is read newest first and a failed search is an error, not an empty page`() {
        val page = VodChatLogApi.parsePage(fixture("page1.json"))
        assertEquals(8, page.size)
        assertEquals(LoggedLine("kaldwinn", "pepeW", ms("2026-12-05T22:05:58.929Z")), page.first())
        assertEquals(ms("2026-12-05T22:04:32.918Z"), page.last().timestamp)

        assertThrows(IOException::class.java) {
            VodChatLogApi.parsePage("""{"type":"BadSchema","error":"\"Start Date\" must be in iso format","data":null}""")
        }
        assertThrows(Exception::class.java) { VodChatLogApi.parsePage("<html>Bad gateway</html>") }
        assertThrows(IOException::class.java) { VodChatLogApi.parsePage("""{"type":"Success","data":{}}""") }
    }

    @Test
    fun `a window pages back until it reaches its start and returns only its own messages, oldest first`() = runBlocking {
        val asked = mutableListOf<String>()
        val start = ms("2026-12-05T22:03:00Z")
        val end = ms("2026-12-05T22:06:00Z")
        val lines = VodChatLogApi.window(start, end, fakeApi(asked))

        // Page 2 reaches 22:03:22, page 3 goes past 22:03:00, so it stops there.
        assertEquals(3, asked.size)
        assertTrue(lines.all { it.timestamp in start until end })
        assertEquals(lines.sortedBy { it.timestamp }, lines)
        // The message each page repeats from the one before (asked from just after it) appears once.
        assertEquals(1, lines.count { it.nick == "diluted" })
        assertEquals(1, lines.count { it.nick == "kujhits" })
        assertEquals(LoggedLine("chicken", "wcat", ms("2026-12-05T22:03:20.160Z")), lines.first())
        assertEquals("kaldwinn", lines.last().nick)
        assertEquals(18, lines.size)
    }

    @Test
    fun `a window stops when the archive runs out and fails when a page fails`() = runBlocking {
        val asked = mutableListOf<String>()
        // Asked for a window reaching back before the fixtures: after page 3 the API has nothing older.
        val lines = VodChatLogApi.window(ms("2026-12-05T21:58:00Z"), ms("2026-12-05T22:06:00Z"), fakeApi(asked))
        assertEquals(4, asked.size)
        assertEquals(24 - 2, lines.size)

        assertThrows(IOException::class.java) {
            runBlocking { VodChatLogApi.window(0, 1_000) { throw IOException("HTTP 503") } }
        }
        Unit
    }

    @Test
    fun `slices follow the playback moment and show what was said up to it`() = runBlocking {
        val at = ms("2026-12-05T22:04:00Z")
        val slice = VodChatWindows.slice(at)
        assertEquals(ms("2026-12-05T22:03:00Z") - VodChatWindows.LEAD_MS, VodChatWindows.startOf(slice))
        assertEquals(ms("2026-12-05T22:06:00Z"), VodChatWindows.endOf(slice))
        assertEquals(slice, VodChatWindows.slice(ms("2026-12-05T22:05:59.999Z")))
        assertEquals(slice + 1, VodChatWindows.slice(ms("2026-12-05T22:06:00Z")))
        // An hour on is another slice entirely.
        assertEquals(slice + 20, VodChatWindows.slice(at + 3_600_000))

        val page = VodChatLogApi.parsePage(fixture("page2.json"))
        val previous = VodChatLogApi.parsePage(fixture("page3.json"))
        val emotes = EmoteSet()
        val formatter = MessageFormatter({ emotes }, { false })
        val windows = listOf(previous, page).map { ReplaySlice.Loaded(it).rows(emotes, formatter) }
        val rows = VodChatWindows.timeline(windows, ChatFilter())
        val end = VodChatWindows.endIndex(rows, ms("2026-12-05T22:04:30Z"))
        val shown = rows.take(end)
        assertTrue(shown.all { it.timestamp <= ms("2026-12-05T22:04:30Z") })
        assertEquals(shown.sortedBy { it.timestamp }, shown)
        assertEquals(shown.size, shown.distinctBy { LoggedLine(it.user.nick, it.raw, it.timestamp) }.size)
        assertEquals("peacemellow", shown.first().user.nick)
        assertEquals(0, VodChatWindows.endIndex(rows, ms("2026-12-05T22:00:00Z")))
    }

    @Test
    fun `replay filters before limiting rows and keeps messages at the same instant distinct`() = runBlocking {
        val emotes = EmoteSet()
        val formatter = MessageFormatter({ emotes }, { false })
        val window = ReplaySlice.Loaded(listOf(
            LoggedLine("A", "first", 10), LoggedLine("B", "second", 10),
            LoggedLine("Me", "NSFW", 20), LoggedLine("B", "NSFL", 30), LoggedLine("B", "NSFW", 30),
            LoggedLine("B", "mentions Muted", 40),
        ) + List(VodChatWindows.SHOWN) { LoggedLine("Muted", "hidden $it", 50L + it) })
        val formatted = window.rows(emotes, formatter)
        assertSame(formatted, window.rows(emotes, formatter))
        val settings = AppSettings(ignoredUsers = setOf("MUTED"), hideIgnoredMentions = true, hideNsfw = true, hideNsfl = true)
        val rows = VodChatWindows.timeline(listOf(formatted, formatted), ChatFilter.from(settings, ChatUser(nick = "Me")))
        assertEquals(listOf("first", "second", "NSFW"), rows.map { it.raw })
        assertEquals(rows.size, rows.distinctBy { it.key }.size)
        assertEquals(3, VodChatWindows.endIndex(rows, 500))
        assertEquals(2, VodChatWindows.endIndex(rows, 10))
        assertEquals(0, VodChatWindows.endIndex(rows, 9))
    }

    @Test
    fun `replay rows use the active layout density and link settings`() {
        for (density in ChatDensity.entries) {
            for (enabled in listOf(true, false)) {
                val settings = AppSettings(blurTaggedLinks = enabled, inlineLinkPreviews = !enabled)
                val ctx = replayLineContext(settings, density, null, emptyMap(), java.text.SimpleDateFormat("HH:mm", java.util.Locale.US), emptyMap())
                assertEquals(density, ctx.density)
                assertEquals(enabled, ctx.blurTaggedLinks)
                assertEquals(!enabled, ctx.inlineLinkPreviews)
            }
        }
    }

    @Test
    fun `replay follows the active transport through a web fallback and a seek`() {
        val embed = Embed("youtube", "video")
        val native = Playback.Native(embed, ResolvedStream("url", StreamKind.Hls, isLive = false))
        val web = Playback.Web(embed, "url", generation = 2, restore = PlaybackCheckpoint(22_000, true))
        val state = WebMediaState(2, 33_000, true, false, null)
        assertEquals(15_000L, native.replayPositionMs(15_000, state))
        assertEquals(33_000L, web.replayPositionMs(0, state))
        assertEquals(1_000L, web.replayPositionMs(0, state.copy(positionMs = 1_000)))
        assertEquals(22_000L, web.replayPositionMs(0, state.copy(generation = 1)))
    }
}
