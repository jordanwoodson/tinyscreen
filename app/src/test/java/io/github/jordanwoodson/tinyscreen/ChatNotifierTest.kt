package io.github.jordanwoodson.tinyscreen

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import io.github.jordanwoodson.tinyscreen.chat.ChatAlert
import io.github.jordanwoodson.tinyscreen.chat.ChatNotifier
import io.github.jordanwoodson.tinyscreen.chat.ConnectionStatus
import io.github.jordanwoodson.tinyscreen.chat.DeliveredWhispers
import io.github.jordanwoodson.tinyscreen.chat.WhisperState
import io.github.jordanwoodson.tinyscreen.chat.awaitReply
import io.github.jordanwoodson.tinyscreen.screenshots.FixtureHttp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ChatNotifierTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val manager get() = app.getSystemService(NotificationManager::class.java)

    @Before
    fun grant() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test
    fun collidingSendersHaveDistinctNotificationsAndIntents() {
        val notifier = ChatNotifier(app)
        val senders = listOf("Test1041", "Test5100")
        senders.forEach { notifier.show(ChatAlert.Whisper(it, "hi", 1000), "Jordan") }
        val posted = manager.activeNotifications
        assertEquals(senders.map { it.lowercase() }.toSet(), posted.map { it.tag }.toSet())
        assertEquals(1, posted.map { it.id }.distinct().size)
        posted.forEach { item ->
            val n = item.notification
            listOf(n.contentIntent, n.deleteIntent, n.actions.single().actionIntent).forEach { pending ->
                assertEquals(item.tag, shadowOf(pending).savedIntent.data?.lastPathSegment)
            }
        }
    }

    @Test
    fun dismissedWhispersStayDismissedAfterRestartAndReceiptsAreBounded() {
        val whisper = ChatAlert.Whisper("Alice", "hey", 1234, 7)
        ChatNotifier(app).apply { show(whisper, "Jordan"); clearWhisper("ALICE") }
        ChatNotifier(app).apply { show(whisper.copy(id = null), "Jordan"); show(whisper, "Jordan") }
        assertTrue(manager.activeNotifications.isEmpty())
        val receipts = DeliveredWhispers(app.getSharedPreferences("test", 0))
        assertTrue(receipts.record(whisper))
        repeat(DeliveredWhispers.LIMIT) { assertTrue(receipts.record(whisper.copy(id = 100L + it))) }
        assertTrue(receipts.record(whisper))
    }

    @Test
    @Config(
        application = TinyscreenApp::class,
        shadows = [FixtureHttp::class],
        instrumentedPackages = ["io.github.jordanwoodson.tinyscreen.net"],
    )
    fun serverFramesSettleOnlyTheirOwnReplyAndTheBorrowedSocketCloses() = runBlocking {
        val graph = (app as TinyscreenApp).graph
        graph.withReplyConnection { chat ->
            withTimeout(12_000) {
                while (chat.status.value != ConnectionStatus.Connected) {
                    shadowOf(Looper.getMainLooper()).idle()
                    delay(20)
                }
            }
            val alice = requireNotNull(chat.queueNotificationReply("Alice", "first", chat.accountGeneration))
            val bob = requireNotNull(chat.queueNotificationReply("Bob", "second", chat.accountGeneration))
            assertFalse(alice.isCompleted)
            chat.receive("""PRIVMSGSENT {}""")
            assertEquals(WhisperState.Sent, withTimeout(1000) { alice.await() })
            assertFalse(bob.isCompleted)
            chat.receive("""ERR {"description":"needlogin"}""")
            assertEquals(WhisperState.Failed, withTimeout(1000) { bob.await() })
        }
        graph.chat.idle()
        assertFalse(graph.chat.connectionWanted)
        assertEquals(ConnectionStatus.Disconnected, graph.chat.status.value)
    }

    @Test
    fun queuedRepliesWaitForServerAndRetainTextOnFailure() = runBlocking {
        val delivery = CompletableDeferred<WhisperState>()
        val reply = async(start = CoroutineStart.UNDISPATCHED) { awaitReply(connect = {}, queue = { delivery }) }
        assertFalse(reply.isCompleted)
        delivery.complete(WhisperState.Sent)
        assertEquals(WhisperState.Sent, reply.await())
        assertEquals(WhisperState.Failed, awaitReply(20, { awaitCancellation() }, { error("no connection") }))
        assertEquals(WhisperState.Unconfirmed, awaitReply(20, {}, { CompletableDeferred() }))
        assertEquals(WhisperState.Failed, awaitReply(connect = {}, queue = { CompletableDeferred(WhisperState.Failed) }))

        ChatNotifier(app).finishReply("Alice", "Jordan", "try again", WhisperState.Failed)
        val n = manager.activeNotifications.single().notification
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)!!
        assertEquals("Reply not sent · try again", style.messages.last().text)
        assertEquals("try again", n.actions.single().remoteInputs.single().choices.single())
    }

    @Test
    fun whispersStackPerPersonAndDoNotTimeOut() {
        val notifier = ChatNotifier(app)
        notifier.show(ChatAlert.Whisper("Alice", "hi", 1_000), me = "Jordan")
        notifier.show(ChatAlert.Whisper("alice", "you there?", 2_000), me = "Jordan")
        notifier.show(ChatAlert.Whisper("Bob", "yo", 3_000), me = "Jordan")
        val posted = shadowOf(manager).allNotifications
        assertEquals(2, posted.size)
        posted.forEach { assertEquals(0L, it.timeoutAfter) }
        val alice = posted.first { NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(it)!!.messages.size == 2 }
        assertEquals(listOf("hi", "you there?"), NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(alice)!!.messages.map { it.text })
    }

    @Test
    fun theSameMessageFromTheSocketAndTheBackgroundCheckNotifiesOnce() {
        val notifier = ChatNotifier(app)
        notifier.show(ChatAlert.Whisper("Alice", "hi", 1_234), me = null)
        notifier.show(ChatAlert.Whisper("Alice", "hi", 1_000), me = null)
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(shadowOf(manager).allNotifications.single())!!
        assertEquals(1, style.messages.size)
    }

    @Test
    fun twoWhispersWithDistinctIdsSurvivePollingAndIdenticalText() {
        val notifier = ChatNotifier(app)
        fun show(at: Long, id: Long? = null) = notifier.show(ChatAlert.Whisper("Alice", "hi", at, id), "Jordan")
        show(1_100, 12)
        show(1_000)
        show(1_200, 13)
        show(601_000)
        show(601_200, 14)
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(shadowOf(manager).allNotifications.single())!!
        assertEquals(3, style.messages.size)
        notifier.clearAccount()
        assertEquals(0, shadowOf(manager).allNotifications.size)
        show(1_100, 12)
        assertEquals(1, shadowOf(manager).allNotifications.size)
    }

    @Test
    fun openingTheConversationClearsItsNotification() {
        val notifier = ChatNotifier(app)
        notifier.show(ChatAlert.Whisper("Alice", "hi", 1_000), me = null)
        notifier.show(ChatAlert.Mention("Bob", "jordan look", 2_000), me = null)
        notifier.clearWhisper("ALICE")
        assertEquals(1, shadowOf(manager).allNotifications.size)
        notifier.clearMentions()
        assertEquals(0, shadowOf(manager).allNotifications.size)
    }
}
