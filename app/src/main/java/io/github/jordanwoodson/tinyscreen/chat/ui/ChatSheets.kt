package io.github.jordanwoodson.tinyscreen.chat.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.jordanwoodson.tinyscreen.TinyscreenApp
import io.github.jordanwoodson.tinyscreen.chat.ChatApi
import io.github.jordanwoodson.tinyscreen.chat.ChatLine
import io.github.jordanwoodson.tinyscreen.chat.ChatRepository
import io.github.jordanwoodson.tinyscreen.chat.ChatUser
import io.github.jordanwoodson.tinyscreen.chat.Emote
import io.github.jordanwoodson.tinyscreen.chat.Flair
import io.github.jordanwoodson.tinyscreen.chat.LoggedLine
import io.github.jordanwoodson.tinyscreen.chat.UserInfo
import io.github.jordanwoodson.tinyscreen.settings.AppSettings
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.stream.Times
import io.github.jordanwoodson.tinyscreen.ui.theme.LocalChatPalette
import io.github.jordanwoodson.tinyscreen.ui.theme.LocalIsDarkTheme
import java.text.DateFormat
import java.util.Date

/**
 * Docked emote tray rendered directly below the chat input bar so live chat and the message box
 * stay visible while picking emotes.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun InlineEmotePanel(
    emotes: List<Emote>,
    me: ChatUser?,
    scale: Float,
    animate: Boolean,
    /** Prefixes of the emotes picked most recently, newest first. */
    recent: List<String>,
    favorites: List<String> = emptyList(),
    onPick: (String) -> Unit,
    onToggleFavorite: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<Emote?>(null) }
    val favEmotes = remember(emotes, favorites, me) {
        val byPrefix = emotes.associateBy { it.prefix }
        favorites.mapNotNull { byPrefix[it] }.filter { me?.canUse(it) ?: (it.minimumSubTier == 0 && !it.twitch && !it.patreon) }
    }
    // Snapshot on open so the recently-used row doesn't jump under your finger while picking
    val recents = remember(emotes) {
        val byPrefix = emotes.associateBy { it.prefix }
        recent.mapNotNull { byPrefix[it] }.filter { me?.canUse(it) ?: (it.minimumSubTier == 0 && !it.twitch && !it.patreon) }
    }
    val sections = remember(emotes, query) {
        val filtered = emotes.filter { query.isBlank() || it.prefix.contains(query, ignoreCase = true) }
        val bySection = filtered.groupBy {
            when {
                it.patreon -> -2
                it.twitch -> -1
                else -> it.minimumSubTier
            }
        }
        bySection.keys.sorted().map { tier ->
            val title = when (tier) {
                -2 -> "Patreon"
                -1 -> "Twitch Subscribers"
                0 -> "All Users"
                else -> "Tier $tier Subscribers"
            }
            Triple(tier, title, bySection.getValue(tier).sortedBy { it.prefix.lowercase() })
        }
    }
    val scheme = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().background(scheme.surfaceContainerLow)) {
        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .height(36.dp)
                    .background(scheme.surfaceContainerHigh, RoundedCornerShape(18.dp))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Search, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text("Search emotes", color = scheme.onSurfaceVariant, fontSize = 13.sp, maxLines = 1)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface, fontSize = 13.sp),
                        cursorBrush = SolidColor(scheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Filled.Close, "Clear search", tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    }
                }
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.Close, "Close emotes", tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
        preview?.let { e ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(scheme.surfaceContainer)
                    .clickable { preview = null }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EmoteImage(e, 1.3f, animate)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.prefix, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    val meta = buildList {
                        e.creator?.let { add("by $it") }
                        if (e.minimumSubTier > 0) add("Tier ${e.minimumSubTier}")
                        if (e.twitch) add("Twitch Sub")
                        if (e.patreon) add("Patreon")
                    }.joinToString(" · ")
                    if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                }
                if (onToggleFavorite != null) {
                    val fav = e.prefix in favorites
                    IconButton(onClick = { onToggleFavorite(e.prefix) }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            if (fav) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            if (fav) "Remove favorite" else "Add favorite",
                            tint = if (fav) LocalChatPalette.current.spotlight else scheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Icon(Icons.Filled.Close, "Dismiss preview", tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            }
        }
        // A lazy grid: only the emotes on screen are composed, not all ~350 at once
        LazyVerticalGrid(
            columns = GridCells.Adaptive(50.dp),
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (query.isBlank() && favEmotes.isNotEmpty()) {
                item(key = "hFavorites", span = { GridItemSpan(maxLineSpan) }) { EmoteSectionTitle("Favorites") }
                items(favEmotes, key = { "f" + it.prefix }) { e ->
                    EmoteCell(e, allowed = true, scale = scale, onPick = { onPick(e.prefix) }, onDetails = { preview = e })
                }
            }
            if (query.isBlank() && recents.isNotEmpty()) {
                item(key = "hRecent", span = { GridItemSpan(maxLineSpan) }) { EmoteSectionTitle("Recently used") }
                items(recents, key = { "r" + it.prefix }) { e ->
                    EmoteCell(e, allowed = true, scale = scale, onPick = { onPick(e.prefix) }, onDetails = { preview = e })
                }
            }
            sections.forEach { (_, title, list) ->
                item(key = "h$title", span = { GridItemSpan(maxLineSpan) }) { EmoteSectionTitle(title) }
                items(list, key = { "e" + it.prefix }) { e ->
                    val allowed = me?.canUse(e) ?: (e.minimumSubTier == 0 && !e.twitch && !e.patreon)
                    EmoteCell(e, allowed, scale, onPick = { onPick(e.prefix) }, onDetails = { preview = e })
                }
            }
        }
    }
}

