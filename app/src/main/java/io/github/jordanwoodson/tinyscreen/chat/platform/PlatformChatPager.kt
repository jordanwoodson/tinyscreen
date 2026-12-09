package io.github.jordanwoodson.tinyscreen.chat.platform

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.isNotEmpty
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.jordanwoodson.tinyscreen.chat.VodChatReplayPane
import io.github.jordanwoodson.tinyscreen.settings.AppSettings
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.stream.LinkParser
import io.github.jordanwoodson.tinyscreen.stream.Times
import io.github.jordanwoodson.tinyscreen.ui.BigscreenViewModel
import io.github.jordanwoodson.tinyscreen.ui.LocalPanelsVisible
import io.github.jordanwoodson.tinyscreen.ui.platformIcon
import io.github.jordanwoodson.tinyscreen.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** DGG-specific actions shown in the chat header and its overflow menu. */
class DggHeaderActions(
    val nick: String?,
    val unreadWhispers: Int,
    val watchingOnly: Boolean,
    val onWhispers: () -> Unit,
    /** Null when web chat is active. */
    val onUsers: (() -> Unit)?,
    /** Null when web chat is active. */
    val onSearchChat: (() -> Unit)? = null,
    /** Null when web chat is active. */
    val onToggleWatchingOnly: (() -> Unit)?,
    val onLogin: () -> Unit,
    val onSwitchAccount: () -> Unit,
    val onLogout: () -> Unit,
)

/**
 * What the strip above chat offers besides the tabs: the app menu, optional quick action (like
 * Chat-only mode in portrait), DGG chat/account actions, and the layout's own actions.
 */
class ChatBar(
    val onMenu: () -> Unit,
    /** Reconnects destiny.gg chat; null when there's nothing to reconnect (web chat). */
    val onReconnect: (() -> Unit)?,
    val items: List<ChatBarItem> = emptyList(),
    val dgg: DggHeaderActions? = null,
    val quickAction: ChatBarItem? = null,
    /** Hides the tab strip temporarily when vertical space is ultra-tight (landscape + keyboard). */
    val hideStrip: Boolean = false,
    /** Moves the tab/action strip to the bottom of the chat pane for one-handed thumb reach. */
    val barAtBottom: Boolean = false,
    /** Shows inline Whispers/Users/quick-action icon buttons on the strip when space permits. */
    val showInlineActions: Boolean = true,
)

class ChatBarItem(val label: String, val icon: ImageVector, val checked: Boolean = false, val onClick: () -> Unit)

/**
 * destiny.gg chat ([dggChat]) plus a tab for each platform chat that makes sense right now: swipe or
 * tap between them. Every page stays composed, so destiny.gg chat isn't torn down while another tab
 * is shown; platform WebViews live in [PlatformWebViews] and survive rotation and hidden chat.
 */
