package io.github.jordanwoodson.tinyscreen.player

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceException
import androidx.media3.exoplayer.DefaultLivePlaybackSpeedControl
import androidx.media3.exoplayer.LivePlaybackSpeedControl
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Whether [error] means no answer came back (no connection, a timeout, a connection closed), not an answer the server gave. */
internal fun isConnectionFailure(error: Throwable?): Boolean {
    var cause = error
    while (cause != null) {
        when (cause) {
            is DataSourceException -> if (cause.reason == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                cause.reason == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
            ) {
                return true
            }
            is SocketException, is SocketTimeoutException, is UnknownHostException -> return true
        }
        cause = cause.cause
    }
    return false
}

/**
 * Whether [error] is a connection that stopped answering, which is what a network that passes
 * nothing looks like. Not a connection closed or refused: closing the ones left on the old network
 * after a switch causes those.
 */
internal fun isTimeout(error: Throwable?): Boolean {
    var cause = error
    while (cause != null) {
        if (cause is SocketTimeoutException) return true
        if (cause is DataSourceException && cause.reason == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT) return true
        if (cause is PlaybackException && cause.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT) return true
        cause = cause.cause
    }
    return false
}

/** [isConnectionFailure] for a player error. */
internal fun isConnectionFailure(error: PlaybackException): Boolean =
    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT

/**
 * How long a live stream waits before its [retries]th attempt after a player error: 1, 2 and 4 s,
 * then every 5 s for about two minutes, then every 15 s. A dead zone where Android still calls the
 * network online gives no sign when it ends, so the wait is what a viewer sits through after it.
 */
internal fun liveRetryDelayMs(retries: Int): Long =
    if (retries > LIVE_FAST_RETRIES) 15_000L else (1_000L shl (retries - 1).coerceIn(0, 3)).coerceAtMost(5_000L)

private const val LIVE_FAST_RETRIES = 25

/**
 * Keeps a live stream playing through a short gap in the network (a switch between Wi-Fi and
 * mobile data, a moment without signal). A load that gets no answer is tried again within a
 * second, enough times to outlast the seconds buffered, where Media3 tries three times over three
 * seconds and then fails the player, which throws the buffer away and starts again. Errors the
 * server answered (an expired token) still fail after three tries, so [PlayerHolder] refreshes the
 * stream as soon as before.
 */
@UnstableApi
class LiveLoadErrorPolicy(
    /** A load timed out ([isTimeout]; see `NetworkMonitor.reportNotWorking`). */
    private val onTimeout: () -> Unit = {},
) : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        val delay = super.getRetryDelayMsFor(loadErrorInfo)
        if (delay == C.TIME_UNSET) return delay
        val count = loadErrorInfo.errorCount
        return when {
            isConnectionFailure(loadErrorInfo.exception) -> {
                if (isTimeout(loadErrorInfo.exception)) onTimeout()
                if (count > CONNECTION_RETRIES) C.TIME_UNSET else CONNECTION_RETRY_DELAYS_MS[(count - 1).coerceAtMost(CONNECTION_RETRY_DELAYS_MS.lastIndex)]
            }
            count > DefaultLoadErrorHandlingPolicy.DEFAULT_MIN_LOADABLE_RETRY_COUNT -> C.TIME_UNSET
            else -> delay
        }
    }

    override fun getMinimumLoadableRetryCount(dataType: Int): Int = CONNECTION_RETRIES

    companion object {
        const val CONNECTION_RETRIES = 8
        private val CONNECTION_RETRY_DELAYS_MS = longArrayOf(0, 500, 1_000)
    }
}

/**
 * Media3's live speed control, started afresh whenever playback goes to the live edge: a jump after
 * a stall, the Live button, a retry, a new stream. Media3's own carries what it learned across
 * those. Resuming far behind after a stall, it moves its target to about where playback resumed,
 * and a jump back to the edge doesn't undo that, so it would play at 0.97× to drift back there.
 * (It starts again only when the stream's target changes, or after a seek to a set position.)
 */
