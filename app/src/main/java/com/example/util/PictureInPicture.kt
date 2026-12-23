package com.example.util

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.os.Build
import android.util.Rational

/** PiP can be disabled by the device, window mode or user settings. */
fun Activity.tryEnterPlayerPip(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || isFinishing || isDestroyed ||
        isInPictureInPictureMode || !packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    ) return false
    return try {
        enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build())
    } catch (_: IllegalStateException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
