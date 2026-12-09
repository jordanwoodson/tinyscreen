package io.github.jordanwoodson.tinyscreen.stream

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder

/** `dggApi:streamInfo` — Destiny's own streams, keyed twitch, youtube, facebook, rumble, kick. */
@Serializable
data class StreamInfo(val streams: Map<String, StreamEntry?> = emptyMap()) {
    /** Live streams in server key order (which decides the fallback platform). */
    val live: List<StreamEntry> get() = streams.entries.mapNotNull { (k, v) -> v?.takeIf { it.live }?.copy(platform = v.platform ?: k) }
}

@Serializable
data class StreamEntry(
    val live: Boolean = false,
    val game: String? = null,
    val preview: String? = null,
    @SerialName("status_text") val statusText: String? = null,
    @SerialName("started_at") val startedAt: String? = null,
    @SerialName("ended_at") val endedAt: String? = null,
    val duration: Long? = null,
    val viewers: Int? = null,
    val id: String? = null,
    @SerialName("chat_url") val chatUrl: String? = null,
    val platform: String? = null,
    val type: String? = null,
)

/** Kick supplies a rotating manifest in streamInfo. Links, chat and token refreshes use the channel. */
internal fun StreamEntry.liveEmbed(): Embed? {
    val name = platform ?: return null
    val identifier = id?.trim()?.takeIf(String::isNotEmpty) ?: return null
    if (name == "kick" && identifier.startsWith("https://")) return Embed("kick", "destiny")
    return Embed(name, identifier).takeIf { name in livePlatforms }
}

private val livePlatforms = setOf("kick", "youtube", "twitch", "rumble", "facebook", "vimeo", "angelthump", "linkers")

internal fun StreamInfo.playableEntries(): List<StreamEntry> {
    return live.filter { it.liveEmbed() != null }
}

/** `dggApi:hosting` — who Destiny is hosting while offline. */
@Serializable
data class Hosting(
    val id: String? = null,
    val platform: String? = null,
    val displayName: String? = null,
    val title: String? = null,
    val url: String? = null,
    val preview: String? = null,
    val embedUrl: String? = null,
    val live: Boolean = false,
    val viewers: Int? = null,
    val streamStartedAt: String? = null,
    val hostStartTime: String? = null,
)

/** `dggApi:embeds` — what chat is watching, most-watched first. */
@Serializable
data class TopEmbed(
    val platform: String,
    val id: String,
    val count: Int = 0,
    val mediaItem: EmbedMediaItem? = null,
) {
    val metadata: EmbedMetadata? get() = mediaItem?.metadata
    /** The stream's own viewer count from its platform, while it's live; [count] is chatters watching it. */
    val streamViewers: Int? get() = metadata?.takeIf { it.live == true }?.viewers
    val displayName: String get() = metadata?.displayName ?: mediaItem?.identifier?.mediaId ?: id
    val embed: Embed get() = Embed(platform, mediaItem?.identifier?.mediaId ?: id)
}

@Serializable
data class EmbedMediaItem(val identifier: EmbedIdentifier? = null, val metadata: EmbedMetadata? = null)

@Serializable
data class EmbedIdentifier(val platform: String? = null, val mediaId: String? = null)

@Serializable
data class EmbedMetadata(
    val previewUrl: String? = null,
    val displayName: String? = null,
    val title: String? = null,
    val createdDate: String? = null,
    val live: Boolean? = null,
    val viewers: Int? = null,
)

/** `dggApi:bannedEmbeds` */
@Serializable
data class BannedEmbed(val platform: String, val name: String, val reason: String? = null)

/**
 * A past stream (`dggApi:youtubeVods`, newest first) or one of Destiny's uploads (`dggApi:videos`).
 * The stream that's live now is listed as a VOD too, with an end time equal to its start.
 */
@Serializable
data class LatestVod(
    val id: String? = null,
    val platform: String? = null,
    val title: String? = null,
    val mediumThumbnailUrl: String? = null,
    val highThumbnailUrl: String? = null,
    val streamStartTime: String? = null,
    val streamEndTime: String? = null,
    val url: String? = null,
    val embedUrl: String? = null,
    val publishDate: String? = null,
    /** The feed's own `embedUrl` when [withCurrentKickId] replaced it: a Kick VOD's old id. */
    @Transient val previousEmbedUrl: String? = null,
) {
    /** Still being streamed: there's nothing to go back and watch yet. */
    val inProgress: Boolean get() = streamStartTime != null && streamStartTime == streamEndTime

    /**
     * Kick gave its VODs new ids in December 2026 and no longer answers for the old ones. The feed's
     * `embedUrl` still names the old id; its `url` (`https://kick.com/Destiny/videos/<new id>`) has
     * the new one, which this puts in [embedUrl] so lists, links and the player use it.
     */
    fun withCurrentKickId(): LatestVod {
        if (platform != "kick") return this
        val current = kickVodEmbed(url) ?: return this
        val currentUrl = "/bigscreen" + current.hash
        if (currentUrl == embedUrl) return this
        return copy(embedUrl = currentUrl, previousEmbedUrl = previousEmbedUrl ?: embedUrl)
    }

    /** Whether [embed] plays this video: by the feed's id, its bigscreen link or, for Kick, its old or new id. */
    fun plays(embed: Embed): Boolean {
        if (id != null && embed.matches(platform ?: "youtube", id)) return true
        val links = listOfNotNull(embedUrl, previousEmbedUrl).mapNotNull { LinkParser.parse(it) }
        if (embed.platform != "kick-vod") return links.any { it.matches(embed.platform, embed.id) }
        // A Kick VOD's id is unique without its channel, which old links leave out
        val vodId = embed.id.substringAfterLast('/')
        return links.any { it.platform == "kick-vod" && it.id.substringAfterLast('/').equals(vodId, ignoreCase = true) }
    }
}

private val kickVodUrl = Regex("""^https?://(?:www\.)?kick\.com/([\w-]{3,64})/videos/([\da-fA-F-]{36})/?(?:[?#].*)?$""")

/** `https://kick.com/<channel>/videos/<id>` as a kick-vod embed. */
internal fun kickVodEmbed(url: String?): Embed? {
    val m = kickVodUrl.matchEntire(url?.trim() ?: return null) ?: return null
    return Embed("kick-vod", "${m.groupValues[1]}/${m.groupValues[2]}").takeIf { Embed.isValidId(it.platform, it.id) }
}

/** Old Kick VOD id (lower case) → new id, for the Kick VODs in a feed list. */
fun List<LatestVod>.kickVodIdChanges(): Map<String, String> = buildMap {
    for (vod in this@kickVodIdChanges) {
        if (vod.platform != "kick") continue
        val current = kickVodEmbed(vod.url)?.id?.substringAfterLast('/') ?: continue
        val old = (vod.previousEmbedUrl ?: vod.embedUrl)?.substringAfter('#', "")?.let { Embed.fromHash("#$it") }
            ?.takeIf { it.platform == "kick-vod" }?.id?.substringAfterLast('/')
        listOfNotNull(old, vod.id).filterNot { it.equals(current, ignoreCase = true) }.forEach { put(it.lowercase(), current) }
    }
}

object Times {
    private val offsetNoColon: DateTimeFormatter = DateTimeFormatterBuilder()
        .append(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        .appendPattern("[XXX][XX][X]")
        .toFormatter()

    fun parse(value: String?): Instant? {
        if (value.isNullOrBlank()) return null
        return runCatching { OffsetDateTime.parse(value, offsetNoColon).toInstant() }.getOrNull()
            ?: runCatching { Instant.parse(value) }.getOrNull()
    }
}
