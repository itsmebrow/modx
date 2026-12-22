package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.example.data.network.LocalMovieBoxServer
import com.example.data.network.MovieBoxLocalRouter
import com.example.ui.screens.MovieBoxApp
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.MovieViewModel
import com.example.util.AppNotificationHelper

class MainActivity : AppCompatActivity() {
    private val viewModel: MovieViewModel by viewModels()
    private var localServer: LocalMovieBoxServer? = null

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val prefs = com.example.data.preferences.PreferencesManager(this)
            if (!prefs.welcomeNotificationSent) {
                AppNotificationHelper.showWelcomeNotification(this)
                prefs.welcomeNotificationSent = true
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Anti-tamper & Anti-Frida environment check
        if (com.example.util.SecurityGuard.isFridaOrHookDetected()) {
            finishAffinity()
            return
        }

        AppNotificationHelper.ensureChannels(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !AppNotificationHelper.hasNotificationPermission(this)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val prefs = com.example.data.preferences.PreferencesManager(this)
            if (!prefs.welcomeNotificationSent) {
                AppNotificationHelper.showWelcomeNotification(this)
                prefs.welcomeNotificationSent = true
            }
        }
        
        try {
            com.google.android.gms.cast.framework.CastContext.getSharedInstance(this)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        
        // Initialize DNS-over-HTTPS before network/image clients
        com.example.data.network.AppDohDns.init(applicationContext)
        com.example.data.network.PikaShowNetworkClient.init(applicationContext)

        // Pre-warm in-process MovieBox token router without opening any local proxy socket
        MovieBoxLocalRouter.getInstance(applicationContext)

        val activityManager = getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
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
        val imageLoader = coil.ImageLoader.Builder(applicationContext)
            .components {
                add(coil.decode.SvgDecoder.Factory())
            }
            .okHttpClient(imageOkHttpClient)
            .memoryCache {
                coil.memory.MemoryCache.Builder(applicationContext)
                    .maxSizePercent(if (lowRam) 0.10 else 0.20)
                    .strongReferencesEnabled(true)
                    .build()
            }
            .diskCache {
                coil.disk.DiskCache.Builder()
                    .directory(applicationContext.cacheDir.resolve("image_cache"))
                    .maxSizeBytes((if (lowRam) 100L else 200L) * 1024 * 1024)
                    .build()
            }
            .respectCacheHeaders(true)
            .crossfade(false) // Instant 0ms transition for zero display lag
            .allowHardware(true) // Direct GPU rendering for fastest draw speed
            .allowRgb565(true) // Reduce memory footprint by 50% for 2x faster bitmap decode
            .build()
        coil.Coil.setImageLoader(imageLoader)

        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.parseColor("#0D0D11"))
        )
        setContent {
            MyApplicationTheme {
                MovieBoxApp(viewModel = viewModel)
            }
        }
        viewModel.handleNotificationIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.handleNotificationIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        com.example.data.network.AppDohDns.startAutoMonitoring()
    }

    override fun onStop() {
        com.example.data.network.AppDohDns.stopAutoMonitoring()
        super.onStop()
        if (!isChangingConfigurations && !isInPictureInPictureMode) viewModel.lockAdultCategory()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!com.example.cast.CastForegroundService.isCasting) {
            LocalMovieBoxServer.getInstance(applicationContext, 3000).stop()
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (viewModel.playInfo != null) {
            val pipBuilder = android.app.PictureInPictureParams.Builder()
            val aspectRatio = android.util.Rational(16, 9)
            pipBuilder.setAspectRatio(aspectRatio)
            enterPictureInPictureMode(pipBuilder.build())
        }
    }
}
