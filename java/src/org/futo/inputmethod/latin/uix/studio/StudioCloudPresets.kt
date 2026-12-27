package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

@Serializable
data class CloudPresetEntry(
    val id: String,
    val name: String,
    val description: String = "",
    val accentHex: Int = 0xFF22D3EE.toInt(),
    val secondaryHex: Int = 0xFFF97316.toInt(),
    val config: StudioDesignConfig
)

@Serializable
data class CloudPresetPack(
    val version: Int = 1,
    val presets: List<CloudPresetEntry> = emptyList()
)

/**
 * Fetches & caches downloadable cyberdeck themes straight from GitHub so you can
 * add brand-new presets, cable rigs, fan setups, and colors with ZERO APK rebuild!
 */
object StudioCloudPresets {
    const val DEFAULT_FEED_URL =
        "https://raw.githubusercontent.com/Jony-rd/android-keyboard/studio-typing/presets/studio_presets.json"

    private const val PREFS_NAME = "studio_cloud_presets_v1"
    private const val KEY_JSON = "cached_pack_json"
    private const val KEY_URL = "custom_feed_url"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun getFeedUrl(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_URL, null)
        return if (saved.isNullOrBlank()) DEFAULT_FEED_URL else saved.trim()
    }

    fun setFeedUrl(context: Context, url: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_URL, url.trim()).apply()
    }

    fun getCached(context: Context): List<StudioPreset> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_JSON, null) ?: return emptyList()
        return parsePackJson(raw).map { it.toStudioPreset() }
    }

    fun parsePackJson(raw: String): List<CloudPresetEntry> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        return runCatching {
            if (trimmed.startsWith("[")) {
                json.decodeFromString<List<CloudPresetEntry>>(trimmed)
            } else {
                json.decodeFromString<CloudPresetPack>(trimmed).presets
            }
        }.getOrElse { emptyList() }
    }

    fun importFromJson(context: Context, raw: String): Result<Int> {
        val entries = parsePackJson(raw)
        if (entries.isEmpty()) {
            return Result.failure(IllegalArgumentException("No valid presets found in JSON"))
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val encoded = json.encodeToString(CloudPresetPack(version = 1, presets = entries))
        prefs.edit().putString(KEY_JSON, encoded).apply()
        return Result.success(entries.size)
    }

    suspend fun syncFromUrl(context: Context, urlOverride: String? = null): Result<List<StudioPreset>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val targetUrl = (urlOverride ?: getFeedUrl(context)).trim()
                val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 9000
                    readTimeout = 10000
                    setRequestProperty("Cache-Control", "no-cache")
                    setRequestProperty("User-Agent", "StudioKeys-ThemeSync")
                }
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        error("HTTP $code")
                    }
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val entries = parsePackJson(body)
                    if (entries.isEmpty()) error("Pack had 0 valid themes")
                    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    prefs.edit()
                        .putString(KEY_JSON, json.encodeToString(CloudPresetPack(version = 1, presets = entries)))
                        .apply()
                    entries.map { it.toStudioPreset() }
                } finally {
                    conn.disconnect()
                }
            }
        }

    private fun CloudPresetEntry.toStudioPreset(): StudioPreset = StudioPreset(
        id = "cloud_$id",
        name = name,
        description = description,
        accentHex = accentHex,
        secondaryHex = secondaryHex,
        config = config.normalized()
    )
}
