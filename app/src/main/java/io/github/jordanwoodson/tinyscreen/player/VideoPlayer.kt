package io.github.jordanwoodson.tinyscreen.player

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.SubtitleView
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import io.github.jordanwoodson.tinyscreen.settings.Quality
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Scrim = Color.Black.copy(alpha = 0.45f)
private val LiveRed = Color(0xFFE53935)

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayer(
    holder: PlayerHolder,
    title: String?,
    platformLabel: String?,
    isFullscreen: Boolean,
    inPip: Boolean,
    adBreak: Boolean,
    /** Null where the phone can't be turned (split-screen, large screens), which hides the button. */
    onToggleFullscreen: (() -> Unit)?,
    onLock: (() -> Unit)? = null,
    onEnterPip: () -> Unit,
    modifier: Modifier = Modifier,
    chatVisible: Boolean? = null,
    onToggleChat: (() -> Unit)? = null,
    /** Opens the app menu; offered where nothing else on screen does (landscape with chat hidden). */
    onMenu: (() -> Unit)? = null,
    onReload: () -> Unit = {},
    skippedLabel: String? = null,
    onUndoSkip: (() -> Unit)? = null,
    onDismissSkip: (() -> Unit)? = null,
) {
    var controlsVisible by remember { mutableStateOf(true) }
    var controlsFocused by remember { mutableStateOf(false) }
    var locked by remember { mutableStateOf(false) }
    var showUnlockHint by remember { mutableStateOf(false) }
    var holding2x by remember { mutableStateOf(false) }
    var speedBeforeHold by remember { mutableFloatStateOf(1f) }
    val state = rememberPlayerUiState(holder.player, progress = controlsVisible)
    val scope = rememberCoroutineScope()
    var zoomed by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var hideJob by remember { mutableStateOf<Job?>(null) }
    var seekFeedback by remember { mutableStateOf<String?>(null) }
    var gestureLevel by remember { mutableStateOf<Pair<ImageVector, Float>?>(null) }
    var interactionTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(isFullscreen) { if (!isFullscreen) locked = false }
    LaunchedEffect(showUnlockHint) {
        if (showUnlockHint) {
            delay(2_500)
            showUnlockHint = false
        }
    }
    LaunchedEffect(skippedLabel) {
        if (skippedLabel != null) {
            delay(5_000)
            onDismissSkip?.invoke()
        }
    }

    fun poke() {
        interactionTick++
        controlsVisible = true
    }
    val taps = remember { TapTracker() }

    val context = LocalContext.current
    val accessibility = remember(context) { context.getSystemService(AccessibilityManager::class.java) }
    var touchExploration by remember { mutableStateOf(accessibility.isTouchExplorationEnabled) }
    DisposableEffect(accessibility) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { touchExploration = it }
        accessibility.addTouchExplorationStateChangeListener(listener)
        onDispose { accessibility.removeTouchExplorationStateChangeListener(listener) }
    }
    LaunchedEffect(controlsVisible, controlsFocused, interactionTick, state.isPlaying, showSettings, touchExploration) {
        if (touchExploration) { controlsVisible = true; return@LaunchedEffect }
        if (controlsVisible && !controlsFocused && state.isPlaying && !showSettings) {
            delay(3_500)
            controlsVisible = false
        }
    }
    LaunchedEffect(seekFeedback) {
        if (seekFeedback != null) {
            delay(700)
            seekFeedback = null
        }
    }
    LaunchedEffect(gestureLevel) {
        if (gestureLevel != null) {
            delay(900)
            gestureLevel = null
        }
    }

    // The swipe-to-dim gesture only exists in fullscreen; hand brightness back to the system after
    DisposableEffect(isFullscreen) { onDispose { resetBrightness(context) } }
    Box(
        modifier
            .background(Color.Black)
            .then(if (!inPip && !controlsVisible) Modifier.semantics {
                contentDescription = "Show player controls"
                role = Role.Button
                onClick(label = "Show player controls") { poke(); true }
            } else Modifier)
            .pointerInput(locked) {
                // A tap acts at once: waiting to see whether a second one follows (as onDoubleTap does)
                // delays every show and hide of the controls. A second tap in the same third of the
                // video takes back what the first did and seeks or pauses; further taps keep seeking.
                detectTapGestures(
                    onPress = {
                        if (!locked && !inPip && state.canSeek && state.isPlaying) {
                            val job = scope.launch {
                                delay(380)
                                speedBeforeHold = holder.player.playbackParameters.speed
                                holder.player.setPlaybackSpeed(2f)
                                holding2x = true
                            }
                            try {
                                tryAwaitRelease()
                            } finally {
                                job.cancel()
                                if (holding2x) {
                                    holding2x = false
                                    holder.player.setPlaybackSpeed(speedBeforeHold)
                                }
                            }
                        }
                    },
                    onTap = { offset ->
                        if (locked) {
                            showUnlockHint = true
                            return@detectTapGestures
                        }
                        val now = SystemClock.uptimeMillis()
                        val zone = (offset.x / (size.width / 3f)).toInt().coerceIn(0, 2)
                        val zoneActionable = zone == 1 || state.canSeek
                        val again = zoneActionable && zone == taps.zone &&
                            now - taps.at <= viewConfiguration.doubleTapTimeoutMillis
                        taps.at = now
                        taps.zone = zone
                        if (!again) {
                            taps.visibleBefore = controlsVisible
                            taps.seeked = 0
                            if (controlsVisible) controlsVisible = false else poke()
                            return@detectTapGestures
                        }
                        controlsVisible = taps.visibleBefore
                        interactionTick++
                        when (zone) {
                            0 -> {
                                holder.player.seekBack(); taps.seeked += 10; seekFeedback = "−${taps.seeked}s"
                            }
                            2 -> {
                                holder.player.seekForward(); taps.seeked += 10; seekFeedback = "+${taps.seeked}s"
                            }
                            else -> {
                                if (state.playWhenReady) holder.player.pause() else holder.resume()
                                // A third tap starts over instead of toggling again
                                taps.zone = -1
                            }
                        }
                    },
                )
            }
            .pointerInput(locked) {
                if (!locked) {
                    detectTransformGestures { _, _, zoom, _ ->
                        if (zoom > 1.08f) zoomed = true else if (zoom < 0.92f) zoomed = false
                    }
                }
            }
            .then(
                if (isFullscreen && !inPip && !locked) {
                    Modifier.pointerInput(Unit) {
                        var accumulated = 0f
                        var onLeft = false
                        detectVerticalDragGestures(
                            onDragStart = { start ->
                                accumulated = 0f
                                onLeft = start.x < size.width / 2f
                            },
                            onVerticalDrag = { change, dy ->
                                accumulated -= dy / size.height
                                change.consume()
                                if (onLeft) {
                                    val level = adjustBrightness(context, accumulated)
                                    accumulated = 0f
                                    gestureLevel = Icons.Filled.Brightness6 to level
                                } else {
                                    val level = adjustVolume(context, accumulated)
                                    if (level != null) {
                                        accumulated = 0f
                                        gestureLevel = Icons.AutoMirrored.Filled.VolumeUp to level
                                    }
                                }
                            },
                        )
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        val surfaceKey by holder.surfaceKey.collectAsState()
        // A fresh surface per stream keeps a new aspect ratio from inheriting the old buffer size
        androidx.compose.runtime.key(surfaceKey) {
            ContentFrame(
                player = holder.player,
                modifier = Modifier.fillMaxSize(),
                surfaceType = SURFACE_TYPE_SURFACE_VIEW,
                contentScale = if (zoomed && !inPip) ContentScale.Crop else ContentScale.Fit,
            )
        }

        val audioOnly by holder.audioOnly.collectAsState()
        if (audioOnly) {
            // Muxed streams keep playing their smallest rendition; cover it
            Box(Modifier.fillMaxSize().background(Color.Black))
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.Headphones, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(48.dp))
                if (!inPip) Text("Audio only", color = Color.White.copy(alpha = 0.7f))
            }
        }

        CaptionOverlay(holder.player, Modifier.fillMaxSize().padding(bottom = if (controlsVisible && !inPip) 56.dp else 0.dp))

        val recovery by holder.recovery.collectAsState()
        // Automatic retries show as buffering; the error only once they've stopped or wait for a network
        val retrying = state.error != null && recovery == Recovery.Retrying
        if (adBreak) {
            Surface(
                color = Color.Black.copy(alpha = 0.8f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.align(Alignment.Center).padding(16.dp),
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Shield, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(if (inPip) "Ad blocked" else "Ad break blocked — stream resumes shortly", color = Color.White)
                }
            }
        } else if ((state.isBuffering && state.error == null) || retrying) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(if (inPip) 28.dp else 44.dp), color = Color.White)
        }

        seekFeedback?.let {
            Text(
                it,
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Center).background(Scrim, CircleShape).padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
        gestureLevel?.let { (icon, level) ->
            Surface(color = Scrim, shape = RoundedCornerShape(12.dp), modifier = Modifier.align(Alignment.Center)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, tint = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("${(level * 100).toInt()}%", color = Color.White)
                }
            }
        }

        state.error?.takeUnless { retrying }?.let { err ->
            if (!inPip) {
                Column(
                    Modifier.align(Alignment.Center).background(Scrim, RoundedCornerShape(12.dp)).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val (headline, detail) = when (recovery) {
                        Recovery.WaitingForNetwork -> "No connection" to "Resumes when you're back online"
                        Recovery.Offline -> "Stream ended" to "The channel is offline"
                        else -> "Can't play this right now" to errorDetail(err)
                    }
                    Text(headline, color = Color.White, fontWeight = FontWeight.Bold)
                    Text(detail, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, textAlign = TextAlign.Center)
                    if (recovery != Recovery.WaitingForNetwork && recovery != Recovery.Offline) {
                        // Kept small for bug reports; the sentence above is the explanation
                        Text("Error ${err.errorCode}", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(onClick = onReload) {
                        Icon(Icons.Filled.Refresh, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Retry")
                    }
                }
            }
        }

        if (holding2x) {
            Surface(
                color = Scrim,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp),
            ) {
                Text("2× speed", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp))
            }
        }
        if (skippedLabel != null && !inPip) {
            Surface(
                color = Color.Black.copy(alpha = 0.8f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 52.dp),
            ) {
                Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Skipped $skippedLabel", color = Color.White, fontSize = 12.sp)
                    if (onUndoSkip != null) {
                        TextButton(onClick = onUndoSkip) { Text("Undo", color = MaterialTheme.colorScheme.primary) }
                    }
                }
            }
        }
        if (locked && showUnlockHint && !inPip) {
            FilledTonalButton(
                onClick = { locked = false; showUnlockHint = false; poke() },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
            ) {
                Icon(Icons.Filled.LockOpen, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Unlock controls")
            }
        }

        if (!inPip && !locked) {
            AnimatedVisibility(
                visible = controlsVisible || !state.hasMedia,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize().onFocusChanged { controlsFocused = it.hasFocus }.focusGroup(),
            ) {
                Controls(
                    state = state,
                    holder = holder,
                    title = title,
                    platformLabel = platformLabel,
                    isFullscreen = isFullscreen,
                    chatVisible = chatVisible,
                    onToggleChat = onToggleChat,
                    onMenu = onMenu,
                    onToggleFullscreen = onToggleFullscreen?.let { toggle -> { poke(); toggle() } },
                    onLock = if (isFullscreen) ({ locked = true; controlsVisible = false; showUnlockHint = true }) else null,
                    onEnterPip = onEnterPip,
                    onSettings = { showSettings = true },
                    onZoom = { zoomed = !zoomed; poke() },
                    zoomed = zoomed,
                    onInteract = ::poke,
                    onReload = onReload,
                )
            }
        }
    }

    if (showSettings) {
        PlayerSettingsSheet(holder = holder, state = state, onDismiss = { showSettings = false })
    }
}

