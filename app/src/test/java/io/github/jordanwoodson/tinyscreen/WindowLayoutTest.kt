package io.github.jordanwoodson.tinyscreen

import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import io.github.jordanwoodson.tinyscreen.ui.EdgeInsets
import io.github.jordanwoodson.tinyscreen.ui.Fold
import io.github.jordanwoodson.tinyscreen.ui.ScreenLayout
import io.github.jordanwoodson.tinyscreen.ui.WindowShape
import io.github.jordanwoodson.tinyscreen.ui.besideChatWidthRange
import io.github.jordanwoodson.tinyscreen.ui.besideVideoHeight
import io.github.jordanwoodson.tinyscreen.ui.clearOfCutouts
import io.github.jordanwoodson.tinyscreen.ui.computePortraitLayout
import io.github.jordanwoodson.tinyscreen.ui.shelfCardColumns
import io.github.jordanwoodson.tinyscreen.ui.stackedVideoHeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sizes are the Pixel 11 Pro Fold's: a 1080x2342 cover screen and a 2076x2152 inner one, both at 390 dpi. */
class WindowLayoutTest {
    private val cover = WindowShape(widthDp = 443, heightDp = 960)
    private val inner = WindowShape(widthDp = 851, heightDp = 882)
    private val innerTurned = WindowShape(widthDp = 882, heightDp = 851)

    @Test
    fun `the cover screen uses the phone layouts`() {
        assertEquals(ScreenLayout.Portrait, cover.layout(chatBeside = false))
        assertEquals(ScreenLayout.Landscape, WindowShape(960, 443).layout(chatBeside = false))
        // The unfolded setting is about the inner screen only
        assertEquals(ScreenLayout.Portrait, cover.layout(chatBeside = true))
        assertFalse(cover.canChooseUnfolded())
    }

    @Test
    fun `the inner screen uses the unfolded layouts whichever way it's held`() {
        for (shape in listOf(inner, innerTurned)) {
            assertEquals(ScreenLayout.Stacked, shape.layout(chatBeside = false))
            assertEquals(ScreenLayout.Beside, shape.layout(chatBeside = true))
            assertTrue(shape.canChooseUnfolded())
        }
    }

    @Test
    fun `half open, the fold decides the layout`() {
        val tabletop = innerTurned.copy(fold = Fold(horizontal = true, position = 1038))
        assertEquals(ScreenLayout.Stacked, tabletop.layout(chatBeside = true))
        assertTrue(tabletop.tabletop)
        assertFalse(tabletop.canChooseUnfolded())

        val book = inner.copy(fold = Fold(horizontal = false, position = 1038))
        assertEquals(ScreenLayout.Beside, book.layout(chatBeside = false))
        assertFalse(book.tabletop)
    }

    @Test
    fun `chat under the video needs room below the chosen video height, between the system bars`() {
        // The inner screen with its status bar and gesture handle
        val flat = inner.copy(barsDp = 64)
        assertTrue(flat.stackedFits(0.45f))
        assertTrue(flat.stackedFits(9f / 16f))
        // A large video shrinks to keep chat's minimum, so it fits wherever 16:9 does
        assertTrue(flat.stackedFits(0.68f))
        assertTrue(flat.canChooseUnfolded(0.68f))
        assertEquals(ScreenLayout.Stacked, flat.layout(chatBeside = false, videoHeightRatio = 0.68f))
        assertEquals(ScreenLayout.Stacked, flat.layout(chatBeside = false, videoHeightRatio = 0.45f))
        // The bars count: a short wide window fits chat under a compact video only without them
        val wide = WindowShape(widthDp = 1000, heightDp = 800)
        assertTrue(wide.stackedFits(0.45f))
        assertFalse(wide.copy(barsDp = 64).stackedFits(0.45f))
        assertFalse(wide.stackedFits(9f / 16f))
    }

    @Test
    fun `half open, the video ends at the hinge even when the keyboard leaves chat little room`() {
        val minChat = 840
        // Keyboard up: 1100px left, chat's minimum would push the video's bottom above the hinge
        assertEquals(1038, stackedVideoHeight(foldY = 1038, width = 2152, height = 1100, ratio = 9f / 16f, minChat = minChat))
        // Never past the window
        assertEquals(900, stackedVideoHeight(foldY = 1038, width = 2152, height = 900, ratio = 9f / 16f, minChat = minChat))
        // Flat, the video gives way to chat instead
        assertEquals(260, stackedVideoHeight(foldY = null, width = 2076, height = 1100, ratio = 9f / 16f, minChat = minChat))
        assertEquals(1168, stackedVideoHeight(foldY = null, width = 2076, height = 2100, ratio = 9f / 16f, minChat = minChat))
    }

    @Test
    fun `one side of a split screen is a phone again`() {
        assertEquals(ScreenLayout.Portrait, WindowShape(421, 882).layout(chatBeside = true))
        assertEquals(ScreenLayout.Landscape, WindowShape(882, 421).layout(chatBeside = false))
    }

