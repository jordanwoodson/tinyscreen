package io.github.jordanwoodson.tinyscreen.ui

import android.app.Application
import android.content.MutableContextWrapper
import android.util.Log
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import io.github.jordanwoodson.tinyscreen.TinyscreenApp
import io.github.jordanwoodson.tinyscreen.player.PlaybackCheckpoint
import io.github.jordanwoodson.tinyscreen.net.Http
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.web.DGG_ORIGIN
import io.github.jordanwoodson.tinyscreen.web.PLAYER_ORIGINS
import io.github.jordanwoodson.tinyscreen.web.createWebView
import io.github.jordanwoodson.tinyscreen.web.iframeHtml
import io.github.jordanwoodson.tinyscreen.web.isHttpUri
import io.github.jordanwoodson.tinyscreen.web.playerRequestInterceptor

/** Whether the 2nd slot can play [this]: it plays web embeds only (no Kick VODs or clips, for one). */
fun Embed.canPlayInSecondSlot(): Boolean = webEmbedUrl() != null

/**
 * The player page the 2nd slot loads for [this], or null when it can't play it. With [providerMute]
 * the provider's own embed parameter starts it muted, for WebViews that can't mute themselves.
 */
internal fun Embed.secondSlotUrl(providerMute: Boolean): String? {
    val base = webEmbedUrl() ?: return null
    if (!providerMute) return base
    return when {
        "youtube.com/embed/" in base && "mute=" !in base -> "$base&mute=1"
        "player.twitch.tv" in base && "muted=" !in base -> "$base&muted=true"
        "player.kick.com" in base && "muted=" !in base -> "$base&muted=true"
        else -> base
    }
}

/**
 * Runs in each player frame of the 2nd slot: reports whether its media plays and is muted (and a
 * YouTube video's title), and pauses, resumes or unmutes it when asked. Messages are tagged with
 * [generation] so a page that's being replaced can't report for the new one.
 */
private fun secondSlotScript(generation: Long, restore: PlaybackCheckpoint?) = """
    (function(){
      var bridge = window.TinyscreenSecond;
      if (!bridge || window.__tinyscreenSecond) return;
      window.__tinyscreenSecond = true;
      var last = '', current = null, hold = ${restore?.playWhenReady == false}, forceMute = false;
      var startMs = ${restore?.positionMs ?: -1L};
      function send(data){ bridge.postMessage('$generation|' + data); }
      function media(){ return document.querySelectorAll('video,audio'); }
      function apply(m){
        if (forceMute && !m.muted) m.muted = true;
        if (hold && !m.paused) m.pause();
      }
      function report(e){
        if (e && e.target instanceof HTMLMediaElement) { current = e.target; apply(current); }
        if (!current) return;
        if (e && e.type === 'loadedmetadata' && startMs >= 0 && Number.isFinite(current.duration)) {
          current.currentTime = startMs / 1000;
          startMs = -1;
        }
        var playing = !current.paused && !current.ended;
        var yt = document.getElementById('movie_player');
        var data = yt && typeof yt.getVideoData === 'function' ? yt.getVideoData() : null;
        var title = ((data && data.title) || '').trim().slice(0, 256);
        var state = (playing ? '1' : '0') + '|' + (current.muted ? '1' : '0') + '|' + title;
        if (state !== last) { last = state; send('s|' + state); }
      }
      ['play','playing','pause','ended','loadedmetadata','volumechange','timeupdate'].forEach(function(t){ document.addEventListener(t,report,true); });
      ['pointerdown','keydown'].forEach(function(t){ document.addEventListener(t,function(){ hold = false; },true); });
      window.addEventListener('pagehide',function(){ send('gone'); });
      bridge.onmessage = function(e){
        var m = e.data;
        if (m === 'pause') { hold = true; media().forEach(function(x){ x.pause(); }); }
        else if (m === 'play') { hold = false; if (current) current.play().catch(function(){}); }
        else if (m === 'mute') { forceMute = true; media().forEach(function(x){ x.muted = true; }); }
        else if (m === 'unmute') { forceMute = false; media().forEach(function(x){ x.muted = false; }); }
        report();
      };
      send('hello');
    })();
""".trimIndent()

/**
 * Owns the 2nd slot's WebView outside composition, as [io.github.jordanwoodson.tinyscreen.web.WebEmbedHolder]
 * does for the main web player, so folding, fullscreen and hiding the details pane don't restart the
 * 2nd stream or reset its sound. While its pane isn't on screen (or the app is in the background) the
 * stream is paused, and it carries on when the pane comes back.
 */
class SecondaryStreamHolder(app: Application) : AndroidViewModel(app) {
    private val graph = (app as TinyscreenApp).graph

