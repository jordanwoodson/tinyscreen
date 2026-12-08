package io.github.jordanwoodson.tinyscreen

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.jordanwoodson.tinyscreen.chat.BroadcastHistory
import io.github.jordanwoodson.tinyscreen.net.Http
import io.github.jordanwoodson.tinyscreen.stream.StreamEntry
import io.github.jordanwoodson.tinyscreen.stream.StreamInfo
import io.github.jordanwoodson.tinyscreen.stream.decodeStreamResponse
import io.github.jordanwoodson.tinyscreen.widget.TinyscreenWidget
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
class LiveStatusTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun stream(start: String, id: String) = StreamEntry(live = true, startedAt = start, id = id)

    @Test fun foregroundObservationsSuppressRepeatsAndIdentifyTheNextBroadcastBetweenPolls() {
        val prefs = context.getSharedPreferences("history", 0)
        val youtube = stream("2026-12-07T01:00:00Z", "one")
        val kick = stream("2026-12-07T01:02:00Z", "https://example.org/one")
        val simulcast = StreamInfo(mapOf("youtube" to youtube, "kick" to kick))
        assertTrue(BroadcastHistory(prefs).observe(simulcast))
        val restarted = BroadcastHistory(prefs)
        assertFalse(restarted.observe(StreamInfo(mapOf("kick" to kick.copy(
            startedAt = "2026-12-07T01:02:00+0000", id = "https://example.org/two", viewers = 100,
        )))))
        assertTrue(restarted.observe(StreamInfo(mapOf("kick" to kick.copy(startedAt = "2026-12-08T02:00:00Z")))))
        val nextDay = StreamInfo(mapOf("youtube" to youtube.copy(startedAt = "2026-12-09T01:00:00Z")))
        assertTrue(restarted.observe(simulcast))
        assertTrue(restarted.observe(nextDay))
        assertFalse(restarted.observe(StreamInfo()))
        assertTrue(restarted.observe(simulcast))
    }

    @Test fun missingStartUsesVideoIdAndMissingMetadataDoesNotCreateAnAlert() {
        val store = BroadcastHistory(context.getSharedPreferences("history", 0))
        fun info(video: String?) = StreamInfo(mapOf("youtube" to StreamEntry(live = true, id = video)))
        assertTrue(store.observe(info("one")))
        assertFalse(store.observe(info(null)))
        assertFalse(store.observe(info("one")))
        assertTrue(store.observe(info("two")))
    }

    @Test fun publicResponseMustIncludeStreamDataAndCachedStatusExpires() {
        val body = """{"success":true,"data":{"streams":{"youtube":{"live":true,"id":"one"}}}}"""
        val info = requireNotNull(decodeStreamResponse(body))
        assertEquals("one", info.live.single().id)
        assertNull(decodeStreamResponse("""{"success":false,"data":null}"""))
        assertNull(decodeStreamResponse("""{"data":{}}"""))
        assertNull(decodeStreamResponse("""{"success":false,"data":{"streams":{}}}"""))
        assertTrue(requireNotNull(decodeStreamResponse("""{"data":{"streams":{}}}""")).live.isEmpty())

        val now = 10_000L
        assertNull(TinyscreenWidget.cachedInfo(context, now))
        context.getSharedPreferences("widget_status", 0).edit()
            .putLong("observed_at", now).putString("stream_info", Http.json.encodeToString(StreamInfo.serializer(), info)).apply()
        assertEquals(info, TinyscreenWidget.cachedInfo(context, now))
        assertNull(TinyscreenWidget.cachedInfo(context, now + TinyscreenWidget.MAX_AGE_MS))
    }
}
