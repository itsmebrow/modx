package com.example.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackQualityPolicyTest {
    private val streams = listOf("1080p", "720p", "480p", "360p").map { StreamItem(it, "https://example.com/"+it) }
    @Test fun balancedStartDoesNotForceHighest() {
        assertEquals("720p", selectBalancedPlaybackStream(streams, 720)?.quality)
        assertEquals("480p", selectBalancedPlaybackStream(streams, 480)?.quality)
    }
    @Test fun missingPreferredResolutionSelectsSafeAlternative() {
        assertEquals("360p", selectBalancedPlaybackStream(streams.filter { it.quality == "360p" }, 720)?.quality)
        assertEquals("1080p", selectBalancedPlaybackStream(streams.take(1), 480)?.quality)
    }
}
