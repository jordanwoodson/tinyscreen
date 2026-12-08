package io.github.jordanwoodson.tinyscreen.chat

import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jordanwoodson.tinyscreen.TinyscreenApp
import io.github.jordanwoodson.tinyscreen.chat.ui.ChatLineView
import io.github.jordanwoodson.tinyscreen.chat.ui.LineActions
import io.github.jordanwoodson.tinyscreen.chat.ui.LineContext
import io.github.jordanwoodson.tinyscreen.chat.ui.rememberInlineContent
import io.github.jordanwoodson.tinyscreen.chat.ui.tagColors
import io.github.jordanwoodson.tinyscreen.net.Http
import io.github.jordanwoodson.tinyscreen.player.rememberPlayerUiState
import io.github.jordanwoodson.tinyscreen.settings.AppSettings
import io.github.jordanwoodson.tinyscreen.settings.ChatDensity
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.stream.Times
import io.github.jordanwoodson.tinyscreen.ui.BigscreenViewModel
import io.github.jordanwoodson.tinyscreen.ui.LocalChatDensity
import io.github.jordanwoodson.tinyscreen.ui.Playback
import io.github.jordanwoodson.tinyscreen.web.WebMediaState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.IOException
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneOffset

/**
 * Fetches archived DGG chat from RustleSearch's anonymous search, the same way rustlesearch.dev's own page does.
 *
 * The API (checked December 2026) only honours whole UTC days in `start_date`/`end_date` (a time part is ignored),
 * returns at most 100 messages per request, newest first, and pages backwards with `search_after` set to an epoch
 * millisecond: each page holds the messages strictly older than it. So a window is read by starting at its end and
 * paging back until a page reaches its start.
 */
object VodChatLogApi {
    private const val SEARCH_URL = "https://api-v2.rustlesearch.dev/anon/search"
    private const val CHANNEL = "Destinygg"

    /** Requests per window at most, so a burst of chat can't turn one window into an endless crawl. */
    internal const val MAX_PAGES = 25

    /** The request for the messages older than [searchAfterMs] on the UTC days that [startMs, endMs) spans. */
    fun searchUrl(startMs: Long, endMs: Long, searchAfterMs: Long): String {
        val firstDay = Instant.ofEpochMilli(startMs).atZone(ZoneOffset.UTC).toLocalDate()
        val lastDay = Instant.ofEpochMilli((endMs - 1).coerceAtLeast(startMs)).atZone(ZoneOffset.UTC).toLocalDate()
        return "$SEARCH_URL?channel=$CHANNEL&start_date=$firstDay&end_date=$lastDay&search_after=$searchAfterMs"
    }

