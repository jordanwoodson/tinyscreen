package io.github.jordanwoodson.tinyscreen.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.jordanwoodson.tinyscreen.chat.ChatRepository
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.jordanwoodson.tinyscreen.BuildConfig
import io.github.jordanwoodson.tinyscreen.chat.platform.PlatformChatChoices
import io.github.jordanwoodson.tinyscreen.settings.AppSettings
import io.github.jordanwoodson.tinyscreen.settings.AppTheme
import io.github.jordanwoodson.tinyscreen.settings.CHAT_FONT_SCALE_RANGE
import io.github.jordanwoodson.tinyscreen.settings.SettingsBackup
import io.github.jordanwoodson.tinyscreen.settings.ChatBarPosition
import io.github.jordanwoodson.tinyscreen.settings.ChatDensity
import io.github.jordanwoodson.tinyscreen.settings.ChatSide
import io.github.jordanwoodson.tinyscreen.settings.CustomPlayerPreset
import io.github.jordanwoodson.tinyscreen.settings.GestureScope
import io.github.jordanwoodson.tinyscreen.settings.NormalUiConfig
import io.github.jordanwoodson.tinyscreen.settings.PlatformPreference
import io.github.jordanwoodson.tinyscreen.settings.PlayerButton
import io.github.jordanwoodson.tinyscreen.settings.PlayerControlsConfig
import io.github.jordanwoodson.tinyscreen.settings.PlayerPreset
import io.github.jordanwoodson.tinyscreen.settings.matchPlayerPreset
import io.github.jordanwoodson.tinyscreen.settings.PortraitDetailsBar
import io.github.jordanwoodson.tinyscreen.settings.PortraitVideoSize
import io.github.jordanwoodson.tinyscreen.settings.Quality
import io.github.jordanwoodson.tinyscreen.settings.ThemeMode
import io.github.jordanwoodson.tinyscreen.settings.UiMode
import io.github.jordanwoodson.tinyscreen.settings.UnfoldedArrangement
import io.github.jordanwoodson.tinyscreen.settings.UnfoldedUiConfig
import io.github.jordanwoodson.tinyscreen.settings.UnfoldedVideoHeight
import io.github.jordanwoodson.tinyscreen.settings.VideoResizeMode
import io.github.jordanwoodson.tinyscreen.ui.theme.LocalIsDarkTheme
import io.github.jordanwoodson.tinyscreen.ui.theme.themeSwatchFor
import java.io.IOException
import java.io.InputStream
import java.util.Calendar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.buffer
import okio.source

private const val MAX_BACKUP_BYTES = 1024 * 1024

private class BackupError(message: String) : IOException(message)

