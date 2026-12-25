package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.util.LruCache
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.futo.inputmethod.keyboard.Key
import org.futo.inputmethod.latin.common.Constants
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Stores user-picked custom photos for individual keys and for the split keyboard divider.
 * Uses ImageDecoder (API 28+) / single-read ByteArray fallback so one-shot File Manager
 * content:// URIs, HEIC, WebP, PNG, and JPEG all work reliably on modern Android devices.
 */
object StudioMediaStore {
    private const val DIR_NAME = "studio_media"
    private const val DIVIDER_FILE = "divider.png"
    private const val KEY_PREFIX = "key_"
    private const val MAX_KEY_IMAGE_PX = 256
    private const val MAX_DIVIDER_WIDTH_PX = 360
    private const val MAX_DIVIDER_HEIGHT_PX = 1200
    private const val MAX_INPUT_BYTES = 20 * 1024 * 1024 // 20 MB safety guard

    private val bitmapCache = object : LruCache<String, Bitmap>(10 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private val missingKeys = mutableSetOf<String>()

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    private val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val clipPath = Path()
    private val srcRect = Rect()
    private val dstRect = RectF()

    private fun mediaDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun sanitizeKeyId(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (c in raw.lowercase()) {
            when {
                c in 'a'..'z' || c in '0'..'9' || c == '_' || c == '-' -> sb.append(c)
                else -> sb.append("u${c.code.toString(16)}")
            }
        }
        return sb.toString().ifEmpty { "unknown" }
    }

    @JvmStatic
    fun keyIdForKey(key: Key): String? {
        return when (key.code) {
            Constants.CODE_SPACE -> "space"
            Constants.CODE_DELETE -> "delete"
            Constants.CODE_ENTER, Constants.CODE_SHIFT_ENTER -> "enter"
            Constants.CODE_SHIFT -> "shift"
            Constants.CODE_SWITCH_ALPHA_SYMBOL -> "symbol"
            else -> {
                when (key.iconId) {
                    "action_up" -> "arrow_up"
                    "action_down" -> "arrow_down"
                    "action_left" -> "arrow_left"
                    "action_right" -> "arrow_right"
                    else -> {
                        val lbl = key.label
                        if (lbl.isNotEmpty() && lbl.length <= 2) {
                            "char_${sanitizeKeyId(lbl)}"
                        } else if (key.code >= 33 && key.code <= 126) {
                            "char_${sanitizeKeyId(key.code.toChar().toString())}"
                        } else {
                            null
                        }
                    }
                }
            }
        }
    }

    fun keyIdForSingleLabel(label: String): String {
        val trimmed = label.trim()
        return when (trimmed.lowercase()) {
            "space" -> "space"
            "delete", "backspace" -> "delete"
            "enter", "return" -> "enter"
            "shift" -> "shift"
            "symbol", "?123" -> "symbol"
            "arrow_up", "up" -> "arrow_up"
            "arrow_down", "down" -> "arrow_down"
            "arrow_left", "left" -> "arrow_left"
            "arrow_right", "right" -> "arrow_right"
            else -> "char_${sanitizeKeyId(trimmed)}"
        }
    }

    fun displayNameForKeyId(keyId: String): String {
        return when (keyId) {
            "space" -> "Spacebar"
            "delete" -> "Delete"
            "enter" -> "Enter"
            "shift" -> "Shift"
            "symbol" -> "Symbols (?123)"
            "arrow_up" -> "Arrow Up"
            "arrow_down" -> "Arrow Down"
            "arrow_left" -> "Arrow Left"
            "arrow_right" -> "Arrow Right"
            else -> {
                if (keyId.startsWith("char_")) {
                    val raw = keyId.removePrefix("char_")
                    if (raw.startsWith("u") && raw.length > 1) {
                        val code = raw.removePrefix("u").toIntOrNull(16)
                        if (code != null) return "Key \"${code.toChar()}\""
                    }
                    "Key \"${raw.uppercase()}\""
                } else {
                    keyId
                }
            }
        }
    }

    private fun keyFile(context: Context, keyId: String): File =
        File(mediaDir(context), "${KEY_PREFIX}${sanitizeKeyId(keyId)}.png")

    private fun keyFileLegacyJpg(context: Context, keyId: String): File =
        File(mediaDir(context), "${KEY_PREFIX}${sanitizeKeyId(keyId)}.jpg")

    private fun dividerFile(context: Context): File =
        File(mediaDir(context), DIVIDER_FILE)

    private fun dividerFileLegacyJpg(context: Context): File =
        File(mediaDir(context), "divider.jpg")

    private fun bumpVersion() {
        _version.value = _version.value + 1
    }

    private fun readUriBytes(context: Context, uri: Uri): ByteArray? {
        return context.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                total += n
                if (total > MAX_INPUT_BYTES) return null
                out.write(buf, 0, n)
            }
            out.toByteArray()
        }
    }

    private fun scaleDownIfNeeded(raw: Bitmap, maxW: Int, maxH: Int): Bitmap {
        val scale = minOf(
            maxW.toFloat() / raw.width.toFloat(),
            maxH.toFloat() / raw.height.toFloat(),
            1.0f
        )
        if (scale >= 0.999f) return raw
        val targetW = (raw.width * scale).toInt().coerceAtLeast(1)
        val targetH = (raw.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
        if (scaled !== raw) raw.recycle()
        return scaled
    }

    private fun decodeUriBitmap(context: Context, uri: Uri, maxW: Int, maxH: Int): Pair<Bitmap?, String?> {
        // Primary path: ImageDecoder handles PNG, JPEG, WebP, HEIC & transparency natively on API 28+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                    val ow = info.size.width
                    val oh = info.size.height
                    if (ow > 0 && oh > 0) {
                        val s = minOf(maxW.toFloat() / ow, maxH.toFloat() / oh, 1.0f)
                        if (s < 1.0f) {
                            decoder.setTargetSize(
                                (ow * s).toInt().coerceAtLeast(1),
                                (oh * s).toInt().coerceAtLeast(1)
                            )
                        }
                    }
                }
                return scaleDownIfNeeded(decoded, maxW, maxH) to null
            } catch (_: Exception) {
                // Fall through to single-read ByteArray decoder
            }
        }

        // Single-read ByteArray fallback (never opens one-shot content:// URI twice!)
        return try {
            val bytes = readUriBytes(context, uri)
                ?: return null to "Could not read that file from File Manager."
            if (bytes.isEmpty()) return null to "Selected file was empty."

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val origW = bounds.outWidth
            val origH = bounds.outHeight
            if (origW <= 0 || origH <= 0) {
                return null to "Unsupported image format. Try PNG or JPG."
            }

            var sample = 1
            while ((origW / sample) > maxW * 2 || (origH / sample) > maxH * 2) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                ?: return null to "Android could not decode that image."
            scaleDownIfNeeded(raw, maxW, maxH) to null
        } catch (e: Exception) {
            null to (e.localizedMessage ?: "Failed to open image.")
        }
    }

    private fun saveBitmapPng(bitmap: Bitmap, dest: File): Boolean {
        return try {
            FileOutputStream(dest).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 92, out)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun saveKeyPhoto(context: Context, keyId: String, uri: Uri): Pair<Boolean, String> {
        val cleanId = sanitizeKeyId(keyId)
        val (bmp, err) = decodeUriBitmap(context, uri, MAX_KEY_IMAGE_PX, MAX_KEY_IMAGE_PX)
        if (bmp == null) return false to (err ?: "Could not load that image.")
        val dest = keyFile(context, cleanId)
        val legacy = keyFileLegacyJpg(context, cleanId)
        if (legacy.exists()) legacy.delete()
        val ok = saveBitmapPng(bmp, dest)
        return if (ok) {
            val cacheKey = "${KEY_PREFIX}$cleanId"
            synchronized(missingKeys) { missingKeys.remove(cacheKey) }
            bitmapCache.put(cacheKey, bmp)
            bumpVersion()
            true to "Added photo to ${displayNameForKeyId(cleanId)}!"
        } else {
            bmp.recycle()
            false to "Could not save photo to app storage."
        }
    }

    fun removeKeyPhoto(context: Context, keyId: String) {
        val cleanId = sanitizeKeyId(keyId)
        keyFile(context, cleanId).let { if (it.exists()) it.delete() }
        keyFileLegacyJpg(context, cleanId).let { if (it.exists()) it.delete() }
        val cacheKey = "${KEY_PREFIX}$cleanId"
        bitmapCache.remove(cacheKey)
        synchronized(missingKeys) { missingKeys.add(cacheKey) }
        bumpVersion()
    }

    fun saveDividerPhoto(context: Context, uri: Uri): Pair<Boolean, String> {
        val (bmp, err) = decodeUriBitmap(context, uri, MAX_DIVIDER_WIDTH_PX, MAX_DIVIDER_HEIGHT_PX)
        if (bmp == null) return false to (err ?: "Could not load that graphic.")
        val legacy = dividerFileLegacyJpg(context)
        if (legacy.exists()) legacy.delete()
        val ok = saveBitmapPng(bmp, dividerFile(context))
        return if (ok) {
            synchronized(missingKeys) { missingKeys.remove(DIVIDER_FILE) }
            bitmapCache.put(DIVIDER_FILE, bmp)
            bumpVersion()
            true to "Divider graphic applied!"
        } else {
            bmp.recycle()
            false to "Could not save divider graphic."
        }
    }

    fun removeDividerPhoto(context: Context) {
        dividerFile(context).let { if (it.exists()) it.delete() }
        dividerFileLegacyJpg(context).let { if (it.exists()) it.delete() }
        bitmapCache.remove(DIVIDER_FILE)
        synchronized(missingKeys) { missingKeys.add(DIVIDER_FILE) }
        bumpVersion()
    }

    @JvmStatic
    fun getKeyBitmap(context: Context, keyId: String): Bitmap? {
        val cleanId = sanitizeKeyId(keyId)
        val cacheKey = "${KEY_PREFIX}$cleanId"
        bitmapCache.get(cacheKey)?.let { if (!it.isRecycled) return it }
        synchronized(missingKeys) {
            if (missingKeys.contains(cacheKey)) return null
        }
        val file = keyFile(context, cleanId).takeIf { it.exists() }
            ?: keyFileLegacyJpg(context, cleanId).takeIf { it.exists() }
        if (file == null) {
            synchronized(missingKeys) { missingKeys.add(cacheKey) }
            return null
        }
        val bmp = BitmapFactory.decodeFile(file.absolutePath)
        if (bmp != null) {
            bitmapCache.put(cacheKey, bmp)
        } else {
            synchronized(missingKeys) { missingKeys.add(cacheKey) }
        }
        return bmp
    }

    @JvmStatic
    fun getDividerBitmap(context: Context): Bitmap? {
        bitmapCache.get(DIVIDER_FILE)?.let { if (!it.isRecycled) return it }
        synchronized(missingKeys) {
            if (missingKeys.contains(DIVIDER_FILE)) return null
        }
        val file = dividerFile(context).takeIf { it.exists() }
            ?: dividerFileLegacyJpg(context).takeIf { it.exists() }
        if (file == null) {
            synchronized(missingKeys) { missingKeys.add(DIVIDER_FILE) }
            return null
        }
        val bmp = BitmapFactory.decodeFile(file.absolutePath)
        if (bmp != null) {
            bitmapCache.put(DIVIDER_FILE, bmp)
        } else {
            synchronized(missingKeys) { missingKeys.add(DIVIDER_FILE) }
        }
        return bmp
    }

    fun listCustomKeyIds(context: Context): List<String> {
        val dir = mediaDir(context)
        return dir.listFiles()
            ?.filter { it.isFile && it.name.startsWith(KEY_PREFIX) && (it.name.endsWith(".png") || it.name.endsWith(".jpg")) }
            ?.map { it.name.removePrefix(KEY_PREFIX).removeSuffix(".png").removeSuffix(".jpg") }
            ?.distinct()
            ?.sorted()
            ?: emptyList()
    }

    fun hasDividerPhoto(context: Context): Boolean =
        dividerFile(context).exists() || dividerFileLegacyJpg(context).exists()

    @JvmStatic
    fun drawKeyPhotoIfPresent(
        context: Context,
        key: Key,
        canvas: Canvas,
        width: Int,
        height: Int
    ): Boolean {
        if (width <= 0 || height <= 0) return false
        val keyId = keyIdForKey(key) ?: return false
        val bmp = getKeyBitmap(context, keyId) ?: return false
        val cfg = StudioConfigStore.get(context)
        val density = context.resources.displayMetrics.density
        val radius = (cfg.glassCornerRadiusDp * density).coerceAtMost(minOf(width, height) / 2f)

        val inset = 1.5f * density
        dstRect.set(inset, inset, width - inset, height - inset)
        if (dstRect.width() <= 0f || dstRect.height() <= 0f) return false

        computeCenterCropRect(bmp.width, bmp.height, dstRect.width(), dstRect.height(), srcRect)

        canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(dstRect, radius, radius, Path.Direction.CW)
        canvas.clipPath(clipPath)

        drawPaint.isFilterBitmap = true
        drawPaint.alpha = (cfg.keyPhotoOpacity * 255f).toInt().coerceIn(25, 255)
        canvas.drawBitmap(bmp, srcRect, dstRect, drawPaint)
        drawPaint.alpha = 255

        // Razor-sharp keycap finish overlay (ZERO blur so artwork stays ultra-crisp!)
        when (cfg.keyPhotoFinish) {
            "sharp_matte" -> {
                // Soft satin printed-PBT sheen + subtle dark lower edge for tactile depth
                val sheen = android.graphics.LinearGradient(
                    dstRect.left, dstRect.top, dstRect.left, dstRect.bottom,
                    intArrayOf(0x20FFFFFF, 0x00FFFFFF, 0x00000000, 0x26000000),
                    floatArrayOf(0f, 0.35f, 0.68f, 1f),
                    android.graphics.Shader.TileMode.CLAMP
                )
                drawPaint.shader = sheen
                canvas.drawRect(dstRect, drawPaint)
                drawPaint.shader = null
            }
            "acrylic_glaze" -> {
                val gloss = android.graphics.LinearGradient(
                    dstRect.left, dstRect.top, dstRect.left, dstRect.top + dstRect.height() * 0.48f,
                    0x44FFFFFF, 0x00FFFFFF,
                    android.graphics.Shader.TileMode.CLAMP
                )
                drawPaint.shader = gloss
                canvas.drawRect(dstRect, drawPaint)
                drawPaint.shader = null
            }
            "tinted_glass" -> {
                val tint = cfg.glassTintColor and 0x00FFFFFF
                drawPaint.color = tint or 0x2A000000
                canvas.drawRect(dstRect, drawPaint)
                drawPaint.color = 0xFFFFFFFF.toInt()
            }
        }
        canvas.restore()
        return true
    }

    // --- Live animated GIF / WebP / static photo keyboard background ---

    private const val LIVE_BG_PREFIX = "studio_live_bg"
    private const val MAX_LIVE_BG_BYTES = 25 * 1024 * 1024 // 25 MB safety cap

    private fun detectImageExtension(bytes: ByteArray): String {
        if (bytes.size >= 6) {
            // GIF87a / GIF89a
            if (bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte()) {
                return "gif"
            }
        }
        if (bytes.size >= 12) {
            // RIFF....WEBP
            if (bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
                bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() && bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
            ) {
                return "webp"
            }
        }
        if (bytes.size >= 4 &&
            bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        ) {
            return "png"
        }
        return "jpg"
    }

    private fun clearOldLiveBgFiles(dir: File) {
        dir.listFiles()?.forEach { f ->
            if (f.name.startsWith(LIVE_BG_PREFIX)) {
                try { f.delete() } catch (_: Exception) {}
            }
        }
    }

    fun getLiveBackgroundFile(context: Context): File? {
        val dir = mediaDir(context)
        val candidates = arrayOf("gif", "webp", "png", "jpg")
        for (ext in candidates) {
            val f = File(dir, "$LIVE_BG_PREFIX.$ext")
            if (f.exists() && f.length() > 0L) return f
        }
        return null
    }

    fun hasLiveBackground(context: Context): Boolean = getLiveBackgroundFile(context) != null

    fun isLiveBackgroundAnimated(context: Context): Boolean {
        val name = getLiveBackgroundFile(context)?.name?.lowercase() ?: return false
        return name.endsWith(".gif") || name.endsWith(".webp")
    }

    fun saveLiveBackground(context: Context, uri: Uri): Pair<Boolean, String> {
        val bytes = readUriBytes(context, uri)
            ?: return false to "Could not read that file from your file manager. Try picking it from Gallery or Downloads."
        if (bytes.isEmpty()) {
            return false to "That file looks empty."
        }
        if (bytes.size > MAX_LIVE_BG_BYTES) {
            val mb = bytes.size / (1024 * 1024)
            return false to "That GIF/photo is ${mb} MB (max 25 MB). Try a slightly smaller GIF!"
        }
        val ext = detectImageExtension(bytes)
        // Quick sanity check that Android can decode it
        if (ext == "jpg" || ext == "png") {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) {
                return false to "That doesn't look like a supported image or GIF."
            }
        }
        val dir = mediaDir(context)
        return try {
            clearOldLiveBgFiles(dir)
            val dest = File(dir, "$LIVE_BG_PREFIX.$ext")
            FileOutputStream(dest).use { out ->
                out.write(bytes)
                out.flush()
            }
            bumpVersion()
            if (ext == "gif") {
                true to "Animated GIF background saved!"
            } else if (ext == "webp") {
                true to "WebP background saved!"
            } else {
                true to "Live background photo saved!"
            }
        } catch (e: Exception) {
            false to "Could not save background: ${e.message ?: "storage error"}"
        }
    }

    fun removeLiveBackground(context: Context) {
        clearOldLiveBgFiles(mediaDir(context))
        bumpVersion()
    }

    // --- Separate Left & Right split half background photos + fast matte/frosted glass blur ---

    private const val SPLIT_LEFT_FILE = "studio_split_left.png"
    private const val SPLIT_RIGHT_FILE = "studio_split_right.png"

    private fun splitHalfFile(context: Context, isLeft: Boolean): File =
        File(mediaDir(context), if (isLeft) SPLIT_LEFT_FILE else SPLIT_RIGHT_FILE)

    fun hasSplitHalfPhoto(context: Context, isLeft: Boolean): Boolean {
        val f = splitHalfFile(context, isLeft)
        return f.exists() && f.length() > 0L
    }

    fun hasAnySplitHalfPhoto(context: Context): Boolean =
        hasSplitHalfPhoto(context, true) || hasSplitHalfPhoto(context, false)

    fun saveSplitHalfPhoto(context: Context, isLeft: Boolean, uri: Uri): Pair<Boolean, String> {
        val (bmp, err) = decodeUriBitmap(context, uri, 540, 720)
        if (bmp == null) return false to (err ?: "Could not load that image.")
        val dest = splitHalfFile(context, isLeft)
        val ok = saveBitmapPng(bmp, dest)
        return if (ok) {
            bitmapCache.evictAll()
            bumpVersion()
            true to (if (isLeft) "Left split photo saved!" else "Right split photo saved!")
        } else {
            false to "Could not save split half photo."
        }
    }

    fun removeSplitHalfPhoto(context: Context, isLeft: Boolean) {
        val f = splitHalfFile(context, isLeft)
        if (f.exists()) f.delete()
        bitmapCache.evictAll()
        bumpVersion()
    }

    fun getSplitHalfBitmap(context: Context, isLeft: Boolean, blurDp: Float = 0f): Bitmap? {
        val key = if (isLeft) "__split_left__" else "__split_right__"
        var raw = bitmapCache.get(key)
        if (raw == null || raw.isRecycled) {
            val f = splitHalfFile(context, isLeft)
            if (!f.exists()) return null
            raw = try { BitmapFactory.decodeFile(f.absolutePath) } catch (_: Exception) { null }
            if (raw != null) bitmapCache.put(key, raw)
        }
        return raw
    }

    /**
     * Silky 2-pass separable box blur on a downscaled copy so frosted/matte glass looks
     * velvety on ALL Android versions with <2ms cost when cached.
     */
    fun getBlurredCached(context: Context, tag: String, src: Bitmap, blurAmount: Float): Bitmap {
        val rBucket = blurAmount.toInt().coerceIn(0, 18)
        if (rBucket <= 0) return src
        val cacheKey = "__blur_${tag}_${src.generationId}_$rBucket"
        bitmapCache.get(cacheKey)?.let { if (!it.isRecycled) return it }
        val blurred = try {
            val scale = if (maxOf(src.width, src.height) > 220) 220f / maxOf(src.width, src.height) else 1f
            val w = (src.width * scale).toInt().coerceAtLeast(8)
            val h = (src.height * scale).toInt().coerceAtLeast(8)
            val small = if (scale < 1f) Bitmap.createScaledBitmap(src, w, h, true) else src.copy(Bitmap.Config.ARGB_8888, true)
            val radius = (rBucket * 0.65f).toInt().coerceIn(1, 12)
            boxBlurInPlace(small, radius, passes = 2)
            small
        } catch (_: Throwable) {
            src
        }
        bitmapCache.put(cacheKey, blurred)
        return blurred
    }

    private fun boxBlurInPlace(bmp: Bitmap, radius: Int, passes: Int) {
        val w = bmp.width
        val h = bmp.height
        val pixels = IntArray(w * h)
        val tmp = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        val div = 2 * radius + 1
        repeat(passes) {
            for (y in 0 until h) {
                var aSum = 0; var rSum = 0; var gSum = 0; var bSum = 0
                val rowOff = y * w
                for (i in -radius..radius) {
                    val c = pixels[rowOff + i.coerceIn(0, w - 1)]
                    aSum += (c ushr 24) and 0xFF
                    rSum += (c ushr 16) and 0xFF
                    gSum += (c ushr 8) and 0xFF
                    bSum += c and 0xFF
                }
                for (x in 0 until w) {
                    tmp[rowOff + x] = ((aSum / div) shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                    val rem = pixels[rowOff + (x - radius).coerceIn(0, w - 1)]
                    val add = pixels[rowOff + (x + radius + 1).coerceIn(0, w - 1)]
                    aSum += ((add ushr 24) and 0xFF) - ((rem ushr 24) and 0xFF)
                    rSum += ((add ushr 16) and 0xFF) - ((rem ushr 16) and 0xFF)
                    gSum += ((add ushr 8) and 0xFF) - ((rem ushr 8) and 0xFF)
                    bSum += (add and 0xFF) - (rem and 0xFF)
                }
            }
            for (x in 0 until w) {
                var aSum = 0; var rSum = 0; var gSum = 0; var bSum = 0
                for (i in -radius..radius) {
                    val c = tmp[i.coerceIn(0, h - 1) * w + x]
                    aSum += (c ushr 24) and 0xFF
                    rSum += (c ushr 16) and 0xFF
                    gSum += (c ushr 8) and 0xFF
                    bSum += c and 0xFF
                }
                for (y in 0 until h) {
                    pixels[y * w + x] = ((aSum / div) shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                    val rem = tmp[(y - radius).coerceIn(0, h - 1) * w + x]
                    val add = tmp[(y + radius + 1).coerceIn(0, h - 1) * w + x]
                    aSum += ((add ushr 24) and 0xFF) - ((rem ushr 24) and 0xFF)
                    rSum += ((add ushr 16) and 0xFF) - ((rem ushr 16) and 0xFF)
                    gSum += ((add ushr 8) and 0xFF) - ((rem ushr 8) and 0xFF)
                    bSum += (add and 0xFF) - (rem and 0xFF)
                }
            }
        }
        bmp.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    // --- Custom photo masked into the Bridge Cable & Center Trackpad ---

    private const val CABLE_PHOTO_FILE = "studio_bridge_cable.png"
    private const val TRACKPAD_PHOTO_FILE = "studio_trackpad.png"

    private fun cableFile(context: Context): File = File(mediaDir(context), CABLE_PHOTO_FILE)
    private fun trackpadFile(context: Context): File = File(mediaDir(context), TRACKPAD_PHOTO_FILE)

    fun hasCablePhoto(context: Context): Boolean {
        val f = cableFile(context)
        return f.exists() && f.length() > 0L
    }

    fun saveCablePhoto(context: Context, uri: Uri): Pair<Boolean, String> {
        val (bmp, err) = decodeUriBitmap(context, uri, 640, 256)
        if (bmp == null) return false to (err ?: "Could not load that image.")
        val ok = saveBitmapPng(bmp, cableFile(context))
        return if (ok) {
            bitmapCache.evictAll()
            bumpVersion()
            true to "Bridge cable artwork applied!"
        } else false to "Could not save cable graphic."
    }

    fun removeCablePhoto(context: Context) {
        val f = cableFile(context)
        if (f.exists()) f.delete()
        bitmapCache.evictAll()
        bumpVersion()
    }

    fun getCableBitmap(context: Context): Bitmap? {
        val key = "__bridge_cable__"
        bitmapCache.get(key)?.let { if (!it.isRecycled) return it }
        val f = cableFile(context)
        if (!f.exists()) return null
        val bmp = try { BitmapFactory.decodeFile(f.absolutePath) } catch (_: Exception) { null }
        if (bmp != null) bitmapCache.put(key, bmp)
        return bmp
    }

    fun hasTrackpadPhoto(context: Context): Boolean {
        val f = trackpadFile(context)
        return f.exists() && f.length() > 0L
    }

    fun saveTrackpadPhoto(context: Context, uri: Uri): Pair<Boolean, String> {
        val (bmp, err) = decodeUriBitmap(context, uri, 360, 520)
        if (bmp == null) return false to (err ?: "Could not load that image.")
        val ok = saveBitmapPng(bmp, trackpadFile(context))
        return if (ok) {
            bitmapCache.evictAll()
            bumpVersion()
            true to "Center trackpad artwork applied!"
        } else false to "Could not save trackpad graphic."
    }

    fun removeTrackpadPhoto(context: Context) {
        val f = trackpadFile(context)
        if (f.exists()) f.delete()
        bitmapCache.evictAll()
        bumpVersion()
    }

    fun getTrackpadBitmap(context: Context): Bitmap? {
        val key = "__trackpad__"
        bitmapCache.get(key)?.let { if (!it.isRecycled) return it }
        val f = trackpadFile(context)
        if (!f.exists()) return null
        val bmp = try { BitmapFactory.decodeFile(f.absolutePath) } catch (_: Exception) { null }
        if (bmp != null) bitmapCache.put(key, bmp)
        return bmp
    }

    fun computeCenterCropRect(srcW: Int, srcH: Int, dstW: Float, dstH: Float, out: Rect) {
        if (srcW <= 0 || srcH <= 0 || dstW <= 0f || dstH <= 0f) {
            out.set(0, 0, srcW.coerceAtLeast(1), srcH.coerceAtLeast(1))
            return
        }
        val srcRatio = srcW.toFloat() / srcH.toFloat()
        val dstRatio = dstW / dstH
        if (srcRatio > dstRatio) {
            val cropW = (srcH * dstRatio).toInt().coerceIn(1, srcW)
            val left = (srcW - cropW) / 2
            out.set(left, 0, left + cropW, srcH)
        } else {
            val cropH = (srcW / dstRatio).toInt().coerceIn(1, srcH)
            val top = (srcH - cropH) / 2
            out.set(0, top, srcW, top + cropH)
        }
    }
}
