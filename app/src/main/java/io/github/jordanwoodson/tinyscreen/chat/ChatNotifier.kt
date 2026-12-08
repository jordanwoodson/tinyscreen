package io.github.jordanwoodson.tinyscreen.chat

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import io.github.jordanwoodson.tinyscreen.MainActivity
import io.github.jordanwoodson.tinyscreen.R
import okio.ByteString.Companion.encodeUtf8

/**
 * Whisper and mention notifications, as conversations: one per person who whispers you, and one
 * for mentions in chat. They stay until opened or swiped away, and each keeps its last few lines.
 */
class ChatNotifier(private val context: Context) {
    private class Line(val from: String, val text: String, val timestamp: Long)

    private val privatePrefs = context.getSharedPreferences("whisper_notifications", Context.MODE_PRIVATE)
    private val delivered = DeliveredWhispers(privatePrefs)
    private val whispers = HashMap<String, ArrayDeque<Line>>()
    private val mentions = ArrayDeque<Line>()
    /** The socket and the background check can both see the same message; only notify once. */
    private val recent = LinkedHashMap<String, Long>()

    init {
        val manager = context.getSystemService(NotificationManager::class.java)
        // Remove notifications from versions whose reply actions shared request codes.
        manager.activeNotifications.filter { it.tag == null && it.notification.channelId == CHANNEL_WHISPERS }
            .forEach { manager.cancel(it.id) }
        manager.createNotificationChannel(NotificationChannel(CHANNEL_WHISPERS, "Whispers", NotificationManager.IMPORTANCE_HIGH))
        manager.createNotificationChannel(NotificationChannel(CHANNEL_MENTIONS, "Chat mentions", NotificationManager.IMPORTANCE_DEFAULT))
        manager.createNotificationChannel(NotificationChannel(CHANNEL_LIVE, "Stream live alerts", NotificationManager.IMPORTANCE_DEFAULT))
    }

    @Synchronized
    fun show(alert: ChatAlert, me: String?) {
        if (!canNotify()) return
        val line = Line(alert.from, alert.text, alert.timestamp)
        when (alert) {
            is ChatAlert.Whisper -> {
                if (!delivered.record(alert)) return
                val nickKey = alert.from.lowercase()
                val lines = whispers.getOrPut(nickKey) { ArrayDeque() }
                lines.addLast(line)
                while (lines.size > MAX_LINES) lines.removeFirst()
                postWhisper(alert.from, me)
            }
            is ChatAlert.Mention -> {
                val now = System.currentTimeMillis()
                recent.entries.removeAll { now - it.value > DEDUPE_MS }
                val key = "${alert.from.lowercase()}|${alert.timestamp / 1000}|${alert.text}"
                if (recent.put(key, now) != null) return
                mentions.addLast(line)
                while (mentions.size > MAX_LINES) mentions.removeFirst()
                post(
                    id = MENTIONS_ID,
                    channel = CHANNEL_MENTIONS,
                    style = conversation(me, mentions, title = "Mentions in chat"),
                    title = "Mentions in chat",
                    intent = open(MENTIONS_ID, null),
                    delete = dismissIntent(MENTIONS_ID, null),
                    replyTo = null,
                )
            }
        }
    }

    /** Show confirmed replies in the conversation and keep unsuccessful replies editable in the shade. */
    @Synchronized
    fun finishReply(toNick: String, me: String?, text: String, state: WhisperState) {
        if (!canNotify()) return
        val nickKey = toNick.lowercase()
        val draftKey = "draft:$nickKey"
        if (state == WhisperState.Sent) {
            privatePrefs.edit { remove(draftKey); remove("failed:$nickKey") }
            val lines = whispers.getOrPut(nickKey) { ArrayDeque() }
            lines.addLast(Line(me ?: "You", text, System.currentTimeMillis()))
            while (lines.size > MAX_LINES) lines.removeFirst()
        } else {
            privatePrefs.edit { putString(draftKey, text); putBoolean("failed:$nickKey", state == WhisperState.Failed) }
        }
        postWhisper(toNick, me)
    }

