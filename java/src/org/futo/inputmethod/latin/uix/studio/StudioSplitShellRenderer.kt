package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import org.futo.inputmethod.keyboard.Key
import org.futo.inputmethod.keyboard.Keyboard
import org.futo.inputmethod.latin.common.Constants

/**
 * Renders 3D sculpted, stepped split keyboard shells underneath the keys:
 * - Builds exact row-hugging rounded polygon paths (via Path.Op.UNION) so the inner and outer
 *   edges follow the real staggered outline of your keys instead of a boring straight line!
 * - Realistic multi-pass AMOLED underglow (separate left/right colors or synced)
 * - 3D beveled side wall extrusion giving true raised height off the screen
 * - Shell fills: smoked acrylic, matte obsidian 3D, hollow neon rim, or custom Left/Right photo
 *   clipped directly to the stepped sculpted outline!
 * - Optional corner hex screws & live tap-reactive glow pulse
 * - Optional crisp visual split seam right down the center of the spacebar
 */
object StudioSplitShellRenderer {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val srcRect = Rect()
    private val tmpPath = Path()
    private val depthMatrix = Matrix()
    private val depthPath = Path()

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

    /**
     * Builds the left and right sculpted row-hugging shell paths from actual keyboard keys.
     * Returns null when the keyboard isn't wide enough / isn't a split layout.
     */
    data class ShellGeometry(
        val leftPath: Path,
        val rightPath: Path,
        val leftBounds: RectF,
        val rightBounds: RectF,
        val leftCorners: List<Pair<Float, Float>>,
        val rightCorners: List<Pair<Float, Float>>,
        val gapCenterY: Float,
        val leftInnerX: Float,
        val rightInnerX: Float
    )

    private fun buildHalfPath(
        rows: Map<Int, MutableList<Key>>,
        padPx: Float,
        cornerPx: Float
    ): Pair<Path, List<Pair<Float, Float>>>? {
        if (rows.isEmpty()) return null
        val union = Path()
        val sortedRows = rows.entries.sortedBy { it.key }
        var first = true
        val corners = mutableListOf<Pair<Float, Float>>()

        for ((idx, entry) in sortedRows.withIndex()) {
            val rk = entry.value
            if (rk.isEmpty()) continue
            var minX = Float.MAX_VALUE
            var maxX = -Float.MAX_VALUE
            var minY = Float.MAX_VALUE
            var maxY = -Float.MAX_VALUE
            for (k in rk) {
                val kl = k.drawX.toFloat()
                val kr = (k.drawX + k.drawWidth).toFloat()
                val kt = k.y.toFloat()
                val kb = (k.y + k.height).toFloat()
                if (kl < minX) minX = kl
                if (kr > maxX) maxX = kr
                if (kt < minY) minY = kt
                if (kb > maxY) maxY = kb
            }
            // Slight overlap vertically by +2dp so neighboring staggered rows fuse into one seamless shell
            val vOverlap = padPx * 0.55f
            rect.set(minX - padPx, minY - (if (idx == 0) padPx else vOverlap), maxX + padPx, maxY + (if (idx == sortedRows.lastIndex) padPx else vOverlap))
            tmpPath.reset()
            tmpPath.addRoundRect(rect, cornerPx, cornerPx, Path.Direction.CW)
            if (first) {
                union.set(tmpPath)
                first = false
            } else {
                union.op(tmpPath, Path.Op.UNION)
            }
            if (idx == 0) {
                corners.add(rect.left + cornerPx * 0.55f to rect.top + cornerPx * 0.55f)
                corners.add(rect.right - cornerPx * 0.55f to rect.top + cornerPx * 0.55f)
            }
            if (idx == sortedRows.lastIndex) {
                corners.add(rect.left + cornerPx * 0.55f to rect.bottom - cornerPx * 0.55f)
                corners.add(rect.right - cornerPx * 0.55f to rect.bottom - cornerPx * 0.55f)
            }
        }
        return if (first) null else (union to corners)
    }

