package io.github.jordanwoodson.tinyscreen.chat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.jordanwoodson.tinyscreen.chat.ChatLine
import io.github.jordanwoodson.tinyscreen.chat.ChatRepository
import io.github.jordanwoodson.tinyscreen.chat.ChatRow
import io.github.jordanwoodson.tinyscreen.chat.ChatUser
import io.github.jordanwoodson.tinyscreen.chat.Emote
import io.github.jordanwoodson.tinyscreen.chat.Flair
import io.github.jordanwoodson.tinyscreen.chat.InfoKind
import io.github.jordanwoodson.tinyscreen.chat.LinkTag
import io.github.jordanwoodson.tinyscreen.chat.PaidEvent
import io.github.jordanwoodson.tinyscreen.chat.Segment
import io.github.jordanwoodson.tinyscreen.settings.ChatDensity
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.ui.theme.accentOn
import io.github.jordanwoodson.tinyscreen.ui.theme.ChatPalette
import io.github.jordanwoodson.tinyscreen.ui.theme.DarkChatPalette
import io.github.jordanwoodson.tinyscreen.ui.theme.LocalChatPalette
import io.github.jordanwoodson.tinyscreen.ui.theme.LocalIsDarkTheme
import io.github.jordanwoodson.tinyscreen.ui.theme.ensureChatColorContrast
import java.util.Date

/**
 * Compatibility facade for the default dark destiny.gg chat colours. Composables read
 * [LocalChatPalette] so light, dark and high-contrast themes stay legible everywhere.
 */
object ChatColors {
    val Text = DarkChatPalette.text
    val Bright = DarkChatPalette.bright
    val Username = DarkChatPalette.username
    val Time = DarkChatPalette.time
    val Link = DarkChatPalette.link
    val Green = DarkChatPalette.green
    val Hits = DarkChatPalette.hits
    val Highlight = DarkChatPalette.highlight
    val Censored = DarkChatPalette.censored
    val Historical = DarkChatPalette.historical
    val Nsfw = DarkChatPalette.nsfw
    val Nsfl = DarkChatPalette.nsfl
    val Spoilers = DarkChatPalette.spoilers
    val Broadcast = DarkChatPalette.broadcast
    val Error = DarkChatPalette.error
    val Rainbow = DarkChatPalette.rainbow
}

/** Everything a line needs from the panel, bundled so rows recompose cheaply. */
@Immutable
data class LineContext(
    val me: ChatUser?,
    val flairs: Map<String, Flair>,
    val fontSize: TextUnit,
    val emoteScale: Float,
    val showTime: Boolean,
    /** Line timestamps, in the phone's 12/24-hour style. */
    val timeFormat: java.text.DateFormat,
    val hideFlairs: Boolean,
    val animate: Boolean,
    val greentext: Boolean,
    val formatEmbeds: Boolean,
    val tags: Map<String, Color>,
    val spotlights: Set<String>,
    val focused: Set<String> = emptySet(),
    val blurTaggedLinks: Boolean = false,
    val inlineLinkPreviews: Boolean = false,
    val playingTtsUrl: String? = null,
    val density: ChatDensity = ChatDensity.Normal,
)

data class LineActions(
    val onUser: (String) -> Unit,
    val onEmbed: (Embed) -> Unit,
    val onUrl: (String) -> Unit,
    val onReveal: (String) -> Unit,
    val onEvent: (PaidEvent) -> Unit,
    /** Long-press on a message: reply, copy, spotlight. */
    val onMessageMenu: (ChatLine.User) -> Unit = {},
    /** Swipe-right quick reply on a chat message (a whisper is answered privately). */
    val onQuickReply: (ChatLine.User) -> Unit = {},
    /** Direct image link tapped: open in-app lightbox. */
    val onImage: ((String) -> Unit)? = null,
    /** Play or stop a donation's TTS audio clip. */
    val onPlayTts: ((String) -> Unit)? = null,
)


