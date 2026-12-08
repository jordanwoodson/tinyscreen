package io.github.jordanwoodson.tinyscreen.player

import android.content.Context
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.hls.playlist.DefaultHlsPlaylistTracker
import androidx.media3.exoplayer.hls.playlist.HlsPlaylistTracker
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import io.github.jordanwoodson.tinyscreen.net.Http
import io.github.jordanwoodson.tinyscreen.net.isHostOrSubdomain
import io.github.jordanwoodson.tinyscreen.settings.Quality
import io.github.jordanwoodson.tinyscreen.stream.resolvers.StreamOfflineException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

enum class StreamKind { Hls, Dash, Progressive }

/** A directly playable stream produced by one of the platform resolvers. */
data class ResolvedStream(
    val url: String,
    val kind: StreamKind,
    val isLive: Boolean,
    val title: String? = null,
    val subtitle: String? = null,
    val artworkUrl: String? = null,
    val headers: Map<String, String> = emptyMap(),
    /** Separate audio track for progressive video-only streams (YouTube adaptive formats). */
    val audioUrl: String? = null,
    val startPositionMs: Long = C.TIME_UNSET,
    /** Rewrites playlists for this stream (Twitch ad stripping). */
    val rewriter: PlaylistRewriter? = null,
    /** How far behind the live edge to sit in low-latency mode, at least ([LiveHoldBack] may add more). */
    val liveTargetOffsetMs: Long = 4_000,
    /** Re-resolves the stream (fresh tokens) when playback hits an unrecoverable error. */
    val refresh: (suspend () -> ResolvedStream)? = null,
    /** Waits for something better to play (Twitch: full quality once a preroll is over); null if nothing comes. */
    val upgrade: (suspend () -> ResolvedStream?)? = null,
)

data class QualityOption(
    val label: String,
    val height: Int,
    val bitrate: Int,
    val group: TrackGroup,
    val trackIndex: Int,
    val frameRate: Float = 0f,
)

/**
 * The rendition in [options] nearest to [picked], a rendition picked by hand from another master
 * (after a token refresh, a Twitch preroll ending or the same stream opening again): the closest
 * height, the lower one on a tie, then the closest frame rate, then the highest bitrate.
 */
internal fun nearestQuality(options: List<QualityOption>, picked: QualityOption): QualityOption? {
    if (picked.height <= 0) return options.minByOrNull { abs(it.bitrate.toLong() - picked.bitrate) }
    return options.filter { it.height > 0 }.minWithOrNull(
        compareBy<QualityOption> { abs(it.height - picked.height) }
            .thenBy { it.height }
            .thenBy { abs(it.frameRate - picked.frameRate) }
            .thenByDescending { it.bitrate },
    )
}

/**
 * The latest play or pause request. A source installed after an async resolve takes this rather
 * than what was wanted when the resolve began, so a pause made meanwhile (the notification, the
 * sleep timer, leaving the app with background playback off) holds.
 */
internal class PlayIntent {
    private var changes = 0L
    private var latest = true

    /** A mark to pass to [resolve] once the source is ready. */
    fun mark(): Long = changes

    fun record(play: Boolean) {
        changes++
        latest = play
    }

    /** [requested] unless a play or pause came after [mark], in which case the latest one. */
    fun resolve(mark: Long, requested: Boolean): Boolean = if (changes != mark) latest else requested
}

/** What automatic recovery is doing about the current playback error. */
enum class Recovery {
    None,

    /** Trying again by itself; the player shows a spinner rather than the error. */
    Retrying,

    /** Offline: tries again as soon as the phone has a network. */
    WaitingForNetwork,

    /** The channel went offline. */
    Offline,

    /** Out of attempts: waits for the Retry button. */
    GaveUp,
}

/**
 * [online] is the phone's network state and [networkSwitches] its moves between networks
 * ([io.github.jordanwoodson.tinyscreen.net.NetworkMonitor.online] and `switches`).
 */
