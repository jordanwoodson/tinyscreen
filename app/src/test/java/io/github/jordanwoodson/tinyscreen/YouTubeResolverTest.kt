package io.github.jordanwoodson.tinyscreen

import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.stream.resolvers.YouTubeResolver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class YouTubeResolverTest {
    private val video = Embed("youtube", "sampleVideo")

    @Test
    fun playbackReturnsTheVideoTitleFromThePlayerResponse() = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val body = if (chain.request().url.encodedPath.endsWith("/visitor_id")) {
                """{"responseContext":{"visitorData":"visitor"}}"""
            } else {
                """{"playabilityStatus":{"status":"OK"},"videoDetails":{"title":"The video title"},
                    "streamingData":{"hlsManifestUrl":"https://example.org/playlist.m3u8"}}"""
            }
            reply(chain, body)
        }.build()
        assertEquals("The video title", YouTubeResolver(client).resolve(video).title)
    }

    @Test
    fun cancellingEitherLookupCancelsTheCallAndStopsFurtherClients() = runBlocking {
        for (stage in listOf("visitor_id", "player")) {
            val pending = CompletableDeferred<Call>()
            val release = CountDownLatch(1)
            val requests = CopyOnWriteArrayList<String>()
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                val endpoint = chain.request().url.pathSegments.last()
                requests.add(endpoint)
                if (endpoint == stage) {
                    pending.complete(chain.call())
                    check(release.await(10, TimeUnit.SECONDS))
                }
                reply(chain, "{}")
            }.build()
            val lookup = launch { YouTubeResolver(client).resolve(video) }
            try {
                val call = withTimeout(5_000) { pending.await() }
                withTimeout(5_000) { lookup.cancelAndJoin() }
                assertTrue(call.isCanceled())
                assertEquals(if (stage == "player") listOf("visitor_id", "player") else listOf("visitor_id"), requests)
            } finally {
                release.countDown()
                lookup.cancel()
            }
        }
    }

    private fun reply(chain: Interceptor.Chain, body: String): Response = Response.Builder()
        .request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
        .body(body.toResponseBody()).build()
}