internal fun InputStream.readSettingsBackup(): SettingsBackup = source().buffer().use { source ->
    if (source.request(MAX_BACKUP_BYTES + 1L)) throw BackupError("Settings backup exceeds 1 MiB")
    val raw = source.readUtf8()
    try {
        SettingsBackup.decode(raw)
    } catch (_: IllegalArgumentException) {
        throw BackupError("Not a Tinyscreen backup")
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    /** Whether the current network is metered, i.e. which quality setting is in use. */
    metered: Boolean,
    nick: String?,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onLogin: () -> Unit,
    onSwitchAccount: () -> Unit,
    onLogout: () -> Unit,
    onClearPlatformLogins: () -> Unit,
    onBack: () -> Unit,
    onExportSettings: (() -> String)? = null,
    onImportSettings: ((SettingsBackup) -> Unit)? = null,
    appLabel: String = "Tinyscreen ${BuildConfig.VERSION_NAME}",
    activeUiMode: UiMode? = null,
) {
    var editing by remember { mutableStateOf<String?>(null) }
    var editingScheduleTime by remember { mutableStateOf<String?>(null) }
    var savingPlayerPreset by remember { mutableStateOf(false) }
    var savingUiPresetMode by remember { mutableStateOf<UiMode?>(null) }
    var confirmClearPlatforms by rememberSaveable { mutableStateOf(false) }
    val inferredMode = activeUiMode ?: if (androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= WindowShape.LARGE_MIN_DP) {
        UiMode.Unfolded
    } else {
        UiMode.Normal
    }
    var editingUiMode by rememberSaveable(inferredMode) { mutableStateOf(inferredMode) }
    val context = LocalContext.current
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    fun <T> backupDocument(error: String, work: () -> T, onSuccess: (T) -> Unit) {
        scope.launch {
            val result = try {
                withContext(Dispatchers.IO) { work() }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Toast.makeText(context, (e as? BackupError)?.message ?: error, Toast.LENGTH_LONG).show()
                return@launch
            }
            onSuccess(result)
        }
    }
    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null && onExportSettings != null) {
            backupDocument("Couldn’t write settings backup", {
                val bytes = onExportSettings().toByteArray()
                if (bytes.size > MAX_BACKUP_BYTES) throw BackupError("Settings backup exceeds 1 MiB")
                val stream = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()
                stream.use { it.write(bytes) }
            }) { Toast.makeText(context, "Settings exported", Toast.LENGTH_SHORT).show() }
        }
    }
    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null && onImportSettings != null) {
            backupDocument("Couldn’t read settings backup", {
                val stream = context.contentResolver.openInputStream(uri) ?: throw IOException()
                stream.readSettingsBackup()
            }, onImportSettings)
        }
    }
    val notifications = android.Manifest.permission.POST_NOTIFICATIONS
    var pendingNotify by remember { mutableStateOf<((AppSettings) -> AppSettings)?>(null) }
    var notificationHelp by remember { mutableStateOf<NotificationHelp?>(null) }
    val permission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val change = pendingNotify
        pendingNotify = null
        when {
            granted -> change?.let(onChange)
            // After a second "Don't allow" Android stops asking; only system settings can allow it now
            activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, notifications) ->
                notificationHelp = NotificationHelp.Blocked
        }
    }
    val enableNotification: (String, (AppSettings) -> AppSettings) -> Unit = { reason, change ->
        when {
            ContextCompat.checkSelfPermission(context, notifications) == PackageManager.PERMISSION_GRANTED -> {
                onChange(change)
                if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) notificationHelp = NotificationHelp.Blocked
            }
            activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, notifications) -> {
                pendingNotify = change
                notificationHelp = NotificationHelp.Rationale(reason)
            }
            else -> {
                pendingNotify = change
                permission.launch(notifications)
            }
        }
    }
    // Settings are grouped into pages; searching from the first page looks through all of them
    var page by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    var query by rememberSaveable { mutableStateOf("") }

    val entries = buildList {
        fun entry(page: SettingsPage, words: String, mode: UiMode? = null, content: @Composable () -> Unit) =
            add(SettingsEntry(page, words, mode, content))
        fun toggle(page: SettingsPage, title: String, subtitle: String?, checked: Boolean, mode: UiMode? = null, change: (Boolean) -> Unit) =
            entry(page, "$title ${subtitle.orEmpty()}", mode) { Toggle(title, subtitle, checked, change) }

        entry(SettingsPage.Account, "destiny.gg account signed in user profile login") {
            ListItem(
                leadingContent = { Icon(Icons.Filled.Person, null) },
                headlineContent = { Text(nick ?: "Not signed in") },
                supportingContent = { Text(if (nick != null) "Signed in to destiny.gg chat" else "Sign in to chat, whisper, and vote in polls") },
                colors = transparentListItemColors(),
            )
        }
        if (nick != null) {
            entry(SettingsPage.Account, "Switch account change user destiny.gg login") {
                ListItem(
                    leadingContent = { Icon(Icons.Filled.SwitchAccount, null) },
                    headlineContent = { Text("Switch account") },
                    supportingContent = { Text("Sign out of $nick and log in with a different destiny.gg account") },
                    colors = transparentListItemColors(),
                    modifier = Modifier.clickable(role = Role.Button, onClick = onSwitchAccount),
                )
            }
            entry(SettingsPage.Account, "Log out sign out disconnect destiny.gg account") {
                ListItem(
                    leadingContent = { Icon(Icons.AutoMirrored.Filled.Logout, null) },
                    headlineContent = { Text("Log out") },
                    supportingContent = { Text("Sign out of $nick and return to guest mode") },
                    colors = transparentListItemColors(),
                    modifier = Modifier.clickable(role = Role.Button, onClick = onLogout),
                )
            }
        } else {
            entry(SettingsPage.Account, "Log in sign in destiny.gg account") {
                ListItem(
                    leadingContent = { Icon(Icons.AutoMirrored.Filled.Login, null) },
                    headlineContent = { Text("Log in to destiny.gg") },
                    supportingContent = { Text("Sign in to write in chat, whisper, and vote in polls") },
                    colors = transparentListItemColors(),
                    modifier = Modifier.clickable(role = Role.Button, onClick = onLogin),
                )
            }
        }
        entry(SettingsPage.Account, "Sign out platform chats Kick YouTube Twitch Rumble Facebook cookies logout switch") {
            ListItem(
                leadingContent = { Icon(Icons.AutoMirrored.Filled.Logout, null) },
                headlineContent = { Text("Sign out of platform chats") },
                supportingContent = { Text("Clear Kick, YouTube, Twitch, Rumble and Facebook chat logins without signing out of destiny.gg") },
                colors = transparentListItemColors(),
                modifier = Modifier.clickable(role = Role.Button) { confirmClearPlatforms = true },
            )
        }
        if (onExportSettings != null) {
            entry(SettingsPage.Account, "Export settings backup json save") {
                ListItem(
                    leadingContent = { Icon(Icons.Filled.Upload, null) },
                    headlineContent = { Text("Export settings") },
                    supportingContent = { Text("Save preferences, highlights, ignores, tags and favorite emotes to a JSON file") },
                    colors = transparentListItemColors(),
                    modifier = Modifier.clickable(role = Role.Button) { exportLauncher.launch("tinyscreen-settings.json") },
                )
            }
        }
        if (onImportSettings != null) {
            entry(SettingsPage.Account, "Import settings restore backup json") {
                ListItem(
                    leadingContent = { Icon(Icons.Filled.Download, null) },
                    headlineContent = { Text("Import settings") },
                    supportingContent = { Text("Restore preferences from a previously exported JSON file") },
                    colors = transparentListItemColors(),
                    modifier = Modifier.clickable(role = Role.Button) { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                )
            }
        }

        val controls = settings.playerControls
        fun updateControls(block: (PlayerControlsConfig) -> PlayerControlsConfig) =
            onChange { it.copy(playerControls = block(it.playerControls).sanitized()) }

        entry(SettingsPage.Playback, "Player controls preset Xtra Pro Live stream VOD Minimal Bedtime save custom") {
            PlayerPresetRow(
                config = controls,
                customPresets = settings.customPlayerPresets,
                onApplyBuiltIn = { preset -> onChange { it.applyPlayerPreset(preset) } },
                onApplyCustom = { custom -> onChange { it.applyCustomPlayerPreset(custom) } },
                onDeleteCustom = { id -> onChange { it.withoutCustomPlayerPreset(id) } },
                onSaveCurrent = { savingPlayerPreset = true },
            )
        }
        entry(SettingsPage.Playback, "Overlay buttons player HUD quality reload audio speed stats sleep latency captions boost mute resize lock pip") {
            PlayerButtonsRow(selected = controls.buttons) { btn ->
                updateControls {
                    val next = if (btn in it.buttons) it.buttons - btn else it.buttons + btn
                    it.copy(buttons = next)
                }
            }
        }
        entry(SettingsPage.Playback, "Seek step skip forward back seconds jump") {
            ChoiceRow(
                "Seek step",
                "Seconds jumped by the transport buttons and double-tap seeking",
                PlayerControlsConfig.seekStepChoices.map { "${it}s" },
                "${controls.seekStepSeconds}s",
            ) { label ->
                label.removeSuffix("s").toIntOrNull()?.let { sec -> updateControls { it.copy(seekStepSeconds = sec) } }
            }
        }
        entry(SettingsPage.Playback, "Hide controls timeout auto-hide overlay") {
            ChoiceRow(
                "Hide controls after",
                "How long player controls stay visible while playing",
                PlayerControlsConfig.controlsTimeoutChoices.map(PlayerControlsConfig::formatTimeout),
                PlayerControlsConfig.formatTimeout(controls.controlsTimeoutMs),
            ) { label ->
                val ms = PlayerControlsConfig.controlsTimeoutChoices.firstOrNull { PlayerControlsConfig.formatTimeout(it) == label }
                if (ms != null) updateControls { it.copy(controlsTimeoutMs = ms) }
            }
        }
        entry(SettingsPage.Playback, "Default resize mode aspect ratio fit fill crop stretch width") {
            ChoiceRow(
                "Default resize mode",
                "How video fills the player before you cycle resize or pinch",
                VideoResizeMode.entries.map { it.label },
                controls.resizeMode.label,
            ) { label ->
                VideoResizeMode.entries.firstOrNull { it.label == label }?.let { mode ->
                    updateControls { it.copy(resizeMode = mode) }
                }
            }
        }
        entry(SettingsPage.Playback, "Brightness volume swipe gestures vertical edge fullscreen always") {
            ChoiceRow(
                "Brightness & volume swipes",
                "Vertical drag on the left edge dims the screen; the right edge adjusts volume",
                GestureScope.entries.map { it.label },
                controls.swipeBrightnessVolume.label,
            ) { label ->
                GestureScope.entries.firstOrNull { it.label == label }?.let { scope ->
                    updateControls { it.copy(swipeBrightnessVolume = scope) }
                }
            }
        }
        entry(SettingsPage.Playback, "Hold speed fast forward long press 2x") {
            ChoiceRow(
                "Hold to speed up",
                "Speed applied while pressing and holding on a seekable video",
                PlayerControlsConfig.holdSpeedChoices.map(PlayerControlsConfig::formatHoldSpeed),
                PlayerControlsConfig.formatHoldSpeed(controls.holdSpeed),
            ) { label ->
                val speed = PlayerControlsConfig.holdSpeedChoices.firstOrNull { PlayerControlsConfig.formatHoldSpeed(it) == label }
                if (speed != null) updateControls { it.copy(holdSpeed = speed) }
            }
        }
        entry(SettingsPage.Playback, "Volume boost audio gain loudness dB quiet streams") {
            ChoiceRow(
                "Volume boost",
                "Extra loudness gain for quiet streams and embeds",
                PlayerControlsConfig.audioBoostChoices.map(PlayerControlsConfig::formatBoost),
                PlayerControlsConfig.formatBoost(controls.audioBoostDb),
            ) { label ->
                val db = PlayerControlsConfig.audioBoostChoices.firstOrNull { PlayerControlsConfig.formatBoost(it) == label }
                if (db != null) updateControls { it.copy(audioBoostDb = db) }
            }
        }
        toggle(
            SettingsPage.Playback,
            "Horizontal swipe to seek",
            "Drag sideways across the video to scrub VODs and live DVR windows",
            controls.swipeSeek,
        ) { v -> updateControls { it.copy(swipeSeek = v) } }
        toggle(
            SettingsPage.Playback,
            "Double-tap to seek",
            "Double-tap the left or right third of the video to jump back or forward",
            controls.doubleTapSeek,
        ) { v -> updateControls { it.copy(doubleTapSeek = v) } }
        toggle(
            SettingsPage.Playback,
            "Pinch to zoom / fit",
            "Pinch out to fill the screen, pinch in to return to fit",
            controls.pinchResize,
        ) { v -> updateControls { it.copy(pinchResize = v) } }
        toggle(
            SettingsPage.Playback,
            "Stats overlay",
            "Show live resolution, bitrate, buffer, latency and dropped frames on the video",
            controls.showStatsOverlay,
        ) { v -> updateControls { it.copy(showStatsOverlay = v) } }

        entry(SettingsPage.Playback, "") { Header("Stream & quality") }
        entry(SettingsPage.Playback, "Preferred platform Kick YouTube Twitch Rumble") {
            ChoiceRow(
                "Preferred platform",
                "Which of Destiny's simultaneous streams to open",
                PlatformPreference.entries.map { it.label },
                settings.preferredPlatform.label,
            ) { label -> onChange { s -> s.copy(preferredPlatform = PlatformPreference.entries.first { it.label == label }) } }
        }
        entry(SettingsPage.Playback, "Quality on Wi-Fi resolution auto source audio only") {
            QualityRow(
                "Quality on Wi-Fi",
                "Unmetered networks${if (!metered) " · in use now" else ""}. Auto adapts to the connection; " +
                    "a resolution plays the best stream up to it",
                settings.qualityWifi,
            ) { q -> onChange { it.copy(qualityWifi = q) } }
        }
        entry(SettingsPage.Playback, "Quality on mobile data resolution auto source audio only metered hotspot") {
            QualityRow(
                "Quality on mobile data",
                "Metered networks, including hotspots${if (metered) " · in use now" else ""}",
                settings.qualityMobile,
            ) { q -> onChange { it.copy(qualityMobile = q) } }
        }
        toggle(
            SettingsPage.Playback,
            "Remember the quality I pick",
            "A quality picked in the player becomes the default for the network you're on",
            settings.rememberQuality,
        ) { v -> onChange { it.copy(rememberQuality = v) } }
        toggle(SettingsPage.Playback, "Native player", "Play Kick, Twitch, YouTube and Rumble in the built-in player instead of web embeds", settings.nativePlayer) { v -> onChange { it.copy(nativePlayer = v) } }
        toggle(SettingsPage.Playback, "Low latency", "Stay close to the live edge", settings.lowLatency) { v -> onChange { it.copy(lowLatency = v) } }
        toggle(SettingsPage.Playback, "Background playback", "Keep audio playing when you leave the app", settings.backgroundPlayback) { v -> onChange { it.copy(backgroundPlayback = v) } }
        toggle(SettingsPage.Playback, "Picture-in-picture on leave", "Shrink the stream into a floating window when you go home", settings.autoPip) { v -> onChange { it.copy(autoPip = v) } }
        toggle(
            SettingsPage.Playback,
            "Play alongside other apps",
            "Spotify and other apps' audio keep playing with the stream instead of one pausing the other. Calls still pause it",
            settings.mixWithOtherApps,
        ) { v -> onChange { it.copy(mixWithOtherApps = v) } }
        toggle(SettingsPage.Playback, "Block ads", "Strip stitched Twitch ads and block ad/tracker hosts in web views", settings.adblock) { v -> onChange { it.copy(adblock = v) } }
        toggle(SettingsPage.Playback, "SponsorBlock", "Skip sponsor, self-promo and intro segments on YouTube VODs", settings.sponsorBlock) { v -> onChange { it.copy(sponsorBlock = v) } }
        entry(SettingsPage.Playback, "Open supported links destiny.gg bigscreen default app") {
            val intent = Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, Uri.fromParts("package", context.packageName, null))
            ListItem(
                headlineContent = { Text("Open supported links") },
                supportingContent = { Text("Choose in Android's settings whether destiny.gg/bigscreen links open in Tinyscreen") },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null) },
                colors = transparentListItemColors(),
                modifier = Modifier.clickable(role = Role.Button) {
                    try { context.startActivity(intent) } catch (_: ActivityNotFoundException) {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intent.data))
                    }
                },
            )
        }

        toggle(SettingsPage.Chat, "Use web chat", "Load destiny.gg's own chat page instead of the native chat", settings.webChat) { v -> onChange { it.copy(webChat = v) } }
        toggle(SettingsPage.Chat, "Platform chat tabs", "Swipe or tap between destiny.gg chat and Destiny's chat on Kick, YouTube and other platforms", settings.platformChatTabs) { v ->
            onChange { it.copy(platformChatTabs = v) }
        }
        if (settings.platformChatTabs) {
            entry(SettingsPage.Chat, "Chat tabs for Kick YouTube Twitch Rumble Facebook") {
                PlatformChatChoices(settings.hiddenChatPlatforms) { hidden -> onChange { it.copy(hiddenChatPlatforms = hidden) } }
            }
            toggle(SettingsPage.Chat, "Chat of other streams", "A tab for the chat of whoever bigscreen is showing", settings.otherStreamChatTab) { v -> onChange { it.copy(otherStreamChatTab = v) } }
        }
        entry(SettingsPage.Chat, "Chat text size font") {
            // Saved when you let go, not on every frame of the drag
            var fontScale by remember(settings.chatFontScale) { mutableFloatStateOf(settings.chatFontScale) }
            ListItem(
                headlineContent = { Text("Chat text size") },
                supportingContent = {
                    Slider(
                        value = fontScale,
                        onValueChange = { fontScale = it },
                        onValueChangeFinished = { onChange { it.copy(chatFontScale = fontScale) } },
                        valueRange = CHAT_FONT_SCALE_RANGE,
                        steps = 16,
                        modifier = Modifier.semantics { contentDescription = "Chat text size" },
                    )
                },
                trailingContent = { Text("${(fontScale * 100).toInt()}%") },
                colors = transparentListItemColors(),
            )
        }
        toggle(SettingsPage.Chat, "Timestamps", null, settings.showTimestamps) { v -> onChange { it.copy(showTimestamps = v) } }
        toggle(SettingsPage.Chat, "Hide flairs", null, settings.hideFlairs) { v -> onChange { it.copy(hideFlairs = v) } }
        toggle(SettingsPage.Chat, "Animated emotes", null, settings.animateEmotes) { v -> onChange { it.copy(animateEmotes = v) } }
        toggle(SettingsPage.Chat, "Greentext", "Colour messages starting with >", settings.greentext) { v -> onChange { it.copy(greentext = v) } }
        toggle(SettingsPage.Chat, "Format embed links", "Turn #kick/… style links into buttons", settings.formatEmbedLinks) { v -> onChange { it.copy(formatEmbedLinks = v) } }
        toggle(SettingsPage.Chat, "Inline link previews", "Show YouTube titles and thumbnails under chat messages", settings.inlineLinkPreviews) { v -> onChange { it.copy(inlineLinkPreviews = v) } }
        toggle(SettingsPage.Chat, "Show combos", "C-C-C-COMBO counters for repeated emotes", settings.showCombos) { v -> onChange { it.copy(showCombos = v) } }
        toggle(SettingsPage.Chat, "Join/leave notices", null, settings.showJoinLeave) { v -> onChange { it.copy(showJoinLeave = v) } }
        toggle(SettingsPage.Chat, "Whispers in chat", "Show incoming whispers inline in the chat", settings.whispersInChat) { v -> onChange { it.copy(whispersInChat = v) } }
        entry(SettingsPage.Chat, "Chat history messages kept lines") {
            ChoiceRow(
                "Chat history",
                "Messages kept while you're at the bottom of chat. Scrolled up, chat pauses and keeps up to " +
                    "${java.text.NumberFormat.getIntegerInstance().format(AppSettings.CHAT_LINES_UNPINNED)} so nothing moves while you read",
                AppSettings.chatLineChoices.map { it.toString() },
                settings.chatLines.toString(),
            ) { v -> onChange { it.copy(chatLines = v.toInt()) } }
        }

        toggle(SettingsPage.Filters, "Highlight mentions", "Messages that mention you or your highlight words", settings.highlightMentions) { v -> onChange { it.copy(highlightMentions = v) } }
        entry(SettingsPage.Filters, "Highlight words") { WordsRow("Highlight words", settings.highlightWords.sorted()) { editing = "highlight" } }
        entry(SettingsPage.Filters, "Highlighted users") { WordsRow("Highlighted users", settings.highlightNicks.sorted()) { editing = "highlightNicks" } }
        entry(SettingsPage.Filters, "Tagged users colour color tag note") {
            WordsRow(
                "Tagged users",
                settings.taggedUsers.sorted().map { raw ->
                    val nickName = raw.substringBefore('=')
                    val colorAndNote = raw.substringAfter('=', "")
                    val colorPart = colorAndNote.substringBefore('|')
                    val notePart = colorAndNote.substringAfter('|', "").takeIf { it.isNotBlank() }
                    if (notePart != null) "$nickName ($colorPart · $notePart)" else "$nickName ($colorPart)"
                },
            ) { editing = "tags" }
        }
        entry(SettingsPage.Filters, "Ignored users") { WordsRow("Ignored users", settings.ignoredUsers.sorted()) { editing = "ignore" } }
        toggle(SettingsPage.Filters, "Hide mentions of ignored users", null, settings.hideIgnoredMentions) { v -> onChange { it.copy(hideIgnoredMentions = v) } }
        toggle(SettingsPage.Filters, "Hide NSFW links", null, settings.hideNsfw) { v -> onChange { it.copy(hideNsfw = v) } }
        toggle(SettingsPage.Filters, "Hide NSFL links", null, settings.hideNsfl) { v -> onChange { it.copy(hideNsfl = v) } }
        toggle(SettingsPage.Filters, "Blur tagged links", "Hide NSFW, NSFL and spoiler links behind a tap-to-reveal label", settings.blurTaggedLinks) { v -> onChange { it.copy(blurTaggedLinks = v) } }
        toggle(SettingsPage.Filters, "Show removed messages", "Keep messages from muted/banned users, struck through", settings.showRemoved) { v -> onChange { it.copy(showRemoved = v) } }

        toggle(SettingsPage.Notifications, "Whisper notifications", "Notify when someone whispers you while the app is in the background", settings.notifyWhispers) { v ->
            if (v) enableNotification("whispers") { it.copy(notifyWhispers = true) } else onChange { it.copy(notifyWhispers = false) }
        }
        toggle(SettingsPage.Notifications, "Highlight notifications", "Notify when you're mentioned while the app is in the background; custom highlight words and users only notify while chat stays connected", settings.notifyHighlights) { v ->
            if (v) enableNotification("mentions and highlights") { it.copy(notifyHighlights = true) } else onChange { it.copy(notifyHighlights = false) }
        }
        toggle(SettingsPage.Notifications, "Stream live notifications", "Notify when Destiny goes live while the app is in the background", settings.notifyStreamLive) { v ->
            if (v) enableNotification("when Destiny goes live") { it.copy(notifyStreamLive = true) } else onChange { it.copy(notifyStreamLive = false) }
        }

        val isDark = LocalIsDarkTheme.current
        entry(SettingsPage.Look, "Theme mode dark light auto system day night scheduled appearance") {
            val modeSubtitle = if (settings.themeMode == ThemeMode.Scheduled) {
                "Dark from ${formatScheduleTime(context, settings.darkStartMinutes)} to ${formatScheduleTime(context, settings.darkEndMinutes)}"
            } else {
                settings.themeMode.summary
            }
            ChoiceRow(
                "Theme mode",
                modeSubtitle,
                ThemeMode.entries.map { it.label },
                settings.themeMode.label,
                trailingCheck = true,
            ) { label ->
                onChange { s -> s.copy(themeMode = ThemeMode.entries.first { it.label == label }) }
            }
        }
        if (settings.themeMode == ThemeMode.Scheduled) {
            entry(SettingsPage.Look, "Dark starts schedule night time sunset") {
                ListItem(
                    leadingContent = { Icon(Icons.Filled.Schedule, null) },
                    headlineContent = { Text("Dark starts") },
                    supportingContent = { Text(formatScheduleTime(context, settings.darkStartMinutes)) },
                    colors = transparentListItemColors(),
                    modifier = Modifier.clickable(role = Role.Button) { editingScheduleTime = "start" },
                )
            }
            entry(SettingsPage.Look, "Dark ends schedule day morning time sunrise") {
                ListItem(
                    leadingContent = { Icon(Icons.Filled.Schedule, null) },
                    headlineContent = { Text("Dark ends") },
                    supportingContent = { Text(formatScheduleTime(context, settings.darkEndMinutes)) },
                    colors = transparentListItemColors(),
                    modifier = Modifier.clickable(role = Role.Button) { editingScheduleTime = "end" },
                )
            }
        }
        entry(
            SettingsPage.Look,
            "Colour theme palette colors Material You dynamic wallpaper DGG Classic Nord Warm Sepia Rose Emerald High contrast",
        ) {
            ThemePaletteRow(
                selected = settings.theme,
                darkTheme = isDark,
                pureBlack = settings.pureBlack,
                onSelect = { chosen -> onChange { it.copy(theme = chosen) } },
            )
        }
        toggle(
            SettingsPage.Look,
            "Pure black",
            if (isDark) "For OLED screens" else "For OLED screens (applies when dark mode is active)",
            settings.pureBlack,
        ) { v -> onChange { it.copy(pureBlack = v) } }

        val normalUi = settings.normalUi
        val unfoldedUi = settings.unfoldedUi
        fun updateNormalUi(block: (NormalUiConfig) -> NormalUiConfig) =
            onChange { it.copy(normalUi = block(it.normalUi).sanitized()) }
        fun updateUnfoldedUi(block: (UnfoldedUiConfig) -> UnfoldedUiConfig) =
            onChange { it.copy(unfoldedUi = block(it.unfoldedUi).sanitized()) }

        entry(SettingsPage.Look, "UI layout presets normal phone unfolded tablet") {
            Column {
                Header("UI layout & presets")
                UiModeSelectorRow(
                    selected = editingUiMode,
                    activeMode = activeUiMode,
                    onSelect = { editingUiMode = it },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
        }

        // Normal (phone & cover screen) layout presets & customization
        entry(
            SettingsPage.Look,
            "Normal mode UI presets phone cover Default Cinema Chat focus One-handed Stream info save custom",
            mode = UiMode.Normal,
        ) {
            NormalUiPresetSection(
                config = normalUi,
                customPresets = settings.customNormalUiPresets,
                onApplyBuiltIn = { preset -> onChange { it.applyNormalUiPreset(preset) } },
                onApplyCustom = { custom -> onChange { it.applyCustomNormalUiPreset(custom) } },
                onDeleteCustom = { id -> onChange { it.withoutCustomNormalUiPreset(id) } },
                onSaveCurrent = { savingUiPresetMode = UiMode.Normal },
            )
        }
        entry(SettingsPage.Look, "Normal portrait video size height compact 16:9 large", mode = UiMode.Normal) {
            UiChipRow(
                "Portrait video size",
                "Height of the player frame above chat",
                PortraitVideoSize.entries.map { it.label },
                normalUi.videoSize.label,
            ) { label ->
                PortraitVideoSize.entries.firstOrNull { it.label == label }?.let { v -> updateNormalUi { it.copy(videoSize = v) } }
            }
        }
        entry(SettingsPage.Look, "Normal portrait stream details bar compact expanded hidden cinema", mode = UiMode.Normal) {
            UiChipRow(
                "Stream details bar",
                "Title, badges and stream actions under the video",
                PortraitDetailsBar.entries.map { it.label },
                normalUi.detailsBar.label,
            ) { label ->
                PortraitDetailsBar.entries.firstOrNull { it.label == label }?.let { v -> updateNormalUi { it.copy(detailsBar = v) } }
            }
        }
        entry(SettingsPage.Look, "Normal chat bar position top bottom one handed thumb", mode = UiMode.Normal) {
            UiChipRow(
                "Chat bar position",
                "Place chat tabs and menu at the top or bottom of chat",
                ChatBarPosition.entries.map { it.label },
                normalUi.chatBarPosition.label,
            ) { label ->
                ChatBarPosition.entries.firstOrNull { it.label == label }?.let { v -> updateNormalUi { it.copy(chatBarPosition = v) } }
            }
        }
        entry(SettingsPage.Look, "Normal chat density compact comfortable spacing padding", mode = UiMode.Normal) {
            UiChipRow(
                "Chat density",
                "Row padding and line spacing in chat",
                ChatDensity.entries.map { it.label },
                normalUi.chatDensity.label,
            ) { label ->
                ChatDensity.entries.firstOrNull { it.label == label }?.let { v -> updateNormalUi { it.copy(chatDensity = v) } }
            }
        }
        toggle(
            SettingsPage.Look,
            "Show top embeds",
            "The list of streams chat is watching in portrait",
            normalUi.showTopEmbeds,
            mode = UiMode.Normal,
        ) { v -> updateNormalUi { it.copy(showTopEmbeds = v) } }
        toggle(
            SettingsPage.Look,
            "Inline chat bar buttons",
            "Show Whispers, Users and Chat-only icons directly on the chat strip",
            normalUi.showInlineChatActions,
            mode = UiMode.Normal,
        ) { v -> updateNormalUi { it.copy(showInlineChatActions = v) } }
        toggle(
            SettingsPage.Look,
            "Show chat in landscape",
            "Keep chat visible beside the video when holding the phone sideways",
            normalUi.landscapeChatVisible,
            mode = UiMode.Normal,
        ) { v -> updateNormalUi { it.copy(landscapeChatVisible = v) } }
        entry(SettingsPage.Look, "Landscape chat side left right swap sides", mode = UiMode.Normal) {
            UiChipRow(
                "Landscape chat side",
                "Which side chat sits on when holding the phone sideways",
                ChatSide.entries.map { it.label },
                normalUi.landscapeChatSide.label,
            ) { label ->
                ChatSide.entries.firstOrNull { it.label == label }?.let { v -> updateNormalUi { it.copy(landscapeChatSide = v) } }
            }
        }
        entry(SettingsPage.Look, "Landscape chat width size slider", mode = UiMode.Normal) {
            UiSliderRow(
                "Landscape chat width",
                normalUi.landscapeChatWidthFraction,
                0.20f..0.60f,
            ) { f -> updateNormalUi { it.copy(landscapeChatWidthFraction = f) } }
        }
        toggle(
            SettingsPage.Look,
            "Top embeds in landscape",
            "Show the top embeds strip above chat when sideways",
            normalUi.landscapeShowTopEmbeds,
            mode = UiMode.Normal,
        ) { v -> updateNormalUi { it.copy(landscapeShowTopEmbeds = v) } }
        toggle(
            SettingsPage.Look,
            "Stream details in tall landscape",
            "Show stream controls under the video when height allows",
            normalUi.landscapeShowControls,
            mode = UiMode.Normal,
        ) { v -> updateNormalUi { it.copy(landscapeShowControls = v) } }

        // Unfolded (inner foldable screen & tablet) layout presets & customization
        entry(
            SettingsPage.Look,
            "Unfolded mode UI presets tablet foldable Default Theater Stacked hub Cinema split Chat heavy Left-handed save custom",
            mode = UiMode.Unfolded,
        ) {
            UnfoldedUiPresetSection(
                config = unfoldedUi,
                customPresets = settings.customUnfoldedUiPresets,
                onApplyBuiltIn = { preset -> onChange { it.applyUnfoldedUiPreset(preset) } },
                onApplyCustom = { custom -> onChange { it.applyCustomUnfoldedUiPreset(custom) } },
                onDeleteCustom = { id -> onChange { it.withoutCustomUnfoldedUiPreset(id) } },
                onSaveCurrent = { savingUiPresetMode = UiMode.Unfolded },
            )
        }
        entry(SettingsPage.Look, "Unfolded layout beside stacked chat under video foldable tablet", mode = UiMode.Unfolded) {
            UiChipRow(
                "Unfolded layout",
                "Place chat beside the video or stack full-width video on top",
                UnfoldedArrangement.entries.map { it.label },
                unfoldedUi.arrangement.label,
            ) { label ->
                UnfoldedArrangement.entries.firstOrNull { it.label == label }?.let { v -> updateUnfoldedUi { it.copy(arrangement = v) } }
            }
        }
        // As in the Layout sheet: stacked Theater has no side column, so the side only matters beside the
        // video or the details rail
        if (unfoldedUi.arrangement == UnfoldedArrangement.Beside || unfoldedUi.showDetailsPane) {
            entry(SettingsPage.Look, "Unfolded chat side left right swap sides", mode = UiMode.Unfolded) {
                UiChipRow(
                    "Chat side",
                    "Which side chat sits on when unfolded",
                    ChatSide.entries.map { it.label },
                    unfoldedUi.chatSide.label,
                ) { label ->
                    ChatSide.entries.firstOrNull { it.label == label }?.let { v -> updateUnfoldedUi { it.copy(chatSide = v) } }
                }
            }
        }
        if (unfoldedUi.arrangement == UnfoldedArrangement.Beside) {
            entry(SettingsPage.Look, "Unfolded chat column width size slider", mode = UiMode.Unfolded) {
                // The range the layout can really draw on this window, as in the Layout sheet; opened on a
                // phone-sized screen, the unfolded window isn't known, so the full range is offered
                val window = LocalConfiguration.current
                val widthRange = if (window.smallestScreenWidthDp >= 600) {
                    besideChatWidthRange(window.screenWidthDp.toFloat())
                } else {
                    0.22f..0.62f
                }
                if (widthRange != null) {
                    UiSliderRow(
                        "Chat column width",
                        unfoldedUi.chatWidthFraction,
                        widthRange,
                    ) { f -> updateUnfoldedUi { it.copy(chatWidthFraction = f) } }
                }
            }
        } else if (unfoldedUi.showDetailsPane) {
            entry(SettingsPage.Look, "Unfolded stacked details rail width size slider", mode = UiMode.Unfolded) {
                UiSliderRow(
                    "Details rail width",
                    unfoldedUi.detailsWidthFraction,
                    0.24f..0.46f,
                ) { f -> updateUnfoldedUi { it.copy(detailsWidthFraction = f) } }
            }
        }
        entry(SettingsPage.Look, "Unfolded video height size compact 16:9 large", mode = UiMode.Unfolded) {
            UiChipRow(
                "Video height",
                "Relative video size when sharing space with details or stacked chat",
                UnfoldedVideoHeight.entries.map { it.label },
                unfoldedUi.videoHeight.label,
            ) { label ->
                UnfoldedVideoHeight.entries.firstOrNull { it.label == label }?.let { v -> updateUnfoldedUi { it.copy(videoHeight = v) } }
            }
        }
        toggle(
            SettingsPage.Look,
            "Show details & browse pane",
            "Off gives pure video + chat (Theater / Cinema split)",
            unfoldedUi.showDetailsPane,
            mode = UiMode.Unfolded,
        ) { v -> updateUnfoldedUi { it.copy(showDetailsPane = v) } }
        if (unfoldedUi.showDetailsPane) {
            toggle(
                SettingsPage.Look,
                "Show embeds & VODs grid",
                "Keep the browse list visible under stream details when unfolded",
                unfoldedUi.showBrowsePane,
                mode = UiMode.Unfolded,
            ) { v -> updateUnfoldedUi { it.copy(showBrowsePane = v) } }
            if (unfoldedUi.showBrowsePane) {
                toggle(
                    SettingsPage.Look,
                    "Show top embeds when unfolded",
                    "The list of streams chat is watching",
                    unfoldedUi.showTopEmbeds,
                    mode = UiMode.Unfolded,
                ) { v -> updateUnfoldedUi { it.copy(showTopEmbeds = v) } }
            }
        }
        entry(SettingsPage.Look, "Unfolded chat bar position top bottom thumb", mode = UiMode.Unfolded) {
            UiChipRow(
                "Chat bar position",
                "Place chat tabs and menu at the top or bottom of chat",
                ChatBarPosition.entries.map { it.label },
                unfoldedUi.chatBarPosition.label,
            ) { label ->
                ChatBarPosition.entries.firstOrNull { it.label == label }?.let { v -> updateUnfoldedUi { it.copy(chatBarPosition = v) } }
            }
        }
        entry(SettingsPage.Look, "Unfolded chat density compact comfortable spacing padding", mode = UiMode.Unfolded) {
            UiChipRow(
                "Chat density",
                "Row padding and line spacing in unfolded chat",
                ChatDensity.entries.map { it.label },
                unfoldedUi.chatDensity.label,
            ) { label ->
                ChatDensity.entries.firstOrNull { it.label == label }?.let { v -> updateUnfoldedUi { it.copy(chatDensity = v) } }
            }
        }
        toggle(
            SettingsPage.Look,
            "Inline chat bar buttons",
            "Show Whispers and Users icons directly on the unfolded chat strip",
            unfoldedUi.showInlineChatActions,
            mode = UiMode.Unfolded,
        ) { v -> updateUnfoldedUi { it.copy(showInlineChatActions = v) } }
    }

    // With the room for it (unfolded, a tablet) the pages are listed beside the one that's open
    BoxWithConstraints {
        val windowWidth = with(LocalDensity.current) { constraints.maxWidth.toDp() }
        val twoPane = windowWidth >= 720.dp
        val listWidth = (windowWidth * 0.36f).coerceIn(280.dp, 360.dp)
        BackHandler(enabled = page != null && !twoPane) { page = null }
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(if (twoPane) "Settings" else page?.title ?: "Settings") },
                    navigationIcon = {
                        IconButton(onClick = { if (page != null && !twoPane) page = null else onBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                    },
                )
            },
        ) { padding ->
            val search = query.trim()
            val searchField: @Composable () -> Unit = {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = if (query.isNotEmpty()) {
                        { IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "Clear search") } }
                    } else {
                        null
                    },
                    placeholder = { Text("Search settings") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            val about: @Composable () -> Unit = {
                Text(
                    "$appLabel — an unofficial destiny.gg bigscreen client",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
            fun summary(p: SettingsPage) = if (p == SettingsPage.Account) {
                if (nick != null) "Signed in as $nick · Switch account or log out"
                else "Not signed in · Log in or manage platform chats"
            } else {
                p.summary
            }
            val pageEntries: LazyListScope.(SettingsPage) -> Unit = { p ->
                val shown = entries.filter { it.page == p && (it.mode == null || it.mode == editingUiMode) }
                items(shown.size) { shown[it].content() }
            }
            val searchResults: LazyListScope.() -> Unit = {
                val hits = entries.filter { it.words.contains(search, ignoreCase = true) }
                if (hits.isEmpty()) {
                    item { Text("No settings match \"$search\".", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp)) }
                }
                SettingsPage.entries.forEach { p ->
                    val inPage = hits.filter { it.page == p }
                    if (inPage.isNotEmpty()) {
                        item { Header(p.title) }
                        inPage.groupBy { it.mode }.forEach { (mode, matches) ->
                            if (mode != null) {
                                item { Header(if (mode == inferredMode) "${mode.name} · Active" else mode.name) }
                            }
                            items(matches.size) { matches[it].content() }
                        }
                    }
                }
            }
            if (twoPane) {
                // There's no first page to go back to here: the list is always showing
                val open = page ?: SettingsPage.entries.first()
                Row(Modifier.fillMaxSize().padding(padding).imePadding()) {
                    LazyColumn(Modifier.width(listWidth).fillMaxHeight()) {
                        item { searchField() }
                        items(SettingsPage.entries.size) { index ->
                            val p = SettingsPage.entries[index]
                            val selected = search.isEmpty() && p == open
                            val tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                            ListItem(
                                leadingContent = { Icon(p.icon, null, tint = tint) },
                                headlineContent = { Text(p.title) },
                                supportingContent = { Text(summary(p), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                colors = ListItemDefaults.colors(
                                    containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                    headlineColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    supportingColor = tint,
                                ),
                                modifier = Modifier
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .selectable(selected = selected, role = Role.Tab) {
                                        page = p
                                        query = ""
                                    },
                            )
                        }
                        item { about() }
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    // A page opens at its top, not where the last one was left
                    val detail = remember(open, search.isEmpty()) { LazyListState() }
                    LazyColumn(Modifier.weight(1f).fillMaxHeight(), state = detail) {
                        if (search.isEmpty()) {
                            item { Header(open.title) }
                            pageEntries(open)
                        } else {
                            searchResults()
                        }
                    }
                }
                return@Scaffold
            }
            val current = page
            LazyColumn(Modifier.fillMaxSize().padding(padding).imePadding().readableWidth()) {
                if (current != null) {
                    pageEntries(current)
                    return@LazyColumn
                }
                item { searchField() }
                if (search.isEmpty()) {
                    items(SettingsPage.entries.size) { index ->
                        val p = SettingsPage.entries[index]
                        ListItem(
                            leadingContent = { Icon(p.icon, null) },
                            headlineContent = { Text(p.title) },
                            supportingContent = { Text(summary(p)) },
                            colors = transparentListItemColors(),
                            modifier = Modifier.clickable(role = Role.Button) { page = p },
                        )
                    }
                    item { about() }
                } else {
                    searchResults()
                }
            }
        }
    }

    when (val help = notificationHelp) {
        is NotificationHelp.Rationale -> AlertDialog(
            onDismissRequest = { notificationHelp = null; pendingNotify = null },
            title = { Text("Allow notifications?") },
            text = { Text("Tinyscreen needs permission to notify you about ${help.reason} while it's in the background.") },
            confirmButton = {
                TextButton(onClick = { notificationHelp = null; permission.launch(notifications) }) { Text("Continue") }
            },
            dismissButton = { TextButton(onClick = { notificationHelp = null; pendingNotify = null }) { Text("Not now") } },
        )
        NotificationHelp.Blocked -> AlertDialog(
            onDismissRequest = { notificationHelp = null },
            title = { Text("Notifications are off") },
            text = { Text("Notifications for Tinyscreen are turned off. You can turn them on in system settings.") },
            confirmButton = {
                TextButton(onClick = {
                    notificationHelp = null
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    runCatching { context.startActivity(intent) }
                }) { Text("Open settings") }
            },
            dismissButton = { TextButton(onClick = { notificationHelp = null }) { Text("Cancel") } },
        )
        null -> Unit
    }

    if (confirmClearPlatforms) {
        AlertDialog(
            onDismissRequest = { confirmClearPlatforms = false },
            title = { Text("Sign out of platform chats?") },
            text = { Text("Clears saved Kick, YouTube, Twitch, Rumble and Facebook chat sessions. Your destiny.gg login stays signed in.") },
            confirmButton = {
                TextButton(onClick = { confirmClearPlatforms = false; onClearPlatformLogins() }) { Text("Sign out") }
            },
            dismissButton = { TextButton(onClick = { confirmClearPlatforms = false }) { Text("Cancel") } },
        )
    }

    when (editing) {
        "highlight" -> WordListDialog("Highlight words", settings.highlightWords, onDismiss = { editing = null }) { words ->
            onChange { it.copy(highlightWords = words) }
        }
        "ignore" -> WordListDialog("Ignored users", settings.ignoredUsers, onDismiss = { editing = null }) { words ->
            onChange { it.copy(ignoredUsers = words) }
        }
        "highlightNicks" -> WordListDialog("Highlighted users", settings.highlightNicks, onDismiss = { editing = null }) { words ->
            onChange { it.copy(highlightNicks = words) }
        }
        "tags" -> TaggedUsersDialog(settings.taggedUsers, onDismiss = { editing = null }) { tags ->
            onChange { it.copy(taggedUsers = tags) }
        }
    }

    when (editingScheduleTime) {
        "start" -> ScheduleTimeDialog(
            title = "Dark starts",
            initialMinutes = settings.darkStartMinutes,
            onDismiss = { editingScheduleTime = null },
            onSave = { mins ->
                editingScheduleTime = null
                onChange { it.copy(darkStartMinutes = mins) }
            },
        )
        "end" -> ScheduleTimeDialog(
            title = "Dark ends",
            initialMinutes = settings.darkEndMinutes,
            onDismiss = { editingScheduleTime = null },
            onSave = { mins ->
                editingScheduleTime = null
                onChange { it.copy(darkEndMinutes = mins) }
            },
        )
    }
    if (savingPlayerPreset) {
        var presetName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { savingPlayerPreset = false },
            title = { Text("Save controls preset") },
            text = {
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    label = { Text("Preset name") },
                    placeholder = { Text("e.g. Commute, Fold tabletop") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = presetName.isNotBlank(),
                    onClick = {
                        onChange { it.withSavedPlayerPreset(presetName) }
                        savingPlayerPreset = false
                    },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { savingPlayerPreset = false }) { Text("Cancel") } },
        )
    }
    savingUiPresetMode?.let { mode ->
        SaveUiPresetDialog(
            mode = mode,
            onDismiss = { savingUiPresetMode = null },
            onSave = { name ->
                onChange {
                    if (mode == UiMode.Normal) it.withSavedNormalUiPreset(name)
                    else it.withSavedUnfoldedUiPreset(name)
                }
                savingUiPresetMode = null
            },
        )
    }
}

/** The pages Settings is split into, in the order the first page lists them. */
private enum class SettingsPage(val title: String, val summary: String, val icon: ImageVector) {
    Account("Account", "Log in, switch account, log out, platform chats", Icons.Filled.Person),
    Playback("Playback", "Presets, player controls, quality, platform, background play, ads", Icons.Filled.PlayCircle),
    Chat("Chat", "Chat tabs, text size, emotes, timestamps, history", Icons.AutoMirrored.Filled.Chat),
    Filters("Highlights and filters", "Highlight words, tagged and ignored users, hidden messages", Icons.Filled.FilterAlt),
    Notifications("Notifications", "Whispers and mentions while the app is in the background", Icons.Filled.Notifications),
    Look("Layout and appearance", "Theme, colours, and normal/unfolded UI presets", Icons.Filled.Palette),
}

/** One setting: the page it lives on, the [words] search looks through, optional UI [mode] filter, and its row. */
private class SettingsEntry(val page: SettingsPage, val words: String, val mode: UiMode? = null, val content: @Composable () -> Unit)

private sealed interface NotificationHelp {
    data class Rationale(val reason: String) : NotificationHelp
    data object Blocked : NotificationHelp
}

@Composable
private fun transparentListItemColors() = ListItemDefaults.colors(containerColor = Color.Transparent)

@Composable
private fun Header(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 4.dp).semantics { heading() },
    )
}

