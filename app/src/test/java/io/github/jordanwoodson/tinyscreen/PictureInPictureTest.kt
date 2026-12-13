package io.github.jordanwoodson.tinyscreen

import android.content.ComponentName
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.jordanwoodson.tinyscreen.player.PlaybackService
import io.github.jordanwoodson.tinyscreen.screenshots.FixtureHttp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [FixtureHttp::class], instrumentedPackages = ["io.github.jordanwoodson.tinyscreen.net"])
class PictureInPictureTest {
    private val app = ApplicationProvider.getApplicationContext<TinyscreenApp>()
    private val player get() = app.graph.player.player

    private fun playingInPip(check: ActivityScenario<MainActivity>.() -> Unit) {
        shadowOf(app).declareComponentUnbindable(ComponentName(app, PlaybackService::class.java))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            assertTrue(app.graph.settings.settings.value.backgroundPlayback)
            player.play()
            scenario.moveToState(Lifecycle.State.STARTED)
            scenario.onActivity { it.onPictureInPictureModeChanged(true, it.resources.configuration) }
            assertTrue(player.playWhenReady)
            scenario.check()
        }
    }

    private fun ActivityScenario<MainActivity>.exitPip() {
        onActivity { it.onPictureInPictureModeChanged(false, it.resources.configuration) }
    }

    @Test fun closingPipAfterTheActivityStopsEndsPlayback() = playingInPip {
        moveToState(Lifecycle.State.CREATED)
        // Turning the display off can stop the activity while PiP is still open.
        assertTrue(player.playWhenReady)
        exitPip()
        assertFalse(player.playWhenReady)
    }

    @Test fun closingPipBeforeTheActivityStopsEndsPlayback() = playingInPip {
        exitPip()
        moveToState(Lifecycle.State.CREATED)
        assertFalse(player.playWhenReady)
    }

    @Test fun expandingPipThenLeavingNormallyKeepsBackgroundAudio() = playingInPip {
        exitPip()
        moveToState(Lifecycle.State.RESUMED)
        assertTrue(player.playWhenReady)
        moveToState(Lifecycle.State.CREATED)
        assertTrue(player.playWhenReady)
    }

    @Test fun expandingPipCanResumeTheActivityBeforeTheModeChanges() = playingInPip {
        moveToState(Lifecycle.State.RESUMED)
        exitPip()
        moveToState(Lifecycle.State.CREATED)
        assertTrue(player.playWhenReady)
    }
}
