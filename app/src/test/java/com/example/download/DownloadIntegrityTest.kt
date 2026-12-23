package com.example.download

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Offline regression cases for itsmebrow/modx at 45c67b6. No real network.
 * Run with bash gradlew :app:testDebugUnitTest --tests '*DownloadIntegrityTest'.
 * A correct engine may continue fetching, pause, or fail safely.
 * It must not publish a known incomplete or mismatched file.
 */
class DownloadIntegrityTest {
    @get:Rule val temp = TemporaryFolder()
    private val url = "https://example.invalid/video.mp4"

    private fun verify(initial: Int, code: Int, range: String, data: ByteArray, total: Long) {
        val part = File(temp.root, "clip.mp4.part")
        part.writeBytes(ByteArray(initial))
        DirectCheckpointStore.write(part, etag = "", lastModified = "", downloadedBytes = initial.toLong(), url = url)
        val reply = HttpResponse(code, mapOf("Content-Range" to range, "Content-Length" to data.size.toString()), data)
        val fake = FakeFetcher(url to FakeRoute.script(reply, HttpResponse(404, emptyMap(), ByteArray(0))))
        val result = DirectDownloadEngine(fake, sleeper = {}).download(
            url, emptyMap(), part, true, { fake.totalRequests >= 4 }, { false }, {}
        )
        assertFalse("HTTP $code, $range -> $result, file=${part.length()}, expected=$total",
            result is DirectResult.Completed && part.length() != total)
    }

    @Test fun partialResponseIsNotTheEndOfTheFile() {
        verify(4, 206, "bytes 4-7/12", ByteArray(4), 12L)
    }

    @Test fun stalePartLargerThanTheRemoteFileIsNotComplete() {
        verify(10, 416, "bytes */6", ByteArray(0), 6L)
    }
}
