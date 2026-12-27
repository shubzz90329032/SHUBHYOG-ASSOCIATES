package com.example.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import com.example.data.CompanyConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class InstalledApkInfo(
    val versionName: String,
    val apkSizeBytes: Long,
    val isSplitApk: Boolean
)

fun getInstalledApkInfo(context: Context): InstalledApkInfo {
    val appInfo = context.applicationInfo
    val versionName = runCatching {
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
        pkgInfo.versionName?.takeIf { it.isNotBlank() } ?: "1.0"
    }.getOrDefault("1.0")

    val sourceFile = File(appInfo.sourceDir)
    val sizeBytes = if (sourceFile.exists() && sourceFile.canRead()) sourceFile.length() else 0L
    val isSplit = !appInfo.splitSourceDirs.isNullOrEmpty()
    return InstalledApkInfo(
        versionName = versionName,
        apkSizeBytes = sizeBytes,
        isSplitApk = isSplit
    )
}

fun formatApkSizeMb(bytes: Long): String {
    if (bytes <= 0L) return "APK"
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}

fun sanitizeApkVersion(versionName: String): String {
    return versionName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "1.0" }
}

fun buildEmployeeInviteMessage(versionName: String): String {
    return buildString {
        appendLine("Shubhyog Associates — Shubhyog HR App (v$versionName)")
        appendLine()
        appendLine("Open or share this app to mark attendance, apply for leave, view festival holidays, download documents & payslips:")
        appendLine(CompanyConstants.SHARED_APP_URL)
        appendLine()
        appendLine("Steps: Sign in with your Google account and wait for HR Admin approval.")
    }.trimEnd()
}

suspend fun shareInstalledApk(context: Context): Result<String> {
    return try {
        val info = getInstalledApkInfo(context)
        if (info.isSplitApk) {
            return Result.failure(
                IllegalStateException(
                    "This installation uses split APKs and cannot be shared as one file. Use Share Link instead."
                )
            )
        }

        val apkFile = withContext(Dispatchers.IO) {
            val source = File(context.applicationInfo.sourceDir)
            if (!source.exists() || !source.canRead()) {
                error("Could not read installed APK file on this device.")
            }
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            exportDir.listFiles { file ->
                file.isFile && file.name.startsWith("Shubhyog_HR_") && file.name.endsWith(".apk")
            }?.forEach { old -> old.delete() }

            val target = File(exportDir, "Shubhyog_HR_v${sanitizeApkVersion(info.versionName)}.apk")
            source.inputStream().use { input ->
                target.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            }
            target
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Shubhyog HR Android App (v${info.versionName})")
            putExtra(
                Intent.EXTRA_TEXT,
                "Install Shubhyog HR (v${info.versionName}) on your Android phone and sign in with your Google account."
            )
            clipData = ClipData.newRawUri("Shubhyog HR APK", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share Shubhyog HR APK via").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
        Result.success(apkFile.name)
    } catch (e: Exception) {
        Result.failure(e)
    }
}

fun shareAppInviteLink(context: Context): Result<Unit> {
    return try {
        val info = getInstalledApkInfo(context)
        val message = buildEmployeeInviteMessage(info.versionName)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Shubhyog HR App — Employee Invite")
            putExtra(Intent.EXTRA_TEXT, message)
        }
        val chooser = Intent.createChooser(shareIntent, "Share Shubhyog HR Link via").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }
}
