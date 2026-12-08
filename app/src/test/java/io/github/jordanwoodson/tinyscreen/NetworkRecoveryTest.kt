package io.github.jordanwoodson.tinyscreen

import android.app.Application
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLivePlaybackSpeedControl
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo
import io.github.jordanwoodson.tinyscreen.net.Route
import io.github.jordanwoodson.tinyscreen.net.RouteSockets
import io.github.jordanwoodson.tinyscreen.player.LiveEdgeSpeedControl
import io.github.jordanwoodson.tinyscreen.player.LiveLoadErrorPolicy
import io.github.jordanwoodson.tinyscreen.player.LiveStallJumps
import io.github.jordanwoodson.tinyscreen.player.isConnectionFailure
import io.github.jordanwoodson.tinyscreen.player.isTimeout
import io.github.jordanwoodson.tinyscreen.player.liveRetryDelayMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class NetworkRecoveryTest {
    private val wifi = Route(network = 100, transports = 1 shl 1)
    private val mobile = Route(network = 101, transports = 1 shl 0)

    // --- Closing connections left on the old network ---

    private fun ServerSocket.connect(sockets: RouteSockets): Socket {
        val address = InetSocketAddress(InetAddress.getLoopbackAddress(), localPort)
        return sockets.createSocket().apply { connect(address, 2_000) }
    }

    @Test fun aSwitchClosesOnlyTheSocketsOpenedOnTheOldNetwork() {
        ServerSocket(0, 50, InetAddress.getLoopbackAddress()).use { server ->
            val sockets = RouteSockets()
            sockets.moveTo(wifi)
            val onWifi = server.connect(sockets)
            assertEquals("signal changes on the same network close nothing", 0, sockets.moveTo(wifi))
            assertEquals(1, sockets.moveTo(mobile))
            val onMobile = server.connect(sockets)
            assertTrue(onWifi.isClosed)
            assertFalse(onMobile.isClosed)
            assertEquals("already closed", 0, sockets.moveTo(mobile))
            onMobile.close()
        }
    }

    @Test fun noNetworkClosesNothingAndItsSocketsAreLeftAlone() {
        ServerSocket(0, 50, InetAddress.getLoopbackAddress()).use { server ->
            val sockets = RouteSockets()
            sockets.moveTo(wifi)
            val onWifi = server.connect(sockets)
            assertEquals(0, sockets.moveTo(null))
            assertFalse(onWifi.isClosed)
            // Opened with no network known: nothing to compare with, so never closed
            val untracked = server.connect(sockets)
            assertEquals(1, sockets.moveTo(mobile))
            assertTrue(onWifi.isClosed)
            assertFalse(untracked.isClosed)
            untracked.close()
        }
    }

    @Test fun aReadWaitingOnTheOldNetworkFailsAtOnce() {
        ServerSocket(0, 50, InetAddress.getLoopbackAddress()).use { server ->
            val sockets = RouteSockets()
            sockets.moveTo(wifi)
            val socket = server.connect(sockets)
            server.accept().use {
                val failure = AtomicReference<Throwable?>()
                val reading = CountDownLatch(1)
                val done = CountDownLatch(1)
                Thread {
                    reading.countDown()
                    try {
                        socket.getInputStream().read() // the server never writes: this waits
                    } catch (e: IOException) {
                        failure.set(e)
                    }
                    done.countDown()
                }.start()
                reading.await()
                Thread.sleep(100)
                sockets.moveTo(mobile)
                assertTrue("the read is still waiting", done.await(2, TimeUnit.SECONDS))
                assertTrue(failure.get() is SocketException)
            }
        }
    }

    // --- Riding out a short gap ---

    private val spec = DataSpec(Uri.parse("https://example.com/segment.ts"))

    private fun errorInfo(error: IOException, count: Int) =
        LoadErrorInfo(LoadEventInfo(1, spec, 0), MediaLoadData(C.DATA_TYPE_MEDIA), error, count)

    private fun connectionFailed() = HttpDataSource.HttpDataSourceException(
        SocketException("Socket closed"), spec, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, HttpDataSource.HttpDataSourceException.TYPE_READ,
    )

    private fun forbidden() = HttpDataSource.InvalidResponseCodeException(403, "Forbidden", null, emptyMap(), spec, ByteArray(0))

    private fun timedOut() = HttpDataSource.HttpDataSourceException(
        IOException(java.util.concurrent.ExecutionException(java.net.SocketTimeoutException("timeout"))), spec,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, HttpDataSource.HttpDataSourceException.TYPE_OPEN,
    )

    @Test fun liveLoadsWithoutAnAnswerAreRetriedWithinASecondUntilTheBufferWouldBeGone() {
        var reports = 0
        val policy = LiveLoadErrorPolicy { reports++ }
        val delays = (1..LiveLoadErrorPolicy.CONNECTION_RETRIES).map { policy.getRetryDelayMsFor(errorInfo(connectionFailed(), it)) }
        assertEquals(listOf(0L, 500L, 1_000L, 1_000L, 1_000L, 1_000L, 1_000L, 1_000L), delays)
        assertEquals("a closed connection is what a switch does, not a sign of a dead network", 0, reports)
        // How OkHttp's timeout reached the player in a test where Wi-Fi passed nothing
        assertEquals(0L, policy.getRetryDelayMsFor(errorInfo(timedOut(), 1)))
        assertEquals(1, reports)
        assertEquals(C.TIME_UNSET, policy.getRetryDelayMsFor(errorInfo(connectionFailed(), LiveLoadErrorPolicy.CONNECTION_RETRIES + 1)))
        assertEquals(LiveLoadErrorPolicy.CONNECTION_RETRIES, policy.getMinimumLoadableRetryCount(C.DATA_TYPE_MEDIA))
    }

    @Test fun errorsTheServerAnsweredStillFailAfterThreeTries() {
        val policy = LiveLoadErrorPolicy { error("a server answer says nothing about the network") }
        assertEquals(listOf(0L, 1_000L, 2_000L), (1..3).map { policy.getRetryDelayMsFor(errorInfo(forbidden(), it)) })
        assertEquals("a refresh with a new token comes next", C.TIME_UNSET, policy.getRetryDelayMsFor(errorInfo(forbidden(), 4)))
    }

    @Test fun connectionFailuresAreToldFromServerAnswers() {
        assertTrue(isConnectionFailure(connectionFailed()))
        assertTrue(isConnectionFailure(IOException("load failed", java.net.UnknownHostException("example.com"))))
        assertFalse(isConnectionFailure(forbidden()))
        assertFalse(isConnectionFailure(IOException("parse")))
        assertTrue(isConnectionFailure(PlaybackException("timeout", null, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT)))
        assertFalse(isConnectionFailure(PlaybackException("403", null, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)))

        assertTrue(isTimeout(timedOut()))
        assertTrue(isTimeout(PlaybackException("timeout", null, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT)))
        assertFalse(isTimeout(connectionFailed()))
        assertFalse(isTimeout(forbidden()))
    }

    @Test fun liveRetriesStaySecondsApartForTheFirstMinutes() {
        assertEquals(listOf(1_000L, 2_000L, 4_000L, 5_000L, 5_000L), (1..5).map(::liveRetryDelayMs))
        assertEquals(5_000L, liveRetryDelayMs(25))
        assertEquals(15_000L, liveRetryDelayMs(26))
    }

    // --- Back to the live edge ---

    private val target = MediaItem.LiveConfiguration.Builder()
        .setTargetOffsetMs(10_000).setMinPlaybackSpeed(0.97f).setMaxPlaybackSpeed(1.04f).build()

    @Test fun goingToTheLiveEdgeForgetsTheTargetRaisedByStalls() {
        val media3 = DefaultLivePlaybackSpeedControl.Builder().build()
        val ours = LiveEdgeSpeedControl()
        for (control in listOf(media3, ours)) {
            control.setLiveConfiguration(target)
            repeat(4) { control.notifyRebuffer() }
            assertEquals(12_000_000L, control.targetLiveOffsetUs)
            control.setTargetLiveOffsetOverrideUs(C.TIME_UNSET) // a seek to the live edge
        }
        assertEquals("Media3's own keeps it", 12_000_000L, media3.targetLiveOffsetUs)
        assertEquals(10_000_000L, ours.targetLiveOffsetUs)
        // A seek to a set position is Media3's own business
        ours.setTargetLiveOffsetOverrideUs(30_000_000L)
        assertEquals(30_000_000L, ours.targetLiveOffsetUs)
    }

    private val ready = Player.STATE_READY
    private val buffering = Player.STATE_BUFFERING

    /** A stream that has started and is playing at the live edge. */
    private fun playing() = LiveStallJumps().apply {
        onState(buffering, following = false, gainMs = 0)
        onState(ready, following = true, gainMs = 0)
    }

    @Test fun aShortStallPlaysOnAndCatchesUpBySpeed() {
        val jumps = playing()
        jumps.onState(buffering, following = true, gainMs = 0)
        assertFalse(jumps.onRefresh(gainMs = 1_000))
        assertFalse(jumps.onState(ready, following = true, gainMs = 2_000))
    }

    @Test fun aLongStallJumpsAtTheFirstRefreshThatMovesTheEdgeOn() {
        val jumps = playing()
        jumps.onState(buffering, following = true, gainMs = 0)
        // An older copy of the playlist, as a failed reload can bring: the edge is behind the playhead
        assertFalse(jumps.onRefresh(gainMs = -4_850))
        assertTrue(jumps.onRefresh(gainMs = 15_000))
        assertFalse("once per stall", jumps.onRefresh(gainMs = 4_000))
        assertFalse(jumps.onState(ready, following = true, gainMs = 500))
    }

    @Test fun withoutARefreshItJumpsWhenItCanPlayAndThatJumpsBufferingIsNoStall() {
        val jumps = playing()
        jumps.onState(buffering, following = true, gainMs = 0)
        assertTrue(jumps.onState(ready, following = true, gainMs = 10_000))
        // Loading the live edge takes long enough to fall behind again: it plays when it can
        jumps.onState(buffering, following = true, gainMs = 0)
        assertFalse(jumps.onRefresh(gainMs = 5_000))
        assertFalse(jumps.onState(ready, following = true, gainMs = 5_000))
        // A later stall counts again
        jumps.onState(buffering, following = true, gainMs = 0)
        assertTrue(jumps.onRefresh(gainMs = 4_000))
    }

    @Test fun aSecondJumpOnlyWhenItCanPlayAndStillGains() {
        val jumps = playing()
        jumps.onState(buffering, following = true, gainMs = 0)
        assertTrue(jumps.onRefresh(gainMs = 8_000))
        // The outage went on after that refresh
        assertTrue(jumps.onState(ready, following = true, gainMs = 12_000))
    }

    @Test fun startingRewindingOrPausingIsNotAStallToRecoverFrom() {
        val starting = LiveStallJumps()
        starting.onState(buffering, following = true, gainMs = 0)
        assertFalse(starting.onRefresh(gainMs = 10_000))
        assertFalse(starting.onState(ready, following = true, gainMs = 10_000))

        val rewound = playing()
        rewound.onState(buffering, following = false, gainMs = 30_000)
        assertFalse(rewound.onRefresh(gainMs = 30_000))

        val seekedBack = playing()
        seekedBack.onState(buffering, following = true, gainMs = 0)
        seekedBack.onSeek(following = false)
        assertFalse(seekedBack.onRefresh(gainMs = 30_000))

        val paused = playing()
        paused.onState(buffering, following = true, gainMs = 0)
        paused.cancel()
        assertFalse(paused.onState(ready, following = true, gainMs = 60_000))

        // A new source (a token refresh, Twitch's full quality after a preroll) starts from the edge anyway
        val newSource = playing()
        newSource.reset()
        newSource.onState(buffering, following = true, gainMs = 0)
        assertFalse(newSource.onRefresh(gainMs = 10_000))
    }

    @Test fun aPauseDoesNotHideTheNextStall() {
        val jumps = playing()
        jumps.cancel() // paused, then played on from READY without a state change
        jumps.onState(buffering, following = true, gainMs = 0)
        assertTrue(jumps.onRefresh(gainMs = 4_000))
    }
}
