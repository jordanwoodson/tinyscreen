package io.github.jordanwoodson.tinyscreen.player

import android.content.Context
import android.media.AudioManager
import androidx.media3.common.Player

/**
 * Pauses [player] for calls while it plays without audio focus ("Play alongside other apps"), since
 * focus is how it would otherwise hear about them, and plays again once the call is over, as it
 * would after a short focus loss.
 */
internal class CallPause(context: Context, private val player: Player) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val executor = context.mainExecutor
    private var pausedForCall = false

    // Anything but MODE_NORMAL is a call: ringing, a phone or VoIP call, call screening
    private val listener = AudioManager.OnModeChangedListener { mode ->
        if (mode != AudioManager.MODE_NORMAL) {
            if (player.playWhenReady) {
                player.pause()
                pausedForCall = true
            }
        } else if (pausedForCall) {
            pausedForCall = false
            // Not if it was stopped meanwhile (sleep timer, stream closed); one that failed still retries
            if (player.playbackState != Player.STATE_IDLE || player.playerError != null) player.play()
        }
    }

    init {
        player.addListener(object : Player.Listener {
            // Played during the call: what happens after it is up to the user
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (playWhenReady) pausedForCall = false
            }
        })
    }

    var enabled = false
        set(value) {
            if (field == value) return
            field = value
            if (value) {
                audio.addOnModeChangedListener(executor, listener)
            } else {
                audio.removeOnModeChangedListener(listener)
                pausedForCall = false
            }
        }
}
