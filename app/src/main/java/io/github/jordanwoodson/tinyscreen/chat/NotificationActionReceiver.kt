package io.github.jordanwoodson.tinyscreen.chat

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import io.github.jordanwoodson.tinyscreen.TinyscreenApp
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Handles Direct Reply and swipe-dismiss intents from whisper and mention notifications. */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? TinyscreenApp ?: return
        val graph = app.graph
        val from = intent.getStringExtra(ChatNotifier.EXTRA_WHISPER_FROM)
        when (intent.action) {
            ChatNotifier.ACTION_DISMISS -> graph.chatNotifications.onDismissed(from)
            ChatNotifier.ACTION_REPLY -> {
                val target = from ?: return
                if (intent.data != ChatNotifier.whisperUri(target)) return
                val reply = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(ChatNotifier.KEY_DIRECT_REPLY)
                    ?.toString()
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() } ?: return
                val pending = goAsync()
                graph.scope.launch {
                    try {
                        graph.withReplyConnection { chat ->
                            val account = chat.accountGeneration
                            val state = awaitReply(
                                connect = { chat.status.first { it == ConnectionStatus.Connected } },
                                queue = { chat.queueNotificationReply(target, reply, account) },
                            )
                            graph.chatNotifications.onDirectReplyFinished(account, target, reply, state)
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}

/** One broadcast deadline covers both connection and confirmation. Only a server ack means sent. */
internal suspend fun awaitReply(
    timeoutMs: Long = 8_000,
    connect: suspend () -> Unit,
    queue: suspend () -> Deferred<WhisperState>?,
): WhisperState {
    var fallback = WhisperState.Failed
    return withTimeoutOrNull(timeoutMs) {
        connect()
        val delivery = queue() ?: return@withTimeoutOrNull WhisperState.Failed
        fallback = WhisperState.Unconfirmed
        delivery.await()
    } ?: fallback
}
