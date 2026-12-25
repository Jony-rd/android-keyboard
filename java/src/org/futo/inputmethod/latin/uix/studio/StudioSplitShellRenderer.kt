package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import org.futo.inputmethod.keyboard.Key
import org.futo.inputmethod.keyboard.Keyboard
import org.futo.inputmethod.latin.common.Constants
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/**
 * Renders two solid, physical 3D stepped split keyboard blocks underneath the keys:
 * - Exact rectilinear staircase polygon path (sharp 4-5dp default corners, NO blobby pills!)
 *   hugging every row's real staggered edge including the split spacebar & split arrow rows.
 * - Zero screen-edge clipping: clamps cleanly inside KeyboardView bounds so Shift, Delete,
 *   3D extruded lower walls, and rims stay crisp.
 * - Tactile deck materials: solid_matte, brushed_metal, carbon_weave, cozy_wood,
 *   smoked_acrylic, neon_rim, and photo_fill (clips custom left/right art strictly inside the block!).
 * - Grounded shadow, thick beveled 3D wall extrusion, top catch-light bevel, optional subtle
 *   under-key RGB LED glow, machined corner hex screws, and live tap pulse.
 */
object StudioSplitShellRenderer {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val srcRect = Rect()
    private val boundsTmp = RectF()
    private val depthMatrix = Matrix()
    private val depthPath = Path()
    private val highlightPath = Path()

    @Volatile
    private var lastTapMs = 0L

    @Volatile
    private var lastTapLeft = true