@Composable
private fun EmoteSectionTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp).semantics { heading() },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EmoteCell(e: Emote, allowed: Boolean, scale: Float, onPick: () -> Unit, onDetails: () -> Unit) {
    var loaded by remember(e.url) { mutableStateOf(false) }
    Box(
        Modifier
            .height(48.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(6.dp))
            .combinedClickable(
                role = Role.Button,
                onClickLabel = if (allowed) "Insert" else "Show details",
                onClick = { if (allowed) onPick() else onDetails() },
                onLongClickLabel = "Show details",
                onLongClick = onDetails,
            )
            // One button named after its emote, instead of the image, placeholder and lock read apart
            .clearAndSetSemantics {
                contentDescription = e.prefix
                if (!allowed) stateDescription = "Locked"
            }
            .padding(4.dp)
            .alpha(if (allowed) 1f else 0.35f),
        contentAlignment = Alignment.Center,
    ) {
        // Until the picture arrives the cell says which emote it is, rather than sitting empty
        if (!loaded) {
            Text(e.prefix, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // Wide emotes shrink to fit the cell
        val fit = minOf(scale, 44f / e.width.coerceAtLeast(1), 40f / e.height.coerceAtLeast(1))
        EmoteImage(e, fit, animate = false, tapToReplay = false, onLoaded = { loaded = true })
        if (!allowed) Icon(Icons.Filled.Lock, "Locked", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(12.dp).align(Alignment.BottomEnd))
    }
}

private data class UserSection(val title: String, val features: Set<String>)

private val SECTIONS = listOf(
    UserSection("Admin", setOf("admin")),
    UserSection("Moderator", setOf("moderator")),
    UserSection("Broadcaster", setOf("flair12")),
    UserSection("Trusted User", setOf("flair4")),
    UserSection("Contributor", setOf("flair5", "flair16")),
    UserSection("Subscriber Tier 5", setOf("flair42")),
    UserSection("Subscriber Tier 4", setOf("flair8")),
    UserSection("Subscriber Tier 3", setOf("flair3")),
    UserSection("Subscriber Tier 2", setOf("flair1")),
    UserSection("Subscriber Tier 1", setOf("flair13")),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserListSheet(
    users: List<ChatUser>,
    flairs: Map<String, Flair>,
    /** Signed in: whispering needs an account. */
    canWhisper: Boolean,
    onUser: (String) -> Unit,
    onWhisper: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    // Group and sort thousands of connected users off the main thread
    val grouped by produceState(initialValue = emptyList<Pair<String, List<ChatUser>>>(), users, query) {
        value = withContext(Dispatchers.Default) {
            val filtered = users.filter { query.isBlank() || it.nick.contains(query, ignoreCase = true) }
            val bySection = filtered.groupBy { u ->
                when {
                    u.isBot -> "Bot"
                    else -> SECTIONS.firstOrNull { s -> u.features.any { it in s.features } }?.title ?: "User"
                }
            }
            (SECTIONS.map { it.title } + listOf("User", "Bot")).mapNotNull { title ->
                bySection[title]?.sortedBy { it.nick.lowercase() }?.let { title to it }
            }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Text("Users (${users.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            placeholder = { Text("Username search ...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
        LazyColumn(Modifier.fillMaxWidth().fillMaxHeight(0.8f)) {
            grouped.forEach { (title, list) ->
                item(key = "h$title") {
                    Text(
                        "${list.size} $title${if (list.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
                    )
                }
                items(list, key = { "u" + it.key }) { u ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onUser(u.nick) }.padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            buildAnnotatedString { withStyle(usernameStyle(u, flairs, LocalChatPalette.current, LocalIsDarkTheme.current)) { append(u.nick) } },
                            modifier = Modifier.weight(1f),
                            fontSize = 14.sp,
                        )
                        if (canWhisper) {
                            IconButton(onClick = { onWhisper(u.nick) }) {
                                Icon(Icons.Filled.Mail, "Whisper ${u.nick}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UserInfoSheet(
    nick: String,
    chat: ChatRepository,
    settings: AppSettings,
    flairs: Map<String, Flair>,
    /** How chat draws messages, so the user's recent ones look the same here. */
    ctx: LineContext,
    inlineContent: Map<String, androidx.compose.foundation.text.InlineTextContent>,
    actions: LineActions,
    onDismiss: () -> Unit,
    isFocused: Boolean = false,
    onFocus: () -> Unit,
    onMention: () -> Unit,
    onWhisper: () -> Unit,
    onOpenEmbed: (Embed) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    var info by remember(nick) { mutableStateOf<UserInfo?>(null) }
    var notFound by remember(nick) { mutableStateOf(false) }
    var logs by remember(nick) { mutableStateOf<List<LoggedLine>?>(null) }
    val logTimeFormat = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    val me = chat.me.value
    LaunchedEffect(nick) {
        val result = runCatching { ChatApi.userInfo(nick) }
        info = result.getOrNull()
        notFound = result.isSuccess && info == null
        logs = runCatching { ChatApi.rustleSearch(nick) }.getOrDefault(emptyList())
    }
    val user = info?.user ?: chat.users.value[nick.lowercase()] ?: ChatUser(nick = nick)
    val ignored = settings.ignoredUsers.any { it.equals(nick, ignoreCase = true) }
    val highlighted = settings.highlightNicks.any { it.equals(nick, ignoreCase = true) }
    val tagNote = remember(settings.taggedUsers, nick) { tagNotes(settings.taggedUsers)[nick.lowercase()] }
    val graph = (androidx.compose.ui.platform.LocalContext.current.applicationContext as TinyscreenApp).graph
    var modAction by remember { mutableStateOf<ModAction?>(null) }
    modAction?.let { initial ->
        ModActionDialog(
            nick = user.nick,
            initial = initial,
            onConfirm = { command -> chat.send(command); modAction = null; onDismiss() },
            onDismiss = { modAction = null },
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            item {
                Text(
                    buildAnnotatedString { withStyle(usernameStyle(user, flairs, LocalChatPalette.current, LocalIsDarkTheme.current)) { append(user.nick) } },
                    style = MaterialTheme.typography.headlineSmall,
                )
                if (notFound) Text("User not found.", color = MaterialTheme.colorScheme.error)
                val badges = user.features.mapNotNull { flairs[it] }.sortedBy { it.priority }
                if (badges.isNotEmpty()) {
                    FlowRow(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        badges.forEach { f ->
                            Row(
                                Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                f.imageUrl?.let { AsyncImage(it, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)) }
                                Text(f.label, fontSize = 12.sp)
                            }
                        }
                    }
                }
                user.watching?.let { w ->
                    if (w.platform != null && w.id != null) {
                        Text(
                            "Watching ${Embed.platformName(w.platform)}/${w.id}",
                            color = LocalChatPalette.current.link,
                            modifier = Modifier.clickable { onOpenEmbed(Embed(w.platform, w.id)) }.padding(vertical = 4.dp),
                        )
                    }
                }
                Times.parse(user.createdDate)?.let {
                    Text("Joined on ${DateFormat.getDateInstance().format(Date(it.toEpochMilli()))}", style = MaterialTheme.typography.bodySmall)
                }
                info?.age?.takeIf { it.isNotBlank() }?.let { Text("Age: $it", style = MaterialTheme.typography.bodySmall) }
                info?.gender?.takeIf { it.isNotBlank() }?.let { Text("Gender: $it", style = MaterialTheme.typography.bodySmall) }
                info?.bio?.takeIf { it.isNotBlank() }?.let { Text(it, modifier = Modifier.padding(vertical = 6.dp)) }
                tagNote?.let { note ->
                    Text(
                        "Tag note: $note",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }

                // Talking to them comes first; looking them up is quieter; ignoring is set apart
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = onMention) { Text("Mention") }
                    if (me != null && !user.nick.equals(me.nick, true)) FilledTonalButton(onClick = onWhisper) { Text("Whisper") }
                }
                FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(onClick = onFocus, label = { Text(if (isFocused) "Unfocus" else "Focus") })
                    AssistChip(onClick = { chat.send("/stalk ${user.nick} 10"); onDismiss() }, label = { Text("Stalk") })
                    AssistChip(onClick = { chat.send("/mentions ${user.nick} 10"); onDismiss() }, label = { Text("Mentions") })
                    AssistChip(
                        onClick = {
                            graph.settings.launchUpdate(graph.scope) { s ->
                                s.copy(highlightNicks = if (highlighted) s.highlightNicks.filterNot { it.equals(nick, true) }.toSet() else s.highlightNicks + nick)
                            }
                        },
                        label = { Text(if (highlighted) "Unhighlight" else "Highlight") },
                    )
                    AssistChip(
                        onClick = { onOpenUrl("https://www.destiny.gg/u/${user.nick}") },
                        label = { Text("Profile card") },
                        trailingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(14.dp)) },
                    )
                    AssistChip(
                        onClick = { onOpenUrl("https://rustlesearch.dev/?username=${user.nick}&channel=Destinygg") },
                        label = { Text("RustleSearch") },
                        trailingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(14.dp)) },
                    )
                }
                if (!user.isBot) {
                    val toggleIgnore = {
                        graph.settings.launchUpdate(graph.scope) { s ->
                            s.copy(ignoredUsers = if (ignored) s.ignoredUsers.filterNot { it.equals(nick, true) }.toSet() else s.ignoredUsers + nick)
                        }
                        onDismiss()
                    }
                    if (ignored) {
                        TextButton(onClick = toggleIgnore) { Text("Stop ignoring ${user.nick}") }
                    } else {
                        TextButton(onClick = toggleIgnore, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                            Icon(Icons.Filled.Block, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Ignore ${user.nick}")
                        }
                    }
                }
                if (me?.isModerator == true && !user.nick.equals(me.nick, true)) {
                    Text("Moderation", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(onClick = { modAction = ModAction.Mute }, label = { Text("Mute…") })
                        AssistChip(onClick = { modAction = ModAction.Ban }, label = { Text("Ban…") })
                        AssistChip(onClick = { chat.send("/unmute ${user.nick}") }, label = { Text("Unmute") })
                        AssistChip(onClick = { chat.send("/unban ${user.nick}") }, label = { Text("Unban") })
                        user.id?.let { id ->
                            AssistChip(onClick = { onOpenUrl("https://www.destiny.gg/admin/user/$id/edit") }, label = { Text("Admin") })
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text("Recent messages", style = MaterialTheme.typography.titleSmall)
            }
            val l = logs
            if (l == null) {
                item { CircularProgressIndicator(Modifier.padding(16.dp)) }
            } else if (l.isEmpty()) {
                item { Text("No messages found.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 8.dp)) }
            } else {
                items(l.indices.toList(), key = { idx -> "${l[idx].timestamp}:$idx" }) { idx ->
                    val line = l[idx]
                    // Drawn as chat draws it: emotes, links and embeds work here too
                    val message = remember(line, user) {
                        val f = chat.formatter.format(line.text, user)
                        ChatLine.User(0, line.timestamp, user, line.text, f.segments, f.action, f.greentext, f.sus, f.linkTag, f.mentions, "")
                    }
                    Column(Modifier.padding(vertical = 4.dp)) {
                        Text(
                            logTimeFormat.format(Date(line.timestamp)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        // Its own 8dp inset is taken back so the text lines up with the date above
                        Box(Modifier.offset(x = (-8).dp)) {
                            ChatLineView(message, ctx.copy(showTime = false, focused = emptySet()), actions, inlineContent, bare = true)
                        }
                    }
                }
            }
            item { Spacer(Modifier.padding(16.dp)) }
        }
    }
}

enum class ModAction(val label: String, val durations: List<String>, val default: String) {
    Mute("Mute", listOf("1m", "10m", "1h", "1d"), "10m"),
    Ban("Ban", listOf("1h", "1d", "7d", "30d", "perm"), "1d"),
    IpBan("IP ban", listOf("1h", "1d", "7d", "30d", "perm"), "1d"),
}

/** Mutes and bans ask first: pick the action and length, and give bans a reason. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModActionDialog(nick: String, initial: ModAction, onConfirm: (command: String) -> Unit, onDismiss: () -> Unit) {
    var action by remember { mutableStateOf(initial) }
    var duration by remember { mutableStateOf(initial.default) }
    var reason by remember { mutableStateOf("") }
    val needsReason = action != ModAction.Mute
    val forever = duration == "perm"
    val summary = "${action.label} $nick ${if (forever) "permanently" else "for $duration"}"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Moderate $nick") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ModAction.entries.forEach { a ->
                        FilterChip(
                            selected = a == action,
                            onClick = {
                                if (a != action) {
                                    action = a
                                    if (duration !in a.durations) duration = a.default
                                }
                            },
                            label = { Text(a.label) },
                        )
                    }
                }
                Text("For", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    action.durations.forEach { d ->
                        FilterChip(selected = d == duration, onClick = { duration = d }, label = { Text(if (d == "perm") "Permanent" else d) })
                    }
                }
                if (needsReason) {
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Reason") },
                        supportingText = { Text("Required, and shown to $nick") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (action == ModAction.IpBan) {
                    Text(
                        "An IP ban also blocks everyone else on the same connection.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !needsReason || reason.isNotBlank(),
                onClick = {
                    val command = when (action) {
                        ModAction.Mute -> "/mute $nick $duration"
                        ModAction.Ban -> "/ban $nick $duration ${reason.trim()}"
                        ModAction.IpBan -> "/ipban $nick $duration ${reason.trim()}"
                    }
                    onConfirm(command)
                },
            ) { Text(summary, color = if (action == ModAction.Mute) Color.Unspecified else MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Long-press on a message. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageMenuSheet(
    line: ChatLine.User,
    me: ChatUser?,
    spotlit: Boolean,
    onReply: () -> Unit,
    onUser: () -> Unit,
    onSpotlight: () -> Unit,
    onRemoveSpotlight: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // Spotlights are keyed by the message hash, which only confirmed chat messages have
    val canSpotlight = me?.isModerator == true && line.hash.isNotEmpty() && !line.pending && !line.whisper && !line.historical
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            "${line.user.nick}: ${line.raw}",
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        HorizontalDivider()
        // A whisper is answered in its conversation, never in public chat
        MenuRow(if (line.whisper) "Reply privately" else "Reply") { onReply(); onDismiss() }
        MenuRow("Copy message") {
            context.getSystemService(android.content.ClipboardManager::class.java)
                .setPrimaryClip(android.content.ClipData.newPlainText("Chat message", line.raw))
            onDismiss()
        }
        MenuRow("About ${line.user.nick}") { onUser(); onDismiss() }
        if (canSpotlight) {
            if (spotlit) {
                MenuRow("Remove spotlight") { onRemoveSpotlight(); onDismiss() }
            } else {
                MenuRow("Spotlight message") { onSpotlight(); onDismiss() }
            }
        }
        Spacer(Modifier.padding(12.dp))
    }
}

@Composable
private fun MenuRow(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    )
}
