package com.example.ui.player

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import com.example.data.model.StreamItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

// A bounded cache isolated from normal playback and other quality candidates.
private object CineflixSwitchCache {
    private var instance: SimpleCache? = null
    @Synchronized
    fun get(context: Context): SimpleCache = instance ?: SimpleCache(
        File(context.applicationContext.cacheDir, "cineflix_auto_switch"),
        LeastRecentlyUsedCacheEvictor(64L * 1024 * 1024),
        StandaloneDatabaseProvider(context.applicationContext)
    ).also { instance = it }
}

internal class CineflixPreparedQuality(
    val stream: StreamItem,
    private val cache: Cache,
    private val scope: String
) {
    fun factory(upstream: DataSource.Factory, write: Boolean): DataSource.Factory {
        val factory = CacheDataSource.Factory().setCache(cache)
            .setUpstreamDataSourceFactory(upstream)
            .setCacheKeyFactory { spec -> scope + "|" + spec.uri.toString() + "|" + spec.key.orEmpty() }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        if (!write) factory.setCacheWriteDataSinkFactory(null)
        return factory
    }
}

// Same transport settings as the original Legacy player, including source-specific headers.
internal fun cineflixStreamHttpFactory(url: String, cookie: String, isCastle: Boolean, isAniFam: Boolean, legacy: Boolean): DefaultHttpDataSource.Factory {
    val ua = when {
        isCastle || url.contains("fcxmb.com") -> "okhttp/4.9.0"
        isAniFam -> "okhttp/4.12.0"
        else -> "MovieBoxPro/16.2.1 (Android 14; com.community.mbox.in)"
    }
    val factory = DefaultHttpDataSource.Factory().setUserAgent(ua)
        .setConnectTimeoutMs(if (legacy) 7_000 else 15_000)
        .setReadTimeoutMs(if (legacy) 12_000 else 20_000)
        .setAllowCrossProtocolRedirects(true)
    val headers = mutableMapOf<String, String>()
    if (isAniFam || url.contains("dramahot.top") || url.contains("zokoanime")) {
        headers["Referer"] = "https://zokoanime.video/"
        headers["Origin"] = "https://zokoanime.video"
    }
    if (cookie.isNotEmpty()) {
        if (cookie.contains("=") && (cookie.contains("Referer=") || cookie.contains("Origin=") || cookie.contains("User-Agent="))) {
            cookie.split(";").forEach { pair ->
                val parts = pair.split("=", limit = 2)
                if (parts.size == 2) headers[parts[0].trim()] = parts[1].trim()
            }
            headers["User-Agent"]?.let { factory.setUserAgent(it) }
        } else headers["Cookie"] = cookie
    }
    if (headers.isNotEmpty()) factory.setDefaultRequestProperties(headers)
    return factory
}

// Warm the actual target media around the current position while the visible player keeps playing.
// No source change unless a seekable target has buffered beyond the live playback position.
// Do not compete with the foreground on low-memory devices or during a stall.
internal suspend fun cineflixPrepareQuality(
    context: Context, current: ExoPlayer, target: StreamItem,
    isCastle: Boolean, isAniFam: Boolean, stillEligible: () -> Boolean
): CineflixPreparedQuality? {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    if (am == null || am.isLowRamDevice || am.memoryClass <= 128 || !current.isPlaying ||
        !current.isCurrentMediaItemSeekable || current.totalBufferedDuration < 6_000L ||
        !stillEligible() || Uri.parse(target.url).scheme != "https") return null
    val cache = try {
        withContext(Dispatchers.IO) { CineflixSwitchCache.get(context) }
    } catch (e: CancellationException) { throw e } catch (_: Exception) { return null }
    if (!stillEligible() || !current.isPlaying) return null
    val prepared = CineflixPreparedQuality(target, cache, UUID.randomUUID().toString())
    val start = current.currentPosition.coerceAtLeast(0L)
    val started = SystemClock.elapsedRealtime()
    val expectedDuration = current.duration
    if (expectedDuration <= 0L || expectedDuration - start < 12_000L) return null
    val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(3_000, 8_000, 500, 1_000)
        .setTargetBufferBytes(8 * 1024 * 1024)
        .setPrioritizeTimeOverSizeThresholds(true)
        .build()
    var warm: ExoPlayer? = null
    return try {
        val player = ExoPlayer.Builder(context.applicationContext).setLoadControl(loadControl).build()
        warm = player
        player.volume = 0f
        player.playWhenReady = false
        val http = cineflixStreamHttpFactory(target.url, target.cookie, isCastle, isAniFam, true)
        val factory = cineflixLegacyMediaFactory(context, prepared.factory(http, true))
        player.setMediaSource(factory.createMediaSource(MediaItem.fromUri(target.url)), start)
        player.prepare()
        var result: CineflixPreparedQuality? = null
        while (SystemClock.elapsedRealtime() - started < 6_000L) {
            delay(120)
            val elapsed = SystemClock.elapsedRealtime() - started
            val pos = current.currentPosition
            val maxAdvance = (elapsed * current.playbackParameters.speed).toLong() + 1_800L
            if (!stillEligible() || !current.isPlaying || current.totalBufferedDuration < 2_000L ||
                pos < start - 400L || pos > start + maxAdvance || player.playerError != null) break
            if (player.playbackState == Player.STATE_READY && player.isCurrentMediaItemSeekable &&
                player.duration > 0L && kotlin.math.abs(player.duration - expectedDuration) <= 2_000L &&
                pos >= start && player.bufferedPosition >= pos + 1_800L) {
                result = prepared
                break
            }
        }
        result
    } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
    finally { warm?.release() }
}
