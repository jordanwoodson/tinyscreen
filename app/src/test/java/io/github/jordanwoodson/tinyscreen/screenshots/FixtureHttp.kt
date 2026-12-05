package io.github.jordanwoodson.tinyscreen.screenshots

import android.os.Handler
import android.os.Looper
import io.github.jordanwoodson.tinyscreen.net.Http
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/** Replace the shared transport before the real activity, chat repository or image loader uses it. */
@Implements(value = Http::class, isInAndroidSdk = false)
class FixtureHttp {
    @Implementation
    fun getClient(): OkHttpClient = client

    companion object {
        private fun response(request: Request, code: Int, body: String) =
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(code).message("Fixture").body(body.toResponseBody()).build()

        private val responses = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val body = when (req.url.encodedPath) {
                "/emotes/emotes.json" -> """[{"prefix":"Wave","image":[{"url":"fixture:wave","width":16,"height":16}]}]"""
                "/emotes/emotes.css" -> ""
                "/flairs/flairs.json" -> """[{"name":"speaker","label":"Speaker"}]"""
                else -> null
            }
            response(req, if (body == null) 404 else 200, body.orEmpty())
        }.build()

        private val client = object : OkHttpClient() {
            override fun newCall(request: Request) = responses.newCall(request)
            override fun newBuilder() = responses.newBuilder()

            override fun newWebSocket(request: Request, listener: WebSocketListener): WebSocket {
                val socket = object : WebSocket {
                    override fun request() = request
                    override fun queueSize() = 0L
                    override fun send(text: String) = true
                    override fun send(bytes: ByteString) = true
                    override fun close(code: Int, reason: String?) = true
                    override fun cancel() {}
                }
                Handler(Looper.getMainLooper()).post {
                    listener.onOpen(socket, response(request, 101, ""))
                    val frames = when (request.url.host) {
                        "live.destiny.gg" -> frames("live.jsonl")
                        "chat.destiny.gg" -> frames("chat.txt")
                        else -> error("Unexpected socket: ${request.url.host}")
                    }
                    frames.forEach { listener.onMessage(socket, it) }
                }
                return socket
            }
        }

        private fun frames(name: String): List<String> =
            requireNotNull(FixtureHttp::class.java.getResource("/screenshots/$name"))
                .openStream().bufferedReader().use { it.readLines() }
    }
}
