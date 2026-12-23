package com.example.download

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.app.ActivityCompat
import java.io.File

/**
 * Shared download storage resolution + runtime permission helpers for CineFlix.
 *
 * Android 11+ refuses writes into the shared Movies/CineFlix folder until the app holds
 * All-files access (MANAGE_EXTERNAL_STORAGE). Android 6..10 need the legacy
 * WRITE_EXTERNAL_STORAGE runtime grant. Every directory is verified with a real
 * create probe because scoped storage can report exists()/canWrite() while still
 * failing file creation with EPERM.
 */
object DownloadStorageAccess {
    const val APP_FOLDER = "CineFlix"
    const val REQUEST_WRITE_STORAGE = 102

    /** Scan both generations without creating, moving or renaming existing media. */
    fun candidateDirs(context: Context): List<File> {
        val publicMovies = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
        val external = try {
            context.getExternalFilesDirs(Environment.DIRECTORY_MOVIES).filterNotNull()
        } catch (_: Exception) {
            emptyList()
        }
        return mediaRoots(publicMovies, external, context.filesDir)
    }

    internal fun mediaRoots(publicMovies: File, external: List<File>, internalDir: File): List<File> {
        val bases = (listOf(publicMovies) + external + internalDir).distinctBy { it.absolutePath }
        return bases.map { File(it, APP_FOLDER) } +
            bases.map { File(it, "AnyFilm") } + File(publicMovies, "Genga World")
    }

    /** Public Movies/CineFlix folder only when writable; otherwise app-specific, then internal. */
    fun directory(context: Context, storageMode: String): File {
        if (storageMode == "sdcard") {
            try {
                val extDirs = context.getExternalFilesDirs(Environment.DIRECTORY_MOVIES)
                if (extDirs != null && extDirs.size > 1) {
                    for (i in 1 until extDirs.size) {
                        val root = extDirs[i] ?: continue
                        if (Environment.getExternalStorageState(root) != Environment.MEDIA_MOUNTED) continue
                        val sdDir = File(root, APP_FOLDER)
                        if (writable(sdDir)) return sdDir
                    }
                }
            } catch (_: Throwable) {}
        }

        try {
            val pubBase = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
            if (pubBase != null) {
                val pubDir = File(pubBase, APP_FOLDER)
                if (hasPublicStorageAccess() && writable(pubDir)) return pubDir
            }
        } catch (_: Throwable) {}

        try {
            val appExt = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
            if (appExt != null) {
                val appDir = File(appExt, APP_FOLDER)
                if (writable(appDir)) return appDir
            }
        } catch (_: Throwable) {}

        val internalDir = File(context.filesDir, APP_FOLDER)
        if (!internalDir.exists()) internalDir.mkdirs()
        return internalDir
    }

    fun hasPublicStorageAccess(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

    /** Returns the native runtime permission that displays Android's standard Allow / Don't allow popup. */
    private fun runtimeMediaPermission(): String = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> Manifest.permission.READ_MEDIA_VIDEO
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> Manifest.permission.READ_EXTERNAL_STORAGE
        else -> Manifest.permission.WRITE_EXTERNAL_STORAGE
    }

    /** True while the runtime storage/media permission popup has not been granted yet. */
    fun needsPublicStorageAccess(context: Context): Boolean {
        return context.checkSelfPermission(runtimeMediaPermission()) !=
            PackageManager.PERMISSION_GRANTED
    }

    /** Shows Android's native runtime permission popup instead of opening system Settings. */
    fun requestPublicStorageAccess(context: Context) {
        val activity = findActivity(context) ?: return
        ActivityCompat.requestPermissions(
            activity,
            arrayOf(runtimeMediaPermission()),
            REQUEST_WRITE_STORAGE
        )
    }

    private fun findActivity(context: Context?): Activity? {
        var current = context
        while (current != null) {
            if (current is Activity) return current
            current = (current as? android.content.ContextWrapper)?.baseContext
        }
        return null
    }

    fun writable(dir: File): Boolean {
        return try {
            if (!dir.isDirectory && !dir.mkdirs()) return false
            val probe = File(dir, ".write_probe_${System.nanoTime()}")
            if (probe.createNewFile()) {
                probe.delete()
                true
            } else {
                false
            }
        } catch (_: Throwable) {
            false
        }
    }
}
