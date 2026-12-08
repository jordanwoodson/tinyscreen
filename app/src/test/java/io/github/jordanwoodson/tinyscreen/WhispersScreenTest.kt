package io.github.jordanwoodson.tinyscreen

import android.content.ComponentName
import android.content.Intent
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.jordanwoodson.tinyscreen.MainActivity
import io.github.jordanwoodson.tinyscreen.TinyscreenApp
import io.github.jordanwoodson.tinyscreen.chat.ChatRepository
import io.github.jordanwoodson.tinyscreen.chat.Conversation
import io.github.jordanwoodson.tinyscreen.chat.WhisperMessage
import io.github.jordanwoodson.tinyscreen.chat.ui.WhispersScreen
import io.github.jordanwoodson.tinyscreen.player.PlaybackService
import io.github.jordanwoodson.tinyscreen.screenshots.FixtureHttp
import io.github.jordanwoodson.tinyscreen.settings.AppTheme
import io.github.jordanwoodson.tinyscreen.settings.ThemeMode
import io.github.jordanwoodson.tinyscreen.ui.theme.TinyscreenTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The conversation screen's scrolling, back and keyboard behaviour, with a fake inbox. Takes no pictures. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [FixtureHttp::class], instrumentedPackages = ["io.github.jordanwoodson.tinyscreen.net"])
class WhispersScreenTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val history = (0 until 40).map { WhisperMessage(100L + it, "Alice", "Jordan", "line number $it", 1_000L + it) }

    private val inbox = object : ChatRepository.WhisperHttp {
        override suspend fun inbox(nick: String): List<WhisperMessage> = history
        override suspend fun conversations(search: String?): List<Conversation> = emptyList()
        override suspend fun unreadCount(): Int? = null
        override suspend fun markRead(messageId: Long) = Unit
    }

    @Test fun readingAConversation() {
        RuntimeEnvironment.setQualifiers("en-rUS-w443dp-h961dp-port-notnight-390dpi")
        val app = ApplicationProvider.getApplicationContext<TinyscreenApp>()
        shadowOf(app).declareComponentUnbindable(ComponentName(app, PlaybackService::class.java))
        val chat = app.graph.chat
        ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java)).use { scenario ->
            chat.stop()
            chat.whisperHttp = inbox
            runBlocking { chat.receive("""ME {"id":1,"nick":"Jordan","roles":[],"features":[]}""") }
            chat.openWhisper("Alice")
            var closed = false
            scenario.onActivity { activity ->
                activity.setContent {
                    TinyscreenTheme(theme = AppTheme.Dgg, themeMode = ThemeMode.Dark) {
                        WhispersScreen(inPip = false, onBack = { closed = true }, onLogin = {})
                    }
                }
            }

            // Opens at the newest message
            waitFor("line number 39")
            compose.onNodeWithText("line number 39").assertIsDisplayed()
            assertEquals(0, compose.onAllNodes(hasText("line number 0")).fetchSemanticsNodes().size)

            // A whisper while reading further up doesn't move the list; a pill offers the way down
            compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
            compose.waitForIdle()
            runBlocking { chat.receive("""PRIVMSG {"nick":"Alice","data":"brand new","timestamp":5000,"messageid":500}""") }
            waitFor("1 new")
            compose.onNodeWithText("line number 0").assertIsDisplayed()
            compose.onNodeWithText("1 new").performSemanticsAction(SemanticsActions.OnClick)
            waitFor("brand new")
            compose.waitUntil(5_000) { compose.onAllNodes(hasText("1 new")).fetchSemanticsNodes().isEmpty() }
            compose.onNodeWithText("brand new").assertIsDisplayed()

            // Back closes the emote tray first, and the draft stays
            compose.onNode(hasSetTextAction()).performTextInput("half a thought")
            assertEquals("half a thought", chat.whisperDraft("Alice"))
            compose.onNodeWithContentDescription("Emotes").performSemanticsAction(SemanticsActions.OnClick)
            compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescriptionExactly("Show keyboard")).fetchSemanticsNodes().isNotEmpty() }
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescriptionExactly("Emotes")).fetchSemanticsNodes().isNotEmpty() }
            assertFalse(closed)
            assertEquals("Alice", chat.openConversation.value)
            compose.onNodeWithText("half a thought").assertIsDisplayed()

            // "Show keyboard" puts the cursor back in the composer
            compose.onNodeWithContentDescription("Emotes").performSemanticsAction(SemanticsActions.OnClick)
            compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescriptionExactly("Show keyboard")).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("Show keyboard").performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
            compose.onNode(hasSetTextAction()).assertIsFocused()
        }
    }

    private fun hasContentDescriptionExactly(label: String) = androidx.compose.ui.test.hasContentDescription(label)

    private fun waitFor(label: String) {
        compose.waitUntil(10_000) { compose.onAllNodes(hasText(label, substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
    }
}
