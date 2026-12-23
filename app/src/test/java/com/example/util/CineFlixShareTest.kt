package com.example.util

import org.junit.Assert.assertEquals
import org.junit.Test

class CineFlixShareTest {
    @Test fun videoLinksToProject() {
        assertEquals(
            "Watching সূর্য on CineFlix\nhttps://github.com/itsmebrow/modx/tree/cineflix-stable",
            CineFlixShare.videoText("সূর্য")
        )
    }

    @Test fun trackLinksToProject() {
        assertEquals(
            "Listening to Track by Artist on CineFlix\nhttps://github.com/itsmebrow/modx/tree/cineflix-stable",
            CineFlixShare.musicText("Track", "Artist")
        )
    }

    @Test fun supportTemplateIncludesOnlyVersionsAndPrompts() {
        assertEquals(
            "CineFlix 4.10 on Android 16\n\nWhat happened?\n\n" +
                "What steps led to the problem?\n\nWhat did you expect?",
            CineFlixShare.reportText("4.10", "16")
        )
    }
}
