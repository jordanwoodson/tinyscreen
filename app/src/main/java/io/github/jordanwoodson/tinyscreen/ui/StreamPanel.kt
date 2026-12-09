package io.github.jordanwoodson.tinyscreen.ui

import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.AsyncImage
import io.github.jordanwoodson.tinyscreen.R
import io.github.jordanwoodson.tinyscreen.player.RecentVod
import io.github.jordanwoodson.tinyscreen.player.VodBookmark
import io.github.jordanwoodson.tinyscreen.player.formatDuration
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.stream.LatestVod
import io.github.jordanwoodson.tinyscreen.stream.LinkParser
import io.github.jordanwoodson.tinyscreen.stream.Times
import io.github.jordanwoodson.tinyscreen.stream.TopEmbed
import io.github.jordanwoodson.tinyscreen.ui.theme.LocalBadgePalette
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.delay

enum class BadgeTone(val bg: Color, val fg: Color, val border: Color) {
    Danger(Color(0xFF3B1219), Color(0xFFFF9592), Color(0xFF72232D)),
    Neutral(Color(0xFF212225), Color(0xFFAFB3BA), Color(0xFF363A3F)),
    Primary(Color(0xFF0D2847), Color(0xFF70B8FF), Color(0xFF104D87)),
}

@DrawableRes
fun platformIcon(platform: String): Int? = when (Embed.basePlatform(platform)) {
    "kick" -> R.drawable.ic_platform_kick
    "twitch" -> R.drawable.ic_platform_twitch
    "youtube" -> R.drawable.ic_platform_youtube
    "rumble" -> R.drawable.ic_platform_rumble
    "facebook" -> R.drawable.ic_platform_facebook
    "vimeo" -> R.drawable.ic_platform_vimeo
    else -> null
}

