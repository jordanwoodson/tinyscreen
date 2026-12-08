package io.github.jordanwoodson.tinyscreen

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import io.github.jordanwoodson.tinyscreen.chat.Censors
import io.github.jordanwoodson.tinyscreen.chat.ChatFilter
import io.github.jordanwoodson.tinyscreen.chat.ChatLine
import io.github.jordanwoodson.tinyscreen.chat.ChatRow
import io.github.jordanwoodson.tinyscreen.chat.ChatUser
import io.github.jordanwoodson.tinyscreen.chat.HighlightRules
import io.github.jordanwoodson.tinyscreen.chat.RowBuilder
import io.github.jordanwoodson.tinyscreen.chat.Segment
import io.github.jordanwoodson.tinyscreen.chat.ui.ChatQuickFilter
import io.github.jordanwoodson.tinyscreen.chat.ui.applyCompletion
import io.github.jordanwoodson.tinyscreen.chat.ui.filterChatRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatSearchTest {
    private fun rows(lines: List<ChatLine>, filter: ChatFilter = ChatFilter()): List<ChatRow> =
        RowBuilder().build(lines, filter, Censors(), null)

    private fun broadcast(vararg segments: Segment) = ChatLine.Broadcast(key = 9_000 + segments.size.toLong(), timestamp = 0, user = null, segments = segments.toList())

    @Test
    fun aHitAfterItsAuthorsFirstLineStillShowsTheAuthor() {
        val all = rows(listOf(userLine("alice", "hello there"), userLine("alice", "searching for pepper")))
        assertTrue("the second line is a continuation in the live list", all.first().continued)
        val hits = filterChatRows(all, "pepper", ChatQuickFilter.All, emptySet())
        assertEquals(1, hits.size)
        assertFalse(hits.single().continued)
    }

    @Test
    fun searchFindsBroadcastText() {
        val all = rows(listOf(userLine("alice", "hi"), broadcast(Segment.Text("Stream starts at noon"))))
        val hits = filterChatRows(all, "noon", ChatQuickFilter.All, emptySet())
        assertEquals(listOf(true), hits.map { it.line is ChatLine.Broadcast })
    }

    @Test
    fun theLinksFilterIncludesLinksInBroadcasts() {
        val link = Segment.Link("https://example.com/x", "example.com/x", null)
        val all = rows(listOf(userLine("alice", "no link"), broadcast(Segment.Text("see "), link)))
        val hits = filterChatRows(all, "", ChatQuickFilter.Links, emptySet())
        assertEquals(1, hits.size)
        assertTrue(hits.single().line is ChatLine.Broadcast)
        assertEquals(1, filterChatRows(all, "example.com", ChatQuickFilter.All, emptySet()).size)
    }

    @Test
    fun mentionsAreMessagesThatSayYourNickWhateverIsHighlighted() {
        val filter = ChatFilter(
            meKey = "jordan",
            highlights = HighlightRules(meNick = "Jordan", mentions = false, words = setOf("tinyscreen"), nicks = setOf("bob")),
        )
        val all = rows(
            listOf(
                userLine("alice", "hey jordan"),
                userLine("bob", "highlighted user, no mention"),
                userLine("carol", "I use tinyscreen"),
                userLine("jordan", "jordan talking to himself"),
            ),
            filter,
        )
        val hits = filterChatRows(all, "", ChatQuickFilter.Mentions, emptySet())
        assertEquals(listOf("alice"), hits.map { (it.line as ChatLine.User).user.nick })
        assertFalse("highlight mentions is off", hits.single().highlighted)
    }

    @Test
    fun aMentionIsAMentionWithoutAnyHighlightRules() {
        val filter = ChatFilter(meKey = "jordan", highlights = HighlightRules(meNick = "Jordan", mentions = true))
        val row = rows(listOf(userLine("alice", "jordan hi")), filter).single()
        assertTrue(row.mentionsMe)
        val whisper = rows(listOf(userLine("alice", "jordan hi", whisper = true)), filter).single()
        assertFalse(whisper.mentionsMe)
        assertFalse(rows(listOf(userLine("alice", "jordan")), ChatFilter()).single().mentionsMe)
    }

    @Test
    fun completingInsideAWordReplacesTheWholeWord() {
        val done = applyCompletion(TextFieldValue("@Al" + "ice", TextRange(3)), "@Alice")
        assertEquals("@Alice ", done.text)
        assertEquals(TextRange(7), done.selection)
    }

    @Test
    fun completingKeepsTheRestOfTheMessageAndAddsNoSecondSpace() {
        val done = applyCompletion(TextFieldValue("hi @Al hello", TextRange(6)), "@Alice")
        assertEquals("hi @Alice hello", done.text)
        assertEquals(TextRange(10), done.selection)
        val mid = applyCompletion(TextFieldValue("hi @Alxx hello", TextRange(6)), "@Alice")
        assertEquals("hi @Alice hello", mid.text)
    }

    @Test
    fun completingAtTheEndAddsASpace() {
        val done = applyCompletion(TextFieldValue("look at Pep", TextRange(11)), "PepeLaugh")
        assertEquals("look at PepeLaugh ", done.text)
        assertEquals(TextRange(18), done.selection)
    }

    @Test
    fun completingTheFirstWord() {
        val done = applyCompletion(TextFieldValue("/w", TextRange(2)), "/whisper")
        assertEquals("/whisper ", done.text)
    }
}
