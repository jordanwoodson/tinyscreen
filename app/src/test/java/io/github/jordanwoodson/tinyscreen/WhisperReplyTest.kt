package io.github.jordanwoodson.tinyscreen

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jordanwoodson.tinyscreen.chat.ChatLine
import io.github.jordanwoodson.tinyscreen.chat.ui.ChatLineView
import io.github.jordanwoodson.tinyscreen.chat.ui.LineActions
import io.github.jordanwoodson.tinyscreen.chat.ui.LineContext
import io.github.jordanwoodson.tinyscreen.chat.ui.MessageMenuSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A whisper shown in public chat is answered privately: the row hands the panel the whole line, and the menu says so. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class WhisperReplyTest {
    @get:Rule val compose = createEmptyComposeRule()

    private fun show(content: @Composable () -> Unit) {
        Robolectric.buildActivity(ComponentActivity::class.java).setup().get().setContent(content = content)
    }

    private val ctx = LineContext(
        me = null, flairs = emptyMap(), fontSize = 14.sp, emoteScale = 1f, showTime = false,
        timeFormat = java.text.DateFormat.getTimeInstance(), hideFlairs = false, animate = false,
        greentext = true, formatEmbeds = true, tags = emptyMap(), spotlights = emptySet(),
    )

    private fun swipeReply(line: ChatLine.User): ChatLine.User? {
        var replied: ChatLine.User? = null
        val actions = LineActions(onUser = {}, onEmbed = {}, onUrl = {}, onReveal = {}, onEvent = {}, onQuickReply = { replied = it })
        show { ChatLineView(line, ctx, actions, emptyMap()) }
        compose.onNodeWithText(line.raw, substring = true).performTouchInput {
            // Past the 56 dp the row needs, whatever the width of the text node
            swipeRight(startX = left + 1f, endX = left + 200.dp.toPx(), durationMillis = 300)
        }
        compose.waitForIdle()
        return replied
    }

    @Test
    fun swipingAWhisperHandsOverTheWhisperLine() {
        val line = userLine("Alice", "psst over here", whisper = true)
        val replied = swipeReply(line)
        assertSame(line, replied)
        assertEquals(true, replied?.whisper)
    }

    @Test
    fun swipingAPublicMessageStillReplies() {
        val line = userLine("Bob", "public hello")
        assertSame(line, swipeReply(line))
    }

    private fun menuReply(line: ChatLine.User, label: String): Int {
        var replies = 0
        show {
            MessageMenuSheet(line, me = null, spotlit = false, onReply = { replies++ }, onUser = {}, onSpotlight = {}, onRemoveSpotlight = {}, onDismiss = {})
        }
        compose.onNodeWithText(label).performClick()
        compose.waitForIdle()
        return replies
    }

    @Test
    fun theMenuOffersAPrivateReplyOnAWhisper() {
        assertEquals(1, menuReply(userLine("Alice", "psst", whisper = true), "Reply privately"))
    }

    @Test
    fun theMenuKeepsPlainReplyOnPublicMessages() {
        assertEquals(1, menuReply(userLine("Bob", "hello"), "Reply"))
    }
}