@Composable
fun Badge(text: String, tone: BadgeTone, icon: Int? = null) {
    val palette = LocalBadgePalette.current
    val colors = when (tone) {
        BadgeTone.Danger -> palette.danger
        BadgeTone.Neutral -> palette.neutral
        BadgeTone.Primary -> palette.primary
    }
    Row(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(colors.bg)
            .border(BorderStroke(1.dp, colors.border), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(painterResource(icon), null, tint = colors.fg, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, color = colors.fg, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
fun UptimeBadge(start: Instant) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val visible = LocalPanelsVisible.current
    LaunchedEffect(start, visible, lifecycle) {
        if (visible) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                delay(1_000)
            }
        }
    }
    val secs = Duration.between(start, Instant.ofEpochMilli(now)).seconds.coerceAtLeast(0)
    Badge("%02d:%02d:%02d".format(secs / 3600, (secs % 3600) / 60, secs % 60), BadgeTone.Neutral)
}

private val viewersFormat: NumberFormat = NumberFormat.getIntegerInstance()

fun formatViewers(n: Int) = "${viewersFormat.format(n)} Viewers"

/** Badges, title and buttons shown under the player (#stream-controls). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StreamControls(
    content: Content,
    resolvedTitle: String?,
    resolvedSubtitle: String?,
    usingWebPlayer: Boolean,
    canTogglePlayer: Boolean,
    momentUrl: (() -> String?)?,
    onChangePlatform: () -> Unit,
    onCloseEmbed: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onShare: (String) -> Unit,
    onTogglePlayer: () -> Unit,
    onReload: () -> Unit,
    modifier: Modifier = Modifier,
    canGoBack: Boolean = false,
    canGoForward: Boolean = false,
    onGoBack: () -> Unit = {},
    onGoForward: () -> Unit = {},
    onBookmark: (() -> Unit)? = null,
    onWatchSecondary: (() -> Unit)? = null,
    /** In a narrow column, where buttons beside the title would squeeze it to a few words. */
    buttonsBelowTitle: Boolean = false,
    /** In portrait on a phone, start as a single compact bar that expands on tap to save vertical room for chat. */
    collapsible: Boolean = false,
    /** Unfolded: the badges take a second line rather than scrolling sideways. */
    wrapBadges: Boolean = false,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val showFull = !collapsible || expanded
    val title = when (content) {
        is Content.Embedded -> content.meta?.metadata?.title ?: resolvedTitle
            ?: "Embedding ${content.meta?.metadata?.displayName ?: content.embed.displayId}"
        is Content.Host -> content.hosting.title ?: "Hosting ${content.hosting.displayName}"
        is Content.Live -> content.entry.statusText ?: "Destiny is live"
        Content.Offline -> "Destiny is offline"
    }
    // What you can do with what's playing sits by its title; everything else is under More
    val buttons: @Composable (Modifier) -> Unit = { first ->
        if (content is Content.Embedded) {
            TitleButton("Close Embed", Icons.Filled.Close, onClick = onCloseEmbed, modifier = first)
        }
        if (content is Content.Live && content.allLive.size >= 2) {
            TitleButton("Change Platform", Icons.Filled.SyncAlt, onClick = onChangePlatform, modifier = first)
        }
    }
    val more: @Composable () -> Unit = {
        var menu by remember { mutableStateOf(false) }
        Box {
            IconButton(onClick = { menu = true }, modifier = if (collapsible && !showFull) Modifier.size(40.dp) else Modifier) {
                Icon(Icons.Filled.MoreVert, "More", modifier = if (collapsible && !showFull) Modifier.size(19.dp) else Modifier)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                val embed = content.embed
                if (embed != null) {
                    if (canTogglePlayer) {
                        DropdownMenuItem(
                            text = { Text(if (usingWebPlayer) "Use native player" else "Use web player") },
                            leadingIcon = { Icon(if (usingWebPlayer) Icons.Filled.SmartDisplay else Icons.Filled.Language, null) },
                            onClick = { menu = false; onTogglePlayer() },
                        )
                    }
                    if (embed.platform != "kick-clip") {
                        DropdownMenuItem(
                            text = { Text("Reload stream") },
                            leadingIcon = { Icon(Icons.Filled.Refresh, null) },
                            onClick = { menu = false; onReload() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Share") },
                        leadingIcon = { Icon(Icons.Filled.Share, null) },
                        onClick = { menu = false; onShare(embed.bigscreenUrl) },
                    )
                    if (momentUrl != null) {
                        DropdownMenuItem(
                            text = { Text("Share this moment") },
                            leadingIcon = { Icon(Icons.Filled.Share, null) },
                            onClick = { menu = false; momentUrl()?.let(onShare) },
                        )
                    }
                    if (onBookmark != null) {
                        DropdownMenuItem(
                            text = { Text("Bookmark this moment") },
                            leadingIcon = { Icon(Icons.Filled.BookmarkAdd, null) },
                            onClick = { menu = false; onBookmark() },
                        )
                    }
                    if (onWatchSecondary != null) {
                        DropdownMenuItem(
                            text = { Text("Watch in 2nd slot") },
                            leadingIcon = { Icon(Icons.Filled.PictureInPictureAlt, null) },
                            onClick = { menu = false; onWatchSecondary() },
                        )
                    }
                    platformPageUrl(embed)?.let { url ->
                        DropdownMenuItem(
                            text = { Text("Open on ${embed.platformName}") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null) },
                            onClick = { menu = false; onOpenUrl(url) },
                        )
                    }
                }
                DropdownMenuItem(
                    text = { Text("Open destiny.gg/bigscreen") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null) },
                    onClick = { menu = false; onOpenUrl(embed?.bigscreenUrl ?: "https://www.destiny.gg/bigscreen") },
                )
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Subscribe") },
                    leadingIcon = { Icon(Icons.Filled.Star, null) },
                    onClick = { menu = false; onOpenUrl("https://www.destiny.gg/subscribe") },
                )
                DropdownMenuItem(
                    text = { Text("Donate") },
                    leadingIcon = { Icon(Icons.Filled.AttachMoney, null) },
                    onClick = { menu = false; onOpenUrl("https://www.destiny.gg/donate") },
                )
            }
        }
    }

    if (!showFull) {
        Row(
            modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .clickable(role = Role.Button, onClickLabel = "Expand stream details") { expanded = true }
                .padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (content) {
                is Content.Embedded -> Badge("Embed", BadgeTone.Danger, platformIcon(content.embed.platform))
                is Content.Host -> Badge("Host", BadgeTone.Danger, platformIcon(content.hosting.platform ?: ""))
                is Content.Live -> Badge(if (content.premiere) "Premiere" else "Live", BadgeTone.Danger, platformIcon(content.entry.platform ?: ""))
                Content.Offline -> Badge("Offline", BadgeTone.Neutral)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.Filled.ExpandMore,
                "Show stream details",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp).size(18.dp),
            )
            if (content is Content.Embedded) {
                IconButton(onClick = onCloseEmbed, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Filled.Close, "Close Embed", modifier = Modifier.size(19.dp))
                }
            } else if (content is Content.Live && content.allLive.size >= 2) {
                IconButton(onClick = onChangePlatform, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Filled.SyncAlt, "Change Platform", modifier = Modifier.size(19.dp))
                }
            }
            more()
        }
        return
    }

    Column(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .then(
                if (collapsible) Modifier.clickable(role = Role.Button, onClickLabel = "Collapse stream details") { expanded = false }
                else Modifier,
            )
            .padding(start = 12.dp, top = 8.dp),
    ) {
        val badges: @Composable () -> Unit = {
            when (content) {
                is Content.Embedded -> {
                    val meta = content.meta?.metadata
                    Badge("Embed", BadgeTone.Danger)
                    content.meta?.streamViewers?.let { Badge(formatViewers(it), BadgeTone.Neutral) }
                    if (meta?.live == true) Times.parse(meta.createdDate)?.let { UptimeBadge(it) }
                    Badge(content.embed.platformName, BadgeTone.Primary, platformIcon(content.embed.platform))
                    embedOwnerLabel(content.embed, meta?.displayName, resolvedSubtitle)?.let { Badge(it, BadgeTone.Neutral) }
                }
                is Content.Host -> {
                    val h = content.hosting
                    Badge("Host", BadgeTone.Danger)
                    h.viewers?.let { Badge(formatViewers(it), BadgeTone.Neutral) }
                    Times.parse(h.streamStartedAt)?.let { UptimeBadge(it) }
                    Badge(Embed.platformName(h.platform ?: ""), BadgeTone.Primary, platformIcon(h.platform ?: ""))
                    Badge(h.displayName ?: h.id ?: "", BadgeTone.Neutral)
                }
                is Content.Live -> {
                    Badge(if (content.premiere) "Premiere" else "Live", BadgeTone.Danger)
                    val viewers = content.allLive.mapNotNull { it.viewers }
                    if (viewers.isNotEmpty()) Badge(formatViewers(viewers.sum()), BadgeTone.Neutral)
                    content.allLive.mapNotNull { Times.parse(it.startedAt) }.minOrNull()?.let { UptimeBadge(it) }
                    content.allLive.forEach { s ->
                        val p = s.platform ?: return@forEach
                        Badge(
                            Embed.platformName(p),
                            if (p == content.entry.platform) BadgeTone.Primary else BadgeTone.Neutral,
                            platformIcon(p),
                        )
                    }
                    Badge("destiny", BadgeTone.Neutral)
                }
                Content.Offline -> Unit
            }
        }
        if (wrapBadges) {
            // With room to spare under them, every badge shows rather than the last few scrolling out of sight
            FlowRow(
                Modifier.fillMaxWidth().padding(end = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) { badges() }
        } else {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(end = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) { badges() }
        }
        val hasButtons = content is Content.Embedded || (content is Content.Live && content.allLive.size >= 2)
        if (buttonsBelowTitle && hasButtons) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, end = 12.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                buttons(Modifier)
                if (canGoBack) {
                    IconButton(onClick = onGoBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Previous stream") }
                }
                if (canGoForward) {
                    IconButton(onClick = onGoForward) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "Next stream") }
                }
                Spacer(Modifier.weight(1f))
                if (collapsible) {
                    IconButton(onClick = { expanded = false }) {
                        Icon(Icons.Filled.ExpandLess, "Collapse stream details", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                more()
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(vertical = 6.dp),
                )
                if (canGoBack) {
                    IconButton(onClick = onGoBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Previous stream") }
                }
                if (canGoForward) {
                    IconButton(onClick = onGoForward) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "Next stream") }
                }
                buttons(Modifier.padding(start = 8.dp))
                if (collapsible) {
                    IconButton(onClick = { expanded = false }) {
                        Icon(Icons.Filled.ExpandLess, "Collapse stream details", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                more()
            }
        }
    }
}

fun platformPageUrl(embed: Embed): String? = when (embed.platform) {
    "kick-clip" -> embed.id.split("/clips/", limit = 2).takeIf { it.size == 2 }?.let { (channel, clip) ->
        "https://kick.com/${Uri.encode(channel)}/clips/${Uri.encode(clip)}"
    }
    "kick" -> "https://kick.com/${embed.id}"
    // Old Kick VOD ids no longer open on kick.com: link the new one when it is known
    "kick-vod" -> io.github.jordanwoodson.tinyscreen.stream.resolvers.KickVodResolver.currentEmbedId(embed.id).split('/')
        .let { if (it.size == 2) "https://kick.com/${it[0]}/videos/${it[1]}" else null }
    "twitch" -> "https://www.twitch.tv/${embed.id}"
    "twitch-vod" -> "https://www.twitch.tv/videos/${embed.id}"
    "twitch-clip" -> "https://clips.twitch.tv/${embed.id}"
    "youtube" -> "https://www.youtube.com/watch?v=${embed.id}"
    "rumble" -> "https://rumble.com/embed/${embed.id}"
    "vimeo" -> "https://vimeo.com/${embed.id}"
    "facebook" -> "https://www.facebook.com/${embed.id}"
    "linkers" -> "https://linkers.ooo/streaming/channels/${Uri.encode(embed.id)}"
    else -> null
}

/** Compact to look at, with the button's usual 48dp touch target around it. */
@Composable
private fun TitleButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
        modifier = modifier,
    ) {
        Icon(icon, null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 13.sp, maxLines = 1)
    }
}

