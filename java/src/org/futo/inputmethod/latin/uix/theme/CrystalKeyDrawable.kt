package org.futo.inputmethod.latin.uix.theme

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable

/**
 * Crystal water drop style key background.
 *
 * The body stays almost clear so the theme background photo shows right through the key. What sells
 * the "droplet" is light, not paint: a bright hairline along the top edge with a faint glow under
 * it, a small specular highlight in the upper left corner, a hairline rim so the key still has an
 * edge over a busy photo, and a soft shadow underneath that lifts it off the keyboard. On press the
 * shadow collapses and the body sinks slightly, so the key looks like it is being pushed down.
 *
 * Extra parameters let Studio Designer tune tint, shine, rim brightness, shadow depth, or neon
 * arrow rims live without rebuilding the APK.
 */
class CrystalKeyDrawable(
    private val cornerRadiusPx: Float,
    private val shadowPx: Float,
    private val tint: Int,
    private val pressed: Boolean,
    private val tintAlpha: Float = 0.08f,
    private val highlightStrength: Float = 1.0f,
    private val rimBrightness: Float = 1.0f,
    private val shadowScale: Float = 1.0f,
    private val rimWidthScale: Float = 1.0f,
    private val solidFillAlpha: Float = 0.0f,
    private val forcedRimColor: Int? = null
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val shadowRect = RectF()
    private val shineRect = RectF()

    override fun onBoundsChange(bounds: Rect) {
        rect.setEmpty()
        shadowRect.setEmpty()
        shineRect.setEmpty()
    }

    private fun alphaColor(color: Int, alpha: Float): Int {
        val a = ((((color ushr 24) and 0xFF) * alpha.coerceIn(0.0f, 1.0f)).toInt()).coerceIn(0, 255)
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    private fun bodyRect(b: Rect): RectF {
        val effShadow = shadowPx * shadowScale.coerceAtLeast(0.0f)
        val sideInset = (effShadow * 0.28f).coerceAtMost(b.width() * 0.08f)
        val sink = if (pressed) effShadow * 0.55f else 0.0f
        rect.set(
            b.left + sideInset,
            b.top + effShadow * 0.22f + sink,
            b.right - sideInset,
            b.bottom - effShadow * 0.78f + sink * 0.5f
        )
        return rect
    }

    private fun fillRoundRect(canvas: Canvas, r: RectF, radius: Float, color: Int) {
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawRoundRect(r, radius, radius, paint)
    }

    private fun strokeEdge(
        canvas: Canvas,
        r: RectF,
        radius: Float,
        color: Int,
        width: Float,
        top: Boolean
    ) {
        if (width <= 0.0f) return
        canvas.save()
        if (top) {
            canvas.clipRect(r.left, r.top, r.right, r.top + width * 1.5f)
        } else {
            canvas.clipRect(r.left, r.bottom - width * 1.5f, r.right, r.bottom)
        }
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        paint.color = color
        canvas.drawRoundRect(r, radius, radius, paint)
        canvas.restore()
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return

        val r = bodyRect(b)
        if (r.width() <= 0.0f || r.height() <= 0.0f) return

        val effShadow = shadowPx * shadowScale.coerceAtLeast(0.0f)
        val radius = cornerRadiusPx.coerceAtMost(minOf(r.width(), r.height()) / 2.0f)
        val edgePx = (r.height() * 0.022f).coerceIn(1.0f, 2.2f)

        // Soft shadow underneath: offset layers lift the drop cleanly off the background
        if (!pressed && effShadow > 0.2f) {
            for (i in 0 until 2) {
                val spread = effShadow * (i + 1) / 2.0f
                shadowRect.set(
                    r.left + spread * 0.1f,
                    r.top + spread * 0.25f,
                    r.right - spread * 0.1f,
                    r.bottom + spread * 0.85f
                )
                fillRoundRect(
                    canvas,
                    shadowRect,
                    radius,
                    alphaColor(0xFF000000.toInt(), (if (i == 0) 0.22f else 0.11f) * shadowScale.coerceAtMost(1.3f))
                )
            }
        }

        // Optional solid fill (used by solid_accent arrow button mode)
        if (solidFillAlpha > 0.005f) {
            fillRoundRect(
                canvas,
                r,
                radius,
                alphaColor(tint, (if (pressed) solidFillAlpha * 1.2f else solidFillAlpha).coerceAtMost(0.95f))
            )
        }

        // Almost clear white vertical sheen so the background photo shows untouched through the key
        val bodyAlpha = if (pressed) 1.55f else 1.0f
        val glassLift = (0.35f + 0.65f * highlightStrength)
        paint.shader = LinearGradient(
            r.left, r.top, r.left, r.bottom,
            alphaColor(0xFFFFFFFF.toInt(), (0.14f * bodyAlpha * glassLift).coerceAtMost(0.55f)),
            alphaColor(0xFFFFFFFF.toInt(), (0.03f * bodyAlpha * glassLift).coerceAtMost(0.28f)),
            Shader.TileMode.CLAMP
        )
        paint.style = Paint.Style.FILL
        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawRoundRect(r, radius, radius, paint)
        paint.shader = null

        // Adjustable tint wash (kept clear by default so background photo pops)
        val effTintAlpha = (if (pressed) tintAlpha * 1.85f + 0.05f else tintAlpha).coerceIn(0.0f, 0.72f)
        if (effTintAlpha > 0.004f) {
            fillRoundRect(canvas, r, radius, alphaColor(tint, effTintAlpha))
        }

        // Specular highlight in the upper left corner, like light caught in a drop of water
        if (highlightStrength > 0.02f) {
            val shineLeft = r.left + r.width() * 0.09f
            val shineTop = r.top + r.height() * 0.09f
            val shineW = r.width() * 0.44f
            val shineH = r.height() * 0.36f
            shineRect.set(shineLeft, shineTop, shineLeft + shineW, shineTop + shineH)
            paint.shader = RadialGradient(
                shineRect.centerX(), shineRect.centerY(), shineH * 0.85f,
                intArrayOf(
                    alphaColor(0xFFFFFFFF.toInt(), (if (pressed) 0.22f else 0.38f) * highlightStrength),
                    alphaColor(0xFFFFFFFF.toInt(), 0.0f)
                ),
                floatArrayOf(0.0f, 1.0f),
                Shader.TileMode.CLAMP
            )
            paint.style = Paint.Style.FILL
            canvas.drawOval(shineRect, paint)
            paint.shader = null

            // Refraction edges: bright top hairline with soft glow, darker bottom rim
            strokeEdge(
                canvas, r, radius,
                alphaColor(0xFFFFFFFF.toInt(), 0.14f * highlightStrength),
                edgePx * 3.0f, top = true
            )
            strokeEdge(
                canvas, r, radius,
                alphaColor(0xFFFFFFFF.toInt(), (if (pressed) 0.45f else 0.68f) * highlightStrength),
                edgePx * 1.25f, top = true
            )
        }

        strokeEdge(
            canvas, r, radius,
            alphaColor(0xFF000000.toInt(), (if (pressed) 0.18f else 0.28f) * (0.5f + 0.5f * shadowScale).coerceAtMost(1.2f)),
            edgePx, top = false
        )

        // Hairline rim (or vivid glowing double-neon border for arrow neon_rim mode)
        if (rimBrightness > 0.01f) {
            val rimColor = forcedRimColor ?: tint
            paint.shader = null
            paint.style = Paint.Style.STROKE
            if (rimWidthScale >= 2.2f) {
                // Soft outer neon halo
                paint.strokeWidth = edgePx * rimWidthScale * 1.9f
                paint.color = alphaColor(rimColor, (if (pressed) 0.42f else 0.28f) * rimBrightness)
                canvas.drawRoundRect(r, radius, radius, paint)
                // Vivid colored neon tube
                paint.strokeWidth = edgePx * rimWidthScale * 0.92f
                paint.color = alphaColor(rimColor, (if (pressed) 1.0f else 0.92f) * rimBrightness)
                canvas.drawRoundRect(r, radius, radius, paint)
                // Crisp bright inner core highlight
                paint.strokeWidth = edgePx * 0.85f
                paint.color = alphaColor(0xFFFFFFFF.toInt(), (if (pressed) 0.85f else 0.62f) * rimBrightness)
                canvas.drawRoundRect(r, radius, radius, paint)
            } else {
                paint.strokeWidth = edgePx * 0.85f * rimWidthScale
                paint.color = alphaColor(0xFFFFFFFF.toInt(), (if (pressed) 0.34f else 0.22f) * rimBrightness)
                canvas.drawRoundRect(r, radius, radius, paint)
                paint.color = alphaColor(rimColor, (if (pressed) 0.52f else 0.34f) * rimBrightness)
                canvas.drawRoundRect(r, radius, radius, paint)
            }
        }
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
