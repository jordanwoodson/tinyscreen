package io.github.jordanwoodson.tinyscreen.chat.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.jordanwoodson.tinyscreen.net.Http
import io.github.jordanwoodson.tinyscreen.ui.theme.LocalChatPalette
import io.github.jordanwoodson.tinyscreen.net.isHostOrSubdomain
import io.github.jordanwoodson.tinyscreen.stream.resolvers.get
import io.github.jordanwoodson.tinyscreen.stream.resolvers.string
import kotlinx.coroutines.CancellationException
import java.util.Collections

private val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "gif")
private val IMAGE_HOSTS = setOf("i.imgur.com", "i.redd.it", "pbs.twimg.com", "media.tenor.com", "cdn.discordapp.com", "media.discordapp.net")

/** True when [url] points directly at a previewable image file or known image CDN. */
fun isDirectImageUrl(url: String): Boolean {
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return false
    val host = uri.host?.lowercase().orEmpty()
    val path = uri.path.orEmpty().lowercase()
    val ext = path.substringAfterLast('.', "")
    if (ext in IMAGE_EXTENSIONS && '.' in path.substringAfterLast('/')) return true
    if (IMAGE_HOSTS.any { isHostOrSubdomain(host, it) } && !path.endsWith(".mp4") && !path.endsWith(".webm")) return true
    return false
}

data class LinkPreviewMeta(val title: String, val author: String?, val thumbnailUrl: String?)

/** Lightweight cached YouTube oEmbed metadata fetcher for optional inline link previews. */
object LinkPreviewCache {
    private val cache = Collections.synchronizedMap(object : LinkedHashMap<String, LinkPreviewMeta?>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LinkPreviewMeta?>?): Boolean = size > 120
    })

    suspend fun youtube(videoId: String): LinkPreviewMeta? {
        if (cache.containsKey(videoId)) return cache[videoId]
        val meta = try {
            val watch = "https://www.youtube.com/watch?v=${Uri.encode(videoId)}"
            val body = Http.getString("https://www.youtube.com/oembed?format=json&url=${Uri.encode(watch)}", okClient = Http.publicClient)
            val json = Http.json.parseToJsonElement(body)
            val title = json["title"].string?.takeIf { it.isNotBlank() } ?: return null
            LinkPreviewMeta(
                title = title,
                author = json["author_name"].string?.takeIf { it.isNotBlank() },
                thumbnailUrl = json["thumbnail_url"].string ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        cache[videoId] = meta
        return meta
    }
}

@Composable
fun InlineYouTubePreview(videoId: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var meta by remember(videoId) { mutableStateOf<LinkPreviewMeta?>(null) }
    LaunchedEffect(videoId) { meta = LinkPreviewCache.youtube(videoId) }
    val info = meta ?: return
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier.fillMaxWidth().padding(top = 4.dp).clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            info.thumbnailUrl?.let { thumb ->
                AsyncImage(
                    model = thumb,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.width(80.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(6.dp)),
                )
                Spacer(Modifier.width(8.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(info.title, color = LocalChatPalette.current.bright, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                info.author?.let {
                    Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Pinch-zoomable full-screen image lightbox that keeps stream & chat alive underneath. */
@Composable
fun ImageLightboxOverlay(url: String, onOpenExternal: (String) -> Unit, onDismiss: () -> Unit) {
    BackHandler(onBack = onDismiss)
    var scale by remember(url) { mutableFloatStateOf(1f) }
    var offset by remember(url) { mutableStateOf(Offset.Zero) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.92f))
            .clickable(onClick = onDismiss),
    ) {
        AsyncImage(
            model = url,
            contentDescription = "Image preview",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(url) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 5f)
                        scale = nextScale
                        offset = if (nextScale > 1f) offset + pan else Offset.Zero
                    }
                }
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y,
                ),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .align(Alignment.TopEnd),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // On a dark disc of their own, so they show over a white image as well as a dark one
            val onImage = IconButtonDefaults.filledIconButtonColors(containerColor = Color.Black.copy(alpha = 0.6f), contentColor = Color.White)
            FilledIconButton(onClick = { onOpenExternal(url) }, colors = onImage) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, "Open in browser", modifier = Modifier.size(22.dp))
            }
            FilledIconButton(onClick = onDismiss, colors = onImage) {
                Icon(Icons.Filled.Close, "Close preview", modifier = Modifier.size(24.dp))
            }
        }
    }
}
