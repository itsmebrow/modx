package com.example.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File

/** Fail closed on unknown certificates. Android's installer still performs its own checks. */
@Suppress("DEPRECATION")
fun Context.matchesInstalledApp(apk: File, expectedCode: Int): Boolean {
    val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
    val flags = if (modern) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
    val installed = packageManager.getPackageInfo(packageName, flags)
    val candidate = packageManager.getPackageArchiveInfo(apk.absolutePath, flags) ?: return false
    fun PackageInfo.code() = if (modern) longVersionCode else versionCode.toLong()
    fun PackageInfo.signers() = if (modern) signingInfo?.apkContentsSigners?.toSet() else signatures?.toSet()
    val trusted = installed.signers()
    return candidate.packageName == packageName && candidate.code() == expectedCode.toLong() &&
        candidate.code() > installed.code() && !trusted.isNullOrEmpty() && candidate.signers() == trusted
}
