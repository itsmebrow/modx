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

        CineflixImageLoader.ensureInstalled(applicationContext)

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