    private fun postWhisper(nick: String, me: String?) {
        val key = nick.lowercase()
        val style = conversation(me, whispers[key].orEmpty(), title = null)
        val draft = privatePrefs.getString("draft:$key", null)
        if (draft != null) {
            val status = if (privatePrefs.getBoolean("failed:$key", false)) "Reply not sent" else "Reply unconfirmed"
            style.addMessage("$status · $draft", System.currentTimeMillis(), Person.Builder().setName("Tinyscreen").build())
        }
        post(
            id = WHISPER_ID,
            channel = CHANNEL_WHISPERS,
            style = style,
            title = nick,
            intent = open(WHISPER_ID, nick),
            delete = dismissIntent(WHISPER_ID, nick),
            replyTo = nick,
            draft = draft,
        )
    }

    /** Alerts that Destiny went live while the app is in the background. */
    @Synchronized
    fun showStreamLive(platform: String, title: String?, viewers: Int?) {
        if (!canNotify()) return
        val headline = "Destiny is live on $platform"
        val body = listOfNotNull(title?.takeIf { it.isNotBlank() }, viewers?.takeIf { it > 0 }?.let { "$it viewers" })
            .joinToString(" · ")
            .ifBlank { "Tap to watch on Tinyscreen" }
        val notification = NotificationCompat.Builder(context, CHANNEL_LIVE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(headline)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(
                context, LIVE_ID,
                Intent(context, MainActivity::class.java).setAction(ACTION_OPEN_LIVE).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE,
            ))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(LIVE_ID, notification)
        } catch (e: SecurityException) {
            Log.w("ChatNotifier", "notification permission was revoked", e)
        }
    }

    fun clearStreamLive() {
        runCatching { NotificationManagerCompat.from(context).cancel(LIVE_ID) }
    }

    @Synchronized
    fun clearAccount() {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.activeNotifications.filter { it.notification.channelId in ACCOUNT_CHANNELS }.forEach { manager.cancel(it.tag, it.id) }
        whispers.clear()
        mentions.clear()
        recent.clear()
        privatePrefs.edit { clear() }
    }

    /** You've opened the conversation, so its notification is read. */
    @Synchronized
    fun clearWhisper(nick: String) {
        val key = nick.lowercase()
        whispers.remove(key)
        privatePrefs.edit { remove("draft:$key"); remove("failed:$key") }
        runCatching { NotificationManagerCompat.from(context).cancel(key, WHISPER_ID) }
    }

    /** Back in the app, chat itself shows the mentions. */
    @Synchronized
    fun clearMentions() {
        mentions.clear()
        runCatching { NotificationManagerCompat.from(context).cancel(MENTIONS_ID) }
    }

    /** Notifications are on for the app, and on Android 13+ the permission is granted (older versions have none). */
    fun canNotify(): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    private fun conversation(me: String?, lines: Collection<Line>, title: String?): NotificationCompat.MessagingStyle {
        val style = NotificationCompat.MessagingStyle(Person.Builder().setName(me ?: "You").build())
        if (title != null) {
            style.conversationTitle = title
            style.isGroupConversation = true
        }
        lines.forEach { style.addMessage(it.text, it.timestamp, Person.Builder().setName(it.from).setKey(it.from.lowercase()).build()) }
        return style
    }

    private fun post(
        id: Int,
        channel: String,
        style: NotificationCompat.MessagingStyle,
        title: String,
        intent: PendingIntent,
        delete: PendingIntent,
        replyTo: String?,
        draft: String? = null,
    ) {
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(intent)
            .setDeleteIntent(delete)
        if (replyTo != null) {
            val remoteInput = RemoteInput.Builder(KEY_DIRECT_REPLY).setLabel("Reply to $replyTo").apply {
                if (draft != null) {
                    setChoices(arrayOf(draft))
                    setEditChoicesBeforeSending(RemoteInput.EDIT_CHOICES_BEFORE_SENDING_ENABLED)
                }
            }.build()
            val replyIntent = PendingIntent.getBroadcast(
                context,
                id + 50_000,
                Intent(context, NotificationActionReceiver::class.java)
                    .setAction(ACTION_REPLY)
                    .setData(whisperUri(replyTo))
                    .putExtra(EXTRA_WHISPER_FROM, replyTo),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            builder.addAction(
                NotificationCompat.Action.Builder(R.drawable.ic_notification, "Reply", replyIntent)
                    .addRemoteInput(remoteInput)
                    .setAllowGeneratedReplies(true)
                    .build(),
            )
        }
        val notification = builder.build()
        // Checked again here: the permission can be revoked at any time
        if (!canNotify()) return
        try {
            NotificationManagerCompat.from(context).notify(replyTo?.lowercase(), id, notification)
        } catch (e: SecurityException) {
            Log.w("ChatNotifier", "notification permission was revoked", e)
        }
    }

    private fun dismissIntent(requestCode: Int, whisperFrom: String?): PendingIntent = PendingIntent.getBroadcast(
        context,
        requestCode + 100_000,
        Intent(context, NotificationActionReceiver::class.java)
            .setAction(ACTION_DISMISS)
            .apply { whisperFrom?.let { data = whisperUri(it); putExtra(EXTRA_WHISPER_FROM, it) } },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun open(requestCode: Int, whisperFrom: String?): PendingIntent = PendingIntent.getActivity(
        context,
        requestCode,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .apply { whisperFrom?.let { data = whisperUri(it); putExtra(EXTRA_WHISPER_FROM, it) } },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        private const val CHANNEL_WHISPERS = "chat_whispers"
        private const val CHANNEL_MENTIONS = "chat_mentions"
        private const val CHANNEL_LIVE = "stream_live"
        private val ACCOUNT_CHANNELS = setOf(CHANNEL_WHISPERS, CHANNEL_MENTIONS)
        private const val MENTIONS_ID = 2_000
        private const val LIVE_ID = 2_001
        internal fun whisperUri(nick: String): Uri =
            Uri.Builder().scheme("tinyscreen").authority("whisper").appendPath(nick.lowercase()).build()

        private const val WHISPER_ID = 10_000
        private const val MAX_LINES = 8
        private const val DEDUPE_MS = 30 * 60_000L

        const val ACTION_OPEN_LIVE = "io.github.jordanwoodson.tinyscreen.OPEN_DESTINY_LIVE"
        const val KEY_DIRECT_REPLY = "direct_reply_text"
        const val ACTION_REPLY = "io.github.jordanwoodson.tinyscreen.ACTION_WHISPER_REPLY"
        const val ACTION_DISMISS = "io.github.jordanwoodson.tinyscreen.ACTION_NOTIFICATION_DISMISS"

        /** On a whisper notification's intent: who sent it, so the app can open that conversation. */
        const val EXTRA_WHISPER_FROM = "io.github.jordanwoodson.tinyscreen.WHISPER_FROM"
    }
}

/** Socket events have an id, while the overlapping inbox poll has only nick, time and text. */
internal class DeliveredWhispers(private val prefs: SharedPreferences) {
    fun record(alert: ChatAlert.Whisper): Boolean {
        val receipts = prefs.getString(KEY, null)?.lines()?.toMutableList() ?: mutableListOf()
        val fingerprint = "${alert.from.lowercase()}|${alert.timestamp / 1000}|${alert.text}".encodeUtf8().sha256().hex()
        val unidentified = "-:$fingerprint"
        val id = alert.id
        if (id == null && receipts.any { it.endsWith(":$fingerprint") }) return false
        if (id != null && receipts.any { it.startsWith("$id:") }) return false
        val alreadyShown = receipts.remove(unidentified)
        receipts.add(if (id == null) unidentified else "$id:$fingerprint")
        prefs.edit { putString(KEY, receipts.takeLast(LIMIT).joinToString("\n")) }
        return !alreadyShown
    }

    companion object {
        private const val KEY = "delivered"
        internal const val LIMIT = 256
    }
}
