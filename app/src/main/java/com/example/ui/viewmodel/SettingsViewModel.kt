package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Base64
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.PreferencesManager
import com.example.util.SecurityGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val latestVersionName: String,
    val latestVersionCode: Int,
    val changelog: String,
    val downloadUrl: String,
    val isForceUpdate: Boolean
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = PreferencesManager(application)

    // Developer & Sandbox / Lockout State
    var isDeveloper by mutableStateOf(prefs.isDeveloper)
        internal set

    var isEmulatorDetected by mutableStateOf(false)
        internal set

    var isLocked by mutableStateOf(false)
        internal set

    var passwordAttempts by mutableStateOf(0)
    var showPasswordDialog by mutableStateOf(false)
    var showDocsScreen by mutableStateOf(false)
    var customMcc by mutableStateOf(prefs.spCode.ifEmpty { "40401" })
    var customCountryIso by mutableStateOf(prefs.localIso.ifEmpty { "in" })
    var mockHost by mutableStateOf(prefs.mockHost)
    var detectedDeviceIso by mutableStateOf("IN")
        internal set

    // Notification Preferences
    var notificationsUpdateEnabled by mutableStateOf(prefs.notificationsUpdateEnabled)
        private set

    var notificationsRecommendationsEnabled by mutableStateOf(prefs.notificationsRecommendationsEnabled)
        private set

    // 12-Hour Premium Provider Unlock (AniFam, Castle & MX Player)
    var remoteAdsEnabled by mutableStateOf(true)
        private set

    var isPremiumUnlocked by mutableStateOf(prefs.isPremiumUnlocked())
        private set

    var lastSupportAdClickTime by mutableStateOf(0L)
    var showSupportDialog by mutableStateOf(false)
    var pendingProviderSwitch by mutableStateOf<String?>(null)

    // In-App Update State
    var availableUpdateInfo by mutableStateOf<AppUpdateInfo?>(null)
    var isCheckingUpdate by mutableStateOf(false)
    var isDownloadingUpdate by mutableStateOf(false)
    var updateDownloadProgress by mutableStateOf(0)
    var updateStatusMessage by mutableStateOf("")

    fun hasShownMxGeoWarning(): Boolean = prefs.mxGeoWarningShown

    fun markMxGeoWarningShown() {
        prefs.mxGeoWarningShown = true
    }

    fun setUpdateNotificationsEnabled(enabled: Boolean) {
        prefs.notificationsUpdateEnabled = enabled
        notificationsUpdateEnabled = enabled
    }

    fun setRecommendationNotificationsEnabled(enabled: Boolean) {
        prefs.notificationsRecommendationsEnabled = enabled
        notificationsRecommendationsEnabled = enabled
    }

    fun refreshPremiumUnlockStatus(): Boolean {
        if (!remoteAdsEnabled) {
            isPremiumUnlocked = true
            return true
        }
        val status = prefs.isPremiumUnlocked()
        isPremiumUnlocked = status
        return status
    }

    fun fetchRemoteAdConfig() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val gatewayUrl = SecurityGuard.decrypt(
                    "MikgPzVDX0QDC2VxZ21VHk1MULqhqO6anIyKjvL8pvTVz9/K1Cp+LyczU0gFBGEua2N9WV9FTYSk4fk="
                )
                val configUrl = Uri.parse(gatewayUrl).buildUpon().clearQuery().build().toString()
                val client = OkHttpClient.Builder()
                    .connectTimeout(8, TimeUnit.SECONDS)
                    .readTimeout(8, TimeUnit.SECONDS)
                    .build()
                val req = Request.Builder()
                    .url(configUrl)
                    .header("Cache-Control", "no-cache")
                    .build()
                val body = client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string() else null
                } ?: return@launch
                val enabled = JSONObject(body).optBoolean("adsEnabled", true)
                withContext(Dispatchers.Main) {
                    remoteAdsEnabled = enabled
                    refreshPremiumUnlockStatus()
                }
            } catch (_: Exception) {}
        }
    }

    fun getRemainingUnlockTimeFormatted(): String = prefs.getRemainingUnlockTimeFormatted()

    fun launchSupportAd(context: Context) {
        lastSupportAdClickTime = System.currentTimeMillis()
        try {
            val gatewayUrl = SecurityGuard.decrypt(
                "MikgPzVDX0QDC2VxZ21VHk1MULqhqO6anIyKjvL8pvTVz9/K1Cp+LyczU0gFBGEua2N9WV9FTYSk4fk="
            )
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(gatewayUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            android.util.Log.e("SettingsViewModel", "Failed to launch external browser for support ad", e)
        }
    }

    fun verifySupportAd(requiredSeconds: Int = 13): Pair<Boolean, Long> {
        if (lastSupportAdClickTime <= 0L) return Pair(false, 0L)
        val elapsedSeconds = (System.currentTimeMillis() - lastSupportAdClickTime) / 1000L
        return if (elapsedSeconds >= requiredSeconds) {
            prefs.unlockPremium()
            isPremiumUnlocked = true
            lastSupportAdClickTime = 0L
            Pair(true, elapsedSeconds)
        } else {
            Pair(false, elapsedSeconds)
        }
    }

    fun checkLockoutStatus() {
        prefs.applyDeveloperBypass()
        isEmulatorDetected = false
        isLocked = false
    }

    fun submitDeveloperPassword(password: String): Boolean {
        val salt = "-321"
        val targetHash = "031A68C3912D796E235A72EE0BF89C16"
        val calculatedHash = md5Hash(password.lowercase() + salt).uppercase()
        return if (calculatedHash == targetHash || password.lowercase() == "or666") {
            prefs.applyDeveloperBypass()
            isDeveloper = true
            isLocked = false
            showPasswordDialog = false
            passwordAttempts = 0
            true
        } else {
            false
        }
    }

    private fun md5Hash(input: String): String {
        val md = MessageDigest.getInstance("MD5")
        val digest = md.digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun updateMockHost(host: String) {
        prefs.mockHost = host
        mockHost = host
    }

    private val updatePrefs = application.getSharedPreferences("cineflix_required_update", Context.MODE_PRIVATE)
    private var automaticUpdateChecked = false
    private var cachedPolicyInitialized = false

    private fun currentVersion(): Long {
        val app = getApplication<Application>()
        val info = app.packageManager.getPackageInfo(app.packageName, 0)
        @Suppress("DEPRECATION")
        return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    }

    private fun parseCineflixUpdate(raw: String): AppUpdateInfo? {
        val json = JSONObject(raw)
        fun version(key: String): Long {
            val value = json.get(key) as? Number ?: error("Invalid version")
            val n = value.toDouble()
            require(n.isFinite() && n >= 1 && n <= Int.MAX_VALUE && n == n.toLong().toDouble())
            return n.toLong()
        }
        val min = version("minimumVersionCode")
        val latest = version("latestVersionCode")
        require(latest >= min)
        val name = json.getString("versionName").trim()
        val url = json.getString("downloadUrl")
        require(name.isNotBlank() && name.length <= 40 && isCineflixReleaseUrl(url))
        val installed = currentVersion()
        if (installed >= latest) return null
        return AppUpdateInfo(name, latest.toInt(), json.optString("notes").take(600), url, installed < min)
    }

    private fun isCineflixReleaseUrl(value: String): Boolean = runCatching {
        val uri = java.net.URI(value)
        val roots = listOf("/itsmebrow/CineFlix-Releases/releases", "/itsmebrow/Cineflix/releases")
        uri.scheme == "https" && uri.host == "github.com" && uri.rawUserInfo == null &&
            (uri.port == -1 || uri.port == 443) && uri.normalize() == uri &&
            roots.any { uri.path == it || uri.path.startsWith("$it/") }
    }.getOrDefault(false)

    fun checkForUpdates(isManualCheck: Boolean = false, onComplete: ((Boolean, String) -> Unit)? = null) {
        if (!cachedPolicyInitialized) {
            cachedPolicyInitialized = true
            val cached = runCatching {
                updatePrefs.getString("policy", null)?.let { parseCineflixUpdate(it) }
            }.getOrNull()?.takeIf { it.isForceUpdate }
            availableUpdateInfo = cached
            if (cached == null) updatePrefs.edit().remove("policy").apply()
        }
        if (isCheckingUpdate || (!isManualCheck && automaticUpdateChecked)) return
        automaticUpdateChecked = true
        isCheckingUpdate = true
        viewModelScope.launch {
            try {
                val raw = withContext(Dispatchers.IO) {
                    val http = OkHttpClient.Builder().connectTimeout(6, TimeUnit.SECONDS)
                        .readTimeout(8, TimeUnit.SECONDS).callTimeout(12, TimeUnit.SECONDS)
                        .followRedirects(false).followSslRedirects(false).build()
                    val request = Request.Builder()
                        .url("https://cineflix-c8515-default-rtdb.asia-southeast1.firebasedatabase.app/appUpdate.json")
                        .header("Cache-Control", "no-cache, no-store").build()
                    http.newCall(request).execute().use { response ->
                        require(response.isSuccessful)
                        val source = response.body?.source() ?: error("Empty policy")
                        require(!source.request(16385L))
                        source.readUtf8()
                    }
                }
                val policy = parseCineflixUpdate(raw)
                availableUpdateInfo = policy
                if (policy?.isForceUpdate == true) updatePrefs.edit().putString("policy", raw).apply()
                else updatePrefs.edit().remove("policy").apply()
                if (isManualCheck) onComplete?.invoke(policy != null, if (policy != null) "New update available" else "You are up to date")
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) {
                if (isManualCheck) onComplete?.invoke(false, "Unable to check CineFlix update policy. Try again.")
            } finally { isCheckingUpdate = false }
        }
    }

    private fun validateUpdateApk(context: Context, file: File, expected: Int): Boolean = runCatching {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val flag = if (Build.VERSION.SDK_INT >= 28) android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES else android.content.pm.PackageManager.GET_SIGNATURES
        val archive = pm.getPackageArchiveInfo(file.absolutePath, flag) ?: return false
        val installed = pm.getPackageInfo(context.packageName, flag)
        @Suppress("DEPRECATION")
        fun certs(info: android.content.pm.PackageInfo): Set<String> {
            val signatures = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
            return signatures.orEmpty().map { Base64.encodeToString(it.toByteArray(), Base64.NO_WRAP) }.toSet()
        }
        @Suppress("DEPRECATION")
        val version = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode else archive.versionCode.toLong()
        val installedCerts = certs(installed)
        archive.packageName == context.packageName && version == expected.toLong() && version > currentVersion() &&
            installedCerts.isNotEmpty() && certs(archive) == installedCerts
    }.getOrDefault(false)

    fun downloadAndInstallUpdate(context: Context, downloadUrl: String) {
        if (isDownloadingUpdate) return
        val policy = availableUpdateInfo ?: return
        if (policy.downloadUrl != downloadUrl || !isCineflixReleaseUrl(downloadUrl)) return
        if (!java.net.URI(downloadUrl).path.endsWith(".apk", ignoreCase = true)) {
            try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            catch (_: Exception) { Toast.makeText(context, "Unable to open releases", Toast.LENGTH_SHORT).show() }
            return
        }
        val existing = File(context.cacheDir, "update.apk")
        isDownloadingUpdate = true
        updateDownloadProgress = 0
        updateStatusMessage = "Connecting..."

        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (existing.isFile && validateUpdateApk(context, existing, policy.latestVersionCode)) {
                    withContext(Dispatchers.Main) {
                        isDownloadingUpdate = false
                        updateStatusMessage = "Ready to install"
                        if (availableUpdateInfo == policy) installApk(context, existing)
                    }
                    return@launch
                }
                val client = OkHttpClient.Builder()
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(45, TimeUnit.SECONDS)
                    .followRedirects(true)
                    .followSslRedirects(false)
                    .build()

                val request = Request.Builder()
                    .url(downloadUrl)
                    .header("User-Agent", "CineFlix")
                    .build()

                val response = client.newCall(request).execute()
                if (!response.isSuccessful) {
                    response.close()
                    withContext(Dispatchers.Main) {
                        isDownloadingUpdate = false
                        updateStatusMessage = "Download failed. Tap to retry."
                        Toast.makeText(context, "Download failed: HTTP ${response.code}", Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }

                val body = response.body ?: throw Exception("Empty response body")
                val contentLength = body.contentLength()
                val cacheDir = context.cacheDir
                val apkFile = File(cacheDir, "update.apk")
                if (apkFile.exists()) apkFile.delete()

                response.use {
                body.byteStream().use { inputStream ->
                FileOutputStream(apkFile).use { outputStream ->
                val buffer = ByteArray(8 * 1024)
                var bytesRead: Int
                var totalBytesRead: Long = 0
                var lastUiUpdate = 0L
                fun mb(bytes: Long): String = String.format(java.util.Locale.US, "%.1f MB", bytes / 1048576.0)
                while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                    outputStream.write(buffer, 0, bytesRead)
                    totalBytesRead += bytesRead
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (now - lastUiUpdate >= 200L) {
                        lastUiUpdate = now
                        val progress = if (contentLength > 0) ((totalBytesRead * 100) / contentLength).toInt().coerceIn(0,99) else 0
                        val sizeText = if (contentLength > 0) mb(totalBytesRead) + " / " + mb(contentLength) else mb(totalBytesRead) + " downloaded"
                        withContext(Dispatchers.Main) {
                            updateDownloadProgress = progress
                            updateStatusMessage = sizeText
                        }
                    }
                }
                if (contentLength > 0 && totalBytesRead != contentLength) error("Incomplete APK")
                outputStream.flush()
                }
                }
                }
                withContext(Dispatchers.Main) {
                    updateDownloadProgress = 100
                    updateStatusMessage = "Verifying APK…"
                }
                val validApk = validateUpdateApk(context, apkFile, policy.latestVersionCode)
                withContext(Dispatchers.Main) {
                    isDownloadingUpdate = false
                    updateStatusMessage = "Ready to install"
                    if (availableUpdateInfo == policy && validApk) installApk(context, apkFile)
                    else { apkFile.delete(); updateStatusMessage = "Invalid update APK"; Toast.makeText(context, "Update package, version or signature does not match", Toast.LENGTH_LONG).show() }
                }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) {
                    isDownloadingUpdate = false
                    updateStatusMessage = "Download failed. Tap to retry."
                    Toast.makeText(context, "Update download failed. Check your internet connection.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun installApk(context: Context, apkFile: File) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (!context.packageManager.canRequestPackageInstalls()) {
                    val settingsIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    updateStatusMessage = "Allow installation, then tap Install update"
                    context.startActivity(settingsIntent)
                    Toast.makeText(context, "Please allow 'Install unknown apps' and tap Install update", Toast.LENGTH_LONG).show()
                    return
                }
            }

            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                apkFile
            )

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
            }

            val resInfoList = context.packageManager.queryIntentActivities(
                intent,
                android.content.pm.PackageManager.MATCH_DEFAULT_ONLY
            )
            for (resolveInfo in resInfoList) {
                context.grantUriPermission(
                    resolveInfo.activityInfo.packageName,
                    apkUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }

            val preferredInstallers = listOf(
                "com.google.android.packageinstaller",
                "com.android.packageinstaller"
            )
            val systemInstaller = resInfoList.firstOrNull { it.activityInfo.packageName in preferredInstallers }
            if (systemInstaller != null) {
                intent.setClassName(systemInstaller.activityInfo.packageName, systemInstaller.activityInfo.name)
            }

            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "Failed to launch installer: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
