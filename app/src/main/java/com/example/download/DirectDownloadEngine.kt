package com.example.download

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile

/**
 * Sidecar checkpoint for a direct MP4 part file: `<name>.part.direct`.
 * JSON shape: { etag, lastModified, downloadedBytes, url, updatedAt }
 * Written atomically (tmp + rename) after every progress flush.
 */
object DirectCheckpointStore {
    private const val EXTENSION = ".direct"
    private const val TMP_SUFFIX = ".tmp"

    data class Checkpoint(
        val etag: String,
        val lastModified: String,
        val downloadedBytes: Long,
        val url: String,
        val updatedAt: Long
    )

    fun checkpointFileFor(partFile: File): File = File(partFile.absolutePath + EXTENSION)

    fun read(partFile: File): Checkpoint? {
        val f = checkpointFileFor(partFile)
        if (!f.exists()) return null
        return try {
            val o = org.json.JSONObject(f.readText())
            Checkpoint(
                etag = o.optString("etag", ""),
                lastModified = o.optString("lastModified", ""),
                downloadedBytes = o.optLong("downloadedBytes", 0L),
                url = o.optString("url", ""),
                updatedAt = o.optLong("updatedAt", 0L)
            )
        } catch (_: Exception) {
            null
        }
    }

    fun write(partFile: File, etag: String, lastModified: String, downloadedBytes: Long, url: String) {
        val target = checkpointFileFor(partFile)
        val tmp = File(target.absolutePath + TMP_SUFFIX)
        val json = org.json.JSONObject()
            .put("etag", etag)
            .put("lastModified", lastModified)
            .put("downloadedBytes", downloadedBytes)
            .put("url", url)
            .put("updatedAt", System.currentTimeMillis())
        FileOutputStream(tmp).use { out ->
            out.write(json.toString().toByteArray(Charsets.UTF_8))
            out.flush()
            out.fd.sync()
        }
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            target.writeText(json.toString())
            tmp.delete()
        }
    }

    fun delete(partFile: File) {
        checkpointFileFor(partFile).delete()
        File(checkpointFileFor(partFile).absolutePath + TMP_SUFFIX).delete()
    }
}

/**
 * Result of a direct download attempt.
 */
sealed class DirectResult {
    data class Completed(val downloadedBytes: Long) : DirectResult()
    data class Paused(val downloadedBytes: Long) : DirectResult()
    object Cancelled : DirectResult()
    data class Failed(val reason: String, val downloadedBytes: Long) : DirectResult()
}

/**
 * Resume-aware direct MP4 download engine extracted from DownloadsViewModel.startDirectMp4Download.
 *
 * Fixes:
 *  - Transient errors now set Failed + KEEP the part file and a checkpoint sidecar.
 *  - Resume sends Range: bytes=N- and validates the 206 response (Content-Range start,
 *    ETag/Last-Modified match) before appending. 200 or mismatch → restart from zero.
 *  - 416 needs both matching length and a matching validator.
 *
 * Pure JVM: fetcher is constructor-injected ([HttpFetcher]).
 */
