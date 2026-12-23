package com.example.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackQualityPolicyTest {
    private val streams = listOf("1080p", "720p", "480p", "360p").map { StreamItem(it, "https://example.com/"+it) }
    @Test fun initialAutoFollowsEstimatedSpeed() {
        assertEquals("1080p", selectInitialAutoPlaybackStream(streams, 12_000_000L, 1080)?.quality)
        assertEquals("720p", selectInitialAutoPlaybackStream(streams, 6_000_000L, 1080)?.quality)
        assertEquals("480p", selectInitialAutoPlaybackStream(streams, 3_000_000L, 1080)?.quality)
        assertEquals("360p", selectInitialAutoPlaybackStream(streams, 1_000_000L, 1080)?.quality)
        assertEquals("720p", selectInitialAutoPlaybackStream(streams, 20_000_000L, 720)?.quality)
        assertEquals("480p", selectInitialAutoPlaybackStream(streams, 0L, 1080)?.quality)
    }
    @Test fun balancedStartDoesNotForceHighest() {
        assertEquals("720p", selectBalancedPlaybackStream(streams, 720)?.quality)
        assertEquals("480p", selectBalancedPlaybackStream(streams, 480)?.quality)
    }
    @Test fun missingPreferredResolutionSelectsSafeAlternative() {
        assertEquals("360p", selectBalancedPlaybackStream(streams.filter { it.quality == "360p" }, 720)?.quality)
        assertEquals("1080p", selectBalancedPlaybackStream(streams.take(1), 480)?.quality)
    }
    @Test fun fastConnectionUpgradesWithinDeviceCap() {
        val low = streams.first { it.quality == "480p" }
        assertEquals("720p", nextAutoPlaybackStream(streams, low, 1080, 9_000_000L, false)?.quality)
        val mid = streams.first { it.quality == "720p" }
        assertEquals("1080p", nextAutoPlaybackStream(streams, mid, 1080, 9_000_000L, false)?.quality)
        assertEquals(null, nextAutoPlaybackStream(streams, mid, 720, 9_000_000L, false))
    }
    @Test fun weakConnectionDowngradesAndDoesNotUseInvalidSources() {
        assertEquals("480p", nextAutoPlaybackStream(streams, streams.first(), 1080, 2_500_000L, true)?.quality)
        assertEquals("360p", nextAutoPlaybackStream(streams, streams.first(), 1080, 0L, true)?.quality)
        val invalid = StreamItem("720p", "https://example.invalid/dummy.mp4")
        assertEquals(null, nextAutoPlaybackStream(listOf(invalid), streams.last(), 1080, 9_000_000L, false))
    }
}
