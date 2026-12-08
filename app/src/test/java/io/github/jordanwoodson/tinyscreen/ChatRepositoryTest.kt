package io.github.jordanwoodson.tinyscreen

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.jordanwoodson.tinyscreen.chat.ChatAssets
import io.github.jordanwoodson.tinyscreen.chat.ChatLine
import io.github.jordanwoodson.tinyscreen.chat.ChatRepository
import io.github.jordanwoodson.tinyscreen.chat.InfoKind
import io.github.jordanwoodson.tinyscreen.chat.WhisperMessage
import io.github.jordanwoodson.tinyscreen.chat.WhisperState
import kotlinx.coroutines.CompletableDeferred
import io.github.jordanwoodson.tinyscreen.settings.SettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.coroutines.CoroutineContext

/** Drives the repository with socket frames; nothing touches the network. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ChatRepositoryTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    /** App-scope work (whisper refreshes, emote downloads, settings loading) never runs here. */
    private object Never : CoroutineDispatcher() {
        override fun dispatch(context: CoroutineContext, block: Runnable) = Unit
    }

    private val appScope = CoroutineScope(SupervisorJob() + Never)
    private val chat = ChatRepository(app, appScope, SettingsRepository(app, appScope), ChatAssets(app))

    private fun msg(nick: String, text: String, ts: Long, id: Long = nick.hashCode().toLong()) =
        """MSG {"id":$id,"nick":"$nick","roles":[],"features":[],"timestamp":$ts,"data":"$text"}"""

    private fun userLines() = chat.lines.value.filterIsInstance<ChatLine.User>()

    @Test
    fun aMessageThatCannotBeSentStaysInTheBox() = runBlocking {
        chat.receive("""ME {"id":1,"nick":"Jordan","roles":[],"features":[]}""")
        assertFalse("not connected: keep the text", chat.submit("hello there"))
        assertTrue(chat.lines.value.any { it is ChatLine.Info && it.kind == InfoKind.Error })
        assertFalse("too long", chat.submit("x".repeat(513)))
    }

    @Test
    fun signedOutTextIsKeptForAfterLogin() = runBlocking {
        assertFalse(chat.submit("first message"))
        assertEquals("first message", app.getSharedPreferences(ChatRepository.PREFS, 0).getString("pre_login_text", null))
    }

    @Test
    fun aReplayedBacklogDoesNotRepeatEvents() = runBlocking {
        fun quoted(frame: String) = "\"" + frame.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        val frames = listOf(
            msg("alice", "hello", 1_000),
            """DEATH {"id":5,"nick":"Mechakitty","roles":[],"features":[],"timestamp":1791303747056,"duration":600,"data":"yumped too hard"}""",
            """MUTE {"nick":"Bot","data":"spammer","timestamp":1791303748000,"duration":600}""",
            """DONATION {"uuid":"d-1","user":{"nick":"generous"},"amount":500,"timestamp":1791303749000,"expirationTimestamp":1791303809000,"data":"hi"}""",
        )
        val history = "HISTORY [" + frames.joinToString(",") { quoted(it) } + "]"
        chat.receive(history)
        val first = chat.lines.value.size
        assertEquals(4, first)
        // Every reconnect replays the same backlog
        chat.receive(history)
        chat.receive(history)
        assertEquals(first, chat.lines.value.size)
        // A new event with the same shape but a new time still shows
        chat.receive("""MUTE {"nick":"Bot","data":"spammer","timestamp":1791303999000,"duration":600}""")
        assertEquals(first + 1, chat.lines.value.size)
    }

    @Test
    fun accountSwitchDropsPrivateRowsAndKeepsPublicChat() = runBlocking {
        chat.receive("""ME {"id":1,"nick":"First"}""")
        chat.receive(msg("Alice", "public", 1000))
        chat.receive("""PRIVMSG {"nick":"Alice","data":"private","timestamp":2000}""")
        assertTrue(userLines().any { it.whisper })
        chat.receive("""ME {"id":2,"nick":"Second"}""")
        assertEquals(listOf("public"), userLines().map { it.raw })
        assertTrue(chat.conversations.value.isEmpty())
        assertEquals(0, chat.unreadWhispers.value)
    }

    @Test
    fun selectedButHiddenConversationLeavesWhispersUnread() = runBlocking {
        chat.receive("""ME {"id":1,"nick":"First"}""")
        chat.openWhisper("Alice")
        chat.idle()
        chat.receive("""PRIVMSG {"nick":"Alice","data":"hello","timestamp":1000,"messageid":1}""")
        assertEquals(1, chat.unreadWhispers.value)
        assertEquals(1, chat.conversations.value.single().unread)
        assertTrue(chat.conversationMessages.value.isEmpty())
    }

    /** Serves one conversation's inbox once [gate] opens; touches no network. */
    private class FakeInbox(val messages: List<WhisperMessage>) : ChatRepository.WhisperHttp {
        val gate = CompletableDeferred<Unit>()
        override suspend fun inbox(nick: String): List<WhisperMessage> { gate.await(); return messages }
        override suspend fun unreadCount(): Int? = null
        override suspend fun markRead(messageId: Long) = Unit
    }

    private suspend fun readConversation(nick: String, inbox: FakeInbox) {
        chat.whisperHttp = inbox
        chat.receive("""ME {"id":1,"nick":"Jordan"}""")
        chat.openWhisper(nick)
        chat.idle()
        chat.setVisibleConversation(nick)
        settle()
    }

    /** Waits for the inbox job and anything it queued. */
    private suspend fun settle() = repeat(3) { chat.idle() }

    private val aliceHello = WhisperMessage(7, "Alice", "Jordan", "hello", 1_000)
    private val aliceFrame = """PRIVMSG {"nick":"Alice","data":"hello","timestamp":1000,"messageid":7}"""

    @Test
    fun aWhisperLoadedOverHttpBeforeItsSocketFrameShowsOnce() = runBlocking {
        val inbox = FakeInbox(listOf(aliceHello)).also { it.gate.complete(Unit) }
        readConversation("Alice", inbox)
        assertEquals(listOf(7L), chat.conversationMessages.value.map { it.id })
        chat.receive(aliceFrame)
        assertEquals(listOf(7L), chat.conversationMessages.value.map { it.id })
    }

    @Test
    fun aWhisperArrivingOnTheSocketBeforeTheHttpLoadShowsOnce() = runBlocking {
        val inbox = FakeInbox(listOf(aliceHello))
        readConversation("Alice", inbox)
        chat.receive(aliceFrame)
        assertEquals(listOf(7L), chat.conversationMessages.value.map { it.id })
        inbox.gate.complete(Unit)
        settle()
        assertEquals(listOf(7L), chat.conversationMessages.value.map { it.id })
    }

    @Test
    fun aNewWhisperAfterTheLoadIsStillAdded() = runBlocking {
        val inbox = FakeInbox(listOf(aliceHello)).also { it.gate.complete(Unit) }
        readConversation("Alice", inbox)
        chat.receive("""PRIVMSG {"nick":"Alice","data":"again","timestamp":2000,"messageid":8}""")
        assertEquals(listOf(7L, 8L), chat.conversationMessages.value.map { it.id })
    }

    @Test
    fun inboxMergeKeepsOneRowPerMessage() {
        fun sent(text: String, ts: Long, state: WhisperState = WhisperState.Sent) =
            WhisperMessage(null, "Jordan", "Alice", text, ts, state)
        val loaded = listOf(
            WhisperMessage(1, "Alice", "Jordan", "hi", 1_000),
            WhisperMessage(2, "Jordan", "Alice", "ok", 2_000),
            WhisperMessage(2, "Jordan", "Alice", "ok", 2_000),
        )
        // The server repeating an id, a socket copy of a loaded id, and an unconfirmed copy of a loaded send
        val local = listOf(WhisperMessage(1, "Alice", "Jordan", "hi", 1_000), sent("ok", 2_100, WhisperState.Sending))
        assertEquals(listOf(1L, 2L), ChatRepository.mergeInbox(loaded, local).map { it.id })

        // The same text sent twice, only one of which the server had stored yet: the other stays
        val twice = ChatRepository.mergeInbox(loaded.take(2), listOf(sent("ok", 2_100), sent("ok", 2_200, WhisperState.Sending)))
        assertEquals(listOf(1L, 2L, null), twice.map { it.id })
        assertEquals(WhisperState.Sending, twice.last().state)

        // A send that failed is not the stored message with the same text
        val failed = ChatRepository.mergeInbox(loaded.take(2), listOf(sent("ok", 2_100, WhisperState.Failed)))
        assertEquals(listOf(1L, 2L, null), failed.map { it.id })

        // A message already on screen by its id can't also stand in for an unconfirmed copy
        val shown = ChatRepository.mergeInbox(
            loaded.take(2),
            listOf(WhisperMessage(2, "Jordan", "Alice", "ok", 2_000), sent("ok", 2_500)),
        )
        assertEquals(listOf(1L, 2L, null), shown.map { it.id })
    }

    @Test
    fun eventsAreToldApartByTypeAndTime() {
        val a = Json.parseToJsonElement("""{"nick":"Bot","data":"x","timestamp":1}""")
        val b = Json.parseToJsonElement("""{"nick":"Bot","data":"x","timestamp":2}""")
        assertEquals(ChatRepository.eventKey("MUTE", a), ChatRepository.eventKey("MUTE", a))
        assertNotEquals(ChatRepository.eventKey("MUTE", a), ChatRepository.eventKey("MUTE", b))
        assertNotEquals(ChatRepository.eventKey("MUTE", a), ChatRepository.eventKey("BAN", a))
        assertNull("MSG has its own hash", ChatRepository.eventKey("MSG", a))
        assertNull("nothing to tell it apart by", ChatRepository.eventKey("MUTE", Json.parseToJsonElement("""{"data":"x"}""")))
    }

    @Test
    fun hugeNumbersInCommandsDoNotCrash() = runBlocking {
        chat.receive("""ME {"id":1,"nick":"Jordan","roles":["MODERATOR"],"features":[]}""")
        chat.submit("/poll is this fine? yes or no 99999999999999999999999m")
        assertFalse(chat.submit("/mute someone 99999999999999999999999d"))
        assertTrue(chat.lines.value.any { it is ChatLine.Info && it.text.startsWith("Invalid time") })
    }

    @Test
    fun vestaboardAnnouncementsShowInChat() = runBlocking {
        chat.receive(
            """VESTABOARD_LEAD {"submitter":"artfan","total":1500,"isNewDesign":true,"contributors":[{"name":"artfan","amountCents":1500}],""" +
                """"timestamp":1791303749000,"expirationTimestamp":1791303809000,"uuid":"v-1"}""",
        )
        val event = chat.lines.value.filterIsInstance<ChatLine.Event>().single().event
        assertEquals("artfan took the lead with a new design · $15.00", event.title)
        assertEquals("https://www.destiny.gg/vestaboard", event.url)
    }

    @Test
    fun chatStopsTrimmingWhileScrolledUp() = runBlocking {
        repeat(350) { chat.receive(msg("user$it", "line $it", 1_000L + it)) }
        assertEquals(300, userLines().size)
        chat.setPinned(false)
        chat.idle()
        repeat(100) { chat.receive(msg("later$it", "more $it", 5_000L + it)) }
        assertEquals("nothing trimmed while reading", 400, userLines().size)
        chat.setPinned(true)
        chat.idle()
        assertEquals(300, userLines().size)
        assertEquals("more 99", userLines().last().raw)
    }

    @Test
    fun accountErrorsAreNotSwallowedAndHighlightersSnapshotIsUpdated() = runBlocking {
        chat.receive("""ME {"id":1,"nick":"Jordan","roles":[],"features":[]}""")
        chat.receive("""NAMES {"users":[{"nick":"Alice"},{"nick":"Jordan"}],"connectioncount":2}""")
        assertTrue(chat.users.value.containsKey("alice"))
        chat.receive(msg("Alice", "hey Jordan", 2_000))
        assertEquals(listOf("Alice"), chat.recentHighlighters())
        chat.receive("""ERR "banned"""")
        assertTrue(chat.lines.value.any { it is ChatLine.Info && it.text.contains("You have been banned!") })
    }

    @Test
    fun whispersAreNotSavedInTheInputHistory() = runBlocking {
        for (cmd in listOf("/w alice secret", "/W alice secret", "/whisper alice x", "/msg alice x", "/message alice x", "/tell alice x", "/t alice x", " /w alice x")) {
            assertFalse(cmd, ChatRepository.keepsInHistory(cmd))
        }
        for (text in listOf("hello", "/me waves", "/open alice", "/wh", "w alice")) assertTrue(text, ChatRepository.keepsInHistory(text))
        chat.receive("""ME {"id":1,"nick":"Jordan","roles":[],"features":[]}""")
        chat.submit("hello there")
        chat.submit("/w alice my secret")
        assertEquals(listOf("hello there"), chat.sentHistoryList.value)
    }

    @Test
    fun whispersSavedByOlderVersionsAreDroppedOnLoad() {
        val prefs = app.getSharedPreferences(ChatRepository.PREFS, 0)
        prefs.edit().putString("sent_history", """["/w alice hi","hello","/whisper bob secret"]""").commit()
        val fresh = ChatRepository(app, appScope, SettingsRepository(app, appScope), ChatAssets(app))
        assertEquals(listOf("hello"), fresh.sentHistoryList.value)
        assertEquals("""["hello"]""", prefs.getString("sent_history", null))
    }
}
