package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import org.futo.inputmethod.latin.uix.theme.KeyBackground

/**
 * Replaces the dull flat default key-press popup with sleek glass bubble, neon chip,
 * floating glowing letter, or completely hidden options.
 */
object StudioKeyPopupHelper {
    val styles: List<Pair<String, String>> = listOf(
        "glass_bubble" to "Glass Bubble",
        "neon_chip" to "Neon Chip",
        "minimal_float" to "Float Letter",
        "classic" to "Classic",
        "hidden" to "Hidden"
    )

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    @JvmStatic
    fun shouldHidePopup(context: Context): Boolean {
        return StudioConfigStore.get(context).popupStyle == "hidden"
    }

    @JvmStatic
    fun resolvePopupBackground(context: Context, fallback: KeyBackground): KeyBackground {
        val cfg = StudioConfigStore.get(context)
        val style = cfg.popupStyle
        if (style == "classic" || style == "hidden") return fallback

        val density = context.resources.displayMetrics.density
        val accent = if (cfg.tapEffectUseAccent) cfg.splitDividerColor else cfg.tapEffectColor
        val pad = (6f * density).toInt()

        val drawable = object : Drawable() {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val r = RectF()
            private val glowR = RectF()

            override fun draw(canvas: Canvas) {
                val b = bounds
                if (b.isEmpty) return
                val inset = 3f * density
                r.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset)
                val rad = minOf(r.width(), r.height()) * (if (style == "neon_chip") 0.28f else 0.42f)

                when (style) {
                    "glass_bubble" -> {
                        // Soft accent drop glow
                        glowR.set(r.left - 1.5f * density, r.top + 1.5f * density, r.right + 1.5f * density, r.bottom + 3f * density)
                        paint.shader = null
                        paint.style = Paint.Style.FILL
                        paint.color = withAlpha(accent, 0.28f)
                        canvas.drawRoundRect(glowR, rad + 2f, rad + 2f, paint)
                        // Frosted crystal body
                        paint.shader = LinearGradient(
                            r.left, r.top, r.left, r.bottom,
                            0xCC16243B.toInt(),
                            0xBB0B1324.toInt(),
                            Shader.TileMode.CLAMP
                        )
                        canvas.drawRoundRect(r, rad, rad, paint)
                        // Top specular glass highlight
                        paint.shader = LinearGradient(
                            r.left, r.top, r.left, r.top + r.height() * 0.45f,
                            0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP
                        )
                        canvas.drawRoundRect(r, rad, rad, paint)
                        paint.shader = null
                        // Crisp bright accent rim
                        paint.style = Paint.Style.STROKE
                        paint.strokeWidth = 1.6f * density
                        paint.color = withAlpha(accent, 0.90f)
                        canvas.drawRoundRect(r, rad, rad, paint)
                        paint.strokeWidth = 0.8f * density
                        paint.color = 0x99FFFFFF.toInt()
                        canvas.drawRoundRect(r, rad, rad, paint)
                    }

                    "neon_chip" -> {
                        paint.shader = null
                        paint.style = Paint.Style.FILL
                        paint.color = 0xEA080F1E.toInt()
                        canvas.drawRoundRect(r, rad, rad, paint)
                        paint.style = Paint.Style.STROKE
                        paint.strokeWidth = 4.2f * density
                        paint.color = withAlpha(accent, 0.35f)
                        canvas.drawRoundRect(r, rad, rad, paint)
                        paint.strokeWidth = 1.8f * density
                        paint.color = withAlpha(accent, 1.0f)
                        canvas.drawRoundRect(r, rad, rad, paint)
                    }

                    "minimal_float" -> {
                        // Ultra-clean floating letter with subtle halo orb behind it
                        paint.shader = null
                        paint.style = Paint.Style.FILL
                        paint.color = withAlpha(accent, 0.24f)
                        canvas.drawCircle(r.centerX(), r.centerY(), minOf(r.width(), r.height()) * 0.40f, paint)
                    }
                }
            }

            override fun setAlpha(alpha: Int) { paint.alpha = alpha }
            override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
            override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
        }

        val fgColor = when (style) {
            "neon_chip" -> {
                val rr = (((accent ushr 16) and 0xFF) * 0.35f + 255f * 0.65f).toInt().coerceIn(0, 255)
                val gg = (((accent ushr 8) and 0xFF) * 0.35f + 255f * 0.65f).toInt().coerceIn(0, 255)
                val bb = ((accent and 0xFF) * 0.35f + 255f * 0.65f).toInt().coerceIn(0, 255)
                (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
            }
            "minimal_float" -> 0xFFFFFFFF.toInt()
            else -> 0xFFFFFFFF.toInt()
        }

        return KeyBackground(
            foregroundColor = fgColor,
            outlineColor = null,
            padding = Rect(pad, pad, pad, pad),
            background = drawable
        )
    }
}
