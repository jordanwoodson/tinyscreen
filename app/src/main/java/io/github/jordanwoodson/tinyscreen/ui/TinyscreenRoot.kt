package io.github.jordanwoodson.tinyscreen.ui

import android.content.Intent
import android.graphics.Rect
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.ViewSidebar
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.TvOff
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.jordanwoodson.tinyscreen.HostActions
import io.github.jordanwoodson.tinyscreen.MainActivity
import io.github.jordanwoodson.tinyscreen.TinyscreenApp
import io.github.jordanwoodson.tinyscreen.chat.platform.ChatBar
import io.github.jordanwoodson.tinyscreen.chat.platform.ChatBarItem
import io.github.jordanwoodson.tinyscreen.chat.platform.DggHeaderActions
import io.github.jordanwoodson.tinyscreen.chat.platform.PlatformChatPager
import io.github.jordanwoodson.tinyscreen.chat.platform.PlatformChatViewModel
import io.github.jordanwoodson.tinyscreen.chat.ui.ChatHost
import io.github.jordanwoodson.tinyscreen.net.WebViewCookieJar
import io.github.jordanwoodson.tinyscreen.player.VideoPlayer
import io.github.jordanwoodson.tinyscreen.settings.AppSettings
import io.github.jordanwoodson.tinyscreen.settings.ChatBarPosition
import io.github.jordanwoodson.tinyscreen.settings.ChatDensity
import io.github.jordanwoodson.tinyscreen.settings.ChatSide
import io.github.jordanwoodson.tinyscreen.settings.PortraitDetailsBar
import io.github.jordanwoodson.tinyscreen.settings.UiMode
import io.github.jordanwoodson.tinyscreen.settings.UnfoldedArrangement
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.ui.theme.LocalIsDarkTheme
import io.github.jordanwoodson.tinyscreen.ui.theme.TinyscreenTheme
import io.github.jordanwoodson.tinyscreen.web.WebEmbedHolder
import io.github.jordanwoodson.tinyscreen.web.WebEmbedPlayer
import io.github.jordanwoodson.tinyscreen.web.firstUrl
import io.github.jordanwoodson.tinyscreen.web.isBigscreenLink
import kotlin.math.roundToInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch

internal val LocalPanelsVisible = compositionLocalOf { true }
internal val LocalChatDensity = compositionLocalOf { ChatDensity.Normal }

/** Screens drawn over the main screen, which stays composed underneath. */
private enum class Overlay { Settings, Login, Whispers }

/** The overlay last opened. Not state: [Overlay] changing is what recomposes, this only remembers which. */
private class LastOverlay {
    var value: Overlay? = null
}

@Composable
fun TinyscreenRoot(activity: MainActivity, host: HostActions) {
    val graph = (activity.application as TinyscreenApp).graph
    val settings by graph.settings.settings.collectAsState()
    TinyscreenTheme(settings = settings) {
        val vm: BigscreenViewModel = viewModel()
        val webEmbed: WebEmbedHolder = viewModel()
        val platformChat: PlatformChatViewModel = viewModel()
        val inPip by activity.inPip
        val shape by activity.windowShape
        val fullscreen by activity.isFullscreen
        val me by graph.chat.me.collectAsState()
        val scope = rememberCoroutineScope()
        // Settings, Login and Whispers cover the main screen instead of replacing it, so the stream
        // keeps playing and chat keeps its place, scroll and open sheets
        var overlay by rememberSaveable { mutableStateOf<Overlay?>(null) }
        var confirmLogout by rememberSaveable { mutableStateOf(false) }
        var confirmSwitchAccount by rememberSaveable { mutableStateOf(false) }
        val snackbar = remember { SnackbarHostState() }
        // Every link the app opens goes through here. A bigscreen link without an embed means Destiny's
        // own stream; handing it to the browser could just bring it back to Tinyscreen.
        val openUrl: (String) -> Unit = remember(vm, host) {
            { url ->
                if (!isBigscreenLink(url)) {
                    host.openExternal(url)
                } else if (!vm.openLink(url)) {
                    vm.closeEmbed()
                }
            }
        }

        LaunchedEffect(Unit) {
            val effects = this
            activity.incomingLinks.collect { link ->
                @OptIn(ExperimentalCoroutinesApi::class)
                activity.incomingLinks.resetReplayCache()
                overlay = null
                val url = firstUrl(link)
                when {
                    vm.openLink(link) -> Unit
                    url != null && isBigscreenLink(url) -> vm.closeEmbed()
                    // Shared text: say so rather than sending it to the browser unasked
                    url != null -> effects.launch {
                        val result = snackbar.showSnackbar("Tinyscreen can't play this link", actionLabel = "Open")
                        if (result == SnackbarResult.ActionPerformed) host.openExternal(url)
                    }
                    else -> effects.launch { snackbar.showSnackbar("There's no link to play in that") }
                }
            }
        }

        LaunchedEffect(Unit) {
            activity.openWhispers.collect {
                @OptIn(ExperimentalCoroutinesApi::class)
                activity.openWhispers.resetReplayCache()
                overlay = Overlay.Whispers
            }
        }
        // `/open nick` typed in chat
        LaunchedEffect(Unit) { graph.chat.whispersScreenRequests.collect { overlay = Overlay.Whispers } }

        if (confirmLogout && !inPip) {
            AlertDialog(
                onDismissRequest = { confirmLogout = false },
                title = { Text("Log out of destiny.gg?") },
                text = { Text("You can keep reading chat. To write, whisper or vote you'll need to log in again.") },
                confirmButton = {
                    TextButton(onClick = {
                        confirmLogout = false
                        graph.chat.logout {
                            scope.launch { snackbar.showSnackbar("Logged out of destiny.gg") }
                        }
                    }) { Text("Log out") }
                },
                dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Cancel") } },
            )
        }
        if (confirmSwitchAccount && !inPip) {
            var clearOauth by remember { mutableStateOf(false) }
            AlertDialog(
                onDismissRequest = { confirmSwitchAccount = false },
                title = { Text("Switch destiny.gg account?") },
                text = {
                    Column {
                        Text("You'll be signed out of ${me?.nick ?: "your account"} and taken to the login page.")
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp)
                                .toggleable(value = clearOauth, role = Role.Checkbox, onValueChange = { clearOauth = it }),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = clearOauth, onCheckedChange = null)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Reset saved OAuth logins", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "Also clears Google, Discord, Twitch and other cookies if the site auto-signs into the same account.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirmSwitchAccount = false
                        val resetAll = clearOauth
                        graph.chat.logout(clearThirdPartyCookies = resetAll) {
                            if (resetAll) platformChat.webViews.reloadAll()
                            overlay = Overlay.Login
                        }
                    }) { Text("Switch account") }
                },
                dismissButton = { TextButton(onClick = { confirmSwitchAccount = false }) { Text("Cancel") } },
            )
        }

        // Scaffold used to provide these; it can't host the movable stream and chat slots
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground, LocalPanelsVisible provides (overlay == null && !inPip)) {
                MainScreen(
                    vm = vm,
                    host = host,
                    activity = activity,
                    webEmbed = webEmbed,
                    settings = settings,
                    inPip = inPip,
                    shape = shape,
                    fullscreen = fullscreen,
                    overlayOpen = overlay != null,
                    snackbar = snackbar,
                    openUrl = openUrl,
                    onSettings = { overlay = Overlay.Settings },
                    onLogin = { overlay = Overlay.Login },
                    onSwitchAccount = { confirmSwitchAccount = true },
                    onLogout = { confirmLogout = true },
                    onWhispers = { overlay = Overlay.Whispers },
                )
                // The screen being closed stays up while it fades out
                val shown = remember { LastOverlay() }
                overlay?.let { shown.value = it }
                AnimatedVisibility(
                    visible = overlay != null,
                    enter = fadeIn(tween(150)) + slideInVertically(tween(200)) { it / 16 },
                    exit = fadeOut(tween(120)) + slideOutVertically(tween(120)) { it / 16 },
                ) {
                    val current = shown.value ?: return@AnimatedVisibility
                    val open = overlay != null
                    // Hidden rather than removed in picture-in-picture, so it's still there afterwards
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        modifier = Modifier.fillMaxSize().then(if (inPip) Modifier.composedButHidden() else Modifier),
                    ) {
                        when (current) {
                            Overlay.Settings -> {
                                BackHandler(enabled = open) { overlay = null }
                                val metered by graph.network.metered.collectAsState()
                                SettingsScreen(
                                    settings = settings,
                                    metered = metered,
                                    nick = me?.nick,
                                    onChange = { graph.settings.launchUpdate(graph.scope, it) },
                                    onLogin = { overlay = Overlay.Login },
                                    onSwitchAccount = { confirmSwitchAccount = true },
                                    onLogout = { confirmLogout = true },
                                    onClearPlatformLogins = {
                                        WebViewCookieJar.clearAllPlatforms {
                                            platformChat.webViews.reloadAll()
                                            scope.launch { snackbar.showSnackbar("Signed out of platform chats") }
                                        }
                                    },
                                    onExportSettings = { graph.settings.exportJson(settings) },
                                    onImportSettings = { raw ->
                                        scope.launch {
                                            val ok = graph.settings.importJson(raw)
                                            snackbar.showSnackbar(if (ok) "Settings imported" else "Invalid settings file")
                                        }
                                    },
                                    onBack = { overlay = null },
                                    activeUiMode = if (shape.large) UiMode.Unfolded else UiMode.Normal,
                                )
                            }
                            // Handles Back itself, to go back a page first
                            Overlay.Login -> io.github.jordanwoodson.tinyscreen.auth.LoginScreen(onDone = { overlay = null })
                            Overlay.Whispers -> {
                                BackHandler(enabled = open) { overlay = null }
                                io.github.jordanwoodson.tinyscreen.chat.ui.WhispersScreen(
                                    inPip = inPip,
                                    onBack = { overlay = null },
                                    onLogin = { overlay = Overlay.Login },
                                    onOpenEmbed = { overlay = null; vm.setEmbed(it) },
                                    onOpenUrl = openUrl,
                                )
                            }
                        }
                    }
                }
                if (!inPip) {
                    SnackbarHost(
                        snackbar,
                        Modifier.align(Alignment.BottomCenter)
                            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
                    )
                }
            }
        }
    }
}