    /** One page of an answer, in the order the API sent it (newest first). Throws when it isn't a successful search. */
    fun parsePage(body: String): List<LoggedLine> {
        val root = Http.json.parseToJsonElement(body) as? JsonObject ?: throw IOException("Unexpected RustleSearch answer")
        val type = (root["type"] as? JsonPrimitive)?.contentOrNull
        if (type != "Success") {
            val error = (root["error"] as? JsonPrimitive)?.contentOrNull
            throw IOException("RustleSearch: ${error ?: type ?: "no result"}")
        }
        val msgs = (root["data"] as? JsonObject)?.get("messages") as? JsonArray
            ?: throw IOException("RustleSearch answer has no messages")
        return msgs.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val nick = (o["username"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            val text = (o["text"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val ts = Times.parse((o["ts"] as? JsonPrimitive)?.contentOrNull)?.toEpochMilli() ?: return@mapNotNull null
            LoggedLine(nick, text, ts)
        }
    }

    /**
     * The messages sent in [startMs, endMs), oldest first. Any failure (HTTP error, unreadable answer, no network) is
     * thrown, so the caller can tell "nobody spoke" from "couldn't ask".
     */
    suspend fun window(
        startMs: Long,
        endMs: Long,
        fetch: suspend (String) -> String = { Http.getString(it, okClient = Http.publicClient) },
    ): List<LoggedLine> = withContext(Dispatchers.IO) {
        val lines = LinkedHashSet<LoggedLine>()
        var cursor = endMs
        for (page in 1..MAX_PAGES) {
            val messages = parsePage(fetch(searchUrl(startMs, endMs, cursor)))
            if (messages.isEmpty()) break
            lines += messages
            val oldest = messages.minOf { it.timestamp }
            if (oldest < startMs) break
            // Ask again from just after the oldest one, so messages sharing its millisecond aren't skipped.
            val next = oldest + 1
            if (next >= cursor) break
            cursor = next
        }
        lines.filter { it.timestamp in startMs until endMs }.sortedBy { it.timestamp }
    }
}

/** Which slice of archived chat to load for a moment of a VOD, and what to show from the slices loaded. */
object VodChatWindows {
    /** Chat is loaded in slices this long, so playing on or seeking doesn't ask the API every second. */
    const val SLICE_MS = 180_000L

    /** Each slice also takes this much from before it, so the pane isn't empty just after a slice starts. */
    const val LEAD_MS = 60_000L

    /** Lines shown at most. */
    const val SHOWN = 150

    fun slice(epochMs: Long): Long = Math.floorDiv(epochMs, SLICE_MS)

    fun startOf(slice: Long): Long = slice * SLICE_MS - LEAD_MS

    fun endOf(slice: Long): Long = (slice + 1) * SLICE_MS

    /** Merge overlapping archive windows before selecting the rows around the playhead. */
    internal fun timeline(windows: List<List<ChatLine.User>>, filter: ChatFilter): List<ChatLine.User> {
        val rows = windows.asSequence().flatten()
            .distinctBy { LoggedLine(it.user.nick, it.raw, it.timestamp) }
            .sortedBy { it.timestamp }
        var previousMs = Long.MIN_VALUE
        var ordinal = 0
        return rows.map { row ->
            ordinal = if (row.timestamp == previousMs) ordinal + 1 else 0
            previousMs = row.timestamp
            // Ties share a millisecond. Their keys must stay distinct as the playhead and filters move.
            if (ordinal == 0) row else row.copy(key = row.key + ordinal)
        }.filterNot(filter::hidesText).toList()
    }

    /** First row after the playhead. This also works for backward seeks and equal timestamps. */
    internal fun endIndex(rows: List<ChatLine.User>, epochMs: Long): Int {
        var lo = 0
        var hi = rows.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (rows[mid].timestamp <= epochMs) lo = mid + 1 else hi = mid
        }
        return lo
    }
}

internal fun Playback.replayPositionMs(nativePositionMs: Long, web: WebMediaState?): Long = when (this) {
    is Playback.Native -> nativePositionMs
    is Playback.Web -> web?.takeIf { it.generation == generation }?.positionMs ?: restore?.positionMs ?: 0L
    is Playback.Resolving -> restore?.positionMs ?: 0L
    else -> 0L
}.coerceAtLeast(0)

/** What the pane knows about one slice of archived chat. */
internal sealed interface ReplaySlice {
    data object Loading : ReplaySlice
    class Loaded(private val lines: List<LoggedLine>) : ReplaySlice {
        private var formattedWith: EmoteSet? = null
        private var formatted = emptyList<ChatLine.User>()

        // Called from the pane's main coroutine. Cancellation never publishes a partial window.
        suspend fun rows(emotes: EmoteSet, formatter: MessageFormatter): List<ChatLine.User> {
            if (formattedWith !== emotes) {
                formatted = withContext(Dispatchers.Default) {
                    lines.map { line ->
                        ensureActive()
                        val user = ChatUser(nick = line.nick)
                        val f = formatter.format(line.text, user)
                        ChatLine.User(
                            key = line.timestamp shl 12, timestamp = line.timestamp, user = user, raw = line.text,
                            segments = f.segments, action = f.action, greentext = f.greentext, sus = f.sus,
                            linkTag = f.linkTag, mentions = f.mentions, hash = "",
                        )
                    }
                }
                formattedWith = emotes
            }
            return formatted
        }
    }
    data class Failed(val atMs: Long) : ReplaySlice
}

/** After a failure the pane asks again by itself as playback moves on, but not sooner than this. */
private const val AUTO_RETRY_MS = 10_000L

/**
 * Synchronized VOD chat replay pane: aligns historical DGG chat messages to `vodStartMs + player.currentPosition`.
 */
@Composable
fun VodChatReplayPane(
    vodStartMs: Long,
    vm: BigscreenViewModel,
    selected: Boolean,
    settings: AppSettings,
    onOpenEmbed: (Embed) -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // One entry per slice asked for. Loading lasts only while a fetch for that slice runs, so a fetch cancelled by
    // seeking away never leaves the spinner behind when the pane comes back to a slice it already has.
    var slices by remember(vodStartMs) { mutableStateOf<Map<Long, ReplaySlice>>(emptyMap()) }
    var attempt by remember(vodStartMs) { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    if (!selected) return

    val context = LocalContext.current
    val graph = (context.applicationContext as TinyscreenApp).graph
    val chat = graph.chat
    val playback by vm.playback.collectAsStateWithLifecycle()
    val nativePosition = if (playback is Playback.Native) rememberPlayerUiState(graph.player.player).positionMs else 0L
    val webMedia = if (playback is Playback.Web) vm.webMediaState.collectAsStateWithLifecycle().value else null
    val emotes by chat.assets.emotes.collectAsStateWithLifecycle()
    val flairs by chat.assets.flairs.collectAsStateWithLifecycle()
    val me by chat.me.collectAsStateWithLifecycle()

    val currentEpochMs = vodStartMs + playback.replayPositionMs(nativePosition, webMedia)
    val slice = VodChatWindows.slice(currentEpochMs)
    val state = slices[slice]

    LaunchedEffect(vodStartMs, slice, attempt) {
        if (slices[slice] is ReplaySlice.Loaded) return@LaunchedEffect
        slices = slices + (slice to ReplaySlice.Loading)
        val result = try {
            ReplaySlice.Loaded(VodChatLogApi.window(VodChatWindows.startOf(slice), VodChatWindows.endOf(slice)))
        } catch (e: CancellationException) {
            if (slices[slice] == ReplaySlice.Loading) slices = slices - slice
            throw e
        } catch (e: Exception) {
            Log.w("VodChatReplay", "Couldn't load archived chat", e)
            ReplaySlice.Failed(SystemClock.elapsedRealtime())
        }
        // Keep the slices around this one, so seeking back and forth stays cheap, and drop the rest.
        slices = (slices + (slice to result)).filterKeys { it in slice - 2..slice + 2 }
    }
    // A failed slice is asked for again as playback moves on (at most every AUTO_RETRY_MS), or with Retry.
    LaunchedEffect(state, currentEpochMs / AUTO_RETRY_MS) {
        if (state is ReplaySlice.Failed && SystemClock.elapsedRealtime() - state.atMs >= AUTO_RETRY_MS) attempt++
    }
    val failed = state is ReplaySlice.Failed

    val previous = slices[slice - 1] as? ReplaySlice.Loaded
    val current = state as? ReplaySlice.Loaded
    val filter = remember(settings, me) { ChatFilter.from(settings, me) }
    var prepared by remember(previous, current, emotes, filter) { mutableStateOf<List<ChatLine.User>?>(null) }
    LaunchedEffect(previous, current, emotes, filter) {
        val windows = listOfNotNull(previous, current).map { it.rows(emotes, chat.formatter) }
        prepared = withContext(Dispatchers.Default) { VodChatWindows.timeline(windows, filter) }
    }
    val loading = state == ReplaySlice.Loading || (current != null && prepared == null)
    val timeline = prepared.orEmpty()
    val end = VodChatWindows.endIndex(timeline, currentEpochMs)
    val visibleLines = remember(timeline, end) {
        timeline.subList((end - VodChatWindows.SHOWN).coerceAtLeast(0), end).asReversed()
    }

    val locale = LocalConfiguration.current.locales[0]
    val timeFormat = remember(locale) {
        val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else android.text.format.DateFormat.getBestDateTimePattern(locale, "hm")
        SimpleDateFormat(pattern, locale)
    }
    val scale = settings.chatFontScale
    val inlineContent = rememberInlineContent(emotes.byPrefix.values, flairs.values, scale, settings.animateEmotes)
    val ctx = replayLineContext(
        settings, LocalChatDensity.current, me, flairs, timeFormat,
        remember(settings.taggedUsers) { tagColors(settings.taggedUsers) },
    )
    val actions = remember(onOpenEmbed, onOpenUrl) {
        LineActions(
            onUser = {},
            onEmbed = onOpenEmbed,
            onUrl = onOpenUrl,
            onReveal = {},
            onEvent = {},
        )
    }
    LaunchedEffect(visibleLines.firstOrNull()?.key) {
        if (visibleLines.isNotEmpty() && listState.firstVisibleItemIndex <= 2) listState.scrollToItem(0)
    }

    Column(modifier.background(MaterialTheme.colorScheme.surfaceContainerLowest)) {
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "VOD Chat Replay · synced to playback",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (loading) {
                Spacer(Modifier.width(8.dp))
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
            } else if (failed && visibleLines.isNotEmpty()) {
                // Earlier lines are still on screen, so the failure gets a compact retry here instead of the pane.
                TextButton(
                    onClick = { attempt++ },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.height(28.dp),
                ) {
                    Text("Can't load more · Retry", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (failed && visibleLines.isEmpty()) {
                Column(
                    Modifier.align(Alignment.Center).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "Can't load archived chat right now",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(onClick = { attempt++ }) {
                        Icon(Icons.Filled.Refresh, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Retry")
                    }
                }
            } else if (current != null && !loading && visibleLines.isEmpty()) {
                Text(
                    "No archived DGG messages for this moment.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.align(Alignment.Center).padding(16.dp),
                )
            } else {
                LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    contentPadding = PaddingValues(vertical = 4.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(visibleLines, key = { it.key }) { line ->
                        ChatLineView(line, ctx, actions, inlineContent)
                    }
                }
            }
        }
    }
}

internal fun replayLineContext(
    settings: AppSettings,
    density: ChatDensity,
    me: ChatUser?,
    flairs: Map<String, Flair>,
    timeFormat: java.text.DateFormat,
    tags: Map<String, Color>,
) = LineContext(
    me = me,
    flairs = flairs,
    fontSize = (13.5f * settings.chatFontScale).sp,
    emoteScale = settings.chatFontScale,
    showTime = true,
    timeFormat = timeFormat,
    hideFlairs = settings.hideFlairs,
    animate = settings.animateEmotes,
    greentext = settings.greentext,
    formatEmbeds = settings.formatEmbedLinks,
    tags = tags,
    spotlights = emptySet(),
    blurTaggedLinks = settings.blurTaggedLinks,
    inlineLinkPreviews = settings.inlineLinkPreviews,
    density = density,
)
