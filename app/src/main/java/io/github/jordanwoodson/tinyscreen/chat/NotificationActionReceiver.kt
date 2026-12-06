package io.github.jordanwoodson.tinyscreen.chat

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import io.github.jordanwoodson.tinyscreen.TinyscreenApp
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
                val reply = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(ChatNotifier.KEY_DIRECT_REPLY)
                    ?.toString()
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() } ?: return
                val pending = goAsync()
                graph.scope.launch {
                    try {
                        val chat = graph.chat
                        if (chat.status.value != ConnectionStatus.Connected) {
                            chat.start()
                            withTimeoutOrNull(8_000) { chat.status.first { it == ConnectionStatus.Connected } }
                        }
                        if (chat.submitWhisper(target, reply)) {
                            graph.chatNotifications.onDirectReplySent(target, chat.me.value?.nick, reply)
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}
