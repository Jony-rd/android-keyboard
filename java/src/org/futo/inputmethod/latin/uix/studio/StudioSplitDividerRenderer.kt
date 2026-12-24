package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import org.futo.inputmethod.keyboard.Keyboard
import org.futo.inputmethod.latin.common.Constants

/**
 * Draws a decorative divider right inside the empty center gap of a split keyboard:
 * - "cyberdeck": angled chassis spine, dual glowing rails, PCB traces, node dots & bevel caps
 * - "fractured": jagged cracked-glass seam like a physically split board
 * - "neon_rail": parallel glowing energy rails + subtle scanlines + center diamond reticle
 * - "minimal": crisp hairline seam with small end dots
 * - "photo": user's custom colorful vertical graphic clipped to the center strip (+ optional neon frame)
 */
object StudioSplitDividerRenderer {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()
    private val srcRect = Rect()

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    /**
     * Finds the horizontal bounds of the split gap in keyboard coordinates.
     * Ignores full-width non-splittable rows (like the bottom arrow row).
     */
    private fun findSplitGapBounds(keyboard: Keyboard): RectF? {
        val midX = keyboard.mOccupiedWidth * 0.5f
        if (midX <= 0f) return null

        var leftEdge = 0f
        var rightEdge = keyboard.mOccupiedWidth.toFloat()
        var topY = Float.MAX_VALUE
        var bottomY = 0f
        var foundLeft = false
        var foundRight = false

        val keys = keyboard.sortedKeys
        for (i in keys.indices) {
            val k = keys[i]
            // Skip keys that cross the center (non-split rows like arrow row)
            val keyLeft = k.x.toFloat()
            val keyRight = (k.x + k.width).toFloat()
            if (keyLeft < midX && keyRight > midX) continue
            // Also ignore tiny space keys or arrow icons spanning wide
            if (k.width > keyboard.mOccupiedWidth * 0.38f && k.code != Constants.CODE_SPACE) continue

            if (keyRight <= midX) {
                if (!foundLeft || keyRight > leftEdge) leftEdge = keyRight
                foundLeft = true
                if (k.y < topY) topY = k.y.toFloat()
                if (k.y + k.height > bottomY) bottomY = (k.y + k.height).toFloat()
            } else if (keyLeft >= midX) {
                if (!foundRight || keyLeft < rightEdge) rightEdge = keyLeft
                foundRight = true
                if (k.y < topY) topY = k.y.toFloat()
                if (k.y + k.height > bottomY) bottomY = (k.y + k.height).toFloat()
            }
        }

        if (!foundLeft || !foundRight) return null
        val gapWidth = rightEdge - leftEdge
        if (gapWidth < 18f || bottomY <= topY) return null

        rect.set(leftEdge, topY, rightEdge, bottomY)
        return rect
    }

    @JvmStatic
    fun draw(canvas: Canvas, keyboard: Keyboard?, paddingLeft: Int, paddingTop: Int, context: Context) {
        if (keyboard == null || !keyboard.mId.mIsSplitLayout) return
        val cfg = StudioConfigStore.get(context)
        if (cfg.splitDividerStyle == "none") return

        val gap = findSplitGapBounds(keyboard) ?: return
        val density = context.resources.displayMetrics.density

        val drawW = (gap.width() * cfg.splitDividerWidthFraction).coerceAtLeast(6f * density)
        val cx = gap.centerX() + paddingLeft
        val left = cx - drawW * 0.5f
        val right = cx + drawW * 0.5f
        val top = gap.top + paddingTop + 3f * density
        val bottom = gap.bottom + paddingTop - 3f * density
        if (bottom <= top + 12f * density) return

        drawStyledDivider(canvas, context, cfg, left, top, right, bottom, density)
    }

