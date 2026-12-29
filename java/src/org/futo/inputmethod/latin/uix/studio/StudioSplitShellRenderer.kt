package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import android.graphics.Bitmap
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
        val pts = mutableListOf<Pt>()
        val first = rows.first()
        val last = rows.last()
        // Top edge left -> right
        pts.add(Pt(first.outer, first.top))
        pts.add(Pt(first.inner, first.top))
        // Inner staircase edge top -> bottom (hugs EVERY key cleanly, including duplicate 'Y'!)
        for (i in 0 until rows.size - 1) {
            val curr = rows[i]
            val next = rows[i + 1]
            val stepY = (curr.bottom + next.top) * 0.5f
            if (abs(curr.inner - next.inner) > 0.8f) {
                pts.add(Pt(curr.inner, stepY))
                pts.add(Pt(next.inner, stepY))
            }
        }
        // Bottom edge right -> left
        pts.add(Pt(last.inner, last.bottom))
        pts.add(Pt(last.outer, last.bottom))
        // Outer edge bottom -> top (wraps Shift, ?123, and ^ cleanly!)
        for (i in rows.size - 1 downTo 1) {
            val curr = rows[i]
            val prev = rows[i - 1]
            val stepY = (curr.top + prev.bottom) * 0.5f
            if (abs(curr.outer - prev.outer) > 0.8f) {
                pts.add(Pt(curr.outer, stepY))
                pts.add(Pt(prev.outer, stepY))
            }
        }
        val cleanPts = simplifyOrthogonal(pts)
        val screws = listOf(
            Pt(first.outer + 6f, first.top + 6f),
            Pt(first.inner - 6f, first.top + 6f),
            Pt(last.outer + 6f, last.bottom - 6f),
            Pt(last.inner - 6f, last.bottom - 6f)
        )
        return buildRoundedPolygonPath(cleanPts, cornerPx) to screws
    }

    private fun buildRightShellPolygon(rows: List<RowSpan>, cornerPx: Float): Pair<Path, List<Pt>> {
        val pts = mutableListOf<Pt>()
        val first = rows.first()
        val last = rows.last()
        // Top edge inner -> outer
        pts.add(Pt(first.inner, first.top))
        pts.add(Pt(first.outer, first.top))
        // Outer edge top -> bottom (cleanly wraps p, l, Backspace, Enter, and bottom > arrow!)
        for (i in 0 until rows.size - 1) {
            val curr = rows[i]
            val next = rows[i + 1]
            val stepY = (curr.bottom + next.top) * 0.5f
            if (abs(curr.outer - next.outer) > 0.8f) {
                pts.add(Pt(curr.outer, stepY))
                pts.add(Pt(next.outer, stepY))
            }
        }
        // Bottom edge outer -> inner
        pts.add(Pt(last.outer, last.bottom))
        pts.add(Pt(last.inner, last.bottom))
        // Inner staircase edge bottom -> top
        for (i in rows.size - 1 downTo 1) {
            val curr = rows[i]
            val prev = rows[i - 1]
            val stepY = (curr.top + prev.bottom) * 0.5f
            if (abs(curr.inner - prev.inner) > 0.8f) {
                pts.add(Pt(curr.inner, stepY))
                pts.add(Pt(prev.inner, stepY))
            }
        }
        val cleanPts = simplifyOrthogonal(pts)
        val screws = listOf(
            Pt(first.inner + 6f, first.top + 6f),
            Pt(first.outer - 6f, first.top + 6f),
            Pt(last.inner + 6f, last.bottom - 6f),
            Pt(last.outer - 6f, last.bottom - 6f)
        )
        return buildRoundedPolygonPath(cleanPts, cornerPx) to screws
    }

    private fun computeOuterSnap(values: List<Float>, isMin: Boolean): Float {
        if (values.isEmpty()) return 0f
        return if (isMin) values.minOrNull() ?: 0f else values.maxOrNull() ?: 0f
    }

    private var cachedShellKbId: Int = 0
    private var cachedShellSig: Int = 0
    private var cachedShellGeom: ShellGeometry? = null
    @Volatile private var liveLeftBounds: RectF? = null
    @Volatile private var liveRightBounds: RectF? = null
    @Volatile private var liveLeftRows: List<FloatArray> = emptyList()  // [top, bottom, outerX] in KeyboardView local coords
    @Volatile private var liveRightRows: List<FloatArray> = emptyList() // [top, bottom, outerX] in KeyboardView local coords
    private var cachedLeftFillBmp: Bitmap? = null
    private var cachedRightFillBmp: Bitmap? = null
    private var cachedLeftFillSig: Int = 0
    private var cachedRightFillSig: Int = 0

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
        sig = sig * 31 + (if (cfg.splitDuplicateY) 16 else 0)
        sig = sig * 31 + (cfg.splitSpacebarStickOutDp * 10f).toInt()
        sig = sig * 31 + (cfg.splitSideMarginDp * 10f).toInt()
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

        val padPx = (cfg.splitShellPaddingDp * density).coerceIn(1f * density, 12f * density)
        val depthPx = (cfg.splitShellDepthDp * density).coerceIn(0f, 12f * density)
        val rimHalf = (cfg.splitShellRimWidthDp * density) * 0.5f
        val safeX = (rimHalf + 0.6f * density).coerceAtLeast(0.8f)
        val safeTop = (rimHalf + 0.6f * density).coerceAtLeast(0.8f)
        val maxOccX = (occW - safeX).coerceAtLeast(safeX + 20f)
        val maxOccY = (keyboard.mOccupiedHeight + 4f * density).coerceAtLeast(safeTop + 20f)

        // Helper: find the TRUE split gap between left & right keys in a row (even when Left 'Y' pushes past midX!)
        fun partitionRowByGap(rk: List<Key>): Pair<List<Key>, List<Key>>? {
            if (rk.size < 2) return null
            val sorted = rk.sortedBy { it.drawX }
            var bestIdx = -1
            var bestGap = -1f
            for (i in 0 until sorted.size - 1) {
                val leftEnd = (sorted[i].drawX + sorted[i].drawWidth).toFloat()
                val rightStart = sorted[i + 1].drawX.toFloat()
                val gapCenter = (leftEnd + rightStart) * 0.5f
                if (gapCenter in (occW * 0.28f)..(occW * 0.72f)) {
                    val gapW = rightStart - leftEnd
                    if (gapW > bestGap) {
                        bestGap = gapW
                        bestIdx = i
                    }
                }
            }
            if (bestIdx < 0 || bestGap < 1.5f * density) return null
            return sorted.subList(0, bestIdx + 1) to sorted.subList(bestIdx + 1, sorted.size)
        }

        val tol = 3f * density
        var hasCenterGap = keyboard.mId.mIsSplitLayout
        var gapSum = 0f
        var gapCount = 0
        var unsplitBottomY = Float.MAX_VALUE
        val rowPartitions = HashMap<Int, Pair<List<Key>, List<Key>>?>()

        for ((rowIdx, entry) in sortedBuckets.withIndex()) {
            val rk = entry.value
            val rowTop = rk.minOf { it.y }.toFloat()
            val part = partitionRowByGap(rk)
            rowPartitions[rowIdx] = part
            if (part != null) {
                val lMax = part.first.maxOf { it.drawX + it.drawWidth }.toFloat()
                val rMin = part.second.minOf { it.drawX }.toFloat()
                hasCenterGap = true
                gapSum += (rMin - lMax)
                gapCount++
            } else if (rowIdx > 0 && rowTop < unsplitBottomY) {
                unsplitBottomY = rowTop
            }
        }
        if (!hasCenterGap) return null

        val avgGap = if (gapCount > 0) gapSum / gapCount else (16f * density)
        val virtualHalfGap = (avgGap * 0.42f).coerceIn(5f * density, 14f * density)

        val leftRowsRaw = mutableListOf<RowSpan>()
        val rightRowsRaw = mutableListOf<RowSpan>()
        val leftKeys = mutableListOf<Key>()
        val rightKeys = mutableListOf<Key>()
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
            val part = rowPartitions[rowIdx]
            if (isTopNumberRow && !cfg.splitShellIncludeNumbers) {
                continue
            }

            val rTop = (rTopRaw - if (leftRowsRaw.isEmpty()) padPx else padPx * 0.55f).coerceAtLeast(safeTop)
            val rBot = (rBotRaw + if (isUnsplitBottom || rowIdx == sortedBuckets.lastIndex) padPx else padPx * 0.55f)
                .coerceAtMost(maxOccY).coerceAtLeast(rTop + 8f * density)

            val lKeys: List<Key>
            val rKeys: List<Key>
            val lOuter: Float
            val lInner: Float
            val rInner: Float
            val rOuter: Float
            val rowHadCenterCross: Boolean

            if (part != null) {
                rowHadCenterCross = false
                lKeys = part.first
                rKeys = part.second
                lOuter = lKeys.minOf { it.drawX }.toFloat()
                lInner = lKeys.maxOf { it.drawX + it.drawWidth }.toFloat()
                rInner = rKeys.minOf { it.drawX }.toFloat()
                rOuter = rKeys.maxOf { it.drawX + it.drawWidth }.toFloat()
            } else {
                // Fallback for unsplit row when user explicitly enabled wrapping it
                val tmpL = mutableListOf<Key>()
                val tmpR = mutableListOf<Key>()
                var lo = Float.MAX_VALUE
                var li = 0f
                var ri = Float.MAX_VALUE
                var ro = 0f
                var cross = false
                for (k in rk) {
                    val kl = k.drawX.toFloat()
                    val kr = (k.drawX + k.drawWidth).toFloat()
                    if (kl < midX - tol && kr > midX + tol) {
                        cross = true
                        lo = min(lo, kl)
                        li = maxOf(li, midX - virtualHalfGap)
                        ri = min(ri, midX + virtualHalfGap)
                        ro = maxOf(ro, kr)
                    } else if ((kl + kr) * 0.5f < midX) {
                        tmpL.add(k); lo = min(lo, kl); li = maxOf(li, kr)
                    } else {
                        tmpR.add(k); ri = min(ri, kl); ro = maxOf(ro, kr)
                    }
                }
                rowHadCenterCross = cross
                lKeys = tmpL; rKeys = tmpR
                lOuter = lo; lInner = li; rInner = ri; rOuter = ro
            }

            if (lOuter < Float.MAX_VALUE && lInner > lOuter) {
                // Dynamic safe inner clamp: NEVER slices through Left 'Y' — leaves real breathing gap to Right half!
                val maxAllowedLeftInner = if (rInner < Float.MAX_VALUE && !rowHadCenterCross) {
                    val midGap = (lInner + rInner) * 0.5f
                    (midGap - 1.5f * density).coerceAtLeast(lInner + 0.8f * density)
                } else lInner
                val outerClamped = (lOuter - padPx).coerceAtLeast(safeX)
                val innerClamped = (if (rowHadCenterCross) lInner else min(lInner + padPx, maxAllowedLeftInner))
                    .coerceAtLeast(outerClamped + 10f)
                leftRowsRaw.add(RowSpan(rTop, rBot, outerClamped, innerClamped))
                leftKeys.addAll(lKeys)
            }
            if (rOuter > 0f && rInner < rOuter) {
                val minAllowedRightInner = if (lInner > 0f && !rowHadCenterCross) {
                    val midGap = (lInner + rInner) * 0.5f
                    (midGap + 1.5f * density).coerceAtMost(rInner - 0.8f * density)
                } else rInner
                val outerClamped = (rOuter + padPx).coerceAtMost(maxOccX)
                val innerClamped = (if (rowHadCenterCross) rInner else maxOf(rInner - padPx, minAllowedRightInner))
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
            it.copy(outer = if (abs(it.outer - rOuterMax) < 2.2f * density) rOuterMax else it.outer)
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

        liveLeftBounds = RectF(lb)
        liveRightBounds = RectF(rb)
        liveLeftRows = leftRows.map { floatArrayOf(it.top + padTop, it.bottom + padTop, it.outer + padLeft) }
        liveRightRows = rightRows.map { floatArrayOf(it.top + padTop, it.bottom + padTop, it.outer + padLeft) }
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

    @JvmStatic
    fun drawUnderKeys(
        canvas: Canvas,
        keyboard: Keyboard?,
        padLeft: Int,
        padTop: Int,
        context: Context,
        viewForAnim: View? = null
    ) {
        if (keyboard == null || !keyboard.mId.mIsSplitLayout) return
        val cfg = StudioConfigStore.get(context)
        if (!cfg.splitShellEnabled || cfg.splitShellStyle == "off") return
        val density = context.resources.displayMetrics.density
        val geom = computeGeometry(keyboard, padLeft, padTop, cfg, density) ?: return

        val leftAccent = cfg.splitShellLeftColor
        val rightAccent = if (cfg.splitShellSyncColors) cfg.splitShellLeftColor else cfg.splitShellRightColor

        val tapElapsed = SystemClock.uptimeMillis() - lastTapMs
        val pulseActive = cfg.splitShellTapPulse && tapElapsed in 0..180L
        val pulseAmt = if (pulseActive) (1f - tapElapsed / 180f).let { it * it } else 0f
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
        // When the full-width unclipped StudioDeckOverlay is active, draw side accessories there so they
        // attach to the exact outer block border and extend OUTWARD into the empty screen-edge space!
        if (!(StudioLiveMetrics.isOverlayActive && !StudioLiveMetrics.isOneHandedMode)) {
            val fullW = (viewForAnim?.width?.toFloat() ?: 0f).let { if (it > 1f) it else (keyboard.mOccupiedWidth.toFloat() + padLeft * 2f) }
            drawEdgeAccessories(canvas, geom.leftBounds, liveLeftRows, isLeft = true, cfg = cfg, occW = fullW, density = density, minX = 0f)
            drawEdgeAccessories(canvas, geom.rightBounds, liveRightRows, isLeft = false, cfg = cfg, occW = fullW, density = density, minX = 0f)
        }
    }

    /**
     * Draws split-block side hardware accessories on the FULL-WIDTH unclipped StudioDeckOverlay canvas
     * translated by exact KeyboardView window (kbLeftOffsetX, kbTopOffsetY). Accessories attach flush to
     * the real stepped outer border and project OUTWARD into the open screen-edge space!
     */
    @JvmStatic
    fun drawEdgeAccessoriesOverlay(
        canvas: Canvas,
        context: Context,
        cfg: StudioDesignConfig,
        kbLeftOffsetX: Float,
        kbTopOffsetY: Float
    ) {
        if (!cfg.splitShellEnabled || cfg.splitShellStyle == "off" || cfg.edgeAccessoryStyle == "none") return
        val lb = liveLeftBounds ?: return
        val rb = liveRightBounds ?: return
        val density = context.resources.displayMetrics.density
        val fullMinX = -kbLeftOffsetX
        val fullMaxX = canvas.width - kbLeftOffsetX
        canvas.save()
        canvas.translate(kbLeftOffsetX, kbTopOffsetY)
        drawEdgeAccessories(canvas, lb, liveLeftRows, isLeft = true, cfg = cfg, occW = fullMaxX, density = density, minX = fullMinX)
        drawEdgeAccessories(canvas, rb, liveRightRows, isLeft = false, cfg = cfg, occW = fullMaxX, density = density, minX = fullMinX)
        canvas.restore()
    }

    private fun outerEdgeXAtY(rows: List<FloatArray>, y: Float, fallback: Float): Float {
        if (rows.isEmpty()) return fallback
        var best = fallback
        var bestDist = Float.MAX_VALUE
        for (r in rows) {
            if (y >= r[0] - 2f && y <= r[1] + 2f) return r[2]
            val cy = (r[0] + r[1]) * 0.5f
            val d = abs(y - cy)
            if (d < bestDist) {
                bestDist = d
                best = r[2]
            }
        }
        return best
    }

    /**
     * Physical outer-margin hardware accessories (USB glow bars, side cables, metal mounting brackets,
     * cooling vents, dual USB-C ports, status LEDs, cyber rails) — uses comfortable side space
     * WITHOUT jamming keys against the phone bezels!
     */
    private fun drawEdgeAccessories(
        canvas: Canvas,
        bounds: RectF,
        rows: List<FloatArray>,
        isLeft: Boolean,
        cfg: StudioDesignConfig,
        occW: Float,
        density: Float,
        minX: Float
    ) {
        val style = cfg.edgeAccessoryStyle
        if (style == "none") return
        val col = cfg.edgeAccessoryColor
        val glow = cfg.edgeAccessoryGlow.coerceIn(0f, 1f)
        val safeEdgePad = 1.5f * density
        val midY = bounds.centerY()
        val edgeX = outerEdgeXAtY(rows, midY, if (isLeft) bounds.left else bounds.right)
        val outDir = if (isLeft) -1f else 1f
        val rawAvail = if (isLeft) (edgeX - (minX + safeEdgePad)) else ((occW - safeEdgePad) - edgeX)
        val avail = rawAvail.coerceAtLeast(6f * density)
        paint.shader = null
        when (style) {
            "plug_stub" -> {
                // Chunky USB/audio plug attached cleanly to the OUTSIDE of the split block border!
                // Projects outward away from the solid block into the open side space between block and phone edge.
                val py = bounds.bottom - bounds.height() * 0.28f
                val wallX = outerEdgeXAtY(rows, py, edgeX)
                val rowAvail = (if (isLeft) (wallX - (minX + safeEdgePad)) else ((occW - safeEdgePad) - wallX)).coerceAtLeast(5f * density)
                val neckW = min(rowAvail * 0.14f, 2.2f * density).coerceAtLeast(1.0f * density)
                val prongLen = min(rowAvail * 0.30f, 5.2f * density).coerceAtLeast(2.2f * density)
                val pw = (rowAvail - neckW - prongLen - 0.5f * density).coerceIn(4.8f * density, 11.2f * density)
                val ph = 11.8f * density
                val neckL = if (isLeft) wallX - neckW else wallX
                val neckR = if (isLeft) wallX else wallX + neckW
                val px = if (isLeft) neckL - pw else neckR
                val prongX = if (isLeft) (px - prongLen).coerceAtLeast(minX + safeEdgePad) else (px + pw).coerceAtMost(occW - safeEdgePad - prongLen)

                paint.style = Paint.Style.FILL
                if (glow > 0.04f) {
                    paint.color = withAlpha(col, 0.36f * glow)
                    canvas.drawRoundRect(
                        (px - 2.5f * density).coerceAtLeast(minX + 0.5f * density),
                        py - ph * 0.5f - 2.5f * density,
                        (px + pw + 2.5f * density).coerceAtMost(occW - 0.5f * density),
                        py + ph * 0.5f + 2.5f * density,
                        4f * density, 4f * density, paint
                    )
                }
                paint.color = 0xFF334155.toInt()
                canvas.drawRect(neckL, py - ph * 0.28f, neckR, py + ph * 0.28f, paint)
                paint.color = 0xFF1E293B.toInt()
                canvas.drawRoundRect(px, py - ph * 0.5f, px + pw, py + ph * 0.5f, 2.2f * density, 2.2f * density, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 0.9f * density
                paint.color = 0xBB94A3B8.toInt()
                canvas.drawRoundRect(px, py - ph * 0.5f, px + pw, py + ph * 0.5f, 2.2f * density, 2.2f * density, paint)
                paint.style = Paint.Style.FILL
                paint.color = withAlpha(col, 0.98f)
                canvas.drawRect(px + pw * 0.28f, py - ph * 0.5f + 1.6f * density, px + pw * 0.62f, py + ph * 0.5f - 1.6f * density, paint)
                paint.color = 0xFFE2E8F0.toInt()
                canvas.drawRoundRect(prongX, py - 3.2f * density, prongX + prongLen, py - 1.2f * density, 1f * density, 1f * density, paint)
                canvas.drawRoundRect(prongX, py + 1.2f * density, prongX + prongLen, py + 3.2f * density, 1f * density, 1f * density, paint)
            }
            "usb_glow_bars" -> {
                val barW = min(avail * 0.55f, 3.6f * density).coerceAtLeast(1.8f * density)
                val barH = bounds.height() * 0.42f
                val bx = if (isLeft) edgeX - barW - 1.2f * density else edgeX + 1.2f * density
                boundsTmp.set(bx, midY - barH * 0.5f, bx + barW, midY + barH * 0.5f)
                // Glow halo
                if (glow > 0.04f) {
                    paint.style = Paint.Style.FILL
                    paint.color = withAlpha(col, 0.28f * glow)
                    canvas.drawRoundRect(
                        boundsTmp.left - 3f * density, boundsTmp.top - 3f * density,
                        boundsTmp.right + 3f * density, boundsTmp.bottom + 3f * density,
                        barW, barW, paint
                    )
                }
                // Dark anodized housing
                paint.color = 0xFF141820.toInt()
                canvas.drawRoundRect(boundsTmp, barW, barW, paint)
                // Inner glowing diffuser core
                paint.color = withAlpha(col, 0.92f)
                canvas.drawRoundRect(
                    boundsTmp.left + 0.7f * density, boundsTmp.top + 3f * density,
                    boundsTmp.right - 0.7f * density, boundsTmp.bottom - 3f * density,
                    barW, barW, paint
                )
            }
            "status_leds" -> {
                val ledColors = intArrayOf(0xFF22C55E.toInt(), col, 0xFF38BDF8.toInt())
                val r = min(avail * 0.28f, 2.2f * density).coerceAtLeast(1.3f * density)
                val lx = edgeX + outDir * (r + 2.0f * density)
                val step = 12f * density
                for (i in 0..2) {
                    val ly = midY + (i - 1) * step
                    paint.style = Paint.Style.FILL
                    paint.color = 0xEE0F131A.toInt()
                    canvas.drawCircle(lx, ly, r * 1.45f, paint)
                    if (glow > 0.05f) {
                        paint.color = withAlpha(ledColors[i], 0.36f * glow)
                        canvas.drawCircle(lx, ly, r * 2.5f, paint)
                    }
                    paint.color = withAlpha(ledColors[i], 0.96f)
                    canvas.drawCircle(lx, ly, r, paint)
                }
            }
            "metal_brackets" -> {
                val bw = min(avail * 0.72f, 6.5f * density).coerceAtLeast(2.5f * density)
                val bh = 22f * density
                for (frac in floatArrayOf(0.24f, 0.76f)) {
                    val cy = bounds.top + bounds.height() * frac
                    val bx = if (isLeft) edgeX - bw else edgeX
                    boundsTmp.set(bx, cy - bh * 0.5f, bx + bw, cy + bh * 0.5f)
                    paint.style = Paint.Style.FILL
                    paint.color = 0xFF334155.toInt()
                    canvas.drawRoundRect(boundsTmp, 2.5f * density, 2.5f * density, paint)
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 0.85f * density
                    paint.color = withAlpha(lighten(col, 0.25f), 0.78f)
                    canvas.drawRoundRect(boundsTmp, 2.5f * density, 2.5f * density, paint)
                    paint.style = Paint.Style.FILL
                    paint.color = 0xFFCBD5E1.toInt()
                    canvas.drawCircle(boundsTmp.centerX(), cy - bh * 0.24f, 1.15f * density, paint)
                    canvas.drawCircle(boundsTmp.centerX(), cy + bh * 0.24f, 1.15f * density, paint)
                }
            }
            "dual_usb_ports" -> {
                val pw = min(avail * 0.75f, 5.5f * density).coerceAtLeast(2.4f * density)
                val ph = 18f * density
                for (offset in floatArrayOf(-14f * density, 14f * density)) {
                    val cy = bounds.top + bounds.height() * 0.30f + offset
                    val px = if (isLeft) edgeX - pw else edgeX
                    boundsTmp.set(px, cy - ph * 0.5f, px + pw, cy + ph * 0.5f)
                    paint.style = Paint.Style.FILL
                    paint.color = 0xFF0A0D12.toInt()
                    canvas.drawRoundRect(boundsTmp, 2f * density, 2f * density, paint)
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 0.9f * density
                    paint.color = withAlpha(col, 0.80f)
                    canvas.drawRoundRect(boundsTmp, 2f * density, 2f * density, paint)
                    paint.style = Paint.Style.FILL
                    paint.color = 0xFF94A3B8.toInt()
                    canvas.drawRect(boundsTmp.centerX() - 0.8f * density, cy - ph * 0.3f, boundsTmp.centerX() + 0.8f * density, cy + ph * 0.3f, paint)
                }
            }
            "vent_grilles" -> {
                val vw = min(avail * 0.85f, 11.0f * density).coerceAtLeast(5.5f * density)
                val startY = bounds.top + bounds.height() * 0.14f
                val endY = bounds.top + bounds.height() * 0.86f
                val bxLeft = if (isLeft) edgeX - vw - 1.5f * density else edgeX + 1.5f * density
                paint.style = Paint.Style.FILL
                paint.color = 0xEE0B0F17.toInt()
                canvas.drawRoundRect(bxLeft, startY, bxLeft + vw, endY, 2.8f * density, 2.8f * density, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 0.9f * density
                paint.color = 0xAA64748B.toInt()
                canvas.drawRoundRect(bxLeft, startY, bxLeft + vw, endY, 2.8f * density, 2.8f * density, paint)
                var y = startY + 5.0f * density
                paint.strokeWidth = 1.8f * density
                paint.strokeCap = Paint.Cap.ROUND
                while (y < endY - 3.5f * density) {
                    paint.color = withAlpha(col, 0.45f * (0.35f + 0.65f * glow))
                    canvas.drawLine(bxLeft + 1.8f * density, y + 0.8f * density, bxLeft + vw - 1.8f * density, y - 1.2f * density, paint)
                    paint.color = 0xFF020408.toInt()
                    canvas.drawLine(bxLeft + 1.8f * density, y, bxLeft + vw - 1.8f * density, y - 2.0f * density, paint)
                    y += 5.2f * density
                }
            }
            "side_cables" -> {
                val cx = edgeX + outDir * min(avail * 0.65f, 5.5f * density)
                val yTop = bounds.top + bounds.height() * 0.14f
                val yBot = bounds.top + bounds.height() * 0.86f
                highlightPath.reset()
                highlightPath.moveTo(edgeX, yTop)
                highlightPath.cubicTo(cx + outDir * 2f * density, yTop + 12f * density, cx, yBot - 12f * density, edgeX, yBot)
                paint.style = Paint.Style.STROKE
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeWidth = 3.2f * density
                paint.color = 0xAA05070B.toInt()
                canvas.drawPath(highlightPath, paint)
                paint.strokeWidth = 2.0f * density
                paint.color = withAlpha(col, 0.94f)
                canvas.drawPath(highlightPath, paint)
            }
            "cyber_rails" -> {
                val rx = edgeX + outDir * min(avail * 0.48f, 3.2f * density)
                val y1 = bounds.top + 12f * density
                val y2 = bounds.bottom - 12f * density
                paint.style = Paint.Style.STROKE
                paint.strokeCap = Paint.Cap.ROUND
                if (glow > 0.04f) {
                    paint.strokeWidth = 4.2f * density
                    paint.color = withAlpha(col, 0.28f * glow)
                    canvas.drawLine(rx, y1, rx, y2, paint)
                }
                paint.strokeWidth = 1.4f * density
                paint.color = withAlpha(col, 0.96f)
                canvas.drawLine(rx, y1, rx, y2, paint)
                paint.strokeWidth = 0.7f * density
                paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.72f)
                canvas.drawLine(rx, y1 + 8f * density, rx, y2 - 8f * density, paint)
            }
        }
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

        // 3. True Multi-Layer 3D CNC Extruded Casing Wall (physical desk-resting block height!)
        if (depthPx > 0.5f) {
            val layers = (depthPx / (1.8f * density)).toInt().coerceIn(2, 6)
            paint.style = Paint.Style.FILL
            paint.shader = null
            for (step in layers downTo 1) {
                val frac = step.toFloat() / layers.toFloat()
                val dy = depthPx * frac
                val dxShift = if (isLeft) -depthPx * 0.10f * frac else depthPx * 0.10f * frac
                depthMatrix.setTranslate(dxShift, dy)
                shellPath.transform(depthMatrix, depthPath)
                paint.color = darken(bodyBase, 0.68f - frac * 0.36f)
                canvas.drawPath(depthPath, paint)
            }
            // Crisp lower chamfer highlight edge along the bottom face of the 3D block
            depthMatrix.setTranslate(if (isLeft) -depthPx * 0.10f else depthPx * 0.10f, depthPx)
            shellPath.transform(depthMatrix, depthPath)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.1f * density
            paint.color = withAlpha(accent, (0.42f + tapPulse * 0.25f) * (0.45f + 0.55f * glowStrength.coerceAtMost(1f)))
            canvas.drawPath(depthPath, paint)
        }

        // 4. Sculpted Solid Top Deck Plate (with material texture!)
        val opacity = cfg.splitShellOpacity.coerceIn(0.20f, 1.0f)
        canvas.save()
        canvas.clipPath(shellPath)

        val mediaVer = StudioMediaStore.version.value
        val bw = bounds.width().toInt().coerceAtLeast(1)
        val bh = bounds.height().toInt().coerceAtLeast(1)
        var fillSig = ((bw * 31 + bh) * 31 + bounds.left.toInt()) * 31 + bounds.top.toInt()
        fillSig = fillSig * 31 + cfg.splitShellStyle.hashCode()
        fillSig = fillSig * 31 + bodyBase
        fillSig = fillSig * 31 + accent
        fillSig = fillSig * 31 + otherAccent
        fillSig = fillSig * 31 + (opacity * 100f).toInt()
        fillSig = fillSig * 31 + (if (cfg.splitShellRgbKeys) 1 else 0)
        fillSig = fillSig * 31 + (if (cfg.splitHalfBgEnabled) 1 else 0)
        fillSig = fillSig * 31 + cfg.splitHalfPhotoWrapMode.hashCode()
        fillSig = fillSig * 31 + (cfg.splitHalfBgBlur * 10f).toInt()
        fillSig = fillSig * 31 + (cfg.splitHalfBgOpacity * 100f).toInt()
        fillSig = fillSig * 31 + (cfg.splitHalfBgDimAlpha * 100f).toInt()
        fillSig = fillSig * 31 + mediaVer
        fillSig = fillSig * 31 + halfKeys.size

        val prevBmp = if (isLeft) cachedLeftFillBmp else cachedRightFillBmp
        val prevSig = if (isLeft) cachedLeftFillSig else cachedRightFillSig
        val cachedBmp = if (prevBmp != null && !prevBmp.isRecycled && prevSig == fillSig && prevBmp.width == bw && prevBmp.height == bh) {
            prevBmp
        } else {
            prevBmp?.recycle()
            val newBmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            val offCanvas = Canvas(newBmp)
            offCanvas.translate(-bounds.left, -bounds.top)
        when (cfg.splitShellStyle) {
            "photo_fill" -> {
                val bmp = StudioMediaStore.getSplitHalfBitmap(context, isLeft, cfg.splitHalfBgBlur)
                if (bmp != null) {
                    StudioMediaStore.computeCenterCropRect(bmp.width, bmp.height, bounds.width(), bounds.height(), srcRect)
                    paint.shader = null
                    paint.style = Paint.Style.FILL
                    paint.isFilterBitmap = true
                    paint.alpha = (opacity * 255f).toInt().coerceIn(45, 255)
                    offCanvas.drawBitmap(bmp, srcRect, bounds, paint)
                    paint.alpha = 255
                    if (cfg.splitHalfBgDimAlpha > 0.01f) {
                        paint.color = withAlpha(0xFF000000.toInt(), cfg.splitHalfBgDimAlpha)
                        offCanvas.drawRect(bounds, paint)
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
                offCanvas.drawRect(bounds, paint)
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
                    offCanvas.drawLine(bounds.left, gy, bounds.right, gy, paint)
                    gy += 2.2f * density
                    rowIdx++
                }
            }
            "carbon_weave" -> {
                paint.style = Paint.Style.FILL
                paint.color = withAlpha(darken(bodyBase, 0.55f), opacity)
                offCanvas.drawRect(bounds, paint)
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
                    offCanvas.drawLine(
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
                offCanvas.drawRect(bounds, paint)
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
                    offCanvas.drawLine(bounds.left, wy, bounds.right, wy + (if (wIdx % 2 == 0) 1.8f else -1.5f) * density, paint)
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
                offCanvas.drawRect(bounds, paint)
                paint.shader = null
            }
            "neon_rim" -> {
                paint.style = Paint.Style.FILL
                paint.color = withAlpha(0xFF050810.toInt(), (opacity * 0.42f).coerceIn(0.12f, 0.52f))
                offCanvas.drawRect(bounds, paint)
            }
            else -> { // "smoked_acrylic"
                paint.style = Paint.Style.FILL
                paint.shader = LinearGradient(
                    bounds.left, bounds.top, bounds.right, bounds.bottom,
                    withAlpha(darken(bodyBase, 0.90f), opacity * 0.86f),
                    withAlpha(darken(bodyBase, 0.52f), opacity * 0.94f),
                    Shader.TileMode.CLAMP
                )
                offCanvas.drawRect(bounds, paint)
                paint.shader = null
            }
        }

        // True Split-Block Vinyl Wrap: clip Left/Right custom photo strictly to THIS stepped block body!
        if (cfg.splitShellStyle != "photo_fill" && cfg.splitHalfBgEnabled && cfg.splitHalfPhotoWrapMode == "block_wrap") {
            val wrapBmp = StudioMediaStore.getSplitHalfBitmap(context, isLeft, cfg.splitHalfBgBlur)
            if (wrapBmp != null) {
                StudioMediaStore.computeCenterCropRect(wrapBmp.width, wrapBmp.height, bounds.width(), bounds.height(), srcRect)
                paint.shader = null
                paint.style = Paint.Style.FILL
                paint.isFilterBitmap = true
                paint.alpha = (cfg.splitHalfBgOpacity.coerceIn(0.15f, 1.0f) * 255f).toInt()
                offCanvas.drawBitmap(wrapBmp, srcRect, bounds, paint)
                paint.alpha = 255
                if (cfg.splitHalfBgDimAlpha > 0.01f) {
                    paint.color = withAlpha(0xFF000000.toInt(), cfg.splitHalfBgDimAlpha)
                    offCanvas.drawRect(bounds, paint)
                }
            }
        }

        // Recessed inner tray floor shadow so sculpted 3D keycaps look seated INSIDE the block!
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4.5f * density
        paint.color = withAlpha(0xFF000000.toInt(), 0.26f)
        offCanvas.drawPath(shellPath, paint)

        // Top subtle surface sheen (makes flat deck feel molded/anodized instead of flat rectangle)
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(
            bounds.left, bounds.top, bounds.left, bounds.top + bounds.height() * 0.34f,
            withAlpha(0xFFFFFFFF.toInt(), 0.09f),
            withAlpha(0xFFFFFFFF.toInt(), 0f),
            Shader.TileMode.CLAMP
        )
        offCanvas.drawRect(bounds, paint)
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
                    withAlpha(keyGlowCol, 0.34f),
                    withAlpha(keyGlowCol, 0f),
                    Shader.TileMode.CLAMP
                )
                offCanvas.drawCircle(kx, ky, rad, paint)
            }
            paint.shader = null
        }
            if (isLeft) {
                cachedLeftFillBmp = newBmp
                cachedLeftFillSig = fillSig
            } else {
                cachedRightFillBmp = newBmp
                cachedRightFillSig = fillSig
            }
            newBmp
        }
        paint.shader = null
        paint.alpha = 255
        canvas.drawBitmap(cachedBmp, bounds.left, bounds.top, paint)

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