    @JvmStatic
    fun notifyTap(key: Key, keyboardWidth: Int) {
        lastTapMs = SystemClock.uptimeMillis()
        lastTapLeft = (key.x + key.width * 0.5f) < (keyboardWidth * 0.5f)
    }

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    private fun darken(color: Int, factor: Float): Int {
        val r = (((color ushr 16) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val g = (((color ushr 8) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val b = ((color and 0xFF) * factor).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun lighten(color: Int, amount: Float): Int {
        val r = ((color ushr 16) and 0xFF)
        val g = ((color ushr 8) and 0xFF)
        val b = (color and 0xFF)
        val nr = (r + (255 - r) * amount).toInt().coerceIn(0, 255)
        val ng = (g + (255 - g) * amount).toInt().coerceIn(0, 255)
        val nb = (b + (255 - b) * amount).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
    }

    data class Pt(val x: Float, val y: Float)

    data class RowSpan(
        val top: Float,
        val bottom: Float,
        val outer: Float,
        val inner: Float
    )

    data class ShellGeometry(
        val leftPath: Path,
        val rightPath: Path,
        val leftBounds: RectF,
        val rightBounds: RectF,
        val leftCorners: List<Pt>,
        val rightCorners: List<Pt>,
        val leftKeys: List<Key>,
        val rightKeys: List<Key>,
        val gapCenterY: Float,
        val leftInnerX: Float,
        val rightInnerX: Float,
        val gapTop: Float,
        val gapBottom: Float
    )

    /** Removes collinear intermediate points so every corner rounds sharply and cleanly. */
    private fun simplifyOrthogonal(pts: List<Pt>): List<Pt> {
        if (pts.size < 3) return pts
        val dedup = ArrayList<Pt>(pts.size)
        for (p in pts) {
            val prev = dedup.lastOrNull()
            if (prev == null || abs(prev.x - p.x) > 0.5f || abs(prev.y - p.y) > 0.5f) {
                dedup.add(p)
            }
        }
        if (dedup.size >= 2) {
            val first = dedup.first()
            val last = dedup.last()
            if (abs(first.x - last.x) <= 0.5f && abs(first.y - last.y) <= 0.5f) {
                dedup.removeAt(dedup.lastIndex)
            }
        }
        if (dedup.size < 3) return dedup
        val out = ArrayList<Pt>(dedup.size)
        val n = dedup.size
        for (i in 0 until n) {
            val prev = dedup[(i - 1 + n) % n]
            val curr = dedup[i]
            val next = dedup[(i + 1) % n]
            val sameX = abs(prev.x - curr.x) <= 0.5f && abs(curr.x - next.x) <= 0.5f
            val sameY = abs(prev.y - curr.y) <= 0.5f && abs(curr.y - next.y) <= 0.5f
            if (!sameX && !sameY) {
                out.add(curr)
            }
        }
        return out
    }

    /** Exact rounded rectilinear polygon using quadTo (ported from Studio Keys Split Block Visual Lab). */
    private fun buildRoundedPolygonPath(rawPts: List<Pt>, radius: Float): Path {
        val path = Path()
        val pts = simplifyOrthogonal(rawPts)
        val n = pts.size
        if (n < 3) return path
        for (i in 0 until n) {
            val prev = pts[(i - 1 + n) % n]
            val curr = pts[i]
            val next = pts[(i + 1) % n]

            val dx1 = curr.x - prev.x
            val dy1 = curr.y - prev.y
            val len1 = hypot(dx1, dy1)

            val dx2 = next.x - curr.x
            val dy2 = next.y - curr.y
            val len2 = hypot(dx2, dy2)

            if (len1 < 0.01f || len2 < 0.01f) continue

            val r = min(radius, min(len1 * 0.45f, len2 * 0.45f)).coerceAtLeast(0f)
            val p1x = curr.x - (dx1 / len1) * r
            val p1y = curr.y - (dy1 / len1) * r
            val p2x = curr.x + (dx2 / len2) * r
            val p2y = curr.y + (dy2 / len2) * r

            if (i == 0) {
                path.moveTo(p1x, p1y)
            } else {
                path.lineTo(p1x, p1y)
            }
            if (r > 0.2f) {
                path.quadTo(curr.x, curr.y, p2x, p2y)
            } else {
                path.lineTo(curr.x, curr.y)
            }
        }
        path.close()
        return path
    }

    private fun buildLeftShellPolygon(rows: List<RowSpan>, cornerPx: Float): Pair<Path, List<Pt>> {
        val topOuter = rows.first().outer
        val pts = mutableListOf<Pt>()
        // Top-left outer edge down to top inner corner
        pts.add(Pt(topOuter, rows.first().top))
        pts.add(Pt(rows.first().inner, rows.first().top))
        // Walk down the exact staircase inner edge of the left block
        for (i in 0 until rows.size - 1) {
            val curr = rows[i]
            val next = rows[i + 1]
            val stepY = (curr.bottom + next.top) * 0.5f
            if (abs(curr.inner - next.inner) > 1.0f) {
                pts.add(Pt(curr.inner, stepY))
                pts.add(Pt(next.inner, stepY))
            }
        }
        val last = rows.last()
        pts.add(Pt(last.inner, last.bottom))
        // Walk back up the outer edge (keeps edge flush & crisp even if Shift/Delete steps out)
        for (i in rows.size - 1 downTo 1) {
            val curr = rows[i]
            val prev = rows[i - 1]
            if (abs(curr.outer - prev.outer) > 2.0f) {
                val stepY = (curr.top + prev.bottom) * 0.5f
                pts.add(Pt(curr.outer, curr.bottom))
                pts.add(Pt(curr.outer, stepY))
                pts.add(Pt(prev.outer, stepY))
            } else if (i == rows.size - 1) {
                pts.add(Pt(curr.outer, curr.bottom))
            }
        }
        if (pts.last().x != topOuter) {
            pts.add(Pt(topOuter, last.bottom))
        }
        val screws = listOf(
            Pt(topOuter + 6f, rows.first().top + 6f),
            Pt(rows.first().inner - 6f, rows.first().top + 6f),
            Pt(last.outer + 6f, last.bottom - 6f),
            Pt(last.inner - 6f, last.bottom - 6f)
        )
        return buildRoundedPolygonPath(pts, cornerPx) to screws
    }

    private fun buildRightShellPolygon(rows: List<RowSpan>, cornerPx: Float): Pair<Path, List<Pt>> {
        val topOuter = rows.first().outer
        val pts = mutableListOf<Pt>()
        // Top inner corner across to top-right outer edge
        pts.add(Pt(rows.first().inner, rows.first().top))
        pts.add(Pt(topOuter, rows.first().top))
        // Walk down the outer edge
        for (i in 0 until rows.size - 1) {
            val curr = rows[i]
            val next = rows[i + 1]
            if (abs(curr.outer - next.outer) > 2.0f) {
                val stepY = (curr.bottom + next.top) * 0.5f
                pts.add(Pt(curr.outer, stepY))
                pts.add(Pt(next.outer, stepY))
            }
        }
        val last = rows.last()
        pts.add(Pt(last.outer, last.bottom))
        pts.add(Pt(last.inner, last.bottom))
        // Walk up the exact staircase inner edge of the right block
        for (i in rows.size - 1 downTo 1) {
            val curr = rows[i]
            val prev = rows[i - 1]
            val stepY = (curr.top + prev.bottom) * 0.5f
            if (abs(curr.inner - prev.inner) > 1.0f) {
                pts.add(Pt(curr.inner, stepY))
                pts.add(Pt(prev.inner, stepY))
            }
        }
        val screws = listOf(
            Pt(rows.first().inner + 6f, rows.first().top + 6f),
            Pt(topOuter - 6f, rows.first().top + 6f),
            Pt(last.inner + 6f, last.bottom - 6f),
            Pt(last.outer - 6f, last.bottom - 6f)
        )
        return buildRoundedPolygonPath(pts, cornerPx) to screws
    }

    private fun computeOuterSnap(values: List<Float>, isMin: Boolean): Float {
        if (values.isEmpty()) return 0f
        return if (isMin) values.minOrNull() ?: 0f else values.maxOrNull() ?: 0f
    }

    private var cachedShellKbId: Int = 0
    private var cachedShellSig: Int = 0
    private var cachedShellGeom: ShellGeometry? = null

    fun computeGeometry(
        keyboard: Keyboard,
        padLeft: Int,
        padTop: Int,
        cfg: StudioDesignConfig,
        density: Float
    ): ShellGeometry? {
        val kbId = System.identityHashCode(keyboard)
        var sig = keyboard.mOccupiedWidth * 31 + keyboard.mOccupiedHeight
        sig = sig * 31 + padLeft
        sig = sig * 31 + padTop
        sig = sig * 31 + (cfg.splitShellPaddingDp * 100f).toInt()
        sig = sig * 31 + (cfg.splitShellDepthDp * 100f).toInt()
        sig = sig * 31 + (cfg.splitShellCornerDp * 100f).toInt()
        sig = sig * 31 + (cfg.splitShellRimWidthDp * 100f).toInt()
        sig = sig * 31 + cfg.splitNumberRowMode.hashCode()
        sig = sig * 31 + (if (cfg.splitShellIncludeNumbers) 1 else 0)
        sig = sig * 31 + (if (cfg.splitShellIncludeBottom) 2 else 0)
        sig = sig * 31 + (if (cfg.splitBottomRow) 4 else 0)
        sig = sig * 31 + (if (cfg.splitArrowRow) 8 else 0)
        if (kbId == cachedShellKbId && sig == cachedShellSig && cachedShellGeom != null) {
            return cachedShellGeom
        }
        val computed = computeGeometryUncached(keyboard, padLeft, padTop, cfg, density)
        cachedShellKbId = kbId
        cachedShellSig = sig
        cachedShellGeom = computed
        return computed
    }

    private fun computeGeometryUncached(
        keyboard: Keyboard,
        padLeft: Int,
        padTop: Int,
        cfg: StudioDesignConfig,
        density: Float
    ): ShellGeometry? {
        val occW = keyboard.mOccupiedWidth.toFloat()
        if (occW <= 0f) return null
        val midX = occW * 0.5f
        val keys = keyboard.sortedKeys
        if (keys.isEmpty()) return null

        val rowBuckets = HashMap<Int, MutableList<Key>>()
        for (k in keys) {
            val rb = (k.y / 10) * 10
            rowBuckets.getOrPut(rb) { mutableListOf() }.add(k)
        }
        val sortedBuckets = rowBuckets.entries.sortedBy { it.key }
        if (sortedBuckets.isEmpty()) return null

        val padPx = (cfg.splitShellPaddingDp * density).coerceIn(1f * density, 10f * density)
        val depthPx = (cfg.splitShellDepthDp * density).coerceIn(0f, 12f * density)
        val rimHalf = (cfg.splitShellRimWidthDp * density) * 0.5f
        val safeX = (rimHalf + 0.8f * density).coerceAtLeast(1.0f)
        val safeTop = (rimHalf + 0.8f * density).coerceAtLeast(1.0f)
        val maxOccX = (occW - safeX).coerceAtLeast(safeX + 20f)
        val maxOccY = (keyboard.mOccupiedHeight - depthPx - 0.5f * density).coerceAtLeast(safeTop + 20f)

        val tol = 3f * density
        val leftRowsRaw = mutableListOf<RowSpan>()
        val rightRowsRaw = mutableListOf<RowSpan>()
        val leftKeys = mutableListOf<Key>()
        val rightKeys = mutableListOf<Key>()
        var hasCenterGap = keyboard.mId.mIsSplitLayout
        var gapMinL = 0f
        var gapMaxR = occW
        var gapSum = 0f
        var gapCount = 0

        // Only treat rows below the top row that actually bridge the center (no split gap) as unsplit bottom rows!
        var unsplitBottomY = Float.MAX_VALUE
        for ((rowIdx, entry) in sortedBuckets.withIndex()) {
            val rk = entry.value
            val rowTop = rk.minOf { it.y }.toFloat()
            val crosses = rk.any { it.x < midX - tol && it.x + it.width > midX + tol }
            val lMax = rk.filter { it.x + it.width <= midX + tol }.maxOfOrNull { it.drawX + it.drawWidth }?.toFloat()
            val rMin = rk.filter { it.x >= midX - tol }.minOfOrNull { it.drawX }?.toFloat()
            val hasRealGap = !crosses && lMax != null && rMin != null && (rMin - lMax) >= 6f * density
            if (!hasRealGap && rowIdx > 0 && rowTop < unsplitBottomY) {
                unsplitBottomY = rowTop
            }
            if (hasRealGap && lMax != null && rMin != null) {
                hasCenterGap = true
                gapSum += (rMin - lMax)
                gapCount++
                gapMinL = maxOf(gapMinL, lMax)
                gapMaxR = minOf(gapMaxR, rMin)
            }
        }
        if (!hasCenterGap) return null

        val avgGap = if (gapCount > 0) gapSum / gapCount else (18f * density)
        val virtualHalfGap = (avgGap * 0.42f).coerceIn(5f * density, 14f * density)

        var letterTop = Float.MAX_VALUE
        var letterBot = 0f

        for ((rowIdx, entry) in sortedBuckets.withIndex()) {
            val rk = entry.value
            if (rk.isEmpty()) continue
            val rTopRaw = rk.minOf { it.y }.toFloat()
            val rBotRaw = rk.maxOf { it.y + it.height }.toFloat()
            val isUnsplitBottom = unsplitBottomY < Float.MAX_VALUE && rTopRaw >= unsplitBottomY - 4f * density

            if (isUnsplitBottom && !cfg.splitShellIncludeBottom) continue

            val isTopNumberRow = (rowIdx == 0) && rk.size >= 8 &&
                rk.count { it.code in '0'.code..'9'.code } >= 6
            if (isTopNumberRow && !cfg.splitShellIncludeNumbers && cfg.splitNumberRowMode != "split_halves") {
                val lMaxN = rk.filter { it.x + it.width <= midX + tol }.maxOfOrNull { it.drawX + it.drawWidth }?.toFloat()
                val rMinN = rk.filter { it.x >= midX - tol }.minOfOrNull { it.drawX }?.toFloat()
                if (lMaxN == null || rMinN == null || (rMinN - lMaxN) < 6f * density) {
                    continue
                }
            }

            val rTop = (rTopRaw - if (leftRowsRaw.isEmpty()) padPx else padPx * 0.55f).coerceAtLeast(safeTop)
            val rBot = (rBotRaw + if (isUnsplitBottom || rowIdx == sortedBuckets.lastIndex) padPx else padPx * 0.55f)
                .coerceAtMost(maxOccY).coerceAtLeast(rTop + 8f * density)

            val lKeys = mutableListOf<Key>()
            val rKeys = mutableListOf<Key>()
            var lOuter = Float.MAX_VALUE
            var lInner = 0f
            var rInner = Float.MAX_VALUE
            var rOuter = 0f
            var rowHadCenterCross = false

            for (k in rk) {
                val kl = k.drawX.toFloat()
                val kr = (k.drawX + k.drawWidth).toFloat()
                val crossesCenter = kl < midX - tol && kr > midX + tol
                if (crossesCenter) {
                    rowHadCenterCross = true
                    lOuter = min(lOuter, kl)
                    lInner = maxOf(lInner, midX - virtualHalfGap)
                    rInner = min(rInner, midX + virtualHalfGap)
                    rOuter = maxOf(rOuter, kr)
                } else if ((kl + kr) * 0.5f < midX) {
                    lKeys.add(k)
                    lOuter = min(lOuter, kl)
                    lInner = maxOf(lInner, kr)
                } else {
                    rKeys.add(k)
                    rInner = min(rInner, kl)
                    rOuter = maxOf(rOuter, kr)
                }
            }

            if (lOuter < Float.MAX_VALUE && lInner > lOuter) {
                val outerClamped = (lOuter - padPx).coerceAtLeast(safeX)
                val innerClamped = (if (rowHadCenterCross) lInner else min(lInner + padPx, midX - 2.5f * density))
                    .coerceAtLeast(outerClamped + 10f)
                leftRowsRaw.add(RowSpan(rTop, rBot, outerClamped, innerClamped))
                leftKeys.addAll(lKeys)
            }
            if (rOuter > 0f && rInner < rOuter) {
                val outerClamped = (rOuter + padPx).coerceAtMost(maxOccX)
                val innerClamped = (if (rowHadCenterCross) rInner else maxOf(rInner - padPx, midX + 2.5f * density))
                    .coerceAtMost(outerClamped - 10f)
                rightRowsRaw.add(RowSpan(rTop, rBot, outerClamped, innerClamped))
                rightKeys.addAll(rKeys)
            }
            if (!isUnsplitBottom) {
                letterTop = min(letterTop, rTopRaw)
                letterBot = maxOf(letterBot, rBotRaw)
            }
        }

        if (leftRowsRaw.isEmpty() || rightRowsRaw.isEmpty()) return null

        val lOuterMin = computeOuterSnap(leftRowsRaw.map { it.outer }, isMin = true)
        val rOuterMax = computeOuterSnap(rightRowsRaw.map { it.outer }, isMin = false)
        val leftRows = leftRowsRaw.map {
            it.copy(outer = if (abs(it.outer - lOuterMin) < 10f * density) lOuterMin else it.outer)
        }
        val rightRows = rightRowsRaw.map {
            it.copy(outer = if (abs(it.outer - rOuterMax) < 10f * density) rOuterMax else it.outer)
        }

        val cornerPx = (cfg.splitShellCornerDp * density).coerceIn(2f * density, 14f * density)
        val (leftPath, leftScrews) = buildLeftShellPolygon(leftRows, cornerPx)
        val (rightPath, rightScrews) = buildRightShellPolygon(rightRows, cornerPx)

        val lb = RectF()
        val rb = RectF()
        leftPath.computeBounds(lb, true)
        rightPath.computeBounds(rb, true)

        leftPath.offset(padLeft.toFloat(), padTop.toFloat())
        rightPath.offset(padLeft.toFloat(), padTop.toFloat())
        lb.offset(padLeft.toFloat(), padTop.toFloat())
        rb.offset(padLeft.toFloat(), padTop.toFloat())

        val lc = leftScrews.map { Pt(it.x + padLeft, it.y + padTop) }
        val rc = rightScrews.map { Pt(it.x + padLeft, it.y + padTop) }

        val leftInnerX = leftRows.minOfOrNull { it.inner }?.plus(padLeft) ?: lb.right
        val rightInnerX = rightRows.maxOfOrNull { it.inner }?.plus(padLeft) ?: rb.left
        val gapTop = (if (letterTop < Float.MAX_VALUE) letterTop else lb.top - padTop) + padTop
        val gapBottom = (if (letterBot > 0f) letterBot else lb.bottom - padTop) + padTop

        return ShellGeometry(
            leftPath = leftPath,
            rightPath = rightPath,
            leftBounds = lb,
            rightBounds = rb,
            leftCorners = lc,
            rightCorners = rc,
            leftKeys = leftKeys,
            rightKeys = rightKeys,
            gapCenterY = (lb.centerY() + rb.centerY()) * 0.5f,
            leftInnerX = leftInnerX,
            rightInnerX = rightInnerX,
            gapTop = gapTop,
            gapBottom = gapBottom
        )
    }

    fun drawUnderKeys(
        canvas: Canvas,
        keyboard: Keyboard?,
        padLeft: Int,
        padTop: Int,
        context: Context,
        viewForAnim: View? = null
    ) {
        if (keyboard == null) return
        val cfg = StudioConfigStore.get(context)
        if (!cfg.splitShellEnabled || cfg.splitShellStyle == "off") return
        val density = context.resources.displayMetrics.density
        val geom = computeGeometry(keyboard, padLeft, padTop, cfg, density) ?: return

        val leftAccent = cfg.splitShellLeftColor
        val rightAccent = if (cfg.splitShellSyncColors) cfg.splitShellLeftColor else cfg.splitShellRightColor

        val tapElapsed = SystemClock.uptimeMillis() - lastTapMs
        val pulseActive = cfg.splitShellTapPulse && tapElapsed in 0..320L
        val pulseAmt = if (pulseActive) (1f - tapElapsed / 320f).let { it * it } else 0f
        if (pulseActive) {
            viewForAnim?.postInvalidateOnAnimation()
        }

        drawSingleShell(
            canvas, context, geom.leftPath, geom.leftBounds, geom.leftCorners, geom.leftKeys,
            padLeft, padTop, leftAccent, rightAccent, isLeft = true, cfg = cfg, density = density,
            tapPulse = if (lastTapLeft) pulseAmt else pulseAmt * 0.25f
        )
        drawSingleShell(
            canvas, context, geom.rightPath, geom.rightBounds, geom.rightCorners, geom.rightKeys,
            padLeft, padTop, rightAccent, leftAccent, isLeft = false, cfg = cfg, density = density,
            tapPulse = if (!lastTapLeft) pulseAmt else pulseAmt * 0.25f
        )
    }

    private fun drawSingleShell(
        canvas: Canvas,
        context: Context,
        shellPath: Path,
        bounds: RectF,
        corners: List<Pt>,
        halfKeys: List<Key>,
        padLeft: Int,
        padTop: Int,
        accent: Int,
        otherAccent: Int,
        isLeft: Boolean,
        cfg: StudioDesignConfig,
        density: Float,
        tapPulse: Float
    ) {
        val depthPx = cfg.splitShellDepthDp * density
        val glowStrength = (cfg.splitShellUnderglow + tapPulse * 0.35f).coerceIn(0f, 1.35f)
        val spreadPx = cfg.splitShellGlowSpreadDp * density
        val bodyBase = if (cfg.splitShellUseBodyColor) cfg.splitShellBodyColor else darken(accent, 0.24f)

        // 1. Grounded contact shadow so each block feels physically attached to the screen
        paint.shader = null
        paint.style = Paint.Style.FILL
        depthMatrix.setTranslate(0f, depthPx + 2.8f * density)
        shellPath.transform(depthMatrix, depthPath)
        paint.color = withAlpha(0xFF000000.toInt(), 0.56f)
        canvas.drawPath(depthPath, paint)

        // 2. Optional multi-layer AMOLED underglow radiating underneath the raised 3D block
        if (glowStrength > 0.03f) {
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeJoin = Paint.Join.ROUND
            paint.strokeCap = Paint.Cap.ROUND
            depthMatrix.setTranslate(0f, depthPx * 0.52f)
            shellPath.transform(depthMatrix, depthPath)
            val widths = floatArrayOf(spreadPx * 1.15f, spreadPx * 0.62f, spreadPx * 0.28f)
            val alphas = floatArrayOf(0.10f, 0.20f, 0.38f)
            for (i in widths.indices) {
                paint.strokeWidth = widths[i]
                paint.color = withAlpha(accent, alphas[i] * glowStrength)
                canvas.drawPath(depthPath, paint)
            }
        }

        // 3. Thick 3D Extruded Beveled Lower Wall (solid physical casing height!)
        if (depthPx > 0.5f) {
            depthMatrix.setTranslate(0f, depthPx)
            shellPath.transform(depthMatrix, depthPath)
            paint.style = Paint.Style.FILL
            val wallTop = darken(bodyBase, 0.62f)
            val wallBot = darken(bodyBase, 0.28f)
            paint.shader = LinearGradient(
                bounds.left, bounds.top, bounds.right, bounds.bottom + depthPx,
                wallTop, wallBot, Shader.TileMode.CLAMP
            )
            canvas.drawPath(depthPath, paint)
            paint.shader = null

            // Subtle lower rim edge along the bottom face of the 3D wall
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.0f * density
            paint.color = withAlpha(accent, (0.35f + tapPulse * 0.25f) * glowStrength.coerceAtMost(1f))
            canvas.drawPath(depthPath, paint)
        }

        // 4. Sculpted Solid Top Deck Plate (with material texture!)
        val opacity = cfg.splitShellOpacity.coerceIn(0.20f, 1.0f)
        canvas.save()
        canvas.clipPath(shellPath)

        when (cfg.splitShellStyle) {
            "photo_fill" -> {
                val bmp = StudioMediaStore.getSplitHalfBitmap(context, isLeft, 0f)
                if (bmp != null) {
                    StudioMediaStore.computeCenterCropRect(bmp.width, bmp.height, bounds.width(), bounds.height(), srcRect)
                    paint.shader = null
                    paint.style = Paint.Style.FILL
                    paint.isFilterBitmap = true
                    paint.alpha = (opacity * 255f).toInt().coerceIn(45, 255)
                    canvas.drawBitmap(bmp, srcRect, bounds, paint)
                    paint.alpha = 255
                    if (cfg.splitHalfBgDimAlpha > 0.01f) {
                        paint.color = withAlpha(0xFF000000.toInt(), cfg.splitHalfBgDimAlpha)
                        canvas.drawRect(bounds, paint)
                    }
                } else {
                    drawSolidMatteFill(canvas, bounds, bodyBase, opacity)
                }
            }
            "solid_matte" -> {
                drawSolidMatteFill(canvas, bounds, bodyBase, opacity)
            }
            "brushed_metal" -> {
                paint.style = Paint.Style.FILL
                paint.shader = LinearGradient(
                    bounds.left, bounds.top, bounds.right, bounds.bottom,
                    withAlpha(lighten(bodyBase, 0.14f), opacity),
                    withAlpha(darken(bodyBase, 0.72f), opacity),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(bounds, paint)
                paint.shader = null
                // Fine horizontal brushed aluminum grain lines
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 0.75f * density
                var gy = bounds.top
                var rowIdx = 0
                while (gy < bounds.bottom) {
                    paint.color = if (rowIdx % 2 == 0) {
                        withAlpha(0xFFFFFFFF.toInt(), 0.055f)
                    } else {
                        withAlpha(0xFF000000.toInt(), 0.08f)
                    }
                    canvas.drawLine(bounds.left, gy, bounds.right, gy, paint)
                    gy += 2.2f * density
                    rowIdx++
                }
            }
            "carbon_weave" -> {
                paint.style = Paint.Style.FILL
                paint.color = withAlpha(darken(bodyBase, 0.55f), opacity)
                canvas.drawRect(bounds, paint)
                // Tactile carbon-fiber diagonal twill weave
                val step = 6.5f * density
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2.4f * density
                var offset = -bounds.height()
                var stripe = 0
                while (offset < bounds.width() + bounds.height()) {
                    paint.color = if (stripe % 2 == 0) {
                        withAlpha(0xFFFFFFFF.toInt(), 0.045f)
                    } else {
                        withAlpha(0xFF000000.toInt(), 0.22f)
                    }
                    canvas.drawLine(
                        bounds.left + offset, bounds.top,
                        bounds.left + offset - bounds.height() * 0.65f, bounds.bottom,
                        paint
                    )
                    offset += step
                    stripe++
                }
            }
            "cozy_wood" -> {
                paint.style = Paint.Style.FILL
                paint.shader = LinearGradient(
                    bounds.left, bounds.top, bounds.left, bounds.bottom,
                    withAlpha(lighten(bodyBase, 0.12f), opacity),
                    withAlpha(darken(bodyBase, 0.68f), opacity),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(bounds, paint)
                paint.shader = null
                // Warm horizontal wood grain waves
                paint.style = Paint.Style.STROKE
                var wy = bounds.top + 3f * density
                var wIdx = 0
                while (wy < bounds.bottom) {
                    paint.strokeWidth = (if (wIdx % 3 == 0) 1.6f else 0.85f) * density
                    paint.color = if (wIdx % 2 == 0) {
                        withAlpha(0xFF000000.toInt(), 0.14f)
                    } else {
                        withAlpha(lighten(bodyBase, 0.24f), 0.10f)
                    }
                    canvas.drawLine(bounds.left, wy, bounds.right, wy + (if (wIdx % 2 == 0) 1.8f else -1.5f) * density, paint)
                    wy += (4.8f + (wIdx % 3) * 1.4f) * density
                    wIdx++
                }
            }
            "obsidian_3d" -> {
                paint.style = Paint.Style.FILL
                paint.shader = LinearGradient(
                    bounds.left, bounds.top, bounds.left, bounds.bottom,
                    withAlpha(0xFF1F252F.toInt(), opacity),
                    withAlpha(0xFF0A0D12.toInt(), opacity),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(bounds, paint)
                paint.shader = null
            }
            "neon_rim" -> {
                paint.style = Paint.Style.FILL
                paint.color = withAlpha(0xFF050810.toInt(), (opacity * 0.42f).coerceIn(0.12f, 0.52f))
                canvas.drawRect(bounds, paint)
            }
            else -> { // "smoked_acrylic"
                paint.style = Paint.Style.FILL
                paint.shader = LinearGradient(
                    bounds.left, bounds.top, bounds.right, bounds.bottom,
                    withAlpha(darken(bodyBase, 0.90f), opacity * 0.86f),
                    withAlpha(darken(bodyBase, 0.52f), opacity * 0.94f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(bounds, paint)
                paint.shader = null
            }
        }

        // Top subtle surface sheen (makes flat deck feel molded/anodized instead of flat rectangle)
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(
            bounds.left, bounds.top, bounds.left, bounds.top + bounds.height() * 0.34f,
            withAlpha(0xFFFFFFFF.toInt(), 0.09f),
            withAlpha(0xFFFFFFFF.toInt(), 0f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(bounds, paint)
        paint.shader = null

        // 5. Optional soft per-key underglow bleeding beneath keycaps (like Photo 2!)
        if (cfg.splitShellRgbKeys && halfKeys.isNotEmpty()) {
            for (k in halfKeys) {
                val kx = padLeft + k.drawX + k.drawWidth * 0.5f
                val ky = padTop + k.y + k.height * 0.55f
                val frac = ((kx - bounds.left) / bounds.width().coerceAtLeast(1f)).coerceIn(0f, 1f)
                val keyGlowCol = blendColor(accent, otherAccent, if (isLeft) frac * 0.55f else (1f - frac) * 0.55f)
                val rad = (k.drawWidth * 0.72f).coerceAtLeast(12f * density)
                paint.shader = RadialGradient(
                    kx, ky, rad,
                    withAlpha(keyGlowCol, 0.34f + tapPulse * 0.14f),
                    withAlpha(keyGlowCol, 0f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawCircle(kx, ky, rad, paint)
            }
            paint.shader = null
        }

        // Crisp inner top catch-light bevel inside the shell rim
        depthMatrix.setTranslate(0f, 1.2f * density)
        shellPath.transform(depthMatrix, highlightPath)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.0f * density
        paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.20f + tapPulse * 0.16f)
        canvas.drawPath(highlightPath, paint)

        canvas.restore()

        // 6. Outer luminous bevel rim following the exact staircase outline
        val rimW = cfg.splitShellRimWidthDp * density
        paint.style = Paint.Style.STROKE
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeWidth = rimW
        paint.color = withAlpha(accent, (0.82f + tapPulse * 0.18f).coerceIn(0f, 1f))
        canvas.drawPath(shellPath, paint)

        // Hairline bright edge crest on top of the rim
        paint.strokeWidth = (0.7f * density).coerceAtLeast(0.75f)
        paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.28f + tapPulse * 0.18f)
        canvas.drawPath(shellPath, paint)

        // 7. Optional machined metallic hex screws tucked inside corners (like Photo 3!)
        if (cfg.splitShellShowScrews) {
            for (p in corners) {
                val r = 2.6f * density
                paint.style = Paint.Style.FILL
                paint.color = 0xDD18222F.toInt()
                canvas.drawCircle(p.x, p.y, r, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 0.85f * density
                paint.color = withAlpha(lighten(accent, 0.25f), 0.88f)
                canvas.drawCircle(p.x, p.y, r, paint)
                paint.style = Paint.Style.FILL
                paint.color = 0xCCCBD5E1.toInt()
                canvas.drawCircle(p.x, p.y, r * 0.36f, paint)
            }
        }
    }

    private fun drawSolidMatteFill(canvas: Canvas, bounds: RectF, base: Int, opacity: Float) {
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(
            bounds.left, bounds.top, bounds.left, bounds.bottom,
            withAlpha(lighten(base, 0.10f), opacity),
            withAlpha(darken(base, 0.78f), opacity),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(bounds, paint)
        paint.shader = null
    }

    private fun blendColor(c1: Int, c2: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        val r = (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * k).toInt()
        val g = (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * k).toInt()
        val b = (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * k).toInt()
        return Color.rgb(r, g, b)
    }

    /**
     * Draws a crisp recessed physical split seam down the center of a full-width spacebar
     * so the bottom row harmonizes cleanly with the two separate 3D stepped blocks!
     */
    @JvmStatic
    fun drawSpacebarSeamIfEnabled(
        canvas: Canvas,
        keyboard: Keyboard?,
        padLeft: Int,
        padTop: Int,
        context: Context
    ) {
        if (keyboard == null) return
        val cfg = StudioConfigStore.get(context)
        if (!cfg.splitSpacebarSeam || !cfg.splitShellEnabled) return
        val density = context.resources.displayMetrics.density
        for (k in keyboard.sortedKeys) {
            if (k.code == Constants.CODE_SPACE && k.width > keyboard.mOccupiedWidth * 0.24f) {
                val cx = padLeft + k.drawX + k.drawWidth * 0.5f
                val top = padTop + k.y + 1.5f * density
                val bot = padTop + k.y + k.height - 1.5f * density
                val gapW = 8f * density
                // Deep dark physical valley between the left and right spacebar halves
                paint.shader = null
                paint.style = Paint.Style.FILL
                paint.color = 0xE605080F.toInt()
                boundsTmp.set(cx - gapW * 0.5f, top, cx + gapW * 0.5f, bot)
                canvas.drawRoundRect(boundsTmp, 2.5f * density, 2.5f * density, paint)
                // Left/right rim accents mirroring the two blocks
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.0f * density
                paint.color = withAlpha(cfg.splitShellLeftColor, 0.72f)
                canvas.drawLine(cx - gapW * 0.5f, top + 2f * density, cx - gapW * 0.5f, bot - 2f * density, paint)
                paint.color = withAlpha(
                    if (cfg.splitShellSyncColors) cfg.splitShellLeftColor else cfg.splitShellRightColor,
                    0.72f
                )
                canvas.drawLine(cx + gapW * 0.5f, top + 2f * density, cx + gapW * 0.5f, bot - 2f * density, paint)
            }
        }
    }
}