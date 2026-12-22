package com.example.ui.player

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.upstream.BandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class PlaybackDiagnosticReport(
    val host: String? = null,
    val quality: String? = null,
    val sourceMs: Long? = null,
    val sourceAvailable: Boolean? = null,
    val firstFrameMs: Long? = null,
    val bitrateBps: Long? = null,
    val transferredBytes: Long = 0,
    val transferMs: Long = 0,
    val rebufferCount: Int = 0,
    val rebufferMs: Long = 0,
    val droppedFrames: Int = 0,
    val error: String? = null,
    val active: Boolean = false
)

// One latest attempt in process memory only. No account, title, path, token,
// persistent logs or remote analytics. Updates occur on the main player thread.
internal object CineflixPlaybackDiagnostics {
    private val mutable = MutableStateFlow(PlaybackDiagnosticReport())
    val report = mutable.asStateFlow()
    private var mediaStart = 0L
    private var bufferStart = 0L
    private var seeking = false
    fun beginRequest() {
        mediaStart = 0L
        bufferStart = 0L
        seeking = false
        mutable.value = PlaybackDiagnosticReport()
    }
    fun sourceResult(ms: Long, available: Boolean) {
        mutable.value = mutable.value.copy(sourceMs = ms, sourceAvailable = available)
    }
    fun beginMedia(host: String?, quality: String?) {
        val old = mutable.value
        mediaStart = SystemClock.elapsedRealtime()
        bufferStart = 0L
        seeking = false
        mutable.value = PlaybackDiagnosticReport(host = host, quality = quality,
            sourceMs = old.sourceMs, sourceAvailable = old.sourceAvailable, active = true)
    }
    fun firstFrame() {
        if (mediaStart > 0 && mutable.value.active && mutable.value.firstFrameMs == null)
            mutable.value = mutable.value.copy(firstFrameMs = SystemClock.elapsedRealtime() - mediaStart)
    }
    fun bandwidth(ms: Int, bytes: Long, estimate: Long) {
        val r = mutable.value
        if (r.active && ms > 0 && bytes > 0) mutable.value = r.copy(
            bitrateBps = estimate.takeIf { it > 0 },
            transferredBytes = r.transferredBytes + bytes, transferMs = r.transferMs + ms)
    }
    fun dropped(count: Int) {
        val r = mutable.value
        if (r.active && count > 0) mutable.value = r.copy(droppedFrames = r.droppedFrames + count)
    }
    fun seek() { finishBuffer(); seeking = true }
    fun state(state: Int, playing: Boolean) {
        if (!mutable.value.active) return
        if (state == Player.STATE_READY) seeking = false
        val shouldCount = state == Player.STATE_BUFFERING && playing && !seeking && mutable.value.firstFrameMs != null
        if (shouldCount && bufferStart == 0L) {
            bufferStart = SystemClock.elapsedRealtime()
            mutable.value = mutable.value.copy(rebufferCount = mutable.value.rebufferCount + 1)
        } else if (!shouldCount) finishBuffer()
    }
    private fun finishBuffer() {
        if (bufferStart == 0L) return
        val elapsed = (SystemClock.elapsedRealtime() - bufferStart).coerceAtLeast(0L)
        bufferStart = 0L
        mutable.value = mutable.value.copy(rebufferMs = mutable.value.rebufferMs + elapsed)
    }
    fun fail(code: String) {
        if (!mutable.value.active) return
        finishBuffer()
        mutable.value = mutable.value.copy(error = code)
    }
    fun stop() { finishBuffer(); mutable.value = mutable.value.copy(active = false) }
}

@Composable
internal fun CineflixObservePlayback(player: ExoPlayer, meter: DefaultBandwidthMeter) {
    DisposableEffect(player, meter) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() = CineflixPlaybackDiagnostics.firstFrame()
            override fun onPlaybackStateChanged(playbackState: Int) =
                CineflixPlaybackDiagnostics.state(playbackState, player.playWhenReady)
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) =
                CineflixPlaybackDiagnostics.state(player.playbackState, playWhenReady)
            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) CineflixPlaybackDiagnostics.seek()
            }
            override fun onPlayerError(error: PlaybackException) = CineflixPlaybackDiagnostics.fail(error.errorCodeName)
        }
        val analytics = object : AnalyticsListener {
            override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
                CineflixPlaybackDiagnostics.dropped(droppedFrames)
            }
        }
        val bandwidth = BandwidthMeter.EventListener { elapsed, bytes, estimate ->
            CineflixPlaybackDiagnostics.bandwidth(elapsed, bytes, estimate)
        }
        player.addListener(listener)
        player.addAnalyticsListener(analytics)
        meter.addEventListener(Handler(Looper.getMainLooper()), bandwidth)
        onDispose {
            player.removeListener(listener)
            player.removeAnalyticsListener(analytics)
            meter.removeEventListener(bandwidth)
            CineflixPlaybackDiagnostics.stop()
        }
    }
}
