package io.github.jordanwoodson.tinyscreen

import io.github.jordanwoodson.tinyscreen.stream.LatestVod
import io.github.jordanwoodson.tinyscreen.stream.Times
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class TimesTest {
    @Test
    fun parsesBothOffsetStyles() {
        val expected = Instant.parse("2026-10-05T17:00:33Z")
        assertEquals(expected, Times.parse("2026-10-05T17:00:33+00:00"))
        assertEquals(expected, Times.parse("2026-10-05T17:00:33+0000"))
        assertEquals(expected, Times.parse("2026-10-05T17:00:33Z"))
        assertEquals(expected, Times.parse("2026-10-05T19:00:33+02:00"))
    }

    @Test
    fun `the stream that's live now isn't a past stream yet`() {
        // The site lists it among the VODs from the moment it starts, ending when it began
        assertTrue(LatestVod(streamStartTime = "2026-11-30T00:52:54+0000", streamEndTime = "2026-11-30T00:52:54+0000").inProgress)
        assertFalse(LatestVod(streamStartTime = "2026-11-28T20:10:38+0000", streamEndTime = "2026-11-29T00:28:14+0000").inProgress)
        // Uploads have neither time
        assertFalse(LatestVod(title = "A video").inProgress)
    }
}
