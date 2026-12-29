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

    @Volatile private var cachedKbIdentity: Int = 0
    @Volatile private var cachedOccW: Int = -1
    @Volatile private var cachedOccH: Int = -1
    @Volatile private var cachedDensity: Float = -1f
    @Volatile private var cachedResult: RectF? = null

    internal fun findSplitGapBounds(keyboard: Keyboard, density: Float): RectF? {
        val midX = keyboard.mOccupiedWidth * 0.5f
        if (midX <= 0f) return null
        val kbId = System.identityHashCode(keyboard)
        if (kbId == cachedKbIdentity && keyboard.mOccupiedWidth == cachedOccW &&
            keyboard.mOccupiedHeight == cachedOccH && density == cachedDensity) {
            return cachedResult?.let { RectF(it) }
        }

        val keys = keyboard.sortedKeys
        data class RowGap(val leftEdge: Float, val rightEdge: Float, val top: Float, val bottom: Float)
        val rowsMap = HashMap<Int, MutableList<org.futo.inputmethod.keyboard.Key>>()
        for (i in keys.indices) {
            val k = keys[i]
            val rowBucket = (k.y / 8) * 8
            rowsMap.getOrPut(rowBucket) { mutableListOf() }.add(k)
        }
        val sortedRows = rowsMap.entries.sortedBy { it.key }

        val gaps = mutableListOf<RowGap>()
        val tolerance = 4f * density
        var cutoffY = Float.MAX_VALUE
        for ((rowIdx, entry) in sortedRows.withIndex()) {
            val rowKeys = entry.value
            if (rowKeys.size < 2) continue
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
            val w = if (!crossesCenter && hasLeft && hasRight) (rightEdge - leftEdge) else 0f
            if (w >= 6f * density) {
                gaps.add(RowGap(leftEdge, rightEdge, top, bottom))
            } else if (rowIdx > 0) {
                // Unsplit row below top number bar (e.g. full-width spacebar/arrows): stop cleanly above it
                cutoffY = minOf(cutoffY, rowKeys.minOf { it.y }.toFloat())
                break
            }
        }

        val out: RectF? = if (gaps.isEmpty()) {
            if (!keyboard.mId.mIsSplitLayout) null
            else {
                var top = Float.MAX_VALUE
                var bottom = 0f
                for (k in keys) {
                    if (cutoffY < Float.MAX_VALUE && k.y >= cutoffY - 4f * density) continue
                    if (k.y < top) top = k.y.toFloat()
                    if (k.y + k.height > bottom) bottom = (k.y + k.height).toFloat()
                }
                if (bottom <= top) null
                else {
                    val fallbackHalf = 8f * density
                    RectF(midX - fallbackHalf, top, midX + fallbackHalf, bottom)
                }
            }
        } else if (!keyboard.mId.mIsSplitLayout && gaps.size < 2) {
            null
        } else {
            val minLeft = gaps.maxOf { it.leftEdge }
            val minRight = gaps.minOf { it.rightEdge }
            val topY = gaps.minOf { it.top }
            val bottomY = gaps.maxOf { it.bottom }
            val center = if (minRight > minLeft) (minLeft + minRight) * 0.5f else midX
            val gapW = (minRight - minLeft).coerceAtLeast(10f * density)
            RectF(center - gapW * 0.5f, topY, center + gapW * 0.5f, bottomY)
        }

        cachedKbIdentity = kbId
        cachedOccW = keyboard.mOccupiedWidth
        cachedOccH = keyboard.mOccupiedHeight
        cachedDensity = density
        cachedResult = out?.let { RectF(it) }
        return out
    }

    @JvmStatic
    fun draw(canvas: Canvas, keyboard: Keyboard?, paddingLeft: Int, paddingTop: Int, context: Context) {
        if (keyboard == null || !keyboard.mId.mIsSplitLayout || StudioLiveMetrics.isOneHandedMode) return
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

        val isTpStyle = cfg.splitDividerStyle == "trackpad_strip" || cfg.splitDividerStyle == "trackpad_orb"
        val offX = if (isTpStyle) cfg.trackpadOffsetXDp * density else 0f
        val offY = if (isTpStyle) cfg.trackpadOffsetYDp * density else 0f
        val tpW = if (isTpStyle) cfg.trackpadWidthDp.coerceIn(12f, 52f) * density else (right - left)
        val dl = if (isTpStyle) (cx + offX - tpW * 0.5f) else left
        val dr = if (isTpStyle) (cx + offX + tpW * 0.5f) else right
        val dt = top + offY
        val db = bottom + offY
        drawStyledDivider(canvas, context, cfg, dl, dt, dr, db, density)
        StudioTrackpadController.drawActiveGlow(canvas, context)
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
            "trackpad_strip" -> drawTrackpadStrip(canvas, context, cfg, left, top, right, bottom, cx, cy, w, primary, secondary, glow, density)
            "trackpad_orb" -> drawTrackpadOrb(canvas, context, cfg, cx, cy, w, h, primary, secondary, glow, density)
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

    private fun drawTrackpadStrip(
        canvas: Canvas,
        context: Context,
        cfg: StudioDesignConfig,
        left: Float, top: Float, right: Float, bottom: Float,
        cx: Float, cy: Float, w: Float,
        primary: Int, secondary: Int, glow: Float, density: Float
    ) {
        val padW = (w - 2.5f * density).coerceIn(6f * density, 14f * density)
        val pLeft = cx - padW * 0.5f
        val pRight = cx + padW * 0.5f
        val radius = padW * 0.48f
        rect.set(pLeft, top + 6f * density, pRight, bottom - 6f * density)

        // Outer soft glow halo
        if (glow > 0.04f) {
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 4.2f * density
            paint.color = withAlpha(primary, 0.25f * glow)
            canvas.drawRoundRect(rect, radius, radius, paint)
        }

        // Custom trackpad photo OR sleek dark glass strip
        val bmp = if (cfg.trackpadUsePhoto) StudioMediaStore.getTrackpadBitmap(context) else null
        canvas.save()
        path.reset()
        path.addRoundRect(rect, radius, radius, Path.Direction.CW)
        canvas.clipPath(path)
        if (bmp != null) {
            StudioMediaStore.computeCenterCropRect(bmp.width, bmp.height, rect.width(), rect.height(), srcRect)
            paint.shader = null
            paint.style = Paint.Style.FILL
            paint.isFilterBitmap = true
            canvas.drawBitmap(bmp, srcRect, rect, paint)
        } else {
            paint.shader = LinearGradient(pLeft, rect.top, pRight, rect.bottom, 0xE60F172A.toInt(), 0xEE050811.toInt(), Shader.TileMode.CLAMP)
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(rect, radius, radius, paint)
            paint.shader = null
            // Subtle tactile grip ticks inside trackpad glass
            paint.strokeWidth = 1f * density
            paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.14f)
            var ty = rect.top + 14f * density
            while (ty < rect.bottom - 14f * density) {
                canvas.drawLine(cx - padW * 0.22f, ty, cx + padW * 0.22f, ty, paint)
                ty += 12f * density
            }
        }
        canvas.restore()

        // Luminous edge rim
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.4f * density
        paint.shader = LinearGradient(cx, rect.top, cx, rect.bottom, withAlpha(primary, 0.90f), withAlpha(secondary, 0.90f), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.shader = null

        // Subtle glowing center reticle dot (shows users they can drag here!)
        if (!StudioTrackpadController.isDragging) {
            paint.style = Paint.Style.FILL
            paint.color = withAlpha(primary, 0.35f + 0.35f * glow)
            canvas.drawCircle(cx, cy, 4.8f * density, paint)
            paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.92f)
            canvas.drawCircle(cx, cy, 2.0f * density, paint)
        }
    }

    private fun drawTrackpadOrb(
        canvas: Canvas,
        context: Context,
        cfg: StudioDesignConfig,
        cx: Float, cy: Float, w: Float, h: Float,
        primary: Int, secondary: Int, glow: Float, density: Float
    ) {
        val r = minOf(w * 0.42f, h * 0.14f).coerceIn(6.5f * density, 12f * density)
        // Subtle vertical spine connecting orb to top & bottom
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.3f * density
        paint.color = withAlpha(primary, 0.28f * glow)
        canvas.drawLine(cx, cy - h * 0.42f, cx, cy - r - 4f * density, paint)
        canvas.drawLine(cx, cy + r + 4f * density, cx, cy + h * 0.42f, paint)

        // Glowing halo rings around circular thumb puck
        if (glow > 0.04f) {
            paint.strokeWidth = 6f * density
            paint.color = withAlpha(primary, 0.20f * glow)
            canvas.drawCircle(cx, cy, r + 2f * density, paint)
            paint.strokeWidth = 2.6f * density
            paint.color = withAlpha(primary, 0.42f * glow)
            canvas.drawCircle(cx, cy, r + 0.5f * density, paint)
        }

        // Anodized dark metallic puck body (or custom photo masked into circle!)
        val bmp = if (cfg.trackpadUsePhoto) StudioMediaStore.getTrackpadBitmap(context) else null
        canvas.save()
        path.reset()
        path.addCircle(cx, cy, r, Path.Direction.CW)
        canvas.clipPath(path)
        if (bmp != null) {
            rect.set(cx - r, cy - r, cx + r, cy + r)
            StudioMediaStore.computeCenterCropRect(bmp.width, bmp.height, r * 2f, r * 2f, srcRect)
            paint.shader = null
            paint.style = Paint.Style.FILL
            paint.isFilterBitmap = true
            canvas.drawBitmap(bmp, srcRect, rect, paint)
        } else {
            paint.shader = LinearGradient(cx - r, cy - r, cx + r, cy + r, 0xFF1F2736.toInt(), 0xFF0A0D14.toInt(), Shader.TileMode.CLAMP)
            paint.style = Paint.Style.FILL
            canvas.drawCircle(cx, cy, r, paint)
            paint.shader = null
            // Subtle concentric trackpad groove
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 0.8f * density
            paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.14f)
            canvas.drawCircle(cx, cy, r * 0.66f, paint)
        }
        canvas.restore()

        // Crisp glowing puck rim
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.6f * density
        paint.shader = LinearGradient(cx - r, cy - r, cx + r, cy + r, withAlpha(primary, 0.96f), withAlpha(secondary, 0.85f), Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, r, paint)
        paint.shader = null
    }
}