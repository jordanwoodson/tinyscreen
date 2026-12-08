package io.github.jordanwoodson.tinyscreen.chat

import android.app.Application
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import io.github.jordanwoodson.tinyscreen.TinyscreenApp
import io.github.jordanwoodson.tinyscreen.net.WebViewCookieJar
import io.github.jordanwoodson.tinyscreen.settings.AppSettings
import io.github.jordanwoodson.tinyscreen.settings.SettingsRepository
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.stream.StreamInfo
import io.github.jordanwoodson.tinyscreen.stream.Times
import io.github.jordanwoodson.tinyscreen.stream.fetchStreamInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/**
 * Whisper and mention notifications while you're away. While the chat socket is up they come
 * straight from it; once it idles (or the process is frozen or killed) a background job checks
 * the unread-whisper count and your recent mentions every few minutes.
 */
class ChatNotifications(
    private val app: Application,
    private val scope: CoroutineScope,
    private val settings: SettingsRepository,
    private val chatLazy: Lazy<ChatRepository>,
) {
    private val notifier by lazy { ChatNotifier(app) }
    private val prefs = app.getSharedPreferences(ChatRepository.PREFS, Context.MODE_PRIVATE)
    private val broadcasts = BroadcastHistory(prefs)
    private val jobs get() = app.getSystemService(JobScheduler::class.java)
    /** Only used to find links in polled mentions; doesn't touch the socket's user list. */
    private val formatter = MessageFormatter(
        emotes = { if (chatLazy.isInitialized()) chatLazy.value.assets.emotes.value else EmoteSet() },
        isConnectedUser = { false },
    )
    private val accountGeneration: Long get() = if (chatLazy.isInitialized()) chatLazy.value.accountGeneration else 0L

    @Volatile private var inForeground = false

    @Volatile var inPip = false
        set(value) {
            val wasPip = field
            field = value
            if (wasPip && !value && inForeground) notifier.clearMentions()
        }
    private val away get() = !inForeground || inPip
    private var started = false
    private var observingChat = false

    fun onDismissed(whisperFrom: String?) {
        if (whisperFrom != null) notifier.clearWhisper(whisperFrom) else notifier.clearMentions()
    }

    @Synchronized
    fun onDirectReplyFinished(account: Long, toNick: String, text: String, state: WhisperState) {
        if (account == accountGeneration) notifier.finishReply(toNick, prefs.getString(ChatRepository.PREF_NICK, null), text, state)
    }

    @Synchronized
    private fun deliver(account: Long, alert: ChatAlert, me: String?) {
        if (!away || account != accountGeneration || prefs.getString(ChatRepository.PREF_NICK, null) != me) return
        notifier.show(alert, me)
        remember(alert)
    }

    fun start() {
        if (started) return
        started = true
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                inForeground = true
                JOB_IDS.forEach { jobs.cancel(it) }
                notifier.clearMentions()
                notifier.clearStreamLive()
            }

            override fun onStop(owner: LifecycleOwner) {
                inForeground = false
                // Only what arrives from now on is news; unread whispers you've already seen aren't
                val now = System.currentTimeMillis()
                prefs.edit { putLong(KEY_AWAY_SINCE, now).putLong(KEY_WHISPERS_SINCE, now).putLong(KEY_MENTIONS_SINCE, now) }
                val s = settings.settings.value
                val wantsChat = (s.notifyWhispers || s.notifyHighlights) && loggedIn()
                if ((wantsChat || s.notifyStreamLive) && notifier.canNotify()) schedule(JOB_IDS[0], FIRST_CHECK_MS)
            }
        })
    }

    fun observeChat(chat: ChatRepository) {
        if (observingChat) return
        observingChat = true
        scope.launch {
            chat.alerts.collect { (account, alert) ->
                deliver(account, alert, chat.me.value?.nick)
            }
        }
        scope.launch {
            chat.visibleConversation.filterNotNull().collect { notifier.clearWhisper(it) }
        }
    }

    @Synchronized
    fun clearAccount() {
        JOB_IDS.forEach { jobs.cancel(it) }
        notifier.clearAccount()
        prefs.edit { remove(KEY_AWAY_SINCE); remove(KEY_WHISPERS_SINCE); remove(KEY_MENTIONS_SINCE) }
    }

    private fun remember(alert: ChatAlert) {
        val key = if (alert is ChatAlert.Whisper) KEY_WHISPERS_SINCE else KEY_MENTIONS_SINCE
        if (alert.timestamp > prefs.getLong(key, 0)) prefs.edit { putLong(key, alert.timestamp) }
    }

    private fun loggedIn(): Boolean {
        if (prefs.getString(ChatRepository.PREF_NICK, null) == null) return false
        val cookies = runCatching { WebViewCookieJar.cookieHeader("https://www.destiny.gg") }.getOrNull().orEmpty()
        return cookies.contains("sid=") || cookies.contains("rememberme=")
    }

    private fun schedule(id: Int, delayMs: Long) {
        val job = JobInfo.Builder(id, ComponentName(app, ChatPollJob::class.java))
            .setMinimumLatency(delayMs)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .build()
        runCatching { jobs.schedule(job) }.onFailure { Log.w(TAG, "couldn't schedule the whisper check", it) }
    }

    /** One background check, run by job [jobId]; schedules the next one unless there's no point. */
    suspend fun poll(jobId: Int) {
        if (inForeground || !check()) return
        // Every 5 minutes for the first hour away, then every 15
        val away = System.currentTimeMillis() - prefs.getLong(KEY_AWAY_SINCE, System.currentTimeMillis())
        // Scheduling under the running job's own id would stop it, so the two ids take turns
        schedule(if (jobId == JOB_IDS[0]) JOB_IDS[1] else JOB_IDS[0], if (away < 60 * 60_000L) CHECK_MS else SLOW_CHECK_MS)
    }

    private suspend fun check(): Boolean {
        val s = settings.current()
        if (!s.notifyWhispers && !s.notifyHighlights && !s.notifyStreamLive) return false
        if (!notifier.canNotify()) return false
        val me = if (loggedIn()) prefs.getString(ChatRepository.PREF_NICK, null) else null
        if (me != null) {
            if (s.notifyWhispers) runCatching { pollWhispers(s, me) }.onFailure { if (it is CancellationException) throw it }
            if (s.notifyHighlights && s.highlightMentions) runCatching { pollMentions(s, me) }.onFailure { if (it is CancellationException) throw it }
        }
        if (s.notifyStreamLive) {
            runCatching { pollStreamLive() }.onFailure { if (it is CancellationException) throw it }
        }
        return me != null || s.notifyStreamLive
    }

    private var streamRevision = 0L

    /** Only fresh socket frames arrive here. Restoring a cached stream is not a new observation. */
    fun onSocketStreamInfo(info: StreamInfo) {
        streamRevision++
        // Record broadcasts seen in the app, and alert promptly if the socket is still up while away.
        observeStream(info, away && settings.settings.value.notifyStreamLive)
    }

    private suspend fun pollStreamLive() {
        val revision = streamRevision
        val info = fetchStreamInfo() ?: return
        // A socket frame received during the HTTP request is newer.
        if (revision == streamRevision) observeStream(info, away)
    }

    private fun observeStream(info: StreamInfo, alert: Boolean) {
        if (!broadcasts.observe(info) || !alert) return
        val live = info.live
        val primary = live.first()
        val platform = Embed.platformName(primary.platform ?: "destiny.gg")
        notifier.showStreamLive(platform, primary.statusText, live.mapNotNull { it.viewers }.takeIf { it.isNotEmpty() }?.sum())
    }

    private suspend fun pollWhispers(s: AppSettings, me: String) {
        val account = accountGeneration
        val unread = ChatApi.unreadCount() ?: return
        if (unread == 0) return
        // Allow clock skew. The notifier remembers the overlapping whisper across restarts.
        val since = (prefs.getLong(KEY_WHISPERS_SINCE, 0) - CLOCK_SKEW_MS).coerceAtLeast(0)
        val ignored = s.ignoredUsers.mapTo(HashSet()) { it.lowercase() }
        val fresh = ChatApi.conversations()
            .filter { it.unread > 0 && !it.lastMessageFromMe && it.timestamp > since && it.username.lowercase() !in ignored }
            .sortedBy { it.timestamp }
        fresh.forEach { deliver(account, ChatAlert.Whisper(it.username, it.lastMessage, it.timestamp), me) }
    }

    private suspend fun pollMentions(s: AppSettings, me: String) {
        val account = accountGeneration
        val since = (prefs.getLong(KEY_MENTIONS_SINCE, 0) - CLOCK_SKEW_MS).coerceAtLeast(0)
        val filter = ChatFilter.from(s, ChatUser(nick = me))
        val fresh = ChatApi.mentions(me, 10)
            .filter { it.timestamp > since && !it.nick.equals(me, ignoreCase = true) }
            .filter { logged ->
                val user = ChatUser(nick = logged.nick)
                val f = formatter.format(logged.text, user)
                val line = ChatLine.User(0, logged.timestamp, user, logged.text, f.segments, f.action, f.greentext, f.sus, f.linkTag, f.mentions, "")
                !filter.hidesText(line) && filter.highlights.matches(line)
            }
            .sortedBy { it.timestamp }
        fresh.forEach { deliver(account, ChatAlert.Mention(it.nick, it.text, it.timestamp), me) }
    }

    companion object {
        private const val TAG = "ChatNotifications"
        private val JOB_IDS = intArrayOf(4_201, 4_202)
        /** Just after the socket idles (2 minutes after leaving when nothing is playing). */
        private const val FIRST_CHECK_MS = 3 * 60_000L
        private const val CHECK_MS = 5 * 60_000L
        private const val SLOW_CHECK_MS = 15 * 60_000L
        private const val CLOCK_SKEW_MS = 15_000L
        private const val KEY_AWAY_SINCE = "bg_away_since"
        private const val KEY_WHISPERS_SINCE = "bg_whispers_since"
        private const val KEY_MENTIONS_SINCE = "bg_mentions_since"
    }
}

