package com.example.update

import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

data class Release(val version: String, val code: Int, val notes: String, val url: String, val bytes: Long)

/** Only stable releases published by this repository are eligible. */
object GitHubUpdates {
    private const val PROJECT = "https://github.com/itsmebrow/modx"
    const val SOURCE = "$PROJECT/tree/cineflix-stable"
    const val RELEASES = "$PROJECT/releases"
    private const val LATEST = "https://api.github.com/repos/itsmebrow/modx/releases/latest"
    private const val MAX_APK_BYTES = 512L * 1024 * 1024
    private val tagPattern = Regex("""v[0-9]+(?:\.[0-9]+){1,3}""")
    private val assetPattern = Regex("""CineFlix-([1-9][0-9]*)\.apk""")
    private val client by lazy {
        OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(false).build()
    }

    fun latest(currentCode: Int): Release? {
        val request = Request.Builder().url(LATEST).header("User-Agent", "CineFlix-Android")
            .header("Accept", "application/vnd.github+json").build()
        return client.newCall(request).execute().use { response ->
            if (response.code == 404) return null // No published release yet.
            if (!response.isSuccessful) throw IOException("Update check returned HTTP ${response.code}")
            parse(JSONObject(response.body?.string() ?: throw IOException("Empty release")), currentCode)
        }
    }

    internal fun parse(json: JSONObject, currentCode: Int): Release? {
        if (json.optBoolean("draft", true) || json.optBoolean("prerelease", true)) return null
        val tag = json.optString("tag_name")
        if (!tagPattern.matches(tag)) return null
        val assets = json.optJSONArray("assets") ?: return null
        for (index in 0 until assets.length()) {
            val asset = assets.optJSONObject(index) ?: continue
            val name = asset.optString("name")
            val code = assetPattern.matchEntire(name)?.groupValues?.get(1)?.toIntOrNull() ?: continue
            val size = asset.optLong("size", 0)
            val url = "$RELEASES/download/$tag/$name"
            if (code > currentCode && size in 1..MAX_APK_BYTES && asset.optString("state") == "uploaded" &&
                asset.optString("browser_download_url") == url
            ) return Release(tag.drop(1), code, json.optString("body", "").take(4000), url, size)
        }
        return null
    }

    fun download(release: Release, apk: File, progress: (Int) -> Unit) {
        require(release.url == "$RELEASES/download/v${release.version}/CineFlix-${release.code}.apk")
        val initial = Request.Builder().url(release.url).header("User-Agent", "CineFlix-Android").build()
        var request = initial
        repeat(4) {
            client.newCall(request).execute().use { response ->
                if (response.isRedirect) {
                    val next = response.header("Location")?.let { request.url.resolve(it) }
                        ?: throw IOException("Invalid redirect")
                    if (!next.isHttps || next.port != 443 || next.host !in setOf(
                            "release-assets.githubusercontent.com", "objects.githubusercontent.com"
                        )) throw IOException("Unexpected release host")
                    request = initial.newBuilder().url(next).build()
                    return@repeat
                }
                if (response.code != 200) throw IOException("APK download returned HTTP ${response.code}")
                val body = response.body ?: throw IOException("Empty APK")
                var written = 0L
                var previous = -1
                apk.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    val input = body.byteStream()
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        written += count
                        if (written > release.bytes) throw IOException("Oversized APK")
                        out.write(buffer, 0, count)
                        val percent = (written * 100 / release.bytes).toInt()
                        if (percent != previous) {
                            progress(percent)
                            previous = percent
                        }
                    }
                }
                if (written != release.bytes) throw IOException("Incomplete APK")
                return
            }
        }
        throw IOException("Too many redirects")
    }
}
