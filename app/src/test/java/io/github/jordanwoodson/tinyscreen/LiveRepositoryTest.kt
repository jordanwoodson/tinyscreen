package io.github.jordanwoodson.tinyscreen

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import io.github.jordanwoodson.tinyscreen.stream.LiveRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Request
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class LiveRepositoryTest {
    @Test
    fun coldStartAndSocketFramesAreAppliedInOrderDespiteMalformedMessages() = runBlocking {
        val app: Application = ApplicationProvider.getApplicationContext()
        val prefs = app.getSharedPreferences("live_cache", Context.MODE_PRIVATE)
        val vods = """[
            {"title":"Streaming","streamStartTime":"now","streamEndTime":"now","embedUrl":"#youtube/live"},
            {"title":"Missing link"},
            {"title":"Invalid link","embedUrl":"#invalid/id"},
            {"title":"Latest replay","embedUrl":"/bigscreen#youtube/replay"},
            {"title":"Older replay","embedUrl":"#youtube/older"}
        ]"""
        prefs.edit().putString("cacheVersion", "5").putString(LiveRepository.T_VODS, vods)
            .putString(LiveRepository.T_EMBEDS, """[{"id":"cached","platform":"youtube"}]""").commit()

        val caller = Thread.currentThread()
        val readingCache = CompletableDeferred<Thread>()
        val releaseCache = CountDownLatch(1)
        val context = object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this

            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
                readingCache.complete(Thread.currentThread())
                check(releaseCache.await(5, TimeUnit.SECONDS))
                return prefs
            }
        }
        val socket = FeedSocket()
        val live = LiveRepository(context, this, socket)
        try {
            assertNotSame(caller, withTimeout(5_000) { readingCache.await() })
            live.start()
            socket.receive("""{"type":[]}""")
            socket.receive("""{"type":{}}""")
            val old = (1..1000).joinToString(",") { """{"id":"old$it","platform":"youtube"}""" }
            socket.receive("""{"type":"dggApi:embeds","data":[$old]}""")
            val newest = """[{"id":"newest","platform":"youtube"}]"""
            socket.receive("""{"type":"dggApi:embeds","data":$newest}""")
            socket.receive("""{"type":"dggApi:embeds","data":[{}]}""")
            socket.receive("""{"type":"me"}""")
            releaseCache.countDown()
            assertTrue(withTimeout(5_000) { socket.reply.await() }.contains("watching"))
            assertEquals("newest", live.embeds.value.single().id)
            assertEquals(newest, prefs.getString(LiveRepository.T_EMBEDS, null))
            assertEquals("Latest replay", live.latestVod.value?.title)
            assertEquals(5, live.vods.value.size)
        } finally {
            releaseCache.countDown()
            live.stop()
        }
    }

    private class FeedSocket : WebSocket.Factory, WebSocket {
        private lateinit var listener: WebSocketListener
        val reply = CompletableDeferred<String>()

        override fun newWebSocket(request: Request, listener: WebSocketListener): WebSocket {
            this.listener = listener
            return this
        }

        fun receive(text: String) = listener.onMessage(this, text)
        override fun send(text: String) = reply.complete(text)
        override fun close(code: Int, reason: String?) = true
        override fun request(): Request = error("unused")
        override fun queueSize() = 0L
        override fun send(bytes: ByteString) = error("unused")
        override fun cancel() = Unit
    }
}