    fun computeGeometry(
        keyboard: Keyboard,
        padLeft: Int,
        padTop: Int,
        cfg: StudioDesignConfig,
        density: Float
    ): ShellGeometry? {
        val midX = keyboard.mOccupiedWidth * 0.5f
        if (midX <= 0f) return null
        val keys = keyboard.sortedKeys
        val spaceRowBuckets = HashSet<Int>()
        for (k in keys) {
            if (k.code == Constants.CODE_SPACE && k.width > keyboard.mOccupiedWidth * 0.24f) {
                spaceRowBuckets.add((k.y / 8) * 8)
            }
        }
        val leftRows = HashMap<Int, MutableList<Key>>()
        val rightRows = HashMap<Int, MutableList<Key>>()
        val tol = 4f * density
        var hasCenterGap = keyboard.mId.mIsSplitLayout

        for (k in keys) {
            val rb = (k.y / 8) * 8
            if (rb in spaceRowBuckets) continue
            // Skip oversized single-span keys crossing center
            if (k.x < midX - tol && k.x + k.width > midX + tol) continue
            // Check whether arrow row is evenly split (2 left, 2 right)
            val cx = k.x + k.width * 0.5f
            if (cx < midX) {
                leftRows.getOrPut(rb) { mutableListOf() }.add(k)
            } else {
                rightRows.getOrPut(rb) { mutableListOf() }.add(k)
            }
            if (!hasCenterGap && k.x + k.width < midX - 5f * density) {
                hasCenterGap = true
            }
        }
        if (!hasCenterGap || leftRows.isEmpty() || rightRows.isEmpty()) return null

        val padPx = cfg.splitShellPaddingDp * density
        val cornerPx = cfg.splitShellCornerDp * density
        val leftRes = buildHalfPath(leftRows, padPx, cornerPx) ?: return null
        val rightRes = buildHalfPath(rightRows, padPx, cornerPx) ?: return null

        val lb = RectF()
        val rb = RectF()
        leftRes.first.computeBounds(lb, true)
        rightRes.first.computeBounds(rb, true)

        leftRes.first.offset(padLeft.toFloat(), padTop.toFloat())
        rightRes.first.offset(padLeft.toFloat(), padTop.toFloat())
        lb.offset(padLeft.toFloat(), padTop.toFloat())
        rb.offset(padLeft.toFloat(), padTop.toFloat())

        val lc = leftRes.second.map { (x, y) -> (x + padLeft) to (y + padTop) }
        val rc = rightRes.second.map { (x, y) -> (x + padLeft) to (y + padTop) }

        val gapCenterY = (lb.centerY() + rb.centerY()) * 0.5f
        return ShellGeometry(leftRes.first, rightRes.first, lb, rb, lc, rc, gapCenterY, lb.right, rb.left)
    }

    @JvmStatic
    fun drawUnderKeys(
        canvas: Canvas,
        keyboard: Keyboard?,
        padLeft: Int,
        padTop: Int,
        context: Context,
        viewForAnim: android.view.View? = null
    ) {
        if (keyboard == null) return
        val cfg = StudioConfigStore.get(context)
        if (!cfg.splitShellEnabled || cfg.splitShellStyle == "off") return
        val density = context.resources.displayMetrics.density
        val geom = computeGeometry(keyboard, padLeft, padTop, cfg, density) ?: return

        val leftAccent = cfg.splitShellLeftColor
        val rightAccent = if (cfg.splitShellSyncColors) cfg.splitShellLeftColor else cfg.splitShellRightColor

        val now = SystemClock.uptimeMillis()
        val tapElapsed = (now - lastTapMs).coerceAtLeast(0L)
        val pulseActive = cfg.splitShellTapPulse && tapElapsed in 0..320L
        val pulseAmt = if (pulseActive) (1f - tapElapsed / 320f).let { it * it } else 0f
        if (pulseActive) {
            viewForAnim?.postInvalidateOnAnimation()
        }

        drawSingleShell(
            canvas, context, geom.leftPath, geom.leftBounds, geom.leftCorners,
            leftAccent, isLeft = true, cfg = cfg, density = density,
            tapPulse = if (lastTapLeft) pulseAmt else pulseAmt * 0.25f
        )
        drawSingleShell(
            canvas, context, geom.rightPath, geom.rightBounds, geom.rightCorners,
            rightAccent, isLeft = false, cfg = cfg, density = density,
            tapPulse = if (!lastTapLeft) pulseAmt else pulseAmt * 0.25f
        )
    }

