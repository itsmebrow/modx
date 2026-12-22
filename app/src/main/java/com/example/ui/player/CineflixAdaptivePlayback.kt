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

internal fun cineflixQualityAndSourceMenu(streams: List<StreamItem>, actualSources: List<StreamItem>, current: StreamItem?): List<CineflixQualityEntry> {
    val regular = cineflixQualityMenu(streams, current).map { CineflixQualityEntry(it, it.quality) }
    val real = actualSources.filter { validPlaybackStream(it) }.distinctBy { it.url to it.cookie }
    return regular + real.mapIndexed { index, stream ->
        CineflixQualityEntry(stream, "Source ${index + 1} · ${stream.quality.ifBlank { "Original" }}", index + 1)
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
    var visitedQualityUrls = mutableSetOf<String>()
}

// Native ABR handles adaptive manifests. Only separate fixed-quality URLs need
// explicit switching; never change source while paused, casting, seeking or manual.
@Composable
internal fun CineflixAdaptivePlayback(
    player: ExoPlayer, meter: DefaultBandwidthMeter, viewModel: MovieViewModel,
    subjectId: String, episodeId: String?, resourceId: String?, deviceCap: Int, enabled: Boolean
) {
    val state = remember(player, subjectId, episodeId, resourceId) { AutoPlaybackState() }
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
    val streams = viewModel.playInfo?.streamList.orEmpty()
    LaunchedEffect(player, state, current, streams, enabled, deviceCap) {
        if (enabled && current != null && playbackHeight(current.quality) != null && streams.any { it.url != current.url && playbackHeight(it.quality) != null }) {
            var bufferingSince = 0L
            var stableSamples = 0
            var lastCount = state.sampleCount
            state.visitedQualityUrls.add(current.url)
            while (isActive) {
                delay(2000)
                if (!viewModel.defaultStreamQuality.equals("Auto", true) || viewModel.isPlaybackLoading ||
                    viewModel.selectedStream != current || viewModel.selectedSubject?.id != subjectId ||
                    viewModel.currentEpisode?.episodeId != episodeId || viewModel.selectedResource?.resourceId != resourceId) break
                val now = SystemClock.elapsedRealtime()
                if (!player.playWhenReady || player.playbackState == Player.STATE_ENDED || player.playbackState == Player.STATE_IDLE) {
                    bufferingSince = 0L
                    stableSamples = 0
                    continue
                }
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
                } else if (player.isPlaying && fresh && bufferedMs >= 15_000L) {
                    if (state.sampleCount != lastCount) stableSamples++
                    if (stableSamples >= 5 && now - state.lastSwitch >= 60_000L && now - state.lastDowngrade >= 120_000L) {
                        target = nextAutoPlaybackStream(streams.filter { it.url !in state.visitedQualityUrls || now - state.lastDowngrade >= 180_000L }, current, deviceCap, (state.bitrate * 0.8).toLong(), false)
                    }
                } else stableSamples = 0
                lastCount = state.sampleCount
                if (target != null) {
                    // The existing media effect rebuilds only the new URL, from this position.
                    state.lastSwitch = now
                    if ((playbackHeight(target.quality) ?: currentHeight) < currentHeight) state.lastDowngrade = now
                    // A new URL must not inherit stale speed samples from the previous one.
                    state.lastSampleAt = 0L
                    state.bitrate = 0L
                    viewModel.playbackProgressMs = player.currentPosition.coerceAtLeast(0L)
                    viewModel.selectedStream = target
                    break
                }
            }
        }
    }
}