@Composable
fun PlatformChatPager(
    vm: BigscreenViewModel,
    settings: AppSettings,
    bar: ChatBar,
    onOpenEmbed: (Embed) -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
    dggChat: @Composable (Modifier) -> Unit,
) {
    val model: PlatformChatViewModel = viewModel()
    if (!settings.platformChatTabs) {
        LaunchedEffect(Unit) { model.lookUp(emptySet()); model.webViews.retain(emptySet()) }
        Column(modifier) {
            if (!bar.hideStrip && !bar.barAtBottom) {
                ChatTabStrip(tabs = listOf(ChatTab.Dgg), selected = 0, onSelect = {}, bar = bar, tabMenu = null)
            }
            dggChat(Modifier.weight(1f).fillMaxWidth())
            if (!bar.hideStrip && bar.barAtBottom) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ChatTabStrip(tabs = listOf(ChatTab.Dgg), selected = 0, onSelect = {}, bar = bar, tabMenu = null)
            }
        }
        return
    }
    SideEffect { model.webViews.adblock = settings.adblock }

    val info by vm.streamInfo.collectAsState()
    val content by vm.content.collectAsState()
    val vods by vm.vods.collectAsState()
    val found by model.found.collectAsState()
    val vodStartMs = remember(content, vods) {
        val embed = (content as? io.github.jordanwoodson.tinyscreen.ui.Content.Embedded)?.embed ?: return@remember null
        // A Kick VOD may be open under its old id or its new one
        val match = vods.firstOrNull { vod -> !vod.inProgress && vod.plays(embed) }
        Times.parse(match?.streamStartTime)?.toEpochMilli()
    }
    val isDark = LocalIsDarkTheme.current
    val options = ChatTabOptions(hidden = settings.hiddenChatPlatforms, otherStreams = settings.otherStreamChatTab)
    val computed = remember(info, content, found, options, vodStartMs, isDark) { PlatformChats.tabs(info, content, found, options, vodStartMs, dark = isDark) }
    val tabs = computed.tabs
    val currentTabs by rememberUpdatedState(tabs)
    LaunchedEffect(computed.lookups) { model.lookUp(computed.lookups) }
    LaunchedEffect(tabs) { model.webViews.retain(tabs.mapNotNullTo(mutableSetOf()) { (it as? ChatTab.Platform)?.key }) }

    val openEmbed by rememberUpdatedState(onOpenEmbed)
    val openUrl by rememberUpdatedState(onOpenUrl)
    LaunchedEffect(model) {
        model.links.collect { url -> LinkParser.fromUrl(url)?.let(openEmbed) ?: openUrl(url) }
    }

    val pager = rememberPagerState(initialPage = tabs.indexOfFirst { it.key == model.selectedKey }.coerceAtLeast(0)) {
        currentTabs.size
    }
    val currentOther by rememberUpdatedState(computed.otherStream)
    LaunchedEffect(pager) {
        snapshotFlow { currentTabs.getOrNull(pager.currentPage)?.key }.collect { key ->
            if (key == null) return@collect
            // When the selected tab disappeared (bigscreen switched streams), the pager landing on a
            // neighbour isn't the user's choice
            val chosen = currentTabs.any { it.key == model.selectedKey }
            model.selectedKey = key
            if (chosen) model.followOtherStream = key == currentOther
        }
    }
    // Switching streams while reading the old stream's chat moves on to the new stream's chat. A YouTube
    // tab only appears once its live chat is confirmed, so this also covers that gap.
    LaunchedEffect(computed.otherStream) {
        val other = computed.otherStream ?: return@LaunchedEffect
        if (!model.followOtherStream) return@LaunchedEffect
        val index = tabs.indexOfFirst { it.key == other }
        if (index >= 0 && index != pager.currentPage) pager.scrollToPage(index)
    }
    val scope = rememberCoroutineScope()
    val selected = pager.currentPage.coerceAtMost(tabs.lastIndex)
    var onScreen by remember { mutableStateOf(true) }

    val tabMenu: (@Composable (dismiss: () -> Unit) -> Unit)? = (tabs[selected] as? ChatTab.Platform)?.let { tab ->
        { dismiss -> PlatformTabMenu(tab, model, onOpenUrl, dismiss) }
    }
    Column(modifier.onVisibilityChanged(minFractionVisible = 0.01f) { onScreen = it }) {
        if (!bar.hideStrip && !bar.barAtBottom) {
            ChatTabStrip(
                tabs = tabs,
                selected = selected,
                onSelect = { scope.launch { pager.animateScrollToPage(it) } },
                bar = bar,
                tabMenu = tabMenu,
            )
        }
        ChatPages(pager, tabs, model, vm, settings, dggChat, onOpenEmbed, onOpenUrl, Modifier.weight(1f).fillMaxWidth())
        if (!bar.hideStrip && bar.barAtBottom) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ChatTabStrip(
                tabs = tabs,
                selected = selected,
                onSelect = { scope.launch { pager.animateScrollToPage(it) } },
                bar = bar,
                tabMenu = tabMenu,
            )
        }
    }

    // Kept, not dismissed, while chat is out of sight (picture-in-picture)
    val signIn by model.signIn.collectAsState()
    signIn?.takeIf { onScreen }?.let { SignInScreen(it, model, onOpenUrl) }
}