@Composable
private fun Toggle(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    // The whole row is the switch, so TalkBack reads its title and state together
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        colors = transparentListItemColors(),
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
    )
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ChoiceRow(
    title: String,
    subtitle: String,
    options: List<String>,
    selected: String,
    trailingCheck: Boolean = false,
    onSelect: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = {
            Column {
                Text(subtitle)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                    options.forEach { option ->
                        val chosen = option == selected
                        val check: (@Composable () -> Unit)? = if (chosen) {
                            { Icon(Icons.Filled.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                        } else null
                        FilterChip(
                            selected = chosen,
                            onClick = { onSelect(option) },
                            shape = RoundedCornerShape(8.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = scheme.primaryContainer,
                                selectedLabelColor = scheme.onPrimaryContainer,
                                selectedLeadingIconColor = scheme.onPrimaryContainer,
                                selectedTrailingIconColor = scheme.onPrimaryContainer,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = chosen,
                                borderColor = scheme.outlineVariant,
                                selectedBorderColor = scheme.primary,
                                selectedBorderWidth = 1.dp,
                            ),
                            label = { Text(option) },
                            leadingIcon = if (trailingCheck) null else check,
                            trailingIcon = if (trailingCheck) check else null,
                        )
                    }
                }
            }
        },
        colors = transparentListItemColors(),
    )
}

