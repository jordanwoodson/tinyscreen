package io.github.jordanwoodson.tinyscreen

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.jordanwoodson.tinyscreen.chat.ChatAssets
import io.github.jordanwoodson.tinyscreen.chat.ChatLine
import io.github.jordanwoodson.tinyscreen.chat.ChatRepository
import io.github.jordanwoodson.tinyscreen.chat.Conversation
import io.github.jordanwoodson.tinyscreen.chat.InfoKind
import io.github.jordanwoodson.tinyscreen.chat.WhisperMessage
import io.github.jordanwoodson.tinyscreen.chat.WhisperState
import kotlinx.coroutines.CompletableDeferred
import io.github.jordanwoodson.tinyscreen.settings.SettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
    fun dismissedPollKeepsVotesAndFinalResults() = runBlocking {
        chat.receive("""POLLSTART {"question":"Which?","options":["A","B"]}""")
        chat.dismissPoll()
        chat.receive("""VOTECAST {"vote":2,"quantity":3}""")
        chat.receive("""VOTECOUNTED {"vote":2}""")
        assertNull(chat.poll.value)
        chat.submit("/showpoll")
        val running = requireNotNull(chat.poll.value)
        assertEquals(listOf(0L, 3L), running.totals)
        assertEquals(2, running.myVote)
        assertFalse(running.canVote)

        chat.dismissPoll()
        chat.receive("""POLLSTOP {"totals":[4,5],"totalvotes":9}""")
        assertNull(chat.poll.value)
        chat.submit("/showpoll")
        val ended = requireNotNull(chat.poll.value)
        assertTrue(ended.ended)
        assertFalse(ended.canVote)
        assertEquals(listOf(4L, 5L), ended.totals)
        assertEquals(9L, ended.totalVotes)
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

    @Test
    fun openCommandBringsUpTheWhispersScreen() = runBlocking {
        chat.receive("""ME {"id":1,"nick":"Jordan","roles":[],"features":[]}""")
        val request = async(start = CoroutineStart.UNDISPATCHED) { chat.whispersScreenRequests.first() }
        chat.submit("/open Alice")
        withTimeout(2_000) { request.await() }
        chat.idle()
        assertEquals("Alice", chat.openConversation.value)
    }

    private fun convo(nick: String, text: String, ts: Long, unread: Int = 0) = Conversation(null, nick, text, ts, unread, false)

    /** Conversation list and unread count calls that wait for the test to answer them. */
    private class FakeLists : ChatRepository.WhisperHttp {
        val asked = ArrayDeque<CompletableDeferred<Unit>>()
        val searches = HashMap<String?, CompletableDeferred<List<Conversation>>>()
        val counts = ArrayDeque<CompletableDeferred<Int?>>()
        val countAsked = CompletableDeferred<Unit>()
        val listAsked = CompletableDeferred<Unit>()
        override suspend fun inbox(nick: String): List<WhisperMessage> = emptyList()
        override suspend fun conversations(search: String?): List<Conversation> {
            listAsked.complete(Unit)
            return searches.getValue(search).await()
        }
        override suspend fun unreadCount(): Int? {
            countAsked.complete(Unit)
            return counts.removeFirstOrNull()?.await()
        }
        override suspend fun markRead(messageId: Long) = Unit
    }

    @Test
    fun searchResultsStayApartFromTheInbox() = runBlocking {
        val http = FakeLists()
        chat.whisperHttp = http
        chat.receive("""ME {"id":1,"nick":"Jordan"}""")
        http.searches["ali"] = CompletableDeferred(listOf(convo("Alice", "hi", 1_000)))
        http.searches[null] = CompletableDeferred(listOf(convo("Alice", "hi", 1_000), convo("Zed", "yo", 900)))
        chat.searchConversations(" ali ")
        assertEquals("ali", chat.conversationSearch.value?.query)
        assertEquals(listOf("Alice"), chat.conversationSearch.value?.results?.map { it.username })
        // Someone else whispering lands in the inbox, not in the results
        chat.receive("""PRIVMSG {"nick":"Bob","data":"hey","timestamp":2000,"messageid":11}""")
        assertEquals(listOf("Alice"), chat.conversationSearch.value?.results?.map { it.username })
        assertEquals(listOf("Bob"), chat.conversations.value.map { it.username })
        // A match for the query joins them
        chat.receive("""PRIVMSG {"nick":"Alicia","data":"hello","timestamp":3000,"messageid":12}""")
        assertEquals(listOf("Alicia", "Alice"), chat.conversationSearch.value?.results?.map { it.username })
        // A full refresh replaces the inbox, not the results
        chat.refreshWhispers()
        assertEquals(listOf("Alicia", "Alice"), chat.conversationSearch.value?.results?.map { it.username })
        assertEquals(listOf("Alice", "Zed"), chat.conversations.value.map { it.username })
        chat.searchConversations("")
        assertNull(chat.conversationSearch.value)
    }

    @Test
    fun aRefreshKeepsWhispersThatArriveWhileItLoads() = runBlocking {
        val http = FakeLists()
        chat.whisperHttp = http
        chat.receive("""ME {"id":1,"nick":"Jordan"}""")
        val firstCount = CompletableDeferred<Int?>()
        http.counts.addLast(firstCount)
        http.counts.addLast(CompletableDeferred(1))
        val list = CompletableDeferred<List<Conversation>>()
        http.searches[null] = list
        val refresh = async { chat.refreshWhispers() }
        withTimeout(2_000) { http.countAsked.await() }
        // The server counted before this whisper came in
        chat.receive("""PRIVMSG {"nick":"Alice","data":"new","timestamp":5000,"messageid":21}""")
        firstCount.complete(0)
        withTimeout(2_000) { http.listAsked.await() }
        chat.receive("""PRIVMSG {"nick":"Carol","data":"later","timestamp":6000,"messageid":22}""")
        list.complete(listOf(convo("Alice", "old", 1_000), convo("Bob", "older", 500)))
        withTimeout(2_000) { refresh.await() }
        assertEquals(listOf("Carol", "Alice", "Bob"), chat.conversations.value.map { it.username })
        val alice = chat.conversations.value.first { it.username == "Alice" }
        assertEquals("new", alice.lastMessage)
        assertEquals(1, alice.unread)
        // The server's second count has Alice; Carol came in after it
        assertEquals(2, chat.unreadWhispers.value)
    }

    @Test
    fun aConversationThatFailsToLoadCanBeRetried() = runBlocking {
        val failing = object : ChatRepository.WhisperHttp {
            override suspend fun inbox(nick: String): List<WhisperMessage> = throw java.io.IOException("offline")
            override suspend fun unreadCount(): Int? = null
            override suspend fun markRead(messageId: Long) = Unit
        }
        chat.whisperHttp = failing
        chat.receive("""ME {"id":1,"nick":"Jordan"}""")
        chat.openWhisper("Alice")
        chat.idle()
        chat.setVisibleConversation("Alice")
        settle()
        assertTrue(chat.conversationLoadFailed.value)
        chat.whisperHttp = FakeInbox(listOf(aliceHello)).also { it.gate.complete(Unit) }
        chat.retryConversation()
        settle()
        assertFalse(chat.conversationLoadFailed.value)
        assertEquals(listOf(7L), chat.conversationMessages.value.map { it.id })
    }

    @Test
    fun aWhisperTheConnectionLostIsSettledByTheInbox() {
        fun mine(text: String, ts: Long, state: WhisperState) = WhisperMessage(null, "Jordan", "Alice", text, ts, state)
        val stored = listOf(WhisperMessage(3, "Jordan", "Alice", "arrived", 2_000))
        val local = listOf(mine("arrived", 2_050, WhisperState.Unconfirmed), mine("lost", 2_100, WhisperState.Unconfirmed))
        val settled = ChatRepository.settleUnconfirmed(ChatRepository.mergeInbox(stored, local), loadedAt = 3_000)
        // The server has the first one; the second never got there and can be sent again
        assertEquals(listOf(3L, null), settled.map { it.id })
        assertEquals(listOf(WhisperState.Sent, WhisperState.Failed), settled.map { it.state })
        // One sent after the load started is not judged by it
        val later = ChatRepository.settleUnconfirmed(listOf(mine("new", 4_000, WhisperState.Unconfirmed)), loadedAt = 3_000)
        assertEquals(WhisperState.Unconfirmed, later.single().state)
    }

    @Test
    fun draftsBelongToTheAccount() = runBlocking {
        chat.receive("""ME {"id":1,"nick":"First"}""")
        chat.setWhisperDraft("Alice", "half a thought")
        assertEquals("half a thought", chat.whisperDraft("alice"))
        assertEquals("", chat.whisperDraft("Bob"))
        chat.receive("""ME {"id":2,"nick":"Second"}""")
        assertEquals("", chat.whisperDraft("Alice"))
    }
}
