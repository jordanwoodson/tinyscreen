package io.github.jordanwoodson.tinyscreen.chat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jordanwoodson.tinyscreen.TinyscreenApp
import io.github.jordanwoodson.tinyscreen.chat.ChatLine
import io.github.jordanwoodson.tinyscreen.chat.ChatRepository
import io.github.jordanwoodson.tinyscreen.chat.ConnectionStatus
import io.github.jordanwoodson.tinyscreen.chat.PaidEvent
import io.github.jordanwoodson.tinyscreen.chat.PollState
import io.github.jordanwoodson.tinyscreen.settings.AppSettings
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.ui.LocalPanelsVisible
import java.text.SimpleDateFormat
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

/** From this width chat's buttons fit beside its input. */
private val WIDE_CHAT = 480.dp

@Composable
fun NativeChat(
    settings: AppSettings,
    onOpenEmbed: (Embed) -> Unit,
    onOpenUrl: (String) -> Unit,
    onLogin: () -> Unit,
    onWhispers: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val graph = (LocalContext.current.applicationContext as TinyscreenApp).graph
    val chat = graph.chat
    var inViewport by remember { mutableStateOf(false) }
    val visible = inViewport && LocalPanelsVisible.current
    val displayRows = remember(visible) { if (visible) chat.rows else emptyFlow() }
    val rows by displayRows.collectAsStateWithLifecycle(initialValue = emptyList())
    val me by chat.me.collectAsStateWithLifecycle()
    val emotes by chat.assets.emotes.collectAsStateWithLifecycle()
    val flairs by chat.assets.flairs.collectAsStateWithLifecycle()
    val spotlights by chat.spotlights.collectAsStateWithLifecycle()
    val pinned by chat.pinned.collectAsStateWithLifecycle()
    val dismissed by chat.dismissedPins.collectAsStateWithLifecycle()
    val poll by chat.poll.collectAsStateWithLifecycle()
    val events by chat.events.collectAsStateWithLifecycle()
    val unread by chat.unreadWhispers.collectAsStateWithLifecycle()
    val status by chat.status.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var input by remember { mutableStateOf(TextFieldValue("")) }
    var focused by rememberSaveable { mutableStateOf<String?>(null) }
    val watchingFocus by chat.watchingOnly.collectAsStateWithLifecycle()
    var userSheet by rememberSaveable { mutableStateOf<String?>(null) }
    var showUsers by rememberSaveable { mutableStateOf(false) }
    var showEmotes by rememberSaveable { mutableStateOf(false) }
    var expandedEvent by remember { mutableStateOf<PaidEvent?>(null) }
    var messageMenu by remember(me?.key) { mutableStateOf<ChatLine.User?>(null) }

    LaunchedEffect(Unit) { chat.start() }
    LaunchedEffect(Unit) {
        chat.inputRequests.collect { text -> input = TextFieldValue(text, TextRange(text.length)) }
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
        tags = remember(settings.taggedUsers) { tagColors(settings.taggedUsers) },
        spotlights = spotlights,
        focused = focused,
    )
    val currentOpenEmbed by rememberUpdatedState(onOpenEmbed)
    val currentOpenUrl by rememberUpdatedState(onOpenUrl)
    // One instance for the life of the panel, so rows don't all recompose when a message arrives
    val actions = remember {
        LineActions(
            onUser = { userSheet = it },
            onEmbed = { currentOpenEmbed(it) },
            onUrl = { currentOpenUrl(it) },
            onReveal = chat::reveal,
            onEvent = { expandedEvent = it },
            onMessageMenu = { messageMenu = it },
        )
    }

    val listState = rememberLazyListState()
    var follow by remember { mutableStateOf(true) }
    val atBottom by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 40 } }
    // Rows newer than this arrived after the reader scrolled away from the bottom
    var seenKey by remember { mutableLongStateOf(Long.MAX_VALUE) }
    LaunchedEffect(listState) {
        snapshotFlow { atBottom to listState.isScrollInProgress }.collect { (bottom, scrolling) ->
            val wasFollowing = follow
            if (scrolling) follow = bottom
            if (bottom) follow = true
            if (wasFollowing && !follow) seenKey = rows.firstOrNull()?.key ?: Long.MAX_VALUE
        }
    }
    // While scrolled up chat stops trimming, so what you're reading stays put
    LaunchedEffect(follow) { chat.setPinned(follow) }
    DisposableEffect(Unit) { onDispose { chat.setPinned(true) } }
    LaunchedEffect(rows.firstOrNull()?.key, rows.size) {
        if (follow && rows.isNotEmpty()) listState.scrollToItem(0)
    }
    val unseen by remember {
        derivedStateOf {
            if (follow) return@derivedStateOf Unseen(0, 0)
            val below = minOf(listState.firstVisibleItemIndex, rows.size)
            var count = 0
            var mentions = 0
            for (i in 0 until below) {
                val row = rows[i]
                if (row.key <= seenKey) break
                if (row.line !is ChatLine.Info) count++
                if (row.highlighted) mentions++
            }
            Unseen(count, mentions)
        }
    }

    val scheme = MaterialTheme.colorScheme
    val pin = pinned
    // Under a full-width video on an unfolded screen chat is wide and short: its buttons go beside the
    // input instead of taking a row of their own from the messages
    val density = LocalDensity.current
    var wide by remember { mutableStateOf(false) }
    val emoteAndWhisperButtons: @Composable () -> Unit = {
        IconButton(onClick = { showEmotes = true }) { Icon(Icons.Filled.EmojiEmotions, "Emotes", tint = scheme.onSurfaceVariant) }
        IconButton(onClick = onWhispers) {
            BadgedBox(badge = { if (unread > 0) Badge { Text(if (unread > 99) "99+" else "$unread") } }) {
                Icon(Icons.Filled.Mail, "Whispers", tint = scheme.onSurfaceVariant)
            }
        }
    }
    val filterAndUserButtons: @Composable () -> Unit = {
        // A filter, drawn as one; the chip over chat says what it's doing while it's on
        IconToggleButton(checked = watchingFocus, onCheckedChange = { chat.setWatchingOnly(it) }) {
            Icon(
                Icons.Filled.FilterAlt,
                "Only show people watching the same stream",
                tint = if (watchingFocus) scheme.primary else scheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = { showUsers = true }) { Icon(Icons.Filled.People, "Users", tint = scheme.onSurfaceVariant) }
    }
    Column(
        modifier
            .onVisibilityChanged(minFractionVisible = 0.01f) { inViewport = it }
            .onSizeChanged { wide = it.width >= with(density) { WIDE_CHAT.roundToPx() } }
            .background(scheme.surfaceContainerLowest),
    ) {
        if (events.isNotEmpty()) EventBar(events, onClick = { expandedEvent = if (expandedEvent?.uuid == it.uuid) null else it })
        poll?.let { PollPanel(it, onVote = chat::vote, onClose = chat::dismissPoll, fontSize = ctx.fontSize) }
        if (pin != null && pin.uuid !in dismissed) {
            PinnedStrip(pin.uuid, pin.nick, pin.text, me?.isModerator == true, ctx, inlineContent, actions,
                onDismiss = { chat.dismissPin(pin.uuid) },
                onUnpin = { chat.send("/unpin") })
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp),
            ) {
                items(rows, key = { it.key }, contentType = { it.line::class }) { row ->
                    ChatLineView(row, ctx, actions, inlineContent)
                }
            }
            if (pin != null && pin.uuid in dismissed) {
                IconButton(onClick = { chat.showPin(pin.uuid) }, modifier = Modifier.align(Alignment.TopEnd)) {
                    Icon(Icons.Filled.PushPin, "Show pinned message", tint = scheme.onSurfaceVariant)
                }
            }
            expandedEvent?.let { ev ->
                Box(Modifier.align(Alignment.TopCenter).padding(top = 4.dp)) {
                    EventCard(ev, ctx, onClick = { expandedEvent = null }, onUrl = onOpenUrl)
                    if (me?.isModerator == true) {
                        Text(
                            "Remove Event",
                            color = ChatColors.Error,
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
                focused?.let { nick -> FilterChipOverlay("Focusing $nick", "Stop focusing") { focused = null } }
                if (watchingFocus) FilterChipOverlay("Only people watching this stream", "Show everyone") { chat.setWatchingOnly(false) }
            }
            if (!follow && !atBottom) {
                NewMessagesPill(
                    unseen,
                    onClick = {
                        follow = true
                        scope.launch { listState.scrollToItem(0) }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
                )
            }
        }

        if (status != ConnectionStatus.Connected) {
            Text(
                if (status == ConnectionStatus.Connecting) "Connecting…" else "Disconnected — tap to reconnect",
                color = scheme.onSurfaceVariant,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth().background(scheme.surfaceContainer)
                    .clickable(role = Role.Button, onClickLabel = "Reconnect") { chat.reconnect() }.padding(horizontal = 6.dp, vertical = 10.dp),
            )
        }

        Autocomplete(
            input = input,
            chat = chat,
            onPick = { input = it },
        )
        ChatInput(
            value = input,
            onValueChange = { input = it },
            chat = chat,
            settings = settings,
            onSend = {
                val text = input.text
                follow = true
                // Only cleared once it's gone: a failed send keeps what you typed
                scope.launch { if (chat.submit(text) && input.text == text) input = TextFieldValue("") }
            },
            onLogin = onLogin,
            before = emoteAndWhisperButtons.takeIf { wide },
            after = filterAndUserButtons.takeIf { wide },
        )
        if (!wide) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                emoteAndWhisperButtons()
                Spacer(Modifier.weight(1f))
                filterAndUserButtons()
            }
        }
    }

    if (showEmotes) {
        EmotePickerSheet(
            emotes = emotes.byPrefix.values.toList(),
            me = me,
            scale = 1f,
            animate = settings.animateEmotes,
            draft = input.text,
            recent = settings.recentEmotes,
            onPick = { prefix ->
                val t = input.text
                val text = (if (t.isEmpty() || t.endsWith(" ")) t else "$t ") + prefix + " "
                input = TextFieldValue(text, TextRange(text.length))
                graph.settings.launchUpdate(graph.scope) { it.withRecentEmote(prefix) }
            },
            onDismiss = { showEmotes = false },
        )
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
                val text = input.text.trimEnd().let { if (it.isEmpty()) "" else "$it " } + "${line.user.nick} "
                input = TextFieldValue(text, TextRange(text.length))
            },
            onUser = { userSheet = line.user.nick },
            onSpotlight = { chat.spotlight(line) },
            onRemoveSpotlight = { chat.removeSpotlight(line.hash) },
            onDismiss = { messageMenu = null },
        )
    }
    userSheet?.let { nick ->
        UserInfoSheet(
            nick = nick,
            chat = chat,
            settings = settings,
            flairs = flairs,
            ctx = ctx,
            inlineContent = inlineContent,
            actions = actions,
            onDismiss = { userSheet = null },
            onFocus = { focused = nick.lowercase(); userSheet = null },
            onMention = {
                val text = input.text.trimEnd().let { if (it.isEmpty()) "" else "$it " } + "$nick "
                input = TextFieldValue(text, TextRange(text.length))
                userSheet = null
            },
            onWhisper = { chat.openWhisper(nick); userSheet = null; onWhispers() },
            onOpenEmbed = { onOpenEmbed(it); userSheet = null },
            onOpenUrl = onOpenUrl,
        )
    }
}