@OptIn(UnstableApi::class)
class PlayerHolder(
    context: Context,
    private val scope: CoroutineScope,
    private val online: StateFlow<Boolean>,
    private val networkSwitches: Flow<Unit> = emptyFlow(),
    /** A load timed out: have Android check the network again ([isTimeout]). */
    private val reportNetworkTrouble: () -> Unit = {},
) {
    private val appContext = context.applicationContext

    private class RewriterRef(@Volatile var value: PlaylistRewriter?)

    @Volatile private var activeRewriterRef: RewriterRef? = null

    private val _bytesTransferred = MutableStateFlow(0L)
    /** Total media bytes downloaded this session, for the player's data-usage readout. */
    val bytesTransferred: StateFlow<Long> = _bytesTransferred.asStateFlow()

    private val _droppedFrames = MutableStateFlow(0)
    /** Video frames dropped on the current stream, shown in the Stats HUD. */
    val droppedFrames: StateFlow<Int> = _droppedFrames.asStateFlow()

    private val transferListener = object : TransferListener {
        override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
        override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
        override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
            if (isNetwork && bytesTransferred > 0) _bytesTransferred.value += bytesTransferred
        }
        override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
    }

    private val httpFactory = OkHttpDataSource.Factory(Http.mediaClient)
        .setUserAgent(Http.MOBILE_UA)
        .setTransferListener(transferListener)

    /** Per-stream data source factory so in-flight requests from a previous stream never read the next stream's headers or rewriter. */
    private fun dataSourceFactoryFor(headers: Map<String, String>, rewriterRef: RewriterRef): DataSource.Factory =
        PlaylistRewritingDataSource.Factory(
            ResolvingDataSource.Factory(DefaultDataSource.Factory(appContext, httpFactory)) { spec ->
                boundedRange(if (headers.isEmpty()) spec else spec.withAdditionalHeaders(headers))
            },
        ) { rewriterRef.value }

    /**
     * YouTube refuses open-ended ranges on the files its Android VR client hands out, and those carry
     * their length (`clen`), so ask for the rest of the file explicitly.
     */
    private fun boundedRange(spec: DataSpec): DataSpec {
        if (spec.length != C.LENGTH_UNSET.toLong() || !isHostOrSubdomain(spec.uri.host, "googlevideo.com")) return spec
        val remaining = (spec.uri.getQueryParameter("clen")?.toLongOrNull() ?: return spec) - spec.position
        return if (remaining > 0) spec.subrange(0, remaining) else spec
    }

    val trackSelector = DefaultTrackSelector(appContext).apply {
        // YouTube masters mix H.264 and VP9; stick to H.264 so quality switches stay seamless
        setParameters(buildUponParameters().setPreferredVideoMimeType(MimeTypes.VIDEO_H264))
    }

    val player: ExoPlayer = ExoPlayer.Builder(appContext, DefaultRenderersFactory(appContext).setEnableDecoderFallback(true))
        .setTrackSelector(trackSelector)
        .setLivePlaybackSpeedControl(LiveEdgeSpeedControl())
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(12_000, 50_000, 1_000, 2_000)
                .build(),
        )
        .setAudioAttributes(AUDIO_ATTRIBUTES, true)
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .setSeekBackIncrementMs(10_000)
        .setSeekForwardIncrementMs(10_000)
        .build()

    /**
     * The player the media session controls: its seek back and forward (notification, headset,
     * Bluetooth, Android Auto) use the player controls' seek step instead of ExoPlayer's fixed 10 s.
     */
    val sessionPlayer = SeekStepPlayer(player)

    val languages = LanguageTracks(appContext, player)

    private val callPause = CallPause(appContext, player)

    /**
     * "Play alongside other apps": no audio focus, so Spotify and the like keep playing with the
     * stream instead of one pausing the other. Calls still pause it ([CallPause]).
     */
    var mixWithOtherApps: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            player.setAudioAttributes(AUDIO_ATTRIBUTES, !value)
            callPause.enabled = value
        }

    private val _current = MutableStateFlow<ResolvedStream?>(null)
    val current: StateFlow<ResolvedStream?> = _current.asStateFlow()

    private val _qualities = MutableStateFlow<List<QualityOption>>(emptyList())
    val qualities: StateFlow<List<QualityOption>> = _qualities.asStateFlow()

    private val _selectedQuality = MutableStateFlow<QualityOption?>(null)
    val selectedQuality: StateFlow<QualityOption?> = _selectedQuality.asStateFlow()

    private val _audioOnly = MutableStateFlow(false)
    val audioOnly: StateFlow<Boolean> = _audioOnly.asStateFlow()

    /** The [Quality] preference in effect while no rendition is picked by hand. */
    private val _activeQuality = MutableStateFlow(Quality.AUTO)
    val activeQuality: StateFlow<String> = _activeQuality.asStateFlow()

    /** Picks from the quality menu, as [Quality] preferences, for "Remember my choice". */
    private val _qualityPicks = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val qualityPicks: SharedFlow<String> = _qualityPicks

    private val _recovery = MutableStateFlow(Recovery.None)
    val recovery: StateFlow<Recovery> = _recovery.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    /** Changes when a different stream starts, not on token refreshes, so the video surface only resets then. */
    private val _surfaceKey = MutableStateFlow(0)
    val surfaceKey: StateFlow<Int> = _surfaceKey.asStateFlow()

    private var defaultQuality = Quality.AUTO
    private var qualityPickedByHand = false

    /** Identifies what [current] plays (an embed), so opening the same one again keeps its quality pick. */
    private var currentKey: String? = null

    private val playIntent = PlayIntent()

    private val _stopAllPlayback = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /**
     * Fires when all of the app's playback has to stop (the sleep timer ran out): the main player
     * stops itself; web players, TTS clips and the second stream listen for it.
     */
    val stopAllPlayback: SharedFlow<Unit> = _stopAllPlayback.asSharedFlow()

    private var loudnessEnhancer: LoudnessEnhancer? = null
    private val _audioBoostDb = MutableStateFlow(0)
    /** Adjustable loudness boost in dB (0 = off, up to +12 dB) for quiet streams and embeds. */
    val audioBoostDb: StateFlow<Int> = _audioBoostDb.asStateFlow()

    fun setAudioBoostDb(db: Int) {
        val clamped = db.coerceIn(0, 12)
        if (_audioBoostDb.value == clamped) return
        _audioBoostDb.value = clamped
        applyAudioBoost()
    }

    private fun applyAudioBoost() {
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        val db = _audioBoostDb.value
        if (db <= 0) return
        val sessionId = player.audioSessionId
        if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId <= 0) return
        runCatching {
            LoudnessEnhancer(sessionId).apply {
                setTargetGain(db * 100) // LoudnessEnhancer expects millibels (100 mB = 1 dB)
                enabled = true
                loudnessEnhancer = this
            }
        }
    }

    var lowLatency: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            _current.value?.let { activeRewriterRef?.value = rewriterFor(it) }
        }

    /** "Block ads": whether streams' playlist filters (Twitch ad stripping) run, refreshes included. */
    var blockAds: Boolean = true
        set(value) {
            field = value
            _current.value?.let {
                activeRewriterRef?.value = rewriterFor(it)
                AdBreakMonitor.claim(adFilterFor(it))
            }
        }

    private val _liveSourceFailures = MutableSharedFlow<ResolvedStream>(extraBufferCapacity = 1)
    val liveSourceFailures = _liveSourceFailures.asSharedFlow()

    private var retryJob: Job? = null
    private var upgradeJob: Job? = null
    private var stallJob: Job? = null
    private var retries = 0
    private var behindLiveRetried = false

    /** A refresh got an answer during the current run of errors, so the platform's servers are reachable. */
    private var refreshAnswered = false

    private val stallJumps = LiveStallJumps()
    private val liveWindow = Timeline.Window()

    init {
        if (io.github.jordanwoodson.tinyscreen.BuildConfig.DEBUG) {
            player.addAnalyticsListener(androidx.media3.exoplayer.util.EventLogger("TinyPlayer"))
        }
        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
                if (droppedFrames > 0) _droppedFrames.value += droppedFrames
            }
        })
        player.addListener(object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                val options = videoQualities(tracks)
                _qualities.value = options
                reapplyHandPick(tracks, options)
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                playIntent.record(playWhenReady)
                // Paused behind live is where the viewer chose to be
                if (!playWhenReady) stallJumps.cancel()
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                if (reason == Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE && stallJumps.onRefresh(liveEdgeGainMs())) {
                    jumpToLive("its playlist refreshed during a stall")
                }
            }

            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) stallJumps.onSeek(followingLive())
            }

            override fun onPlayerError(error: PlaybackException) {
                recover(error)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    retries = 0
                    behindLiveRetried = false
                    refreshAnswered = false
                    _recovery.value = Recovery.None
                }
                stallJob?.cancel()
                if (playbackState == Player.STATE_BUFFERING) stallJob = scope.launch { watchForGapStall() }
                if (stallJumps.onState(playbackState, followingLive(), liveEdgeGainMs())) {
                    jumpToLive("it played again after a stall")
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _isPlaying.value = isPlaying
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (_audioBoostDb.value > 0) applyAudioBoost()
            }
        })
        // A playback that ran out of attempts while the network was flaky gets a fresh start when
        // it's back, or on another network
        scope.launch {
            merge(online.filter { it }.map { }, networkSwitches).collect {
                val error = player.playerError
                if (error != null && _recovery.value == Recovery.GaveUp) {
                    retries = 0
                    recover(error)
                }
            }
        }
    }

    /** Playing a live stream at or near its live edge, as the player controls count it ([liveEdgeThresholdMs]). */
    private fun followingLive(): Boolean {
        if (!player.playWhenReady || !player.isCurrentMediaItemLive) return false
        val offset = player.currentLiveOffset
        if (offset == C.TIME_UNSET) return true
        val timeline = player.currentTimeline
        val target = if (timeline.isEmpty) C.TIME_UNSET else timeline.getWindow(player.currentMediaItemIndex, liveWindow).liveConfiguration?.targetOffsetMs ?: C.TIME_UNSET
        return offset < liveEdgeThresholdMs(target)
    }

    /** How far ahead of the playhead a jump to the live edge would land; 0 when not live. */
    private fun liveEdgeGainMs(): Long {
        val timeline = player.currentTimeline
        if (timeline.isEmpty || !player.isCurrentMediaItemLive) return 0
        return timeline.getWindow(player.currentMediaItemIndex, liveWindow).defaultPositionMs - player.currentPosition
    }

    /** Back to the live edge, skipping what played during a stall ([LiveStallJumps]). */
    private fun jumpToLive(why: String) {
        Log.i(TAG, "Back to the live edge, ${liveEdgeGainMs()} ms ahead: $why")
        player.seekToDefaultPosition()
    }

    /**
     * A Twitch ad break the filter couldn't swap out plays as EXT-X-GAP segments. Media3 waits at the
     * start of the gap until real segments follow, with gap "data" buffered ahead of it, and stops
     * loading once that reaches 50 s, so a long break would leave it waiting for good. Keep it at the
     * live edge instead; once the break ends, playback carries on from there.
     */
    private suspend fun watchForGapStall() {
        while (true) {
            delay(GAP_STALL_MS)
            if (player.playbackState != Player.STATE_BUFFERING) return
            val ahead = player.bufferedPosition - player.currentPosition
            if (player.isCurrentMediaItemLive && player.playWhenReady && ahead >= GAP_AHEAD_MS) {
                player.seekToDefaultPosition()
            }
        }
    }

    private fun adFilterFor(stream: ResolvedStream): PlaylistRewriter? = stream.rewriter?.takeIf { blockAds }

    private fun rewriterFor(stream: ResolvedStream): PlaylistRewriter? {
        val adFilter = adFilterFor(stream)
        val holdBack = if (lowLatency && stream.isLive && stream.kind == StreamKind.Hls) LiveHoldBack(stream.liveTargetOffsetMs) else null
        return if (adFilter != null && holdBack != null) ChainedRewriter(listOf(adFilter, holdBack)) else adFilter ?: holdBack
    }

    /**
     * [keepQuality] keeps a hand-picked quality, for refreshes of the same stream. [key] names what
     * plays (an embed): playing the same key again, after a reload or the app reopening, counts as a
     * refresh too.
     */
    fun play(stream: ResolvedStream, playWhenReady: Boolean = true, keepQuality: Boolean = false, key: String? = null) {
        val keep = keepQuality || (key != null && key == currentKey && _current.value != null)
        if (key != null || !keepQuality) currentKey = key
        retryJob?.cancel()
        upgradeJob?.cancel()
        retries = 0
        behindLiveRetried = false
        refreshAnswered = false
        stallJumps.reset()
        _recovery.value = Recovery.None
        val rewriterRef = RewriterRef(rewriterFor(stream))
        activeRewriterRef = rewriterRef
        AdBreakMonitor.claim(adFilterFor(stream))
        _current.value = stream
        if (keep) {
            // The new master's renditions are other objects: aim at the pick until it's matched again
            _selectedQuality.value?.let(::capNear)
        } else {
            qualityPickedByHand = false
            _selectedQuality.value = null
            applyQuality(defaultQuality)
            _surfaceKey.value++
            _droppedFrames.value = 0
            // A VOD's speed doesn't carry into live, where the speed control is usually hidden
            if (stream.isLive) player.setPlaybackSpeed(1f)
            languages.clearStreamOverrides()
        }
        val source = buildSource(stream, rewriterRef)
        player.setMediaSource(source, stream.startPositionMs)
        player.prepare()
        player.playWhenReady = playWhenReady
        stream.upgrade?.let { upgrade -> upgradeJob = scope.launch { upgrade(stream, upgrade) } }
    }

    private suspend fun upgrade(stream: ResolvedStream, upgrade: suspend () -> ResolvedStream?) {
        val better = try {
            withContext(Dispatchers.IO) { upgrade() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "upgrade failed: ${e.message}")
            null
        } ?: return
        if (_current.value !== stream) return
        // A rendition picked by hand is matched again in the better master (reapplyHandPick)
        play(better.copy(title = better.title ?: stream.title), player.playWhenReady, keepQuality = true)
    }

    fun stop() {
        retryJob?.cancel()
        upgradeJob?.cancel()
        stallJumps.reset()
        _recovery.value = Recovery.None
        AdBreakMonitor.claim(null)
        player.stop()
        player.clearMediaItems()
        _current.value = null
        currentKey = null
        activeRewriterRef = null
    }

    /** Pauses the main player as a request of its own, which a source still resolving won't undo. */
    fun pause() {
        playIntent.record(false)
        player.pause()
    }

    /** A mark for [playWhenReadyNow], taken when a source starts resolving. */
    fun playIntentMark(): Long = playIntent.mark()

    /** Whether a source resolved since [mark] should play: [requested], unless play or pause was pressed meanwhile. */
    fun playWhenReadyNow(mark: Long, requested: Boolean): Boolean = playIntent.resolve(mark, requested)

    private fun buildSource(stream: ResolvedStream, rewriterRef: RewriterRef): MediaSource {
        val dataSourceFactory = dataSourceFactoryFor(stream.headers, rewriterRef)
        val metadata = MediaMetadata.Builder()
            .setTitle(stream.title ?: "Tinyscreen")
            .setArtist(stream.subtitle)
            .setArtworkUri(stream.artworkUrl?.let(Uri::parse))
            .setIsPlayable(true)
            .build()
        val liveConfig = MediaItem.LiveConfiguration.Builder()
            // HLS gets its low-latency target from the HOLD-BACK that LiveHoldBack writes into each playlist
            .setTargetOffsetMs(if (lowLatency && stream.kind != StreamKind.Hls) stream.liveTargetOffsetMs else C.TIME_UNSET)
            .setMinPlaybackSpeed(0.97f)
            .setMaxPlaybackSpeed(1.04f)
            .build()
        val item = MediaItem.Builder()
            .setUri(stream.url)
            .setMediaMetadata(metadata)
            .setLiveConfiguration(liveConfig)
            .apply {
                when (stream.kind) {
                    StreamKind.Hls -> setMimeType(MimeTypes.APPLICATION_M3U8)
                    StreamKind.Dash -> setMimeType(MimeTypes.APPLICATION_MPD)
                    StreamKind.Progressive -> Unit
                }
            }
            .build()
        // A live stream rides out a short network gap on what it has buffered
        val loadErrors = if (stream.isLive) LiveLoadErrorPolicy(reportNetworkTrouble) else DefaultLoadErrorHandlingPolicy()
        return when (stream.kind) {
            StreamKind.Hls -> HlsMediaSource.Factory(dataSourceFactory)
                .setLoadErrorHandlingPolicy(loadErrors)
                .setAllowChunklessPreparation(true)
                .setPlaylistTrackerFactory { factory, policy, parserFactory, cmcd, executor ->
                    DefaultHlsPlaylistTracker(
                        factory, policy, parserFactory, cmcd,
                        // Swapping between Twitch backup playlists can briefly repeat one; elsewhere
                        // a frozen playlist should be retried promptly
                        if (adFilterFor(stream) != null) 10.0 else DefaultHlsPlaylistTracker.DEFAULT_PLAYLIST_STUCK_TARGET_DURATION_COEFFICIENT,
                        executor,
                    )
                }
                .createMediaSource(item)

            StreamKind.Dash -> DashMediaSource.Factory(dataSourceFactory).setLoadErrorHandlingPolicy(loadErrors).createMediaSource(item)
            StreamKind.Progressive -> {
                val video = ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(item)
                val audio = stream.audioUrl?.let {
                    ProgressiveMediaSource.Factory(dataSourceFactory)
                        .createMediaSource(MediaItem.fromUri(it))
                }
                if (audio != null) MergingMediaSource(true, video, audio) else video
            }
        }
    }

    private fun recover(error: PlaybackException) {
        val stream = _current.value ?: return
        retryJob?.cancel()
        if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW && stream.isLive && !behindLiveRetried) {
            // Falling behind the live window isn't a failure: back to the live edge straight away
            behindLiveRetried = true
            player.seekToDefaultPosition()
            player.prepare()
            return
        }
        val network = isNetworkError(error)
        if (isTimeout(error) && online.value) reportNetworkTrouble()
        if (network && !online.value) {
            _recovery.value = Recovery.WaitingForNetwork
            retryJob = scope.launch {
                // Some networks never pass Android's internet check; try now and then anyway
                withTimeoutOrNull(60_000) { online.first { it } }
                // Back online: start the backoff over rather than waiting out the dead zone's
                retries = 0
                retry(stream, error)
            }
            return
        }
        // Live streams keep trying through a dead zone; permanent 4xx errors and VODs get a bounded number of attempts
        val permanentClientError = isPermanentClientHttpError(error)
        if ((!(network && stream.isLive) || permanentClientError) && retries >= MAX_RETRIES) {
            _recovery.value = Recovery.GaveUp
            return
        }
        retries++
        // Another platform only for the platform's own trouble: Android can call a network online
        // through a dead zone, where nothing connects. Its servers answering a refresh while the
        // stream still can't connect counts as the platform's.
        if (stream.isLive && online.value && retries >= 3 && (!isConnectionFailure(error) || refreshAnswered)) {
            _liveSourceFailures.tryEmit(stream)
        }
        _recovery.value = Recovery.Retrying
        val wait = if (stream.isLive) liveRetryDelayMs(retries) else 1_000L * retries
        retryJob = scope.launch {
            // Go straight away if the network drops and comes back, or moves to another, in the meantime
            withTimeoutOrNull(wait) { merge(networkSwitches, networkBack()).first() }
            retry(stream, error)
        }
    }

    /** Emits once the network has gone and come back. */
    private fun networkBack(): Flow<Unit> = flow {
        online.first { !it }
        online.first { it }
        emit(Unit)
    }

    private suspend fun retry(stream: ResolvedStream, error: PlaybackException) {
        if (_current.value !== stream) return
        val stuck = error.cause is HlsPlaylistTracker.PlaylistStuckException
        val httpError = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        // Tokens expire (Twitch after 20 minutes, Kick after 10), and a long outage can outlive them
        if ((httpError || stuck || retries > 2) && stream.refresh != null) {
            val fresh = try {
                withContext(Dispatchers.IO) { stream.refresh.invoke() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: StreamOfflineException) {
                _recovery.value = Recovery.Offline
                return
            } catch (e: Exception) {
                Log.w(TAG, "refresh failed: ${e.message}")
                null
            }
            // Another stream may have started while the refresh ran
            if (_current.value !== stream) return
            if (fresh != null) {
                val keep = retries
                val position = player.currentPosition
                val titled = fresh.copy(title = fresh.title ?: stream.title)
                // Paused (or stopped by the sleep timer) stays that way
                play(if (fresh.isLive) titled else titled.copy(startPositionMs = position), player.playWhenReady, keepQuality = true)
                retries = keep
                refreshAnswered = true
                _recovery.value = Recovery.Retrying
                return
            }
        }
        // Back at the live edge after an outage, and paused stays paused
        if (stream.isLive) player.seekToDefaultPosition()
        player.prepare()
    }

    private fun isPermanentClientHttpError(error: PlaybackException): Boolean {
        val cause = error.cause as? HttpDataSource.InvalidResponseCodeException ?: return false
        return cause.responseCode in 400..499 && cause.responseCode != 408 && cause.responseCode != 429
    }

    private fun isNetworkError(error: PlaybackException): Boolean = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
        PlaybackException.ERROR_CODE_TIMEOUT,
        PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW,
        -> true
        else -> false
    }

    /** Play from the controls, picking up again after the sleep timer stopped playback. */
    fun resume() {
        when (player.playbackState) {
            Player.STATE_IDLE -> {
                if (_current.value?.isLive == true) player.seekToDefaultPosition()
                player.prepare()
            }
            Player.STATE_ENDED -> player.seekToDefaultPosition()
            else -> Unit
        }
        player.play()
    }

    // --- Quality ---

    private fun videoQualities(tracks: Tracks): List<QualityOption> {
        val options = mutableListOf<Pair<QualityOption, String?>>()
        tracks.groups.forEach { group ->
            if (group.type != C.TRACK_TYPE_VIDEO) return@forEach
            for (i in 0 until group.length) {
                if (!group.isTrackSupported(i)) continue
                val f = group.getTrackFormat(i)
                options += QualityOption(qualityLabel(f), f.height, f.bitrate, group.mediaTrackGroup, i, f.frameRate.coerceAtLeast(0f)) to f.sampleMimeType
            }
        }
        // YouTube lists VP9 1440p and 2160p beside H.264: one entry per resolution in the codec that
        // plays now, and the codec named where only another has it, since picking that switches codec
        val playing = player.videoFormat?.sampleMimeType ?: MimeTypes.VIDEO_H264
        val mixed = options.any { it.second == playing } && options.any { it.second != playing }
        return options.groupBy { it.first.label }
            .map { (label, same) ->
                same.firstOrNull { it.second == playing }?.first
                    ?: same.first().let { (option, mime) -> if (mixed) option.copy(label = "$label · ${codecName(mime)}") else option }
            }
            .sortedWith(compareByDescending<QualityOption> { it.height }.thenByDescending { it.bitrate })
    }

    private fun codecName(mime: String?): String = when (mime) {
        MimeTypes.VIDEO_VP9 -> "VP9"
        MimeTypes.VIDEO_AV1 -> "AV1"
        MimeTypes.VIDEO_H265 -> "HEVC"
        MimeTypes.VIDEO_H264 -> "H.264"
        else -> mime?.substringAfter('/')?.uppercase() ?: "other codec"
    }

    private fun qualityLabel(f: Format): String {
        val h = if (f.height > 0) f.height else return f.label ?: "${f.bitrate / 1000} kbps"
        val fps = if (f.frameRate > 0) f.frameRate.toInt() else 0
        return if (fps >= 50) "${h}p$fps" else "${h}p"
    }

    /** The label of the rendition playing now, e.g. "1080p60". */
    fun playingQualityLabel(): String? = player.videoFormat?.takeIf { it.height > 0 }?.let(::qualityLabel)

    /** A pick from the quality menu (null is Auto). It holds until the next stream. */
    fun selectQuality(option: QualityOption?) {
        qualityPickedByHand = true
        if (option == null) {
            applyQuality(Quality.AUTO)
            _selectedQuality.value = null
        } else {
            overrideVideo(option)
        }
        val pick = if (option == null) Quality.AUTO else option.height.takeIf { it > 0 }?.toString()
        if (pick != null) _qualityPicks.tryEmit(pick)
    }

    private fun overrideVideo(option: QualityOption) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
            .addOverride(TrackSelectionOverride(option.group, option.trackIndex))
            .build()
        _audioOnly.value = false
        _selectedQuality.value = option
    }

    /**
     * Caps video at [picked]'s size, best within it, so a new master's first rendition is already
     * close to the pick; the override (which the cap doesn't limit) follows once its tracks are known.
     */
    private fun capNear(picked: QualityOption) {
        if (picked.height <= 0) return
        val maxSide = picked.height * 16 / 9 + 2
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setMaxVideoSize(maxSide, maxSide)
            .setMaxVideoBitrate(Int.MAX_VALUE)
            .setForceHighestSupportedBitrate(true)
            .build()
    }

    /**
     * A rendition picked by hand names a track of the master it came from, which a refresh or an
     * upgrade replaces: pick the nearest rendition of the new one, so the chip, the menu and what
     * plays agree. Auto and the other preferences don't name a track and carry over by themselves.
     */
    private fun reapplyHandPick(tracks: Tracks, options: List<QualityOption>) {
        val picked = _selectedQuality.value ?: return
        if (options.isEmpty() || tracks.groups.any { it.mediaTrackGroup == picked.group }) return
        nearestQuality(options, picked)?.let(::overrideVideo)
    }

    /** The [Quality] new streams start at, from the Wi-Fi or mobile setting. */
    fun setDefaultQuality(pref: String) {
        defaultQuality = pref
        if (!qualityPickedByHand) applyQuality(pref)
    }

    private fun applyQuality(pref: String) {
        val audio = pref == Quality.AUDIO
        // Kick and Twitch mux audio into every rendition, so turning video off still downloads
        // whichever one was playing. Audio only plays the smallest rendition instead (hidden); a
        // progressive file with its own audio track can stop loading video altogether.
        val stopVideo = audio && _current.value?.kind == StreamKind.Progressive
        // A box rather than a height, so portrait streams are capped like landscape ones. The slack
        // lets 854×480 through a 480p cap.
        val maxSide = pref.toIntOrNull()?.let { it * 16 / 9 + 2 } ?: Int.MAX_VALUE
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .setMaxVideoSize(maxSide, maxSide)
            // No rendition fits a 1 bps cap, so the selector falls back to the smallest one
            .setMaxVideoBitrate(if (audio) 1 else Int.MAX_VALUE)
            // Anything but Auto plays the best rendition within the cap instead of adapting
            .setForceHighestSupportedBitrate(pref != Quality.AUTO && !audio)
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, stopVideo)
            .build()
        _audioOnly.value = audio
        _activeQuality.value = pref
    }

    /** The audio-only switch, which counts as a quality pick. Turning it off goes back to Auto. */
    fun setAudioOnly(enabled: Boolean) {
        val pref = if (enabled) Quality.AUDIO else Quality.AUTO
        qualityPickedByHand = true
        _selectedQuality.value = null
        applyQuality(pref)
        _qualityPicks.tryEmit(pref)
    }

    // --- Sleep timer ---

    private val _sleepTimerEndsAt = MutableStateFlow<Long?>(null)
    val sleepTimerEndsAt: StateFlow<Long?> = _sleepTimerEndsAt.asStateFlow()

    /** The running timer's length, 0 when off. */
    private val _sleepTimerMinutes = MutableStateFlow(0)
    val sleepTimerMinutes: StateFlow<Int> = _sleepTimerMinutes.asStateFlow()
    private var sleepJob: Job? = null

    fun setSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        if (minutes <= 0) {
            _sleepTimerEndsAt.value = null
            _sleepTimerMinutes.value = 0
            return
        }
        val endsAt = System.currentTimeMillis() + minutes * 60_000L
        _sleepTimerEndsAt.value = endsAt
        _sleepTimerMinutes.value = minutes
        sleepJob = scope.launch {
            delay(minutes * 60_000L)
            // Stop rather than pause: a paused live stream keeps reloading its playlist all night,
            // and the media notification goes away. Play (resume()) picks up at the live edge.
            retryJob?.cancel()
            upgradeJob?.cancel()
            pause()
            player.stop()
            _sleepTimerEndsAt.value = null
            _sleepTimerMinutes.value = 0
            // Web players and TTS clips aren't this player: they stop on the signal
            _stopAllPlayback.tryEmit(Unit)
        }
    }

    // --- Live & seek helpers ---

    fun goLive() {
        player.seekToDefaultPosition()
        resume()
    }

    /** Seeks relative to the current position by [deltaMs], clamped to the playable duration. */
    fun seekBy(deltaMs: Long) {
        if (!player.isCurrentMediaItemSeekable) return
        val duration = player.duration
        val maxPos = if (duration != C.TIME_UNSET && duration > 0) duration else Long.MAX_VALUE
        val target = (player.currentPosition + deltaMs).coerceIn(0L, maxPos)
        player.seekTo(target)
    }

    private companion object {
        const val TAG = "PlayerHolder"
        const val MAX_RETRIES = 6
        const val GAP_STALL_MS = 6_000L
        const val GAP_AHEAD_MS = 4_000L
        val AUDIO_ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
    }
}

