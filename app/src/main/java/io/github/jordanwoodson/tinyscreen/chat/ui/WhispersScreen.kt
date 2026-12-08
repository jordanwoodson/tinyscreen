package io.github.jordanwoodson.tinyscreen.chat.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.jordanwoodson.tinyscreen.TinyscreenApp
import io.github.jordanwoodson.tinyscreen.chat.ChatLine
import io.github.jordanwoodson.tinyscreen.chat.ChatUser
import io.github.jordanwoodson.tinyscreen.chat.ConnectionStatus
import io.github.jordanwoodson.tinyscreen.chat.WhisperState
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.ui.fromNow
import io.github.jordanwoodson.tinyscreen.ui.readableWidth
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhispersScreen(
    inPip: Boolean,
    onBack: () -> Unit,
    onLogin: () -> Unit,
    onOpenEmbed: (Embed) -> Unit = {},
    onOpenUrl: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val graph = (context.applicationContext as TinyscreenApp).graph
    val chat = graph.chat
    val settings by graph.settings.settings.collectAsState()
    val status by chat.status.collectAsState()
    val emotes by chat.assets.emotes.collectAsState()
    val flairs by chat.assets.flairs.collectAsState()
    val open by chat.openConversation.collectAsState()
    val conversations by chat.conversations.collectAsState()
    val search by chat.conversationSearch.collectAsState()
    val me by chat.me.collectAsState()
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    var query by remember(me?.key) { mutableStateOf("") }
    var newWhisper by remember(me?.key) { mutableStateOf(false) }
    var lightboxUrl by remember { mutableStateOf<String?>(null) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(open, me?.key, inPip, lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            chat.setVisibleConversation(open.takeIf { !inPip && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) })
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            chat.setVisibleConversation(null)
        }
    }
    LaunchedEffect(me?.key) { chat.refreshWhispers() }
    LaunchedEffect(me?.key, query) {
        delay(300)
        chat.searchConversations(query)
    }

    val back = { if (open != null) chat.openWhisper(null) else onBack() }
    BackHandler(enabled = open != null) { chat.openWhisper(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(open ?: "Whispers", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    if (me != null && open == null) {
                        IconButton(onClick = { newWhisper = true }) { Icon(Icons.Filled.Edit, "New whisper") }
                    }
                },
            )
        },
    ) { padding ->
        if (me == null) {
            Column(
                Modifier.fillMaxSize().padding(padding),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Log in to read and send whispers.")
                Button(onClick = onLogin) { Text("Log in") }
            }
            return@Scaffold
        }
        val nick = open
        if (nick == null) {
            // The server's results once they're in for this query; until then, the names that match
            val trimmed = query.trim()
            val found = search
            val shown = when {
                trimmed.isEmpty() -> conversations
                found != null && found.query == trimmed -> found.results
                else -> conversations.filter { it.username.contains(trimmed, ignoreCase = true) }
            }
            Column(Modifier.fillMaxSize().padding(padding).readableWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    placeholder = { Text("Search conversations") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
                if (shown.isEmpty()) {
                    Text(
                        if (query.isBlank()) "No conversations yet. Start one with the pencil above." else "No conversations match \"$query\".",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LazyColumn(Modifier.fillMaxSize()) {
                    items(shown, key = { it.username }) { c ->
                        ListItem(
                            headlineContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(c.username, fontWeight = if (c.unread > 0) FontWeight.Bold else FontWeight.Normal)
                                    if (c.unread > 0) {
                                        Spacer(Modifier.size(6.dp))
                                        Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                                        Text("  ${c.unread} new", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            },
                            supportingContent = {
                                Text(
                                    (if (c.lastMessageFromMe) "You: " else "") + c.lastMessage,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            trailingContent = { Text(fromNow(Instant.ofEpochMilli(c.timestamp)), style = MaterialTheme.typography.labelSmall) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { chat.openWhisper(c.username) },
                        )
                    }
                }
            }
        } else {
            val messages by chat.conversationMessages.collectAsState()
            val notice by chat.whisperNotice.collectAsState()
            val loadFailed by chat.conversationLoadFailed.collectAsState()
            // Unsent text survives closing the conversation, for the session
            var draft by remember(me?.key, nick) {
                val saved = chat.whisperDraft(nick)
                mutableStateOf(TextFieldValue(saved, TextRange(saved.length)))
            }
            val setDraft: (TextFieldValue) -> Unit = {
                draft = it
                chat.setWhisperDraft(nick, it.text)
            }
            var showEmotes by remember(nick) { mutableStateOf(false) }
            // Back closes the emote tray before the conversation
            BackHandler(enabled = showEmotes) { showEmotes = false }
            val composerFocus = remember { FocusRequester() }
            val listState = remember(nick) { LazyListState() }
            /** Messages that arrived below while reading further up. */
            var unseen by remember(nick) { mutableIntStateOf(0) }
            var laidOut by remember(nick) { mutableIntStateOf(0) }
            val locale = LocalConfiguration.current.locales[0]
            val timeFormat = remember(locale) {
                val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else android.text.format.DateFormat.getBestDateTimePattern(locale, "hm")
                SimpleDateFormat(pattern, locale)
            }
            val msgTimeFormat = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
            val scale = settings.chatFontScale
            val inlineContent = rememberInlineContent(emotes.byPrefix.values, flairs.values, scale, settings.animateEmotes)
            val lineCtx = LineContext(
                me = me,
                flairs = flairs,
                fontSize = (13.5f * scale).sp,
                emoteScale = scale,
                showTime = false,
                timeFormat = timeFormat,
                hideFlairs = true,
                animate = settings.animateEmotes,
                greentext = settings.greentext,
                formatEmbeds = settings.formatEmbedLinks,
                tags = emptyMap(),
                spotlights = emptySet(),
            )
            val lineActions = remember(onOpenEmbed, onOpenUrl) {
                LineActions(
                    onUser = {},
                    onEmbed = { onBack(); onOpenEmbed(it) },
                    onUrl = onOpenUrl,
                    onReveal = {},
                    onEvent = {},
                    onImage = { lightboxUrl = it },
                )
            }
            LaunchedEffect(nick, messages.size) {
                val before = laidOut
                val count = messages.size
                laidOut = count
                if (count <= before) return@LaunchedEffect
                // Opening a conversation starts at its newest message, without scrolling through it
                if (before == 0) {
                    listState.scrollToItem(count - 1)
                    unseen = 0
                    return@LaunchedEffect
                }
                val lastSeen = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                val wasAtBottom = lastSeen >= before - 1
                val sentByMe = messages.last().from.equals(me?.nick, ignoreCase = true)
                if (wasAtBottom || sentByMe) {
                    if (count - before > 3) listState.scrollToItem(count - 1) else listState.animateScrollToItem(count - 1)
                    unseen = 0
                } else {
                    unseen += count - before
                }
            }
            LaunchedEffect(listState) {
                snapshotFlow { listState.canScrollForward }.collect { if (!it) unseen = 0 }
            }
            // The Scaffold's bottom padding is the navigation bar, which the keyboard covers
            Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding().readableWidth()) {
                if (settings.webChat && status != ConnectionStatus.Connected) {
                    Row(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Web chat is on, so the whisper socket isn't connected.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { chat.start() }) { Text("Connect") }
                    }
                }
                if (loadFailed) {
                    Row(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Couldn't load this conversation.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { chat.retryConversation() }) { Text("Retry") }
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(12.dp)) {
                        itemsIndexed(messages, key = { idx, m -> m.id?.let { "id:$it" } ?: "local:${m.timestamp}:$idx" }) { _, m ->
                            val mine = m.from.equals(me?.nick, ignoreCase = true)
                            val sender = remember(m.from, mine, me) {
                                val self = me
                                if (mine && self != null) self else chat.users.value[m.from.lowercase()] ?: ChatUser(nick = m.from)
                            }
                            val formattedLine = remember(m.text, sender, emotes) {
                                val f = chat.formatter.format(m.text, sender)
                                ChatLine.User(0, m.timestamp, sender, m.text, f.segments, f.action, f.greentext, f.sus, f.linkTag, f.mentions, "")
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                                Column(
                                    Modifier
                                        .padding(vertical = 3.dp)
                                        .widthIn(max = 310.dp)
                                        .background(
                                            if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                            RoundedCornerShape(14.dp),
                                        )
                                        .padding(horizontal = 4.dp, vertical = 6.dp),
                                ) {
                                    val waiting = m.state == WhisperState.Sending || m.state == WhisperState.Unconfirmed
                                    Box(Modifier.alpha(if (waiting) 0.6f else 1f)) {
                                        ChatLineView(formattedLine, lineCtx, lineActions, inlineContent, bare = true)
                                    }
                                    Text(
                                        when (m.state) {
                                            WhisperState.Sending -> "Sending…"
                                            WhisperState.Unconfirmed -> "Connection lost, checking if it was sent…"
                                            WhisperState.Failed -> "Not sent: ${m.error ?: "unknown error"}"
                                            WhisperState.Sent -> msgTimeFormat.format(Date(m.timestamp))
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (m.state == WhisperState.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                    )
                                    if (m.state == WhisperState.Failed && mine) {
                                        TextButton(
                                            onClick = { scope.launch { chat.retryWhisper(m) } },
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                        ) { Text("Retry") }
                                    }
                                }
                            }
                        }
                    }
                    if (unseen > 0) {
                        NewWhispersPill(
                            count = unseen,
                            onClick = { scope.launch { listState.animateScrollToItem(messages.lastIndex.coerceAtLeast(0)) } },
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
                        )
                    }
                }
                notice?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        if (showEmotes) {
                            showEmotes = false
                            composerFocus.requestFocus()
                            keyboard?.show()
                        } else {
                            showEmotes = true
                            keyboard?.hide()
                        }
                    }) {
                        Icon(
                            if (showEmotes) Icons.Filled.Keyboard else Icons.Filled.EmojiEmotions,
                            if (showEmotes) "Show keyboard" else "Emotes",
                        )
                    }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = setDraft,
                        placeholder = { Text("Whisper $nick") },
                        maxLines = 4,
                        modifier = Modifier.weight(1f).focusRequester(composerFocus),
                    )
                    IconButton(
                        enabled = draft.text.isNotBlank(),
                        onClick = {
                            val text = draft.text
                            // Cleared only once it's on its way
                            scope.launch { if (chat.submitWhisper(nick, text) && draft.text == text) setDraft(TextFieldValue("")) }
                        },
                    ) { Icon(Icons.AutoMirrored.Filled.Send, "Send") }
                }
                if (showEmotes) {
                    InlineEmotePanel(
                        emotes = emotes.byPrefix.values.toList(),
                        me = me,
                        scale = 1f,
                        animate = settings.animateEmotes,
                        recent = settings.recentEmotes,
                        favorites = settings.favoriteEmotes,
                        onPick = { prefix ->
                            setDraft(insertEmoteText(draft, prefix))
                            graph.settings.launchUpdate(graph.scope) { it.withRecentEmote(prefix) }
                        },
                        onToggleFavorite = { prefix ->
                            graph.settings.launchUpdate(graph.scope) { it.toggleFavoriteEmote(prefix) }
                        },
                        onDismiss = { showEmotes = false },
                        modifier = Modifier.height(220.dp),
                    )
                }
            }
            lightboxUrl?.let { img ->
                // Full screen in a window of its own, as in the live chat, not inside the conversation
                Dialog(
                    onDismissRequest = { lightboxUrl = null },
                    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
                ) {
                    ImageLightboxOverlay(url = img, onOpenExternal = onOpenUrl, onDismiss = { lightboxUrl = null })
                }
            }
        }
    }
    if (newWhisper && me != null) {
        var nick by remember { mutableStateOf("") }
        val start = {
            if (nick.isNotBlank()) {
                chat.openWhisper(nick.trim())
                newWhisper = false
            }
        }
        AlertDialog(
            onDismissRequest = { newWhisper = false },
            title = { Text("New whisper") },
            text = {
                OutlinedTextField(
                    value = nick,
                    onValueChange = { nick = it.trim() },
                    label = { Text("Username") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { start() }),
                )
            },
            confirmButton = { TextButton(enabled = nick.isNotBlank(), onClick = start) { Text("Start") } },
            dismissButton = { TextButton(onClick = { newWhisper = false }) { Text("Cancel") } },
        )
    }
}

/** "3 new": whispers that arrived below while reading further up; tap to jump down. */
@Composable
private fun NewWhispersPill(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier
            .heightIn(min = 40.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(role = Role.Button, onClickLabel = "Scroll to the latest messages", onClick = onClick)
            .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$count new", color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp)
        Icon(Icons.Filled.KeyboardArrowDown, null, tint = MaterialTheme.colorScheme.onSurface)
    }
}