/**
 * Measures the content but never places it: it stays composed, keeping its state and any WebViews,
 * without being drawn or reachable by touch.
 */
private fun Modifier.composedButHidden(): Modifier = layout { measurable, constraints ->
    measurable.measure(constraints)
    layout(0, 0) {}
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MainScreen(
    vm: BigscreenViewModel,
    host: HostActions,
    activity: MainActivity,
    webEmbed: WebEmbedHolder,
    settings: AppSettings,
    inPip: Boolean,
    shape: WindowShape,
    /** The video has the screen and Back gives it up again; see [MainActivity.isFullscreen]. */
    fullscreen: Boolean,
    overlayOpen: Boolean,
    snackbar: SnackbarHostState,
    openUrl: (String) -> Unit,
    onSettings: () -> Unit,
    onLogin: () -> Unit,
    onSwitchAccount: () -> Unit,
    onLogout: () -> Unit,
    onWhispers: () -> Unit,
) {
    val graph = (activity.application as TinyscreenApp).graph
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val me by graph.chat.me.collectAsState()
    val unread by graph.chat.unreadWhispers.collectAsState()
    val watchingOnly by graph.chat.watchingOnly.collectAsState()
    var historyOpen by rememberSaveable { mutableStateOf(false) }
    var browseOpen by rememberSaveable { mutableStateOf(false) }
    var bookmarkMoment by rememberSaveable { mutableStateOf<BookmarkMoment?>(null) }
    val openBookmarkDialog = { bookmarkMoment = vm.captureBookmark() }
    var confirmClearHistory by rememberSaveable { mutableStateOf(false) }
    var chatOnly by rememberSaveable { mutableStateOf(false) }
    var layoutSheetOpen by rememberSaveable { mutableStateOf(false) }
    val showUsersState = remember { mutableIntStateOf(0) }
    val toggleSearchState = remember { mutableIntStateOf(0) }
    var emoteTrayOpen by remember { mutableStateOf(false) }
    val normalUi = settings.normalUi
    val unfoldedUi = settings.unfoldedUi
    val layout = shape.layout(
        chatBeside = unfoldedUi.arrangement == UnfoldedArrangement.Beside,
        videoHeightRatio = unfoldedUi.videoHeight.heightOverWidth,
    )
    val isUnfolded = layout == ScreenLayout.Stacked || layout == ScreenLayout.Beside
    val activeChatDensity = if (isUnfolded) unfoldedUi.chatDensity else normalUi.chatDensity

    LaunchedEffect(Unit) {
        activity.shortcutActions.collect { action ->
            @OptIn(ExperimentalCoroutinesApi::class)
            activity.shortcutActions.resetReplayCache()
            when (action) {
                MainActivity.SHORTCUT_CHAT_ONLY -> chatOnly = true
                MainActivity.SHORTCUT_AUDIO_ONLY -> vm.requestAudioOnly()
                MainActivity.SHORTCUT_HISTORY -> { vm.savePosition(); historyOpen = true }
            }
        }
    }

    val playback by vm.playback.collectAsState()
    LaunchedEffect(playback) {
        (playback as? Playback.Web)?.note?.let { snackbar.showSnackbar(it) }
    }
    val message by vm.message.collectAsState()
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            vm.consumeMessage()
        }
    }
    // The web player lives outside composition (see WebEmbedHolder): load what should play, blank it otherwise
    val web = playback as? Playback.Web
    LaunchedEffect(web) { webEmbed.show(web?.url, web?.generation ?: -1L, web?.restore) }
    LaunchedEffect(webEmbed) { webEmbed.mediaState.collect(vm::onWebMedia) }
    // The 2nd slot's player also lives outside composition (see SecondaryStreamHolder)
    val secondStream: SecondaryStreamHolder = viewModel()
    LaunchedEffect(secondStream) { vm.secondaryPlayback.collect(secondStream::show) }
    LaunchedEffect(inPip) { if (inPip) drawer.snapTo(DrawerValue.Closed) }

    BackHandler(enabled = !overlayOpen && drawer.isOpen) { scope.launch { drawer.close() } }
    // In split-screen Android ignores the request to turn, so Back has to leave as usual
    BackHandler(enabled = !overlayOpen && fullscreen && !drawer.isOpen) { host.setFullscreen(false) }
    // Registered last so it wins, but not over the open drawer, which Back closes first
    BackHandler(enabled = !overlayOpen && chatOnly && !fullscreen && !drawer.isOpen) { chatOnly = false }

    val openEmbed: (Embed) -> Unit = remember(vm) { { embed -> vm.setEmbed(embed); chatOnly = false } }

    // The stream and chat are each built in exactly one place and moved between the portrait,
    // landscape, unfolded and picture-in-picture layouts, so turning, folding or unfolding the phone
    // never reloads a web player or resets chat. Both are remembered once, so they only capture
    // stable values.
    val stream = remember(vm, host, webEmbed) {
        movableContentOf { modifier: Modifier, slot: StreamSlot ->
            StreamArea(vm = vm, host = host, webEmbed = webEmbed, slot = slot, modifier = modifier)
        }
    }
    val currentOnLogin by rememberUpdatedState(onLogin)
    val currentOnWhispers by rememberUpdatedState(onWhispers)
    val currentOpenUrl by rememberUpdatedState(openUrl)
    val chat = remember(vm, openEmbed) {
        movableContentOf { modifier: Modifier, bar: ChatBar ->
            ChatSlot(
                vm = vm,
                bar = bar,
                onOpenEmbed = openEmbed,
                onOpenUrl = { currentOpenUrl(it) },
                onLogin = { currentOnLogin() },
                onWhispers = { currentOnWhispers() },
                showUsersRequest = showUsersState.intValue,
                toggleSearchRequest = toggleSearchState.intValue,
                drawerOpen = drawer.isOpen,
                onEmoteTrayChanged = { emoteTrayOpen = it },
                modifier = modifier,
            )
        }
    }

    val isDark = LocalIsDarkTheme.current
    val topIsVideo = !overlayOpen && !inPip && !fullscreen && !chatOnly && !drawer.isOpen
    val lightStatusBar = !isDark && !topIsVideo && !fullscreen && !inPip

    if (layoutSheetOpen && !inPip) {
        UiLayoutSheet(
            settings = settings,
            activeMode = if (shape.large) UiMode.Unfolded else UiMode.Normal,
            onChange = { graph.settings.launchUpdate(graph.scope, it) },
            onDismiss = { layoutSheetOpen = false },
            // The sheet is narrower than the unfolded screen, so the status bar stays over the app's own band
            lightStatusBar = if (shape.large) lightStatusBar else null,
        )
    }

    if (browseOpen && !inPip) {
        val embeds by vm.embeds.collectAsState()
        val vods by vm.vods.collectAsState()
        val videos by vm.videos.collectAsState()
        val recent by vm.recentVods.collectAsState()
        val bookmarks by vm.vodBookmarks.collectAsState()
        val content by vm.content.collectAsState()
        BrowseSheet(
            embeds = embeds,
            vods = vods,
            videos = videos,
            recentVods = recent,
            bookmarks = bookmarks,
            current = content.embed,
            onSelect = openEmbed,
            onOpenLink = { vm.openLink(it) },
            onResumeVod = vm::resumeVod,
            onOpenBookmark = vm::openBookmark,
            onRemoveBookmark = vm::removeBookmark,
            onDismiss = { browseOpen = false },
        )
    }
    bookmarkMoment?.takeUnless { inPip }?.let { moment ->
        var note by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { bookmarkMoment = null },
            title = { Text("Bookmark this moment") },
            text = {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Label (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    bookmarkMoment = null
                    vm.saveBookmark(moment, note)
                    scope.launch { snackbar.showSnackbar("Bookmark saved") }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { bookmarkMoment = null }) { Text("Cancel") } },
        )
    }

    if (historyOpen && !inPip) {
        val recent by vm.recentVods.collectAsState()
        AlertDialog(
            onDismissRequest = { historyOpen = false },
            title = { Text("Continue watching") },
            text = {
                if (recent.isEmpty()) Text("Recently watched videos will appear here.")
                else LazyColumn {
                    items(recent.size) { index ->
                        val vod = recent[index]
                        androidx.compose.material3.ListItem(
                            headlineContent = { Text(vod.title) },
                            supportingContent = { Text("${vod.embed.platformName} · ${io.github.jordanwoodson.tinyscreen.player.formatDuration(vod.positionMs)}") },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { historyOpen = false; vm.resumeVod(vod) },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { historyOpen = false }) { Text("Close") } },
            dismissButton = { if (recent.isNotEmpty()) TextButton(onClick = { confirmClearHistory = true }) { Text("Clear history") } },
        )
    }
    if (confirmClearHistory && !inPip) {
        AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            title = { Text("Clear watch history?") },
            text = { Text("The videos under Continue watching and their saved positions are removed from this device.") },
            confirmButton = { TextButton(onClick = { confirmClearHistory = false; vm.clearHistory() }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { confirmClearHistory = false }) { Text("Cancel") } },
        )
    }
    val openMenu: () -> Unit = { scope.launch { drawer.open() } }
    val reconnect: (() -> Unit)? = if (settings.webChat) null else ({ graph.chat.reconnect() })
    val dggHeader = DggHeaderActions(
        nick = me?.nick,
        unreadWhispers = unread,
        watchingOnly = watchingOnly,
        onWhispers = onWhispers,
        onUsers = if (settings.webChat) null else ({ showUsersState.intValue++ }),
        onSearchChat = if (settings.webChat) null else ({ toggleSearchState.intValue++ }),
        onToggleWatchingOnly = if (settings.webChat) null else ({ graph.chat.setWatchingOnly(!watchingOnly) }),
        onLogin = onLogin,
        onSwitchAccount = onSwitchAccount,
        onLogout = onLogout,
    )

    val lightNavBar = !isDark && !fullscreen && !inPip
    SideEffect {
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        controller.isAppearanceLightStatusBars = lightStatusBar
        controller.isAppearanceLightNavigationBars = lightNavBar
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = drawer.isOpen,
        drawerContent = {
            AppDrawer(
                nick = me?.nick,
                unreadWhispers = unread,
                onDestinyStream = vm.content.collectAsState().value !is Content.Embedded,
                onOpenUrl = { scope.launch { drawer.close() }; openUrl(it) },
                onBigscreen = { scope.launch { drawer.close() }; vm.closeEmbed() },
                onLogin = { scope.launch { drawer.close() }; onLogin() },
                onSwitchAccount = { scope.launch { drawer.close() }; onSwitchAccount() },
                onLogout = { scope.launch { drawer.close() }; onLogout() },
                onWhispers = { scope.launch { drawer.close() }; onWhispers() },
                onSettings = { scope.launch { drawer.close() }; onSettings() },
                onHistory = { scope.launch { drawer.close() }; vm.savePosition(); historyOpen = true },
                onBrowse = { scope.launch { drawer.close() }; vm.savePosition(); browseOpen = true },
            )
        },
    ) {
        // Not a Scaffold: it composes its content during measure, in a separate composition, and the
        // stream and chat slots must stay in this one to move between layouts with their state
        CompositionLocalProvider(LocalChatDensity provides activeChatDensity) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            if (inPip) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    stream(Modifier.fillMaxSize(), StreamSlot(inPip = true))
                    // Chat stays loaded behind the picture-in-picture window
                    chat(Modifier.fillMaxSize().composedButHidden(), ChatBar(openMenu, reconnect, dgg = dggHeader))
                }
            } else if (isUnfolded) {
                val embeds by vm.embeds.collectAsState()
                val vods by vm.vods.collectAsState()
                val videos by vm.videos.collectAsState()
                val content by vm.content.collectAsState()
                val secondary by vm.secondaryPlayback.collectAsState()
                // Cinema Mode is the profile's own details pane switch, so the presets sheet always agrees
                val cinema = unfoldedUi.cinema
                val items = buildList {
                    add(ChatBarItem("Layout & presets", Icons.Filled.DashboardCustomize) { layoutSheetOpen = true })
                    add(
                        ChatBarItem("Cinema Mode", Icons.Filled.Tv, checked = cinema) {
                            graph.settings.launchUpdate(graph.scope) {
                                it.copy(unfoldedUi = it.unfoldedUi.withCinema(!it.unfoldedUi.cinema))
                            }
                        },
                    )
                    // Half open, the fold decides; flat, it's a choice between a bigger video and more chat
                    if (shape.canChooseUnfolded(unfoldedUi.videoHeight.heightOverWidth)) {
                        add(
                            if (layout == ScreenLayout.Beside) {
                                ChatBarItem("Chat under video", Icons.Filled.ViewAgenda) {
                                    graph.settings.launchUpdate(graph.scope) {
                                        it.copy(unfoldedUi = it.unfoldedUi.copy(arrangement = UnfoldedArrangement.Stacked))
                                    }
                                }
                            } else {
                                ChatBarItem("Chat beside video", Icons.AutoMirrored.Filled.ViewSidebar) {
                                    graph.settings.launchUpdate(graph.scope) {
                                        it.copy(unfoldedUi = it.unfoldedUi.copy(arrangement = UnfoldedArrangement.Beside))
                                    }
                                }
                            },
                        )
                    }
                    add(
                        ChatBarItem("Swap sides", Icons.Filled.SwapHoriz) {
                            graph.settings.launchUpdate(graph.scope) {
                                val nextSide = if (it.unfoldedUi.chatSide == ChatSide.Left) ChatSide.Right else ChatSide.Left
                                it.copy(unfoldedUi = it.unfoldedUi.copy(chatSide = nextSide))
                            }
                        },
                    )
                    add(chatOnlyItem(chatOnly) { chatOnly = it })
                }
                val bar = ChatBar(
                    onMenu = openMenu,
                    onReconnect = reconnect,
                    items = items,
                    dgg = dggHeader,
                    // With the video put away, the way back stays on the strip
                    quickAction = if (chatOnly) chatOnlyItem(true, quickAction = true) { chatOnly = it } else null,
                    barAtBottom = unfoldedUi.chatBarPosition == ChatBarPosition.Bottom,
                    showInlineActions = unfoldedUi.showInlineChatActions,
                )
                UnfoldedLayout(
                    layout = layout,
                    fold = shape.fold,
                    cutouts = activity.cutouts.value.map { IntRect(it.left, it.top, it.right, it.bottom) },
                    immersive = fullscreen,
                    chatOnly = chatOnly,
                    chatOnLeft = unfoldedUi.chatSide == ChatSide.Left,
                    chatWidthFraction = unfoldedUi.chatWidthFraction,
                    onChatWidth = { f ->
                        graph.settings.launchUpdate(graph.scope) {
                            it.copy(unfoldedUi = it.unfoldedUi.copy(chatWidthFraction = f).sanitized())
                        }
                    },
                    detailsWidthFraction = unfoldedUi.detailsWidthFraction,
                    videoHeightRatio = unfoldedUi.videoHeight.heightOverWidth,
                    detailsFitContent = !unfoldedUi.showBrowsePane,
                    stream = { stream(it, StreamSlot(fullscreen = fullscreen)) },
                    details = if (cinema) {
                        null
                    } else {
                        { modifier ->
                            Column(modifier.background(MaterialTheme.colorScheme.surfaceContainerLow)) {
                                // Beside chat the column is as wide as a phone; under the video it's a narrow rail
                                StreamControlsFor(
                                    vm, host, activity,
                                    buttonsBelowTitle = layout == ScreenLayout.Stacked,
                                    wrapBadges = true,
                                    onBookmark = openBookmarkDialog,
                                    allowSecondary = true,
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                secondary?.let { second ->
                                    val secondTitle by vm.secondaryTitle.collectAsState()
                                    SecondaryStreamPane(
                                        embed = second.embed,
                                        holder = viewModel(),
                                        title = secondTitle,
                                        onSwap = vm::swapSecondaryEmbed,
                                        onClose = { vm.setSecondaryEmbed(null) },
                                        onOpenUrl = openUrl,
                                    )
                                }
                                if (unfoldedUi.showBrowsePane) {
                                    // The rest of the column is for what else there is to watch
                                    BrowsePane(
                                        embeds = embeds.takeIf { unfoldedUi.showTopEmbeds },
                                        vods = vods,
                                        videos = videos,
                                        current = content.embed,
                                        onSelect = openEmbed,
                                        onOpenLink = { vm.openLink(it) },
                                        onSecondary = vm::setSecondaryEmbed,
                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    },
                    chat = { chat(it, bar) },
                    hiddenChat = { chat(Modifier.composedButHidden(), bar) },
                )
            } else if (layout == ScreenLayout.Landscape) {
                LandscapeLayout(
                    vm = vm,
                    host = host,
                    settings = settings,
                    onCinema = {
                        graph.settings.launchUpdate(graph.scope) {
                            it.copy(normalUi = it.normalUi.withLandscapeCinema(!it.normalUi.landscapeCinema))
                        }
                    },
                    onLayoutPresets = { layoutSheetOpen = true },
                    chatOnly = chatOnly,
                    onChatOnly = { chatOnly = it },
                    onMenu = openMenu,
                    onReconnect = reconnect,
                    dgg = dggHeader,
                    stream = stream,
                    chat = chat,
                )
            } else {
                PortraitLayout(
                    vm = vm,
                    host = host,
                    activity = activity,
                    webEmbed = webEmbed,
                    settings = settings,
                    chatOnly = chatOnly,
                    emoteTrayOpen = emoteTrayOpen,
                    onCinema = {
                        graph.settings.launchUpdate(graph.scope) {
                            it.copy(normalUi = it.normalUi.withPortraitCinema(!it.normalUi.portraitCinema))
                        }
                    },
                    onChatOnly = { chatOnly = it },
                    onLayoutPresets = { layoutSheetOpen = true },
                    onOpenEmbed = openEmbed,
                    onBookmark = openBookmarkDialog,
                    onMenu = openMenu,
                    onReconnect = reconnect,
                    dgg = dggHeader,
                    stream = stream,
                    chat = chat,
                )
            }
        }
        }
    }
}

private enum class PortraitPart { Stream, MiniBar, Controls, TopEmbeds, Chat }

/**
 * Phone upright layout. Uses a custom [Layout] (like [UnfoldedLayout]) so the soft keyboard or
 * inline emote tray collapses stream details and smoothly borrows height from the video rather than
 * squeezing chat down to zero.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PortraitLayout(
    vm: BigscreenViewModel,
    host: HostActions,
    activity: MainActivity,
    webEmbed: WebEmbedHolder,
    settings: AppSettings,
    chatOnly: Boolean,
    emoteTrayOpen: Boolean,
    onCinema: () -> Unit,
    onChatOnly: (Boolean) -> Unit,
    onLayoutPresets: () -> Unit,
    onOpenEmbed: (Embed) -> Unit,
    onBookmark: () -> Unit,
    onMenu: () -> Unit,
    onReconnect: (() -> Unit)?,
    dgg: DggHeaderActions,
    stream: @Composable (Modifier, StreamSlot) -> Unit,
    chat: @Composable (Modifier, ChatBar) -> Unit,
) {
    val normalUi = settings.normalUi
    // Cinema Mode is the profile's own details bar setting, so the presets sheet always agrees
    val cinema = normalUi.portraitCinema
    val imeVisible = WindowInsets.isImeVisible
    val keyboardOpen = imeVisible || emoteTrayOpen
    val items = buildList {
        add(ChatBarItem("Layout & presets", Icons.Filled.DashboardCustomize, onClick = onLayoutPresets))
        // Cinema Mode hides the stream details, which chat-only mode has already put away
        if (!chatOnly) add(ChatBarItem("Cinema Mode", Icons.Filled.Tv, checked = cinema, onClick = onCinema))
        add(chatOnlyItem(chatOnly, onChatOnly = onChatOnly))
    }
    val quickToggle = chatOnlyItem(chatOnly, quickAction = true, onChatOnly = onChatOnly)
    val bar = ChatBar(
        onMenu = onMenu,
        onReconnect = onReconnect,
        items = items,
        dgg = dgg,
        quickAction = quickToggle,
        barAtBottom = normalUi.chatBarPosition == ChatBarPosition.Bottom,
        showInlineActions = normalUi.showInlineChatActions,
    )

    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime).only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
    ) {
        // The video sits right under the status bar, on black like the player itself. In chat-only
        // mode the chat bar takes the top edge, so the inset strip matches the theme surface.
        Spacer(
            Modifier
                .fillMaxWidth()
                .background(if (chatOnly) MaterialTheme.colorScheme.surfaceContainerLow else Color.Black)
                .windowInsetsTopHeight(WindowInsets.statusBars.union(WindowInsets.displayCutout)),
        )
        Layout(
            content = {
                Box(Modifier.layoutId(PortraitPart.Stream)) {
                    stream(Modifier.fillMaxSize(), StreamSlot())
                }
                Box(Modifier.layoutId(PortraitPart.MiniBar)) {
                    MiniPlayerBar(vm = vm, webEmbed = webEmbed, onExpand = { onChatOnly(false) })
                }
                if (!cinema) {
                    Box(Modifier.layoutId(PortraitPart.Controls)) {
                        StreamControlsFor(
                            vm,
                            host,
                            activity,
                            collapsible = normalUi.detailsBar == PortraitDetailsBar.Compact,
                            onBookmark = onBookmark,
                        )
                    }
                }
                if (normalUi.showTopEmbeds) {
                    val embeds by vm.embeds.collectAsState()
                    val content by vm.content.collectAsState()
                    Box(Modifier.layoutId(PortraitPart.TopEmbeds)) {
                        TopEmbedsRow(embeds = embeds, current = content.embed, onSelect = onOpenEmbed)
                    }
                }
                Column(Modifier.layoutId(PortraitPart.Chat)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    chat(Modifier.weight(1f).fillMaxWidth(), bar)
                }
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val looseWidth = Constraints(minWidth = width, maxWidth = width, minHeight = 0, maxHeight = height)
            fun part(id: PortraitPart) = measurables.firstOrNull { it.layoutId == id }

            val miniMeasurable = part(PortraitPart.MiniBar)
            val controlsMeasurable = part(PortraitPart.Controls)
            val embedsMeasurable = part(PortraitPart.TopEmbeds)

            // Measure optional strips once to know their exact heights before dividing space
            val miniPlaceable = miniMeasurable?.measure(looseWidth)
            val controlsPlaceable = if (!chatOnly && !keyboardOpen) controlsMeasurable?.measure(looseWidth) else null
            val embedsPlaceable = if (!keyboardOpen) embedsMeasurable?.measure(looseWidth) else null

            val minChatPx = when {
                imeVisible && emoteTrayOpen -> 360.dp.roundToPx()
                keyboardOpen -> 320.dp.roundToPx()
                else -> 220.dp.roundToPx()
            }
            val arrangement = computePortraitLayout(
                width = width,
                height = height,
                chatOnly = chatOnly,
                keyboardOpen = keyboardOpen,
                controlsHeight = controlsPlaceable?.height ?: 0,
                topEmbedsHeight = embedsPlaceable?.height ?: 0,
                miniBarHeight = miniPlaceable?.height ?: 0,
                minChatHeight = minChatPx,
                minVideoHeight = 96.dp.roundToPx(),
                minChatWithMiniBar = 200.dp.roundToPx(),
                videoHeightRatio = normalUi.videoSize.heightOverWidth,
            )

            // Stream stays composed even when collapsed to 0 height so playback never reloads
            val streamMeasurable = part(PortraitPart.Stream)!!
            val streamPlaceable = if (arrangement.videoHeight > 0) {
                streamMeasurable.measure(Constraints.fixed(width, arrangement.videoHeight))
            } else {
                streamMeasurable.measure(Constraints.fixed(0, 0))
            }
            val chatPlaceable = part(PortraitPart.Chat)!!.measure(Constraints.fixed(width, arrangement.chatHeight))

            layout(width, height) {
                var y = 0
                if (arrangement.videoHeight > 0) {
                    streamPlaceable.place(0, y)
                    y += arrangement.videoHeight
                }
                if (arrangement.showMiniBar && miniPlaceable != null) {
                    miniPlaceable.place(0, y)
                    y += miniPlaceable.height
                }
                if (arrangement.showControls && controlsPlaceable != null) {
                    controlsPlaceable.place(0, y)
                    y += controlsPlaceable.height
                }
                if (arrangement.showTopEmbeds && embedsPlaceable != null) {
                    embedsPlaceable.place(0, y)
                    y += embedsPlaceable.height
                }
                chatPlaceable.place(0, y)
            }
        }
    }
}

/**
 * The chat pane: native chat, or destiny.gg's own chat page when "Use web chat" is on, with tabs for
 * the platform chats around it. This is the one place that builds it; the layouts in [MainScreen]
 * only decide where it goes.
 */
@Composable
private fun ChatSlot(
    vm: BigscreenViewModel,
    bar: ChatBar,
    onOpenEmbed: (Embed) -> Unit,
    onOpenUrl: (String) -> Unit,
    onLogin: () -> Unit,
    onWhispers: () -> Unit,
    showUsersRequest: Int,
    toggleSearchRequest: Int,
    drawerOpen: Boolean,
    onEmoteTrayChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val graph = (LocalContext.current.applicationContext as TinyscreenApp).graph
    val settings by graph.settings.settings.collectAsState()
    PlatformChatPager(vm = vm, settings = settings, bar = bar, onOpenEmbed = onOpenEmbed, onOpenUrl = onOpenUrl, modifier = modifier) { page ->
        ChatHost(
            settings = settings,
            onOpenEmbed = onOpenEmbed,
            onOpenUrl = onOpenUrl,
            onLogin = onLogin,
            onWhispers = onWhispers,
            showUsersRequest = showUsersRequest,
            toggleSearchRequest = toggleSearchRequest,
            drawerOpen = drawerOpen,
            onEmoteTrayChanged = onEmoteTrayChanged,
            modifier = page,
        )
    }
}

@Composable
private fun StreamControlsFor(
    vm: BigscreenViewModel,
    host: HostActions,
    activity: MainActivity,
    buttonsBelowTitle: Boolean = false,
    collapsible: Boolean = false,
    wrapBadges: Boolean = false,
    onBookmark: (() -> Unit)? = null,
    allowSecondary: Boolean = false,
) {
    val content by vm.content.collectAsState()
    val playback by vm.playback.collectAsState()
    val graph = (activity.application as TinyscreenApp).graph
    val webVod by vm.webVod.collectAsState()
    val canGoBack by vm.canGoBack.collectAsState()
    val canGoForward by vm.canGoForward.collectAsState()
    val isVod = (playback as? Playback.Native)?.stream?.isLive == false || (playback is Playback.Web && webVod)
    StreamControls(
        content = content,
        resolvedTitle = (playback as? Playback.Native)?.stream?.title,
        resolvedSubtitle = (playback as? Playback.Native)?.stream?.subtitle,
        usingWebPlayer = playback is Playback.Web,
        momentUrl = if (isVod) vm::momentUrl else null,
        canTogglePlayer = content.embed?.let { graph.resolvers.supports(it) && it.webEmbedUrl() != null } == true,
        onChangePlatform = vm::changePlatform,
        onCloseEmbed = vm::closeEmbed,
        onOpenUrl = host::openExternal,
        onShare = { url ->
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
            activity.startActivity(Intent.createChooser(send, null))
        },
        onTogglePlayer = vm::togglePlayerType,
        onReload = vm::reload,
        canGoBack = canGoBack,
        canGoForward = canGoForward,
        onGoBack = vm::goBackEmbed,
        onGoForward = vm::goForwardEmbed,
        onBookmark = onBookmark.takeIf { isVod },
        onWatchSecondary = content.embed?.takeIf { allowSecondary && it.canPlayInSecondSlot() }?.let { embed ->
            { vm.setSecondaryEmbed(embed, (playback as? Playback.Native)?.stream?.title) }
        },
        buttonsBelowTitle = buttonsBelowTitle,
        collapsible = collapsible,
        wrapBadges = wrapBadges,
    )
}

/** How a layout wants the stream shown. */
private data class StreamSlot(
    val inPip: Boolean = false,
    /** The video has the screen: the player names what's playing and takes brightness and volume swipes. */
    val fullscreen: Boolean = false,
    /** The landscape layout, where the player offers to show or hide the chat beside it. */
    val chatToggle: Boolean = false,
    /** Opens the app menu from the landscape layout, where hidden chat takes its menu button along. */
    val onMenu: (() -> Unit)? = null,
)

/** Player, web embed, offline or blocked view — whatever the stream panel currently shows. */
@Composable
private fun StreamArea(
    vm: BigscreenViewModel,
    host: HostActions,
    webEmbed: WebEmbedHolder,
    slot: StreamSlot,
    modifier: Modifier = Modifier,
) {
    val inPip = slot.inPip
    val isFullscreen = slot.fullscreen
    val onMenu = slot.onMenu
    val graph = (LocalContext.current.applicationContext as TinyscreenApp).graph
    val settings by graph.settings.settings.collectAsState()
    val content by vm.content.collectAsState()
    val playback by vm.playback.collectAsState()
    val blocked by vm.blockedReason.collectAsState()
    val vod by vm.latestVod.collectAsState()
    val adBreak by io.github.jordanwoodson.tinyscreen.player.AdBreakMonitor.active.collectAsState()
    val skippedSponsor by vm.skippedSponsor.collectAsState()
    // The landscape layout offers a chat toggle on the player
    val chatVisible = if (slot.chatToggle) settings.normalUi.landscapeChatVisible else null
    val onToggleChat = if (slot.chatToggle) {
        {
            graph.settings.launchUpdate(graph.scope) {
                it.copy(normalUi = it.normalUi.copy(landscapeChatVisible = !it.normalUi.landscapeChatVisible))
            }
        }
    } else {
        null
    }
    Box(
        modifier
            .background(Color.Black)
            .onGloballyPositioned { coords ->
                val b = coords.boundsInWindow()
                host.setVideoBounds(Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt()))
            },
    ) {
        val reason = blocked
        val chatHidden = chatVisible == false
        val nativePlayer = reason == null && content !is Content.Offline && playback is Playback.Native
        when {
            reason != null -> BlockedPanel(reason, onClose = (vm::closeEmbed).takeIf { content is Content.Embedded }, modifier = Modifier.fillMaxSize())
            content is Content.Offline -> OfflinePanel(vod, onOpenVod = { vm.openLink(it) }, modifier = Modifier.fillMaxSize())
            else -> when (val p = playback) {
                is Playback.Native -> VideoPlayer(
                    holder = vm.player,
                    // Under the video in portrait, the stream details already say both
                    title = if (isFullscreen) titleFor(content) ?: p.stream.title else null,
                    platformLabel = if (isFullscreen) p.stream.subtitle ?: p.embed.platformName else null,
                    isFullscreen = isFullscreen,
                    inPip = inPip,
                    adBreak = adBreak,
                    // Android ignores orientation requests in split-screen
                    onToggleFullscreen = if (host.canFullscreen) { { host.setFullscreen(!isFullscreen) } } else null,
                    onEnterPip = host::enterPip,
                    controlsConfig = settings.playerControls,
                    customPresets = settings.customPlayerPresets,
                    lowLatency = settings.lowLatency,
                    onUpdateControls = { update ->
                        graph.settings.launchUpdate(graph.scope) { it.copy(playerControls = update(it.playerControls).sanitized()) }
                    },
                    onApplyPreset = { preset ->
                        graph.settings.launchUpdate(graph.scope) { it.applyPlayerPreset(preset) }
                    },
                    onApplyCustomPreset = { custom ->
                        graph.settings.launchUpdate(graph.scope) { it.applyCustomPlayerPreset(custom) }
                    },
                    onSaveCustomPreset = { name ->
                        graph.settings.launchUpdate(graph.scope) { it.withSavedPlayerPreset(name) }
                    },
                    onToggleLowLatency = { enabled ->
                        graph.settings.launchUpdate(graph.scope) { it.copy(lowLatency = enabled) }
                    },
                    chatVisible = chatVisible,
                    onToggleChat = onToggleChat,
                    onMenu = onMenu.takeIf { chatHidden },
                    onReload = vm::reload,
                    skippedLabel = skippedSponsor?.segment?.label,
                    onUndoSkip = vm::undoSponsorSkip,
                    onDismissSkip = vm::dismissSponsorNotice,
                    modifier = Modifier.fillMaxSize(),
                )
                is Playback.Web -> WebEmbedPlayer(webEmbed, modifier = Modifier.fillMaxSize())
                is Playback.Resolving -> FillBox { CircularProgressIndicator(color = Color.White) }
                is Playback.Failed -> FillBox {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(p.message, color = Color.White, modifier = Modifier.padding(16.dp))
                        val clip = p.embed.takeIf { it.platform == "kick-clip" }?.let(::platformPageUrl)
                    if (clip != null) {
                        FilledTonalButton(onClick = { host.openExternal(clip) }) { Text("Open on Kick") }
                    } else FilledTonalButton(onClick = vm::reload) {
                            Icon(Icons.Filled.Refresh, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Retry")
                        }
                    }
                }
                Playback.Idle -> Unit
            }
        }
        // The native player's own controls bring chat and the menu back; anything else showing here
        // (a web player, the offline or blocked screens) needs them offered separately
        if (chatHidden && !nativePlayer && !inPip && onToggleChat != null) {
            val left = settings.normalUi.landscapeChatSide == ChatSide.Left
            Column(Modifier.align(if (left) Alignment.CenterStart else Alignment.CenterEnd)) {
                onMenu?.let { FloatingBarButton(Icons.Filled.Menu, "Menu", onClick = it) }
                FloatingBarButton(Icons.AutoMirrored.Filled.Chat, "Show chat", onClick = onToggleChat)
            }
        }
        // Unfolded, fullscreen is the player's own button: whatever replaced the player needs the way out
        if (isFullscreen && !slot.chatToggle && !nativePlayer && !inPip) {
            Box(Modifier.align(Alignment.TopEnd)) {
                FloatingBarButton(Icons.Filled.FullscreenExit, "Exit fullscreen") { host.setFullscreen(false) }
            }
        }
    }
}

