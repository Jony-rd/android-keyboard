package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.futo.inputmethod.keyboard.Key
import org.futo.inputmethod.latin.common.Constants
import java.io.File
import java.io.FileOutputStream

/**
 * Stores user-picked custom photos for individual keys and for the split keyboard divider.
 * Images are automatically downscaled on import so they take tiny storage and render smoothly
 * on every frame without lagging the keyboard.
 */
object StudioMediaStore {
    private const val DIR_NAME = "studio_media"
    private const val DIVIDER_FILE = "divider.jpg"
    private const val KEY_PREFIX = "key_"
    private const val MAX_KEY_IMAGE_PX = 256
    private const val MAX_DIVIDER_WIDTH_PX = 360
    private const val MAX_DIVIDER_HEIGHT_PX = 1200

    private val bitmapCache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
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
        File(mediaDir(context), "${KEY_PREFIX}${sanitizeKeyId(keyId)}.jpg")

    private fun dividerFile(context: Context): File =
        File(mediaDir(context), DIVIDER_FILE)

    private fun bumpVersion() {
        _version.value = _version.value + 1
    }

    private fun decodeSampledBitmap(context: Context, uri: Uri, maxW: Int, maxH: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: return null

        val origW = bounds.outWidth
        val origH = bounds.outHeight
        if (origW <= 0 || origH <= 0) return null

        var sample = 1
        while ((origW / sample) > maxW * 2 || (origH / sample) > maxH * 2) {
            sample *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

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

    private fun saveBitmapJpeg(bitmap: Bitmap, dest: File): Boolean {
        return try {
            FileOutputStream(dest).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun saveKeyPhoto(context: Context, keyId: String, uri: Uri): Boolean {
        val cleanId = sanitizeKeyId(keyId)
        val bmp = decodeSampledBitmap(context, uri, MAX_KEY_IMAGE_PX, MAX_KEY_IMAGE_PX) ?: return false
        val ok = saveBitmapJpeg(bmp, keyFile(context, cleanId))
        if (ok) {
            val cacheKey = "${KEY_PREFIX}$cleanId"
            synchronized(missingKeys) { missingKeys.remove(cacheKey) }
            bitmapCache.put(cacheKey, bmp)
            bumpVersion()
        } else {
            bmp.recycle()
        }
        return ok
    }

    fun removeKeyPhoto(context: Context, keyId: String) {
        val cleanId = sanitizeKeyId(keyId)
        val file = keyFile(context, cleanId)
        if (file.exists()) file.delete()
        val cacheKey = "${KEY_PREFIX}$cleanId"
        bitmapCache.remove(cacheKey)
        synchronized(missingKeys) { missingKeys.add(cacheKey) }
        bumpVersion()
    }

    fun saveDividerPhoto(context: Context, uri: Uri): Boolean {
        val bmp = decodeSampledBitmap(context, uri, MAX_DIVIDER_WIDTH_PX, MAX_DIVIDER_HEIGHT_PX) ?: return false
        val ok = saveBitmapJpeg(bmp, dividerFile(context))
        if (ok) {
            synchronized(missingKeys) { missingKeys.remove(DIVIDER_FILE) }
            bitmapCache.put(DIVIDER_FILE, bmp)
            bumpVersion()
        } else {
            bmp.recycle()
        }
        return ok
    }

    fun removeDividerPhoto(context: Context) {
        val file = dividerFile(context)
        if (file.exists()) file.delete()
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
        val file = keyFile(context, cleanId)
        if (!file.exists()) {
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
        val file = dividerFile(context)
        if (!file.exists()) {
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
            ?.filter { it.isFile && it.name.startsWith(KEY_PREFIX) && it.name.endsWith(".jpg") }
            ?.map { it.name.removePrefix(KEY_PREFIX).removeSuffix(".jpg") }
            ?.sorted()
            ?: emptyList()
    }

    fun hasDividerPhoto(context: Context): Boolean = dividerFile(context).exists()

    /**
     * Draws a key's custom photo (if any) center-cropped inside a rounded rectangle matching
     * the key's visual bounds. Returns true if a photo was drawn.
     */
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

        drawPaint.alpha = (cfg.keyPhotoOpacity * 255f).toInt().coerceIn(20, 255)
        canvas.drawBitmap(bmp, srcRect, dstRect, drawPaint)
        drawPaint.alpha = 255
        canvas.restore()
        return true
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
