package io.github.jordanwoodson.tinyscreen.chat

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import io.github.jordanwoodson.tinyscreen.MainActivity
import io.github.jordanwoodson.tinyscreen.R

/**
 * Whisper and mention notifications, as conversations: one per person who whispers you, and one
 * for mentions in chat. They stay until opened or swiped away, and each keeps its last few lines.
 */
class ChatNotifier(private val context: Context) {
    private class Line(val from: String, val text: String, val timestamp: Long)

    private val whispers = HashMap<String, ArrayDeque<Line>>()
    private val mentions = ArrayDeque<Line>()
    /** The socket and the background check can both see the same message; only notify once. */
    private val recent = LinkedHashMap<String, Long>()

    init {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL_WHISPERS, "Whispers", NotificationManager.IMPORTANCE_HIGH))
        manager.createNotificationChannel(NotificationChannel(CHANNEL_MENTIONS, "Chat mentions", NotificationManager.IMPORTANCE_DEFAULT))
        manager.createNotificationChannel(NotificationChannel(CHANNEL_LIVE, "Stream live alerts", NotificationManager.IMPORTANCE_DEFAULT))
    }

    @Synchronized
    fun show(alert: ChatAlert, me: String?) {
        if (!canNotify()) return
        val now = System.currentTimeMillis()
        recent.entries.removeAll { now - it.value > DEDUPE_MS }
        val key = "${alert::class.simpleName}|${alert.from.lowercase()}|${alert.timestamp / 1000}|${alert.text}"
        val id = (alert as? ChatAlert.Whisper)?.id
        if (id == null) {
            if ("identified:$key" in recent || recent.put("text:$key", now) != null) return
        } else {
            if (recent.put("id:$id", now) != null) return
            recent["identified:$key"] = now
            if (recent.remove("text:$key") != null) return
        }
        val line = Line(alert.from, alert.text, alert.timestamp)
        when (alert) {
            is ChatAlert.Whisper -> {
                val nickKey = alert.from.lowercase()
                val lines = whispers.getOrPut(nickKey) { ArrayDeque() }
                lines.addLast(line)
                while (lines.size > MAX_LINES) lines.removeFirst()
                val id = whisperId(nickKey)
                post(
                    id = id,
                    channel = CHANNEL_WHISPERS,
                    style = conversation(me, lines, title = null),
                    title = alert.from,
                    intent = open(id, alert.from),
                    delete = dismissIntent(id, alert.from),
                    replyTo = alert.from,
                )
            }
            is ChatAlert.Mention -> {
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

    /** Appends an inline reply we just sent from the notification shade so the conversation stays current. */
    @Synchronized
    fun appendOutgoingWhisper(toNick: String, me: String?, text: String) {
        if (!canNotify()) return
        val nickKey = toNick.lowercase()
        val lines = whispers.getOrPut(nickKey) { ArrayDeque() }
        lines.addLast(Line(me ?: "You", text, System.currentTimeMillis()))
        while (lines.size > MAX_LINES) lines.removeFirst()
        val id = whisperId(nickKey)
        post(
            id = id,
            channel = CHANNEL_WHISPERS,
            style = conversation(me, lines, title = null),
            title = toNick,
            intent = open(id, toNick),
            delete = dismissIntent(id, toNick),
            replyTo = toNick,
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
            .setContentIntent(open(LIVE_ID, null))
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
    }

    /** You've opened the conversation, so its notification is read. */
    @Synchronized
    fun clearWhisper(nick: String) {
        val key = nick.lowercase()
        whispers.remove(key)
        runCatching { NotificationManagerCompat.from(context).cancel(whisperId(key)) }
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
            val remoteInput = RemoteInput.Builder(KEY_DIRECT_REPLY).setLabel("Reply to $replyTo").build()
            val replyIntent = PendingIntent.getBroadcast(
                context,
                id + 50_000,
                Intent(context, NotificationActionReceiver::class.java)
                    .setAction(ACTION_REPLY)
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
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            Log.w("ChatNotifier", "notification permission was revoked", e)
        }
    }

    private fun dismissIntent(requestCode: Int, whisperFrom: String?): PendingIntent = PendingIntent.getBroadcast(
        context,
        requestCode + 100_000,
        Intent(context, NotificationActionReceiver::class.java)
            .setAction(ACTION_DISMISS)
            .apply { whisperFrom?.let { putExtra(EXTRA_WHISPER_FROM, it) } },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun open(requestCode: Int, whisperFrom: String?): PendingIntent = PendingIntent.getActivity(
        context,
        requestCode,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .apply { whisperFrom?.let { putExtra(EXTRA_WHISPER_FROM, it) } },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun whisperId(key: String) = WHISPER_ID_BASE + (key.hashCode() and 0x7FFFFFFF) % 40_000

    companion object {
        private const val CHANNEL_WHISPERS = "chat_whispers"
        private const val CHANNEL_MENTIONS = "chat_mentions"
        private const val CHANNEL_LIVE = "stream_live"
        private val ACCOUNT_CHANNELS = setOf(CHANNEL_WHISPERS, CHANNEL_MENTIONS)
        private const val MENTIONS_ID = 2_000
        private const val LIVE_ID = 2_001
        private const val WHISPER_ID_BASE = 10_000
        private const val MAX_LINES = 8
        private const val DEDUPE_MS = 30 * 60_000L

        const val KEY_DIRECT_REPLY = "direct_reply_text"
        const val ACTION_REPLY = "io.github.jordanwoodson.tinyscreen.ACTION_WHISPER_REPLY"
        const val ACTION_DISMISS = "io.github.jordanwoodson.tinyscreen.ACTION_NOTIFICATION_DISMISS"

        /** On a whisper notification's intent: who sent it, so the app can open that conversation. */
        const val EXTRA_WHISPER_FROM = "io.github.jordanwoodson.tinyscreen.WHISPER_FROM"
    }
}
