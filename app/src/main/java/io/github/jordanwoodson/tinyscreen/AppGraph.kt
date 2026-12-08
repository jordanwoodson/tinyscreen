package io.github.jordanwoodson.tinyscreen

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import io.github.jordanwoodson.tinyscreen.chat.ChatAssets
import io.github.jordanwoodson.tinyscreen.chat.ChatNotifications
import io.github.jordanwoodson.tinyscreen.chat.ChatRepository
import io.github.jordanwoodson.tinyscreen.net.NetworkMonitor
import io.github.jordanwoodson.tinyscreen.player.PlayerHolder
import io.github.jordanwoodson.tinyscreen.player.TtsAudioPlayer
import io.github.jordanwoodson.tinyscreen.settings.SettingsRepository
import io.github.jordanwoodson.tinyscreen.stream.LiveRepository
import io.github.jordanwoodson.tinyscreen.stream.resolvers.buildStreamResolvers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Hand-rolled dependency graph; everything here lives as long as the process. */
class AppGraph(val app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val settings = SettingsRepository(app, scope)
    private val playerLazy = lazy {
        PlayerHolder(app, scope, network.online, network.switches) {
            scope.launch(Dispatchers.IO) { network.reportNotWorking() }
        }.also(::observePlayer)
    }
    val player: PlayerHolder by playerLazy
    private val ttsLazy = lazy { TtsAudioPlayer(app) }
    val ttsPlayer: TtsAudioPlayer by ttsLazy
    private val liveLazy = lazy {
        LiveRepository(app, scope) { info ->
            chatNotifications.onSocketStreamInfo(info)
            io.github.jordanwoodson.tinyscreen.widget.TinyscreenWidget.onStreamInfo(app, info)
        }
    }
    val live: LiveRepository by liveLazy
    /** Not lazy: it tags every connection with its network from the start, so a switch can close the ones left behind. */
    val network = NetworkMonitor(app)
    val chatAssets by lazy { ChatAssets(app) }
    private val chatLazy: Lazy<ChatRepository> = lazy {
        ChatRepository(app, scope, settings, chatAssets) { chatNotifications.clearAccount() }.also(::observeChat)
    }
    val chat: ChatRepository by chatLazy
    val chatNotifications: ChatNotifications by lazy { ChatNotifications(app, scope, settings, chatLazy) }
    val resolvers by lazy { buildStreamResolvers() }

    @Volatile var inForeground = false
        private set

    private var idleJob: Job? = null
    private var pausedSockets = false

    private var notificationReplies = 0
    private var releaseReplySocket = false
    private val playing get() = playerLazy.isInitialized() && playerLazy.value.player.isPlaying

    /** On the main dispatcher, borrow native chat through the acknowledgment, including overlapping replies. */
    internal suspend fun <T> withReplyConnection(block: suspend (ChatRepository) -> T): T {
        val repository = chat
        if (notificationReplies++ == 0) releaseReplySocket = !repository.connectionWanted
        try {
            repository.start()
            return block(repository)
        } finally {
            if (--notificationReplies == 0 && releaseReplySocket) {
                if ((!inForeground || settings.settings.value.webChat) && !playing) repository.stop()
                else if (!inForeground) armIdleCheck()
            }
        }
    }

    init {
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                inForeground = true
                idleJob?.cancel()
                // Whisper and mention notifications, from the socket or a background check once it idles
                chatNotifications.start()
                if (pausedSockets) {
                    pausedSockets = false
                    if (liveLazy.isInitialized()) liveLazy.value.start()
                    if (chatLazy.isInitialized() && !settings.settings.value.webChat) chatLazy.value.start()
                }
            }

            override fun onStop(owner: LifecycleOwner) {
                inForeground = false
                armIdleCheck()
            }
        })
    }

    private fun observePlayer(p: PlayerHolder) {
        // The sleep timer stops TTS clips with everything else
        scope.launch {
            p.stopAllPlayback.collect { if (ttsLazy.isInitialized()) ttsLazy.value.stop() }
        }
        // Playback that stops in the background (paused, sleep timer) starts the countdown again
        scope.launch {
            p.isPlaying.collect { playing -> if (!playing && !inForeground) armIdleCheck() }
        }
        scope.launch {
            settings.settings.map { it.mixWithOtherApps }.distinctUntilChanged().collect { p.mixWithOtherApps = it }
        }
        scope.launch {
            settings.settings.map { it.playerControls.audioBoostDb }.distinctUntilChanged().collect { p.setAudioBoostDb(it) }
        }
        scope.launch {
            settings.settings.map { it.playerControls.sanitized().seekStepSeconds }.distinctUntilChanged()
                .collect { p.sessionPlayer.seekStepMs = it * 1_000L }
        }
        // Streams start at the Wi-Fi or mobile quality; with "Remember my choice", a pick from the
        // player menu becomes the new default for the network it was made on.
        scope.launch {
            combine(settings.settings, network.metered) { s, metered -> if (metered) s.qualityMobile else s.qualityWifi }
                .distinctUntilChanged()
                .collect { p.setDefaultQuality(it) }
        }
        scope.launch {
            p.qualityPicks.collect { pick ->
                if (!settings.settings.value.rememberQuality) return@collect
                val metered = network.metered.value
                settings.update { if (metered) it.copy(qualityMobile = pick) else it.copy(qualityWifi = pick) }
            }
        }
    }

    private fun observeChat(c: ChatRepository) {
        chatNotifications.start()
        chatNotifications.observeChat(c)
        // Back online after a dead zone: reconnect chat now rather than after up to a minute of backoff
        scope.launch {
            var wasOnline = network.online.value
            network.online.collect { online ->
                if (online && !wasOnline) c.onNetworkRestored()
                wasOnline = online
            }
        }
        // On another network the old socket is closed: connect again now, not after a backoff
        scope.launch { network.switches.collect { c.onNetworkRestored() } }
    }

    /**
     * Keep sockets while something is playing (PiP / background audio); otherwise drop them after a
     * couple of minutes to save battery.
     */
    private fun armIdleCheck() {
        idleJob?.cancel()
        idleJob = scope.launch {
            delay(120_000)
            if (!inForeground && !playing) {
                pausedSockets = true
                if (notificationReplies > 0) releaseReplySocket = true
                else if (chatLazy.isInitialized()) chatLazy.value.stop()
                if (liveLazy.isInitialized()) liveLazy.value.stop()
            }
        }
    }
}
