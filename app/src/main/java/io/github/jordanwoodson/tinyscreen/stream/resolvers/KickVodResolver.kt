package io.github.jordanwoodson.tinyscreen.stream.resolvers

import androidx.media3.common.C
import io.github.jordanwoodson.tinyscreen.net.Http
import io.github.jordanwoodson.tinyscreen.net.HttpException
import io.github.jordanwoodson.tinyscreen.player.ResolvedStream
import io.github.jordanwoodson.tinyscreen.player.StreamKind
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.stream.LatestVod
import io.github.jordanwoodson.tinyscreen.stream.Times
import io.github.jordanwoodson.tinyscreen.stream.kickVodIdChanges
import okhttp3.HttpUrl
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * `#kick-vod/Channel/id` — a past Kick stream, played from the HLS recording web.kick.com names.
 *
 * In December 2026 Kick gave its VODs new ids (UUIDv7) and stopped answering for the old ones,
 * which saved bookmarks, watch history, shared links and the destiny.gg feed's `embedUrl` still
 * hold. An old id is first looked up in the feed (whose `url` has the new one), then matched by
 * start time between Kick's old and new lists of the channel's videos.
 */
class KickVodResolver : StreamResolver {
    override val platforms = setOf("kick-vod")

    override suspend fun resolve(embed: Embed): ResolvedStream {
        require(Embed.isValidId("kick-vod", embed.id)) { "Invalid Kick VOD id" }
        val parts = embed.id.split('/', limit = 2)
        val (channel, requested) = if (parts.size == 2) parts[0] to parts[1] else "destiny" to parts[0]
        val channelId = KickResolver.channelId(channel)
        val id = if (isCurrentId(requested)) requested else currentId(channel, channelId, requested)
        var body = fetchVideo(channelId, id)
        // Not found under the id it was given: perhaps an old id after all
        if (body == null && id == requested) body = fetchVideo(channelId, currentId(channel, channelId, requested))
        if (body == null) throw KickVodNotFoundException()
        val video = parseVideo(body)
        return ResolvedStream(
            url = video.recordingUrl,
            kind = StreamKind.Hls,
            isLive = false,
            title = video.title,
            subtitle = "${video.channel ?: channel} · Kick VOD",
            artworkUrl = video.thumbnail,
            startPositionMs = embed.startSeconds?.let { it * 1000L } ?: C.TIME_UNSET,
            refresh = { resolve(embed) },
        )
    }

    /** The new id for an old one, from the feed or Kick's lists; throws when there's none. */
    private suspend fun currentId(channel: String, channelId: Long, old: String): String =
        idChanges[old.lowercase()]
            ?: lookUpByStartTime(channel, channelId, old)
            ?: throw KickVodNotFoundException()

    private suspend fun lookUpByStartTime(channel: String, channelId: Long, old: String): String? {
        val oldList = KickResolver.getApi(
            HttpUrl.Builder().scheme("https").host("kick.com")
                .addPathSegments("api/v2/channels").addPathSegment(channel.lowercase()).addPathSegment("videos")
                .build(),
        )
        val newList = Http.getString(
            HttpUrl.Builder().scheme("https").host("web.kick.com")
                .addPathSegments("api/v1/channels").addPathSegment(channelId.toString()).addPathSegment("videos")
                .build(),
            KickResolver.ACCEPT_JSON,
            okClient = Http.publicClient,
        )
        return newIdByStartTime(old, oldList, newList)?.also { idChanges[old.lowercase()] = it }
    }

    /** The video's web.kick.com answer; null when Kick doesn't know the id (404, `VIDEO_NOT_FOUND`). */
    private suspend fun fetchVideo(channelId: Long, id: String): String? = try {
        Http.getString(
            HttpUrl.Builder().scheme("https").host("web.kick.com")
                .addPathSegments("api/v1/channels").addPathSegment(channelId.toString())
                .addPathSegment("videos").addPathSegment(id)
                .build(),
            KickResolver.ACCEPT_JSON,
            okClient = Http.publicClient,
        )
    } catch (e: HttpException) {
        if (e.code == 404) null else throw e
    }

    internal data class KickVod(val recordingUrl: String, val title: String?, val channel: String?, val thumbnail: String?)

    companion object {
        /** Old id (lower case) → new id, from the feed and from earlier lookups. */
        private val idChanges = ConcurrentHashMap<String, String>()

        /** Learns the new ids of the feed's past streams, so opening an old one needs no extra lookups. */
        fun learnFromFeed(vods: List<LatestVod>) {
            idChanges.putAll(vods.kickVodIdChanges())
        }

        /** [embedId] (`Channel/id` or `id`) with Kick's new id in place of an old one, when it's known. */
        fun currentEmbedId(embedId: String): String {
            val id = embedId.substringAfterLast('/')
            val current = idChanges[id.lowercase()] ?: return embedId
            return embedId.removeSuffix(id) + current
        }

        /** Kick's new ids are version 7 UUIDs (time-ordered); the old ones were version 4. */
        internal fun isCurrentId(id: String): Boolean = id.length == 36 && id[14] == '7'

        /** A web.kick.com video answer; throws [KickVodNotFoundException] when it has no recording. */
        internal fun parseVideo(body: String): KickVod {
            val data = Http.json.parseToJsonElement(body)["data"]
            val url = data["recording_url"].string?.takeIf { it.startsWith("https://") } ?: throw KickVodNotFoundException()
            return KickVod(
                recordingUrl = url,
                title = data["title"].string?.takeIf { it.isNotBlank() },
                channel = data["channel"]["slug"].string,
                thumbnail = data["thumbnail"]["src"].string,
            )
        }

        /**
         * The new id of the video whose old id is [old]: kick.com's v2 list ([oldList]) has the old id
         * and a start time, web.kick.com's ([newList]) the new id and the same start time.
         */
        internal fun newIdByStartTime(old: String, oldList: String, newList: String): String? {
            val entry = Http.json.parseToJsonElement(oldList).array
                ?.firstOrNull { it["video"]["uuid"].string.equals(old, ignoreCase = true) } ?: return null
            // "2026-12-05 18:33:46", in UTC
            val start = entry["start_time"].string?.let { Times.parse(it.trim().replace(' ', 'T') + "Z") } ?: return null
            return Http.json.parseToJsonElement(newList)["data"].array
                ?.mapNotNull { v ->
                    val id = v["id"].string ?: return@mapNotNull null
                    val time = Times.parse(v["start_time"].string) ?: return@mapNotNull null
                    id to abs(time.epochSecond - start.epochSecond)
                }
                ?.filter { (_, seconds) -> seconds <= START_SLACK_SECONDS }
                ?.minByOrNull { (_, seconds) -> seconds }
                ?.first
        }

        private const val START_SLACK_SECONDS = 5L
    }
}

class KickVodNotFoundException : Exception("This Kick VOD is no longer available")
