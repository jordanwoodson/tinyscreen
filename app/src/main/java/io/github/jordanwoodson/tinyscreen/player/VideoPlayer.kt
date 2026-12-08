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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.Forward5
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
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Replay30
import androidx.compose.material.icons.filled.Replay5
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.SubtitleView
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import io.github.jordanwoodson.tinyscreen.settings.CustomPlayerPreset
import io.github.jordanwoodson.tinyscreen.settings.GestureScope
import io.github.jordanwoodson.tinyscreen.settings.PlayerButton
import io.github.jordanwoodson.tinyscreen.settings.PlayerControlsConfig
import io.github.jordanwoodson.tinyscreen.settings.PlayerPreset
import io.github.jordanwoodson.tinyscreen.settings.Quality
import io.github.jordanwoodson.tinyscreen.settings.VideoResizeMode
import io.github.jordanwoodson.tinyscreen.settings.matchPlayerPreset
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.produceState
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.input.pointer.positionChanged

private val Scrim = Color.Black.copy(alpha = 0.58f)
private val LiveRed = Color(0xFFE53935)
private val SpeedChoices = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f)

private data class SeekFeedback(val left: Boolean, val text: String)
private data class ScrubPreview(val targetMs: Long, val deltaMs: Long)

private enum class DragMode { Undecided, VerticalLeft, VerticalRight, Horizontal }