    private fun drawSingleShell(
        canvas: Canvas,
        context: Context,
        shellPath: Path,
        bounds: RectF,
        corners: List<Pair<Float, Float>>,
        accent: Int,
        isLeft: Boolean,
        cfg: StudioDesignConfig,
        density: Float,
        tapPulse: Float
    ) {
        val depthPx = cfg.splitShellDepthDp * density
        val glowStrength = (cfg.splitShellUnderglow + tapPulse * 0.35f).coerceIn(0f, 1.35f)
        val spreadPx = cfg.splitShellGlowSpreadDp * density

        // 1. Multi-layer AMOLED Underglow radiating from underneath the raised 3D shell
        if (glowStrength > 0.02f) {
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeJoin = Paint.Join.ROUND
            paint.strokeCap = Paint.Cap.ROUND

            depthMatrix.setTranslate(0f, depthPx * 0.55f)
            shellPath.transform(depthMatrix, depthPath)

            val widths = floatArrayOf(spreadPx * 1.45f, spreadPx * 0.85f, spreadPx * 0.38f)
            val alphas = floatArrayOf(0.11f, 0.22f, 0.42f)
            for (i in widths.indices) {
                paint.strokeWidth = widths[i]
                paint.color = withAlpha(accent, alphas[i] * glowStrength)
                canvas.drawPath(depthPath, paint)
            }
        }

        // 2. 3D Extruded Beveled Lower Wall (makes each half physically pop off AMOLED black!)
        if (depthPx > 0.5f) {
            depthMatrix.setTranslate(0f, depthPx)
            shellPath.transform(depthMatrix, depthPath)
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(
                bounds.left, bounds.top, bounds.right, bounds.bottom + depthPx,
                darken(accent, 0.22f),
                0xF206080F.toInt(),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(depthPath, paint)
            paint.shader = null

            // Subtle colored rim along the very bottom of the 3D wall
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.2f * density
            paint.color = withAlpha(accent, 0.42f * glowStrength.coerceAtMost(1f))
            canvas.drawPath(depthPath, paint)
        }

        // 3. Sculpted Top Deck Fill
        val opacity = cfg.splitShellOpacity.coerceIn(0.15f, 1.0f)
        when (cfg.splitShellStyle) {
            "photo_fill" -> {
                val bmp = StudioMediaStore.getSplitHalfBitmap(context, isLeft, 0f)
                canvas.save()
                canvas.clipPath(shellPath)
                if (bmp != null) {
                    StudioMediaStore.computeCenterCropRect(bmp.width, bmp.height, bounds.width(), bounds.height(), srcRect)
                    paint.shader = null
                    paint.style = Paint.Style.FILL
                    paint.isFilterBitmap = true
                    paint.alpha = (opacity * 255f).toInt().coerceIn(30, 255)
                    canvas.drawBitmap(bmp, srcRect, bounds, paint)
                    paint.alpha = 255
                    if (cfg.splitHalfBgDimAlpha > 0.01f) {
                        paint.color = withAlpha(0xFF000000.toInt(), cfg.splitHalfBgDimAlpha)
                        canvas.drawRect(bounds, paint)
                    }
                } else {
                    paint.shader = LinearGradient(
                        bounds.left, bounds.top, bounds.left, bounds.bottom,
                        withAlpha(0xFF141E30.toInt(), opacity),
                        withAlpha(0xFF0A0F1A.toInt(), opacity),
                        Shader.TileMode.CLAMP
                    )
                    paint.style = Paint.Style.FILL
                    canvas.drawPath(shellPath, paint)
                    paint.shader = null
                }
                canvas.restore()
            }

            "obsidian_3d" -> {
                paint.style = Paint.Style.FILL
                paint.shader = LinearGradient(
                    bounds.left, bounds.top, bounds.left, bounds.bottom,
                    withAlpha(0xFF1B2028.toInt(), opacity),
                    withAlpha(0xFF0B0E14.toInt(), opacity),
                    Shader.TileMode.CLAMP
                )
                canvas.drawPath(shellPath, paint)
                paint.shader = null
            }

            "neon_rim" -> {
                paint.style = Paint.Style.FILL
                paint.color = withAlpha(0xFF060B16.toInt(), (opacity * 0.35f).coerceIn(0.08f, 0.45f))
                canvas.drawPath(shellPath, paint)
            }

            else -> { // "smoked_acrylic"
                paint.style = Paint.Style.FILL
                paint.shader = LinearGradient(
                    bounds.left, bounds.top, bounds.right, bounds.bottom,
                    withAlpha(darken(accent, 0.36f), opacity * 0.72f),
                    withAlpha(0xFF0B1220.toInt(), opacity * 0.85f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawPath(shellPath, paint)
                paint.shader = null
            }
        }

        // 4. Crisp outer luminous rim + thin white specular catch-light
        val rimW = cfg.splitShellRimWidthDp * density
        paint.style = Paint.Style.STROKE
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeWidth = rimW
        paint.color = withAlpha(accent, (0.78f + tapPulse * 0.22f).coerceIn(0f, 1f))
        canvas.drawPath(shellPath, paint)

        paint.strokeWidth = 0.75f * density
        paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.34f + tapPulse * 0.22f)
        canvas.drawPath(shellPath, paint)

        // 5. Optional tiny metallic hex corner screws / LED rivets
        if (cfg.splitShellShowScrews) {
            for ((sx, sy) in corners) {
                paint.style = Paint.Style.FILL
                paint.color = 0xCC1E293B.toInt()
                canvas.drawCircle(sx, sy, 2.8f * density, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 0.85f * density
                paint.color = withAlpha(accent, 0.80f)
                canvas.drawCircle(sx, sy, 2.8f * density, paint)
                paint.style = Paint.Style.FILL
                paint.color = 0xAAFFFFFF.toInt()
                canvas.drawCircle(sx, sy, 0.9f * density, paint)
            }
        }
    }

    /**
     * Draws an optional crisp split seam right down the center of a full-width spacebar
     * so the bottom row harmonizes with the sculpted split halves above.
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
            if (k.code == Constants.CODE_SPACE && k.width > keyboard.mOccupiedWidth * 0.26f) {
                val cx = padLeft + k.drawX + k.drawWidth * 0.5f
                val top = padTop + k.y + 4f * density
                val bot = padTop + k.y + k.height - 4f * density
                paint.shader = null
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3.2f * density
                paint.color = 0xAA04060C.toInt()
                canvas.drawLine(cx, top, cx, bot, paint)
                paint.strokeWidth = 1.0f * density
                paint.color = withAlpha(cfg.splitShellLeftColor, 0.65f)
                canvas.drawLine(cx, top + 2f * density, cx, bot - 2f * density, paint)
            }
        }
    }
}