fun usernameStyle(
    user: ChatUser,
    flairs: Map<String, Flair>,
    palette: ChatPalette = DarkChatPalette,
    darkTheme: Boolean = true,
): SpanStyle {
    val decider = user.features.mapNotNull { flairs[it] }
        .sortedBy { it.priority }
        .firstOrNull { it.rainbow || it.color != null }
    return when {
        decider == null -> SpanStyle(color = palette.username, fontWeight = FontWeight.Medium)
        decider.rainbow -> SpanStyle(brush = palette.rainbow, fontWeight = FontWeight.Medium)
        else -> SpanStyle(color = ensureChatColorContrast(Color(decider.color!!), darkTheme), fontWeight = FontWeight.Medium)
    }
}

@Composable
fun ChatLineView(row: ChatRow, ctx: LineContext, actions: LineActions, inlineContent: Map<String, InlineTextContent>) {
    ChatLineView(row.line, ctx, actions, inlineContent, row.continued, row.censored, row.highlighted)
}

@Composable
fun ChatLineView(
    line: ChatLine,
    ctx: LineContext,
    actions: LineActions,
    inlineContent: Map<String, InlineTextContent>,
    continued: Boolean = false,
    censored: Boolean = false,
    highlighted: Boolean = false,
    /** Just the message, without who said it: for lists that are all one person's messages. */
    bare: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
) {
    when (line) {
        is ChatLine.User -> UserLine(line, ctx, actions, continued, censored, highlighted, inlineContent, bare, maxLines)
        is ChatLine.Combo -> ComboLine(line, ctx)
        is ChatLine.Info -> InfoLine(line, ctx, actions)
        is ChatLine.Broadcast -> {
            val palette = LocalChatPalette.current
            val dark = LocalIsDarkTheme.current
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 3.dp)
                    .border(1.dp, palette.broadcast, RoundedCornerShape(6.dp))
                    .padding(8.dp),
            ) {
                Text(
                    buildAnnotatedString {
                        line.user?.let { u -> withStyle(usernameStyle(u, ctx.flairs, palette, dark)) { append(u.nick) }; append(": ") }
                        appendSegments(line.segments, ctx, actions, null, palette = palette)
                    },
                    inlineContent = inlineContent,
                    style = TextStyle(color = palette.broadcast, fontSize = ctx.fontSize),
                )
            }
        }
        is ChatLine.Death -> {
            val palette = LocalChatPalette.current
            val dark = LocalIsDarkTheme.current
            Row(
        Modifier.padding(
            horizontal = ctx.density.rowHorizontalPaddingDp.dp,
            vertical = ctx.density.rowVerticalPaddingDp.dp,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
                Text("☠ ", fontSize = ctx.fontSize, color = palette.text)
                Text(
                    buildAnnotatedString {
                        withStyle(usernameStyle(line.user, ctx.flairs, palette, dark)) { append(line.user.nick) }
                        append(" ")
                        append(line.text)
                    },
                    style = TextStyle(color = palette.text, fontSize = ctx.fontSize, fontStyle = FontStyle.Italic),
                )
            }
        }
        is ChatLine.Event -> EventCard(
            event = line.event,
            ctx = ctx,
            onClick = { actions.onEvent(line.event) },
            onUrl = actions.onUrl,
            onPlayTts = actions.onPlayTts,
        )
    }
}

