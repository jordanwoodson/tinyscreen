package io.github.jordanwoodson.tinyscreen.stream.resolvers

import io.github.jordanwoodson.tinyscreen.net.Http
import io.github.jordanwoodson.tinyscreen.net.HttpException
import io.github.jordanwoodson.tinyscreen.player.ResolvedStream
import io.github.jordanwoodson.tinyscreen.player.StreamKind
import io.github.jordanwoodson.tinyscreen.stream.Embed
import kotlinx.serialization.json.JsonNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.UUID

/**
 * `#linkers/channel` — linkers.ooo, the streaming site Destiny hosts from. Its embed player asks
 * `/streaming/api/v1/bootstrap` for the channel and plays the plain HLS playlist it names; so does
 * this. The playlist's address changes each time the streamer reconnects, which [ResolvedStream.refresh]
 * picks up.
 */
class LinkersResolver : StreamResolver {
    override val platforms = setOf("linkers")

    /** The embed sends a viewer id so the site counts each viewer once; one per app run does the same. */
    private val viewer = UUID.randomUUID().toString()

    override suspend fun resolve(embed: Embed): ResolvedStream {
        require(Embed.isValidId("linkers", embed.id)) { "Invalid Linkers channel" }
        val url = HttpUrl.Builder()
            .scheme("https")
            .host("linkers.ooo")
            .addPathSegments("streaming/api/v1/bootstrap")
            .addQueryParameter("viewer", viewer)
            .addQueryParameter("channel", embed.id)
            .build()
        val body = try {
            Http.getString(url, KickResolver.ACCEPT_JSON, okClient = Http.publicClient)
        } catch (e: HttpException) {
            // The site answers 404 for a channel that doesn't exist
            if (e.code == 404) throw StreamOfflineException(embed.id) else throw e
        }
        checkNotChallenge(body)
        return parseBootstrap(body, embed.id).copy(refresh = { resolve(embed) })
    }

    companion object {
        /** The stream in a bootstrap answer; throws [StreamOfflineException] when the channel isn't live. */
        internal fun parseBootstrap(body: String, channelId: String): ResolvedStream {
            val channel = Http.json.parseToJsonElement(body)["channel"]
            if (channel == JsonNull || channel["state"].string == "offline") {
                throw StreamOfflineException(channel["name"].string ?: channelId)
            }
            check(channel["state"].string == "live") { "Linkers has no live status for $channelId" }
            val playback = channel["playback"]
            val protocol = playback["protocol"].string
            check(protocol == null || protocol == "hls") { "Unsupported Linkers playback protocol: $protocol" }
            val url = playback["url"].string?.takeIf { it.toHttpUrlOrNull()?.isHttps == true }
                ?: error("Linkers has no HLS URL for $channelId")
            return ResolvedStream(
                url = url,
                kind = StreamKind.Hls,
                isLive = true,
                title = channel["title"].string?.takeIf { it.isNotBlank() },
                subtitle = "${channel["name"].string ?: channelId} · Linkers",
            )
        }
    }
}
