package io.github.jordanwoodson.tinyscreen.stream

import android.content.Context
import android.util.Log
import io.github.jordanwoodson.tinyscreen.net.Http
import io.github.jordanwoodson.tinyscreen.stream.resolvers.KickVodResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Client for `wss://live.destiny.gg`, the socket that feeds bigscreen: Destiny's streams,
 * hosting, the top-embeds list, banned embeds, past streams and uploads. The last value of each
 * message type is cached so the UI has data before the socket connects.
 */
class LiveRepository(
    context: Context,
    private val scope: CoroutineScope,
    private val sockets: WebSocket.Factory = Http.client,
    private val onStreamInfo: (StreamInfo) -> Unit = {},
) {
    private val appContext = context.applicationContext
    private val prefs by lazy { appContext.getSharedPreferences("live_cache", Context.MODE_PRIVATE) }
    private val json = Http.json

    private val _streamInfo = MutableStateFlow(StreamInfo())
    val streamInfo: StateFlow<StreamInfo> = _streamInfo.asStateFlow()

    private val _hosting = MutableStateFlow<Hosting?>(null)
    val hosting: StateFlow<Hosting?> = _hosting.asStateFlow()

    private val _embeds = MutableStateFlow<List<TopEmbed>>(emptyList())
    val embeds: StateFlow<List<TopEmbed>> = _embeds.asStateFlow()

    private val _banned = MutableStateFlow<List<BannedEmbed>>(emptyList())
    val banned: StateFlow<List<BannedEmbed>> = _banned.asStateFlow()

    private val _latestVod = MutableStateFlow<LatestVod?>(null)
    val latestVod: StateFlow<LatestVod?> = _latestVod.asStateFlow()

    private val _vods = MutableStateFlow<List<LatestVod>>(emptyList())

    /** Destiny's past streams, newest first. */
    val vods: StateFlow<List<LatestVod>> = _vods.asStateFlow()

    private val _videos = MutableStateFlow<List<LatestVod>>(emptyList())

    /** Destiny's latest uploads, newest first. */
    val videos: StateFlow<List<LatestVod>> = _videos.asStateFlow()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private var socket: WebSocket? = null
    private var messageJob: Job? = null
    private var reconnectJob: Job? = null
    private var attempts = 0
    private var canReportWatching = false
    private var watching: Embed? = null
    private var started = false

    private val cacheLoaded = scope.launch(Dispatchers.IO) {
        val snapshot = prefs.all
        if (snapshot["cacheVersion"] == CACHE_VERSION) {
            listOf(T_STREAM_INFO, T_HOSTING, T_EMBEDS, T_BANNED, T_VODS, T_VIDEOS).forEach { type ->
                val raw = snapshot[type] as? String ?: return@forEach
                runCatching { decode(type, json.parseToJsonElement(raw))?.let(::commit) }
            }
        } else {
            prefs.edit().clear().putString("cacheVersion", CACHE_VERSION).apply()
        }
    }

    fun start() {
        if (started) return
        started = true
        connect()
    }

    fun stop() {
        started = false
        reconnectJob?.cancel()
        reconnectJob = null
        messageJob?.cancel()
        messageJob = null
        socket?.close(1000, null)
        socket = null
        _connected.value = false
        canReportWatching = false
    }

    /** Called with the bigscreen's current content; the server tallies these into the embeds list. */
    fun reportWatching(embed: Embed?) {
        watching = embed
        sendWatching()
    }

    private fun sendWatching() {
        if (!canReportWatching) return
        val e = watching
        val payload = buildJsonObject {
            put("type", "watching")
            if (e == null) {
                put("data", JsonNull)
            } else {
                put("data", buildJsonObject { put("platform", e.platform); put("id", e.id) })
            }
        }
        socket?.send(payload.toString())
    }

    private fun connect() {
        val request = Request.Builder()
            .url(URL)
            .header("Origin", "https://www.destiny.gg")
            .header("User-Agent", Http.MOBILE_UA)
            .build()
        val messages = Channel<String>(Channel.BUFFERED)
        val connection = sockets.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                scope.launch {
                    if (socket !== webSocket) return@launch
                    attempts = 0
                    _connected.value = true
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                messages.trySendBlocking(text)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                messages.close()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.w(TAG, "live socket failed: ${t.message}")
                messages.close()
            }
        })
        socket = connection
        messageJob = scope.launch {
            cacheLoaded.join()
            for (text in messages) handle(connection, text)
            onDisconnect(connection)
        }.also { job -> job.invokeOnCompletion { messages.cancel() } }
    }

    private fun onDisconnect(webSocket: WebSocket) {
        if (socket !== webSocket) return
        _connected.value = false
        canReportWatching = false
        socket = null
        if (!started) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            attempts++
            delay((1_000L shl attempts.coerceAtMost(5)).coerceAtMost(30_000) + Random.nextLong(0, 2_000))
            if (started) connect()
        }
    }

    private suspend fun handle(webSocket: WebSocket, text: String) {
        val parsed = withContext(Dispatchers.Default) {
            runCatching {
                val message = json.parseToJsonElement(text) as? JsonObject ?: return@runCatching null
                val type = (message["type"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return@runCatching null
                if (type == "me") return@runCatching ParsedLive.Me
                val data = message["data"] ?: return@runCatching null
                decode(type, data)?.let { ParsedLive.Data(type, data.toString(), it) }
            }.getOrNull()
        } ?: return
        if (socket !== webSocket) return
        when (parsed) {
            ParsedLive.Me -> {
                canReportWatching = true
                sendWatching()
            }
            is ParsedLive.Data -> {
                commit(parsed.value)
                prefs.edit().putString(parsed.type, parsed.rawData).apply()
                if (parsed.value is StreamInfo) onStreamInfo(parsed.value)
            }
        }
    }

    private sealed interface ParsedLive {
        data object Me : ParsedLive
        class Data(val type: String, val rawData: String, val value: Any) : ParsedLive
    }

    private fun decode(type: String, data: JsonElement): Any? = runCatching {
        when (type) {
            T_STREAM_INFO -> json.decodeFromJsonElement(StreamInfo.serializer(), data)
            T_HOSTING -> HostUpdate((data as? JsonObject)?.let { json.decodeFromJsonElement(Hosting.serializer(), it) })
            T_EMBEDS -> EmbedsUpdate(json.decodeFromJsonElement(ListSerializer(TopEmbed.serializer()), data).sortedByDescending { it.count })
            T_BANNED -> BannedUpdate(json.decodeFromJsonElement(ListSerializer(BannedEmbed.serializer()), data))
            T_VODS -> VodsUpdate(json.decodeFromJsonElement(ListSerializer(LatestVod.serializer()), data).map { it.withCurrentKickId() })
            T_VIDEOS -> VideosUpdate(json.decodeFromJsonElement(ListSerializer(LatestVod.serializer()), data))
            else -> null
        }
    }.getOrElse {
        Log.w(TAG, "bad $type payload", it)
        null
    }

    private class HostUpdate(val value: Hosting?)
    private class EmbedsUpdate(val value: List<TopEmbed>)
    private class BannedUpdate(val value: List<BannedEmbed>)
    private class VodsUpdate(val value: List<LatestVod>)
    private class VideosUpdate(val value: List<LatestVod>)

    private fun commit(value: Any) {
        when (value) {
            is StreamInfo -> _streamInfo.value = value
            is HostUpdate -> _hosting.value = value.value
            is EmbedsUpdate -> _embeds.value = value.value
            is BannedUpdate -> _banned.value = value.value
            is VodsUpdate -> {
                _vods.value = value.value
                KickVodResolver.learnFromFeed(value.value)
                _latestVod.value = value.value.firstOrNull { !it.inProgress && it.embedUrl?.let(LinkParser::parse) != null }
            }
            is VideosUpdate -> _videos.value = value.value
        }
    }

    fun bannedReason(platform: String, id: String): String? {
        val base = Embed.basePlatform(platform)
        val hit = _banned.value.firstOrNull { b ->
            (b.platform == platform || b.platform == base) &&
                if (base == "youtube") b.name == id else b.name.equals(id, ignoreCase = true)
        }
        return hit?.let { it.reason ?: "" }
    }

    companion object {
        private const val TAG = "LiveRepository"
        private const val URL = "wss://live.destiny.gg"
        private const val CACHE_VERSION = "5"
        const val T_STREAM_INFO = "dggApi:streamInfo"
        const val T_HOSTING = "dggApi:hosting"
        const val T_EMBEDS = "dggApi:embeds"
        const val T_BANNED = "dggApi:bannedEmbeds"
        const val T_VODS = "dggApi:youtubeVods"
        const val T_VIDEOS = "dggApi:videos"
    }
}

private val statusClient by lazy { Http.publicClient.newBuilder().callTimeout(5, TimeUnit.SECONDS).build() }

internal suspend fun fetchStreamInfo(): StreamInfo? {
    val body = Http.getString("https://www.destiny.gg/api/info/stream", okClient = statusClient)
    return decodeStreamResponse(body)
}

internal fun decodeStreamResponse(body: String): StreamInfo? {
    val envelope = Http.json.parseToJsonElement(body) as? JsonObject ?: return null
    if ((envelope["success"] as? JsonPrimitive)?.booleanOrNull == false) return null
    val data = envelope["data"] as? JsonObject ?: return null
    if (data["streams"] !is JsonObject) return null
    return Http.json.decodeFromJsonElement(StreamInfo.serializer(), data)
}
