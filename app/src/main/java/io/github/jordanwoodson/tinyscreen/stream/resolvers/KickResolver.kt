package io.github.jordanwoodson.tinyscreen.stream.resolvers

import io.github.jordanwoodson.tinyscreen.net.Http
import io.github.jordanwoodson.tinyscreen.net.HttpException
import io.github.jordanwoodson.tinyscreen.player.ResolvedStream
import io.github.jordanwoodson.tinyscreen.player.StreamKind
import io.github.jordanwoodson.tinyscreen.stream.Embed
import okhttp3.HttpUrl
import java.util.concurrent.ConcurrentHashMap

/** `#kick/slug` — Kick's AWS IVS playlist. Ad-free; the token in the master lasts 10 minutes. */
class KickResolver : StreamResolver {
    override val platforms = setOf("kick")

    override suspend fun resolve(embed: Embed): ResolvedStream {
        require(Embed.isValidId("kick", embed.id)) { "Invalid Kick channel" }
        val slug = embed.id.lowercase()
        val apiUrl = HttpUrl.Builder()
            .scheme("https")
            .host("kick.com")
            .addPathSegments("api/v2/channels")
            .addPathSegment(slug)
            .addPathSegment("livestream")
            .build()
        val body = getApi(apiUrl)
        val data = Http.json.parseToJsonElement(body)["data"]
        val url = data["playback_url"].string ?: throw StreamOfflineException(slug)
        return ResolvedStream(
            url = url,
            kind = StreamKind.Hls,
            isLive = true,
            title = data["session_title"].string,
            subtitle = "$slug · Kick",
            artworkUrl = data["thumbnail"]["src"].string ?: data["thumbnail"]["url"].string,
            liveTargetOffsetMs = 4_000,
            refresh = { resolve(embed) },
        )
    }

    companion object {
        val ACCEPT_JSON = mapOf("Accept" to "application/json")

        private val channelIds = ConcurrentHashMap<String, Long>()

        /** A kick.com API answer; Cloudflare sometimes stands in front of these with a challenge page. */
        internal suspend fun getApi(url: HttpUrl): String {
            val body = try {
                Http.getString(url, ACCEPT_JSON, okClient = Http.publicClient)
            } catch (e: HttpException) {
                if (e.code == 403) throw CloudflareBlockedException() else throw e
            }
            checkNotChallenge(body)
            return body
        }

        /** The channel's numeric id, which web.kick.com's APIs take in place of its name. Looked up once per run. */
        internal suspend fun channelId(slug: String): Long {
            val key = slug.lowercase()
            channelIds[key]?.let { return it }
            val url = HttpUrl.Builder()
                .scheme("https")
                .host("kick.com")
                .addPathSegments("api/v2/channels")
                .addPathSegment(key)
                .build()
            val id = Http.json.parseToJsonElement(getApi(url))["id"].long ?: error("Kick channel $slug not found")
            channelIds[key] = id
            return id
        }
    }
}