/** How long the "Unlock controls" pill stays after the last tap on the locked player. */
private const val UNLOCK_HINT_MS = 4_000L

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
    onEnterPip: () -> Unit,
    modifier: Modifier = Modifier,
    controlsConfig: PlayerControlsConfig = PlayerPreset.Xtra.config,
    customPresets: List<CustomPlayerPreset> = emptyList(),
    lowLatency: Boolean = true,
    onUpdateControls: ((PlayerControlsConfig) -> PlayerControlsConfig) -> Unit = {},
    onApplyPreset: (PlayerPreset) -> Unit = {},
    onApplyCustomPreset: (CustomPlayerPreset) -> Unit = {},
    onSaveCustomPreset: (String) -> Unit = {},
    onToggleLowLatency: (Boolean) -> Unit = {},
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
    var seekingBar by remember { mutableStateOf(false) }
    var locked by remember { mutableStateOf(false) }
    var showUnlockHint by remember { mutableStateOf(false) }
    // Bumped by every tap on the locked player, so the unlock pill stays up while you go for it
    var unlockHintTick by remember { mutableIntStateOf(0) }
    var holdingSpeed by remember { mutableFloatStateOf(0f) }
    var speedBeforeHold by remember { mutableFloatStateOf(1f) }
    val state = rememberPlayerUiState(holder.player, progress = controlsVisible || controlsConfig.showStatsOverlay)
    val scope = rememberCoroutineScope()
    var settingsPage by remember { mutableStateOf<String?>(null) }
    var seekFeedback by remember { mutableStateOf<SeekFeedback?>(null) }
    var statusPill by remember { mutableStateOf<String?>(null) }
    var gestureLevel by remember { mutableStateOf<Pair<ImageVector, Float>?>(null) }
    var scrubPreview by remember { mutableStateOf<ScrubPreview?>(null) }
    var interactionTick by remember { mutableIntStateOf(0) }

    val currentConfig by rememberUpdatedState(controlsConfig)
    val currentFullscreen by rememberUpdatedState(isFullscreen)
    val currentInPip by rememberUpdatedState(inPip)
    val currentLocked by rememberUpdatedState(locked)

    LaunchedEffect(inPip) { if (inPip) locked = false }
    LaunchedEffect(showUnlockHint, unlockHintTick) {
        if (showUnlockHint) {
            delay(UNLOCK_HINT_MS)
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

    fun flashStatus(label: String) {
        statusPill = label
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
    LaunchedEffect(
        controlsVisible,
        controlsFocused,
        seekingBar,
        interactionTick,
        state.isPlaying,
        settingsPage,
        touchExploration,
        controlsConfig.controlsTimeoutMs,
    ) {
        if (touchExploration) {
            controlsVisible = true
            return@LaunchedEffect
        }
        val timeout = controlsConfig.controlsTimeoutMs
        if (timeout > 0L && controlsVisible && !controlsFocused && !seekingBar && state.isPlaying && settingsPage == null) {
            delay(timeout)
            controlsVisible = false
        }
    }
    LaunchedEffect(seekFeedback) {
        if (seekFeedback != null) {
            delay(750)
            seekFeedback = null
        }
    }
    LaunchedEffect(statusPill) {
        if (statusPill != null) {
            delay(1_200)
            statusPill = null
        }
    }
    LaunchedEffect(gestureLevel) {
        if (gestureLevel != null) {
            delay(900)
            gestureLevel = null
        }
    }

    // Hand window brightness back to the system when leaving fullscreen or disposing the player
    DisposableEffect(isFullscreen, controlsConfig.swipeBrightnessVolume) {
        onDispose { resetBrightness(context) }
    }

    val captions by holder.languages.captions.collectAsState()
    val audioOnly by holder.audioOnly.collectAsState()
    val selectedQuality by holder.selectedQuality.collectAsState()
    val activeQuality by holder.activeQuality.collectAsState()
    val sleepEndsAt by holder.sleepTimerEndsAt.collectAsState()
    val playingQuality = remember(state.videoSize) { holder.playingQualityLabel() }

    val qualityChipLabel = remember(audioOnly, selectedQuality, activeQuality, playingQuality) {
        when {
            audioOnly -> "Audio"
            selectedQuality != null -> selectedQuality!!.label.substringBefore(" ·")
            playingQuality != null -> playingQuality
            activeQuality == Quality.AUTO -> "Auto"
            else -> Quality.label(activeQuality)
        }
    }

    val contentScale = when (if (inPip) VideoResizeMode.Fit else controlsConfig.resizeMode) {
        VideoResizeMode.Fit -> ContentScale.Fit
        VideoResizeMode.Fill -> ContentScale.Crop
        VideoResizeMode.Stretch -> ContentScale.FillBounds
        VideoResizeMode.FitWidth -> ContentScale.FillWidth
    }

    Box(
        modifier
            .background(Color.Black)
            .then(
                if (!inPip && !controlsVisible) {
                    Modifier.semantics {
                        contentDescription = "Show player controls"
                        role = Role.Button
                        onClick(label = "Show player controls") { poke(); true }
                    }
                } else {
                    Modifier
                },
            )
            .pointerInput(Unit) {
                // Single tap acts immediately; a second tap in the same third rewinds/forwards or
                // toggles play/pause. Holding boosts speed to the configured holdSpeed.
                detectTapGestures(
                    onPress = {
                        val cfg = currentConfig
                        if (!currentLocked && !currentInPip && cfg.holdSpeed > 0f && state.canSeek && state.isPlaying) {
                            val job = scope.launch {
                                delay(380)
                                speedBeforeHold = holder.player.playbackParameters.speed
                                holder.player.setPlaybackSpeed(cfg.holdSpeed)
                                holdingSpeed = cfg.holdSpeed
                            }
                            try {
                                tryAwaitRelease()
                            } finally {
                                job.cancel()
                                if (holdingSpeed > 0f) {
                                    holdingSpeed = 0f
                                    holder.player.setPlaybackSpeed(speedBeforeHold)
                                }
                            }
                        }
                    },
                    onTap = { offset ->
                        if (currentLocked) {
                            showUnlockHint = true
                            unlockHintTick++
                            return@detectTapGestures
                        }
                        val cfg = currentConfig
                        val now = SystemClock.uptimeMillis()
                        val zone = (offset.x / (size.width / 3f)).toInt().coerceIn(0, 2)
                        val zoneActionable = zone == 1 || (cfg.doubleTapSeek && state.canSeek)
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
                        val stepSec = cfg.seekStepSeconds
                        when (zone) {
                            0 -> {
                                holder.seekBy(-stepSec * 1_000L)
                                taps.seeked += stepSec
                                seekFeedback = SeekFeedback(left = true, text = "−${taps.seeked}s")
                            }
                            2 -> {
                                holder.seekBy(stepSec * 1_000L)
                                taps.seeked += stepSec
                                seekFeedback = SeekFeedback(left = false, text = "+${taps.seeked}s")
                            }
                            else -> {
                                if (state.playWhenReady) holder.player.pause() else holder.resume()
                                taps.zone = -1
                            }
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                // Zoom is measured from where the pinch started, so a slow pinch switches as well as a quick one
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    val pinch = PinchResize()
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.count { it.pressed } < 2) continue
                        if (currentLocked || currentInPip || !currentConfig.pinchResize) continue
                        // Two fingers on the video are a pinch, never a tap
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                        val target = pinch.onZoom(event.calculateZoom(), currentConfig.resizeMode) ?: continue
                        onUpdateControls { it.copy(resizeMode = target) }
                        flashStatus(target.label)
                    } while (event.changes.any { it.pressed })
                }
            }
            .pointerInput(Unit) {
                // Unified single-finger drag gesture: locks onto vertical (brightness/volume) or
                // horizontal (scrub seek) once past touch slop so the two never compete.
                val edgeGuardPx = 24.dp.toPx()
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (currentInPip || currentLocked) return@awaitEachGesture
                    val cfg = currentConfig
                    val verticalAllowed = when (cfg.swipeBrightnessVolume) {
                        GestureScope.Off -> false
                        GestureScope.FullscreenOnly -> currentFullscreen
                        GestureScope.Always -> true
                    }
                    val horizontalAllowed = cfg.swipeSeek && state.canSeek
                    if (!verticalAllowed && !horizontalAllowed) return@awaitEachGesture
                    if (down.position.y < edgeGuardPx || down.position.y > size.height - edgeGuardPx) return@awaitEachGesture

                    var mode = DragMode.Undecided
                    var totalDx = 0f
                    var totalDy = 0f
                    var verticalAccum = 0f
                    var scrubStartPos = 0L
                    var scrubDuration = 0L
                    var scrubTarget = 0L
                    var pointerId = down.id

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (event.changes.count { it.pressed } > 1) {
                            scrubPreview = null
                            return@awaitEachGesture
                        }
                        if (!change.pressed) {
                            if (mode == DragMode.Horizontal) {
                                holder.player.seekTo(scrubTarget)
                                scrubPreview = null
                                interactionTick++
                            }
                            break
                        }
                        val delta = change.positionChange()
                        if (delta == Offset.Zero) continue

                        if (mode == DragMode.Undecided) {
                            totalDx += delta.x
                            totalDy += delta.y
                            if (abs(totalDx) < slop && abs(totalDy) < slop) continue
                            mode = if (abs(totalDx) > abs(totalDy)) {
                                if (!horizontalAllowed) return@awaitEachGesture
                                scrubStartPos = holder.player.currentPosition.coerceAtLeast(0L)
                                scrubDuration = holder.player.duration.takeIf { it > 0 && it != C.TIME_UNSET } ?: return@awaitEachGesture
                                scrubTarget = scrubStartPos
                                totalDx = 0f
                                DragMode.Horizontal
                            } else {
                                if (!verticalAllowed) return@awaitEachGesture
                                if (down.position.x < size.width / 2f) DragMode.VerticalLeft else DragMode.VerticalRight
                            }
                        }

                        change.consume()
                        when (mode) {
                            DragMode.VerticalLeft -> {
                                verticalAccum -= delta.y / size.height.coerceAtLeast(1)
                                val level = adjustBrightness(context, verticalAccum)
                                verticalAccum = 0f
                                gestureLevel = Icons.Filled.Brightness6 to level
                            }
                            DragMode.VerticalRight -> {
                                verticalAccum -= delta.y / size.height.coerceAtLeast(1)
                                val level = adjustVolume(context, verticalAccum)
                                if (level != null) {
                                    verticalAccum = 0f
                                    gestureLevel = Icons.AutoMirrored.Filled.VolumeUp to level
                                }
                            }
                            DragMode.Horizontal -> {
                                totalDx += delta.x
                                // Full player width scrubs up to 3 minutes (or full clip if shorter)
                                val spanMs = scrubDuration.coerceIn(30_000L, 180_000L)
                                val deltaMs = ((totalDx / size.width.coerceAtLeast(1)) * spanMs).roundToLong()
                                scrubTarget = (scrubStartPos + deltaMs).coerceIn(0L, scrubDuration)
                                scrubPreview = ScrubPreview(targetMs = scrubTarget, deltaMs = scrubTarget - scrubStartPos)
                            }
                            DragMode.Undecided -> Unit
                        }
                    }
                    scrubPreview = null
                }
            },
    ) {
        val surfaceKey by holder.surfaceKey.collectAsState()
        androidx.compose.runtime.key(surfaceKey) {
            ContentFrame(
                player = holder.player,
                modifier = Modifier.fillMaxSize(),
                surfaceType = SURFACE_TYPE_SURFACE_VIEW,
                contentScale = contentScale,
            )
        }

        if (audioOnly) {
            Box(Modifier.fillMaxSize().background(Color.Black))
            AudioOnlyPlacard(
                controlsShown = !inPip && !locked && (controlsVisible || !state.hasMedia),
                inPip = inPip,
                modifier = Modifier.fillMaxSize(),
            )
        }

        CaptionOverlay(holder.player, Modifier.fillMaxSize().padding(bottom = if (controlsVisible && !inPip) 60.dp else 0.dp))

        if (controlsConfig.showStatsOverlay && !inPip) {
            StatsHudOverlay(
                holder = holder,
                state = state,
                audioOnly = audioOnly,
                lowLatency = lowLatency,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 8.dp, top = if (controlsVisible && !locked) 48.dp else 8.dp),
            )
        }

        val recovery by holder.recovery.collectAsState()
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

        seekFeedback?.let { fb ->
            Surface(
                color = Scrim,
                shape = CircleShape,
                modifier = Modifier
                    .align(if (fb.left) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 36.dp),
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (fb.left) {
                        Icon(Icons.Filled.FastRewind, null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(fb.text, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    if (!fb.left) {
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Filled.FastForward, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        scrubPreview?.let { preview ->
            val sign = if (preview.deltaMs >= 0) "+" else "−"
            val deltaLabel = "$sign${formatDuration(abs(preview.deltaMs))}"
            Surface(
                color = Color.Black.copy(alpha = 0.82f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        formatDuration(preview.targetMs),
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        deltaLabel,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }

        gestureLevel?.let { (icon, level) ->
            Surface(
                color = Color.Black.copy(alpha = 0.78f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    LinearProgressIndicator(
                        progress = { level.coerceIn(0f, 1f) },
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier.width(88.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("${(level * 100).toInt()}%", color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        statusPill?.let { text ->
            Surface(
                color = Color.Black.copy(alpha = 0.78f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp),
            ) {
                Text(
                    text,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                )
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

        if (holdingSpeed > 0f) {
            Surface(
                color = Color.Black.copy(alpha = 0.8f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp),
            ) {
                Text(
                    "${PlayerControlsConfig.formatHoldSpeed(holdingSpeed)} speed",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                )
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
                val sleepRemainingMin = sleepEndsAt?.let {
                    (((it - System.currentTimeMillis()) / 60_000L).coerceAtLeast(0L) + 1L).toInt()
                }
                Controls(
                    state = state,
                    holder = holder,
                    config = controlsConfig,
                    title = title,
                    platformLabel = platformLabel,
                    qualityLabel = qualityChipLabel,
                    audioOnly = audioOnly,
                    lowLatency = lowLatency,
                    captionsAvailable = captions.isNotEmpty(),
                    captionsActive = captions.any { it.selected },
                    sleepRemainingMin = sleepRemainingMin,
                    isFullscreen = isFullscreen,
                    chatVisible = chatVisible,
                    onToggleChat = onToggleChat,
                    onMenu = onMenu,
                    onToggleFullscreen = onToggleFullscreen?.let { toggle -> { poke(); toggle() } },
                    onLock = { locked = true; controlsVisible = false; showUnlockHint = true },
                    onEnterPip = onEnterPip,
                    onOpenSettingsPage = { page -> settingsPage = page },
                    onCycleResize = {
                        val next = controlsConfig.resizeMode.next()
                        onUpdateControls { it.copy(resizeMode = next) }
                        flashStatus(next.label)
                        poke()
                    },
                    onToggleAudioOnly = {
                        val next = !audioOnly
                        holder.setAudioOnly(next)
                        flashStatus(if (next) "Audio only" else "Video restored")
                        poke()
                    },
                    onToggleStats = {
                        val next = !controlsConfig.showStatsOverlay
                        onUpdateControls { it.copy(showStatsOverlay = next) }
                        poke()
                    },
                    onToggleLowLatency = {
                        val next = !lowLatency
                        onToggleLowLatency(next)
                        flashStatus(if (next) "Low latency on" else "Low latency off")
                        poke()
                    },
                    onCycleBoost = {
                        val choices = PlayerControlsConfig.audioBoostChoices
                        val idx = choices.indexOf(controlsConfig.audioBoostDb)
                        val next = choices[(idx + 1) % choices.size]
                        onUpdateControls { it.copy(audioBoostDb = next) }
                        flashStatus("Volume boost: ${PlayerControlsConfig.formatBoost(next)}")
                        poke()
                    },
                    onSeekingChanged = { seekingBar = it },
                    onInteract = ::poke,
                    onReload = {
                        onReload()
                        flashStatus("Reloading stream")
                        poke()
                    },
                )
            }
        }
    }

    settingsPage?.let { initial ->
        PlayerSettingsSheet(
            holder = holder,
            state = state,
            config = controlsConfig,
            customPresets = customPresets,
            lowLatency = lowLatency,
            initialPage = initial,
            onUpdateControls = onUpdateControls,
            onApplyPreset = onApplyPreset,
            onApplyCustomPreset = onApplyCustomPreset,
            onSaveCustomPreset = onSaveCustomPreset,
            onToggleLowLatency = onToggleLowLatency,
            onDismiss = { settingsPage = null },
        )
    }
}

/**
 * What stands in for the picture in audio-only mode. With the controls hidden it is a large headphones
 * placard in the middle; with them shown the play button takes the middle, so it shrinks to one line
 * above the transport row, or steps aside when the player is too short for both.
 */
@Composable
private fun AudioOnlyPlacard(controlsShown: Boolean, inPip: Boolean, modifier: Modifier = Modifier) {
    val tint = Color.White.copy(alpha = 0.75f)
    BoxWithConstraints(modifier) {
        // Top bar (48dp targets + 4dp), a 4dp gap, the 20dp line, 8dp, then half the 64dp play button
        val fitsAboveTransport = maxHeight >= (52.dp + 4.dp + 20.dp + 8.dp + 32.dp) * 2
        AnimatedVisibility(
            visible = !controlsShown,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.Headphones, null, tint = tint, modifier = Modifier.size(48.dp))
                if (!inPip) {
                    Spacer(Modifier.height(4.dp))
                    Text("Audio only", color = tint, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        AnimatedVisibility(
            visible = controlsShown && fitsAboveTransport,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center).offset(y = -(32.dp + 8.dp + 10.dp)),
        ) {
            Row(Modifier.height(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Headphones, null, tint = tint, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Audio only", color = tint, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/**
 * Turns one pinch into at most one resize per threshold crossing: spreading the fingers past
 * [zoomIn] of where the pinch started fills the frame, closing them past [zoomOut] fits it.
 */
internal class PinchResize(private val zoomIn: Float = 1.12f, private val zoomOut: Float = 0.88f) {
    private var scale = 1f

    /** Adds one pointer event's [zoom] factor; returns the mode to switch to, if any. */
    fun onZoom(zoom: Float, current: VideoResizeMode): VideoResizeMode? {
        if (!zoom.isFinite() || zoom <= 0f) return null
        scale *= zoom
        val target = when {
            scale >= zoomIn -> VideoResizeMode.Fill
            scale <= zoomOut -> VideoResizeMode.Fit
            else -> return null
        }
        // Start over from here, so reversing within the same pinch can switch back
        scale = 1f
        return target.takeIf { it != current }
    }
}

/** The last tap on the video, to tell a double tap from two separate ones. */
private class TapTracker {
    var at = 0L
    var zone = -1
    var visibleBefore = true
    var seeked = 0
}

@OptIn(UnstableApi::class)
@Composable
private fun StatsHudOverlay(
    holder: PlayerHolder,
    state: PlayerUiState,
    audioOnly: Boolean,
    lowLatency: Boolean,
    modifier: Modifier = Modifier,
) {
    // Read on a ticker while the HUD is shown: the byte count changes on every network read
    val droppedFrames = rememberSampled(holder.droppedFrames, initial = 0)
    val bytesTransferred = rememberSampled(holder.bytesTransferred, initial = 0L)
    val v = state.videoSize
    val fmt = holder.player.videoFormat
    val line1 = buildString {
        if (audioOnly) {
            append("Audio only")
        } else if (v.width > 0) {
            append("${v.width}×${v.height}")
            if (fmt != null && fmt.frameRate > 0) append(" @ ${fmt.frameRate.toInt()}fps")
            val codec = friendlyCodecName(fmt?.sampleMimeType, fmt?.codecs)
            if (codec != null) append(" · $codec")
        } else {
            append("Connecting…")
        }
    }
    val line2 = buildString {
        if (fmt != null && fmt.bitrate > 0) {
            append(formatBitrate(fmt.bitrate))
            append(" · ")
        }
        append("Buf ${"%.1f".format(state.bufferedAheadMs / 1000f)}s")
        append(" · Drop $droppedFrames")
    }
    val line3 = buildString {
        if (state.isLive && state.liveOffsetMs != C.TIME_UNSET) {
            append("Latency ${"%.1f".format(state.liveOffsetMs / 1000f)}s")
            if (lowLatency) append(" (LL)")
        }
        if (bytesTransferred > 0) {
            val mb = bytesTransferred / (1024f * 1024f)
            if (isNotEmpty()) append(" · ")
            append(if (mb >= 1024f) "${"%.2f".format(mb / 1024f)} GB" else "${"%.1f".format(mb)} MB")
        }
    }
    Surface(
        color = Color.Black.copy(alpha = 0.72f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        modifier = modifier,
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
            Text(line1, color = Color.White, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, lineHeight = 14.sp)
            Text(line2, color = Color.White.copy(alpha = 0.85f), fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, lineHeight = 14.sp)
            if (line3.isNotEmpty()) {
                Text(line3, color = Color.White.copy(alpha = 0.85f), fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, lineHeight = 14.sp)
            }
        }
    }
}

/** [flow]'s value, read once per [periodMs] while composed, for counters that change far more often than they're worth redrawing. */
@Composable
private fun <T> rememberSampled(flow: StateFlow<T>, initial: T, periodMs: Long = 1_000L): T {
    val sampled by produceState(initial, flow, periodMs) {
        while (true) {
            value = flow.value
            delay(periodMs)
        }
    }
    return sampled
}

private fun formatBitrate(bps: Int): String =
    if (bps >= 1_000_000) "${"%.1f".format(bps / 1_000_000f)} Mbps" else "${(bps / 1_000).coerceAtLeast(1)} kbps"

@OptIn(UnstableApi::class)
private fun friendlyCodecName(mime: String?, codecs: String?): String? = when (mime) {
    MimeTypes.VIDEO_H264 -> "H.264"
    MimeTypes.VIDEO_H265 -> "HEVC"
    MimeTypes.VIDEO_VP9 -> "VP9"
    MimeTypes.VIDEO_AV1 -> "AV1"
    else -> codecs?.substringBefore('.')?.uppercase()
}

@Composable
private fun Controls(
    state: PlayerUiState,
    holder: PlayerHolder,
    config: PlayerControlsConfig,
    title: String?,
    platformLabel: String?,
    qualityLabel: String,
    audioOnly: Boolean,
    lowLatency: Boolean,
    captionsAvailable: Boolean,
    captionsActive: Boolean,
    sleepRemainingMin: Int?,
    isFullscreen: Boolean,
    chatVisible: Boolean?,
    onToggleChat: (() -> Unit)?,
    onMenu: (() -> Unit)?,
    onToggleFullscreen: (() -> Unit)?,
    onLock: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenSettingsPage: (String) -> Unit,
    onCycleResize: () -> Unit,
    onToggleAudioOnly: () -> Unit,
    onToggleStats: () -> Unit,
    onToggleLowLatency: () -> Unit,
    onCycleBoost: () -> Unit,
    onSeekingChanged: (Boolean) -> Unit,
    onInteract: () -> Unit,
    onReload: () -> Unit,
) {
    val player = holder.player
    val buttons = config.buttons
    val accent = MaterialTheme.colorScheme.primary
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                0f to Color.Black.copy(alpha = 0.62f),
                0.32f to Color.Transparent,
                0.64f to Color.Transparent,
                1f to Color.Black.copy(alpha = 0.72f),
            ),
        ),
    ) {
        // Top bar
        Row(
            Modifier.fillMaxWidth().align(Alignment.TopStart).padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onMenu != null) {
                HudIconButton(Icons.Filled.Menu, "Menu", onClick = onMenu)
            }
            if (!title.isNullOrBlank() || !platformLabel.isNullOrBlank()) {
                Column(Modifier.weight(1f).padding(start = 8.dp, end = 4.dp)) {
                    if (!title.isNullOrBlank()) {
                        Text(title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                    }
                    if (!platformLabel.isNullOrBlank()) {
                        Text(platformLabel, color = Color.White.copy(alpha = 0.72f), maxLines = 1, style = MaterialTheme.typography.labelSmall)
                    }
                }
            } else {
                if (PlayerButton.Quality in buttons) {
                    HudPill(
                        label = qualityLabel,
                        active = audioOnly,
                        contentDesc = "Quality: $qualityLabel",
                        modifier = Modifier.padding(start = 6.dp),
                    ) { onOpenSettingsPage("quality") }
                }
                Spacer(Modifier.weight(1f))
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (PlayerButton.Quality in buttons && (!title.isNullOrBlank() || !platformLabel.isNullOrBlank())) {
                    HudPill(
                        label = qualityLabel,
                        active = audioOnly,
                        contentDesc = "Quality: $qualityLabel",
                        modifier = Modifier.padding(end = 2.dp),
                    ) { onOpenSettingsPage("quality") }
                }
                if (PlayerButton.Reload in buttons) {
                    HudIconButton(Icons.Filled.Refresh, "Reload stream", onClick = onReload)
                }
                if (PlayerButton.LowLatency in buttons && state.isLive) {
                    HudIconButton(
                        icon = Icons.Filled.Bolt,
                        description = if (lowLatency) "Low latency on" else "Low latency off",
                        tint = if (lowLatency) accent else Color.White,
                        onClick = onToggleLowLatency,
                    )
                }
                if (PlayerButton.AudioOnly in buttons) {
                    HudIconButton(
                        icon = Icons.Filled.Headphones,
                        description = if (audioOnly) "Disable audio only" else "Audio only",
                        tint = if (audioOnly) accent else Color.White,
                        onClick = onToggleAudioOnly,
                    )
                }
                if (PlayerButton.Stats in buttons) {
                    HudIconButton(
                        icon = Icons.Filled.QueryStats,
                        description = if (config.showStatsOverlay) "Hide stats overlay" else "Show stats overlay",
                        tint = if (config.showStatsOverlay) accent else Color.White,
                        onClick = onToggleStats,
                    )
                }
                // A running timer always shows its countdown, whether or not the preset has the Sleep button
                if (sleepRemainingMin != null) {
                    HudPill(
                        label = "${sleepRemainingMin}m",
                        active = true,
                        contentDesc = "Sleep timer: $sleepRemainingMin minutes remaining",
                        icon = Icons.Filled.Bedtime,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    ) { onOpenSettingsPage("sleep") }
                } else if (PlayerButton.SleepTimer in buttons) {
                    HudIconButton(Icons.Filled.Bedtime, "Sleep timer") { onOpenSettingsPage("sleep") }
                }
                if (PlayerButton.Pip in buttons) {
                    HudIconButton(Icons.Filled.PictureInPictureAlt, "Picture in picture", onClick = onEnterPip)
                }
                if (onToggleChat != null) {
                    HudIconButton(
                        icon = Icons.AutoMirrored.Filled.Chat,
                        description = if (chatVisible == true) "Hide chat" else "Show chat",
                        tint = if (chatVisible == true) accent else Color.White,
                        onClick = { onToggleChat(); onInteract() },
                    )
                }
                HudIconButton(Icons.Filled.Settings, "Player settings") { onOpenSettingsPage("main") }
            }
        }

        // Center transport
        val stepSec = config.seekStepSeconds
        Row(
            Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            if (state.canSeek) {
                SeekStepButton(forward = false, seconds = stepSec, enabled = true) {
                    holder.seekBy(-stepSec * 1_000L)
                    onInteract()
                }
            }
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.42f),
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
                val ahead = !state.isLive || !state.atLiveEdge
                SeekStepButton(forward = true, seconds = stepSec, enabled = ahead) {
                    holder.seekBy(stepSec * 1_000L)
                    onInteract()
                }
            }
        }

        // Bottom bar
        Column(Modifier.fillMaxWidth().align(Alignment.BottomStart).padding(horizontal = 8.dp, vertical = 2.dp)) {
            if (state.canSeek && !state.isLive) {
                SeekBar(
                    state = state,
                    onSeek = { player.seekTo(it); onInteract() },
                    onDraggingChanged = { dragging -> onSeekingChanged(dragging); if (dragging) onInteract() },
                )
            } else if (state.isLive && state.canSeek && state.durationMs > 60_000) {
                SeekBar(
                    state = state,
                    onSeek = { player.seekTo(it); onInteract() },
                    onDraggingChanged = { dragging -> onSeekingChanged(dragging); if (dragging) onInteract() },
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.isLive) {
                    LiveChip(atEdge = state.atLiveEdge, offsetMs = state.liveOffsetMs, onClick = { holder.goLive(); onInteract() })
                } else if (state.hasMedia) {
                    Text(
                        "${formatDuration(state.positionMs)} / ${formatDuration(state.durationMs)}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
                val showSpeedChip = (PlayerButton.Speed in buttons && (!state.isLive || state.canSeek)) || state.speed != 1f
                if (showSpeedChip) {
                    val speedText = if (state.speed % 1f == 0f) "${state.speed.toInt()}×" else "${state.speed}×"
                    HudPill(
                        label = speedText,
                        active = state.speed != 1f,
                        contentDesc = "Playback speed: $speedText",
                        modifier = Modifier.padding(start = 6.dp),
                    ) { onOpenSettingsPage("speed") }
                }
                Spacer(Modifier.weight(1f))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (PlayerButton.Captions in buttons && captionsAvailable) {
                        HudIconButton(
                            icon = Icons.Filled.ClosedCaption,
                            description = if (captionsActive) "Captions on" else "Captions off",
                            tint = if (captionsActive) accent else Color.White,
                        ) { onOpenSettingsPage("captions") }
                    }
                    if (PlayerButton.VolumeBoost in buttons) {
                        HudIconButton(
                            icon = Icons.Filled.GraphicEq,
                            description = "Volume boost: ${PlayerControlsConfig.formatBoost(config.audioBoostDb)}",
                            tint = if (config.audioBoostDb > 0) accent else Color.White,
                            onClick = onCycleBoost,
                        )
                    }
                    if (PlayerButton.Mute in buttons) {
                        HudIconButton(
                            icon = if (state.volume == 0f) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            description = if (state.volume == 0f) "Unmute" else "Mute",
                            tint = if (state.volume == 0f) accent else Color.White,
                            onClick = { player.volume = if (player.volume > 0f) 0f else 1f; onInteract() },
                        )
                    }
                    if (PlayerButton.Resize in buttons) {
                        HudIconButton(
                            icon = Icons.Filled.AspectRatio,
                            description = "Resize mode: ${config.resizeMode.label}",
                            tint = if (config.resizeMode != VideoResizeMode.Fit) accent else Color.White,
                            onClick = onCycleResize,
                        )
                    }
                    if (PlayerButton.Lock in buttons) {
                        HudIconButton(Icons.Filled.Lock, "Lock controls", onClick = onLock)
                    }
                    if (onToggleFullscreen != null) {
                        HudIconButton(
                            icon = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                            description = if (isFullscreen) "Exit fullscreen" else "Enter fullscreen",
                            onClick = onToggleFullscreen,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HudIconButton(
    icon: ImageVector,
    description: String,
    tint: Color = Color.White,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
        Icon(icon, description, tint = tint, modifier = Modifier.size(21.dp))
    }
}

@Composable
private fun HudPill(
    label: String,
    active: Boolean,
    contentDesc: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val bg = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.16f)
    val borderColor = if (active) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.24f)
    Box(
        modifier
            .minimumInteractiveComponentSize()
            .clickable(role = Role.Button, onClickLabel = contentDesc, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(bg)
                .border(1.dp, borderColor, RoundedCornerShape(6.dp))
                .padding(horizontal = 7.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(icon, null, tint = Color.White, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(3.dp))
                }
                Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun SeekStepButton(
    forward: Boolean,
    seconds: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val tint = Color.White.copy(alpha = if (enabled) 1f else 0.38f)
    val standardIcon = when {
        !forward && seconds == 5 -> Icons.Filled.Replay5
        !forward && seconds == 10 -> Icons.Filled.Replay10
        !forward && seconds == 30 -> Icons.Filled.Replay30
        forward && seconds == 5 -> Icons.Filled.Forward5
        forward && seconds == 10 -> Icons.Filled.Forward10
        forward && seconds == 30 -> Icons.Filled.Forward30
        else -> null
    }
    val label = if (forward) "Forward $seconds seconds" else "Back $seconds seconds"
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(48.dp)) {
        if (standardIcon != null) {
            Icon(standardIcon, label, tint = tint, modifier = Modifier.size(34.dp))
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    if (forward) Icons.Filled.FastForward else Icons.Filled.FastRewind,
                    label,
                    tint = tint,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    "${if (forward) "+" else "−"}${seconds}s",
                    color = tint,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun LiveChip(atEdge: Boolean, offsetMs: Long, onClick: () -> Unit) {
    Box(
        Modifier
            .minimumInteractiveComponentSize()
            .clickable(role = Role.Button, onClickLabel = "Go to live", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .clip(RoundedCornerShape(6.dp))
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
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SeekBar(
    state: PlayerUiState,
    onSeek: (Long) -> Unit,
    onDraggingChanged: (Boolean) -> Unit,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    var dragStartMs by remember { mutableIntStateOf(0) }
    val duration = state.durationMs.coerceAtLeast(1)
    val progress = if (dragging) dragValue else (state.positionMs.toFloat() / duration).coerceIn(0f, 1f)
    val buffered = state.bufferedFraction
    val activeColor = MaterialTheme.colorScheme.primary
    Box(contentAlignment = Alignment.CenterStart) {
        Slider(
            value = progress,
            onValueChange = {
                if (!dragging) {
                    dragging = true
                    dragStartMs = state.positionMs.toInt()
                    onDraggingChanged(true)
                }
                dragValue = it
            },
            onValueChangeFinished = {
                onSeek((dragValue * duration).toLong())
                dragging = false
                onDraggingChanged(false)
            },
            thumb = {
                Box(
                    Modifier
                        .size(if (dragging) 16.dp else 13.dp)
                        .background(activeColor, CircleShape)
                        .border(1.5.dp, Color.White, CircleShape),
                )
            },
            track = { sliderState ->
                val activeFrac = sliderState.value.coerceIn(0f, 1f)
                Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                    val y = size.height / 2f
                    val trackH = if (dragging) 5.dp.toPx() else 3.5.dp.toPx()
                    drawLine(
                        color = Color.White.copy(alpha = 0.24f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = trackH,
                        cap = StrokeCap.Round,
                    )
                    if (buffered > 0f) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.48f),
                            start = Offset(0f, y),
                            end = Offset(size.width * buffered, y),
                            strokeWidth = trackH,
                            cap = StrokeCap.Round,
                        )
                    }
                    if (activeFrac > 0f) {
                        drawLine(
                            color = activeColor,
                            start = Offset(0f, y),
                            end = Offset(size.width * activeFrac, y),
                            strokeWidth = trackH,
                            cap = StrokeCap.Round,
                        )
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().height(28.dp).semantics { contentDescription = "Seek" },
        )
        if (dragging) {
            val targetMs = (dragValue * duration).toLong()
            val deltaMs = targetMs - dragStartMs.toLong()
            val label = if (state.isLive) {
                val behind = (duration - targetMs).coerceAtLeast(0L)
                if (behind < 3_000L) "LIVE" else "−${formatDuration(behind)}"
            } else {
                val sign = if (deltaMs >= 0) "+" else "−"
                "${formatDuration(targetMs)}  ($sign${formatDuration(abs(deltaMs))})"
            }
            Text(
                label,
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = (-30).dp)
                    .wrapContentWidth(BiasAlignment.Horizontal(dragValue * 2 - 1))
                    .background(Color.Black.copy(alpha = 0.8f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PlayerSettingsSheet(
    holder: PlayerHolder,
    state: PlayerUiState,
    config: PlayerControlsConfig,
    customPresets: List<CustomPlayerPreset>,
    lowLatency: Boolean,
    initialPage: String,
    onUpdateControls: ((PlayerControlsConfig) -> PlayerControlsConfig) -> Unit,
    onApplyPreset: (PlayerPreset) -> Unit,
    onApplyCustomPreset: (CustomPlayerPreset) -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onToggleLowLatency: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val captions by holder.languages.captions.collectAsState()
    val audioTracks by holder.languages.audio.collectAsState()
    val qualities by holder.qualities.collectAsState()
    val selected by holder.selectedQuality.collectAsState()
    val audioOnly by holder.audioOnly.collectAsState()
    val bytesTransferred = rememberSampled(holder.bytesTransferred, initial = 0L)
    val droppedFrames = rememberSampled(holder.droppedFrames, initial = 0)
    val active by holder.activeQuality.collectAsState()
    val sleepAt by holder.sleepTimerEndsAt.collectAsState()
    val sleepMinutes by holder.sleepTimerMinutes.collectAsState()
    val playing = remember(state.videoSize) { holder.playingQualityLabel() }
    var page by remember(initialPage) { mutableStateOf(initialPage) }
    var savingPreset by remember { mutableStateOf(false) }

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
                        "resize" -> "Resize mode"
                        "boost" -> "Volume boost"
                        "controls" -> "Player controls"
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
                items(SpeedChoices) { s ->
                    SheetOption(if (s == 1f) "Normal (1×)" else "${s}×", selected = state.speed == s) {
                        holder.player.setPlaybackSpeed(s)
                        onDismiss()
                    }
                }
            }
            "resize" -> LazyColumn {
                items(VideoResizeMode.entries) { mode ->
                    SheetOption(mode.label, selected = config.resizeMode == mode) {
                        onUpdateControls { it.copy(resizeMode = mode) }
                        onDismiss()
                    }
                }
            }
            "boost" -> LazyColumn {
                items(PlayerControlsConfig.audioBoostChoices) { db ->
                    SheetOption(PlayerControlsConfig.formatBoost(db), selected = config.audioBoostDb == db) {
                        onUpdateControls { it.copy(audioBoostDb = db) }
                        onDismiss()
                    }
                }
            }
            "sleep" -> LazyColumn {
                items(listOf(0, 15, 30, 45, 60, 90, 120)) { m ->
                    SheetOption(if (m == 0) "Off" else "$m minutes", selected = m == sleepMinutes) {
                        holder.setSleepTimer(m); onDismiss()
                    }
                }
            }
            "controls" -> Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp).padding(bottom = 24.dp)) {
                Text("Overlay buttons", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    PlayerButton.entries.forEach { btn ->
                        val enabled = btn in config.buttons
                        SheetChip(label = btn.shortLabel, selected = enabled) {
                            onUpdateControls {
                                val next = if (btn in it.buttons) it.buttons - btn else it.buttons + btn
                                it.copy(buttons = next)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Seek step", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlayerControlsConfig.seekStepChoices.forEach { sec ->
                        SheetChip(label = "${sec}s", selected = config.seekStepSeconds == sec) {
                            onUpdateControls { it.copy(seekStepSeconds = sec) }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Hide controls after", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlayerControlsConfig.controlsTimeoutChoices.forEach { ms ->
                        SheetChip(label = PlayerControlsConfig.formatTimeout(ms), selected = config.controlsTimeoutMs == ms) {
                            onUpdateControls { it.copy(controlsTimeoutMs = ms) }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Brightness & volume swipes", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GestureScope.entries.forEach { scope ->
                        SheetChip(label = scope.label, selected = config.swipeBrightnessVolume == scope) {
                            onUpdateControls { it.copy(swipeBrightnessVolume = scope) }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Hold to speed up", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlayerControlsConfig.holdSpeedChoices.forEach { spd ->
                        SheetChip(label = PlayerControlsConfig.formatHoldSpeed(spd), selected = config.holdSpeed == spd) {
                            onUpdateControls { it.copy(holdSpeed = spd) }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                // Plain rows, not ListItems: those add their own 16dp inset on top of this page's
                SheetSwitchRow("Horizontal swipe to seek", config.swipeSeek) { v -> onUpdateControls { it.copy(swipeSeek = v) } }
                SheetSwitchRow("Double-tap to seek", config.doubleTapSeek) { v -> onUpdateControls { it.copy(doubleTapSeek = v) } }
                SheetSwitchRow("Pinch to zoom / fit", config.pinchResize) { v -> onUpdateControls { it.copy(pinchResize = v) } }
                Spacer(Modifier.height(6.dp))
                FilledTonalButton(onClick = { savingPreset = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save current as preset")
                }
            }
            else -> Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                // Quick preset strip at top of player sheet
                val match = matchPlayerPreset(config, customPresets)
                val matchedBuiltIn = match.builtIn
                val matchedCustom = match.custom
                val presetCaption = matchedBuiltIn?.label ?: matchedCustom?.name ?: "Custom"
                val presetScroll = rememberScrollState()
                val selectedChip = remember { BringIntoViewRequester() }
                val selectedKey = matchedBuiltIn?.name ?: matchedCustom?.id
                LaunchedEffect(selectedKey) {
                    if (selectedKey != null) {
                        // Wait a frame so a just-saved preset's chip is laid out before scrolling to it
                        withFrameNanos { }
                        selectedChip.bringIntoView()
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Controls preset",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(presetCaption, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(presetScroll)
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PlayerPreset.entries.forEach { preset ->
                        val isSelected = matchedBuiltIn == preset
                        SheetChip(
                            label = preset.label,
                            selected = isSelected,
                            modifier = if (isSelected) Modifier.bringIntoViewRequester(selectedChip) else Modifier,
                        ) {
                            onApplyPreset(preset)
                        }
                    }
                    customPresets.forEach { custom ->
                        val isSelected = matchedCustom?.id == custom.id
                        SheetChip(
                            label = custom.name,
                            selected = isSelected,
                            modifier = if (isSelected) Modifier.bringIntoViewRequester(selectedChip) else Modifier,
                        ) {
                            onApplyCustomPreset(custom)
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))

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
                SheetRow(Icons.Filled.AspectRatio, "Resize mode", config.resizeMode.label) { page = "resize" }
                SheetRow(Icons.Filled.GraphicEq, "Volume boost", PlayerControlsConfig.formatBoost(config.audioBoostDb)) { page = "boost" }
                ListItem(
                    leadingContent = { Icon(Icons.Filled.Headphones, null) },
                    headlineContent = { Text("Audio only") },
                    supportingContent = { Text("Hides the video and drops to the smallest stream to save data") },
                    trailingContent = { Switch(checked = audioOnly, onCheckedChange = { holder.setAudioOnly(it) }) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                if (state.isLive) {
                    ListItem(
                        leadingContent = { Icon(Icons.Filled.Bolt, null) },
                        headlineContent = { Text("Low latency") },
                        supportingContent = { Text("Stay closer to the live edge") },
                        trailingContent = { Switch(checked = lowLatency, onCheckedChange = onToggleLowLatency) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
                ListItem(
                    leadingContent = { Icon(Icons.Filled.QueryStats, null) },
                    headlineContent = { Text("Stats overlay") },
                    supportingContent = { Text("Show live resolution, bitrate, buffer, latency and dropped frames") },
                    trailingContent = {
                        Switch(
                            checked = config.showStatsOverlay,
                            onCheckedChange = { v -> onUpdateControls { it.copy(showStatsOverlay = v) } },
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                SheetRow(
                    Icons.Filled.Timer,
                    "Sleep timer",
                    sleepAt?.let { "Stops in ${((it - System.currentTimeMillis()) / 60_000).coerceAtLeast(0) + 1} min" } ?: "Off",
                ) { page = "sleep" }
                SheetRow(Icons.Filled.Tune, "Customize controls & buttons", "${config.buttons.size} buttons · ${config.seekStepSeconds}s seek") {
                    page = "controls"
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                val v = state.videoSize
                Text(
                    buildString {
                        if (v.width > 0) append("${v.width}×${v.height}")
                        val fmt = holder.player.videoFormat
                        if (fmt != null) {
                            if (fmt.frameRate > 0) append(" @ ${fmt.frameRate.toInt()}fps")
                            fmt.codecs?.let { append("  ·  $it") }
                            if (fmt.bitrate > 0) append("  ·  ${formatBitrate(fmt.bitrate)}")
                        }
                        if (state.isLive && state.liveOffsetMs != C.TIME_UNSET) append("  ·  ${"%.1f".format(state.liveOffsetMs / 1000f)}s behind live")
                        if (droppedFrames > 0) append("  ·  $droppedFrames dropped")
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

    if (savingPreset) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { savingPreset = false },
            title = { Text("Save controls preset") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Preset name") },
                    placeholder = { Text("e.g. Commute, Fold tabletop") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        onSaveCustomPreset(name)
                        savingPreset = false
                    },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { savingPreset = false }) { Text("Cancel") } },
        )
    }
}

/** A switch row for the controls page, flush with the page's section labels. */
@Composable
private fun SheetSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(end = 16.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun SheetChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = scheme.primaryContainer,
            selectedLabelColor = scheme.onPrimaryContainer,
            selectedLeadingIconColor = scheme.onPrimaryContainer,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = scheme.outlineVariant,
            selectedBorderColor = scheme.primary,
            selectedBorderWidth = 1.dp,
        ),
        label = { Text(label) },
        leadingIcon = if (selected) {
            { Icon(Icons.Filled.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
        } else {
            null
        },
    )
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
