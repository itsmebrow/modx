package com.example.ui.player

import android.app.ActivityManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.upstream.BandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import com.example.data.model.StreamItem
import com.example.data.model.validPlaybackStream
import com.example.data.model.playbackHeight
import com.example.data.model.autoQualityRequiredBps
import com.example.data.model.nextAutoPlaybackStream
import com.example.ui.viewmodel.MovieViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

internal fun cineflixAutoDeviceQualityCap(context: Context): Int {
    val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    return if (manager == null || manager.isLowRamDevice || manager.memoryClass <= 128) 720 else 1080
}

internal fun cineflixQualityMenu(streams: List<StreamItem>, current: StreamItem?): List<StreamItem> {
    val valid = (streams + listOfNotNull(current)).filter { validPlaybackStream(it) && it.quality.isNotBlank() }
        .distinctBy { it.url to it.quality }
    val fixed = valid.filterNot { it.quality.equals("Auto", true) }
        .sortedByDescending { playbackHeight(it.quality) ?: 0 }
    // UI-only Auto option. Its URL is never selected as a fabricated source.
    val option = valid.firstOrNull { it.quality.equals("Auto", true) } ?: valid.firstOrNull()?.copy(quality = "Auto")
    return listOfNotNull(option) + fixed
}

internal data class CineflixQualityEntry(
    val stream: StreamItem,
    val label: String,
    val sourceNumber: Int? = null
)

internal fun cineflixQualityAndSourceMenu(streams: List<StreamItem>, actualSources: List<StreamItem>, current: StreamItem?, probes: Map<String, Long> = emptyMap()): List<CineflixQualityEntry> {
    val regular = cineflixQualityMenu(streams, current).map { CineflixQualityEntry(it, if (it.quality.equals("Auto", true)) "Smart Auto" else it.quality) }
    val real = cineflixRealSources(actualSources)
    return regular + real.mapIndexed { index, stream ->
        val host = android.net.Uri.parse(stream.url).host ?: "Unknown host"
        val probe = probes[stream.url]?.let { if (it >= 0) " · ${it} ms" else " · Check failed" }.orEmpty()
        CineflixQualityEntry(stream, "Source ${index + 1} · $host · ${stream.quality.ifBlank { "Original" }}$probe", index + 1)
    }
}

internal fun cineflixMenuSelected(viewModel: MovieViewModel, entry: CineflixQualityEntry, pinned: StreamItem?): Boolean =
    if (pinned != null) entry.sourceNumber != null && entry.stream == pinned
    else entry.sourceNumber == null && cineflixQualitySelected(viewModel, entry.stream)

internal fun cineflixQualitySelected(viewModel: MovieViewModel, item: StreamItem): Boolean =
    if (viewModel.defaultStreamQuality.equals("Auto", true)) item.quality.equals("Auto", true)
    else !item.quality.equals("Auto", true) && viewModel.selectedStream == item

internal fun cineflixQualityLabel(viewModel: MovieViewModel): String {
    val playing = viewModel.selectedStream?.quality
    return if (viewModel.defaultStreamQuality.equals("Auto", true)) {
        if (playing.isNullOrBlank() || playing.equals("Auto", true)) "Auto" else "Auto ($playing)"
    } else playing ?: viewModel.defaultStreamQuality
}

internal fun cineflixChooseQuality(viewModel: MovieViewModel, player: ExoPlayer, item: StreamItem) {
    if (viewModel.isPlaybackLoading) return
    val chosen = if (item.quality.equals("Auto", true)) {
        viewModel.selectStreamByPreference(viewModel.playInfo?.streamList.orEmpty(), "Auto")
    } else item.takeIf { validPlaybackStream(it) }
    if (chosen == null) return
    viewModel.playbackProgressMs = player.currentPosition.coerceAtLeast(0L)
    viewModel.setDefaultStreamQualityPref(if (item.quality.equals("Auto", true)) "Auto" else chosen.quality)
    viewModel.selectedStream = chosen
}

private class AutoPlaybackState {
    var lastSwitch = SystemClock.elapsedRealtime()
    var lastSampleAt = 0L
    var bitrate = 0L
    var sampleCount = 0L
    var lastDowngrade = 0L
    var firstPlayingAt = 0L
    var earlyUpgradeUsed = false
    var lastWarmFailure = 0L
    var visitedQualityUrls = mutableSetOf<String>()
}

