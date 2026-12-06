package io.github.jordanwoodson.tinyscreen.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import io.github.jordanwoodson.tinyscreen.MainActivity
import io.github.jordanwoodson.tinyscreen.R
import io.github.jordanwoodson.tinyscreen.net.Http
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.stream.LiveRepository
import io.github.jordanwoodson.tinyscreen.stream.StreamInfo
import java.text.NumberFormat

/** Home screen widget displaying Destiny's live status, platform, viewer count and stream title. */
class TinyscreenWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val views = buildViews(context)
        appWidgetIds.forEach { id -> appWidgetManager.updateAppWidget(id, views) }
    }

    companion object {
        fun updateAll(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val ids = manager.getAppWidgetIds(ComponentName(context, TinyscreenWidget::class.java))
                if (ids.isEmpty()) return
                val views = buildViews(context)
                ids.forEach { manager.updateAppWidget(it, views) }
            }
        }

        private fun buildViews(context: Context): RemoteViews {
            val prefs = context.getSharedPreferences("live_cache", Context.MODE_PRIVATE)
            val raw = prefs.getString(LiveRepository.T_STREAM_INFO, null)
            val info = raw?.let { runCatching { Http.json.decodeFromString(StreamInfo.serializer(), it) }.getOrNull() }
            val live = info?.live.orEmpty()

            val status: String
            val title: String
            val detail: String
            if (live.isNotEmpty()) {
                val primary = live.first()
                val platforms = live.mapNotNull { it.platform }.joinToString(" · ") { Embed.platformName(it) }
                val viewers = live.mapNotNull { it.viewers }.takeIf { it.isNotEmpty() }?.sum()
                status = "LIVE" + (viewers?.let { " · ${NumberFormat.getIntegerInstance().format(it)} viewers" } ?: "")
                title = primary.statusText?.takeIf { it.isNotBlank() } ?: "Destiny is live"
                detail = platforms.ifBlank { "Tap to watch" }
            } else {
                status = "OFFLINE"
                title = "Destiny is offline"
                detail = "Tap to open chat or latest VOD"
            }

            val launch = PendingIntent.getActivity(
                context,
                9_001,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            return RemoteViews(context.packageName, R.layout.widget_tinyscreen).apply {
                setTextViewText(R.id.widget_status, status)
                setTextViewText(R.id.widget_title, title)
                setTextViewText(R.id.widget_detail, detail)
                setOnClickPendingIntent(R.id.widget_root, launch)
            }
        }
    }
}