@Composable
private fun ChatPages(
    pager: PagerState,
    tabs: List<ChatTab>,
    model: PlatformChatViewModel,
    vm: BigscreenViewModel,
    settings: AppSettings,
    dggChat: @Composable (Modifier) -> Unit,
    onOpenEmbed: (Embed) -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier,
) {
    HorizontalPager(
        state = pager,
        modifier = modifier,
        // Keep every page composed: leaving destiny.gg chat mustn't tear it down
        beyondViewportPageCount = tabs.size,
        key = { tabs.getOrNull(it)?.key ?: it },
    ) { page ->
        when (val tab = tabs.getOrNull(page)) {
            ChatTab.Dgg -> dggChat(Modifier.fillMaxSize())
            is ChatTab.VodReplay -> VodChatReplayPane(
                vodStartMs = tab.vodStartMs,
                vm = vm,
                selected = pager.currentPage == page && LocalPanelsVisible.current,
                settings = settings,
                onOpenEmbed = onOpenEmbed,
                onOpenUrl = onOpenUrl,
                modifier = Modifier.fillMaxSize(),
            )
            is ChatTab.Platform -> PlatformChatPage(tab, model, current = pager.currentPage == page, onOpenUrl = onOpenUrl)
            null -> Unit
        }
    }
}

