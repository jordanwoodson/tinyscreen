package io.github.jordanwoodson.tinyscreen.chat

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.stream.Times
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.text.SimpleDateFormat
import java.time.Instant

/** Fetches historical DGG chat messages around a VOD timestamp via RustleSearch. */
object VodChatLogApi {
    suspend fun window(startMs: Long, endMs: Long): List<LoggedLine> = withContext(Dispatchers.IO) {
        val after = Instant.ofEpochMilli(startMs).toString()
        val before = Instant.ofEpochMilli(endMs).toString()
        val url = "https://api-v2.rustlesearch.dev/anon/search?channel=Destinygg" +
            "&start_date=${Uri.encode(after)}&end_date=${Uri.encode(before)}&size=200"
        val body = try {
            Http.getString(url, okClient = Http.publicClient)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return@withContext emptyList()
        }
        val root = runCatching { Http.json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return@withContext emptyList()
        val msgs = (root["data"] as? JsonObject)?.get("messages") as? JsonArray ?: return@withContext emptyList()
        msgs.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val nick = (o["username"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            val text = (o["text"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val ts = Times.parse((o["ts"] as? JsonPrimitive)?.contentOrNull)?.toEpochMilli() ?: return@mapNotNull null
            LoggedLine(nick, text, ts)
        }.sortedBy { it.timestamp }
    }
}

/**
 * Synchronized VOD chat replay pane: aligns historical DGG chat messages to `vodStartMs + player.currentPosition`.
 */
@Composable
fun VodChatReplayPane(
    vodStartMs: Long,
    settings: AppSettings,
    onOpenEmbed: (Embed) -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val graph = (context.applicationContext as TinyscreenApp).graph
    val chat = graph.chat
    val playerState = rememberPlayerUiState(graph.player.player, progress = true)
    val emotes by chat.assets.emotes.collectAsStateWithLifecycle()
    val flairs by chat.assets.flairs.collectAsStateWithLifecycle()
    val me by chat.me.collectAsStateWithLifecycle()

    val currentEpochMs = vodStartMs + playerState.positionMs.coerceAtLeast(0)
    // Bucket fetches in 3-minute windows so scrubbing immediately loads the right slice without spamming the API
    val bucket = currentEpochMs / 180_000L
    var loadedBucket by remember(vodStartMs) { mutableStateOf<Long?>(null) }
    var loading by remember(vodStartMs) { mutableStateOf(false) }
    var rawLogs by remember(vodStartMs) { mutableStateOf<List<LoggedLine>>(emptyList()) }

    LaunchedEffect(vodStartMs, bucket) {
        if (loadedBucket == bucket) return@LaunchedEffect
        loading = true
        val start = bucket * 180_000L - 60_000L
        val end = (bucket + 1) * 180_000L + 30_000L
        rawLogs = VodChatLogApi.window(start, end)
        loadedBucket = bucket
        loading = false
    }

    val visibleLines = remember(rawLogs, currentEpochMs, emotes) {
        rawLogs.filter { it.timestamp <= currentEpochMs }
            .takeLast(150)
            .mapIndexed { idx, l ->
                val user = ChatUser(nick = l.nick)
                val f = chat.formatter.format(l.text, user)
                ChatLine.User(
                    key = (l.timestamp shl 10) + idx,
                    timestamp = l.timestamp,
                    user = user,
                    raw = l.text,
                    segments = f.segments,
                    action = f.action,
                    greentext = f.greentext,
                    sus = f.sus,
                    linkTag = f.linkTag,
                    mentions = f.mentions,
                    hash = "",
                )
            }
            .reversed()
    }

    val locale = LocalConfiguration.current.locales[0]
    val timeFormat = remember(locale) {
        val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else android.text.format.DateFormat.getBestDateTimePattern(locale, "hm")
        SimpleDateFormat(pattern, locale)
    }
    val scale = settings.chatFontScale
    val inlineContent = rememberInlineContent(emotes.byPrefix.values, flairs.values, scale, settings.animateEmotes)
    val ctx = LineContext(
        me = me,
        flairs = flairs,
        fontSize = (13.5f * scale).sp,
        emoteScale = scale,
        showTime = true,
        timeFormat = timeFormat,
        hideFlairs = settings.hideFlairs,
        animate = settings.animateEmotes,
        greentext = settings.greentext,
        formatEmbeds = settings.formatEmbedLinks,
        tags = remember(settings.taggedUsers) { tagColors(settings.taggedUsers) },
        spotlights = emptySet(),
        focused = emptySet(),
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
    val listState = rememberLazyListState()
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
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (!loading && visibleLines.isEmpty()) {
                Text(
                    "No archived DGG messages for this moment yet.",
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