@Composable
private fun QualityRow(title: String, subtitle: String, value: String, onSelect: (String) -> Unit) {
    // A remembered pick can be a resolution that isn't one of the usual choices, such as 160p
    val current = if (value in Quality.choices || value.toIntOrNull() != null) value else Quality.AUTO
    val choices = if (current in Quality.choices) Quality.choices else Quality.choices + current
    ChoiceRow(title, subtitle, choices.map(Quality::label), Quality.label(current)) { label ->
        onSelect(choices.first { Quality.label(it) == label })
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PlayerPresetRow(
    config: PlayerControlsConfig,
    customPresets: List<CustomPlayerPreset>,
    onApplyBuiltIn: (PlayerPreset) -> Unit,
    onApplyCustom: (CustomPlayerPreset) -> Unit,
    onDeleteCustom: (String) -> Unit,
    onSaveCurrent: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // The same choice as the player's own sheet: a saved preset that matches the whole setup wins
    val match = matchPlayerPreset(config, customPresets)
    val matchedBuiltIn = match.builtIn
    val matchedCustom = match.custom
    val subtitle = when {
        matchedBuiltIn != null -> matchedBuiltIn.summary
        matchedCustom != null -> "Saved preset · ${matchedCustom.config.buttons.size} buttons, ${matchedCustom.config.seekStepSeconds}s seek"
        else -> "Custom · ${config.buttons.size} buttons, ${config.seekStepSeconds}s seek"
    }
    ListItem(
        headlineContent = { Text("Player controls preset") },
        supportingContent = {
            Column {
                Text(subtitle)
                androidx.compose.foundation.layout.FlowRow(
                    modifier = Modifier.padding(top = 6.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                ) {
                    PlayerPreset.entries.forEach { preset ->
                        val chosen = matchedBuiltIn == preset
                        FilterChip(
                            selected = chosen,
                            onClick = { onApplyBuiltIn(preset) },
                            shape = RoundedCornerShape(8.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = scheme.primaryContainer,
                                selectedLabelColor = scheme.onPrimaryContainer,
                                selectedLeadingIconColor = scheme.onPrimaryContainer,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = chosen,
                                borderColor = scheme.outlineVariant,
                                selectedBorderColor = scheme.primary,
                                selectedBorderWidth = 1.dp,
                            ),
                            label = { Text(preset.label) },
                            leadingIcon = if (chosen) {
                                { Icon(Icons.Filled.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                            } else {
                                null
                            },
                        )
                    }
                    AssistChip(
                        onClick = onSaveCurrent,
                        shape = RoundedCornerShape(8.dp),
                        label = { Text("Save current") },
                        leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(FilterChipDefaults.IconSize)) },
                    )
                }
                if (customPresets.isNotEmpty()) {
                    Text(
                        "Saved presets",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                    )
                    customPresets.forEach { preset ->
                        val chosen = matchedCustom?.id == preset.id
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilterChip(
                                selected = chosen,
                                onClick = { onApplyCustom(preset) },
                                shape = RoundedCornerShape(8.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = scheme.primaryContainer,
                                    selectedLabelColor = scheme.onPrimaryContainer,
                                    selectedLeadingIconColor = scheme.onPrimaryContainer,
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = chosen,
                                    borderColor = scheme.outlineVariant,
                                    selectedBorderColor = scheme.primary,
                                    selectedBorderWidth = 1.dp,
                                ),
                                label = { Text(preset.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingIcon = if (chosen) {
                                    { Icon(Icons.Filled.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                                } else {
                                    null
                                },
                            )
                            Spacer(Modifier.width(4.dp))
                            IconButton(onClick = { onDeleteCustom(preset.id) }) {
                                Icon(Icons.Filled.Delete, "Delete ${preset.name}", tint = scheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        colors = transparentListItemColors(),
    )
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PlayerButtonsRow(selected: Set<PlayerButton>, onToggle: (PlayerButton) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    ListItem(
        headlineContent = { Text("Overlay buttons") },
        supportingContent = {
            Column {
                Text("Quick controls shown directly on the video player")
                androidx.compose.foundation.layout.FlowRow(
                    modifier = Modifier.padding(top = 6.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                ) {
                    PlayerButton.entries.forEach { button ->
                        val chosen = button in selected
                        FilterChip(
                            selected = chosen,
                            onClick = { onToggle(button) },
                            shape = RoundedCornerShape(8.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = scheme.primaryContainer,
                                selectedLabelColor = scheme.onPrimaryContainer,
                                selectedLeadingIconColor = scheme.onPrimaryContainer,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = chosen,
                                borderColor = scheme.outlineVariant,
                                selectedBorderColor = scheme.primary,
                                selectedBorderWidth = 1.dp,
                            ),
                            label = { Text(button.shortLabel) },
                            leadingIcon = if (chosen) {
                                { Icon(Icons.Filled.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        },
        colors = transparentListItemColors(),
    )
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ThemePaletteRow(
    selected: AppTheme,
    darkTheme: Boolean,
    pureBlack: Boolean,
    onSelect: (AppTheme) -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    ListItem(
        headlineContent = { Text("Colour theme") },
        supportingContent = {
            Column {
                Text(selected.summary)
                androidx.compose.foundation.layout.FlowRow(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                ) {
                    AppTheme.entries.forEach { palette ->
                        val chosen = palette == selected
                        val swatch = remember(palette, darkTheme, pureBlack, context) {
                            themeSwatchFor(palette, darkTheme, pureBlack, context)
                        }
                        Row(
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (chosen) scheme.primaryContainer else Color.Transparent)
                                .border(
                                    width = 1.dp,
                                    color = if (chosen) scheme.primary else scheme.outlineVariant,
                                    shape = RoundedCornerShape(8.dp),
                                )
                                .selectable(selected = chosen, role = Role.RadioButton) { onSelect(palette) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, scheme.outlineVariant, CircleShape),
                            ) {
                                Row(Modifier.fillMaxSize()) {
                                    Box(Modifier.weight(1f).fillMaxHeight().background(swatch.background))
                                    Column(Modifier.weight(1f).fillMaxHeight()) {
                                        Box(Modifier.weight(1f).fillMaxWidth().background(swatch.primary))
                                        Box(Modifier.weight(1f).fillMaxWidth().background(swatch.secondary))
                                    }
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                palette.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (chosen) scheme.onPrimaryContainer else scheme.onSurface,
                                maxLines = 1,
                            )
                            if (chosen) {
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    Icons.Filled.Check,
                                    null,
                                    tint = scheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        colors = transparentListItemColors(),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleTimeDialog(
    title: String,
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit,
) {
    val context = LocalContext.current
    val state = rememberTimePickerState(
        initialHour = (initialMinutes / 60).coerceIn(0, 23),
        initialMinute = (initialMinutes % 60).coerceIn(0, 59),
        is24Hour = android.text.format.DateFormat.is24HourFormat(context),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TimePicker(state = state)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(state.hour * 60 + state.minute) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun formatScheduleTime(context: android.content.Context, minutes: Int): String {
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, (minutes / 60).coerceIn(0, 23))
        set(Calendar.MINUTE, (minutes % 60).coerceIn(0, 59))
    }
    return android.text.format.DateFormat.getTimeFormat(context).format(cal.time)
}

@Composable
private fun WordsRow(title: String, words: List<String>, onEdit: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(if (words.isEmpty()) "None" else words.joinToString(", ")) },
        colors = transparentListItemColors(),
        modifier = Modifier.clickable(onClickLabel = "Edit", role = Role.Button, onClick = onEdit),
    )
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun WordListDialog(title: String, initial: Set<String>, onDismiss: () -> Unit, onSave: (Set<String>) -> Unit) {
    var words by remember { mutableStateOf(initial) }
    var input by remember { mutableStateOf("") }
    // Text typed but not yet added still counts when you press Save
    val withInput = { input.trim().takeIf { it.isNotEmpty() }?.let { words + it } ?: words }
    val add = {
        words = withInput()
        input = ""
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        label = { Text("Add to the list") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { add() }),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = add) { Text("Add") }
                }
                androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                    words.sorted().forEach { w ->
                        InputChip(
                            selected = false,
                            onClick = { words = words - w },
                            label = { Text(w) },
                            trailingIcon = { Icon(Icons.Filled.Close, "Remove") },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(withInput()); onDismiss() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Tags are "nick=colour", as `/tag nick colour` in chat saves them: a coloured bar beside that user's messages. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun TaggedUsersDialog(initial: Set<String>, onDismiss: () -> Unit, onSave: (Set<String>) -> Unit) {
    var tags by remember { mutableStateOf(initial) }
    var nick by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var colour by remember { mutableStateOf(ChatRepository.TAG_COLORS.keys.first()) }
    val withInput = {
        val name = nick.trim().lowercase()
        val cleanNote = note.trim().replace("|", " ")
        val encoded = if (cleanNote.isNotEmpty()) "$name=$colour|$cleanNote" else "$name=$colour"
        if (name.isEmpty()) tags else tags.filterNot { it.substringBefore('=') == name }.toSet() + encoded
    }
    val add = {
        tags = withInput()
        nick = ""
        note = ""
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tagged users") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("A coloured bar marks each tagged user's messages in chat.", style = MaterialTheme.typography.bodySmall)
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = nick,
                        onValueChange = { nick = it.trim() },
                        label = { Text("Username") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = add, enabled = nick.isNotBlank()) { Text("Add") }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { add() }),
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
                androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 4.dp)) {
                    ChatRepository.TAG_COLORS.forEach { (name, argb) ->
                        val chosen = name == colour
                        Box(
                            Modifier
                                .size(40.dp)
                                .selectable(selected = chosen, role = Role.RadioButton) { colour = name }
                                .semantics { contentDescription = name },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .size(26.dp)
                                    .background(Color(argb), CircleShape)
                                    .then(if (chosen) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier),
                            )
                        }
                    }
                }
                androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                    tags.sorted().forEach { tag ->
                        val colorAndNote = tag.substringAfter('=', "")
                        val argb = ChatRepository.TAG_COLORS[colorAndNote.substringBefore('|')]
                        val notePart = colorAndNote.substringAfter('|', "").takeIf { it.isNotBlank() }
                        val label = tag.substringBefore('=') + (notePart?.let { " · $it" } ?: "")
                        InputChip(
                            selected = false,
                            onClick = { tags = tags - tag },
                            label = { Text(label) },
                            leadingIcon = argb?.let { { Box(Modifier.size(12.dp).background(Color(it), CircleShape)) } },
                            trailingIcon = { Icon(Icons.Filled.Close, "Remove") },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(withInput()); onDismiss() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