@Composable
private fun PlatformChatPage(tab: ChatTab.Platform, model: PlatformChatViewModel, current: Boolean, onOpenUrl: (String) -> Unit) {
    // Created the first time the tab is shown, then kept
    var created by remember(tab.key) { mutableStateOf(model.webViews.has(tab.key)) }
    LaunchedEffect(current) { if (current) created = true }
    // Paused unless it's on screen: another page, picture-in-picture, hidden landscape chat and a
    // stopped app all leave the chat slot composed but out of sight
    var onScreen by remember { mutableStateOf(false) }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val active = created && current && onScreen && LocalPanelsVisible.current && lifecycle.isAtLeast(Lifecycle.State.STARTED)
    val signIn by model.signIn.collectAsState()
    val signedIn by produceState<Boolean?>(initialValue = null, signIn, tab.platform) {
        value = withContext(Dispatchers.IO) { signedIn(tab.platform) }
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerLowest).onVisibilityChanged(minFractionVisible = 0.01f) { onScreen = it }) {
        if (signedIn == false && tab.platform == "youtube" && !model.youTubeHintDismissed) {
            YouTubeAppHint(tab, onOpenUrl, onDismiss = { model.youTubeHintDismissed = true })
        }
        if (!created) return@Column
        val dark = LocalIsDarkTheme.current
        AndroidView(
            factory = { ctx ->
                FrameLayout(ctx).apply {
                    addView(model.webViews.obtain(tab, ctx), ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                }
            },
            update = { model.webViews.updateTab(tab, dark) },
            onRelease = { container ->
                // After rotating, the new layout may already have taken the WebView
                if (container.isNotEmpty()) {
                    container.removeAllViews()
                    model.webViews.release(tab.key)
                }
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        LaunchedEffect(active) { model.webViews.setActive(tab.key, active) }
        DisposableEffect(tab.key) { onDispose { model.webViews.setActive(tab.key, false) } }
    }
}

/** Google often refuses to sign in inside apps, so point at the YouTube app for chatting. */
@Composable
private fun YouTubeAppHint(tab: ChatTab.Platform, onOpenUrl: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Google may not let you sign in here. To chat, open the stream in the YouTube app.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(vertical = 6.dp),
        )
        TextButton(onClick = { openInApp(context, tab.watchUrl, onOpenUrl) }) { Text("Open app") }
        IconButton(onClick = onDismiss) {
            Icon(Icons.Filled.Close, "Dismiss", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * The one strip above chat: the app menu, the chat tabs, quick DGG/layout icons when wide enough,
 * and an overflow menu holding tab/account/layout actions.
 */
@Composable
private fun ChatTabStrip(
    tabs: List<ChatTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    bar: ChatBar,
    tabMenu: (@Composable (dismiss: () -> Unit) -> Unit)?,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val density = LocalDensity.current
    var stripWidthDp by remember { mutableStateOf(400.dp) }
    val onDgg = tabs.getOrNull(selected) is ChatTab.Dgg
    val dgg = bar.dgg.takeIf { onDgg }
    val reconnect = bar.onReconnect.takeIf { onDgg }
    val hasMenu = tabMenu != null || reconnect != null || dgg != null || bar.items.isNotEmpty()
    // Every tab stays in sight: first the tabs that aren't open shrink to their icons, then Whispers
    // and Users move into the ⋮ menu. Labels are measured at the current font size.
    val labelStyle = LocalTextStyle.current.merge(TextStyle(fontSize = TAB_LABEL_SIZE))
    val measurer = rememberTextMeasurer()
    val labelWidths = remember(tabs, labelStyle, density) {
        tabs.map { tab -> with(density) { measurer.measure(tabLabel(tab), labelStyle, maxLines = 1).size.width.toDp().value } }
    }
    val fit = fitChatStrip(
        stripWidth = stripWidthDp.value,
        fullTabs = tabs.indices.sumOf { i -> tabChipWidthDp(tabs[i], labelWidths[i], iconOnly = false, maxLabel = 140f).toDouble() }.toFloat(),
        compactTabs = tabs.indices.sumOf { i ->
            tabChipWidthDp(tabs[i], labelWidths[i], iconOnly = i != selected && tabHasIcon(tabs[i]), maxLabel = 96f).toDouble()
        }.toFloat(),
        gaps = 4f * (tabs.size - 1).coerceAtLeast(0),
        fixedActions = 40f + (if (hasMenu) 40f else 0f) + if (bar.showInlineActions && bar.quickAction != null) 40f else 0f,
        dggActions = if (dgg != null) 40f * (1 + if (dgg.onUsers != null) 1 else 0) else 0f,
        // A phone-wide column has room for the actions
        canInline = bar.showInlineActions && stripWidthDp >= 300.dp,
    )
    val showInlineActions = fit.inlineActions
    val compactTabs = tabs.size > 1 && fit.compactTabs
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .onSizeChanged { stripWidthDp = with(density) { it.width.toDp() } }
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = bar.onMenu, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Filled.Menu, "Menu", tint = muted, modifier = Modifier.size(20.dp))
        }
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { i, tab -> TabChip(tab, selected = i == selected, compact = compactTabs, onClick = { onSelect(i) }) }
        }
        if (dgg != null && showInlineActions) {
            IconButton(onClick = dgg.onWhispers, modifier = Modifier.size(40.dp)) {
                BadgedBox(badge = { if (dgg.unreadWhispers > 0) Badge { Text(if (dgg.unreadWhispers > 99) "99+" else "${dgg.unreadWhispers}") } }) {
                    Icon(Icons.Filled.Mail, "Whispers", tint = muted, modifier = Modifier.size(19.dp))
                }
            }
            dgg.onUsers?.let { openUsers ->
                IconButton(onClick = openUsers, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Filled.People, "Users", tint = muted, modifier = Modifier.size(19.dp))
                }
            }
        }
        if (bar.showInlineActions) {
            bar.quickAction?.let { action ->
                IconButton(onClick = action.onClick, modifier = Modifier.size(40.dp)) {
                    Icon(
                        action.icon,
                        action.label,
                        tint = if (action.checked) MaterialTheme.colorScheme.primary else muted,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
        var open by remember { mutableStateOf(false) }
        val dismiss = { open = false }
        if (hasMenu) {
            Box {
                val showDotOnMore = dgg != null && !showInlineActions && dgg.unreadWhispers > 0
                IconButton(onClick = { open = true }, modifier = Modifier.size(40.dp)) {
                    BadgedBox(badge = { if (showDotOnMore) Badge() }) {
                        Icon(Icons.Filled.MoreVert, "Chat options", tint = muted, modifier = Modifier.size(20.dp))
                    }
                }
                DropdownMenu(expanded = open, onDismissRequest = dismiss) {
                    tabMenu?.invoke(dismiss)
                    if (dgg != null) {
                        if (!showInlineActions) {
                            MenuItem(
                                if (dgg.unreadWhispers > 0) "Whispers (${dgg.unreadWhispers})" else "Whispers",
                                Icons.Filled.Mail,
                            ) { dismiss(); dgg.onWhispers() }
                            dgg.onUsers?.let { openUsers ->
                                MenuItem("Users", Icons.Filled.People) { dismiss(); openUsers() }
                            }
                        }
                        dgg.onSearchChat?.let { searchChat ->
                            MenuItem("Search chat", Icons.Filled.Search) { dismiss(); searchChat() }
                        }
                        dgg.onToggleWatchingOnly?.let { toggleWatching ->
                            DropdownMenuItem(
                                text = { Text("Same stream only") },
                                leadingIcon = { Icon(Icons.Filled.FilterAlt, null) },
                                trailingIcon = if (dgg.watchingOnly) {
                                    { Icon(Icons.Filled.Check, "On") }
                                } else {
                                    null
                                },
                                onClick = { dismiss(); toggleWatching() },
                            )
                        }
                    }
                    reconnect?.let { MenuItem("Reconnect chat", Icons.Filled.Refresh) { dismiss(); it() } }
                    if (dgg != null) {
                        HorizontalDivider()
                        if (dgg.nick != null) {
                            MenuItem("Switch account", Icons.Filled.SwitchAccount) { dismiss(); dgg.onSwitchAccount() }
                            MenuItem("Log out (${dgg.nick})", Icons.AutoMirrored.Filled.Logout) { dismiss(); dgg.onLogout() }
                        } else {
                            MenuItem("Log in to destiny.gg", Icons.AutoMirrored.Filled.Login) { dismiss(); dgg.onLogin() }
                        }
                    }
                    if ((tabMenu != null || reconnect != null || dgg != null) && bar.items.isNotEmpty()) HorizontalDivider()
                    bar.items.forEach { item ->
                        DropdownMenuItem(
                            text = { Text(item.label) },
                            leadingIcon = { Icon(item.icon, null) },
                            trailingIcon = if (item.checked) {
                                { Icon(Icons.Filled.Check, "On") }
                            } else {
                                null
                            },
                            onClick = { dismiss(); item.onClick() },
                        )
                    }
                }
            }
        }
    }
}

private fun tabLabel(tab: ChatTab): String = when (tab) {
    ChatTab.Dgg -> "DGG"
    is ChatTab.VodReplay -> "VOD Chat"
    is ChatTab.Platform -> tab.label
}

private val TAB_LABEL_SIZE = 12.sp

private fun tabHasIcon(tab: ChatTab): Boolean = tab !is ChatTab.Platform || platformIcon(tab.platform) != null

/**
 * The room a [TabChip] takes, in dp: 9dp padding each side, the 14dp icon, 5dp before a label of
 * [labelWidth] (cut at [maxLabel]), and never under the 48dp touch target.
 */
private fun tabChipWidthDp(tab: ChatTab, labelWidth: Float, iconOnly: Boolean, maxLabel: Float): Float {
    val icon = if (tabHasIcon(tab)) 14f else 0f
    val label = if (iconOnly) 0f else 5f + minOf(labelWidth, maxLabel)
    return maxOf(48f, 18f + icon + label)
}

/** Whether the DGG icons stay on the strip beside the tabs, and whether the tabs shrink to their icons. */
internal data class ChatStripFit(val inlineActions: Boolean, val compactTabs: Boolean)

/**
 * Fits the chat tabs and the strip's buttons into [stripWidth] (all in dp). [fixedActions] always
 * show (menu, ⋮, quick action); [dggActions] (Whispers, Users) move into the ⋮ menu when even the
 * shrunken tabs wouldn't fit beside them, and the tabs keep their labels when there's room for them.
 */
internal fun fitChatStrip(
    stripWidth: Float,
    fullTabs: Float,
    compactTabs: Float,
    gaps: Float,
    fixedActions: Float,
    dggActions: Float,
    canInline: Boolean,
): ChatStripFit {
    val room = stripWidth - fixedActions - gaps
    val inline = canInline && compactTabs <= room - dggActions
    return ChatStripFit(inline, fullTabs > room - if (inline) dggActions else 0f)
}

@Composable
private fun TabChip(tab: ChatTab, selected: Boolean, compact: Boolean, onClick: () -> Unit) {
    val bring = remember { BringIntoViewRequester() }
    LaunchedEffect(selected) { if (selected) bring.bringIntoView() }
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    val label = tabLabel(tab)
    // In a narrow column the tabs that aren't open show only their icon, so every tab stays in sight
    val iconOnly = compact && !selected && tabHasIcon(tab)
    Row(
        Modifier
            .bringIntoViewRequester(bring)
            .then(if (iconOnly) Modifier.semantics { contentDescription = label } else Modifier)
            // The chip stays compact; the space around it still counts as its touch target
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (tab) {
            ChatTab.Dgg -> Icon(Icons.AutoMirrored.Filled.Chat, null, tint = fg, modifier = Modifier.size(14.dp))
            is ChatTab.VodReplay -> Icon(Icons.Filled.History, null, tint = fg, modifier = Modifier.size(14.dp))
            is ChatTab.Platform -> platformIcon(tab.platform)?.let { Icon(painterResource(it), null, tint = fg, modifier = Modifier.size(14.dp)) }
        }
        if (!iconOnly) {
            Spacer(Modifier.width(5.dp))
            Text(
                label,
                color = fg,
                fontSize = TAB_LABEL_SIZE,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = if (compact) 96.dp else 140.dp),
            )
        }
    }
}

/** A platform tab's own actions, at the top of the strip's overflow menu. */
@Composable
private fun PlatformTabMenu(tab: ChatTab.Platform, model: PlatformChatViewModel, onOpenUrl: (String) -> Unit, dismiss: () -> Unit) {
    val context = LocalContext.current
    val name = Embed.platformName(tab.platform)
    MenuItem("Reload $name chat", Icons.Filled.Refresh) { dismiss(); model.webViews.reload(tab.key) }
    if (ChatUrls.signIn(tab.platform) != null) {
        MenuItem("Sign in to $name", Icons.AutoMirrored.Filled.Login) { dismiss(); model.startSignIn(tab) }
        MenuItem("Switch $name account", Icons.Filled.SwitchAccount) { dismiss(); model.switchAccount(tab) }
        MenuItem("Log out of $name", Icons.AutoMirrored.Filled.Logout) { dismiss(); model.signOut(tab.platform) }
    }
    MenuItem("Open in $name app", Icons.AutoMirrored.Filled.OpenInNew) { dismiss(); openInApp(context, tab.watchUrl, onOpenUrl) }
    MenuItem("Open chat in browser", Icons.Filled.Language) { dismiss(); onOpenUrl(tab.chatUrl) }
}

@Composable
private fun MenuItem(text: String, icon: ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(text) }, leadingIcon = { Icon(icon, null) }, onClick = onClick)
}