    @Test
    fun `a wide tablet has no room for chat under a full-width video`() {
        val tablet = WindowShape(widthDp = 1280, heightDp = 800)
        assertEquals(ScreenLayout.Beside, tablet.layout(chatBeside = false))
        assertFalse(tablet.canChooseUnfolded())
    }

    @Test
    fun `a hinge only counts where it divides the window`() {
        assertEquals(Fold(horizontal = false, position = 1038), WindowShape.foldAt(false, 1038, 1038, 2076))
        // A hinge with a gap is taken at its middle
        assertEquals(Fold(horizontal = true, position = 1050), WindowShape.foldAt(true, 1000, 1100, 2100))
        // A split-screen window that ends at the hinge
        assertNull(WindowShape.foldAt(false, 0, 0, 1026))
        assertNull(WindowShape.foldAt(false, 1026, 1026, 1026))
        assertNull(WindowShape.foldAt(true, 0, 0, 0))
    }

    @Test
    fun `a pane steps out from under the corner camera along its longer side`() {
        // The inner screen turned sideways puts the camera in the bottom right corner
        val camera = IntRect(2016, 1940, 2152, 2076)
        val wideChat = IntRect(756, 1038, 2152, 2076)
        assertEquals(EdgeInsets(right = 136), clearOfCutouts(wideChat, listOf(camera)))

        // Upright it's in the top right corner, over the top of a tall chat column
        val cameraUpright = IntRect(1940, 0, 2076, 136)
        val tallChat = IntRect(1330, 80, 2076, 2076)
        assertEquals(EdgeInsets(top = 56), clearOfCutouts(tallChat, listOf(cameraUpright)))
    }

    @Test
    fun `panes away from the camera stay where they are`() {
        val camera = IntRect(1940, 0, 2076, 136)
        assertEquals(EdgeInsets(), clearOfCutouts(IntRect(0, 1248, 756, 2076), listOf(camera)))
        assertEquals(EdgeInsets(), clearOfCutouts(IntRect(0, 136, 2076, 2076), listOf(camera)))
        // Displays without a cutout report empty rectangles
        assertEquals(EdgeInsets(), clearOfCutouts(IntRect(0, 0, 2076, 2076), listOf(IntRect(0, 0, 0, 0))))
        assertEquals(EdgeInsets(), clearOfCutouts(IntRect(0, 0, 2076, 2076), emptyList()))
    }

    @Test
    fun `portrait keeps chat generously sized when the keyboard pops up`() {
        // Standard phone (412dp wide, 515dp left above a 340dp keyboard + status bar)
        val layout = computePortraitLayout(
            width = 412,
            height = 515,
            chatOnly = false,
            keyboardOpen = true,
            controlsHeight = 44,
            topEmbedsHeight = 38,
            miniBarHeight = 48,
            minChatHeight = 320,
            minVideoHeight = 96,
            minChatWithMiniBar = 200,
        )
        assertFalse(layout.showControls)
        assertFalse(layout.showTopEmbeds)
        assertFalse(layout.showMiniBar)
        assertEquals(195, layout.videoHeight)
        assertEquals(320, layout.chatHeight)
    }

    @Test
    fun `portrait falls back to mini player bar on short screens when typing`() {
        // Short phone (390dp wide, 380dp left above keyboard -> 60dp for video is below 96dp min)
        val layout = computePortraitLayout(
            width = 390,
            height = 380,
            chatOnly = false,
            keyboardOpen = true,
            controlsHeight = 44,
            topEmbedsHeight = 38,
            miniBarHeight = 48,
            minChatHeight = 320,
            minVideoHeight = 96,
            minChatWithMiniBar = 200,
        )
        assertEquals(0, layout.videoHeight)
        assertTrue(layout.showMiniBar)
        assertFalse(layout.showControls)
        assertFalse(layout.showTopEmbeds)
        assertEquals(332, layout.chatHeight)
    }

    @Test
    fun `portrait hides even the mini bar in tiny split-screen with keyboard`() {
        val layout = computePortraitLayout(
            width = 390,
            height = 220,
            chatOnly = false,
            keyboardOpen = true,
            controlsHeight = 44,
            topEmbedsHeight = 38,
            miniBarHeight = 48,
            minChatHeight = 320,
            minVideoHeight = 96,
            minChatWithMiniBar = 200,
        )
        assertEquals(0, layout.videoHeight)
        assertFalse(layout.showMiniBar)
        assertEquals(220, layout.chatHeight)
    }

    @Test
    fun `portrait shows full 16 by 9 video, controls and top embeds when keyboard is closed`() {
        val layout = computePortraitLayout(
            width = 412,
            height = 850,
            chatOnly = false,
            keyboardOpen = false,
            controlsHeight = 44,
            topEmbedsHeight = 38,
            miniBarHeight = 48,
            minChatHeight = 220,
            minVideoHeight = 96,
            minChatWithMiniBar = 200,
        )
        assertEquals(231, layout.videoHeight)
        assertFalse(layout.showMiniBar)
        assertTrue(layout.showControls)
        assertTrue(layout.showTopEmbeds)
        assertEquals(537, layout.chatHeight)
    }

