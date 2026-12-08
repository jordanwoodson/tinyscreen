package io.github.jordanwoodson.tinyscreen

import io.github.jordanwoodson.tinyscreen.player.StreamKind
import io.github.jordanwoodson.tinyscreen.stream.resolvers.LinkersResolver
import io.github.jordanwoodson.tinyscreen.stream.resolvers.StreamOfflineException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkersResolverTest {
    @Test
    fun `a live channel plays the HLS playlist its bootstrap names`() {
        val stream = LinkersResolver.parseBootstrap(bootstrap(state = "live", playback = PLAYBACK), "ozma")
        assertEquals("https://media.linkers.ooo/live/a/b/master.m3u8", stream.url)
        assertEquals(StreamKind.Hls, stream.kind)
        assertTrue(stream.isLive)
        assertEquals("Ozma's stream", stream.title)
        assertEquals("Ozma · Linkers", stream.subtitle)
    }

    @Test
    fun `offline and missing channels have nothing to play`() {
        assertThrows(StreamOfflineException::class.java) {
            LinkersResolver.parseBootstrap(bootstrap(state = "offline", playback = "null"), "ozma")
        }
        assertThrows(StreamOfflineException::class.java) {
            LinkersResolver.parseBootstrap("""{"channel":null,"me":null}""", "ozma")
        }
    }

    @Test
    fun liveChannelsWithoutNativePlaybackCanUseTheWebPlayer() {
        for (playback in listOf("null", PLAYBACK.replace("https://", "http://"), PLAYBACK.replace("hls", "webrtc"), """{"url":"https://"}""")) {
            assertThrows(IllegalStateException::class.java) {
                LinkersResolver.parseBootstrap(bootstrap(state = "live", playback = playback), "ozma")
            }
        }
    }

    private fun bootstrap(state: String, playback: String) = """
        {"channel":{"id":"008a4f31","name":"Ozma","slug":"ozma","title":"Ozma's stream","description":"",
        "state":"$state","revision":"119","playback":$playback,"updatedAt":"2026-12-06T03:25:58.767Z",
        "viewerCount":1095},"me":null,"features":{"chat":true,"recordings":false}}
    """.trimIndent()

    private companion object {
        const val PLAYBACK = """{"url":"https://media.linkers.ooo/live/a/b/master.m3u8","protocol":"hls",
            "latencyMode":"standard","generationId":"b"}"""
    }
}