@Composable
private fun UserLine(
    line: ChatLine.User,
    ctx: LineContext,
    actions: LineActions,
    continued: Boolean,
    censored: Boolean,
    highlighted: Boolean,
    inline: Map<String, InlineTextContent>,
    bare: Boolean,
    maxLines: Int,
) {
    val own = ctx.me != null && line.user.key == ctx.me.key
    val currentLine by rememberUpdatedState(line)
    val currentActions by rememberUpdatedState(actions)
    val tag = ctx.tags[line.user.key]
    val spotlit = line.hash.isNotEmpty() && line.hash in ctx.spotlights
    val dimmed = ctx.focused.isNotEmpty() && line.user.key !in ctx.focused && line.mentions.none { it in ctx.focused }
    var tagRevealed by remember(line.key) { mutableStateOf(false) }
    val blurLinks = ctx.blurTaggedLinks && line.linkTag != null && !tagRevealed
    val palette = LocalChatPalette.current
    val dark = LocalIsDarkTheme.current
    val ownBackground = MaterialTheme.colorScheme.surfaceContainer
    val bg = when {
        line.whisper -> ownBackground
        highlighted -> palette.highlight
        own && !bare -> ownBackground
        else -> Color.Transparent
    }
    val text = buildAnnotatedString {
        if (ctx.showTime || line.historical) {
            withStyle(SpanStyle(color = palette.time, fontSize = ctx.fontSize * 0.8f)) { append(ctx.timeFormat.format(Date(line.timestamp)) + " ") }
        }
        if (bare) {
            // Nothing before the message
        } else if (continued && !line.whisper) {
            withStyle(SpanStyle(color = palette.continuation)) { append("> ") }
        } else {
            if (!ctx.hideFlairs) {
                line.user.features.mapNotNull { ctx.flairs[it] }
                    .filter { !it.hidden && it.imageUrl != null }
                    .sortedBy { it.priority }
                    .forEach { f -> appendInlineContent("flair:${f.name}", f.label); append(" ") }
            }
            val nameStyle = if (line.whisper) {
                SpanStyle(color = Color.White, background = palette.censored)
            } else {
                usernameStyle(line.user, ctx.flairs, palette, dark)
            }
            withLink(LinkAnnotation.Clickable("user:${line.user.nick}", TextLinkStyles(nameStyle)) { actions.onUser(line.user.nick) }) {
                append(if (line.whisper) " ${line.user.nick} " else line.user.nick)
            }
            append(
                when {
                    line.whisper -> " whispered: "
                    line.action -> " "
                    else -> ": "
                },
            )
        }
        if (censored) {
            withLink(LinkAnnotation.Clickable("reveal:${line.user.key}", TextLinkStyles(SpanStyle(color = palette.censored))) { actions.onReveal(line.user.key) }) {
                append("<censored>")
            }
        } else {
            val base = when {
                line.historical -> SpanStyle(color = palette.historical)
                line.greentext && ctx.greentext -> SpanStyle(color = palette.green)
                own || highlighted -> SpanStyle(color = palette.bright)
                else -> SpanStyle(color = palette.text)
            }.let { if (line.action) it.copy(fontStyle = FontStyle.Italic) else it }
            withStyle(base) { appendSegments(line.segments, ctx, actions, line.linkTag, blurLinks = blurLinks, onRevealTag = { tagRevealed = true }, palette = palette) }
        }
    }
    val previewYoutube = remember(line.key, ctx.inlineLinkPreviews, blurLinks, censored) {
        if (!ctx.inlineLinkPreviews || blurLinks || censored) null
        else line.segments.firstNotNullOfOrNull { seg ->
            when (seg) {
                is Segment.Link -> seg.embed?.takeIf { it.platform == "youtube" }
                is Segment.HashLink -> seg.embed.takeIf { it.platform == "youtube" }
                else -> null
            }
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .pointerInput(Unit) { detectTapGestures(onLongPress = { currentActions.onMessageMenu(currentLine) }) }
            .quickReplySwipe { currentActions.onQuickReply(currentLine) }
            // The same menu for TalkBack and keyboards, which can't make the touch gesture above
            .semantics { onLongClick(label = "Message options") { currentActions.onMessageMenu(currentLine); true } }
            .background(bg)
            .then(if (spotlit) Modifier.border(1.dp, palette.spotlight, RoundedCornerShape(4.dp)) else Modifier)
            .then(
                if (tag != null) {
                    Modifier.drawBehind { drawRect(tag, size = Size(4.dp.toPx(), size.height), topLeft = Offset.Zero) }
                } else {
                    Modifier
                },
            )
            .padding(
                start = if (tag != null) (ctx.density.rowHorizontalPaddingDp + 2f).dp else ctx.density.rowHorizontalPaddingDp.dp,
                end = ctx.density.rowHorizontalPaddingDp.dp,
                top = ctx.density.rowVerticalPaddingDp.dp,
                bottom = ctx.density.rowVerticalPaddingDp.dp,
            ),
    ) {
        Text(
            text = text,
            inlineContent = inline,
            style = TextStyle(
                fontSize = ctx.fontSize,
                lineHeight = ctx.fontSize * ctx.density.lineHeightMultiplier,
                color = palette.text,
            ),
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.alpha(
                when {
                    dimmed -> 0.3f
                    line.pending -> 0.6f
                    else -> 1f
                },
            ),
        )
        if (previewYoutube != null) {
            InlineYouTubePreview(videoId = previewYoutube.id, onClick = { actions.onEmbed(previewYoutube) })
        }
    }
}

/**
 * Swipe a message right to reply. Only a drag that starts rightward is taken: a leftward one is left
 * for the chat tabs around it, so it still switches to the next tab.
 */
internal fun Modifier.quickReplySwipe(onReply: () -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var drag = 0f
        val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, overSlop ->
            if (overSlop > 0f) {
                change.consume()
                drag = overSlop
            }
        } ?: return@awaitEachGesture
        val threshold = 56.dp.toPx()
        var triggered = false
        horizontalDrag(start.id) { change ->
            val amount = change.positionChange().x
            if (amount > 0) drag += amount else drag = 0f
            change.consume()
            if (!triggered && drag > threshold) {
                triggered = true
                onReply()
            }
        }
    }
}

