package com.example.ui.player

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.SystemClock

/** Recent media-transfer estimate for the same active network.
 * Android's downstream estimate is a startup hint, not a measured speed test.
 */
internal object CineflixNetworkSpeed {
    private data class Sample(val network: Network, val bps: Long, val elapsed: Long)
    @Volatile private var last: Sample? = null

    fun record(context: Context, bps: Long) {
        if (bps <= 0L) return
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val active = runCatching { cm.activeNetwork }.getOrNull() ?: return
        last = Sample(active, bps, SystemClock.elapsedRealtime())
    }

    fun estimate(context: Context): Long {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return 0L
        val active = runCatching { cm.activeNetwork }.getOrNull() ?: return 0L
        val sample = last
        if (sample != null && sample.network == active &&
            SystemClock.elapsedRealtime() - sample.elapsed in 0L..120_000L) {
            return sample.bps
        }
        val kbps = runCatching { cm.getNetworkCapabilities(active)?.linkDownstreamBandwidthKbps }.getOrNull() ?: 0
        return kbps.toLong().coerceAtLeast(0L) * 1000L
    }
}
