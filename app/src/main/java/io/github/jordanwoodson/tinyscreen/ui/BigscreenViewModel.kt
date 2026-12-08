package io.github.jordanwoodson.tinyscreen.ui

import android.app.Application
import android.os.Bundle
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.Player
import io.github.jordanwoodson.tinyscreen.TinyscreenApp
import io.github.jordanwoodson.tinyscreen.player.ContinueWatching
import io.github.jordanwoodson.tinyscreen.player.PlaybackCheckpoint
import io.github.jordanwoodson.tinyscreen.player.RecentVod
import io.github.jordanwoodson.tinyscreen.player.Recovery
import io.github.jordanwoodson.tinyscreen.player.ResolvedStream
import io.github.jordanwoodson.tinyscreen.player.SponsorBlock
import io.github.jordanwoodson.tinyscreen.player.SponsorSkips
import io.github.jordanwoodson.tinyscreen.player.SponsorSegment
import io.github.jordanwoodson.tinyscreen.player.StreamKind
import io.github.jordanwoodson.tinyscreen.player.VodBookmark
import io.github.jordanwoodson.tinyscreen.player.VodBookmarks
import io.github.jordanwoodson.tinyscreen.settings.PlatformPreference
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.stream.Hosting
import io.github.jordanwoodson.tinyscreen.stream.LinkParser
import io.github.jordanwoodson.tinyscreen.stream.StreamEntry
import io.github.jordanwoodson.tinyscreen.stream.TopEmbed
import io.github.jordanwoodson.tinyscreen.stream.liveEmbed
import io.github.jordanwoodson.tinyscreen.stream.playableEntries
import io.github.jordanwoodson.tinyscreen.stream.resolvers.RumbleResolver
import io.github.jordanwoodson.tinyscreen.stream.resolvers.StreamOfflineException
import io.github.jordanwoodson.tinyscreen.web.WebMediaState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the stream panel is showing, following the bigscreen page's priority rules. */
sealed interface Content {
    val embed: Embed?

    data class Embedded(override val embed: Embed, val meta: TopEmbed?) : Content
    data class Host(val hosting: Hosting, override val embed: Embed) : Content
    data class Live(val entry: StreamEntry, val allLive: List<StreamEntry>, override val embed: Embed) : Content {
        val premiere get() = entry.type == "premiere"
    }
    data object Offline : Content {
        override val embed: Embed? = null
    }
}

sealed interface Playback {
    data object Idle : Playback
    data class Resolving(val embed: Embed, val restore: PlaybackCheckpoint? = null) : Playback
    data class Native(val embed: Embed, val stream: ResolvedStream) : Playback
    data class Web(val embed: Embed, val url: String, val note: String? = null, val generation: Long = 0, val restore: PlaybackCheckpoint? = null) : Playback
    data class Failed(val embed: Embed, val message: String) : Playback
}

internal fun Playback.pendingCheckpoint(embed: Embed?): PlaybackCheckpoint? = when (this) {
    is Playback.Resolving -> restore?.takeIf { this.embed == embed }
    is Playback.Web -> restore?.takeIf { this.embed == embed }
    else -> null
}

internal fun Bundle.restoreVodCheckpoint(recent: List<RecentVod>): Pair<String, PlaybackCheckpoint>? {
    val hash = getString("embed") ?: return null
    val embed = Embed.fromHash(hash)
    val history = recent.firstOrNull { embed?.matches(it.platform, it.id) == true }
    val position = if (history != null && history.updatedAtMs > getLong("savedAtMs")) history.positionMs else getLong("position")
    return hash to PlaybackCheckpoint(position, getBoolean("playing", true))
}

internal fun sponsorVideoIds(playback: Flow<Playback>, enabled: Flow<Boolean>): Flow<String?> =
    combine(playback, enabled) { playing, on ->
        (playing as? Playback.Native)?.takeIf { on && !it.stream.isLive && it.embed.platform == "youtube" }?.embed?.id
    }.distinctUntilChanged()

internal fun Playback.Native.canFallBackToWeb(recovery: Recovery): Boolean =
    recovery == Recovery.GaveUp && !stream.isLive && embed.webEmbedUrl() != null

