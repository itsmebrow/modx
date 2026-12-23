package com.example.download

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class HlsPlaylistParserTest {
    private val segment = "#EXTINF:9,\nep.ts\n"

    @Test fun acceptsCompleteVod() {
        assertEquals(listOf("ep.ts"), HlsPlaylistParser.offlineSegments("#EXTM3U\n${segment}#EXT-X-ENDLIST"))
    }

    @Test fun preventsFalseCompletionOnPartialAndUnsupportedMedia() {
        for (playlist in listOf(
            "#EXTM3U\n$segment",
            "#EXTM3U\n#EXTINF:9,\n#EXT-X-ENDLIST",
            "#EXTM3U\n#EXT-X-MAP:URI=\"init.mp4\"\n${segment}#EXT-X-ENDLIST",
            "#EXTM3U\n#EXT-X-BYTERANGE:5@8\n${segment}#EXT-X-ENDLIST"
        )) {
            assertThrows(IOException::class.java) { HlsPlaylistParser.offlineSegments(playlist) }
        }
    }
}
