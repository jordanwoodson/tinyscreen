package io.github.jordanwoodson.tinyscreen

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat

/** Publishes launcher long-press shortcuts across all build variants without hardcoding package names. */
object AppShortcuts {
    fun publish(context: Context) {
        val icon = IconCompat.createWithResource(context, R.mipmap.ic_launcher)
        fun shortcut(id: String, shortLabel: String, longLabel: String, action: String): ShortcutInfoCompat =
            ShortcutInfoCompat.Builder(context, id)
                .setShortLabel(shortLabel)
                .setLongLabel(longLabel)
                .setIcon(icon)
                .setIntent(
                    Intent(context, MainActivity::class.java)
                        .setAction(Intent.ACTION_VIEW)
                        .putExtra(MainActivity.EXTRA_SHORTCUT, action),
                )
                .build()

        runCatching {
            ShortcutManagerCompat.setDynamicShortcuts(
                context,
                listOf(
                    shortcut("chat_only", "Chat only", "Open in Chat only mode", MainActivity.SHORTCUT_CHAT_ONLY),
                    shortcut("audio_only", "Audio only", "Listen in Audio only mode", MainActivity.SHORTCUT_AUDIO_ONLY),
                    shortcut("whispers", "Whispers", "Open Whispers inbox", MainActivity.SHORTCUT_WHISPERS),
                    shortcut("history", "Continue watching", "Open Continue watching", MainActivity.SHORTCUT_HISTORY),
                ),
            )
        }
    }
}
