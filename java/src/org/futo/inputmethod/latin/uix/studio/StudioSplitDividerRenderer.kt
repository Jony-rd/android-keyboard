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
 *
 * Detects the split gap directly from the letter rows so it works reliably even when the gap is
 * narrow or when the bottom spacebar / arrow rows span full width.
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

    private fun findSplitGapBounds(keyboard: Keyboard, density: Float): RectF? {
        val midX = keyboard.mOccupiedWidth * 0.5f
        if (midX <= 0f) return null

        val keys = keyboard.sortedKeys
        // Collect per-row horizontal spans so we only inspect rows that genuinely have a center gap
        data class RowGap(val leftEdge: Float, val rightEdge: Float, val top: Float, val bottom: Float)
        val rowsMap = HashMap<Int, MutableList<org.futo.inputmethod.keyboard.Key>>()
        val spaceRowBuckets = HashSet<Int>()
        for (i in keys.indices) {
            val k = keys[i]
            if (k.code == Constants.CODE_SPACE) {
                spaceRowBuckets.add((k.y / 8) * 8)
            }
        }
        for (i in keys.indices) {
            val k = keys[i]
            val rowBucket = (k.y / 8) * 8
            // Skip the entire spacebar row & bottom arrow row so the divider stops cleanly above the spacebar photo!
            if (rowBucket in spaceRowBuckets) continue
            if (k.width > keyboard.mOccupiedWidth * 0.22f) continue
            rowsMap.getOrPut(rowBucket) { mutableListOf() }.add(k)
        }

        val gaps = mutableListOf<RowGap>()
        val tolerance = 4f * density
        for ((_, rowKeys) in rowsMap) {
            if (rowKeys.size < 4) continue
            var crossesCenter = false
            var leftEdge = 0f
            var rightEdge = keyboard.mOccupiedWidth.toFloat()
            var hasLeft = false
            var hasRight = false
            var top = Float.MAX_VALUE
            var bottom = 0f
            for (k in rowKeys) {
                val kl = k.x.toFloat()
                val kr = (k.x + k.width).toFloat()
                if (kl < midX - tolerance && kr > midX + tolerance) {
                    crossesCenter = true
                    break
                }
                if (kr <= midX + tolerance) {
                    if (!hasLeft || kr > leftEdge) leftEdge = kr
                    hasLeft = true
                } else if (kl >= midX - tolerance) {
                    if (!hasRight || kl < rightEdge) rightEdge = kl
                    hasRight = true
                }
                if (k.y < top) top = k.y.toFloat()
                if (k.y + k.height > bottom) bottom = (k.y + k.height).toFloat()
            }
            if (!crossesCenter && hasLeft && hasRight) {
                val w = rightEdge - leftEdge
                // Must be a real split gap (at least ~6dp)
                if (w >= 6f * density) {
                    gaps.add(RowGap(leftEdge, rightEdge, top, bottom))
                }
            }
        }

        // Fallback for very tight split keyboards whose mIsSplitLayout flag is true
        if (gaps.isEmpty()) {
            if (!keyboard.mId.mIsSplitLayout) return null
            var top = Float.MAX_VALUE
            var bottom = 0f
            for (k in keys) {
                if (k.code == Constants.CODE_SPACE || k.width > keyboard.mOccupiedWidth * 0.22f) continue
                if (k.y < top) top = k.y.toFloat()
                if (k.y + k.height > bottom) bottom = (k.y + k.height).toFloat()
            }
            if (bottom <= top) return null
            val fallbackHalf = 8f * density
            rect.set(midX - fallbackHalf, top, midX + fallbackHalf, bottom)
            return rect
        }

        // Need at least 2 split rows if not explicitly flagged split
        if (!keyboard.mId.mIsSplitLayout && gaps.size < 2) return null

        val minLeft = gaps.maxOf { it.leftEdge }
        val minRight = gaps.minOf { it.rightEdge }
        val topY = gaps.minOf { it.top }
        val bottomY = gaps.maxOf { it.bottom }
        val center = if (minRight > minLeft) (minLeft + minRight) * 0.5f else midX
        val gapW = (minRight - minLeft).coerceAtLeast(10f * density)

        rect.set(center - gapW * 0.5f, topY, center + gapW * 0.5f, bottomY)
        return rect
    }

    @JvmStatic
    fun draw(canvas: Canvas, keyboard: Keyboard?, paddingLeft: Int, paddingTop: Int, context: Context) {
        if (keyboard == null) return
        val cfg = StudioConfigStore.get(context)
        if (cfg.splitDividerStyle == "none") return

        val density = context.resources.displayMetrics.density
        val gap = findSplitGapBounds(keyboard, density) ?: return

        val drawW = (gap.width() * cfg.splitDividerWidthFraction).coerceAtLeast(10f * density)
        val cx = gap.centerX() + paddingLeft
        val left = cx - drawW * 0.5f
        val right = cx + drawW * 0.5f
        val top = gap.top + paddingTop + 2f * density
        val bottom = gap.bottom + paddingTop - 2f * density
        if (bottom <= top + 12f * density) return

        drawStyledDivider(canvas, context, cfg, left, top, right, bottom, density)
    }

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
        val chamfer = (w * 0.24f).coerceIn(3f * density, 14f * density)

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

        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = withAlpha(0xFF060A14.toInt(), 0.62f + 0.16f * glow)
        canvas.drawPath(path, paint)

        paint.shader = LinearGradient(
            left, top, right, bottom,
            withAlpha(primary, 0.20f * glow),
            withAlpha(secondary, 0.20f * glow),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(path, paint)
        paint.shader = null

        if (glow > 0.05f) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 4.0f * density
            paint.shader = LinearGradient(
                left, top, left, bottom,
                withAlpha(primary, 0.28f * glow),
                withAlpha(secondary, 0.28f * glow),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, paint)
            paint.shader = null
        }

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.25f * density
        paint.shader = LinearGradient(
            left, top, left, bottom,
            withAlpha(primary, 0.92f),
            withAlpha(secondary, 0.92f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(path, paint)
        paint.shader = null

        paint.strokeWidth = 1.7f * density
        paint.shader = LinearGradient(
            cx, top, cx, bottom,
            intArrayOf(
                withAlpha(primary, 0.1f),
                withAlpha(primary, 0.95f),
                withAlpha(0xFFFFFFFF.toInt(), 1.0f),
                withAlpha(secondary, 0.95f),
                withAlpha(secondary, 0.1f)
            ),
            floatArrayOf(0f, 0.18f, 0.5f, 0.82f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawLine(cx, top + chamfer, cx, bottom - chamfer, paint)
        paint.shader = null

        val tickStep = 9f * density
        val tickLen = (w * 0.16f).coerceIn(2f * density, 6f * density)
        paint.strokeWidth = 0.9f * density
        var y = top + chamfer + tickStep
        var idx = 0
        while (y < bottom - chamfer - tickStep * 0.5f) {
            paint.color = if (idx % 3 == 0) withAlpha(primary, 0.80f) else withAlpha(0xFFFFFFFF.toInt(), 0.28f)
            val len = if (idx % 3 == 0) tickLen * 1.4f else tickLen * 0.8f
            canvas.drawLine(left + 1.5f * density, y, left + 1.5f * density + len, y, paint)
            canvas.drawLine(right - 1.5f * density - len, y, right - 1.5f * density, y, paint)
            y += tickStep
            idx++
        }

        val d = (w * 0.25f).coerceIn(4f * density, 10f * density)
        path.reset()
        path.moveTo(cx, cy - d)
        path.lineTo(cx + d, cy)
        path.lineTo(cx, cy + d)
        path.lineTo(cx - d, cy)
        path.close()
        paint.style = Paint.Style.FILL
        paint.color = withAlpha(0xFF0A0F1E.toInt(), 0.95f)
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.4f * density
        paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.95f)
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.FILL
        paint.color = withAlpha(primary, 1.0f)
        canvas.drawCircle(cx, cy, d * 0.36f, paint)
    }

    private fun drawFractured(
        canvas: Canvas,
        left: Float, top: Float, right: Float, bottom: Float,
        cx: Float, w: Float, h: Float,
        primary: Int, secondary: Int, glow: Float, density: Float
    ) {
        val amp = (w * 0.42f).coerceIn(5f * density, 16f * density)
        val pts = floatArrayOf(
            0.00f,  0.00f,
            0.10f, -0.58f,
            0.21f,  0.48f,
            0.33f, -0.26f,
            0.45f,  0.76f,
            0.55f, -0.68f,
            0.67f,  0.42f,
            0.78f, -0.50f,
            0.90f,  0.34f,
            1.00f,  0.00f
        )

        path.reset()
        path.moveTo(cx + pts[1] * amp, top + pts[0] * h)
        var i = 2
        while (i < pts.size) {
            path.lineTo(cx + pts[i + 1] * amp, top + pts[i] * h)
            i += 2
        }

        paint.style = Paint.Style.STROKE
        paint.strokeJoin = Paint.Join.BEVEL
        paint.strokeCap = Paint.Cap.ROUND
        if (glow > 0.05f) {
            paint.strokeWidth = 7.0f * density
            paint.shader = LinearGradient(
                cx, top, cx, bottom,
                withAlpha(primary, 0.28f * glow),
                withAlpha(secondary, 0.28f * glow),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, paint)
        }

        paint.strokeWidth = 2.8f * density
        paint.shader = LinearGradient(
            cx, top, cx, bottom,
            withAlpha(primary, 0.94f),
            withAlpha(secondary, 0.94f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(path, paint)

        paint.shader = null
        paint.strokeWidth = 1.25f * density
        paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.96f)
        canvas.drawPath(path, paint)

        // Sharp secondary glass-crack branches
        paint.strokeWidth = 1.0f * density
        paint.color = withAlpha(primary, 0.78f)
        val b1x = cx + pts[5] * amp
        val b1y = top + pts[4] * h
        canvas.drawLine(b1x, b1y, left - 2f * density, b1y - 9f * density, paint)

        paint.color = withAlpha(secondary, 0.78f)
        val b2x = cx + pts[11] * amp
        val b2y = top + pts[10] * h
        canvas.drawLine(b2x, b2y, right + 2f * density, b2y + 10f * density, paint)

        paint.color = withAlpha(primary, 0.65f)
        val b3x = cx + pts[15] * amp
        val b3y = top + pts[14] * h
        canvas.drawLine(b3x, b3y, left, b3y + 7f * density, paint)
    }

    private fun drawNeonRail(
        canvas: Canvas,
        left: Float, top: Float, right: Float, bottom: Float,
        cx: Float, cy: Float, w: Float, h: Float,
        primary: Int, secondary: Int, glow: Float, density: Float
    ) {
        val railOffset = (w * 0.28f).coerceAtLeast(3f * density)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 0.8f * density
        paint.color = withAlpha(primary, 0.20f + 0.14f * glow)
        var y = top + 6f * density
        while (y < bottom - 6f * density) {
            canvas.drawLine(cx - railOffset + 1.5f * density, y, cx + railOffset - 1.5f * density, y, paint)
            y += 5f * density
        }

        if (glow > 0.05f) {
            paint.strokeWidth = 5.0f * density
            paint.color = withAlpha(primary, 0.25f * glow)
            canvas.drawLine(cx - railOffset, top, cx - railOffset, bottom, paint)
            paint.color = withAlpha(secondary, 0.25f * glow)
            canvas.drawLine(cx + railOffset, top, cx + railOffset, bottom, paint)
        }

        paint.strokeWidth = 1.8f * density
        paint.color = withAlpha(primary, 0.96f)
        canvas.drawLine(cx - railOffset, top, cx - railOffset, bottom, paint)
        paint.color = withAlpha(secondary, 0.96f)
        canvas.drawLine(cx + railOffset, top, cx + railOffset, bottom, paint)

        val r = (w * 0.20f).coerceIn(3.5f * density, 7.5f * density)
        path.reset()
        path.moveTo(cx, cy - r)
        path.lineTo(cx + r, cy)
        path.lineTo(cx, cy + r)
        path.lineTo(cx - r, cy)
        path.close()
        paint.style = Paint.Style.FILL
        paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.92f)
        canvas.drawPath(path, paint)
    }

    private fun drawMinimal(
        canvas: Canvas,
        top: Float, bottom: Float, cx: Float,
        primary: Int, glow: Float, density: Float
    ) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.4f * density
        paint.shader = LinearGradient(
            cx, top, cx, bottom,
            intArrayOf(
                withAlpha(primary, 0f),
                withAlpha(primary, 0.55f + 0.4f * glow),
                withAlpha(primary, 0f)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawLine(cx, top, cx, bottom, paint)
        paint.shader = null

        paint.style = Paint.Style.FILL
        paint.color = withAlpha(primary, 0.85f)
        canvas.drawCircle(cx, top + 6f * density, 2.0f * density, paint)
        canvas.drawCircle(cx, bottom - 6f * density, 2.0f * density, paint)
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
            drawFractured(canvas, left, top, right, bottom, (left + right) * 0.5f, right - left, bottom - top, primary, secondary, glow, density)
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
                paint.strokeWidth = 3.6f * density
                paint.shader = LinearGradient(
                    left, top, left, bottom,
                    withAlpha(primary, 0.28f * glow),
                    withAlpha(secondary, 0.28f * glow),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, paint)
            }
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.3f * density
            paint.shader = LinearGradient(
                left, top, left, bottom,
                withAlpha(primary, 0.94f),
                withAlpha(secondary, 0.94f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(rect, radius, radius, paint)
            paint.shader = null
        }
    }
}
