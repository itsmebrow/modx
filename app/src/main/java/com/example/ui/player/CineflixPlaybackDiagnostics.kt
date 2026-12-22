package com.example.ui.player

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import java.io.IOException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.upstream.BandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class PlaybackDiagnosticReport(
    val host: String? = null,
    val engine: String? = null,
    val sourceNumber: Int? = null,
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
    val active: Boolean = false,
    val actualHeight: Int? = null,
    val mediaRestarts: Int = 0,
    val httpOpenCount: Int = 0,
    val httpOpenTotalMs: Long = 0,
    val httpOpenMaxMs: Long = 0,
    val httpOpenFailures: Int = 0,
    val mediaLoadCount: Int = 0,
    val mediaLoadMaxMs: Long = 0,
    val mediaLoadErrors: Int = 0,
    val lastLoadErrorType: String? = null
)

// One latest attempt in process memory only. No account, title, path, token,
// persistent logs or remote analytics. Updates occur on the main player thread.
internal object CineflixPlaybackDiagnostics {
    private val mutable = MutableStateFlow(PlaybackDiagnosticReport())
    val report = mutable.asStateFlow()
    private var mediaStart = 0L
    private var bufferStart = 0L
    private var seeking = false
    private var attempt = 0L
    private val mainHandler = Handler(Looper.getMainLooper())
    fun beginRequest() {
        attempt++
        mediaStart = 0L
        bufferStart = 0L
        seeking = false
        mutable.value = PlaybackDiagnosticReport()
    }
    fun sourceResult(ms: Long, available: Boolean) {
        mutable.value = mutable.value.copy(sourceMs = ms, sourceAvailable = available)
    }
    fun resetForSourceTest() {
        finishBuffer()
        val old = mutable.value
        attempt++
        mediaStart = 0L
        bufferStart = 0L
        seeking = false
        mutable.value = PlaybackDiagnosticReport(sourceMs = old.sourceMs, sourceAvailable = old.sourceAvailable)
    }
    fun beginMedia(host: String?, quality: String?, engine: String, sourceNumber: Int? = null): Long {
        finishBuffer()
        val old = mutable.value
        attempt++
        if (old.firstFrameMs == null) mediaStart = SystemClock.elapsedRealtime()
        bufferStart = 0L
        seeking = false
        mutable.value = old.copy(host = host, quality = quality, engine = engine, sourceNumber = sourceNumber, active = true, actualHeight = null,
            mediaRestarts = old.mediaRestarts + if (old.active) 1 else 0)
        return attempt
    }
    // Only actual upstream HTTP opens are measured. No extra requests or URL logging.
    fun httpOpen(token: Long, durationMs: Long, success: Boolean) {
        mainHandler.post {
            val r = mutable.value
            if (token == attempt && r.active) mutable.value = r.copy(
                httpOpenCount = r.httpOpenCount + 1,
                httpOpenTotalMs = r.httpOpenTotalMs + durationMs,
                httpOpenMaxMs = maxOf(r.httpOpenMaxMs, durationMs),
                httpOpenFailures = r.httpOpenFailures + if (success) 0 else 1
            )
        }
    }
    fun mediaLoaded(durationMs: Long) {
        val r = mutable.value
        if (r.active) mutable.value = r.copy(mediaLoadCount = r.mediaLoadCount + 1,
            mediaLoadMaxMs = maxOf(r.mediaLoadMaxMs, durationMs))
    }
    fun mediaLoadError(type: String) {
        val r = mutable.value
        if (r.active) mutable.value = r.copy(mediaLoadErrors = r.mediaLoadErrors + 1, lastLoadErrorType = type)
    }
    fun videoHeight(height: Int) {
        val r = mutable.value
        if (r.active && height > 0 && r.actualHeight != height) mutable.value = r.copy(actualHeight = height)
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
    fun stop() { finishBuffer(); attempt++; mutable.value = mutable.value.copy(active = false) }
}

// Delegate all data-source operations; only time open(), including connection and response headers.
internal fun cineflixMeasuredHttpFactory(factory: DataSource.Factory, token: Long): DataSource.Factory =
    DataSource.Factory {
        val upstream = factory.createDataSource()
        object : DataSource by upstream {
            override fun open(dataSpec: DataSpec): Long {
                val started = SystemClock.elapsedRealtime()
                var success = false
                try {
                    val length = upstream.open(dataSpec)
                    success = true
                    return length
                } finally {
                    CineflixPlaybackDiagnostics.httpOpen(token, SystemClock.elapsedRealtime() - started, success)
                }
            }
        }
    }

@Composable
internal fun CineflixObservePlayback(player: ExoPlayer, meter: DefaultBandwidthMeter) {
    DisposableEffect(player, meter) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() = CineflixPlaybackDiagnostics.firstFrame()
            override fun onVideoSizeChanged(videoSize: VideoSize) = CineflixPlaybackDiagnostics.videoHeight(videoSize.height)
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
            override fun onLoadCompleted(eventTime: AnalyticsListener.EventTime, loadEventInfo: LoadEventInfo, mediaLoadData: MediaLoadData) {
                CineflixPlaybackDiagnostics.mediaLoaded(loadEventInfo.loadDurationMs)
            }
            override fun onLoadError(eventTime: AnalyticsListener.EventTime, loadEventInfo: LoadEventInfo, mediaLoadData: MediaLoadData, error: IOException, wasCanceled: Boolean) {
                if (!wasCanceled) CineflixPlaybackDiagnostics.mediaLoadError(error.javaClass.simpleName)
            }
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