private fun titleFor(content: Content): String? = when (content) {
    is Content.Embedded -> content.meta?.metadata?.title ?: content.meta?.metadata?.displayName
    is Content.Host -> content.hosting.title ?: content.hosting.displayName
    is Content.Live -> content.entry.statusText
    Content.Offline -> null
}

@Composable
private fun MiniPlayerBar(vm: BigscreenViewModel, webEmbed: WebEmbedHolder, onExpand: () -> Unit) {
    val content by vm.content.collectAsState()
    val playback by vm.playback.collectAsState()
    val state = io.github.jordanwoodson.tinyscreen.player.rememberPlayerUiState(vm.player.player, progress = false)
    // A web player keeps playing out of sight (see WebEmbedHolder), so the button controls whichever is in use
    val web = playback is Playback.Web
    val webPlaying by webEmbed.playing.collectAsState()
    val playing = if (web) webPlaying else state.playWhenReady
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).background(MaterialTheme.colorScheme.surfaceContainer).clickable(onClick = onExpand)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Tv, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text(titleFor(content) ?: content.embed?.displayId ?: "Destiny is offline", maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f), fontSize = 13.sp)
        if (content is Content.Offline) {
            Icon(Icons.Filled.ExpandMore, "Show stream", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 8.dp))
        } else {
            IconButton(onClick = {
                when {
                    web -> webEmbed.togglePlayback()
                    playing -> vm.player.player.pause()
                    // resume() also picks up again after the sleep timer stopped the player
                    else -> vm.player.resume()
                }
            }) {
                Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) "Pause" else "Play")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LandscapeLayout(
    vm: BigscreenViewModel,
    host: HostActions,
    settings: AppSettings,
    onCinema: () -> Unit,
    onLayoutPresets: () -> Unit,
    chatOnly: Boolean,
    onChatOnly: (Boolean) -> Unit,
    onMenu: () -> Unit,
    onReconnect: (() -> Unit)?,
    dgg: DggHeaderActions,
    stream: @Composable (Modifier, StreamSlot) -> Unit,
    chat: @Composable (Modifier, ChatBar) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activity = LocalContext.current as MainActivity
    val graph = (activity.application as TinyscreenApp).graph
    val normalUi = settings.normalUi
    // Chat only shows chat whether or not it was hidden beside the video
    val chatVisible = normalUi.landscapeChatVisible || chatOnly
    val chatOnLeft = normalUi.landscapeChatSide == ChatSide.Left
    val toggleChat = {
        graph.settings.launchUpdate(graph.scope) {
            it.copy(normalUi = it.normalUi.copy(landscapeChatVisible = !it.normalUi.landscapeChatVisible))
        }
    }
    var dragFraction by remember(normalUi.landscapeChatWidthFraction) { mutableFloatStateOf(normalUi.landscapeChatWidthFraction) }
    var totalWidth by remember { mutableIntStateOf(0) }
    fun saveWidth() {
        val f = dragFraction
        graph.settings.launchUpdate(graph.scope) {
            it.copy(normalUi = it.normalUi.copy(landscapeChatWidthFraction = f).sanitized())
        }
    }
    fun resizeBy(delta: Float) {
        dragFraction = (dragFraction + delta).coerceIn(ChatWidthRange)
    }
    // Stream controls only fit under the video on tall screens
    val tall = LocalConfiguration.current.screenHeightDp > 560
    val imeVisible = WindowInsets.isImeVisible
    val bar = ChatBar(
        onMenu = onMenu,
        onReconnect = onReconnect,
        items = buildList {
            add(ChatBarItem("Layout & presets", Icons.Filled.DashboardCustomize, onClick = onLayoutPresets))
            // Only where it changes something: a phone held sideways has no stream details to hide
            if (tall && !chatOnly) add(ChatBarItem("Cinema Mode", Icons.Filled.Tv, checked = normalUi.landscapeCinema, onClick = onCinema))
            if (!chatOnly) {
                add(
                    ChatBarItem("Swap sides", Icons.Filled.SwapHoriz) {
                        graph.settings.launchUpdate(graph.scope) {
                            val nextSide = if (it.normalUi.landscapeChatSide == ChatSide.Left) ChatSide.Right else ChatSide.Left
                            it.copy(normalUi = it.normalUi.copy(landscapeChatSide = nextSide))
                        }
                    },
                )
            }
            add(chatOnlyItem(chatOnly, onChatOnly = onChatOnly))
            if (!chatOnly) add(ChatBarItem("Hide chat", Icons.Filled.Close, onClick = toggleChat))
        },
        quickAction = if (chatOnly) chatOnlyItem(true, quickAction = true, onChatOnly = onChatOnly) else null,
        dgg = dgg,
        // On a phone sideways with the keyboard up, reclaiming the tab strip keeps messages visible
        hideStrip = imeVisible && !tall,
        barAtBottom = normalUi.chatBarPosition == ChatBarPosition.Bottom,
        showInlineActions = normalUi.showInlineChatActions,
    )

    Box(modifier.fillMaxSize().background(Color.Black).windowInsetsPadding(WindowInsets.displayCutout)) {
        // A plain Layout rather than BoxWithConstraints, which composes in a separate composition that
        // the stream and chat slots can't move into; swapping sides only changes where things are placed
        Layout(
            content = {
                Column(Modifier.layoutId(LandscapePart.Stream)) {
                    stream(Modifier.weight(1f).fillMaxWidth(), StreamSlot(fullscreen = true, chatToggle = true, onMenu = onMenu))
                    if (normalUi.landscapeShowControls && tall) {
                        StreamControlsFor(vm, host, activity)
                    }
                }
                if (chatVisible) {
                    if (!chatOnly) {
                        ChatWidthHandle(
                            fraction = dragFraction,
                            onDrag = { delta ->
                                if (totalWidth > 0) resizeBy((if (chatOnLeft) delta else -delta) / totalWidth)
                            },
                            onDragStopped = { saveWidth() },
                            onStep = { resizeBy(it); saveWidth() },
                            modifier = Modifier.layoutId(LandscapePart.Handle),
                        )
                    }
                    Column(
                        Modifier
                            .layoutId(LandscapePart.Chat)
                            .background(MaterialTheme.colorScheme.background)
                            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime).only(WindowInsetsSides.Bottom)),
                    ) {
                        if (normalUi.landscapeShowTopEmbeds && !imeVisible) {
                            val embeds by vm.embeds.collectAsState()
                            val content by vm.content.collectAsState()
                            TopEmbedsRow(embeds = embeds, current = content.embed, onSelect = { vm.setEmbed(it) })
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                        chat(Modifier.weight(1f).fillMaxWidth(), bar)
                    }
                } else {
                    // Hidden chat stays loaded, so showing it again doesn't start over
                    Box(Modifier.layoutId(LandscapePart.Hidden)) { chat(Modifier.composedButHidden(), bar) }
                }
            },
            modifier = Modifier.fillMaxSize().onSizeChanged { totalWidth = it.width },
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            fun part(id: LandscapePart) = measurables.firstOrNull { it.layoutId == id }
            val handle = part(LandscapePart.Handle)?.measure(Constraints.fixedHeight(height))
            val handleWidth = if (handle != null) ChatHandleGutter.roundToPx() else 0
            val minChat = 260.dp.roundToPx()
            val chatWidth = when {
                // The video stays loaded at no size, so it plays on as sound and comes back where it was
                chatOnly -> width
                part(LandscapePart.Chat) == null -> 0
                else -> (width * dragFraction).roundToInt().coerceIn(minChat, (width - 300.dp.roundToPx()).coerceAtLeast(minChat))
            }
            val chatPanel = part(LandscapePart.Chat)?.measure(Constraints.fixed(chatWidth, height))
            val hidden = part(LandscapePart.Hidden)?.measure(constraints)
            val streamWidth = (width - chatWidth - handleWidth).coerceAtLeast(0)
            val streamPanel = part(LandscapePart.Stream)!!.measure(Constraints.fixed(streamWidth, height))
            layout(width, height) {
                hidden?.place(0, 0)
                if (chatOnLeft) {
                    chatPanel?.place(0, 0)
                    streamPanel.place(chatWidth + handleWidth, 0)
                } else {
                    streamPanel.place(0, 0)
                    chatPanel?.place(streamWidth + handleWidth, 0)
                }
                handle?.let { placeChatHandle(it, if (chatOnLeft) chatWidth else streamWidth, handleWidth) }
            }
        }
    }
}

private enum class LandscapePart { Stream, Handle, Chat, Hidden }

/** Puts the video away for chat alone, or brings it back: the same switch in every layout. */
private fun chatOnlyItem(chatOnly: Boolean, quickAction: Boolean = false, onChatOnly: (Boolean) -> Unit): ChatBarItem =
    if (chatOnly) ChatBarItem("Show video", Icons.Filled.SmartDisplay, checked = quickAction) { onChatOnly(false) }
    else ChatBarItem("Chat only", Icons.Filled.TvOff) { onChatOnly(true) }

@Composable
private fun FloatingBarButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Surface(
        color = Color(0xFF1C1D20).copy(alpha = 0.85f),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.padding(4.dp).clickable(role = Role.Button, onClick = onClick),
    ) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.padding(12.dp))
    }
}
