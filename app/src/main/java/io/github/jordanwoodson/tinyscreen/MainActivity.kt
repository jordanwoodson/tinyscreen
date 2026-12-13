package io.github.jordanwoodson.tinyscreen

import android.app.PictureInPictureParams
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Bundle
import android.provider.Settings
import android.util.Rational
import android.view.OrientationEventListener
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.mutableStateOf
import androidx.core.app.MultiWindowModeChangedInfo
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.net.toUri
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.WindowMetricsCalculator
import com.google.common.util.concurrent.ListenableFuture
import io.github.jordanwoodson.tinyscreen.chat.ChatNotifier
import io.github.jordanwoodson.tinyscreen.player.PlaybackService
import io.github.jordanwoodson.tinyscreen.ui.TinyscreenRoot
import io.github.jordanwoodson.tinyscreen.ui.WindowShape
import io.github.jordanwoodson.tinyscreen.web.WebEmbedHolder
import io.github.jordanwoodson.tinyscreen.web.isBigscreenLink
import io.github.jordanwoodson.tinyscreen.web.isHttpUri
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

/** What the Compose UI can ask of the hosting activity. */
interface HostActions {
    fun enterPip()
    /** Turns a phone sideways, or back upright; unfolded, fills the screen with the video instead. */
    fun setFullscreen(fullscreen: Boolean)
    /** Whether [setFullscreen] does anything: not for a phone-sized window in split-screen or PiP. Compose-observable. */
    val canFullscreen: Boolean
    fun setVideoBounds(bounds: Rect?)
    fun openExternal(url: String)
}

/**
 * What the app was opened to show, until the UI picks it up. Kept across recreation: Android can
 * rebuild the activity (a theme, font or language change) before the first UI has collected a
 * link, and the rebuilt activity doesn't handle its intent again.
 */
class LaunchRequests : ViewModel() {
    val links = MutableSharedFlow<String>(replay = 1, extraBufferCapacity = 4)
    val whispers = MutableSharedFlow<Unit>(replay = 1, extraBufferCapacity = 1)
    val shortcuts = MutableSharedFlow<String>(replay = 1, extraBufferCapacity = 2)
}

class MainActivity : ComponentActivity(), HostActions {
    private val graph get() = (application as TinyscreenApp).graph
    private val webEmbed: WebEmbedHolder by viewModels()
    private var controllerFuture: ListenableFuture<MediaController>? = null

    val inPip = mutableStateOf(false)
    /** The window's size and fold, which decide the layout: see [WindowShape.layout]. */
    val windowShape = mutableStateOf(WindowShape())
    /**
     * The video has the screen and Back gives it up again. On a phone that's the landscape layout,
     * left by turning back to portrait: not in split-screen or freeform windows, where Android ignores
     * orientation requests. It ignores them on large screens too, so unfolded it's [immersive].
     */
    val isFullscreen = mutableStateOf(false)
    private val canFullscreenState = mutableStateOf(true)
    override val canFullscreen: Boolean get() = canFullscreenState.value
    /** Camera cutouts, in window pixels: the unfolded layouts move only the pane under the corner one. */
    val cutouts = mutableStateOf<List<Rect>>(emptyList())
    /** Unfolded, the video was given the whole window. */
    private var immersive = false
    /** The hinge, while the window spans it. */
    private var foldingFeature: FoldingFeature? = null

    private val launchRequests: LaunchRequests by viewModels()

    /** Links handed to the app (deep links, shares) waiting to be opened by the UI. */
    val incomingLinks get() = launchRequests.links

    /** A whisper notification was tapped: the UI shows the Whispers screen. */
    val openWhispers get() = launchRequests.whispers

    /** A launcher app shortcut was tapped (Chat only, Audio only, Continue watching). */
    val shortcutActions get() = launchRequests.shortcuts

    private var videoBounds: Rect? = null
    private var lockedOrientation: Int? = null
    private var orientationListener: OrientationEventListener? = null