    /**
     * Also used by the live Studio Designer preview card so the preview matches the real keyboard.
     */
    fun drawStyledDivider(
        canvas: Canvas,
        context: Context,
        cfg: StudioDesignConfig,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        density: Float
    ) {
        val primary = cfg.splitDividerColor
        val secondary = cfg.splitDividerSecondaryColor
        val glow = cfg.splitDividerGlow
        val cx = (left + right) * 0.5f
        val cy = (top + bottom) * 0.5f
        val w = right - left
        val h = bottom - top

        when (cfg.splitDividerStyle) {
            "cyberdeck" -> drawCyberdeck(canvas, left, top, right, bottom, cx, cy, w, h, primary, secondary, glow, density)
            "fractured" -> drawFractured(canvas, left, top, right, bottom, cx, w, h, primary, secondary, glow, density)
            "neon_rail" -> drawNeonRail(canvas, left, top, right, bottom, cx, cy, w, h, primary, secondary, glow, density)
            "minimal" -> drawMinimal(canvas, top, bottom, cx, primary, glow, density)
            "photo" -> drawPhoto(canvas, context, cfg, left, top, right, bottom, primary, secondary, glow, density)
        }
    }

    private fun drawCyberdeck(
        canvas: Canvas,
        left: Float, top: Float, right: Float, bottom: Float,
        cx: Float, cy: Float, w: Float, h: Float,
        primary: Int, secondary: Int, glow: Float, density: Float
    ) {
        val chamfer = (w * 0.24f).coerceIn(4f * density, 14f * density)

        // Beveled cyberdeck chassis polygon
        path.reset()
        path.moveTo(left + chamfer, top)
        path.lineTo(right - chamfer, top)
        path.lineTo(right, top + chamfer)
        path.lineTo(right, bottom - chamfer)
        path.lineTo(right - chamfer, bottom)
        path.lineTo(left + chamfer, bottom)
        path.lineTo(left, bottom - chamfer)
        path.lineTo(left, top + chamfer)
        path.close()

        // Dark translucent body so the seam feels like exposed hardware
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = withAlpha(0xFF060A14.toInt(), 0.55f + 0.15f * glow)
        canvas.drawPath(path, paint)

        // Subtle inner vertical gradient wash
        paint.shader = LinearGradient(
            left, top, right, bottom,
            withAlpha(primary, 0.14f * glow),
            withAlpha(secondary, 0.14f * glow),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(path, paint)
        paint.shader = null

        // Outer neon bloom around chassis
        if (glow > 0.05f) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3.6f * density
            paint.shader = LinearGradient(
                left, top, left, bottom,
                withAlpha(primary, 0.22f * glow),
                withAlpha(secondary, 0.22f * glow),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, paint)
            paint.shader = null
        }

        // Crisp bevel frame outline
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.1f * density
        paint.shader = LinearGradient(
            left, top, left, bottom,
            withAlpha(primary, 0.85f),
            withAlpha(secondary, 0.85f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(path, paint)
        paint.shader = null

        // Center glowing spine line
        paint.strokeWidth = 1.6f * density
        paint.shader = LinearGradient(
            cx, top, cx, bottom,
            intArrayOf(
                withAlpha(primary, 0.0f),
                withAlpha(primary, 0.90f),
                withAlpha(0xFFFFFFFF.toInt(), 0.95f),
                withAlpha(secondary, 0.90f),
                withAlpha(secondary, 0.0f)
            ),
            floatArrayOf(0f, 0.18f, 0.5f, 0.82f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawLine(cx, top + chamfer, cx, bottom - chamfer, paint)
        paint.shader = null

        // Precision micro tick marks down both edges
        val tickStep = 10f * density
        val tickLen = (w * 0.14f).coerceIn(2f * density, 6f * density)
        paint.strokeWidth = 0.8f * density
        var y = top + chamfer + tickStep
        var idx = 0
        while (y < bottom - chamfer - tickStep * 0.5f) {
            val col = if (idx % 3 == 0) withAlpha(primary, 0.72f) else withAlpha(0xFFFFFFFF.toInt(), 0.25f)
            paint.color = col
            val len = if (idx % 3 == 0) tickLen * 1.4f else tickLen * 0.8f
            canvas.drawLine(left + 2f * density, y, left + 2f * density + len, y, paint)
            canvas.drawLine(right - 2f * density - len, y, right - 2f * density, y, paint)
            y += tickStep
            idx++
        }

        // Angled PCB circuit traces + node dots
        paint.strokeWidth = 1.0f * density
        val traceOffset = (w * 0.22f).coerceAtLeast(3f * density)
        val dotR = 1.8f * density

        val t1y = top + h * 0.24f
        val t2y = top + h * 0.76f
        paint.color = withAlpha(primary, 0.8f)
        canvas.drawLine(cx, t1y, cx - traceOffset, t1y - traceOffset, paint)
        canvas.drawLine(cx - traceOffset, t1y - traceOffset, cx - traceOffset, top + chamfer * 1.5f, paint)
        paint.style = Paint.Style.FILL
        canvas.drawCircle(cx - traceOffset, top + chamfer * 1.5f, dotR, paint)

        paint.style = Paint.Style.STROKE
        paint.color = withAlpha(secondary, 0.85f)
        canvas.drawLine(cx, t2y, cx + traceOffset, t2y + traceOffset, paint)
        canvas.drawLine(cx + traceOffset, t2y + traceOffset, cx + traceOffset, bottom - chamfer * 1.5f, paint)
        paint.style = Paint.Style.FILL
        canvas.drawCircle(cx + traceOffset, bottom - chamfer * 1.5f, dotR, paint)

        // Center diamond core emblem
        val d = (w * 0.22f).coerceIn(4f * density, 10f * density)
        path.reset()
        path.moveTo(cx, cy - d)
        path.lineTo(cx + d, cy)
        path.lineTo(cx, cy + d)
        path.lineTo(cx - d, cy)
        path.close()
        paint.style = Paint.Style.FILL
        paint.color = withAlpha(0xFF0A0F1E.toInt(), 0.92f)
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.3f * density
        paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.90f)
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.FILL
        paint.color = withAlpha(primary, 0.95f)
        canvas.drawCircle(cx, cy, d * 0.34f, paint)
    }

    private fun drawFractured(
        canvas: Canvas,
        left: Float, top: Float, right: Float, bottom: Float,
        cx: Float, w: Float, h: Float,
        primary: Int, secondary: Int, glow: Float, density: Float
    ) {
        val amp = (w * 0.36f).coerceIn(4f * density, 16f * density)
        val pts = floatArrayOf(
            0.00f,  0.00f,
            0.12f, -0.55f,
            0.23f,  0.42f,
            0.35f, -0.20f,
            0.46f,  0.70f,
            0.55f, -0.62f,
            0.67f,  0.35f,
            0.78f, -0.45f,
            0.90f,  0.28f,
            1.00f,  0.00f
        )

        path.reset()
        path.moveTo(cx + pts[1] * amp, top + pts[0] * h)
        var i = 2
        while (i < pts.size) {
            path.lineTo(cx + pts[i + 1] * amp, top + pts[i] * h)
            i += 2
        }

        // Soft glowing crack aura
        paint.style = Paint.Style.STROKE
        paint.strokeJoin = Paint.Join.BEVEL
        paint.strokeCap = Paint.Cap.ROUND
        if (glow > 0.05f) {
            paint.strokeWidth = 5.5f * density
            paint.shader = LinearGradient(
                cx, top, cx, bottom,
                withAlpha(primary, 0.25f * glow),
                withAlpha(secondary, 0.25f * glow),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, paint)
        }

        // Secondary tinted crack edge
        paint.strokeWidth = 2.4f * density
        paint.shader = LinearGradient(
            cx, top, cx, bottom,
            withAlpha(primary, 0.85f),
            withAlpha(secondary, 0.85f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(path, paint)

        // Bright white lightning core
        paint.shader = null
        paint.strokeWidth = 1.0f * density
        paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.90f)
        canvas.drawPath(path, paint)

        // Small branching side fractures
        paint.strokeWidth = 0.85f * density
        paint.color = withAlpha(primary, 0.65f)
        val b1x = cx + pts[5] * amp
        val b1y = top + pts[4] * h
        canvas.drawLine(b1x, b1y, left + w * 0.10f, b1y - 8f * density, paint)

        paint.color = withAlpha(secondary, 0.65f)
        val b2x = cx + pts[11] * amp
        val b2y = top + pts[10] * h
        canvas.drawLine(b2x, b2y, right - w * 0.10f, b2y + 9f * density, paint)

        paint.color = withAlpha(primary, 0.55f)
        val b3x = cx + pts[15] * amp
        val b3y = top + pts[14] * h
        canvas.drawLine(b3x, b3y, left + w * 0.15f, b3y + 7f * density, paint)
    }

    private fun drawNeonRail(
        canvas: Canvas,
        left: Float, top: Float, right: Float, bottom: Float,
        cx: Float, cy: Float, w: Float, h: Float,
        primary: Int, secondary: Int, glow: Float, density: Float
    ) {
        val railOffset = (w * 0.28f).coerceAtLeast(3f * density)

        // Subtle horizontal scanlines between the two rails
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 0.7f * density
        paint.color = withAlpha(primary, 0.16f + 0.12f * glow)
        var y = top + 6f * density
        while (y < bottom - 6f * density) {
            canvas.drawLine(cx - railOffset + 2f * density, y, cx + railOffset - 2f * density, y, paint)
            y += 5f * density
        }

        // Glow halos
        if (glow > 0.05f) {
            paint.strokeWidth = 4.6f * density
            paint.color = withAlpha(primary, 0.22f * glow)
            canvas.drawLine(cx - railOffset, top, cx - railOffset, bottom, paint)
            paint.color = withAlpha(secondary, 0.22f * glow)
            canvas.drawLine(cx + railOffset, top, cx + railOffset, bottom, paint)
        }

        // Crisp rails
        paint.strokeWidth = 1.6f * density
        paint.color = withAlpha(primary, 0.92f)
        canvas.drawLine(cx - railOffset, top, cx - railOffset, bottom, paint)
        paint.color = withAlpha(secondary, 0.92f)
        canvas.drawLine(cx + railOffset, top, cx + railOffset, bottom, paint)

        // Center diamond reticle
        val r = (w * 0.18f).coerceIn(3f * density, 7f * density)
        path.reset()
        path.moveTo(cx, cy - r)
        path.lineTo(cx + r, cy)
        path.lineTo(cx, cy + r)
        path.lineTo(cx - r, cy)
        path.close()
        paint.style = Paint.Style.FILL
        paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.85f)
        canvas.drawPath(path, paint)
    }

    private fun drawMinimal(
        canvas: Canvas,
        top: Float, bottom: Float, cx: Float,
        primary: Int, glow: Float, density: Float
    ) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.2f * density
        paint.shader = LinearGradient(
            cx, top, cx, bottom,
            intArrayOf(
                withAlpha(primary, 0f),
                withAlpha(primary, 0.45f + 0.35f * glow),
                withAlpha(primary, 0f)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawLine(cx, top, cx, bottom, paint)
        paint.shader = null

        paint.style = Paint.Style.FILL
        paint.color = withAlpha(primary, 0.70f)
        canvas.drawCircle(cx, top + 6f * density, 1.8f * density, paint)
        canvas.drawCircle(cx, bottom - 6f * density, 1.8f * density, paint)
    }

    private fun drawPhoto(
        canvas: Canvas,
        context: Context,
        cfg: StudioDesignConfig,
        left: Float, top: Float, right: Float, bottom: Float,
        primary: Int, secondary: Int, glow: Float, density: Float
    ) {
        val bmp = StudioMediaStore.getDividerBitmap(context)
        if (bmp == null) {
            // Friendly fallback so user immediately sees where the photo will sit
            drawCyberdeck(canvas, left, top, right, bottom, (left + right) * 0.5f, (top + bottom) * 0.5f, right - left, bottom - top, primary, secondary, glow, density)
            return
        }

        val radius = 8f * density
        rect.set(left, top, right, bottom)
        StudioMediaStore.computeCenterCropRect(bmp.width, bmp.height, rect.width(), rect.height(), srcRect)

        canvas.save()
        path.reset()
        path.addRoundRect(rect, radius, radius, Path.Direction.CW)
        canvas.clipPath(path)

        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.alpha = (cfg.splitDividerPhotoOpacity * 255f).toInt().coerceIn(25, 255)
        canvas.drawBitmap(bmp, srcRect, rect, paint)
        paint.alpha = 255
        canvas.restore()

        if (cfg.splitDividerPhotoFrame) {
            if (glow > 0.05f) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3.2f * density
                paint.shader = LinearGradient(
                    left, top, left, bottom,
                    withAlpha(primary, 0.25f * glow),
                    withAlpha(secondary, 0.25f * glow),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, paint)
            }
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.2f * density
            paint.shader = LinearGradient(
                left, top, left, bottom,
                withAlpha(primary, 0.90f),
                withAlpha(secondary, 0.90f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(rect, radius, radius, paint)
            paint.shader = null
        }
    }
}