    // A WebView keeps the context it was built with; point it at the activity while it's on screen
    private val context = MutableContextWrapper(app)
    private var webView: WebView? = null
    private var frame: FrameLayout? = null
    private var started = true
    private var loadedUrl: String? = null
    private var loadedSlot: SecondaryPlayback? = null
    private var generation = 0L
    private var scriptHandle: ScriptHandler? = null
    private var bridged = false

    /** What each player frame last reported: playing, muted. */
    private val frames = mutableMapOf<JavaScriptReplyProxy, Pair<Boolean, Boolean>>()

    /** Whether the stream should carry on when its pane is shown again. */
    private var resumeOnShow = true

    /** The app's own mute, through [WebViewCompat.setAudioMuted] or, without it, the frames. */
    private var appMuted = true

    /** Whether the slot's sound is off, as far as the WebView and the player frames say. */
    var muted by mutableStateOf(true)
        private set

    /** Whether [toggleMute] can do anything on this WebView. */
    var canMute by mutableStateOf(true)
        private set

    /** The video's own title, as a YouTube player reports it. */
    var reportedTitle by mutableStateOf<String?>(null)
        private set

    private val webViewMute get() = WebViewFeature.isFeatureSupported(WebViewFeature.MUTE_AUDIO)
    private val visible get() = frame != null && started

    init {
        // The sleep timer ran out: the 2nd stream stops too, and doesn't start again when its pane next shows
        viewModelScope.launch {
            graph.player.stopAllPlayback.collect {
                resumeOnShow = false
                if (bridged) {
                    frames.keys.forEach { it.postMessage("pause") }
                } else {
                    // No way to reach the player frames: silence the slot instead
                    appMuted = true
                    webView?.let { if (webViewMute) WebViewCompat.setAudioMuted(it, true) }
                    publishMute()
                }
            }
        }
    }

    /** Plays [slot] in the slot, or blanks it for null. The same embed again changes nothing. */
    fun show(slot: SecondaryPlayback?) {
        val url = slot?.embed?.secondSlotUrl(providerMute = !webViewMute && !bridged)
        if (slot == loadedSlot && url == loadedUrl && (url != null || webView == null)) return
        loadedSlot = slot
        loadedUrl = url
        reportedTitle = null
        frames.clear()
        generation++
        if (url == null) {
            webView?.let { view ->
                (view.parent as? ViewGroup)?.removeView(view)
                view.stopLoading()
                view.destroy()
            }
            webView = null
            scriptHandle = null
            return
        }
        // Every new stream starts muted, so it doesn't talk over the main one
        appMuted = true
        resumeOnShow = slot.restore?.playWhenReady ?: true
        load(view(), url)
    }

    private fun load(view: WebView, url: String) {
        if (webViewMute) WebViewCompat.setAudioMuted(view, appMuted)
        if (bridged && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            scriptHandle?.remove()
            scriptHandle = WebViewCompat.addDocumentStartJavaScript(view, secondSlotScript(generation, loadedSlot?.restore), PLAYER_ORIGINS)
        }
        view.loadDataWithBaseURL("$DGG_ORIGIN/bigscreen", iframeHtml(url), "text/html", "utf-8", null)
        publishMute()
    }