/**
 * Seeks back and forward by [seekStepMs] and advertises that step to media controllers. ExoPlayer's
 * own increments are fixed when it is built.
 */
@OptIn(UnstableApi::class)
class SeekStepPlayer(player: Player) : ForwardingPlayer(player) {
    private val listeners = java.util.concurrent.CopyOnWriteArraySet<Player.Listener>()

    var seekStepMs: Long = 10_000L
        set(value) {
            val step = value.coerceAtLeast(1_000L)
            if (field == step) return
            field = step
            listeners.forEach {
                it.onSeekBackIncrementChanged(step)
                it.onSeekForwardIncrementChanged(step)
            }
        }

    override fun addListener(listener: Player.Listener) {
        super.addListener(listener)
        listeners += listener
    }

    override fun removeListener(listener: Player.Listener) {
        super.removeListener(listener)
        listeners -= listener
    }

    override fun getSeekBackIncrement(): Long = seekStepMs

    override fun getSeekForwardIncrement(): Long = seekStepMs

    override fun seekBack() = seekByStep(-seekStepMs)

    override fun seekForward() = seekByStep(seekStepMs)

    private fun seekByStep(offsetMs: Long) {
        var target = currentPosition + offsetMs
        val duration = duration
        if (duration != C.TIME_UNSET) target = target.coerceAtMost(duration)
        seekTo(target.coerceAtLeast(0L))
    }
}
