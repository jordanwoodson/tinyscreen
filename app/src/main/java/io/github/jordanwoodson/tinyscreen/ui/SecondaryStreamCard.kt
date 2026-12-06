package io.github.jordanwoodson.tinyscreen.ui

import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.jordanwoodson.tinyscreen.TinyscreenApp
import io.github.jordanwoodson.tinyscreen.net.Http
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.web.DGG_ORIGIN
import io.github.jordanwoodson.tinyscreen.web.createWebView
import io.github.jordanwoodson.tinyscreen.web.iframeHtml
import io.github.jordanwoodson.tinyscreen.web.isHttpUri

/**
 * Secondary docked stream player for unfolded Dual-Stream Mode.
 * Renders the second stream's embed with independent mute, swap-with-primary, and close controls.
 */
@Composable
fun SecondaryStreamPane(
    embed: Embed,
    onSwap: () -> Unit,
    onClose: () -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val graph = (context.applicationContext as TinyscreenApp).graph
    var muted by remember(embed.hash) { mutableStateOf(true) }
    val url = remember(embed) {
        embed.webEmbedUrl()?.let { base ->
            // Start muted so it doesn't clash with the main stream until unmuted
            if ("youtube.com/embed/" in base && "mute=" !in base) "$base&mute=1"
            else if ("player.twitch.tv" in base && "muted=" !in base) "$base&muted=true"
            else if ("player.kick.com" in base && "muted=" !in base) "$base&muted=true"
            else base
        }
    }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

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
                "2nd stream · ${embed.platformName} · ${embed.displayId}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = {
                muted = !muted
                webViewRef?.evaluateJavascript(
                    "document.querySelectorAll('iframe').forEach(function(f){try{f.contentWindow.document.querySelectorAll('video,audio').forEach(function(m){m.muted=$muted;});}catch(e){}});",
                    null,
                )
            }, modifier = Modifier.size(34.dp)) {
                Icon(
                    if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    if (muted) "Unmute secondary stream" else "Mute secondary stream",
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onSwap, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Filled.SwapVert, "Swap with main stream", modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Filled.Close, "Close secondary stream", modifier = Modifier.size(18.dp))
            }
        }
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black), contentAlignment = Alignment.Center) {
            if (url == null) {
                Text("Can't embed ${embed.platformName} in the 2nd slot", color = Color.White, fontSize = 12.sp)
            } else {
                val view = remember(embed.hash) {
                    createWebView(
                        context,
                        adblock = { graph.settings.settings.value.adblock },
                        userAgent = Http.DESKTOP_UA,
                        onNavigate = { uri ->
                            if (isHttpUri(uri)) onOpenUrl(uri.toString())
                            true
                        },
                    )
                }
                LaunchedEffect(view, url) {
                    webViewRef = view
                    view.loadDataWithBaseURL("$DGG_ORIGIN/bigscreen", iframeHtml(url), "text/html", "utf-8", null)
                }
                DisposableEffect(view) {
                    onDispose {
                        if (webViewRef === view) webViewRef = null
                        view.stopLoading()
                        view.destroy()
                    }
                }
                AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
            }
        }
    }
}