/** The "top embeds" strip above chat. */
@Composable
fun TopEmbedsRow(embeds: List<TopEmbed>, current: Embed?, onSelect: (Embed) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 38.dp)
            .background(scheme.surfaceContainerLow)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (embeds.isEmpty()) {
            Text("No Embeds", color = scheme.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp))
        }
        embeds.forEach { e ->
            val selected = current?.matches(e.platform, e.mediaItem?.identifier?.mediaId ?: e.id) == true
            val tint = if (selected) scheme.onSurface else scheme.onSurfaceVariant
            // The open embed scrolls into sight, as the open chat tab does
            val bring = remember { BringIntoViewRequester() }
            LaunchedEffect(selected) { if (selected) bring.bringIntoView() }
            Row(
                Modifier
                    .bringIntoViewRequester(bring)
                    .heightIn(min = 32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) scheme.surfaceContainerHighest else Color.Transparent)
                    .selectable(selected = selected, role = Role.Tab) { onSelect(e.embed) }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                platformIcon(e.platform)?.let { Icon(painterResource(it), null, tint = tint, modifier = Modifier.size(14.dp)) }
                Spacer(Modifier.width(5.dp))
                Text(
                    e.displayName,
                    color = tint,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 160.dp),
                )
                e.streamViewers?.let {
                    Spacer(Modifier.width(6.dp))
                    ViewerCount(it, tint.copy(alpha = 0.75f))
                }
            }
        }
    }
}

