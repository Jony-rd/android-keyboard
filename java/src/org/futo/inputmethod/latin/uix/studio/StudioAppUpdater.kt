package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class StudioReleaseInfo(
    val tagName: String,
    val title: String,
    val notes: String,
    val remoteBuildNumber: Int,
    val apkUrl: String,
    val apkName: String,
    val apkSizeBytes: Long
)

/**
 * In-app APK updater backed by raw CDN metadata + direct GitHub Release APK download.
 * Avoids api.github.com's 60/hr anonymous mobile-IP 403 rate limit!
 */
object StudioAppUpdater {
    private const val META_URL =
        "https://raw.githubusercontent.com/Jony-rd/android-keyboard/studio-typing/presets/latest_release.json"
    private const val DIRECT_APK_URL =
        "https://github.com/Jony-rd/android-keyboard/releases/download/latest/android-keyboard-unstable-release.apk"

    fun getInstalledVersionName(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"
    }.getOrDefault("unknown")

    @Suppress("DEPRECATION")
    fun getInstalledVersionCode(context: Context): Int = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode.toInt()
        } else {
            info.versionCode
        }
    }.getOrDefault(0)

    private fun parseBuildNumber(tag: String): Int {
        val digits = Regex("(\\d+)").findAll(tag).lastOrNull()?.value
        return digits?.toIntOrNull() ?: 0
    }

    suspend fun checkLatestRelease(): Result<StudioReleaseInfo> = withContext(Dispatchers.IO) {
        // 1. Primary: raw.githubusercontent.com JSON (fast CDN, zero 403 rate limits on mobile data!)
        val metaRes = runCatching {
            val conn = (URL(META_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 9000
                readTimeout = 10000
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", "StudioKeys-Updater")
            }
            try {
                if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val apkUrl = json.optString("apkUrl", DIRECT_APK_URL).ifBlank { DIRECT_APK_URL }
                val apkName = json.optString("apkName", "android-keyboard-unstable-release.apk")
                val buildNum = json.optInt("buildNumber", 0)
                val title = json.optString("title", if (buildNum > 0) "Build #$buildNum" else "Latest")
                StudioReleaseInfo(
                    tagName = "latest",
                    title = title,
                    notes = "",
                    remoteBuildNumber = buildNum,
                    apkUrl = apkUrl,
                    apkName = apkName,
                    apkSizeBytes = json.optLong("apkSizeBytes", 0L)
                )
            } finally {
                conn.disconnect()
            }
        }
        if (metaRes.isSuccess) return@withContext metaRes

        // 2. Fallback: verify direct rolling release APK URL directly (also avoids api.github.com 403!)
        runCatching {
            val conn = (URL(DIRECT_APK_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                instanceFollowRedirects = true
                connectTimeout = 9000
                readTimeout = 10000
                setRequestProperty("User-Agent", "StudioKeys-Updater")
            }
            try {
                if (conn.responseCode !in 200..399) error("HTTP ${conn.responseCode}")
                val size = conn.contentLengthLong.coerceAtLeast(0L)
                StudioReleaseInfo(
                    tagName = "latest",
                    title = "Latest Release",
                    notes = "",
                    remoteBuildNumber = Int.MAX_VALUE,
                    apkUrl = DIRECT_APK_URL,
                    apkName = "android-keyboard-unstable-release.apk",
                    apkSizeBytes = size
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun downloadApk(
        context: Context,
        release: StudioReleaseInfo,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(dir, "StudioKeys-latest.apk")
            val conn = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 12000
                readTimeout = 30000
                setRequestProperty("User-Agent", "StudioKeys-Updater")
            }
            try {
                if (conn.responseCode !in 200..299) error("Download failed (HTTP ${conn.responseCode})")
                val total = conn.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
                var downloaded = 0L
                val buf = ByteArray(16 * 1024)
                conn.inputStream.use { input ->
                    outFile.outputStream().use { output ->
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            downloaded += n
                            if (total > 0L) {
                                onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
                onProgress(1f)
                outFile
            } finally {
                conn.disconnect()
            }
        }
    }

    /** Launches Android's built-in installer (prompts for one-time permission if needed). */
    fun installApk(context: Context, apkFile: File): Result<Unit> = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(permIntent)
            error("Turn on 'Allow from this source', then tap Install again.")
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.studio_updater",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }
}
