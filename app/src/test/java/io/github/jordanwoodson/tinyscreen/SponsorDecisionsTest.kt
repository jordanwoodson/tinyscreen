package io.github.jordanwoodson.tinyscreen

import io.github.jordanwoodson.tinyscreen.player.ResolvedStream
import io.github.jordanwoodson.tinyscreen.player.SponsorSegment
import io.github.jordanwoodson.tinyscreen.player.SponsorSkips
import io.github.jordanwoodson.tinyscreen.player.StreamKind
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.ui.Playback
import io.github.jordanwoodson.tinyscreen.ui.sponsorVideoIds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SponsorDecisionsTest {
    @Test fun enablingMidVideoRequestsSegmentsAndDisablingCancelsThem() = runBlocking {
        val vod = Playback.Native(Embed("youtube", "first"), ResolvedStream("url", StreamKind.Hls, false))
        val playback = MutableStateFlow<Playback>(vod)
        val setting = MutableStateFlow(false)
        val ids = mutableListOf<String?>()
        val job = launch(Dispatchers.Unconfined) { sponsorVideoIds(playback, setting).collect { ids += it } }
        setting.value = true
        playback.value = vod.copy(embed = Embed("youtube", "second"))
        setting.value = false
        setting.value = true
        playback.value = vod.copy(stream = vod.stream.copy(isLive = true))
        playback.value = vod.copy(embed = Embed("twitch-vod", "123"))
        job.cancelAndJoin()
        assertEquals(listOf(null, "first", "second", null, "second", null), ids)
    }

    @Test fun rewindSkipsAgainUnlessTheViewerUndidThisVisit() {
        val ad = SponsorSegment(10_000, 20_000, "sponsor")
        val skips = SponsorSkips(listOf(ad))
        assertEquals(ad, skips.segmentAt(12_000))
        assertEquals(ad, skips.segmentAt(12_000))
        skips.undo(ad)
        assertNull(skips.segmentAt(12_000))
        assertNull(skips.segmentAt(19_999))
        assertNull(skips.segmentAt(20_000))
        assertEquals(ad, skips.segmentAt(12_000))
        skips.undo(ad)
        skips.leaveSegmentIfNeeded(9_999)
        assertEquals(ad, skips.segmentAt(10_000))
    }
}