data class SecondaryPlayback(val embed: Embed, val restore: PlaybackCheckpoint? = null) {
    companion object {
        fun fromMain(embed: Embed, checkpoint: PlaybackCheckpoint?): SecondaryPlayback {
            val timed = checkpoint?.positionMs?.let { embed.copy(startSeconds = (it.coerceAtLeast(0) / 1000).toInt()) }
            return SecondaryPlayback(timed ?: embed, checkpoint)
        }
    }
}

/** Stable identity and time captured before the viewer starts typing a bookmark label. */
data class BookmarkMoment(val platform: String, val id: String, val title: String, val positionMs: Long) : java.io.Serializable {
    fun save(store: VodBookmarks, note: String) = store.add(Embed(platform, id), title, positionMs, note)
}

/**
 * [saved] survives Android closing the app in the background, so coming back reopens the embed (and
 * VOD position) you were watching rather than Destiny's stream.
 */
class BigscreenViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    private val graph = (app as TinyscreenApp).graph
    private val live = graph.live
    val settings = graph.settings.settings
    val player = graph.player

    private val history = ContinueWatching(app)
    val recentVods = history.recent
    private val bookmarkStore = VodBookmarks(app)
    val vodBookmarks = bookmarkStore.bookmarks
    private var historyClearedFor: Embed? = null
    private val historyListener = object : Player.Listener {
        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            sponsorSkips.leaveSegmentIfNeeded(newPosition.positionMs)
        }
        override fun onIsPlayingChanged(isPlaying: Boolean) { if (!isPlaying) savePosition() }
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) savePosition()
        }
    }

    private val _hashEmbed = MutableStateFlow(savedEmbed())
    val hashEmbed: StateFlow<Embed?> = _hashEmbed.asStateFlow()

    /** In-session embed navigation history (null represents Destiny's main stream). */
    private val backStack = ArrayDeque<Embed?>()
    private val forwardStack = ArrayDeque<Embed?>()
    private val _canGoBack = MutableStateFlow(false)
    val canGoBack: StateFlow<Boolean> = _canGoBack.asStateFlow()
    private val _canGoForward = MutableStateFlow(false)
    val canGoForward: StateFlow<Boolean> = _canGoForward.asStateFlow()

    /** Optional second stream shown in unfolded dual-stream mode. */
    private val _secondaryPlayback = MutableStateFlow<SecondaryPlayback?>(null)
    val secondaryPlayback: StateFlow<SecondaryPlayback?> = _secondaryPlayback.asStateFlow()
    private val _secondaryTitle = MutableStateFlow<String?>(null)
    /** The second stream's title, when the list it came from (or the main player) knew it. */
    val secondaryTitle: StateFlow<String?> = _secondaryTitle.asStateFlow()
    private var secondaryBanWatch: Job? = null

    /** SponsorBlock segments for the active YouTube VOD and the latest auto-skip (for Undo). */
    data class SkippedSponsor(val segment: SponsorSegment, val fromMs: Long)
    private var sponsorSkips = SponsorSkips(emptyList())
    private var sponsorVideo: String? = null
    private val _skippedSponsor = MutableStateFlow<SkippedSponsor?>(null)
    val skippedSponsor: StateFlow<SkippedSponsor?> = _skippedSponsor.asStateFlow()

    /** Platform chosen for Destiny's own stream this session (Change Platform). */
    private val _currentPlatform = MutableStateFlow(saved.get<String>(KEY_PLATFORM))

    /** Embeds the user flipped to the web player (or back) by hand. */
    private val _forceWeb = MutableStateFlow(saved.get<ArrayList<String>>(KEY_FORCE_WEB)?.toSet() ?: emptySet())

    /** Where the VOD was when Android closed the app, for when that embed loads again. */
    private var resumeAfterRestore: Pair<String, PlaybackCheckpoint>? = saved.get<Bundle>(KEY_RESUME)?.restoreVodCheckpoint(recentVods.value)

    val streamInfo = live.streamInfo
    val embeds = live.embeds
    val latestVod = live.latestVod
    val vods = live.vods
    val videos = live.videos

    private val failedAutoEmbeds = MutableStateFlow(emptySet<Embed>())
    private var linkJob: Job? = null
    private var audioOnlyOnNextLoad = false
    private var webGeneration = 0L
    private val _webMedia = MutableStateFlow<WebMediaState?>(null)
    val webMediaState = _webMedia.asStateFlow()
    private val webMedia get() = _webMedia.value
    private val _webVod = MutableStateFlow(false)
    val webVod = _webVod.asStateFlow()

    val content: StateFlow<Content> = combine(
        _hashEmbed, live.streamInfo, live.hosting, live.embeds, combine(_currentPlatform, settings, failedAutoEmbeds) { a, b, c -> Triple(a, b, c) },
    ) { hash, info, hosting, embeds, (current, s, failed) ->
        val streams = info.playableEntries()
        when {
            hash != null -> Content.Embedded(hash, embeds.firstOrNull { hash.matches(it.platform, it.mediaItem?.identifier?.mediaId ?: it.id) })
            streams.isEmpty() && !hosting?.id.isNullOrBlank() && hosting.platform != null ->
                Content.Host(hosting, Embed(hosting.platform, hosting.id))
            streams.isNotEmpty() -> {
                val entry = selectLive(streams, current, s.preferredPlatform, failed)
                Content.Live(entry, streams, entry.liveEmbed()!!)
            }
            else -> Content.Offline
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Content.Offline)

    val blockedReason: StateFlow<String?> = combine(content, live.banned) { c, _ ->
        c.embed?.let { live.bannedReason(it.platform, it.displayId) ?: live.bannedReason(it.platform, it.id) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _playback = MutableStateFlow<Playback>(Playback.Idle)
    val playback: StateFlow<Playback> = _playback.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private var resolveJob: Job? = null

    init {
        player.player.addListener(historyListener)
        viewModelScope.launch {
            sponsorVideoIds(_playback, settings.map { it.sponsorBlock }).collectLatest { video ->
                sponsorVideo = video
                sponsorSkips = SponsorSkips(emptyList())
                _skippedSponsor.value = null
                if (video != null) sponsorSkips = SponsorSkips(SponsorBlock.segmentsFor(video))
            }
        }
        viewModelScope.launch {
            combine(player.isPlaying, _playback) { playing, playback ->
                playing && playback is Playback.Native && !playback.stream.isLive
            }.distinctUntilChanged().collectLatest { recording ->
                if (recording) {
                    var ticks = 0
                    while (true) {
                        delay(1_000)
                        checkSponsorSkip()
                        if (++ticks >= 10) {
                            ticks = 0
                            savePosition()
                        }
                    }
                }
            }
        }
        saved.setSavedStateProvider(KEY_RESUME) {
            savePosition()
            val embed = content.value.embed
            val checkpoint = checkpointToLoad(embed)
            if (embed == null || checkpoint?.positionMs == null) Bundle() else Bundle().apply {
                putString("embed", embed.hash)
                putLong("position", checkpoint.positionMs)
                putBoolean("playing", checkpoint.playWhenReady)
                putLong("savedAtMs", System.currentTimeMillis())
            }
        }
        live.start()
        viewModelScope.launch {
            player.liveSourceFailures.collect { source ->
                if (source === player.current.value) (_playback.value as? Playback.Native)?.let { tryNextLive(it.embed) }
            }
        }
        viewModelScope.launch {
            live.streamInfo.collect { info ->
                val available = info.live.mapNotNull { it.liveEmbed() }.toSet()
                failedAutoEmbeds.value = failedAutoEmbeds.value.intersect(available)
            }
        }
        viewModelScope.launch {
            player.recovery.collect { state ->
                if (state == Recovery.GaveUp || state == Recovery.Offline) {
                    val playing = _playback.value as? Playback.Native ?: return@collect
                    if (playing.embed == content.value.embed && !tryNextLive(playing.embed) &&
                        playing.canFallBackToWeb(state) && blockedReason.value == null
                    ) load(playing.embed, native = false)
                }
            }
        }
        // Reload the player only when what should play actually changes
        viewModelScope.launch {
            combine(
                content.map { it.embed }.distinctUntilChanged(),
                blockedReason.map { it != null }.distinctUntilChanged(),
                settings.map { it.nativePlayer }.distinctUntilChanged(),
                _forceWeb,
            ) { embed, blocked, native, forced -> Triple(embed, blocked, native && embed?.hash !in forced) }
                .distinctUntilChanged()
                .collect { (embed, blocked, native) ->
                    live.reportWatching(if (blocked) null else embed)
                    graph.chat.currentEmbed = embed
                    load(embed?.takeUnless { blocked }, native)
                }
        }
        viewModelScope.launch {
            settings.map { it.lowLatency }.distinctUntilChanged().collect { player.lowLatency = it }
        }
        viewModelScope.launch {
            // "Block ads" off plays Twitch playlists untouched
            settings.map { it.adblock }.distinctUntilChanged().collect { player.blockAds = it }
        }
        viewModelScope.launch {
            // Changing Preferred platform in Settings clears any session-only Change Platform pick
            val initial = graph.settings.current().preferredPlatform
            settings.map { it.preferredPlatform }.distinctUntilChanged()
                .dropWhile { it != initial }
                .drop(1)
                .collect {
                    _currentPlatform.value = null
                    saved[KEY_PLATFORM] = null
                }
        }
    }

    private fun tryNextLive(embed: Embed): Boolean {
        val showing = content.value as? Content.Live ?: return false
        if (showing.embed != embed || settings.value.preferredPlatform != PlatformPreference.Auto) return false
        val failed = failedAutoEmbeds.value + embed
        if (showing.allLive.none { it.liveEmbed() !in failed }) return false
        failedAutoEmbeds.value = failed
        return true
    }

    /** Preserve the active transport state when a retry or player switch replaces the source. */
    private fun load(embed: Embed?, native: Boolean) {
        val transport = checkpointToLoad(embed)
        savePosition()
        if (historyClearedFor != embed) historyClearedFor = null
        resolveJob?.cancel()
        val resumeAtMs = transport?.positionMs ?: C.TIME_UNSET
        val playWhenReady = transport?.playWhenReady ?: true
        // A pause while the stream resolves (notification, sleep timer, leaving the app) wins over this
        val playMark = player.playIntentMark()
        if (embed == null) {
            player.stop()
            _playback.value = Playback.Idle
            return
        }
        val web = embed.webEmbedUrl()
        val webRestore = transport ?: embed.startSeconds?.let { PlaybackCheckpoint(it * 1000L, true) }
        if (!native && web != null) {
            player.stop()
            resumeAfterRestore = null
            _playback.value = Playback.Web(embed, web, generation = ++webGeneration, restore = webRestore)
            return
        }
        val resolving = Playback.Resolving(embed, transport)
        val previousEmbed = (_playback.value as? Playback.Native)?.embed
        if (previousEmbed != null && !previousEmbed.matches(embed.platform, embed.id)) {
            player.stop()
        }
        _playback.value = resolving
        resolveJob = viewModelScope.launch {
            val result = try {
                val entry = (content.value as? Content.Live)?.takeIf { it.embed == embed }?.entry
                val manifest = entry?.id?.takeIf { embed.platform == "kick" && it.startsWith("https://") }
                val stream = if (manifest == null) graph.resolvers.resolve(embed) else ResolvedStream(
                    url = manifest, kind = StreamKind.Hls, isLive = true, title = entry.statusText,
                    subtitle = "${embed.id} · Kick", artworkUrl = entry.preview,
                    refresh = { requireNotNull(graph.resolvers.resolve(embed)) },
                )
                Result.success(stream)
            } catch (e: CancellationException) {
                // Superseded by another stream: it owns the player now
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            ensureActive()
            if (_playback.value !== resolving) return@launch
            val stream = result.getOrNull()
            when {
                stream != null -> {
                    // The media notification's title, when the platform didn't give one
                    val titled = if (stream.title != null) stream else stream.copy(title = titleFor(embed))
                    val source = if (titled.isLive || resumeAtMs == C.TIME_UNSET) titled else titled.copy(startPositionMs = resumeAtMs)
                    // The same embed again (a reload, the app reopened) keeps a quality picked by hand
                    player.play(source, player.playWhenReadyNow(playMark, playWhenReady), key = embed.copy(startSeconds = null).hash)
                    if (audioOnlyOnNextLoad) {
                        player.setAudioOnly(true)
                        audioOnlyOnNextLoad = false
                    }
                    resumeAfterRestore = null
                    _playback.value = Playback.Native(embed, stream)
                }
                result.isFailure && tryNextLive(embed) -> Unit
                result.exceptionOrNull() is StreamOfflineException -> {
                    // The channel's own page would only show its offline banner
                    player.stop()
                    _playback.value = Playback.Failed(embed, "${embed.displayId} is offline on ${embed.platformName}")
                }
                web != null -> {
                    result.exceptionOrNull()?.let { Log.w(TAG, "native playback failed for ${embed.hash}", it) }
                    player.stop()
                    val note = if (result.isFailure) "Native player couldn't open this stream — using the web player" else null
                    resumeAfterRestore = null
                    _playback.value = Playback.Web(embed, web, note, ++webGeneration, webRestore)
                }
                else -> {
                    player.stop()
                    val reason = if (embed.platform == "kick-clip") "Watch this clip on Kick"
                        else result.exceptionOrNull()?.message ?: "This stream can't be played"
                    _playback.value = Playback.Failed(embed, reason)
                }
            }
        }
    }

    private fun titleFor(embed: Embed): String {
        val c = content.value
        val title = when (c) {
            is Content.Embedded -> c.meta?.metadata?.title ?: c.meta?.metadata?.displayName
            is Content.Host -> c.hosting.title ?: c.hosting.displayName
            is Content.Live -> c.entry.statusText
            Content.Offline -> null
        }
        return title?.takeIf { c.embed == embed && it.isNotBlank() } ?: embed.displayId
    }

    // --- Actions ---

    fun requestAudioOnly() {
        if (_playback.value is Playback.Native) player.setAudioOnly(true) else audioOnlyOnNextLoad = true
    }

    fun setEmbed(embed: Embed?, recordHistory: Boolean = true) {
        linkJob?.cancel()
        val prev = _hashEmbed.value
        if (recordHistory && prev != embed) {
            backStack.addLast(prev)
            while (backStack.size > 20) backStack.removeFirst()
            forwardStack.clear()
            publishNavStacks()
        }
        _hashEmbed.value = embed
        saved[KEY_EMBED_PLATFORM] = embed?.platform
        saved[KEY_EMBED_ID] = embed?.id
        saved[KEY_EMBED_START] = embed?.startSeconds
    }

    fun goBackEmbed() {
        if (backStack.isEmpty()) return
        val prev = backStack.removeLast()
        forwardStack.addLast(_hashEmbed.value)
        publishNavStacks()
        setEmbed(prev, recordHistory = false)
    }

    fun goForwardEmbed() {
        if (forwardStack.isEmpty()) return
        val next = forwardStack.removeLast()
        backStack.addLast(_hashEmbed.value)
        publishNavStacks()
        setEmbed(next, recordHistory = false)
    }

    private fun publishNavStacks() {
        _canGoBack.value = backStack.isNotEmpty()
        _canGoForward.value = forwardStack.isNotEmpty()
    }

    private fun secondaryBlockedReason(embed: Embed): String? =
        live.bannedReason(embed.platform, embed.displayId) ?: live.bannedReason(embed.platform, embed.id)

    /**
     * Puts [embed] in the 2nd slot (null closes it). Something the slot can't play, or that bigscreen
     * blocks, leaves the slot as it was and says why.
     */
    fun setSecondaryEmbed(embed: Embed?, title: String? = null) {
        if (embed != null) {
            if (!embed.canPlayInSecondSlot()) {
                _message.value = "Can't play ${embed.platformName} in the 2nd slot"
                return
            }
            if (secondaryBlockedReason(embed) != null) {
                _message.value = "This content is blocked"
                return
            }
        }
        _secondaryPlayback.value = embed?.let { SecondaryPlayback(it) }
        _secondaryTitle.value = title?.takeIf { embed != null && it.isNotBlank() }
        watchSecondaryBans()
    }

    /** Closes the 2nd slot when what it plays gets blocked, as the main player stops for a blocked embed. */
    private fun watchSecondaryBans() {
        if (secondaryBanWatch != null) return
        secondaryBanWatch = viewModelScope.launch {
            combine(_secondaryPlayback, live.banned) { slot, _ -> slot?.takeIf { secondaryBlockedReason(it.embed) != null } }
                .collect { blocked ->
                    if (blocked != null && _secondaryPlayback.value == blocked) {
                        _secondaryPlayback.value = null
                        _secondaryTitle.value = null
                        _message.value = "The 2nd stream was blocked"
                    }
                }
        }
    }

    fun swapSecondaryEmbed() {
        val secondary = _secondaryPlayback.value ?: return
        // What the main player shows moves to the slot, unless the slot can't play it or it's blocked
        val primary = content.value.embed?.takeIf { it.canPlayInSecondSlot() && blockedReason.value == null }
        val primaryTitle = primary?.let { (_playback.value as? Playback.Native)?.stream?.title ?: titleFor(it) }
        _secondaryPlayback.value = primary?.let { SecondaryPlayback.fromMain(it, checkpointFor(it)) }
        _secondaryTitle.value = primaryTitle?.takeIf { it.isNotBlank() && it != primary?.displayId }
        setEmbed(secondary.embed)
    }

    fun captureBookmark(): BookmarkMoment? {
        val embed = content.value.embed ?: return null
        val position = checkpointFor(embed)?.positionMs ?: return null
        val title = when (val playing = _playback.value) {
            is Playback.Native -> playing.stream.title
            is Playback.Web -> webMedia?.title
            else -> null
        } ?: titleFor(embed)
        return BookmarkMoment(embed.platform, embed.id, title, position)
    }

    fun saveBookmark(moment: BookmarkMoment, note: String) = moment.save(bookmarkStore, note)

    fun removeBookmark(id: String) = bookmarkStore.remove(id)

    fun openBookmark(bookmark: VodBookmark) {
        val embed = bookmark.embed
        val playing = _playback.value
        when {
            playing is Playback.Native && playing.embed.matches(embed.platform, embed.id) -> {
                linkJob?.cancel()
                player.player.seekTo(bookmark.positionMs)
                player.resume()
            }
            playing is Playback.Web && playing.embed == embed && _hashEmbed.value == embed -> {
                linkJob?.cancel()
                _playback.value = playing.copy(
                    generation = ++webGeneration, restore = PlaybackCheckpoint(bookmark.positionMs, true), note = null,
                )
            }
            else -> setEmbed(embed)
        }
    }

    private fun checkSponsorSkip() {
        val playback = _playback.value as? Playback.Native ?: return
        if (!settings.value.sponsorBlock || playback.stream.isLive || !playback.embed.matches("youtube", sponsorVideo)) return
        val pos = player.player.currentPosition
        val hit = sponsorSkips.segmentAt(pos) ?: return
        player.player.seekTo(hit.endMs)
        _skippedSponsor.value = SkippedSponsor(hit, pos)
    }

    fun undoSponsorSkip() {
        val skipped = _skippedSponsor.value ?: return
        _skippedSponsor.value = null
        sponsorSkips.undo(skipped.segment)
        player.player.seekTo(skipped.fromMs)
    }

    fun dismissSponsorNotice() {
        _skippedSponsor.value = null
    }

    private fun savedEmbed(): Embed? {
        val platform = saved.get<String>(KEY_EMBED_PLATFORM) ?: return null
        val id = saved.get<String>(KEY_EMBED_ID) ?: return null
        return Embed(platform, id, saved.get<Int>(KEY_EMBED_START))
    }

    private fun setForceWeb(hashes: Set<String>) {
        _forceWeb.value = hashes
        saved[KEY_FORCE_WEB] = ArrayList(hashes)
    }

    /** Opens a link from chat, a share intent or a deep link if it names something playable. */
    fun openLink(link: String): Boolean {
        LinkParser.parse(link)?.let {
            setEmbed(it)
            return true
        }
        val (page, start) = LinkParser.rumblePage(link) ?: return false
        linkJob?.cancel()
        linkJob = viewModelScope.launch {
            try {
                val id = RumbleResolver.embedIdForPage(page)
                ensureActive()
                setEmbed(Embed("rumble", id, start))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ensureActive()
                Log.w(TAG, "no embed for $page", e)
                _message.value = "Couldn't open that Rumble video"
            }
        }
        return true
    }

    fun closeEmbed() = setEmbed(null)

    fun changePlatform() {
        linkJob?.cancel()
        failedAutoEmbeds.value = emptySet()
        val c = content.value as? Content.Live ?: return
        val platforms = c.allLive.mapNotNull { it.platform }
        if (platforms.size < 2) return
        val next = platforms[(platforms.indexOf(c.entry.platform) + 1) % platforms.size]
        _currentPlatform.value = next
        saved[KEY_PLATFORM] = next
    }

    fun togglePlayerType() {
        val embed = content.value.embed ?: return
        val key = embed.hash
        val usingWeb = _playback.value is Playback.Web
        if (settings.value.nativePlayer) {
            if (usingWeb && key !in _forceWeb.value) {
                load(embed, native = true)
                return
            }
            setForceWeb(if (usingWeb) _forceWeb.value - key else _forceWeb.value + key)
        } else {
            graph.settings.launchUpdate(viewModelScope) { it.copy(nativePlayer = true) }
            setForceWeb(_forceWeb.value - key)
        }
    }

    fun reload() {
        val embed = content.value.embed?.takeUnless { blockedReason.value != null }
        val native = _playback.value !is Playback.Web && settings.value.nativePlayer && embed?.hash !in _forceWeb.value
        load(embed, native)
    }

    // A preference change can replace a resolving player or a WebView still waiting for metadata.
    private fun checkpointToLoad(embed: Embed?) = checkpointFor(embed)
        ?: _playback.value.pendingCheckpoint(embed)
        ?: resumeAfterRestore?.takeIf { it.first == embed?.hash }?.second

    private fun checkpointFor(embed: Embed?): PlaybackCheckpoint? = when (val playing = _playback.value) {
        is Playback.Native -> if (playing.embed != embed) null else PlaybackCheckpoint(
            player.player.currentPosition.takeUnless { playing.stream.isLive }, player.player.playWhenReady,
        )
        is Playback.Web -> webMedia?.takeIf { it.generation == playing.generation && embed == playing.embed }?.let {
            PlaybackCheckpoint(it.positionMs.takeUnless { content.value is Content.Live || playing.embed.platform in LIVE_CHANNELS }, it.playing)
        }
        else -> null
    }

    fun onWebMedia(state: WebMediaState?) {
        val previous = webMedia
        _webMedia.value = state
        val web = _playback.value as? Playback.Web
        _webVod.value = web != null && checkpointFor(web.embed)?.positionMs != null
        if (state != null && (previous?.positionMs?.div(10_000) != state.positionMs?.div(10_000) ||
                previous?.playing != state.playing || previous.ended != state.ended || previous.title != state.title)) savePosition()
    }

    fun savePosition() {
        val playback = _playback.value
        val embed = when (playback) {
            is Playback.Native -> playback.embed
            is Playback.Web -> playback.embed
            else -> return
        }
        if (embed == historyClearedFor) return
        val pos = checkpointFor(embed)?.positionMs ?: return
        val native = playback is Playback.Native
        val title = if (native) player.current.value?.title ?: titleFor(embed) else webMedia?.title ?: titleFor(embed)
        val ended = if (native) player.player.playbackState == Player.STATE_ENDED else webMedia?.ended == true
        history.record(embed, title, pos, ended)
    }

    fun resumeVod(vod: RecentVod) {
        val embed = vod.embed
        val active = (_playback.value as? Playback.Native)?.embed
        if (active?.matches(embed.platform, embed.id) == true) {
            linkJob?.cancel()
            player.player.seekTo(vod.positionMs)
            player.resume()
        } else setEmbed(embed)
    }

    fun clearHistory() {
        historyClearedFor = content.value.embed
        history.clear()
    }

    override fun onCleared() {
        savePosition()
        player.player.removeListener(historyListener)
        super.onCleared()
    }

    fun momentUrl(): String? {
        val embed = content.value.embed ?: return null
        val position = checkpointFor(embed)?.positionMs ?: return null
        return embed.copy(startSeconds = (position.coerceAtLeast(0) / 1000).toInt()).bigscreenUrl
    }

    fun consumeMessage() {
        _message.value = null
    }

    companion object {
        private val LIVE_CHANNELS = setOf("kick", "twitch", "angelthump", "linkers")
        private const val TAG = "Bigscreen"
        private const val KEY_EMBED_PLATFORM = "embedPlatform"
        private const val KEY_EMBED_ID = "embedId"
        private const val KEY_EMBED_START = "embedStart"
        private const val KEY_PLATFORM = "platform"
        private const val KEY_FORCE_WEB = "forceWeb"
        private const val KEY_RESUME = "resume"
        internal fun selectLive(streams: List<StreamEntry>, current: String?, pref: PlatformPreference, failed: Set<Embed>): StreamEntry {
            val available = if (pref == PlatformPreference.Auto) streams.filter { it.liveEmbed() !in failed }.ifEmpty { streams } else streams
            val fallback = if (pref == PlatformPreference.Auto) AUTO_ORDER else listOf(pref.name.lowercase())
            val order = listOfNotNull(current) + fallback
            return order.firstNotNullOfOrNull { platform -> available.firstOrNull { it.platform == platform } } ?: available.first()
        }

        /** Automatic choice favours platforms that play natively without ads. */
        val AUTO_ORDER = listOf("kick", "youtube", "twitch", "rumble", "facebook")
    }
}