    @Test
    fun `portrait respects custom video height ratios for compact and large presets`() {
        val compact = computePortraitLayout(
            width = 420,
            height = 850,
            chatOnly = false,
            keyboardOpen = false,
            controlsHeight = 0,
            topEmbedsHeight = 0,
            miniBarHeight = 48,
            minChatHeight = 220,
            minVideoHeight = 96,
            minChatWithMiniBar = 200,
            videoHeightRatio = 9f / 21f,
        )
        assertEquals(180, compact.videoHeight)
        assertEquals(670, compact.chatHeight)

        val large = computePortraitLayout(
            width = 400,
            height = 850,
            chatOnly = false,
            keyboardOpen = false,
            controlsHeight = 44,
            topEmbedsHeight = 38,
            miniBarHeight = 48,
            minChatHeight = 220,
            minVideoHeight = 96,
            minChatWithMiniBar = 200,
            videoHeightRatio = 10f / 16f,
        )
        assertEquals(250, large.videoHeight)
        assertEquals(518, large.chatHeight)
    }

    @Test
    fun `chat-only mode hides video and collapses top embeds when keyboard opens`() {
        val closed = computePortraitLayout(
            width = 412,
            height = 850,
            chatOnly = true,
            keyboardOpen = false,
            controlsHeight = 44,
            topEmbedsHeight = 38,
            miniBarHeight = 48,
            minChatHeight = 220,
            minVideoHeight = 96,
            minChatWithMiniBar = 200,
        )
        assertEquals(0, closed.videoHeight)
        assertTrue(closed.showMiniBar)
        assertTrue(closed.showTopEmbeds)
        assertEquals(764, closed.chatHeight)

        val open = computePortraitLayout(
            width = 412,
            height = 515,
            chatOnly = true,
            keyboardOpen = true,
            controlsHeight = 44,
            topEmbedsHeight = 38,
            miniBarHeight = 48,
            minChatHeight = 320,
            minVideoHeight = 96,
            minChatWithMiniBar = 200,
        )
        assertEquals(0, open.videoHeight)
        assertTrue(open.showMiniBar)
        assertFalse(open.showTopEmbeds)
        assertEquals(467, open.chatHeight)
    }

    @Test
    fun `cards under the video come as many across as fit, in a count the 12-column grid divides by`() {
        // One page of the half-open inner screen, the column beside chat, the same with chat at its narrowest
        assertEquals(2, shelfCardColumns(425.dp))
        assertEquals(3, shelfCardColumns(525.dp))
        assertEquals(3, shelfCardColumns(560.dp))
        // A tablet's column
        assertEquals(4, shelfCardColumns(700.dp))
        assertEquals(4, shelfCardColumns(800.dp))
        assertEquals(6, shelfCardColumns(1000.dp))
        for (width in 300..1400 step 20) assertEquals(0, 12 % shelfCardColumns(width.dp))
    }

    @Test
    fun `without the browse pane the video takes the column the details don't use`() {
        // The inner screen's video column beside a 50% chat: about 1030 x 2000 px
        val width = 1030
        val height = 2000
        val minDetails = 343
        // With the browse pane the video keeps its ratio and the details fill the rest
        assertEquals(464, besideVideoHeight(width, height, 0.45f, minDetails))
        assertEquals(579, besideVideoHeight(width, height, 9f / 16f, minDetails))
        // Details only as tall as their content: the video grows down to them, so nothing is left empty
        assertEquals(height - 420, besideVideoHeight(width, height, 0.45f, minDetails, detailsContentHeight = 420))
        // Details taller than what the ratio leaves keep the video at its ratio, never smaller
        assertEquals(464, besideVideoHeight(width, height, 0.45f, minDetails, detailsContentHeight = 1800))
        // A short column still leaves the details their minimum
        assertEquals(500 - minDetails, besideVideoHeight(width, 500, 9f / 16f, minDetails))
    }

    @Test
    fun `chat width slider covers only what beside layout can draw`() {
        // The Fold's inner screen: chat keeps 280dp and the video 360dp plus the grip gutter
        val inner = besideChatWidthRange(852f)!!
        assertEquals(280f / 852f, inner.start, 0.001f)
        assertEquals((852f - 360f - 8f) / 852f, inner.endInclusive, 0.001f)
        // A wide tablet is limited by the slider's own bounds
        val wide = besideChatWidthRange(2000f)!!
        assertEquals(0.15f, wide.start, 0.001f)
        assertEquals(0.7f, wide.endInclusive, 0.001f)
        // Too narrow for both minimums: no range, so no slider
        assertNull(besideChatWidthRange(600f))
        assertNull(besideChatWidthRange(0f))
    }
}