class DirectDownloadEngine(
    private val fetcher: HttpFetcher,
    private val sleeper: (Long) -> Unit = { Thread.sleep(it) },
    private val maxRetries: Int = 0,
    private val retryBackoffMs: Long = 1_000L
) {

    data class Progress(val downloadedBytes: Long, val totalBytes: Long, val progressPercent: Int)

    /**
     * @param url The direct media URL.
     * @param headers Request headers (UA/Referer/Cookie) built by the ViewModel.
     * @param partFile `.mp4.part` file to write to.
     * @param resume If true, try to continue from the part file + checkpoint; else start fresh.
     * @param isCancelled Polling predicate.
     * @param isPaused Polling predicate; engine parks while true (safe-point pause).
     * @param onProgress Called periodically with byte-accurate progress.
     */
    fun download(
        url: String,
        headers: Map<String, String>,
        partFile: File,
        resume: Boolean,
        isCancelled: () -> Boolean,
        isPaused: () -> Boolean,
        onProgress: (Progress) -> Unit
    ): DirectResult {
        var resumeOffset = 0L
        var storedValidator = ""
        val checkpoint = if (resume) DirectCheckpointStore.read(partFile) else null

        if (resume && checkpoint?.url == url && partFile.exists() && partFile.length() > 0L) {
            resumeOffset = partFile.length()
            storedValidator = DirectResumeValidator.validatorToken(
                checkpoint.etag.takeIf { it.isNotBlank() },
                checkpoint.lastModified.takeIf { it.isNotBlank() }
            )
        } else {
            // Deliberate fresh start (no checkpoint / resume refused): clear leftovers.
            DirectCheckpointStore.delete(partFile)
            if (partFile.exists()) partFile.delete()
            partFile.parentFile?.mkdirs()
            partFile.createNewFile()
        }

        var consecutiveFailures = 0
        var restarted = false
        var knownTotal: Long? = null

        while (true) {
            if (isCancelled()) return DirectResult.Cancelled
            waitWhilePaused(isCancelled, isPaused)
            // Cancelling while parked exits the park loop; stop before any fetch.
            if (isCancelled()) return DirectResult.Cancelled

            val attemptStartOffset = resumeOffset
            val reqHeaders = headers.toMutableMap()
            if (resumeOffset > 0L) {
                reqHeaders["Range"] = "bytes=$resumeOffset-"
                if (storedValidator.isNotBlank() && !storedValidator.startsWith("W/")) {
                    reqHeaders["If-Range"] = storedValidator
                }
            }

            var restart = false
            var retryableFailure = false

            // Stream the response body straight to disk in chunks (never readBytes/into RAM).
            // A null outcome requests the next range or a single clean restart.
            val outcome: DirectResult? = try {
                fetcher.stream(url, reqHeaders) { resp ->
                    val respEtag = resp.header("ETag")
                    val respLastModified = resp.header("Last-Modified")
                    val respContentRange = resp.header("Content-Range")
                    val headerValidator = DirectResumeValidator.validatorToken(
                        respEtag, respLastModified
                    )

                    when {
                        resp.code == 416 && resumeOffset > 0L -> {
                            val size = respContentRange?.trim()?.let {
                                Regex("""bytes [*]/([0-9]+)""").matchEntire(it)?.groupValues?.get(1)?.toLongOrNull()
                            }
                            if (size == resumeOffset && (knownTotal == null || knownTotal == size) &&
                                storedValidator.isNotBlank() && !storedValidator.startsWith("W/") &&
                                headerValidator == storedValidator && partFile.length() == size
                            ) {
                                DirectResult.Completed(resumeOffset)
                            } else {
                                restart = true
                                null
                            }
                        }

                        resp.code == 206 -> {
                            val verdict = DirectResumeValidator.validate206(
                                contentRange = respContentRange,
                                etag = respEtag,
                                lastModified = respLastModified,
                                expectedOffset = resumeOffset,
                                storedValidator = storedValidator
                            )
                            when (verdict) {
                                is DirectResumeValidator.Verdict.Restart -> {
                                    restart = true
                                    null
                                }
                                is DirectResumeValidator.Verdict.Continue -> {
                                    if (knownTotal != null && verdict.total != null && knownTotal != verdict.total) {
                                        restart = true
                                        return@stream null
                                    }
                                    knownTotal = verdict.total ?: knownTotal
                                    if (headerValidator.isNotBlank()) storedValidator = headerValidator
                                    streamBodyToPart(
                                        resp = resp,
                                        partFile = partFile,
                                        startOffset = resumeOffset,
                                        range = verdict,
                                        url = url,
                                        storedValidator = storedValidator,
                                        isCancelled = isCancelled,
                                        isPaused = isPaused,
                                        onProgress = onProgress
                                    ).also {
                                        if (it is DirectResult.Failed) retryableFailure = true
                                        // A server may satisfy an open range in multiple responses.
                                        if (it == null) {
                                            resumeOffset = verdict.rangeEnd + 1
                                            consecutiveFailures = 0
                                        }
                                    }
                                }
                            }
                        }

                        resp.code == 200 -> {
                            if (resumeOffset > 0L) {
                                restart = true
                                null
                            } else {
                                if (headerValidator.isNotBlank()) storedValidator = headerValidator
                                streamBodyToPart(
                                    resp = resp,
                                    partFile = partFile,
                                    startOffset = 0L,
                                    range = null,
                                    url = url,
                                    storedValidator = storedValidator,
                                    isCancelled = isCancelled,
                                    isPaused = isPaused,
                                    onProgress = onProgress
                                ).also {
                                    if (it is DirectResult.Failed) retryableFailure = true
                                }
                            }
                        }

                        else -> {
                            retryableFailure = isRetryableHttpStatus(resp.code)
                            persistCheckpoint(partFile, storedValidator, resumeOffset, url)
                            DirectResult.Failed("HTTP ${resp.code} downloading video", resumeOffset)
                        }
                    }
                }
            } catch (e: Exception) {
                // Transient network failure: KEEP part + checkpoint, retry if allowed.
                retryableFailure = true
                persistCheckpoint(partFile, storedValidator, resumeOffset, url)
                DirectResult.Failed(
                    "Network error: ${e.message ?: e.javaClass.simpleName}",
                    resumeOffset
                )
            }

            if (outcome != null) {
                if (outcome is DirectResult.Failed && retryableFailure && maxRetries > 0) {
                    val currentLen = if (partFile.exists()) partFile.length() else 0L
                    if (currentLen > attemptStartOffset) {
                        // Made forward progress before dropping — reset retry budget.
                        consecutiveFailures = 0
                    }
                    if (consecutiveFailures < maxRetries && !isCancelled()) {
                        consecutiveFailures++
                        resumeOffset = currentLen
                        val delayMs = retryBackoffMs * consecutiveFailures
                        if (delayMs > 0L) {
                            sleeper(delayMs)
                        }
                        continue
                    }
                }
                return outcome
            }

            if (restart) {
                if (restarted || resumeOffset == 0L) {
                    return DirectResult.Failed("Invalid range response", resumeOffset)
                }
                restarted = true
                knownTotal = null
                // Server can't resume safely: delete part + checkpoint, restart from zero.
                DirectCheckpointStore.delete(partFile)
                if (partFile.exists()) partFile.delete()
                partFile.parentFile?.mkdirs()
                partFile.createNewFile()
                resumeOffset = 0L
                storedValidator = ""
                // Re-request without Range on the next loop iteration.
                continue
            }
        }
    }

    private fun isRetryableHttpStatus(code: Int): Boolean =
        code == 408 || code == 429 || code in 500..599

    /**
     * Streams the live response body into [partFile] with a bounded 64 KiB buffer.
     * Appends for a validated 206 (at [startOffset]); a 200 overwrites the file.
     */
    private fun streamBodyToPart(
        resp: HttpStreamResponse,
        partFile: File,
        startOffset: Long,
        range: DirectResumeValidator.Verdict.Continue?,
        url: String,
        storedValidator: String,
        isCancelled: () -> Boolean,
        isPaused: () -> Boolean,
        onProgress: (Progress) -> Unit
    ): DirectResult? {
        val body = resp.body
        if (body == null) {
            persistCheckpoint(partFile, storedValidator, startOffset, url)
            return DirectResult.Failed("Empty response body", startOffset)
        }

        val totalBytes = if (range != null) range.total ?: -1L else resp.contentLength
        val expectedBytes = range?.let { it.rangeEnd - it.rangeStart + 1 } ?: resp.contentLength
        if (resp.contentLength >= 0 && expectedBytes != resp.contentLength) {
            return DirectResult.Failed("Inconsistent Content-Length", startOffset)
        }
        val append = startOffset > 0L
        var newOffset = startOffset
        var writtenThisResponse = 0L
        var streamError: Exception? = null
        var cancelledMidStream = false
        var pausedMidStream = false
        var lastPersistAt = System.currentTimeMillis()
        var lastPersistOffset = newOffset

        try {
            FileOutputStream(partFile, append).use { out ->
                if (range == null) {
                    // Defensive: a 200 must overwrite, never append.
                    out.channel.truncate(0)
                }
                // Persist URL + validator immediately so process death mid-movie stays resumable.
                persistCheckpoint(partFile, storedValidator, newOffset, url)
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    if (isCancelled()) {
                        cancelledMidStream = true
                        break
                    }
                    val read = body.read(buffer)
                    if (read < 0) break
                    if (read == 0) continue
                    if (expectedBytes >= 0 && read > expectedBytes - writtenThisResponse) {
                        throw IOException("Body exceeds advertised length")
                    }
                    out.write(buffer, 0, read)
                    newOffset += read
                    writtenThisResponse += read

                    if (isPaused()) {
                        pausedMidStream = true
                        break
                    }

                    val now = System.currentTimeMillis()
                    if (now - lastPersistAt >= 1_000L || newOffset - lastPersistOffset >= 4L * 1024 * 1024) {
                        persistCheckpoint(partFile, storedValidator, newOffset, url)
                        onProgress(
                            Progress(
                                downloadedBytes = newOffset,
                                totalBytes = totalBytes,
                                progressPercent = percentOf(newOffset, totalBytes)
                            )
                        )
                        lastPersistAt = now
                        lastPersistOffset = newOffset
                    }
                }
                out.flush()
                out.fd.sync()
            }
        } catch (e: Exception) {
            streamError = e
        }

        if (streamError != null) {
            // Keep bytes already received + checkpoint; a later resume validates via Range.
            persistCheckpoint(partFile, storedValidator, newOffset, url)
            return DirectResult.Failed(
                "Network error: ${streamError.message ?: streamError.javaClass.simpleName}",
                newOffset
            )
        }
        if (cancelledMidStream) return DirectResult.Cancelled

        if (writtenThisResponse == 0L) {
            persistCheckpoint(partFile, storedValidator, newOffset, url)
            return DirectResult.Failed("Empty response body", newOffset)
        }

        persistCheckpoint(partFile, storedValidator, newOffset, url)
        onProgress(
            Progress(
                downloadedBytes = newOffset,
                totalBytes = totalBytes,
                progressPercent = percentOf(newOffset, totalBytes)
            )
        )

        // Pause at the safe point after a full body pass or mid-stream chunk boundary.
        if (pausedMidStream || isPaused()) {
            persistCheckpoint(partFile, storedValidator, newOffset, url)
            return DirectResult.Paused(newOffset)
        }

        if (partFile.length() != newOffset || (expectedBytes >= 0 && writtenThisResponse != expectedBytes)) {
            return DirectResult.Failed("Incomplete download", newOffset)
        }
        // A range with unknown total also needs another request to establish EOF.
        if (range != null && range.total != newOffset) return null
        return DirectResult.Completed(newOffset)
    }

    private fun percentOf(downloadedBytes: Long, totalBytes: Long): Int =
        if (totalBytes > 0) ((downloadedBytes * 100) / totalBytes).toInt().coerceIn(0, 100) else 0

    private fun persistCheckpoint(partFile: File, validator: String, offset: Long, url: String) {
        // validatorToken() prefers a quoted ETag, so a Last-Modified token must go in the
        // lastModified slot to be re-derived correctly on read.
        val isQuoted = validator.startsWith("\"") && validator.endsWith("\"") && validator.length >= 2
        DirectCheckpointStore.write(
            partFile,
            etag = if (isQuoted) validator else "",
            lastModified = if (isQuoted) "" else validator,
            downloadedBytes = offset,
            url = url
        )
    }

    private fun waitWhilePaused(isCancelled: () -> Boolean, isPaused: () -> Boolean) {
        while (isPaused()) {
            if (isCancelled()) return
            sleeper(250)
        }
    }
}
