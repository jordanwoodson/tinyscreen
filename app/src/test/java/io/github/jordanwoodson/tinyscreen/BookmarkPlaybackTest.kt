package io.github.jordanwoodson.tinyscreen

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import io.github.jordanwoodson.tinyscreen.player.PlaybackCheckpoint
import io.github.jordanwoodson.tinyscreen.screenshots.FixtureHttp
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.ui.BigscreenViewModel
import io.github.jordanwoodson.tinyscreen.ui.Playback
import io.github.jordanwoodson.tinyscreen.web.WebMediaState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [FixtureHttp::class], instrumentedPackages = ["io.github.jordanwoodson.tinyscreen.net"])
class BookmarkPlaybackTest {
    @Test fun saveUsesDialogOpeningTimeAndReopeningSeeksTheSameWebPage() {
        val app = ApplicationProvider.getApplicationContext<TinyscreenApp>()
        val vm = BigscreenViewModel(app, SavedStateHandle())

        fun awaitWeb(embed: Embed): Playback.Web {
            repeat(200) {
                shadowOf(Looper.getMainLooper()).idle()
                val web = vm.playback.value as? Playback.Web
                if (web?.embed == embed) return web
                Thread.sleep(10)
            }
            error("Expected web playback for ${embed.hash}, got ${vm.playback.value}")
        }

        val first = Embed("vimeo", "123456")
        vm.setEmbed(first)
        val initial = awaitWeb(first)
        vm.onWebMedia(WebMediaState(initial.generation, 42_345L, true, false, "First video"))
        val captured = requireNotNull(vm.captureBookmark())
        vm.onWebMedia(WebMediaState(initial.generation, 50_123L, true, false, "First video"))
        val other = Embed("vimeo", "987654")
        vm.setEmbed(other)
        awaitWeb(other)
        vm.saveBookmark(captured, "My note")
        val bookmark = vm.vodBookmarks.value.single()
        assertEquals(42_345L, bookmark.positionMs)
        assertEquals(first.id, bookmark.embedId)
        assertEquals("First video", bookmark.title)
        assertEquals("My note", bookmark.note)

        vm.openBookmark(bookmark)
        val opened = awaitWeb(bookmark.embed)
        vm.onWebMedia(WebMediaState(opened.generation, 66_789L, true, false, "First video"))
        vm.openBookmark(bookmark)
        val reopened = awaitWeb(bookmark.embed)
        assertTrue(reopened.generation > opened.generation)
        assertEquals(PlaybackCheckpoint(42_345L, true), reopened.restore)
    }
}