    private fun view(): WebView = webView ?: createWebView(
        context,
        adblock = { graph.settings.settings.value.adblock },
        userAgent = Http.DESKTOP_UA,
        // The page itself is ours; any top-level navigation is a link clicked in the player
        onNavigate = { uri ->
            if (isHttpUri(uri)) onOpenUrl?.invoke(uri.toString())
            true
        },
        interceptRequest = playerRequestInterceptor(getApplication()),
        onRenderProcessGone = { gone, _ -> if (gone === webView) recoverRenderer() },
    ).also { view ->
        webView = view
        bridged = WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) &&
            WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
        canMute = webViewMute || bridged
        if (bridged) {
            WebViewCompat.addWebMessageListener(view, "TinyscreenSecond", PLAYER_ORIGINS) { _, message, _, _, proxy ->
                onFrameMessage(proxy, message.data ?: return@addWebMessageListener)
            }
        }
        if (!visible) view.onPause()
        frame?.let { attachView(it, view) }
    }

    var onOpenUrl: ((String) -> Unit)? = null

    private fun onFrameMessage(proxy: JavaScriptReplyProxy, payload: String) {
        if (payload.substringBefore('|').toLongOrNull() != generation) return
        val data = payload.substringAfter('|')
        when {
            data == "hello" -> {
                if (!webViewMute && appMuted) proxy.postMessage("mute")
                if (!visible) proxy.postMessage("pause")
            }
            data == "gone" -> frames.remove(proxy)
            data.startsWith("s|") -> {
                val parts = data.split('|', limit = 4)
                val playing = parts.getOrNull(1) == "1"
                frames[proxy] = playing to (parts.getOrNull(2) == "1")
                parts.getOrNull(3)?.takeIf { it.isNotBlank() }?.let { reportedTitle = it }
                // Hidden, a player that starts by itself (a page loading, a live stream reconnecting) waits
                if (playing && !visible) {
                    resumeOnShow = true
                    proxy.postMessage("pause")
                }
            }
        }
        publishMute()
    }

    private fun publishMute() {
        val view = webView
        val viewMuted = webViewMute && view != null && WebViewCompat.isAudioMuted(view)
        val reported = frames.values.filter { it.first }.ifEmpty { frames.values }
        // Muted by the app, or the player itself is muted (some start that way to autoplay)
        muted = viewMuted || (!webViewMute && appMuted) || (reported.isNotEmpty() && reported.all { it.second })
    }

    fun toggleMute() {
        val view = webView ?: return
        val unmute = muted
        appMuted = !unmute
        if (webViewMute) WebViewCompat.setAudioMuted(view, appMuted)
        // A player that muted itself stays silent with the WebView unmuted, so unmute it too
        if (bridged && (unmute || !webViewMute)) frames.keys.forEach { it.postMessage(if (unmute) "unmute" else "mute") }
        publishMute()
    }

    private fun recoverRenderer() {
        Log.w("SecondaryStream", "renderer gone; reloading the 2nd slot")
        webView = null
        scriptHandle = null
        frames.clear()
        val url = loadedUrl ?: return
        generation++
        load(view(), url)
    }

    private fun setVisible(wasVisible: Boolean) {
        val now = visible
        if (now == wasVisible) return
        val view = webView ?: return
        if (now) {
            view.onResume()
            if (resumeOnShow) frames.keys.forEach { it.postMessage("play") }
        } else {
            if (frames.isNotEmpty()) resumeOnShow = frames.values.any { it.first }
            frames.keys.forEach { it.postMessage("pause") }
            view.onPause()
        }
    }

    internal fun attachTo(frame: FrameLayout) {
        val wasVisible = visible
        context.baseContext = frame.context
        this.frame = frame
        webView?.let { attachView(frame, it) }
        setVisible(wasVisible)
    }

    private fun attachView(frame: FrameLayout, view: WebView) {
        if (view.parent === frame) return
        (view.parent as? ViewGroup)?.removeView(view)
        frame.addView(view)
    }

    internal fun detachFrom(frame: FrameLayout) {
        if (this.frame !== frame) return
        val wasVisible = visible
        this.frame = null
        webView?.let { if (it.parent === frame) frame.removeView(it) }
        context.baseContext = getApplication()
        setVisible(wasVisible)
    }

    /** The activity stopped or started; a pane that's still composed stops playing with it. */
    internal fun setStarted(started: Boolean) {
        val wasVisible = visible
        this.started = started
        setVisible(wasVisible)
    }

    override fun onCleared() {
        webView?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
            view.destroy()
        }
        webView = null
    }
}

/**
 * Secondary docked stream player for unfolded Dual-Stream Mode.
 * Shows the [SecondaryStreamHolder]'s player with independent mute, swap-with-primary, and close controls.
 */
@Composable
fun SecondaryStreamPane(
    embed: Embed,
    holder: SecondaryStreamHolder,
    onSwap: () -> Unit,
    onClose: () -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** A title known for [embed], such as the video's in the list it was picked from. */
    title: String? = null,
) {
    DisposableEffect(holder, onOpenUrl) {
        holder.onOpenUrl = onOpenUrl
        onDispose { if (holder.onOpenUrl === onOpenUrl) holder.onOpenUrl = null }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, holder) {
        val observer = LifecycleEventObserver { _, _ ->
            holder.setStarted(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val label = (title ?: holder.reportedTitle)?.takeIf { it.isNotBlank() } ?: embed.displayId

    Column(
        modifier
            .fillMaxWidth()
            .padding(8.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
            .background(Color.Black),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "2nd stream · ${embed.platformName} · $label",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (holder.canMute && embed.canPlayInSecondSlot()) {
                val muted = holder.muted
                IconButton(onClick = holder::toggleMute, modifier = Modifier.size(34.dp)) {
                    Icon(
                        if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        if (muted) "Unmute secondary stream" else "Mute secondary stream",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            IconButton(onClick = onSwap, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Filled.SwapVert, "Swap with main stream", modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Filled.Close, "Close secondary stream", modifier = Modifier.size(18.dp))
            }
        }
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black), contentAlignment = Alignment.Center) {
            if (!embed.canPlayInSecondSlot()) {
                Text("Can't embed ${embed.platformName} in the 2nd slot", color = Color.White, fontSize = 12.sp)
            } else {
                AndroidView(
                    factory = { FrameLayout(it).apply { holder.attachTo(this) } },
                    onRelease = { holder.detachFrom(it) },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