internal fun AnnotatedString.Builder.appendSegments(
    segments: List<Segment>,
    ctx: LineContext,
    actions: LineActions,
    tag: LinkTag?,
    blurLinks: Boolean = false,
    onRevealTag: (() -> Unit)? = null,
    palette: ChatPalette = DarkChatPalette,
) {
    // A tagged message's links, plain or #platform/id, stay hidden until the reader asks for them
    fun appendHiddenLink(key: String) {
        val label = when (tag) {
            LinkTag.Nsfl -> "[NSFL link — tap to reveal]"
            LinkTag.Nsfw -> "[NSFW link — tap to reveal]"
            LinkTag.Spoilers -> "[Spoiler link — tap to reveal]"
            null -> "[Hidden link — tap to reveal]"
        }
        val style = SpanStyle(
            color = when (tag) {
                LinkTag.Nsfl -> palette.nsfl
                LinkTag.Nsfw -> palette.nsfw
                LinkTag.Spoilers -> palette.spoilers
                null -> palette.link
            },
            fontWeight = FontWeight.Medium,
        )
        withLink(LinkAnnotation.Clickable("reveal-link:$key", TextLinkStyles(style)) { onRevealTag?.invoke() }) { append(label) }
    }
    val hideLinks = blurLinks && onRevealTag != null
    for (s in segments) {
        when (s) {
            is Segment.Text -> append(s.text)
            is Segment.EmoteSeg -> appendInlineContent("emote:${s.emote.prefix}", s.emote.prefix)
            is Segment.Mention -> withLink(
                LinkAnnotation.Clickable("mention:${s.nick}", TextLinkStyles(SpanStyle(color = palette.bright, fontWeight = FontWeight.Medium))) { actions.onUser(s.nick) },
            ) { append(s.text) }
            is Segment.HashLink -> if (hideLinks) {
                appendHiddenLink(s.embed.hash)
            } else {
                withLink(
                    LinkAnnotation.Clickable("hash:${s.embed.hash}", TextLinkStyles(SpanStyle(color = palette.link))) { actions.onEmbed(s.embed) },
                ) { append(s.text) }
            }
            is Segment.Link -> {
                if (hideLinks) {
                    appendHiddenLink(s.url)
                    continue
                }
                val decoration = when (tag) {
                    LinkTag.Nsfw -> SpanStyle(color = palette.link, textDecoration = TextDecoration.Underline, background = palette.nsfw.copy(alpha = 0.15f))
                    LinkTag.Nsfl -> SpanStyle(color = palette.link, textDecoration = TextDecoration.Underline, background = palette.nsfl.copy(alpha = 0.15f))
                    LinkTag.Spoilers -> SpanStyle(color = palette.link, textDecoration = TextDecoration.Underline, background = palette.spoilers.copy(alpha = 0.15f))
                    null -> SpanStyle(color = palette.link)
                }
                val onLinkTap: () -> Unit = {
                    val imageHandler = actions.onImage
                    if (imageHandler != null && isDirectImageUrl(s.url)) imageHandler(s.url) else actions.onUrl(s.url)
                }
                withLink(LinkAnnotation.Clickable("url:${s.url}", TextLinkStyles(decoration)) { onLinkTap() }) { append(s.display) }
                if (s.embed != null && ctx.formatEmbeds) {
                    append(" ")
                    withLink(LinkAnnotation.Clickable("embed:${s.embed.hash}", TextLinkStyles(SpanStyle())) { actions.onEmbed(s.embed) }) {
                        appendInlineContent(EMBED_BUTTON, "[embed]")
                    }
                }
            }
        }
    }
}