/**
 * A live embed's own viewer count from its platform, the number the stream details show as "N Viewers".
 * Embeds still keep chat's order (most chatters watching first), so the counts can run out of order.
 */
@Composable
private fun ViewerCount(viewers: Int, color: Color) {
    val label = if (viewers == 1) "1 viewer" else "${viewersFormat.format(viewers)} viewers"
    Row(Modifier.clearAndSetSemantics { contentDescription = label }, verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Visibility, null, tint = color, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(3.dp))
        Text(viewersFormat.format(viewers), color = color, fontSize = 11.sp, lineHeight = 14.sp)
    }
}

/**
 * What else there is to watch, for the room the unfolded layouts have beside or under the video:
 * the top embeds, Destiny's past streams and his latest uploads, each with its picture. A wide pane
 * shows them as cards, a narrow one (the rail beside chat) as rows.
 */
@Composable
fun BrowsePane(
    /** Null with "Show top embeds" off. */
    embeds: List<TopEmbed>?,
    vods: List<LatestVod>,
    videos: List<LatestVod>,
    current: Embed?,
    onSelect: (Embed) -> Unit,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
    /**
     * Long-press on an item when unfolded opens it in the secondary dual-stream slot, with its title
     * when the list has one. Offered only for what the slot can play.
     */
    onSecondary: ((Embed, String?) -> Unit)? = null,
    recentVods: List<RecentVod> = emptyList(),
    bookmarks: List<VodBookmark> = emptyList(),
    onResumeVod: ((RecentVod) -> Unit)? = null,
    onOpenBookmark: ((VodBookmark) -> Unit)? = null,
    onRemoveBookmark: ((String) -> Unit)? = null,
    backgroundColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
) {
    val scheme = MaterialTheme.colorScheme
    val pastStreams = vods.filter { it.embedUrl != null && !it.inProgress }
    val uploads = videos.filter { it.embedUrl != null }
    BoxWithConstraints(modifier.background(backgroundColor)) {
        val cards = maxWidth >= SHELF_CARDS_MIN_WIDTH
        // Out of 12 grid columns, so cards and the rows two abreast share one grid
        val cardSpan = if (!cards) SHELF_COLUMNS else SHELF_COLUMNS / shelfCardColumns(maxWidth)
        val rowSpan = if (cards) SHELF_COLUMNS / 2 else SHELF_COLUMNS
        LazyVerticalGrid(
            columns = GridCells.Fixed(SHELF_COLUMNS),
            contentPadding = PaddingValues(start = 6.dp, end = 6.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            fun header(text: String) = item(key = "h:$text", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                Text(
                    text,
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(start = 6.dp, top = 10.dp, bottom = 4.dp).semantics { heading() },
                )
            }
            if (recentVods.isNotEmpty() && onResumeVod != null) {
                header("Continue watching")
                item(key = "continue-watching-row", span = { GridItemSpan(maxLineSpan) }, contentType = "continue-watching") {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        recentVods.take(6).forEach { vod ->
                            Surface(
                                color = scheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.width(180.dp).clickable { onResumeVod(vod) },
                            ) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(vod.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                    Text("${vod.embed.platformName} · ${formatDuration(vod.positionMs)}", fontSize = 11.sp, color = scheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
            if (bookmarks.isNotEmpty() && onOpenBookmark != null && onRemoveBookmark != null) {
                header("Bookmarks")
                items(bookmarks, key = { bm -> "bm:${bm.id}" }, span = { GridItemSpan(maxLineSpan) }, contentType = { "bookmark" }) { bm ->
                    ListItem(
                        headlineContent = { Text(bm.note.ifBlank { bm.title }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text("${bm.embed.platformName} · ${formatDuration(bm.positionMs)} · ${bm.title}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingContent = {
                            IconButton(onClick = { onRemoveBookmark(bm.id) }) { Icon(Icons.Filled.Delete, "Remove bookmark") }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { onOpenBookmark(bm) },
                    )
                }
            }
            if (embeds != null) {
                header("Top embeds")
                if (embeds.isEmpty()) {
                    item(key = "empty-embeds", span = { GridItemSpan(maxLineSpan) }) {
                        Text("No Embeds", color = scheme.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp))
                    }
                }
                items(embeds, key = { e -> "e:${e.platform}:${e.id}" }, span = { GridItemSpan(cardSpan) }, contentType = { "embed" }) { e ->
                    ShelfItem(
                        card = cards,
                        title = e.displayName,
                        subtitle = e.metadata?.title?.takeIf { it.isNotBlank() },
                        thumbnail = e.metadata?.previewUrl,
                        platform = e.platform,
                        live = e.metadata?.live == true,
                        viewers = e.streamViewers,
                        selected = current?.matches(e.platform, e.mediaItem?.identifier?.mediaId ?: e.id) == true,
                        onClick = { onSelect(e.embed) },
                        onLongClick = onSecondary?.takeIf { e.embed.canPlayInSecondSlot() }?.let { openSecond ->
                            { openSecond(e.embed, e.metadata?.title?.takeIf { it.isNotBlank() }) }
                        },
                    )
                }
            }
            if (pastStreams.isNotEmpty()) {
                header("Past streams")
                // Rows even in a wide pane: Kick gives every stream the channel's one picture
                items(pastStreams, key = { vod -> "v:${vod.platform}:${vod.id ?: vod.embedUrl}" }, span = { GridItemSpan(rowSpan) }, contentType = { "vod" }) { vod ->
                    val parsedEmbed = remember(vod.embedUrl) { vod.embedUrl?.let(LinkParser::parse) }
                    ShelfItem(
                        card = false,
                        title = vod.title ?: "Untitled stream",
                        subtitle = listOfNotNull(
                            vod.platform?.let(Embed::platformName),
                            fromNow(Times.parse(vod.streamEndTime)).takeIf { it.isNotEmpty() },
                        ).joinToString(" · ").takeIf { it.isNotEmpty() },
                        thumbnail = vod.mediumThumbnailUrl,
                        platform = vod.platform,
                        titleLines = 2,
                        onClick = { vod.embedUrl?.let(onOpenLink) },
                        onLongClick = if (onSecondary != null && parsedEmbed?.canPlayInSecondSlot() == true) ({ onSecondary(parsedEmbed, vod.title) }) else null,
                    )
                }
            }
            if (uploads.isNotEmpty()) {
                header("Latest videos")
                items(uploads, key = { video -> "u:${video.platform}:${video.id ?: video.embedUrl}" }, span = { GridItemSpan(cardSpan) }, contentType = { "video" }) { video ->
                    val parsedEmbed = remember(video.embedUrl) { video.embedUrl?.let(LinkParser::parse) }
                    ShelfItem(
                        card = cards,
                        title = video.title ?: "Untitled video",
                        subtitle = fromNow(Times.parse(video.publishDate)).takeIf { it.isNotEmpty() },
                        thumbnail = video.mediumThumbnailUrl,
                        platform = video.platform ?: "youtube",
                        selected = video.id != null && current?.matches(video.platform ?: "youtube", video.id) == true,
                        titleLines = 2,
                        onClick = { video.embedUrl?.let(onOpenLink) },
                        onLongClick = if (onSecondary != null && parsedEmbed?.canPlayInSecondSlot() == true) ({ onSecondary(parsedEmbed, video.title) }) else null,
                    )
                }
            }
        }
    }
}

/** Phone-friendly modal discover sheet exposing Top Embeds, Past Streams, Latest Videos, Continue Watching and Bookmarks. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseSheet(
    embeds: List<TopEmbed>,
    vods: List<LatestVod>,
    videos: List<LatestVod>,
    recentVods: List<RecentVod>,
    bookmarks: List<VodBookmark>,
    current: Embed?,
    onSelect: (Embed) -> Unit,
    onOpenLink: (String) -> Unit,
    onResumeVod: (RecentVod) -> Unit,
    onOpenBookmark: (VodBookmark) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val q = query.trim()
    val filteredEmbeds = remember(embeds, q) {
        if (q.isEmpty()) embeds else embeds.filter {
            it.displayName.contains(q, true) || it.metadata?.title?.contains(q, true) == true || it.platform.contains(q, true)
        }
    }
    val filteredVods = remember(vods, q) {
        if (q.isEmpty()) vods else vods.filter { it.title?.contains(q, true) == true }
    }
    val filteredVideos = remember(videos, q) {
        if (q.isEmpty()) videos else videos.filter { it.title?.contains(q, true) == true }
    }
    val filteredBookmarks = remember(bookmarks, q) {
        if (q.isEmpty()) bookmarks else bookmarks.filter { it.title.contains(q, true) || it.note.contains(q, true) }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.88f).imePadding()) {
            Text("Browse", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = if (query.isNotEmpty()) {
                    { IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "Clear") } }
                } else null,
                placeholder = { Text("Search streams, VODs, uploads, bookmarks") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            BrowsePane(
                embeds = filteredEmbeds,
                vods = filteredVods,
                videos = filteredVideos,
                current = current,
                onSelect = { onDismiss(); onSelect(it) },
                onOpenLink = { onDismiss(); onOpenLink(it) },
                recentVods = if (q.isEmpty()) recentVods else emptyList(),
                bookmarks = filteredBookmarks,
                onResumeVod = { onDismiss(); onResumeVod(it) },
                onOpenBookmark = { onDismiss(); onOpenBookmark(it) },
                onRemoveBookmark = onRemoveBookmark,
                backgroundColor = Color.Transparent,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
    }
}

private const val SHELF_COLUMNS = 12
private val SHELF_CARDS_MIN_WIDTH = 400.dp

/** As many cards across as fit at a width their titles still read at; a divisor of [SHELF_COLUMNS]. */
internal fun shelfCardColumns(width: Dp): Int = when ((width / 158.dp).toInt()) {
    in Int.MIN_VALUE..2 -> 2
    3 -> 3
    4, 5 -> 4
    else -> 6
}

/** One thing to watch in [BrowsePane]: its picture over its name as a [card], or beside it as a row. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShelfItem(
    card: Boolean,
    title: String,
    subtitle: String?,
    thumbnail: String?,
    platform: String?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    live: Boolean = false,
    /** The stream's own viewer count, for a live top embed. */
    viewers: Int? = null,
    selected: Boolean = false,
    /** A channel's name fits on one line; a video's title is the whole of what it says. */
    titleLines: Int = 1,
) {
    val scheme = MaterialTheme.colorScheme
    val tint = if (selected) scheme.onSurface else scheme.onSurfaceVariant
    val shape = RoundedCornerShape(10.dp)
    val frame = Modifier
        .fillMaxWidth()
        .padding(vertical = 2.dp)
        .clip(shape)
        .background(if (selected) scheme.surfaceContainerHighest else Color.Transparent)
        .then(
            if (onLongClick != null) {
                Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "Watch in 2nd slot")
            } else {
                Modifier.selectable(selected = selected, role = Role.Tab, onClick = onClick)
            },
        )
    val name: @Composable (Modifier) -> Unit = { modifier ->
        Row(modifier) {
            platformIcon(platform ?: "")?.let {
                // Beside the first line, however many the title takes
                Icon(painterResource(it), null, tint = tint, modifier = Modifier.padding(top = 2.dp).size(13.dp))
                Spacer(Modifier.width(5.dp))
            }
            Text(title, color = scheme.onSurface, fontSize = 13.sp, lineHeight = 17.sp, maxLines = titleLines, overflow = TextOverflow.Ellipsis)
        }
    }
    val count: @Composable (Color) -> Unit = { color -> if (viewers != null) ViewerCount(viewers, color) }
    if (card) {
        Column(frame.padding(6.dp)) {
            Box {
                Thumbnail(thumbnail, platform, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                if (live) {
                    Text(
                        "LIVE",
                        color = Color.White,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.TopStart).padding(5.dp).background(Color(0xFFC62828), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
                if (viewers != null) {
                    Box(Modifier.align(Alignment.BottomEnd).padding(5.dp).background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp)) {
                        count(Color.White)
                    }
                }
            }
            name(Modifier.padding(top = 6.dp))
            if (subtitle != null) {
                Text(subtitle, color = scheme.onSurfaceVariant, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    } else {
        Row(frame.heightIn(min = 52.dp).padding(horizontal = 6.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Thumbnail(thumbnail, platform, Modifier.width(72.dp).aspectRatio(16f / 9f))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                name(Modifier)
                if (subtitle != null) {
                    Text(subtitle, color = scheme.onSurfaceVariant, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (viewers != null) {
                Spacer(Modifier.width(8.dp))
                count(tint.copy(alpha = 0.8f))
            }
        }
    }
}

/** A stream's picture, with its platform's mark standing in until (or unless) the picture loads. */
@Composable
private fun Thumbnail(url: String?, platform: String?, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier.clip(RoundedCornerShape(6.dp)).background(scheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        platformIcon(platform ?: "")?.let {
            Icon(painterResource(it), null, tint = scheme.onSurfaceVariant.copy(alpha = 0.5f), modifier = Modifier.size(18.dp))
        }
        if (url != null) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        }
    }
}

/** Sleeping Destiny with the latest VOD card, as on the site when offline. */
@Composable
fun OfflinePanel(vod: LatestVod?, onOpenVod: (String) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.background(Color(0xFF18428D))) {
        val desat = remember { ColorMatrix().apply { setToSaturation(0.3f) } }
        val cardWidth = minOf(300.dp, maxWidth * 0.6f)
        val centred = minOf(360.dp, maxWidth / 2)
        // In a narrow player (the cover screen, one page of a half-open fold) the VOD card would lie
        // over Destiny's face: he moves to the corner the card leaves free
        val beside = minOf(centred, maxWidth - cardWidth - 28.dp, maxHeight).coerceAtLeast(96.dp)
        val crowded = vod?.embedUrl != null && (maxWidth - centred) / 2 < cardWidth + 20.dp && maxHeight < 320.dp
        // Bundled: the site's copy has a hashed file name that changes with each of their deploys
        Image(
            painter = painterResource(R.drawable.sleeping_destiny),
            contentDescription = "Destiny is offline",
            colorFilter = ColorFilter.colorMatrix(desat),
            modifier = Modifier.align(if (crowded) Alignment.BottomEnd else Alignment.Center).width(if (crowded) beside else centred).aspectRatio(1f),
            contentScale = ContentScale.Fit,
        )
        if (vod?.embedUrl != null) {
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .widthIn(max = cardWidth)
                    .clickable { onOpenVod(vod.embedUrl) },
            ) {
                Column(Modifier.padding(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("LATEST VOD", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        Spacer(Modifier.width(6.dp))
                        Text(fromNow(Times.parse(vod.streamEndTime)), color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                    }
                    Row(Modifier.padding(top = 6.dp)) {
                        Box(
                            Modifier
                                .width(96.dp)
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.White.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            platformIcon(vod.platform ?: "")?.let {
                                Icon(painterResource(it), null, tint = Color.White.copy(alpha = 0.45f), modifier = Modifier.size(18.dp))
                            }
                            if (vod.mediumThumbnailUrl != null) {
                                AsyncImage(
                                    model = vod.mediumThumbnailUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.matchParentSize(),
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                platformIcon(vod.platform ?: "")?.let {
                                    Icon(painterResource(it), null, tint = Color.White, modifier = Modifier.size(12.dp))
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text("destiny", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                            }
                            Text(vod.title ?: "", color = Color.White, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BlockedPanel(reason: String, onClose: (() -> Unit)?, modifier: Modifier = Modifier) {
    Column(
        modifier.background(Color(0xFF500F1C)).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.Block, null, tint = Color.White, modifier = Modifier.size(56.dp))
        Text("THIS CONTENT IS BLOCKED", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
        if (reason.isNotBlank()) {
            Text(reason, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        }
        // The way out is here too: sideways on a phone, the Close Embed button under the video isn't shown
        if (onClose != null) {
            FilledTonalButton(
                onClick = onClose,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = Color.White.copy(alpha = 0.16f),
                    contentColor = Color.White,
                ),
                modifier = Modifier.padding(top = 10.dp),
            ) { Text("Back to Destiny's stream") }
        }
    }
}

fun fromNow(instant: Instant?): String {
    instant ?: return ""
    val secs = Duration.between(instant, Instant.now()).seconds
    return when {
        secs < 45 -> "a few seconds ago"
        secs < 90 -> "a minute ago"
        secs < 45 * 60 -> "${(secs + 30) / 60} minutes ago"
        secs < 90 * 60 -> "an hour ago"
        secs < 22 * 3600 -> "${(secs + 1800) / 3600} hours ago"
        secs < 36 * 3600 -> "a day ago"
        secs < 26 * 86400 -> "${(secs + 43200) / 86400} days ago"
        secs < 46 * 86400 -> "a month ago"
        secs < 320 * 86400 -> "${(secs / 86400 + 15) / 30} months ago"
        secs < 548 * 86400 -> "a year ago"
        else -> "${secs / 86400 / 365} years ago"
    }
}

@Composable
fun FillBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

/**
 * Who is behind the embed, for the badge after its platform: the channel's name from the live list, the
 * uploader the player found, or the channel in the link. Null for a video nothing has named yet, whose
 * id would mean nothing to a reader.
 */
internal fun embedOwnerLabel(embed: Embed, listedName: String?, resolvedSubtitle: String?): String? {
    listedName?.takeIf { it.isNotBlank() }?.let { return it }
    // Resolvers describe a stream as "<channel or uploader> · <platform>"
    resolvedSubtitle?.takeIf { " · " in it }?.substringBefore(" · ")
        ?.takeIf { it.isNotBlank() && it != embed.platformName }
        ?.let { return it }
    return when (embed.platform) {
        "twitch", "kick", "kick-vod", "angelthump", "linkers" -> embed.displayId
        "kick-clip", "facebook" -> embed.id.substringBefore('/')
        else -> null
    }
}
