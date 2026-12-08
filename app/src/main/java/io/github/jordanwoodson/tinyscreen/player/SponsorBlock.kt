package io.github.jordanwoodson.tinyscreen.player

import android.util.Log
import io.github.jordanwoodson.tinyscreen.net.Http
import io.github.jordanwoodson.tinyscreen.net.HttpException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import okhttp3.HttpUrl
import java.util.Collections

data class SponsorSegment(val startMs: Long, val endMs: Long, val category: String) {
    val label: String
        get() = when (category) {
            "sponsor" -> "sponsor"
            "selfpromo" -> "self-promo"
            "intro" -> "intro"
            "interaction" -> "reminder"
            else -> category
        }
}

/** Undo lets the current segment play until the viewer seeks or plays past its bounds. */
internal class SponsorSkips(private val segments: List<SponsorSegment>) {
    private var undone: SponsorSegment? = null

    fun undo(segment: SponsorSegment) { undone = segment }

    fun leaveSegmentIfNeeded(positionMs: Long) {
        undone?.let { if (positionMs !in it.startMs until it.endMs) undone = null }
    }

    fun segmentAt(positionMs: Long): SponsorSegment? {
        leaveSegmentIfNeeded(positionMs)
        return segments.firstOrNull { it != undone && positionMs in it.startMs until (it.endMs - 500) }
    }
}

/**
 * Fetches SponsorBlock skip segments for YouTube VODs via the public API.
 * Fails silently (returns empty list) on 404 or network issues so playback is never affected.
 */
object SponsorBlock {
    private const val TAG = "SponsorBlock"
    private val cache = Collections.synchronizedMap(object : LinkedHashMap<String, List<SponsorSegment>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<SponsorSegment>>?): Boolean = size > 100
    })

    suspend fun segmentsFor(videoId: String): List<SponsorSegment> {
        cache[videoId]?.let { return it }
        val url = HttpUrl.Builder()
            .scheme("https")
            .host("sponsor.ajay.app")
            .addPathSegments("api/skipSegments")
            .addQueryParameter("videoID", videoId)
            .addQueryParameter("categories", """["sponsor","selfpromo","intro","interaction"]""")
            .build()
        val parsed = try {
            parseSegments(Http.getString(url, okClient = Http.publicClient))
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            if (e.code == 404) emptyList() else {
                Log.d(TAG, "lookup failed for $videoId: HTTP ${e.code}")
                return emptyList()
            }
        } catch (e: Exception) {
            Log.d(TAG, "lookup failed for $videoId: ${e.message}")
            return emptyList()
        }
        cache[videoId] = parsed
        return parsed
    }

    internal fun parseSegments(body: String): List<SponsorSegment> {
        val arr = runCatching { Http.json.parseToJsonElement(body) as? JsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val seg = obj["segment"] as? JsonArray ?: return@mapNotNull null
            if (seg.size < 2) return@mapNotNull null
            val start = (seg[0] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
            val end = (seg[1] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
            val category = (obj["category"] as? JsonPrimitive)?.contentOrNull ?: "sponsor"
            if (end <= start) return@mapNotNull null
            SponsorSegment((start * 1000).toLong(), (end * 1000).toLong(), category)
        }.sortedBy { it.startMs }
    }
}
