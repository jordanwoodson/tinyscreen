package io.github.jordanwoodson.tinyscreen.chat.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jordanwoodson.tinyscreen.TinyscreenApp
import io.github.jordanwoodson.tinyscreen.chat.ChatLine
import io.github.jordanwoodson.tinyscreen.chat.ChatRepository
import io.github.jordanwoodson.tinyscreen.chat.ChatRow
import io.github.jordanwoodson.tinyscreen.chat.ConnectionStatus
import io.github.jordanwoodson.tinyscreen.chat.PaidEvent
import io.github.jordanwoodson.tinyscreen.chat.PollState
import io.github.jordanwoodson.tinyscreen.chat.Segment
import io.github.jordanwoodson.tinyscreen.settings.AppSettings
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.ui.LocalChatDensity
import io.github.jordanwoodson.tinyscreen.ui.LocalPanelsVisible
import io.github.jordanwoodson.tinyscreen.ui.theme.LocalChatPalette
import io.github.jordanwoodson.tinyscreen.ui.theme.accentOn
import java.text.SimpleDateFormat
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

/** Inserts [prefix] at the current selection with clean spacing around it. */
internal fun insertEmoteText(value: TextFieldValue, prefix: String): TextFieldValue {
    val text = value.text
    val start = value.selection.min.coerceIn(0, text.length)
    val end = value.selection.max.coerceIn(0, text.length)
    val before = text.substring(0, start)
    val after = text.substring(end)
    val leadingSpace = if (before.isNotEmpty() && !before.last().isWhitespace()) " " else ""
    val trailingSpace = if (after.isEmpty() || !after.first().isWhitespace()) " " else ""
    val inserted = "$leadingSpace$prefix$trailingSpace"
    val next = before + inserted + after
    val cursor = before.length + inserted.length
    return TextFieldValue(next, TextRange(cursor))
}

/**
 * Completes the word around the caret with [completion]: the whole word is replaced, so completing
 * inside `@Al|ice` doesn't leave the old end behind, and a space follows unless one is already there.
 */
internal fun applyCompletion(value: TextFieldValue, completion: String): TextFieldValue {
    val text = value.text
    val caret = value.selection.end.coerceIn(0, text.length)
    val start = completionStart(text, caret)
    var end = caret
    while (end < text.length && !text[end].isWhitespace()) end++
    val after = text.substring(end)
    val space = if (after.isEmpty() || !after.first().isWhitespace()) " " else ""
    return TextFieldValue(text.substring(0, start) + completion + space + after, TextRange(start + completion.length + 1))
}

/** Where the word being typed at [caret] starts. */
internal fun completionStart(text: String, caret: Int): Int =
    if (caret == 0) 0 else text.lastIndexOfAny(charArrayOf(' ', '\n'), caret - 1) + 1

private fun segmentsText(segments: List<Segment>): String = segments.joinToString(" ") { s ->
    when (s) {
        is Segment.Text -> s.text
        is Segment.EmoteSeg -> s.emote.prefix
        is Segment.Link -> "${s.display} ${s.url}"
        is Segment.HashLink -> s.text
        is Segment.Mention -> s.text
    }
}

/** What search looks through in a line: what it shows, with who said it and its links. */
internal fun chatSearchText(line: ChatLine): String = when (line) {
    is ChatLine.User -> "${line.user.nick} ${line.raw}"
    is ChatLine.Broadcast -> listOfNotNull(line.user?.nick, segmentsText(line.segments)).joinToString(" ")
    is ChatLine.Info -> listOfNotNull(line.text, line.linkLabel, line.link).joinToString(" ")
    is ChatLine.Event -> listOfNotNull(line.event.user?.nick, line.event.title, line.event.subtitle, line.event.message).joinToString(" ")
    is ChatLine.Death -> "${line.user.nick} ${line.text}"
    is ChatLine.Combo -> line.emote.prefix
}

private fun hasLink(line: ChatLine): Boolean {
    val segments = when (line) {
        is ChatLine.User -> line.segments
        is ChatLine.Broadcast -> line.segments
        else -> return false
    }
    return segments.any { it is Segment.Link || it is Segment.HashLink }
}

/**
 * The rows search and the quick filters leave. Every hit shows its author: the line that named them
 * may not be a hit itself.
 */