    /** An HTML5 player's fullscreen view, covering the whole window. */
    private var webFullscreenView: View? = null
    private var webFullscreenBack: OnBackPressedCallback? = null
    private var rotatedForWebFullscreen = false

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.containsAny(
                    Player.EVENT_IS_PLAYING_CHANGED,
                    Player.EVENT_PLAY_WHEN_READY_CHANGED,
                    Player.EVENT_VIDEO_SIZE_CHANGED,
                    Player.EVENT_PLAYBACK_STATE_CHANGED,
                )
            ) {
                onPlayingChanged()
            }
        }
    }

    private var leftPipAt = 0L
    private var pipExitPending = false

    private val pipListener = Consumer<PictureInPictureModeChangedInfo> { info ->
        if (info.isInPictureInPictureMode) {
            pipExitPending = false
        } else if (inPip.value) {
            leftPipAt = System.currentTimeMillis()
            // Android can report the exit before or after onStop. Expanding instead resumes us.
            when (lifecycle.currentState) {
                Lifecycle.State.CREATED -> if (!isChangingConfigurations) onPipDismissed()
                Lifecycle.State.STARTED -> pipExitPending = true
                else -> Unit
            }
        }
        inPip.value = info.isInPictureInPictureMode
        graph.chatNotifications.inPip = info.isInPictureInPictureMode
        updateWindowState(resources.configuration)
    }

    private val multiWindowListener = Consumer<MultiWindowModeChangedInfo> {
        updateWindowState(resources.configuration)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        inPip.value = isInPictureInPictureMode
        updateWindowState(resources.configuration)
        window.decorView.setOnApplyWindowInsetsListener { view, insets ->
            cutouts.value = insets.displayCutout?.boundingRects.orEmpty()
            view.onApplyWindowInsets(insets)
        }
        webEmbed.attach(this, openUrl = ::openExternal, showFullscreen = ::showWebFullscreen)
        addOnPictureInPictureModeChangedListener(pipListener)
        addOnMultiWindowModeChangedListener(multiWindowListener)
        graph.player.player.addListener(playerListener)
        lifecycleScope.launch {
            graph.settings.settings.collect { updatePipParams() }
        }
        lifecycleScope.launch {
            // Audio-only has no picture to show, so Home shouldn't open a picture-in-picture window
            graph.player.audioOnly.collect { updatePipParams() }
        }
        lifecycleScope.launch {
            webEmbed.playing.collect { onPlayingChanged() }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                WindowInfoTracker.getOrCreate(this@MainActivity).windowLayoutInfo(this@MainActivity).collect { info ->
                    foldingFeature = info.displayFeatures.firstNotNullOfOrNull { it as? FoldingFeature }
                    updateWindowState(resources.configuration)
                }
            }
        }

        setContent {
            TinyscreenRoot(activity = this, host = this)
        }
        // Only a fresh launch brings a new link: recreation (font size, language) and returning after
        // the process was killed redeliver the intent that first opened the app
        if (savedInstanceState == null) handleIntent(intent)

        orientationListener = object : OrientationEventListener(this) {
            override fun onOrientationChanged(degrees: Int) {
                val target = lockedOrientation ?: return
                if (degrees == ORIENTATION_UNKNOWN) return
                val physicallyLandscape = degrees in 60..120 || degrees in 240..300
                val physicallyPortrait = degrees < 30 || degrees > 330
                val matches = when (target) {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE -> physicallyLandscape
                    else -> physicallyPortrait
                }
                // Hand rotation back to the sensor once the phone is held the way we forced it,
                // but only if the user has auto-rotate on.
                if (matches && autoRotateEnabled()) {
                    lockedOrientation = null
                    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        // Relaunched from Recents with the intent it was first opened with
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        if (intent.action == ChatNotifier.ACTION_OPEN_LIVE) {
            incomingLinks.tryEmit("https://www.destiny.gg/bigscreen")
            return
        }
        intent.getStringExtra(ChatNotifier.EXTRA_WHISPER_FROM)?.let { nick ->
            graph.chat.openWhisper(nick)
            openWhispers.tryEmit(Unit)
            return
        }
        intent.getStringExtra(EXTRA_SHORTCUT)?.let { shortcut ->
            if (shortcut == SHORTCUT_WHISPERS) openWhispers.tryEmit(Unit)
            else shortcutActions.tryEmit(shortcut)
            return
        }
        val link = when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString
            // Shared styled text arrives as a CharSequence, which getStringExtra drops
            Intent.ACTION_SEND -> intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            else -> null
        } ?: return
        incomingLinks.tryEmit(link)
    }

    override fun onStart() {
        super.onStart()
        // Binding a controller lets the session service own the media notification. It's released in
        // onStop: once playing, the service keeps itself running in the foreground without us.
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = MediaController.Builder(this, token).buildAsync()
        orientationListener?.takeIf { it.canDetectOrientation() }?.enable()
        webEmbed.onForeground()
    }

    override fun onResume() {
        super.onResume()
        pipExitPending = false
    }

    private fun onPipDismissed() {
        pipExitPending = false
        immersive = false
        graph.player.stopForLaterResume()
        stopService(Intent(this, PlaybackService::class.java))
        webEmbed.onBackground()
    }

    override fun onStop() {
        super.onStop()
        orientationListener?.disable()
        if (!isChangingConfigurations) {
            if (pipExitPending || (inPip.value && isFinishing)) {
                onPipDismissed()
            } else if (!isInPictureInPictureMode) {
                if (!graph.settings.settings.value.backgroundPlayback) {
                    graph.player.pause()
                    graph.ttsPlayer.stop()
                }
                // A web player has no media notification to stop it from.
                webEmbed.onBackground()
            }
        }
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
    }

    override fun onDestroy() {
        webEmbed.detach(this)
        graph.player.player.removeListener(playerListener)
        removeOnPictureInPictureModeChangedListener(pipListener)
        removeOnMultiWindowModeChangedListener(multiWindowListener)
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateWindowState(newConfig)
    }

    private fun updateWindowState(config: Configuration) {
        val bounds = WindowMetricsCalculator.getOrCreate().computeCurrentWindowMetrics(this).bounds
        val density = resources.displayMetrics.density
        // Hidden or not, so the layout doesn't change on going fullscreen or propping the phone open
        val bars = windowManager.currentWindowMetrics.windowInsets
            .getInsetsIgnoringVisibility(android.view.WindowInsets.Type.systemBars())
        val shape = WindowShape(
            widthDp = (bounds.width() / density).toInt(),
            heightDp = (bounds.height() / density).toInt(),
            // Only a half-open hinge divides the window; opened flat, the screen is one surface
            fold = foldingFeature?.takeIf { it.isSeparating }?.let { hinge ->
                val horizontal = hinge.orientation == FoldingFeature.Orientation.HORIZONTAL
                if (horizontal) WindowShape.foldAt(true, hinge.bounds.top, hinge.bounds.bottom, bounds.height())
                else WindowShape.foldAt(false, hinge.bounds.left, hinge.bounds.right, bounds.width())
            },
            barsDp = ((bars.top + bars.bottom) / density).toInt(),
        )
        windowShape.value = shape
        // Folding shut, or into a split screen, leaves the phone layouts: fullscreen there is landscape.
        // Picture-in-picture is small too, but coming back from it, the video has the screen again as before.
        val aroundPip = isInPictureInPictureMode || System.currentTimeMillis() - leftPipAt < 1_500L
        if (!shape.large && !aroundPip) immersive = false
        val phoneLandscape = !shape.large && shape.widthDp > shape.heightDp
        canFullscreenState.value = if (shape.large) !isInPictureInPictureMode else canRotate(config)
        isFullscreen.value = if (shape.large) immersive else phoneLandscape && canRotate(config)
        // Sideways on a phone and propped half open, the video gets the status bar's room as well
        hideSystemBars = if (shape.large) immersive || shape.tabletop else phoneLandscape
        applySystemBars()
    }

    /** Whether orientation requests take effect: Android ignores them in multi-window and on large screens. */
    private fun canRotate(config: Configuration = resources.configuration): Boolean =
        !isInMultiWindowMode && !isInPictureInPictureMode && config.smallestScreenWidthDp < WindowShape.LARGE_MIN_DP

    private var hideSystemBars = false

    private fun applySystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hideSystemBars || webFullscreenView != null) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun autoRotateEnabled(): Boolean =
        Settings.System.getInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1

    // --- HostActions ---

    override fun enterPip() {
        val player = graph.player.player
        if (player.mediaItemCount == 0 && !webEmbed.active.value) return
        runCatching { enterPictureInPictureMode(buildPipParams()) }
    }

    override fun setFullscreen(fullscreen: Boolean) {
        if (windowShape.value.large) {
            immersive = fullscreen
            updateWindowState(resources.configuration)
        } else {
            rotate(landscape = fullscreen)
        }
    }

    private fun rotate(landscape: Boolean) {
        if (!canRotate()) return
        val target = if (landscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        lockedOrientation = target
        requestedOrientation = target
    }

    override fun setVideoBounds(bounds: Rect?) {
        if (bounds == videoBounds) return
        videoBounds = bounds
        updatePipParams()
    }

    override fun openExternal(url: String) {
        val uri = url.trim().toUri()
        if (!isHttpUri(uri)) return
        // Tinyscreen claims destiny.gg/bigscreen links itself, so Android could hand those straight
        // back to us: send them to a browser by name, or nowhere
        val browser = if (isBigscreenLink(url)) browserPackage() ?: return else null
        runCatching {
            CustomTabsIntent.Builder().setShowTitle(true).build()
                .apply { browser?.let { intent.setPackage(it) } }
                .launchUrl(this, uri)
        }.onFailure {
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage(browser)) }
        }
    }

    /** The browser that provides Custom Tabs, or else any app that opens web pages; never Tinyscreen. */
    private fun browserPackage(): String? {
        CustomTabsClient.getPackageName(this, null)?.takeIf { it != packageName }?.let { return it }
        val web = Intent(Intent.ACTION_VIEW, "https://example.com".toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
        return packageManager.queryIntentActivities(web, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }
            .firstOrNull { it != packageName }
    }

    /** Shows an HTML5 player's fullscreen [view] over the whole window, turning the phone sideways; null ends it. */
    private fun showWebFullscreen(view: View?) {
        val decor = window.decorView as ViewGroup
        webFullscreenView?.let { decor.removeView(it) }
        webFullscreenBack?.remove()
        webFullscreenBack = null
        webFullscreenView = view
        if (view != null) {
            decor.addView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            // Added last, so Back leaves the player's fullscreen before anything else
            webFullscreenBack = onBackPressedDispatcher.addCallback(this) { webEmbed.exitFullscreen() }
            // Unfolded there's nothing to turn: the view already has the whole inner screen
            val shape = windowShape.value
            if (shape.widthDp <= shape.heightDp && canRotate()) {
                rotatedForWebFullscreen = true
                rotate(landscape = true)
            }
        } else if (rotatedForWebFullscreen) {
            rotatedForWebFullscreen = false
            rotate(landscape = false)
        }
        applySystemBars()
    }

    private fun onPlayingChanged() {
        updatePipParams()
        window.decorView.keepScreenOn = graph.player.player.isPlaying || webEmbed.playing.value
    }

    // --- Picture in picture ---

    private fun buildPipParams(): PictureInPictureParams {
        val player = graph.player.player
        val size = player.videoSize
        val ratio = if (size.width > 0 && size.height > 0 && !webEmbed.active.value) {
            val r = size.width.toFloat() * size.pixelWidthHeightRatio / size.height
            when {
                r > 2.39f -> Rational(239, 100)
                r < 1 / 2.39f -> Rational(100, 239)
                else -> Rational((size.width * size.pixelWidthHeightRatio).toInt(), size.height)
            }
        } else {
            Rational(16, 9)
        }
        val settings = graph.settings.settings.value
        return PictureInPictureParams.Builder()
            .setAspectRatio(ratio)
            .setAutoEnterEnabled(settings.autoPip && ((player.wantsToPlay() && !graph.player.audioOnly.value) || webEmbed.playing.value))
            .setSeamlessResizeEnabled(false)
            .apply { videoBounds?.let { setSourceRectHint(it) } }
            .build()
    }

    private fun updatePipParams() {
        runCatching { setPictureInPictureParams(buildPipParams()) }
    }

    /** Playing or about to: pressing Home mid-rebuffer should still go to picture-in-picture. */
    private fun Player.wantsToPlay(): Boolean =
        playWhenReady && (playbackState == Player.STATE_READY || playbackState == Player.STATE_BUFFERING)

    companion object {
        const val EXTRA_SHORTCUT = "io.github.jordanwoodson.tinyscreen.SHORTCUT"
        const val SHORTCUT_CHAT_ONLY = "chat_only"
        const val SHORTCUT_AUDIO_ONLY = "audio_only"
        const val SHORTCUT_WHISPERS = "whispers"
        const val SHORTCUT_HISTORY = "history"
    }
}
