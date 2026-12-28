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
 * Self-contained in-app APK updater backed by public GitHub Releases.
 * No tokens embedded in the APK, no browser required, no zip extraction!
 */
object StudioAppUpdater {
    private const val RELEASES_API =
        "https://api.github.com/repos/Jony-rd/android-keyboard/releases/latest"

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
        runCatching {
            val conn = (URL(RELEASES_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 9000
                readTimeout = 10000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "StudioKeys-Updater")
            }
            try {
                val code = conn.responseCode
                if (code == 404) error("No published release yet — run one APK build first!")
                if (code !in 200..299) error("GitHub returned HTTP $code")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val tag = json.optString("tag_name", "")
                val name = json.optString("name", tag)
                val notes = json.optString("body", "")
                val assets = json.optJSONArray("assets") ?: error("Release has no APK attached")
                var apkUrl = ""
                var apkName = ""
                var apkSize = 0L
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    val an = a.optString("name", "")
                    if (an.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = a.optString("browser_download_url", "")
                        apkName = an
                        apkSize = a.optLong("size", 0L)
                        break
                    }
                }
                if (apkUrl.isBlank()) error("Release has no .apk asset attached")
                StudioReleaseInfo(
                    tagName = tag,
                    title = name.ifBlank { tag },
                    notes = notes,
                    remoteBuildNumber = parseBuildNumber(name.ifBlank { tag }),
                    apkUrl = apkUrl,
                    apkName = apkName,
                    apkSizeBytes = apkSize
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