const val EMBED_BUTTON = "embedbtn"

/** One shared inline-content map for every emote and flair, rebuilt only when assets or scale change. */
@Composable
fun rememberInlineContent(emotes: Collection<Emote>, flairs: Collection<Flair>, scale: Float, animate: Boolean): Map<String, InlineTextContent> {
    val density = LocalDensity.current
    return remember(emotes, flairs, scale, animate, density) {
        val map = HashMap<String, InlineTextContent>(emotes.size + flairs.size + 1)
        with(density) {
            emotes.forEach { e ->
                map["emote:${e.prefix}"] = InlineTextContent(
                    Placeholder((e.width * scale).dp.toSp(), (e.height * scale).dp.toSp(), PlaceholderVerticalAlign.TextCenter),
                ) { EmoteImage(e, scale, animate) }
            }
            flairs.forEach { f ->
                val url = f.imageUrl ?: return@forEach
                val h = 16f * scale
                val w = if (f.height > 0) h * f.width / f.height else h
                map["flair:${f.name}"] = InlineTextContent(
                    Placeholder(w.dp.toSp(), h.dp.toSp(), PlaceholderVerticalAlign.TextCenter),
                ) { AsyncImage(model = url, contentDescription = f.label, modifier = Modifier.size(w.dp, h.dp)) }
            }
            map[EMBED_BUTTON] = InlineTextContent(Placeholder((18 * scale).dp.toSp(), (14 * scale).dp.toSp(), PlaceholderVerticalAlign.TextCenter)) {
                Icon(Icons.Filled.SmartDisplay, "Watch on bigscreen", tint = LocalChatPalette.current.link)
            }
        }
        map
    }
}

