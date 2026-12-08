package io.github.jordanwoodson.tinyscreen.player

import android.content.Context
import androidx.core.content.edit
import io.github.jordanwoodson.tinyscreen.stream.Embed
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class PlaybackCheckpoint(val positionMs: Long?, val playWhenReady: Boolean)

@Serializable
data class RecentVod(val platform: String, val id: String, val title: String, val positionMs: Long, val updatedAtMs: Long = 0) {
    val embed get() = Embed(platform, id, (positionMs / 1000).toInt())
}

/** Only stable provider IDs are stored. Playback URLs can expire and may contain credentials. */
class ContinueWatching(context: Context) {
    private val prefs = context.getSharedPreferences("recent_vods", Context.MODE_PRIVATE)
    private val items = MutableStateFlow(runCatching {
        Json.decodeFromString<List<RecentVod>>(prefs.getString("items", null) ?: "[]")
    }.getOrDefault(emptyList()))
    val recent = items.asStateFlow()

    fun record(embed: Embed, title: String, positionMs: Long, ended: Boolean) {
        if (!ended && positionMs <= 0) return
        val existing = items.value.firstOrNull { embed.matches(it.platform, it.id) }
        val others = items.value.filterNot { embed.matches(it.platform, it.id) }
        val resolvedTitle = if (title == embed.displayId) existing?.title ?: title else title
        if (!ended && existing === items.value.firstOrNull() && existing?.positionMs == positionMs && existing.title == resolvedTitle) return
        val next = if (ended) others else listOf(RecentVod(embed.platform, embed.id, resolvedTitle, positionMs, System.currentTimeMillis())) + others
        save(next.take(12))
    }

    fun clear() = save(emptyList())

    private fun save(next: List<RecentVod>) {
        if (next == items.value) return
        items.value = next
        prefs.edit { putString("items", Json.encodeToString(next)) }
    }
}

@Serializable
data class VodBookmark(
    val id: String,
    val platform: String,
    val embedId: String,
    val title: String,
    val positionMs: Long,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
) {
    val embed get() = Embed(platform, embedId, (positionMs / 1000).toInt())
}

/** Named VOD timestamp bookmarks saved locally on this device. */
class VodBookmarks(context: Context) {
    private val prefs = context.getSharedPreferences("vod_bookmarks", Context.MODE_PRIVATE)
    private val items = MutableStateFlow(runCatching {
        Json.decodeFromString<List<VodBookmark>>(prefs.getString("items", null) ?: "[]")
    }.getOrDefault(emptyList()))
    val bookmarks = items.asStateFlow()

    fun add(embed: Embed, title: String, positionMs: Long, note: String = "") {
        val clean = note.trim()
        val entry = VodBookmark(
            id = "${embed.platform}:${embed.id}:${System.currentTimeMillis()}",
            platform = embed.platform,
            embedId = embed.id,
            title = title.ifBlank { embed.displayId },
            positionMs = positionMs.coerceAtLeast(0),
            note = clean,
        )
        save((listOf(entry) + items.value).take(50))
    }

    fun remove(id: String) = save(items.value.filterNot { it.id == id })

    fun clear() = save(emptyList())

    private fun save(next: List<VodBookmark>) {
        if (next == items.value) return
        items.value = next
        prefs.edit { putString("items", Json.encodeToString(next)) }
    }
}
