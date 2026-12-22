package com.example.ui.player

import android.content.Context
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy

// Port of the old CineFlix PlaybackBufferPolicy / initializePlayer configuration
// (itsmebrow/Cineflix 3017b83). Keep current source authorization and screen controls.
internal fun buildCineflixLegacyEngine(context: Context, meter: DefaultBandwidthMeter): ExoPlayer {
    val buffer = DefaultLoadControl.Builder()
        .setBufferDurationsMs(15_000, 45_000, 750, 1_500)
        .setPrioritizeTimeOverSizeThresholds(true)
        .build()
    return ExoPlayer.Builder(context.applicationContext)
        .setBandwidthMeter(meter)
        .setLoadControl(buffer)
        .build().apply {
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .clearViewportSizeConstraints()
                .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
                .setMaxVideoBitrate(Int.MAX_VALUE)
                .setForceHighestSupportedBitrate(false)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        }
}

internal fun cineflixLegacyMediaFactory(context: Context, http: DataSource.Factory): DefaultMediaSourceFactory =
    DefaultMediaSourceFactory(context.applicationContext)
        .setDataSourceFactory(http)
        .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(1))