internal fun filterChatRows(rows: List<ChatRow>, query: String, filter: ChatQuickFilter, tagged: Set<String>): List<ChatRow> {
    val q = query.trim()
    return rows.mapNotNull { row ->
        val line = row.line
        val filterMatch = when (filter) {
            ChatQuickFilter.All -> true
            ChatQuickFilter.Links -> hasLink(line)
            ChatQuickFilter.Mentions -> row.mentionsMe
            ChatQuickFilter.Staff -> line is ChatLine.User && (line.user.isPrivileged || line.user.key == "destiny")
            ChatQuickFilter.Tagged -> line is ChatLine.User && line.user.key in tagged
        }
        when {
            !filterMatch -> null
            q.isNotEmpty() && !chatSearchText(line).contains(q, ignoreCase = true) -> null
            row.continued -> row.copy(continued = false)
            else -> row
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private const val NO_ANCHOR = Long.MIN_VALUE

internal enum class ChatQuickFilter(val label: String) {
    All("All"),
    Links("Links"),
    Mentions("Mentions"),
    Staff("Staff"),
    Tagged("Tagged"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NativeChat(
    settings: AppSettings,
    onOpenEmbed: (Embed) -> Unit,
    onOpenUrl: (String) -> Unit,
    onLogin: () -> Unit,
    onWhispers: () -> Unit,
    modifier: Modifier = Modifier,
    /** Incremented by the chat header to open the online users sheet. */
    showUsersRequest: Int = 0,
    /** Incremented by the chat header to toggle the in-chat search & filter bar. */
    toggleSearchRequest: Int = 0,
    /** True while the navigation drawer is open so Back closes the drawer before the emote tray. */
    drawerOpen: Boolean = false,
    /** Reports whether the docked inline emote tray is open so layouts can reserve room for chat. */
    onEmoteTrayChanged: (Boolean) -> Unit = {},
) {
    val graph = (LocalContext.current.applicationContext as TinyscreenApp).graph
    val chat = graph.chat
    var inViewport by remember { mutableStateOf(false) }
    val visible = inViewport && LocalPanelsVisible.current
    val displayRows = remember(visible) { if (visible) chat.rows else emptyFlow() }
    val allRows by displayRows.collectAsStateWithLifecycle(initialValue = emptyList())
    val me by chat.me.collectAsStateWithLifecycle()
    val emotes by chat.assets.emotes.collectAsStateWithLifecycle()
    val flairs by chat.assets.flairs.collectAsStateWithLifecycle()
    val spotlights by chat.spotlights.collectAsStateWithLifecycle()
    val pinned by chat.pinned.collectAsStateWithLifecycle()
    val dismissed by chat.dismissedPins.collectAsStateWithLifecycle()
    val poll by chat.poll.collectAsStateWithLifecycle()
    val events by chat.events.collectAsStateWithLifecycle()
    val status by chat.status.collectAsStateWithLifecycle()
    val sentHistory by chat.sentHistoryList.collectAsStateWithLifecycle()
    val playingTtsUrl by graph.ttsPlayer.playingUrl.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var input by remember { mutableStateOf(TextFieldValue("")) }
    var historyIndex by remember { mutableIntStateOf(-1) }
    var draftBeforeHistory by remember { mutableStateOf("") }
    var focused by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val watchingFocus by chat.watchingOnly.collectAsStateWithLifecycle()
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var quickFilter by rememberSaveable { mutableStateOf(ChatQuickFilter.All) }
    var lightboxUrl by remember { mutableStateOf<String?>(null) }
    var userSheet by rememberSaveable { mutableStateOf<String?>(null) }
    var showUsers by rememberSaveable { mutableStateOf(false) }
    var showEmotes by rememberSaveable { mutableStateOf(false) }
    var expandedEvent by remember { mutableStateOf<PaidEvent?>(null) }
    // Not keyed on the account: the row actions below are remembered once and must keep reaching this
    var messageMenu by remember { mutableStateOf<ChatLine.User?>(null) }
    // A draft belongs to the account it was typed in: signing out or switching drops it, while text
    // typed as a guest is kept for after logging in
    var draftAccount by remember { mutableStateOf(me?.key) }
    LaunchedEffect(me?.key) {
        val account = me?.key
        if (draftAccount != null && account != draftAccount) {
            input = TextFieldValue("")
            historyIndex = -1
            draftBeforeHistory = ""
            messageMenu = null
        }
        draftAccount = account
    }

    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val imeVisible = WindowInsets.isImeVisible

    val currentOnEmoteTrayChanged by rememberUpdatedState(onEmoteTrayChanged)
    LaunchedEffect(showEmotes) { currentOnEmoteTrayChanged(showEmotes) }
    DisposableEffect(Unit) { onDispose { currentOnEmoteTrayChanged(false) } }
    BackHandler(enabled = showEmotes && !drawerOpen) { showEmotes = false }
    BackHandler(enabled = searchOpen && !showEmotes && !drawerOpen) { searchOpen = false; searchQuery = ""; quickFilter = ChatQuickFilter.All }

    // Header "Users" button triggers this without holding the users list outside NativeChat
    var handledUsersRequest by remember { mutableIntStateOf(showUsersRequest) }
    LaunchedEffect(showUsersRequest) {
        if (showUsersRequest != handledUsersRequest) {
            handledUsersRequest = showUsersRequest
            showUsers = true
        }
    }
    var handledSearchRequest by remember { mutableIntStateOf(toggleSearchRequest) }
    LaunchedEffect(toggleSearchRequest) {
        if (toggleSearchRequest != handledSearchRequest) {
            handledSearchRequest = toggleSearchRequest
            searchOpen = !searchOpen
            if (!searchOpen) { searchQuery = ""; quickFilter = ChatQuickFilter.All }
        }
    }

    val tagMap = remember(settings.taggedUsers) { tagColors(settings.taggedUsers) }
    val filtering = searchOpen || quickFilter != ChatQuickFilter.All
    val rows by remember(allRows, searchOpen, searchQuery, quickFilter, tagMap) {
        derivedStateOf {
            if (!searchOpen && quickFilter == ChatQuickFilter.All) allRows else filterChatRows(allRows, searchQuery, quickFilter, tagMap.keys)
        }
    }

    LaunchedEffect(Unit) { chat.start() }
    LaunchedEffect(Unit) {
        chat.inputRequests.collect { text ->
            input = TextFieldValue(text, TextRange(text.length))
            showEmotes = false
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        }
    }
    LaunchedEffect(Unit) {
        chat.restoreRequests.collect { text -> if (input.text.isBlank()) input = TextFieldValue(text, TextRange(text.length)) }
    }
    LaunchedEffect(Unit) { chat.embedRequests.collect { onOpenEmbed(it) } }
    LaunchedEffect(Unit) { chat.loginRequests.collect { onLogin() } }

    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val timeFormat = remember(locale) {
        val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else android.text.format.DateFormat.getBestDateTimePattern(locale, "hm")
        SimpleDateFormat(pattern, locale)
    }
    val scale = settings.chatFontScale
    val fontSize = (13.5f * scale).sp
    val inlineContent = rememberInlineContent(emotes.byPrefix.values, flairs.values, scale, settings.animateEmotes)
    val ctx = LineContext(
        me = me,
        flairs = flairs,
        fontSize = fontSize,
        emoteScale = scale,
        showTime = settings.showTimestamps,
        timeFormat = timeFormat,
        hideFlairs = settings.hideFlairs,
        animate = settings.animateEmotes,
        greentext = settings.greentext,
        formatEmbeds = settings.formatEmbedLinks,
        tags = tagMap,
        spotlights = spotlights,
        focused = focused.toSet(),
        blurTaggedLinks = settings.blurTaggedLinks,
        inlineLinkPreviews = settings.inlineLinkPreviews,
        playingTtsUrl = playingTtsUrl,
        density = LocalChatDensity.current,
    )
    val currentOpenEmbed by rememberUpdatedState(onOpenEmbed)
    val currentOpenUrl by rememberUpdatedState(onOpenUrl)
    val currentOnWhispers by rememberUpdatedState(onWhispers)
    // A whisper shown in chat is answered in its private conversation, never in the public composer
    val replyPrivately: (String) -> Unit = { nick -> chat.openWhisper(nick); currentOnWhispers() }
    // One instance for the life of the panel, so rows don't all recompose when a message arrives
    val actions = remember {
        LineActions(
            onUser = { userSheet = it },
            onEmbed = { currentOpenEmbed(it) },
            onUrl = { currentOpenUrl(it) },
            onReveal = chat::reveal,
            onEvent = { expandedEvent = it },
            onMessageMenu = { messageMenu = it },
            onQuickReply = { line ->
                if (line.whisper) {
                    replyPrivately(line.user.nick)
                } else {
                    val text = input.text.trimEnd().let { if (it.isEmpty()) "" else "$it " } + "${line.user.nick} "
                    input = TextFieldValue(text, TextRange(text.length))
                    showEmotes = false
                    runCatching { focusRequester.requestFocus() }
                    keyboard?.show()
                }
            },
            onImage = { lightboxUrl = it },
            onPlayTts = { graph.ttsPlayer.toggle(it) },
        )
    }

    val listState = rememberLazyListState()
    // Saved, with the line you were reading, so a recreated panel comes back to the same place
    var follow by rememberSaveable { mutableStateOf(true) }
    var anchorKey by rememberSaveable { mutableLongStateOf(NO_ANCHOR) }
    var anchorOffset by rememberSaveable { mutableIntStateOf(0) }
    // Set from the start and while search is open: the live list goes back to the saved line before
    // anything else moves it or changes whether it follows
    var restorePending by remember { mutableStateOf(true) }
    val frozen by rememberUpdatedState(filtering || restorePending)
    val searching by rememberUpdatedState(filtering)
    // Search results stay on their newest hit while you're there, like the live chat does
    var resultsAtBottom by remember { mutableStateOf(true) }
    val atBottom by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 40 } }
    // Rows newer than this arrived after the reader scrolled away from the bottom
    var seenKey by rememberSaveable { mutableLongStateOf(Long.MAX_VALUE) }
    LaunchedEffect(listState) {
        snapshotFlow { Triple(atBottom, listState.isScrollInProgress, frozen) }.collect { (bottom, scrolling, paused) ->
            // Scrolling search results says nothing about following the live chat
            if (paused) {
                if (searching) {
                    if (scrolling) resultsAtBottom = bottom
                    if (bottom) resultsAtBottom = true
                }
                return@collect
            }
            val wasFollowing = follow
            if (scrolling) follow = bottom
            if (bottom) follow = true
            if (wasFollowing && !follow) seenKey = rows.firstOrNull()?.key ?: Long.MAX_VALUE
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow {
            if (frozen) null else listState.layoutInfo.visibleItemsInfo.firstOrNull()?.let { (it.key as? Long ?: NO_ANCHOR) to listState.firstVisibleItemScrollOffset }
        }.collect { anchor -> if (anchor != null) { anchorKey = anchor.first; anchorOffset = anchor.second } }
    }
    LaunchedEffect(filtering) { if (filtering) restorePending = true }
    LaunchedEffect(restorePending, filtering, rows.firstOrNull()?.key, rows.size) {
        if (!restorePending || filtering || rows.isEmpty()) return@LaunchedEffect
        val at = if (follow) -1 else rows.indexOfFirst { it.key == anchorKey }
        if (at >= 0) {
            listState.scrollToItem(at, anchorOffset)
        } else {
            // Following, or the line is gone (a new process): back to the latest
            follow = true
            listState.scrollToItem(0)
        }
        restorePending = false
    }
    // While scrolled up or searching, chat stops trimming, so what you're reading stays put
    LaunchedEffect(follow, filtering) { chat.setPinned(follow && !filtering) }
    val activity = remember(context) { context.findActivity() }
    // A recreation (font size, language) comes straight back and must find the same lines
    DisposableEffect(Unit) { onDispose { if (activity?.isChangingConfigurations != true) chat.setPinned(true) } }
    LaunchedEffect(rows.firstOrNull()?.key, rows.size, imeVisible, showEmotes) {
        if (rows.isNotEmpty() && (if (filtering) resultsAtBottom else follow && !frozen)) listState.scrollToItem(0)
    }
    // Each new search starts at its newest hit
    LaunchedEffect(filtering, searchQuery, quickFilter) {
        if (filtering) {
            resultsAtBottom = true
            listState.scrollToItem(0)
        }
    }
    val unseen by remember {
        derivedStateOf {
            if (follow || searchOpen || quickFilter != ChatQuickFilter.All) return@derivedStateOf Unseen(0, 0)
            val below = minOf(listState.firstVisibleItemIndex, rows.size)
            var count = 0
            var mentions = 0
            for (i in 0 until below) {
                val row = rows[i]
                if (row.key <= seenKey) break
                if (row.line !is ChatLine.Info) count++
                if (row.mentionsMe) mentions++
            }
            Unseen(count, mentions)
        }
    }

    val scheme = MaterialTheme.colorScheme
    val pin = pinned
    val density = LocalDensity.current
    var chatHeightDp by remember { mutableStateOf(600.dp) }
    val typing = imeVisible || showEmotes
    val tight = chatHeightDp < 240.dp
    val focusInput: () -> Unit = {
        showEmotes = false
        runCatching { focusRequester.requestFocus() }
        keyboard?.show()
    }
    Column(
        modifier
            .onVisibilityChanged(minFractionVisible = 0.01f) { inViewport = it }
            .onSizeChanged { chatHeightDp = with(density) { it.height.toDp() } }
            .background(scheme.surfaceContainerLowest),
    ) {
        // Keep chat messages roomy while typing, picking emotes, or when height is tight
        if (searchOpen) {
            ChatSearchBar(
                query = searchQuery,
                onQuery = { searchQuery = it },
                filter = quickFilter,
                onFilter = { quickFilter = it },
                onClose = { searchOpen = false; searchQuery = ""; quickFilter = ChatQuickFilter.All },
            )
        }
        if (events.isNotEmpty() && !typing && !tight) EventBar(events, onClick = { expandedEvent = if (expandedEvent?.uuid == it.uuid) null else it })
        poll?.let {
            val pollCap = when {
                tight -> 84.dp
                typing -> 110.dp
                else -> 200.dp
            }
            PollPanel(it, onVote = chat::vote, onClose = chat::dismissPoll, fontSize = ctx.fontSize, maxOptionsHeight = pollCap)
        }
        if (pin != null && pin.uuid !in dismissed && !typing && !tight) {
            PinnedStrip(
                pin.uuid, pin.nick, pin.text, me?.isModerator == true, ctx, inlineContent, actions,
                forceCompact = typing,
                onDismiss = { chat.dismissPin(pin.uuid) },
                onUnpin = { chat.send("/unpin") },
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                items(rows, key = { it.key }, contentType = { it.line::class }) { row ->
                    ChatLineView(row, ctx, actions, inlineContent)
                }
            }
            if (pin != null && pin.uuid in dismissed && !tight) {
                IconButton(onClick = { chat.showPin(pin.uuid) }, modifier = Modifier.align(Alignment.TopEnd)) {
                    Icon(Icons.Filled.PushPin, "Show pinned message", tint = scheme.onSurfaceVariant)
                }
            }
            expandedEvent?.let { ev ->
                Box(Modifier.align(Alignment.TopCenter).padding(top = 4.dp)) {
                    EventCard(ev, ctx, onClick = { expandedEvent = null }, onUrl = onOpenUrl, onPlayTts = { graph.ttsPlayer.toggle(it) })
                    if (me?.isModerator == true) {
                        Text(
                            "Remove Event",
                            color = LocalChatPalette.current.error,
                            fontSize = 12.sp,
                            modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                                .clickable(role = Role.Button) { chat.removeEvent(ev.uuid); expandedEvent = null }
                                .padding(horizontal = 8.dp, vertical = 12.dp),
                        )
                    }
                }
            }
            // What's narrowing chat right now, each with its own way back to everything
            Column(Modifier.align(Alignment.TopStart)) {
                focused.forEach { nick ->
                    FilterChipOverlay("Focusing $nick", "Stop focusing $nick") { focused = focused - nick }
                }
                if (watchingFocus) FilterChipOverlay("Only people watching this stream", "Show everyone") { chat.setWatchingOnly(false) }
            }
            if (!atBottom && (filtering || !follow)) {
                NewMessagesPill(
                    unseen,
                    onClick = {
                        if (!filtering) follow = true
                        scope.launch { listState.scrollToItem(0) }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
                )
            }
        }

        if (status != ConnectionStatus.Connected) {
            val connecting = status == ConnectionStatus.Connecting
            HorizontalDivider(color = scheme.outlineVariant)
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(scheme.surfaceContainer)
                    .clickable(role = Role.Button, onClickLabel = "Reconnect") { chat.reconnect() }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (connecting) Icons.Filled.Sync else Icons.Filled.WifiOff,
                    null,
                    tint = if (connecting) scheme.onSurfaceVariant else LocalChatPalette.current.error,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (connecting) "Connecting…" else "Disconnected — tap to reconnect",
                    color = if (connecting) scheme.onSurfaceVariant else scheme.onSurface,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                )
                if (!connecting) {
                    Icon(
                        Icons.Filled.Refresh,
                        null,
                        tint = scheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        Autocomplete(
            input = input,
            chat = chat,
            onPick = { input = it },
        )
        val recallHistory: (Int) -> Unit = { step ->
            if (sentHistory.isNotEmpty()) {
                if (historyIndex == -1 && step > 0) draftBeforeHistory = input.text
                val nextIdx = (historyIndex + step).coerceIn(-1, sentHistory.lastIndex)
                historyIndex = nextIdx
                val recalled = if (nextIdx == -1) draftBeforeHistory else sentHistory[nextIdx]
                input = TextFieldValue(recalled, TextRange(recalled.length))
            }
        }
        ChatInput(
            value = input,
            onValueChange = {
                input = it
                historyIndex = -1
            },
            chat = chat,
            settings = settings,
            emotesOpen = showEmotes,
            hasHistory = sentHistory.isNotEmpty(),
            onRecallUp = { recallHistory(+1) },
            onRecallDown = { recallHistory(-1) },
            focusRequester = focusRequester,
            onInputFocused = { if (showEmotes) showEmotes = false },
            onToggleEmotes = {
                if (showEmotes) {
                    focusInput()
                } else {
                    focusManager.clearFocus(force = true)
                    keyboard?.hide()
                    showEmotes = true
                }
            },
            onSend = {
                val text = input.text
                follow = true
                historyIndex = -1
                draftBeforeHistory = ""
                // The Whispers screen comes up over chat: the keyboard mustn't stay up over it
                if (opensWhispers(text)) {
                    focusManager.clearFocus(force = true)
                    keyboard?.hide()
                }
                // Only cleared once it's gone: a failed send keeps what you typed
                scope.launch { if (chat.submit(text) && input.text == text) input = TextFieldValue("") }
            },
            onLogin = onLogin,
        )
        if (showEmotes) {
            val trayHeight = if (imeVisible) {
                (chatHeightDp * 0.45f).coerceIn(120.dp, 180.dp)
            } else {
                (chatHeightDp * 0.46f).coerceIn(150.dp, 250.dp)
            }
            InlineEmotePanel(
                emotes = emotes.byPrefix.values.toList(),
                me = me,
                scale = 1f,
                animate = settings.animateEmotes,
                recent = settings.recentEmotes,
                favorites = settings.favoriteEmotes,
                onPick = { prefix ->
                    input = insertEmoteText(input, prefix)
                    graph.settings.launchUpdate(graph.scope) { it.withRecentEmote(prefix) }
                },
                onToggleFavorite = { prefix ->
                    graph.settings.launchUpdate(graph.scope) { it.toggleFavoriteEmote(prefix) }
                },
                onDismiss = { showEmotes = false },
                modifier = Modifier.height(trayHeight),
            )
        }
    }

    lightboxUrl?.let { img ->
        // A window of its own over the whole screen: drawn in place, the chat pager would put it beside
        // the page, off-screen
        Dialog(
            onDismissRequest = { lightboxUrl = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            ImageLightboxOverlay(url = img, onOpenExternal = onOpenUrl, onDismiss = { lightboxUrl = null })
        }
    }

    if (showUsers) {
        val users by chat.users.collectAsStateWithLifecycle()
        UserListSheet(
            users = users.values.toList(),
            flairs = flairs,
            canWhisper = me != null,
            onUser = { userSheet = it; showUsers = false },
            onWhisper = { nick ->
                val text = "/whisper $nick ${input.text}"
                input = TextFieldValue(text, TextRange(text.length))
                showUsers = false
                focusInput()
            },
            onDismiss = { showUsers = false },
        )
    }
    messageMenu?.let { line ->
        MessageMenuSheet(
            line = line,
            me = me,
            spotlit = line.hash.isNotEmpty() && line.hash in spotlights,
            onReply = {
                if (line.whisper) {
                    replyPrivately(line.user.nick)
                } else {
                    val text = input.text.trimEnd().let { if (it.isEmpty()) "" else "$it " } + "${line.user.nick} "
                    input = TextFieldValue(text, TextRange(text.length))
                    focusInput()
                }
            },
            onUser = { userSheet = line.user.nick },
            onSpotlight = { chat.spotlight(line) },
            onRemoveSpotlight = { chat.removeSpotlight(line.hash) },
            onDismiss = { messageMenu = null },
        )
    }
    userSheet?.let { nick ->
        val key = nick.lowercase()
        val isFocused = key in focused
        UserInfoSheet(
            nick = nick,
            chat = chat,
            settings = settings,
            flairs = flairs,
            ctx = ctx,
            inlineContent = inlineContent,
            actions = actions,
            onDismiss = { userSheet = null },
            isFocused = isFocused,
            onFocus = {
                focused = if (isFocused) focused - key else (focused + key).distinct()
                userSheet = null
            },
            onMention = {
                val text = input.text.trimEnd().let { if (it.isEmpty()) "" else "$it " } + "$nick "
                input = TextFieldValue(text, TextRange(text.length))
                userSheet = null
                focusInput()
            },
            onWhisper = { chat.openWhisper(nick); userSheet = null; onWhispers() },
            onOpenEmbed = { onOpenEmbed(it); userSheet = null },
            onOpenUrl = onOpenUrl,
        )
    }
}

@Composable
private fun ChatSearchBar(
    query: String,
    onQuery: (String) -> Unit,
    filter: ChatQuickFilter,
    onFilter: (ChatQuickFilter) -> Unit,
    onClose: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val fieldFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    Column(Modifier.fillMaxWidth().background(scheme.surfaceContainerLow).padding(horizontal = 8.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(scheme.surfaceContainerHigh)
                    // The whole pill, hint and icon included, puts the cursor in the field
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        runCatching { fieldFocus.requestFocus() }
                        keyboard?.show()
                    }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Search, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text("Search chat buffer", color = scheme.onSurfaceVariant, fontSize = 13.sp, maxLines = 1)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQuery,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface, fontSize = 13.sp),
                        cursorBrush = SolidColor(scheme.primary),
                        modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus),
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQuery("") }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Filled.Close, "Clear search", tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    }
                }
            }
            IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.Close, "Close search", tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ChatQuickFilter.entries.forEach { f ->
                FilterChip(selected = filter == f, onClick = { onFilter(f) }, label = { Text(f.label, fontSize = 12.sp) })
            }
        }
    }
}

private data class Unseen(val count: Int, val mentions: Int)

/** "12 new · 2 mentions": what arrived below while you were reading; tap to jump back down. */
@Composable
private fun NewMessagesPill(unseen: Unseen, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalChatPalette.current
    val text = buildAnnotatedString {
        if (unseen.count == 0) {
            append("Back to the latest")
        } else {
            append("${unseen.count} new")
            if (unseen.mentions > 0) {
                append(" · ")
                withStyle(SpanStyle(color = palette.link, fontWeight = FontWeight.Bold)) {
                    append("${unseen.mentions} mention${if (unseen.mentions == 1) "" else "s"}")
                }
            }
        }
    }
    Row(
        modifier
            .heightIn(min = 40.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(20.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClickLabel = "Scroll to the latest messages", onClick = onClick)
            .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = palette.bright, fontSize = 13.sp)
        Icon(Icons.Filled.KeyboardArrowDown, null, tint = palette.bright)
    }
}

@Composable
private fun ChatInput(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    chat: ChatRepository,
    settings: AppSettings,
    emotesOpen: Boolean,
    hasHistory: Boolean,
    onRecallUp: () -> Unit,
    onRecallDown: () -> Unit,
    focusRequester: FocusRequester,
    onInputFocused: () -> Unit,
    onToggleEmotes: () -> Unit,
    onSend: () -> Unit,
    onLogin: () -> Unit,
) {
    val me by chat.me.collectAsStateWithLifecycle()
    val muteEnds by chat.muteEndsAt.collectAsStateWithLifecycle()
    val subOnly by chat.subOnly.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(muteEnds) {
        while (muteEnds != null && now < muteEnds!!) {
            delay(1_000)
            now = System.currentTimeMillis()
        }
    }
    val muted = muteEnds?.let { it > now } == true
    val placeholder = when {
        me == null -> "Log in to chat"
        muted -> "Muted — chat again ${ChatRepository.inDuration(muteEnds!! - now)}"
        else -> "Message as ${me!!.nick}…"
    }
    val subLocked = subOnly > 0 && me?.isPrivileged != true && (me?.subTier ?: 0) < subOnly
    val scheme = MaterialTheme.colorScheme
    val palette = LocalChatPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(scheme.surfaceContainerLow)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .heightIn(min = 40.dp, max = 112.dp)
                .background(scheme.surfaceContainerHigh, RoundedCornerShape(20.dp))
                .padding(start = 2.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onToggleEmotes,
                modifier = Modifier.size(38.dp),
            ) {
                Icon(
                    if (emotesOpen) Icons.Filled.Keyboard else Icons.Filled.EmojiEmotions,
                    if (emotesOpen) "Show keyboard" else "Emotes",
                    tint = if (emotesOpen) scheme.primary else scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            if (subLocked) {
                Icon(
                    Icons.Filled.Lock,
                    "Subscriber-only mode",
                    tint = palette.spotlight,
                    modifier = Modifier.padding(end = 6.dp).size(16.dp),
                )
            }
            Box(
                Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.text.isEmpty()) {
                    Text(
                        placeholder,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 14.sp,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    // No auto-capitals: a lowercase emote (monkaS, catJAM) as the first word would stop being an emote
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Send),
                    // Signed out, sending keeps the text for after you sign in and opens the login
                    keyboardActions = KeyboardActions(onSend = { if (value.text.isBlank() && me == null) onLogin() else onSend() }),
                    maxLines = 4,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = palette.bright,
                        fontSize = (14 * settings.chatFontScale).sp,
                    ),
                    cursorBrush = SolidColor(scheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { if (it.isFocused) onInputFocused() }
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown) {
                                when (event.key) {
                                    Key.DirectionUp -> { onRecallUp(); true }
                                    Key.DirectionDown -> { onRecallDown(); true }
                                    else -> false
                                }
                            } else false
                        },
                )
            }
            if (hasHistory && value.text.isEmpty() && me != null) {
                IconButton(onClick = onRecallUp, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.History, "Recall last message", tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }
            if (value.text.length > 400) {
                Text(
                    "${value.text.length}/512",
                    fontSize = 11.sp,
                    color = if (value.text.length > 512) palette.error else scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
        Spacer(Modifier.width(4.dp))
        if (me == null) {
            // Signed out, the way forward is logging in; anything typed is kept for afterwards
            TextButton(
                onClick = { if (value.text.isBlank()) onLogin() else onSend() },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.height(38.dp),
            ) { Text("Log in") }
        } else {
            val ready = value.text.isNotBlank()
            IconButton(
                onClick = onSend,
                enabled = ready,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Send,
                    "Send",
                    tint = if (ready) scheme.primary else LocalContentColor.current.copy(alpha = 0.45f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** Tab-completion strip: emotes first, then recently-seen users, then commands. */
@Composable
private fun Autocomplete(input: TextFieldValue, chat: ChatRepository, onPick: (TextFieldValue) -> Unit) {
    val emotes by chat.assets.emotes.collectAsStateWithLifecycle()
    val me by chat.me.collectAsStateWithLifecycle()
    val text = input.text
    val caret = input.selection.end.coerceIn(0, text.length)
    val start = completionStart(text, caret)
    val word = if (caret > start) text.substring(start, caret) else ""
    // The user list is read when the word changes rather than watched: it changes all the time
    val suggestions = remember(word, emotes, me) {
        if (word.isEmpty()) return@remember emptyList()
        val users = chat.users.value
        val usersOnly = word.startsWith("@") || word.startsWith(">")
        val needle = word.trimStart('@', '>').lowercase()
        val out = mutableListOf<String>()
        if (word.startsWith("/") && start == 0) {
            val cmds = ChatRepository.USER_COMMANDS + if (me?.isModerator == true) ChatRepository.MOD_COMMANDS else emptyList()
            cmds.filter { it.startsWith(needle.removePrefix("/")) }.take(20).mapTo(out) { "/$it" }
            return@remember out
        }
        if (!usersOnly && needle.isNotEmpty()) {
            emotes.byPrefix.values.filter { it.prefix.lowercase().startsWith(needle) && (me?.canUse(it) ?: (it.minimumSubTier == 0)) }
                .sortedBy { it.prefix.length }.take(12).mapTo(out) { it.prefix }
        }
        if (needle.length >= 1) {
            users.values.filter { it.key.startsWith(needle) }
                .map { it to chat.lastSeen(it.key) }
                .sortedByDescending { it.second }
                .take(20 - out.size.coerceAtMost(20))
                .mapTo(out) { (if (word.startsWith("@")) "@" else "") + it.first.nick }
        }
        out.distinct().take(20)
    }
    if (suggestions.isEmpty() || (suggestions.size == 1 && suggestions[0] == word)) return
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        suggestions.forEach { s ->
            val emote = emotes.byPrefix[s]
            Row(
                Modifier.heightIn(min = 34.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable(role = Role.Button) {
                    onPick(applyCompletion(input, s))
                }.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (emote != null) {
                    EmoteImage(emote, 0.7f, animate = false, tapToReplay = false)
                    Spacer(Modifier.width(4.dp))
                }
                Text(s, color = LocalChatPalette.current.bright, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun EventBar(events: List<PaidEvent>, onClick: (PaidEvent) -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val visible = LocalPanelsVisible.current
    LaunchedEffect(visible, lifecycle) {
        if (visible) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                delay(1_000)
            }
        }
    }
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow).horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val full = MaterialTheme.colorScheme.surfaceContainerHighest
        val spent = MaterialTheme.colorScheme.surfaceContainer
        val palette = LocalChatPalette.current
        events.forEach { ev ->
            // The tier colour marks the chip (border and dot); the name is in chat's own readable colour,
            // since some tier colours vanish on a light background
            val color = accentOn(eventColor(ev, palette), full)
            val total = (ev.expiresAt - ev.timestamp).coerceAtLeast(1)
            val left = ((ev.expiresAt - now).toFloat() / total).coerceIn(0f, 1f)
            Row(
                Modifier
                    .minimumInteractiveComponentSize()
                    .border(1.dp, color, RoundedCornerShape(12.dp))
                    .background(
                        androidx.compose.ui.graphics.Brush.horizontalGradient(0f to full, left to full, left to spent, 1f to spent),
                        RoundedCornerShape(12.dp),
                    )
                    .clickable(role = Role.Button) { onClick(ev) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(8.dp).background(color, CircleShape))
                Spacer(Modifier.width(6.dp))
                Text(ev.user?.nick ?: ev.title.substringBefore(' '), color = palette.bright, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/**
 * The pinned message as one line above chat, taking its own space instead of covering messages; the
 * arrow opens the whole message.
 */
@Composable
private fun PinnedStrip(
    uuid: String,
    nick: String,
    text: String,
    canUnpin: Boolean,
    ctx: LineContext,
    inline: Map<String, androidx.compose.foundation.text.InlineTextContent>,
    actions: LineActions,
    forceCompact: Boolean = false,
    onDismiss: () -> Unit,
    onUnpin: () -> Unit,
) {
    val graph = (LocalContext.current.applicationContext as TinyscreenApp).graph
    val formatted = remember(text) { graph.chat.formatter.format(text, null) }
    var expandedState by rememberSaveable(uuid) { mutableStateOf(false) }
    val expanded = expandedState && !forceCompact
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(start = 8.dp),
        verticalAlignment = if (expanded) Alignment.Top else Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.PushPin, "Pinned message", tint = muted, modifier = Modifier.padding(top = if (expanded) 16.dp else 0.dp).size(16.dp))
        val line = ChatLine.User(0, 0, io.github.jordanwoodson.tinyscreen.chat.ChatUser(nick = nick), text, formatted.segments,
            false, false, false, formatted.linkTag, emptySet(), "")
        Column(Modifier.weight(1f).padding(vertical = if (expanded) 8.dp else 0.dp)) {
            Box(Modifier.heightIn(max = 160.dp).then(if (expanded) Modifier.verticalScroll(rememberScrollState()) else Modifier)) {
                ChatLineView(line, ctx.copy(showTime = false, focused = emptySet(), me = null), actions, inline, maxLines = if (expanded) Int.MAX_VALUE else 1)
            }
            if (expanded && canUnpin) {
                TextButton(onClick = onUnpin) { Text("Unpin for everyone", color = LocalChatPalette.current.error) }
            }
        }
        if (!forceCompact) {
            IconButton(onClick = { expandedState = !expandedState }) {
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    if (expanded) "Collapse pinned message" else "Show the whole pinned message",
                    tint = muted,
                )
            }
        }
        IconButton(onClick = onDismiss) {
            Icon(Icons.Filled.Close, "Hide pinned message", tint = muted, modifier = Modifier.size(18.dp))
        }
    }
}

/** A filter that's on, over the top of chat: tap to turn it off. */
@Composable
private fun FilterChipOverlay(label: String, offLabel: String, onOff: () -> Unit) {
    val palette = LocalChatPalette.current
    Row(
        Modifier
            .padding(start = 6.dp, top = 6.dp)
            .heightIn(min = 36.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClickLabel = offLabel, onClick = onOff)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = palette.bright, fontSize = 12.sp)
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Filled.Close, null, tint = palette.bright, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun PollPanel(
    poll: PollState,
    onVote: (Int) -> Unit,
    onClose: () -> Unit,
    fontSize: androidx.compose.ui.unit.TextUnit,
    maxOptionsHeight: Dp = 200.dp,
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(poll.startMs, poll.ended) {
        while (!poll.ended) {
            delay(250)
            now = System.currentTimeMillis()
        }
    }
    val elapsed = (now + poll.serverOffsetMs - poll.startMs).coerceAtLeast(0)
    val remaining = (1f - elapsed.toFloat() / poll.durationMs.coerceAtLeast(1)).coerceIn(0f, 1f)
    val hideCounts = poll.hidden && !poll.ended
    val winner = if (poll.ended && poll.totalVotes > 0) poll.totals.indices.maxByOrNull { poll.totals[it] } else null
    var collapsed by rememberSaveable(poll.startMs) { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val palette = LocalChatPalette.current
    Column(Modifier.fillMaxWidth().background(scheme.surfaceContainer).padding(start = 10.dp, bottom = if (collapsed) 4.dp else 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                poll.question,
                color = palette.bright,
                fontWeight = FontWeight.Bold,
                fontSize = fontSize,
                maxLines = if (collapsed) 1 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).clickable { collapsed = !collapsed },
            )
            IconButton(onClick = { collapsed = !collapsed }) {
                Icon(
                    if (collapsed) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                    if (collapsed) "Expand poll" else "Collapse poll",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, "Hide poll", tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
        if (collapsed) return
        Text(
            if (poll.ended) "Poll ended! ${poll.totalVotes} votes cast." else buildString {
                if (poll.hidden) append("Hidden ")
                append(if (poll.weighted) "Sub-weighted poll" else "Poll")
                append(" started by ${poll.startedBy} for ${poll.durationMs / 1000} seconds.")
                if (!hideCounts) append("  ·  ${poll.totalVotes} votes") else append("  ·  Results hidden until poll ends")
            },
            color = scheme.onSurfaceVariant,
            fontSize = 12.sp,
            modifier = Modifier.padding(end = 10.dp),
        )
        if (!poll.ended) {
            Box(Modifier.padding(top = 6.dp, bottom = 6.dp, end = 10.dp).fillMaxWidth().height(3.dp).background(scheme.surfaceContainerHighest)) {
                Box(Modifier.fillMaxWidth(remaining).height(3.dp).background(MaterialTheme.colorScheme.primary))
            }
        }
        Column(Modifier.padding(end = 10.dp).heightIn(max = maxOptionsHeight).verticalScroll(rememberScrollState())) {
            poll.options.forEachIndexed { i, option ->
                val votes = poll.totals.getOrElse(i) { 0 }
                val pct = if (!hideCounts && poll.totalVotes > 0) (votes.toFloat() / poll.totalVotes).coerceIn(0f, 1f) else 0f
                val mine = poll.myVote == i + 1
                Box(
                    Modifier
                        .padding(vertical = 3.dp)
                        .fillMaxWidth()
                        .background(if (mine) scheme.surfaceContainerHighest else scheme.surfaceContainerHigh, RoundedCornerShape(6.dp))
                        .clickable(enabled = poll.canVote && !poll.ended, role = Role.Button, onClickLabel = "Vote for option ${i + 1}") { onVote(i + 1) },
                ) {
                    if (!hideCounts) {
                        Box(
                            Modifier.fillMaxWidth(pct).height(40.dp).background(
                                if (winner == i) palette.pollWinner else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                RoundedCornerShape(6.dp),
                            ),
                        )
                    }
                    Row(Modifier.padding(horizontal = 8.dp).height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(20.dp).background(scheme.surfaceContainerHighest, CircleShape), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", color = palette.bright, fontSize = 11.sp)
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(option, color = palette.bright, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!hideCounts) {
                            Text("${(pct * 100).toInt()}% ($votes votes)", color = scheme.onSurfaceVariant, fontSize = 12.sp)
                        } else if (mine) {
                            Text("Voted", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}

private val OPEN_COMMAND = Regex("^/(open|o)\\s+\\S", RegexOption.IGNORE_CASE)

/** `/open nick` (or `/o nick`): chat brings the Whispers screen up on that conversation. */
internal fun opensWhispers(input: String): Boolean = OPEN_COMMAND.containsMatchIn(input.trim())