/** The platform's own login page, full screen; the chats reload with the new session afterwards. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SignInScreen(request: SignInRequest, model: PlatformChatViewModel, onOpenUrl: (String) -> Unit) {
    val context = LocalContext.current
    val progress by model.webViews.signInProgress.collectAsState()
    Dialog(
        onDismissRequest = model::finishSignIn,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnBackPress = false),
    ) {
        // Back steps back through the sign-in pages (a provider's page, then the platform's) before leaving
        BackHandler { if (!model.webViews.signInBack()) model.finishSignIn() }
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Sign in to ${Embed.platformName(request.platform)}") },
                    navigationIcon = { IconButton(onClick = model::finishSignIn) { Icon(Icons.Filled.Close, "Close") } },
                    actions = { TextButton(onClick = model::finishSignIn) { Text("Done") } },
                )
            },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
                if (model.webViews.signInLost) {
                    TextButton(onClick = { model.webViews.retrySignIn() }) { Text("Reload sign-in page") }
                    return@Column
                }
                if (progress < 100) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                if (request.platform == "youtube") {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "If Google says this browser or app may not be secure, chat from the YouTube app instead.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { model.finishSignIn(); openInApp(context, request.appUrl, onOpenUrl) }) { Text("Open app") }
                    }
                }
                AndroidView(
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            addView(model.webViews.signInView(request, ctx), ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                        }
                    },
                    onRelease = { it.removeAllViews() },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        }
    }
}