@UnstableApi
class LiveEdgeSpeedControl(
    private val create: () -> LivePlaybackSpeedControl = { DefaultLivePlaybackSpeedControl.Builder().build() },
) : LivePlaybackSpeedControl {
    private var delegate = create()
    private var configuration: MediaItem.LiveConfiguration? = null

    override fun setLiveConfiguration(liveConfiguration: MediaItem.LiveConfiguration) {
        configuration = liveConfiguration
        delegate.setLiveConfiguration(liveConfiguration)
    }

    /** Media3 passes [C.TIME_UNSET] when playback goes to the default (live edge) position. */
    override fun setTargetLiveOffsetOverrideUs(liveOffsetUs: Long) {
        if (liveOffsetUs == C.TIME_UNSET) {
            delegate = create()
            configuration?.let(delegate::setLiveConfiguration)
        }
        delegate.setTargetLiveOffsetOverrideUs(liveOffsetUs)
    }

    override fun notifyRebuffer() = delegate.notifyRebuffer()

    override fun getAdjustedPlaybackSpeed(liveOffsetUs: Long, bufferedDurationUs: Long): Float =
        delegate.getAdjustedPlaybackSpeed(liveOffsetUs, bufferedDurationUs)

    override fun getTargetLiveOffsetUs(): Long = delegate.targetLiveOffsetUs
}

/**
 * Decides when a live stream that stalled goes back to the live edge, rather than playing on from
 * where it stopped and catching up at Media3's 4% speed-up, a few minutes for every 10 s behind.
 *
 * A stall counts when playback that was following the edge stops by itself (not for a seek or a
 * pause). The stream jumps once the edge is at least [minGainMs] ahead of where it would land
 * anyway (the gain: the window's default position less the playhead). That is checked at each
 * playlist refresh during the stall, so the backlog isn't downloaded at all, and when it can play
 * again. A refresh from an older copy of the playlist, which some outages bring, gains nothing and
 * doesn't jump. At most twice per stall, and the buffering a jump causes is not a stall, so a
 * network slower than that at loading a segment doesn't keep jumping instead of playing.
 */
internal class LiveStallJumps(private val minGainMs: Long = 3_000L) {
    private var state = Player.STATE_IDLE
    private var stalled = false
    private var jumps = 0
    private var ownJump = false

    /**
     * The player's state is now [newState]; [following] says it was following the live edge and
     * [gainMs] how far a jump to it would go. True: jump now.
     */
    fun onState(newState: Int, following: Boolean, gainMs: Long): Boolean {
        val previous = state
        state = newState
        when (newState) {
            Player.STATE_BUFFERING -> {
                stalled = previous == Player.STATE_READY && following && !ownJump
                jumps = 0
                ownJump = false
            }
            Player.STATE_READY -> {
                val due = stalled && jumps < MAX_JUMPS && gainMs >= minGainMs
                stalled = false
                ownJump = due
                return due
            }
            else -> {
                stalled = false
                ownJump = false
            }
        }
        return false
    }

    /** The live playlist refreshed; a jump to the edge would go [gainMs]. True: jump now, past the backlog. */
    fun onRefresh(gainMs: Long): Boolean {
        if (state != Player.STATE_BUFFERING || !stalled || jumps > 0 || gainMs < minGainMs) return false
        jumps++
        return true
    }

    /** A seek during a stall: one away from the edge ends it. */
    fun onSeek(following: Boolean) {
        if (!following) stalled = false
    }

    /** Paused: behind live is where the viewer chose to be. */
    fun cancel() {
        stalled = false
    }

    /** A new source, or none: its first buffering is a start, not a stall. */
    fun reset() {
        state = Player.STATE_IDLE
        stalled = false
        jumps = 0
        ownJump = false
    }

    private companion object {
        const val MAX_JUMPS = 2
    }
}
