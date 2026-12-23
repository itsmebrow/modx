package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import com.example.BuildConfig
import com.example.update.GitHubUpdates

object CineFlixShare {
    internal fun videoText(title: String) = "Watching $title on CineFlix\n" + GitHubUpdates.SOURCE

    internal fun musicText(title: String, artist: String) =
        "Listening to $title by $artist on CineFlix\n" + GitHubUpdates.SOURCE

    // No user identifiers, viewing history, device model, logs or playback URLs.
    internal fun reportText(version: String, android: String) = """
        CineFlix $version on Android $android

        What happened?

        What steps led to the problem?

        What did you expect?
    """.trimIndent()

    fun video(context: Context, title: String) = share(context, "Share video", videoText(title))

    fun music(context: Context, title: String, artist: String) =
        share(context, "Share track", musicText(title, artist))

    fun report(context: Context) =
        share(context, "Share a support report", reportText(BuildConfig.VERSION_NAME, Build.VERSION.RELEASE))

    private fun share(context: Context, title: String, message: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        try {
            context.startActivity(Intent.createChooser(intent, title))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No sharing app available", Toast.LENGTH_SHORT).show()
        }
    }
}