/** Simulcast platforms can come and go. A shared broadcast key identifies a continuing stream. */
internal class BroadcastHistory(private val prefs: SharedPreferences) {
    fun observe(info: StreamInfo): Boolean {
        val live = info.live
        val keys = mutableSetOf<String>()
        for (stream in live) {
            val start = stream.startedAt?.takeIf { it.isNotBlank() }
            if (start != null) {
                keys.add("start:${Times.parse(start) ?: start}")
            } else if (stream.platform in VIDEO_ID_PLATFORMS && !stream.id.isNullOrBlank()) {
                keys.add("${stream.platform}:${stream.id}")
            }
        }
        val previous = prefs.getStringSet(KEY, emptySet()).orEmpty()
        val legacyLive = prefs.getBoolean(LEGACY, false)
        // A live response without broadcast identifiers can establish continuity, but not a restart.
        val current = if (keys.isEmpty() && live.isNotEmpty()) previous.ifEmpty { setOf(UNKNOWN) } else keys
        if (current != previous || prefs.contains(LEGACY)) {
            prefs.edit { putStringSet(KEY, current); remove(LEGACY) }
        }
        return live.isNotEmpty() && !legacyLive && UNKNOWN !in previous && current.none { it in previous }
    }

    companion object {
        private const val KEY = "bg_broadcast"
        private const val LEGACY = "bg_was_live"
        private const val UNKNOWN = "live"
        private val VIDEO_ID_PLATFORMS = setOf("youtube", "rumble", "facebook", "vimeo")
    }
}

/** Runs [ChatNotifications.poll]; the system wakes the app for it even when it was frozen or killed. */
class ChatPollJob : JobService() {
    private var job: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val graph = (application as TinyscreenApp).graph
        job = graph.scope.launch {
            try {
                graph.chatNotifications.poll(params.jobId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("ChatPollJob", "whisper check failed", e)
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        job?.cancel()
        // Ask to run again later
        return true
    }
}