// Native ABR handles adaptive manifests. Only separate fixed-quality URLs need
// explicit switching; never change source while paused, casting, seeking or manual.
@Composable
internal fun CineflixAdaptivePlayback(
    player: ExoPlayer, meter: DefaultBandwidthMeter, viewModel: MovieViewModel,
    subjectId: String, episodeId: String?, resourceId: String?, deviceCap: Int, enabled: Boolean,
    prepareQualitySwitch: suspend (StreamItem, StreamItem) -> Boolean = { _, _ -> false },
    onQualitySwitch: (StreamItem, StreamItem) -> Unit = { _, _ -> }
) {
    val state = remember(player, subjectId, episodeId, resourceId) { AutoPlaybackState() }
    val prepareLatest = rememberUpdatedState(prepareQualitySwitch)
    val switchLatest = rememberUpdatedState(onQualitySwitch)
    DisposableEffect(meter, state) {
        val listener = BandwidthMeter.EventListener { elapsedMs, bytes, estimate ->
            if (elapsedMs > 0 && bytes > 0 && estimate > 0) {
                state.lastSampleAt = SystemClock.elapsedRealtime()
                state.bitrate = estimate
                state.sampleCount++
            }
        }
        meter.addEventListener(Handler(Looper.getMainLooper()), listener)
        onDispose { meter.removeEventListener(listener) }
    }
    val current = viewModel.selectedStream
    val info = viewModel.playInfo
    val actual = cineflixRealSources(info?.sourceList.orEmpty())
    // Never treat several labels for one adaptive manifest as different fixed URLs.
    val streams = if (actual.isNotEmpty()) actual else info?.streamList.orEmpty()
        .filter { validPlaybackStream(it) }.groupBy { it.url }.values
        .filter { group -> group.map { playbackHeight(it.quality) }.distinct().size == 1 }
        .map { it.first() }
    LaunchedEffect(player, state, current, streams, enabled, deviceCap) {
        if (enabled && current != null && playbackHeight(current.quality) != null && streams.any { it.url != current.url && playbackHeight(it.quality) != null }) {
            var bufferingSince = 0L
            var stableSamples = 0
            var lastCount = state.sampleCount
            state.visitedQualityUrls.add(current.url)
            while (isActive) {
                delay(1000)
                if (!viewModel.defaultStreamQuality.equals("Auto", true) || viewModel.isPlaybackLoading ||
                    viewModel.selectedStream != current || viewModel.selectedSubject?.id != subjectId ||
                    viewModel.currentEpisode?.episodeId != episodeId || viewModel.selectedResource?.resourceId != resourceId) break
                val now = SystemClock.elapsedRealtime()
                if (!player.playWhenReady || player.playbackState == Player.STATE_ENDED || player.playbackState == Player.STATE_IDLE) {
                    bufferingSince = 0L
                    stableSamples = 0
                    continue
                }
                if (player.isPlaying && state.firstPlayingAt == 0L) state.firstPlayingAt = now
                val earlyWindow = state.firstPlayingAt != 0L && now - state.firstPlayingAt <= 10_000L && !state.earlyUpgradeUsed
                val bufferedMs = player.totalBufferedDuration
                val fresh = now - state.lastSampleAt <= 12_000L && state.bitrate > 0
                val currentHeight = playbackHeight(current.quality) ?: break
                if (player.playbackState == Player.STATE_BUFFERING) {
                    if (bufferingSince == 0L) bufferingSince = now
                    stableSamples = 0
                } else bufferingSince = 0L
                val stalled = bufferingSince != 0L && now - bufferingSince >= 6_000L
                val weak = fresh && bufferedMs < 2_000L && state.bitrate < autoQualityRequiredBps(currentHeight) * 0.8
                val canDown = now - state.lastSwitch >= 15_000L && (stalled || weak || currentHeight > deviceCap)
                var target: StreamItem? = null
                if (canDown) {
                    target = nextAutoPlaybackStream(streams, current, deviceCap, if (fresh) state.bitrate else 0L, true)
                } else if (player.isPlaying && fresh && bufferedMs >= 6_000L && earlyWindow &&
                    now - state.firstPlayingAt >= 2_000L && state.sampleCount >= 2 && state.lastDowngrade == 0L) {
                    // Jump directly to the highest sustainable real resolution once.
                    val budget = (state.bitrate * 0.8).toLong()
                    target = streams.filter { validPlaybackStream(it) && it.url != current.url }
                        .filter { stream ->
                            val h = playbackHeight(stream.quality) ?: 0
                            h > currentHeight && h <= deviceCap && autoQualityRequiredBps(h) <= budget
                        }.maxByOrNull { playbackHeight(it.quality) ?: 0 }
                    if (target != null) state.earlyUpgradeUsed = true
                } else if (player.isPlaying && fresh && bufferedMs >= 15_000L) {
                    if (state.sampleCount != lastCount) stableSamples++
                    if (stableSamples >= 5 && now - state.lastSwitch >= 60_000L && now - state.lastDowngrade >= 120_000L) {
                        target = nextAutoPlaybackStream(streams.filter { it.url !in state.visitedQualityUrls || now - state.lastDowngrade >= 180_000L }, current, deviceCap, (state.bitrate * 0.8).toLong(), false)
                    }
                } else stableSamples = 0
                lastCount = state.sampleCount
                if (target != null) {
                    val upgrading = (playbackHeight(target.quality) ?: currentHeight) > currentHeight
                    // Fixed URLs must be warmed before voluntary upgrades. Native adaptive
                    // manifests continue using Media3 ABR; emergency downgrades may still rebuffer.
                    if (upgrading) {
                        if (state.lastWarmFailure != 0L && now - state.lastWarmFailure < 30_000L) continue
                        if (!prepareLatest.value(current, target)) {
                            state.lastWarmFailure = SystemClock.elapsedRealtime()
                            stableSamples = 0
                            continue
                        }
                        if (!player.isPlaying || viewModel.selectedStream != current ||
                            !viewModel.defaultStreamQuality.equals("Auto", true) ||
                            viewModel.currentEpisode?.episodeId != episodeId ||
                            viewModel.selectedResource?.resourceId != resourceId) break
                    }
                    state.lastSwitch = SystemClock.elapsedRealtime()
                    if ((playbackHeight(target.quality) ?: currentHeight) < currentHeight) state.lastDowngrade = now
                    // A new URL must not inherit stale speed samples from the previous one.
                    state.lastSampleAt = 0L
                    state.bitrate = 0L
                    viewModel.playbackProgressMs = player.currentPosition.coerceAtLeast(0L)
                    switchLatest.value(current, target)
                    viewModel.selectedStream = target
                    break
                }
            }
        }
    }
}


