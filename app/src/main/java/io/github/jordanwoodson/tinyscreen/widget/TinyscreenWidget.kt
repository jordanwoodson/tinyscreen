package io.github.jordanwoodson.tinyscreen.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.edit
import io.github.jordanwoodson.tinyscreen.MainActivity
import io.github.jordanwoodson.tinyscreen.R
import io.github.jordanwoodson.tinyscreen.TinyscreenApp
import io.github.jordanwoodson.tinyscreen.chat.ChatNotifier
import io.github.jordanwoodson.tinyscreen.net.Http
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.stream.StreamInfo
import io.github.jordanwoodson.tinyscreen.stream.fetchStreamInfo
import kotlinx.coroutines.launch
import java.text.NumberFormat

/** Destiny's live status from the bigscreen socket or a scheduled public status check. */
class TinyscreenWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val app = context.applicationContext as TinyscreenApp
        val ids = appWidgetManager.getAppWidgetIds(ComponentName(app, TinyscreenWidget::class.java))
        if (appWidgetIds.none { it in ids }) return
        val startedAt = System.currentTimeMillis()
        updateViews(app, appWidgetManager, ids, startedAt)
        val pending = goAsync()
        app.graph.scope.launch {
            try {
                val info = runCatching { fetchStreamInfo() }.getOrNull()
                if (info != null) cache(app, info, startedAt)
                updateViews(app, appWidgetManager, ids, System.currentTimeMillis())
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val PREFS = "widget_status"
        private const val INFO = "stream_info"
        private const val SEEN = "observed_at"
        // The launcher requests an update every 30 minutes.
        internal const val MAX_AGE_MS = 30 * 60_000L

        fun onStreamInfo(context: Context, info: StreamInfo) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, TinyscreenWidget::class.java))
            if (ids.isEmpty()) return
            val now = System.currentTimeMillis()
            cache(context, info, now)
            updateViews(context, manager, ids, now)
        }

        private fun cache(context: Context, info: StreamInfo, observedAt: Long) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val previous = prefs.getLong(SEEN, 0)
            // A socket frame or another request may have arrived during the fetch.
            if (previous > observedAt && previous <= System.currentTimeMillis()) return
            prefs.edit {
                putLong(SEEN, observedAt)
                putString(INFO, Http.json.encodeToString(StreamInfo.serializer(), info))
            }
        }

        internal fun cachedInfo(context: Context, now: Long): StreamInfo? {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (now - prefs.getLong(SEEN, 0) !in 0 until MAX_AGE_MS) return null
            val raw = prefs.getString(INFO, null) ?: return null
            return runCatching { Http.json.decodeFromString(StreamInfo.serializer(), raw) }.getOrNull()
        }

        private fun updateViews(context: Context, manager: AppWidgetManager, ids: IntArray, now: Long) {
            manager.updateAppWidget(ids, buildViews(context, cachedInfo(context, now)))
        }

        internal fun buildViews(context: Context, info: StreamInfo?): RemoteViews {
            val live = info?.live.orEmpty()
            val primary = live.firstOrNull()
            val status = when {
                info == null -> "—"
                primary == null -> "OFFLINE"
                else -> "LIVE"
            }
            val platforms = live.mapNotNull { it.platform }.joinToString(" · ") { Embed.platformName(it) }
            val viewers = live.mapNotNull { it.viewers }.takeIf { it.isNotEmpty() }?.sum()
            val detail = listOfNotNull(platforms.takeIf { it.isNotBlank() }, viewers?.let {
                "${NumberFormat.getIntegerInstance().format(it)} viewers"
            }).joinToString(" · ")
            val title = primary?.statusText?.takeIf { it.isNotBlank() } ?: when {
                primary != null -> "Destiny is live"
                info == null -> "Stream status unavailable"
                else -> "Tap to open chat or latest VOD"
            }
            val launch = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (primary != null) launch.action = ChatNotifier.ACTION_OPEN_LIVE
            val tap = PendingIntent.getActivity(context, 9_001, launch, PendingIntent.FLAG_IMMUTABLE)

            fun layout(showTitle: Boolean, showDetail: Boolean) = RemoteViews(context.packageName, R.layout.widget_tinyscreen).apply {
                setTextViewText(R.id.widget_status, "Destiny · $status")
                setTextViewText(R.id.widget_title, title)
                setTextViewText(R.id.widget_detail, detail)
                setViewVisibility(R.id.widget_title, if (showTitle) View.VISIBLE else View.GONE)
                setViewVisibility(R.id.widget_detail, if (showDetail && detail.isNotEmpty()) View.VISIBLE else View.GONE)
                setContentDescription(R.id.widget_root, listOf("Destiny · $status", title, detail).filter { it.isNotEmpty() }.joinToString(". "))
                setOnClickPendingIntent(R.id.widget_root, tap)
            }
            val scale = context.resources.configuration.fontScale.coerceAtLeast(1f)
            return RemoteViews(mapOf(
                SizeF(1f, 1f) to layout(false, false),
                SizeF(100f, 12f + 37f * scale) to layout(true, false),
                SizeF(100f, 16f + 54f * scale) to layout(true, true),
            ))
        }
    }
}
