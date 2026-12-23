package com.example
import android.content.Context

/** One Coil cache and connection pool per process. */
internal object CineflixImageLoader {
    @Volatile private var installed = false
    @Synchronized
    fun ensureInstalled(appContext: Context) {
        if (installed) return
        val context = appContext.applicationContext
        val activityManager = context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val lowRam = activityManager.isLowRamDevice || activityManager.memoryClass <= 128
        val imageDispatcher = okhttp3.Dispatcher().apply {
            maxRequests = if (lowRam) 12 else 32
            maxRequestsPerHost = if (lowRam) 6 else 12
        }

        // Dedicated high-speed OkHttpClient for image/poster loading with parallel connection pool
        val imageOkHttpClient = okhttp3.OkHttpClient.Builder()
            .dns(com.example.data.network.AppDohDns)
            .dispatcher(imageDispatcher)
            .connectionPool(com.example.data.network.AppDohDns.registerConnectionPool(okhttp3.ConnectionPool(if (lowRam) 6 else 12, 5, java.util.concurrent.TimeUnit.MINUTES)))
            .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        // Configure high-performance Coil ImageLoader with instant Memory & Disk cache and SVG support
        val imageLoader = coil.ImageLoader.Builder(context)
            .components {
                add(coil.decode.SvgDecoder.Factory())
            }
            .okHttpClient(imageOkHttpClient)
            .memoryCache {
                coil.memory.MemoryCache.Builder(context)
                    .maxSizePercent(if (lowRam) 0.10 else 0.20)
                    .strongReferencesEnabled(true)
                    .build()
            }
            .diskCache {
                coil.disk.DiskCache.Builder()
                    .directory(context.cacheDir.resolve("image_cache"))
                    .maxSizeBytes((if (lowRam) 100L else 200L) * 1024 * 1024)
                    .build()
            }
            .respectCacheHeaders(true)
            .crossfade(false) // Instant 0ms transition for zero display lag
            .allowHardware(true) // Direct GPU rendering for fastest draw speed
            .allowRgb565(true) // Reduce memory footprint by 50% for 2x faster bitmap decode
            .build()
        coil.Coil.setImageLoader(imageLoader)

        installed = true
    }
}
