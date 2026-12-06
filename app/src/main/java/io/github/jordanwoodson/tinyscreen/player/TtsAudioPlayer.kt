package io.github.jordanwoodson.tinyscreen.player

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import io.github.jordanwoodson.tinyscreen.net.Http
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight audio-only player for in-app TTS donation clips ([io.github.jordanwoodson.tinyscreen.chat.PaidEvent.audioUrl]).
 * Plays without claiming audio focus so it mixes cleanly alongside the active stream.
 */
@OptIn(UnstableApi::class)
class TtsAudioPlayer(context: Context) {
    private val appContext = context.applicationContext
    private var exo: ExoPlayer? = null

    private val _playingUrl = MutableStateFlow<String?>(null)
    val playingUrl: StateFlow<String?> = _playingUrl.asStateFlow()

    private fun obtain(): ExoPlayer = exo ?: ExoPlayer.Builder(appContext)
        .setMediaSourceFactory(DefaultMediaSourceFactory(OkHttpDataSource.Factory(Http.publicClient).setUserAgent(Http.MOBILE_UA)))
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                .build(),
            false,
        )
        .build()
        .also { player ->
            player.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE) {
                        _playingUrl.value = null
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    Log.w(TAG, "TTS playback failed: ${error.message}")
                    _playingUrl.value = null
                }
            })
            exo = player
        }

    fun toggle(url: String) {
        if (_playingUrl.value == url) {
            stop()
            return
        }
        val player = obtain()
        _playingUrl.value = url
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
        player.play()
    }

    fun stop() {
        _playingUrl.value = null
        exo?.stop()
        exo?.clearMediaItems()
    }

    private companion object {
        const val TAG = "TtsAudioPlayer"
    }
}