private data class Unseen(val count: Int, val mentions: Int)

/** "12 new · 2 mentions": what arrived below while you were reading; tap to jump back down. */
@Composable
private fun NewMessagesPill(unseen: Unseen, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val text = buildAnnotatedString {
        if (unseen.count == 0) {
            append("Back to the latest")
        } else {
            append("${unseen.count} new")
            if (unseen.mentions > 0) {
                append(" · ")
                withStyle(SpanStyle(color = ChatColors.Link, fontWeight = FontWeight.Bold)) {
                    append("${unseen.mentions} mention${if (unseen.mentions == 1) "" else "s"}")
                }
            }
        }
    }
    Row(
        modifier
            .heightIn(min = 48.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(20.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClickLabel = "Scroll to the latest messages", onClick = onClick)
            .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = ChatColors.Bright, fontSize = 13.sp)
        Icon(Icons.Filled.KeyboardArrowDown, null, tint = ChatColors.Bright)
    }
}

@Composable
private fun ChatInput(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    chat: ChatRepository,
    settings: AppSettings,
    onSend: () -> Unit,
    onLogin: () -> Unit,
    /** Chat's buttons, on either side of the field when chat is wide enough to hold them in one row. */
    before: (@Composable () -> Unit)?,
    after: (@Composable () -> Unit)?,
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
        muted -> "Sorry, ${me!!.nick}, you are muted. You can chat again ${ChatRepository.inDuration(muteEnds!! - now)}."
        else -> "Write something ${me!!.nick} ..."
    }
    val subLocked = subOnly > 0 && me?.isPrivileged != true && (me?.subTier ?: 0) < subOnly
    val container = MaterialTheme.colorScheme.surfaceContainer
    val inline = before != null || after != null
    Row(
        Modifier.fillMaxWidth().padding(start = if (inline) 4.dp else 6.dp, end = if (inline) 4.dp else 6.dp, top = 4.dp, bottom = if (inline) 4.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        before?.invoke()
        TextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp) },
            leadingIcon = if (subLocked) {
                { Icon(Icons.Filled.Lock, "Subscriber-only mode", tint = Color(0xFFFFC531)) }
            } else {
                null
            },
            // No auto-capitals: a lowercase emote (monkaS, catJAM) as the first word would stop being an emote
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Send),
            // Signed out, sending keeps the text for after you sign in and opens the login
            keyboardActions = KeyboardActions(onSend = { if (value.text.isBlank() && me == null) onLogin() else onSend() }),
            suffix = if (value.text.length > 400) {
                { Text("${value.text.length}/512", fontSize = 11.sp, color = if (value.text.length > 512) ChatColors.Error else MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                null
            },
            maxLines = 5,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = ChatColors.Bright, fontSize = (14 * settings.chatFontScale).sp),
            shape = RoundedCornerShape(10.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = container,
                unfocusedContainerColor = container,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp, max = 140.dp),
        )
        if (me == null) {
            // Signed out, the way forward is logging in; anything typed is kept for afterwards
            TextButton(onClick = { if (value.text.isBlank()) onLogin() else onSend() }) { Text("Log in") }
        } else {
            val ready = value.text.isNotBlank()
            IconButton(onClick = onSend, enabled = ready) {
                Icon(Icons.AutoMirrored.Filled.Send, "Send", tint = if (ready) MaterialTheme.colorScheme.primary else LocalContentColor.current)
            }
        }
        after?.invoke()
    }
}

