package io.github.jordanwoodson.tinyscreen

import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.ui.embedOwnerLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EmbedOwnerLabelTest {
    @Test
    fun `a video shows its uploader, never its id`() {
        val video = Embed("youtube", "dQw4w9WgXcQ")
        assertNull(embedOwnerLabel(video, null, null))
        assertEquals("Rick Astley", embedOwnerLabel(video, null, "Rick Astley · YouTube"))
        assertEquals("Studio", embedOwnerLabel(video, "Studio", "Rick Astley · YouTube"))
        // A resolver that found no author falls back to the platform's name, which the platform badge already shows
        assertNull(embedOwnerLabel(Embed("rumble", "v4abcde"), null, "Rumble · Rumble"))
        assertNull(embedOwnerLabel(Embed("twitch-vod", "2112345678"), null, "Twitch VOD"))
    }

    @Test
    fun `a channel link names its channel`() {
        assertEquals("destiny", embedOwnerLabel(Embed("twitch", "destiny"), null, null))
        assertEquals("Destiny", embedOwnerLabel(Embed("kick-vod", "Destiny/0f0e0d0c-0b0a-0908-0706-050403020100"), null, null))
        assertEquals("destiny", embedOwnerLabel(Embed("kick-clip", "destiny/clips/clip_01ABC"), null, null))
    }
}