/** The last tap on the video, to tell a double tap from two separate ones. */
private class TapTracker {
    var at = 0L
    var zone = -1
    var visibleBefore = true
    var seeked = 0
}

@Composable
private fun Controls(
    state: PlayerUiState,
    holder: PlayerHolder,
    title: String?,
    platformLabel: String?,
    isFullscreen: Boolean,
    chatVisible: Boolean?,
    onToggleChat: (() -> Unit)?,
    onMenu: (() -> Unit)?,
    onToggleFullscreen: (() -> Unit)?,
    onLock: (() -> Unit)? = null,
    onEnterPip: () -> Unit,
    onSettings: () -> Unit,
    onZoom: () -> Unit,
    zoomed: Boolean,
    onInteract: () -> Unit,
    onReload: () -> Unit,
) {
    val player = holder.player
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                0f to Color.Black.copy(alpha = 0.55f),
                0.3f to Color.Transparent,
                0.65f to Color.Transparent,
                1f to Color.Black.copy(alpha = 0.65f),
            ),
        ),
    ) {
        // Top bar
        Row(
            Modifier.fillMaxWidth().align(Alignment.TopStart).padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onMenu != null) {
                IconButton(onClick = onMenu) { Icon(Icons.Filled.Menu, "Menu", tint = Color.White) }
            }
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                if (!title.isNullOrBlank()) {
                    Text(title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                }
                if (!platformLabel.isNullOrBlank()) {
                    Text(platformLabel, color = Color.White.copy(alpha = 0.7f), maxLines = 1, style = MaterialTheme.typography.labelSmall)
                }
            }
            IconButton(onClick = onEnterPip) { Icon(Icons.Filled.PictureInPictureAlt, "Picture in picture", tint = Color.White) }
            if (onToggleChat != null) {
                IconButton(onClick = { onToggleChat(); onInteract() }) {
                    Icon(
                        Icons.AutoMirrored.Filled.Chat,
                        if (chatVisible == true) "Hide chat" else "Show chat",
                        tint = if (chatVisible == true) MaterialTheme.colorScheme.primary else Color.White,
                    )
                }
            }
            IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, "Player settings", tint = Color.White) }
        }

        // Center transport
        Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            if (state.canSeek) {
                IconButton(onClick = { player.seekBack(); onInteract() }) {
                    Icon(Icons.Filled.Replay10, "Back 10 seconds", tint = Color.White, modifier = Modifier.size(34.dp))
                }
            }
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.35f),
                modifier = Modifier.size(64.dp).clip(CircleShape).clickable(role = Role.Button) {
                    onInteract()
                    when {
                        state.error != null -> onReload()
                        state.isEnded -> holder.resume()
                        player.playWhenReady -> player.pause()
                        else -> {
                            if (state.isLive && !state.atLiveEdge && state.liveOffsetMs > 60_000) holder.goLive() else holder.resume()
                        }
                    }
                },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    val (icon, label) = when {
                        state.isEnded -> Icons.Filled.Replay to "Replay"
                        state.playWhenReady -> Icons.Filled.Pause to "Pause"
                        else -> Icons.Filled.PlayArrow to "Play"
                    }
                    Icon(icon, label, tint = Color.White, modifier = Modifier.size(40.dp))
                }
            }
            if (state.canSeek) {
                // There's nothing ahead of the live edge to skip to
                val ahead = !state.isLive || !state.atLiveEdge
                IconButton(onClick = { player.seekForward(); onInteract() }, enabled = ahead) {
                    Icon(Icons.Filled.Forward10, "Forward 10 seconds", tint = Color.White.copy(alpha = if (ahead) 1f else 0.38f), modifier = Modifier.size(34.dp))
                }
            }
        }

        // Bottom bar
        Column(Modifier.fillMaxWidth().align(Alignment.BottomStart).padding(horizontal = 8.dp)) {
            if (state.canSeek && !state.isLive) {
                SeekBar(state = state, onSeek = { player.seekTo(it); onInteract() })
            } else if (state.isLive && state.canSeek && state.durationMs > 60_000) {
                // DVR window on live streams
                SeekBar(state = state, onSeek = { player.seekTo(it); onInteract() })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.isLive) {
                    LiveChip(atEdge = state.atLiveEdge, offsetMs = state.liveOffsetMs, onClick = { holder.goLive(); onInteract() })
                } else if (state.hasMedia) {
                    Text(
                        "${formatDuration(state.positionMs)} / ${formatDuration(state.durationMs)}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                if (state.speed != 1f) {
                    Text("  ${state.speed}×", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { player.volume = if (player.volume > 0f) 0f else 1f; onInteract() }) {
                    Icon(
                        if (state.volume == 0f) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        if (state.volume == 0f) "Unmute" else "Mute",
                        tint = Color.White,
                    )
                }
                IconButton(onClick = onZoom) {
                    Icon(Icons.Filled.AspectRatio, if (zoomed) "Fit" else "Zoom", tint = if (zoomed) MaterialTheme.colorScheme.primary else Color.White)
                }
                if (onLock != null) {
                    IconButton(onClick = onLock) {
                        Icon(Icons.Filled.Lock, "Lock controls", tint = Color.White)
                    }
                }
                if (onToggleFullscreen != null) {
                    IconButton(onClick = onToggleFullscreen) {
                        Icon(
                            if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                            if (isFullscreen) "Exit fullscreen" else "Enter fullscreen",
                            tint = Color.White,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveChip(atEdge: Boolean, offsetMs: Long, onClick: () -> Unit) {
    Row(
        Modifier
            // The chip stays compact; the space around it still counts as its touch target
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(6.dp))
            .clickable(role = Role.Button, onClickLabel = "Go to live", onClick = onClick)
            .background(if (atEdge) LiveRed else Color.White.copy(alpha = 0.18f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).background(if (atEdge) Color.White else LiveRed, CircleShape))
        Spacer(Modifier.width(5.dp))
        val label = if (atEdge || offsetMs == C.TIME_UNSET) "LIVE" else "GO LIVE  −${formatDuration(offsetMs)}"
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SeekBar(state: PlayerUiState, onSeek: (Long) -> Unit) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val duration = state.durationMs.coerceAtLeast(1)
    val progress = if (dragging) dragValue else (state.positionMs.toFloat() / duration).coerceIn(0f, 1f)
    Box {
        Slider(
            value = progress,
            onValueChange = { dragging = true; dragValue = it },
            onValueChangeFinished = {
                onSeek((dragValue * duration).toLong())
                dragging = false
            },
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = Color.White.copy(alpha = 0.3f),
            ),
            modifier = Modifier.fillMaxWidth().height(28.dp).semantics { contentDescription = "Seek" },
        )
        if (dragging) {
            // Floats above the thumb without taking space, so the bar stays under the finger
            Text(
                formatDuration((dragValue * duration).toLong()),
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = (-30).dp)
                    .wrapContentWidth(BiasAlignment.Horizontal(dragValue * 2 - 1))
                    .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerSettingsSheet(holder: PlayerHolder, state: PlayerUiState, onDismiss: () -> Unit) {
    val captions by holder.languages.captions.collectAsState()
    val audioTracks by holder.languages.audio.collectAsState()
    val qualities by holder.qualities.collectAsState()
    val selected by holder.selectedQuality.collectAsState()
    val audioOnly by holder.audioOnly.collectAsState()
    val audioBoost by holder.audioBoost.collectAsState()
    val bytesTransferred by holder.bytesTransferred.collectAsState()
    val active by holder.activeQuality.collectAsState()
    val sleepAt by holder.sleepTimerEndsAt.collectAsState()
    val sleepMinutes by holder.sleepTimerMinutes.collectAsState()
    // The video size changes whenever the rendition does
    val playing = remember(state.videoSize) { holder.playingQualityLabel() }
    var page by remember { mutableStateOf("main") }
    // On a list of choices, Back goes up to the settings rather than closing them
    ModalBottomSheet(onDismissRequest = onDismiss, properties = ModalBottomSheetProperties(shouldDismissOnBackPress = page == "main")) {
        BackHandler(enabled = page != "main") { page = "main" }
        if (page != "main") {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { page = "main" }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                Text(
                    when (page) {
                        "quality" -> "Quality"
                        "captions" -> "Captions"
                        "audio tracks" -> "Audio track"
                        "speed" -> "Playback speed"
                        else -> "Sleep timer"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() },
                )
            }
        }
        when (page) {
            "quality" -> LazyColumn {
                val auto = selected == null && active == Quality.AUTO
                // A Source or resolution default plays one rendition; tick that one
                val fixedDefault = selected == null && active != Quality.AUTO && active != Quality.AUDIO
                item {
                    SheetOption("Auto" + if (auto && playing != null) "  ·  $playing" else "", selected = auto) {
                        holder.selectQuality(null); onDismiss()
                    }
                }
                items(qualities) { q ->
                    SheetOption(
                        q.label + if (q.bitrate > 0) "  ·  ${"%.1f".format(q.bitrate / 1_000_000f)} Mbps" else "",
                        selected = selected?.label == q.label || (fixedDefault && q.label == playing),
                    ) { holder.selectQuality(q); onDismiss() }
                }
            }
            "captions", "audio tracks" -> LazyColumn {
                val text = page == "captions"
                val tracks = if (text) captions else audioTracks
                val type = if (text) C.TRACK_TYPE_TEXT else C.TRACK_TYPE_AUDIO
                if (text) item { SheetOption("Off", selected = tracks.none { it.selected }) { holder.languages.select(type, null); onDismiss() } }
                items(tracks) { track ->
                    SheetOption(track.label, selected = track.selected) { holder.languages.select(type, track); onDismiss() }
                }
            }
            "speed" -> LazyColumn {
                items(listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 3f)) { s ->
                    SheetOption(if (s == 1f) "Normal" else "${s}×", selected = state.speed == s) { holder.player.setPlaybackSpeed(s); onDismiss() }
                }
            }
            "sleep" -> LazyColumn {
                items(listOf(0, 15, 30, 45, 60, 90, 120)) { m ->
                    SheetOption(if (m == 0) "Off" else "$m minutes", selected = m == sleepMinutes) {
                        holder.setSleepTimer(m); onDismiss()
                    }
                }
            }
            else -> Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                if (captions.isNotEmpty()) {
                    SheetRow(Icons.Filled.ClosedCaption, "Captions", captions.firstOrNull { it.selected }?.label ?: "Off") { page = "captions" }
                }
                if (audioTracks.size > 1) {
                    SheetRow(Icons.Filled.Headphones, "Audio track", audioTracks.firstOrNull { it.selected }?.label ?: "Auto") { page = "audio tracks" }
                }
                val quality = selected?.label ?: when (active) {
                    Quality.AUTO -> "Auto" + (playing?.let { " · $it" } ?: "")
                    Quality.AUDIO -> Quality.label(active)
                    else -> "${playing ?: Quality.label(active)} (default)"
                }
                SheetRow(Icons.Filled.HighQuality, "Quality", quality) { page = "quality" }
                if (!state.isLive || state.canSeek || state.speed != 1f) {
                    SheetRow(Icons.Filled.Speed, "Playback speed", if (state.speed == 1f) "Normal" else "${state.speed}×") { page = "speed" }
                }
                ListItem(
                    leadingContent = { Icon(Icons.Filled.Headphones, null) },
                    headlineContent = { Text("Audio only") },
                    supportingContent = { Text("Hides the video and drops to the smallest stream to save data") },
                    trailingContent = { Switch(checked = audioOnly, onCheckedChange = { holder.setAudioOnly(it) }) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                ListItem(
                    leadingContent = { Icon(Icons.Filled.GraphicEq, null) },
                    headlineContent = { Text("Volume boost") },
                    supportingContent = { Text("Boosts quiet streams and embeds (+6 dB)") },
                    trailingContent = { Switch(checked = audioBoost, onCheckedChange = { holder.setAudioBoost(it) }) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                SheetRow(
                    Icons.Filled.Timer,
                    "Sleep timer",
                    sleepAt?.let { "Stops in ${((it - System.currentTimeMillis()) / 60_000).coerceAtLeast(0) + 1} min" } ?: "Off",
                ) { page = "sleep" }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                val v = state.videoSize
                Text(
                    buildString {
                        if (v.width > 0) append("${v.width}×${v.height}")
                        val fmt = holder.player.videoFormat
                        if (fmt != null) {
                            if (fmt.frameRate > 0) append(" @ ${fmt.frameRate.toInt()}fps")
                            fmt.codecs?.let { append("  ·  $it") }
                            if (fmt.bitrate > 0) append("  ·  ${"%.1f".format(fmt.bitrate / 1_000_000f)} Mbps")
                        }
                        if (state.isLive && state.liveOffsetMs != C.TIME_UNSET) append("  ·  ${"%.1f".format(state.liveOffsetMs / 1000f)}s behind live")
                        if (bytesTransferred > 0) {
                            val mb = bytesTransferred / (1024f * 1024f)
                            if (isNotEmpty()) append("  ·  ")
                            append(if (mb >= 1024f) "${"%.2f".format(mb / 1024f)} GB" else "${"%.1f".format(mb)} MB")
                            append(" used")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        if (page != "main") Spacer(Modifier.height(16.dp))
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun CaptionOverlay(player: Player, modifier: Modifier) {
    val context = LocalContext.current
    val view = remember(context) { SubtitleView(context).apply { setUserDefaultStyle(); setUserDefaultTextSize() } }
    DisposableEffect(player, view) {
        val listener = object : Player.Listener {
            override fun onCues(cueGroup: CueGroup) { view.setCues(cueGroup.cues) }
        }
        view.setCues(player.currentCues.cues)
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    AndroidView(factory = { view }, modifier = modifier)
}

@Composable
private fun SheetRow(icon: ImageVector, title: String, value: String, onClick: () -> Unit) {
    ListItem(
        leadingContent = { Icon(icon, null) },
        headlineContent = { Text(title) },
        trailingContent = { Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun SheetOption(label: String, selected: Boolean, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        leadingContent = {
            Box(Modifier.size(24.dp)) { if (selected) Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary) }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

private fun adjustBrightness(context: Context, delta: Float): Float {
    val activity = context as? Activity ?: return 0f
    val window = activity.window
    val attrs = window.attributes
    // The first swipe starts from what the screen is showing now, not from a made-up middle
    val current = if (attrs.screenBrightness < 0f) systemBrightness(context) else attrs.screenBrightness
    val next = (current + delta).coerceIn(0.01f, 1f)
    attrs.screenBrightness = next
    window.attributes = attrs
    return next
}

/** The system's brightness setting as a window brightness, or the middle when it can't be read. */
private fun systemBrightness(context: Context): Float =
    runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f }
        .getOrDefault(0.5f).coerceIn(0.01f, 1f)

/** What went wrong, for someone who doesn't know the player's error codes. */
private fun errorDetail(err: PlaybackException): String = when (err.errorCode) {
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Couldn't reach the stream. Check your connection."
    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
    PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE -> "The stream isn't available at the moment."
    PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> "Playback fell too far behind the live stream."
    in 2000..2999 -> "The stream couldn't be loaded."
    in 3000..3999 -> "The stream sent something the player couldn't read."
    in 4000..4999 -> "This phone couldn't decode the video."
    in 5000..5999 -> "The audio couldn't be played."
    in 6000..6999 -> "This video is protected and can't be played here."
    else -> "Something went wrong while playing."
}

private fun resetBrightness(context: Context) {
    val window = (context as? Activity)?.window ?: return
    val attrs = window.attributes
    if (attrs.screenBrightness == WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) return
    attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    window.attributes = attrs
}

private fun adjustVolume(context: Context, delta: Float): Float? {
    val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    val steps = (delta * max * 1.5f).toInt()
    if (steps == 0) return null
    val next = (audio.getStreamVolume(AudioManager.STREAM_MUSIC) + steps).coerceIn(0, max)
    audio.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
    return next.toFloat() / max
}