/** Tab-completion strip: emotes first, then recently-seen users, then commands. */
@Composable
private fun Autocomplete(input: TextFieldValue, chat: ChatRepository, onPick: (TextFieldValue) -> Unit) {
    val emotes by chat.assets.emotes.collectAsStateWithLifecycle()
    val me by chat.me.collectAsStateWithLifecycle()
    val text = input.text
    val caret = input.selection.end.coerceIn(0, text.length)
    val start = text.lastIndexOfAny(charArrayOf(' ', '\n'), (caret - 1).coerceAtLeast(0)).let { if (caret == 0) 0 else it + 1 }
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
                .sortedByDescending { chat.lastSeen(it.key) }
                .take(20 - out.size.coerceAtMost(20)).mapTo(out) { (if (word.startsWith("@")) "@" else "") + it.nick }
        }
        out.distinct().take(20)
    }
    if (suggestions.isEmpty() || (suggestions.size == 1 && suggestions[0] == word)) return
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        suggestions.forEach { s ->
            val emote = emotes.byPrefix[s]
            Row(
                // The chip stays compact; the space around it still counts as its touch target
                Modifier.minimumInteractiveComponentSize().clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable(role = Role.Button) {
                    val replaced = text.substring(0, start) + s + " " + text.substring(caret)
                    val pos = start + s.length + 1
                    onPick(TextFieldValue(replaced, TextRange(pos)))
                }.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (emote != null) {
                    EmoteImage(emote, 0.7f, animate = false)
                    Spacer(Modifier.width(4.dp))
                }
                Text(s, color = ChatColors.Bright, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun EventBar(events: List<PaidEvent>, onClick: (PaidEvent) -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            now = System.currentTimeMillis()
        }
    }
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow).horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val full = MaterialTheme.colorScheme.surfaceContainerHighest
        val spent = MaterialTheme.colorScheme.surfaceContainer
        events.forEach { ev ->
            val color = eventColor(ev)
            val total = (ev.expiresAt - ev.timestamp).coerceAtLeast(1)
            val left = ((ev.expiresAt - now).toFloat() / total).coerceIn(0f, 1f)
            Box(
                Modifier
                    .minimumInteractiveComponentSize()
                    .border(1.dp, color, RoundedCornerShape(12.dp))
                    .background(
                        androidx.compose.ui.graphics.Brush.horizontalGradient(0f to full, left to full, left to spent, 1f to spent),
                        RoundedCornerShape(12.dp),
                    )
                    .clickable(role = Role.Button) { onClick(ev) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(ev.user?.nick ?: ev.title.substringBefore(' '), color = color, fontSize = 12.sp, fontWeight = FontWeight.Medium)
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
    onDismiss: () -> Unit,
    onUnpin: () -> Unit,
) {
    val graph = (LocalContext.current.applicationContext as TinyscreenApp).graph
    val segments = remember(text) { graph.chat.formatter.format(text, null).segments }
    var expanded by rememberSaveable(uuid) { mutableStateOf(false) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(start = 8.dp),
        verticalAlignment = if (expanded) Alignment.Top else Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.PushPin, "Pinned message", tint = muted, modifier = Modifier.padding(top = if (expanded) 16.dp else 0.dp).size(16.dp))
        val line = ChatLine.User(0, 0, io.github.jordanwoodson.tinyscreen.chat.ChatUser(nick = nick), text, segments,
            false, false, false, null, emptySet(), "")
        Column(Modifier.weight(1f).padding(vertical = if (expanded) 8.dp else 0.dp)) {
            Box(Modifier.heightIn(max = 160.dp).then(if (expanded) Modifier.verticalScroll(rememberScrollState()) else Modifier)) {
                ChatLineView(line, ctx.copy(showTime = false, focused = null, me = null), actions, inline, maxLines = if (expanded) Int.MAX_VALUE else 1)
            }
            if (expanded && canUnpin) {
                TextButton(onClick = onUnpin) { Text("Unpin for everyone", color = ChatColors.Error) }
            }
        }
        IconButton(onClick = { expanded = !expanded }) {
            Icon(
                if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                if (expanded) "Collapse pinned message" else "Show the whole pinned message",
                tint = muted,
            )
        }
        IconButton(onClick = onDismiss) {
            Icon(Icons.Filled.Close, "Hide pinned message", tint = muted, modifier = Modifier.size(18.dp))
        }
    }
}

/** A filter that's on, over the top of chat: tap to turn it off. */
@Composable
private fun FilterChipOverlay(label: String, offLabel: String, onOff: () -> Unit) {
    Row(
        Modifier
            .padding(start = 6.dp, top = 6.dp)
            .heightIn(min = 36.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClickLabel = offLabel, onClick = onOff)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = ChatColors.Bright, fontSize = 12.sp)
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Filled.Close, null, tint = ChatColors.Bright, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun PollPanel(poll: PollState, onVote: (Int) -> Unit, onClose: () -> Unit, fontSize: androidx.compose.ui.unit.TextUnit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(poll) {
        while (!poll.ended) {
            delay(250)
            now = System.currentTimeMillis()
        }
    }
    val elapsed = (now + poll.serverOffsetMs - poll.startMs).coerceAtLeast(0)
    val remaining = (1f - elapsed.toFloat() / poll.durationMs).coerceIn(0f, 1f)
    val winner = if (poll.ended) poll.totals.indices.maxByOrNull { poll.totals[it] } else null
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().background(scheme.surfaceContainer).padding(start = 10.dp, bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(poll.question, color = ChatColors.Bright, fontWeight = FontWeight.Bold, fontSize = fontSize, modifier = Modifier.weight(1f))
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, "Hide poll", tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
        Text(
            if (poll.ended) "Poll ended! ${poll.totalVotes} votes cast." else
                "${if (poll.weighted) "Sub-weighted poll" else "Poll"} started by ${poll.startedBy} for ${poll.durationMs / 1000} seconds.  ·  ${poll.totalVotes} votes",
            color = scheme.onSurfaceVariant,
            fontSize = 12.sp,
            modifier = Modifier.padding(end = 10.dp),
        )
        if (!poll.ended) {
            Box(Modifier.padding(top = 6.dp, bottom = 6.dp, end = 10.dp).fillMaxWidth().height(3.dp).background(scheme.surfaceContainerHighest)) {
                Box(Modifier.fillMaxWidth(remaining).height(3.dp).background(MaterialTheme.colorScheme.primary))
            }
        }
        Column(Modifier.padding(end = 10.dp).heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
            poll.options.forEachIndexed { i, option ->
                val votes = poll.totals.getOrElse(i) { 0 }
                val pct = if (poll.totalVotes > 0) votes.toFloat() / poll.totalVotes else 0f
                val mine = poll.myVote == i + 1
                Box(
                    Modifier
                        .padding(vertical = 3.dp)
                        .fillMaxWidth()
                        .background(if (mine) scheme.surfaceContainerHighest else scheme.surfaceContainerHigh, RoundedCornerShape(6.dp))
                        .clickable(enabled = poll.canVote && !poll.ended, role = Role.Button, onClickLabel = "Vote for option ${i + 1}") { onVote(i + 1) },
                ) {
                    Box(
                        Modifier.fillMaxWidth(pct).height(40.dp).background(
                            if (winner == i) Color(0xFF4C7C42) else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                            RoundedCornerShape(6.dp),
                        ),
                    )
                    Row(Modifier.padding(horizontal = 8.dp).height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(20.dp).background(scheme.surfaceContainerHighest, CircleShape), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", color = ChatColors.Bright, fontSize = 11.sp)
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(option, color = ChatColors.Bright, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${(pct * 100).toInt()}% ($votes votes)", color = scheme.onSurfaceVariant, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