@Composable
private fun ComboLine(line: ChatLine.Combo, ctx: LineContext) {
    val palette = LocalChatPalette.current
    val (size, bold) = when {
        line.count >= 50 -> 5f to true
        line.count >= 30 -> 4f to true
        line.count >= 20 -> 3f to true
        line.count >= 10 -> 2f to true
        line.count >= 5 -> 1.5f to false
        else -> 1.15f to false
    }
    Row(
        Modifier.padding(
            horizontal = ctx.density.rowHorizontalPaddingDp.dp,
            vertical = ctx.density.rowVerticalPaddingDp.dp,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EmoteImage(line.emote, ctx.emoteScale, ctx.animate)
        Spacer(Modifier.width(6.dp))
        Text("${line.count}", color = palette.bright, fontSize = ctx.fontSize * size, fontWeight = FontWeight.Bold)
        Text(" × ", color = palette.bright, fontSize = ctx.fontSize)
        Text(
            if (line.completed) "C-C-C-COMBO" else "HITS",
            color = if (line.completed) palette.bright else palette.hits,
            fontSize = ctx.fontSize,
            fontStyle = FontStyle.Italic,
            fontWeight = if (bold || !line.completed) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
private fun InfoLine(line: ChatLine.Info, ctx: LineContext, actions: LineActions) {
    val palette = LocalChatPalette.current
    val (icon, color) = when (line.kind) {
        InfoKind.Error -> Icons.Filled.ErrorOutline to palette.error
        InfoKind.Status -> Icons.Outlined.Wifi to palette.bright
        InfoKind.Command -> Icons.Filled.Campaign to palette.bright
        InfoKind.Historical -> Icons.Filled.Info to palette.historical
        InfoKind.Info -> Icons.Filled.Info to palette.bright
    }
    Row(
        Modifier.padding(
            horizontal = ctx.density.rowHorizontalPaddingDp.dp,
            vertical = ctx.density.rowVerticalPaddingDp.dp,
        ),
    ) {
        Icon(icon, null, tint = color.copy(alpha = 0.7f), modifier = Modifier.size(16.dp).padding(top = 2.dp))
        Spacer(Modifier.width(6.dp))
        Column {
            Text(line.text, color = color, fontSize = ctx.fontSize, lineHeight = ctx.fontSize * ctx.density.lineHeightMultiplier)
            if (line.link != null) {
                Row(Modifier.clickable { actions.onUrl(line.link) }, verticalAlignment = Alignment.CenterVertically) {
                    Text(line.linkLabel ?: line.link, color = palette.link, fontSize = ctx.fontSize)
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = palette.link, modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

fun eventColor(event: PaidEvent, palette: ChatPalette = DarkChatPalette): Color = when {
    event.amountCents != null -> when {
        event.amountCents >= 100_00 -> Color(0xFFE62117)
        event.amountCents >= 50_00 -> Color(0xFFDD29D2)
        event.amountCents >= 25_00 -> Color(0xFF4DB524)
        event.amountCents >= 10_00 -> Color(0xFF2ADDC8)
        event.amountCents >= 5_00 -> Color(0xFF59AEEA)
        else -> Color(0xFF1C5CDB)
    }
    event.tier != null -> when (event.tier) {
        5 -> Color(0xFFEB79DA)
        4 -> Color(0xFFDD29D2)
        3 -> Color(0xFF4DB524)
        2 -> Color(0xFF2ADDC8)
        else -> Color(0xFF59AEEA)
    }
    event.type == "XPOST" -> palette.xpost
    else -> palette.spotlight
}

@Composable
fun EventCard(
    event: PaidEvent,
    ctx: LineContext,
    onClick: () -> Unit,
    onUrl: ((String) -> Unit)? = null,
    onPlayTts: ((String) -> Unit)? = null,
) {
    val palette = LocalChatPalette.current
    // The tier colour, darkened or lightened until it reads against the card header
    val color = accentOn(eventColor(event, palette), MaterialTheme.colorScheme.surfaceContainer)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 3.dp)
            .border(2.dp, color, RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(if (event.type == "DONATION") Icons.Filled.Star else Icons.Filled.Tv, null, tint = color, modifier = Modifier.size(16.dp))
            Text(event.title, color = palette.bright, fontSize = ctx.fontSize, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            val audio = event.audioUrl?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
            if (audio != null && onPlayTts != null) {
                val playing = ctx.playingTtsUrl == audio
                Row(
                    Modifier
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button) { onPlayTts(audio) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(if (playing) Icons.Filled.Stop else Icons.Filled.PlayArrow, if (playing) "Stop TTS" else "Play TTS", tint = color, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(if (playing) "Stop" else "TTS", color = palette.bright, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        event.board?.let { board ->
            VestaboardGrid(board, Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
        }
        val body = listOfNotNull(event.subtitle, event.message).joinToString("\n")
        if (body.isNotBlank()) {
            Text(body, color = palette.text, fontSize = ctx.fontSize, modifier = Modifier.padding(8.dp))
        }
        val url = event.url
        if (url != null && onUrl != null) {
            Row(
                Modifier.clickable(role = Role.Button) { onUrl(url) }.heightIn(min = 40.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (event.type.startsWith("VESTABOARD")) "Open the Vestaboard" else "Open the post", color = palette.link, fontSize = ctx.fontSize)
                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = palette.link, modifier = Modifier.padding(start = 4.dp).size(14.dp))
            }
        }
    }
}

fun tagColors(tagged: Set<String>): Map<String, Color> = tagged.mapNotNull { entry ->
    val nick = entry.substringBefore('=').lowercase()
    val colorName = entry.substringAfter('=', "").substringBefore('|').lowercase()
    val color = ChatRepository.TAG_COLORS[colorName] ?: return@mapNotNull null
    nick to Color(color)
}.toMap()

fun tagNotes(tagged: Set<String>): Map<String, String> = tagged.mapNotNull { entry ->
    val rest = entry.substringAfter('=', "")
    if ('|' !in rest) return@mapNotNull null
    val note = rest.substringAfter('|').trim()
    if (note.isEmpty()) return@mapNotNull null
    entry.substringBefore('=').lowercase() to note
}.toMap()