// Only actual authorized HTTP(S) sources are candidates. Probe a bounded prefix,
// without downloading complete videos or inventing URLs. A probe is a network
// signal, not proof that the decoder can render the media.
internal fun cineflixRealSources(streams: List<StreamItem>): List<StreamItem> =
    streams.filter { validPlaybackStream(it) && android.net.Uri.parse(it.url).scheme.equals("https", true) }
        .distinctBy { it.url }

internal suspend fun cineflixProbeSources(streams: List<StreamItem>, isCastle: Boolean, isAniFam: Boolean): Map<String, Long> =
    kotlinx.coroutines.coroutineScope {
        streams.take(4).map { source ->
            async(kotlinx.coroutines.Dispatchers.IO) {
                val started = SystemClock.elapsedRealtime()
                val ua = when {
                    isCastle || source.url.contains("fcxmb.com") -> "okhttp/4.9.0"
                    isAniFam -> "okhttp/4.12.0"
                    else -> "MovieBoxPro/16.2.1 (Android 14; com.community.mbox.in)"
                }
                val headers = mutableMapOf<String, String>()
                if (isAniFam || source.url.contains("dramahot.top") || source.url.contains("zokoanime")) {
                    headers["Referer"] = "https://zokoanime.video/"
                    headers["Origin"] = "https://zokoanime.video"
                }
                if (source.cookie.isNotEmpty()) {
                    if (source.cookie.contains("Referer=") || source.cookie.contains("Origin=") || source.cookie.contains("User-Agent=")) {
                        source.cookie.split(";").forEach { pair ->
                            val parts = pair.split("=", limit = 2)
                            if (parts.size == 2) headers[parts[0].trim()] = parts[1].trim()
                        }
                    } else headers["Cookie"] = source.cookie
                }
                val factory = androidx.media3.datasource.DefaultHttpDataSource.Factory()
                    .setUserAgent(headers["User-Agent"] ?: ua)
                    .setConnectTimeoutMs(1800)
                    .setReadTimeoutMs(1800)
                    .setDefaultRequestProperties(headers)
                val ds = factory.createDataSource()
                val elapsed = try {
                    ds.open(androidx.media3.datasource.DataSpec.Builder()
                        .setUri(android.net.Uri.parse(source.url)).setLength(8192L).build())
                    val bytes = ByteArray(8192)
                    val n = ds.read(bytes, 0, bytes.size)
                    if (n > 0) SystemClock.elapsedRealtime() - started else -1L
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    -1L
                } finally {
                    runCatching { ds.close() }
                }
                source.url to elapsed
            }
        }.map { it.await() }.toMap()
    }
