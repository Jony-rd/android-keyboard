package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import org.futo.inputmethod.keyboard.Key
import org.futo.inputmethod.keyboard.Keyboard
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Extreme custom 3D physical bridge cable renderer linking both split halves (or any 2 points!).
 * Supports free 2D X/Y anchors anywhere on the keyboard, unrestricted horizontal + vertical
 * curve bending, adjustable coil frequency & loop size, plug scale, draw layer (front vs behind keys),
 * custom photo texture masking, and tap spark speed!
 */
object StudioBridgeCableRenderer {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val altPath = Path()
    private val pulsePath = Path()
    private val plugRect = RectF()
    private val shaderMatrix = Matrix()
    private val pathMeasure = PathMeasure()
    private val samplePos = FloatArray(2)

    private var cachedDashDensity = -1f
    private var cachedDashEffect: DashPathEffect? = null
    private var cachedBmp: Bitmap? = null
    private var cachedShader: BitmapShader? = null

    @Volatile
    private var pulseStartMs = 0L

    @Volatile
    private var pulseLeftToRight = true

    @JvmStatic
    fun notifyTap(key: Key, keyboardWidth: Int) {
        pulseStartMs = SystemClock.uptimeMillis()
        pulseLeftToRight = (key.x + key.width * 0.5f) < (keyboardWidth * 0.5f)
    }

    @JvmStatic
    fun isBehindKeys(context: Context): Boolean {
        val cfg = StudioConfigStore.get(context)
        return cfg.bridgeCableEnabled && cfg.bridgeCableLayer == "behind_keys"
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

    private fun getDashEffect(density: Float): DashPathEffect {
        if (cachedDashEffect == null || cachedDashDensity != density) {
            cachedDashDensity = density
            cachedDashEffect = DashPathEffect(floatArrayOf(2.4f * density, 3.0f * density), 0f)
        }
        return cachedDashEffect!!
    }

    @JvmStatic
    fun draw(
        canvas: Canvas,
        keyboard: Keyboard?,
        padLeft: Int,
        padTop: Int,
        context: Context,
        viewForAnim: View? = null
    ) {
        if (keyboard == null) return
        val cfg = StudioConfigStore.get(context)
        if (!cfg.bridgeCableEnabled || cfg.bridgeCableStyle == "none") return

        val density = context.resources.displayMetrics.density
        val occW = keyboard.mOccupiedWidth.toFloat().coerceAtLeast(1f)
        val occH = keyboard.mOccupiedHeight.toFloat().coerceAtLeast(1f)

        val x1: Float
        val y1: Float
        val x2: Float
        val y2: Float
        if (cfg.bridgeCableCustomAnchors) {
            x1 = padLeft + cfg.bridgeCableStartX * occW
            y1 = padTop + cfg.bridgeCableStartY * occH
            x2 = padLeft + cfg.bridgeCableEndX * occW
            y2 = padTop + cfg.bridgeCableEndY * occH
        } else {
            val gap = StudioSplitDividerRenderer.findSplitGapBounds(keyboard, density) ?: return
            x1 = padLeft + gap.left - 1.5f * density
            x2 = padLeft + gap.right + 1.5f * density
            val baseY = if (cfg.bridgeCableStyle == "spacebar_bridge") {
                padTop + occH - 24f * density
            } else {
                padTop + gap.top + (gap.bottom - gap.top) * cfg.bridgeCablePosition
            }
            y1 = baseY
            y2 = baseY
        }

        val dx = x2 - x1
        val dy = y2 - y1
        val span = hypot(dx, dy)
        if (span < 4f * density) return

        val thick = (cfg.bridgeCableThicknessDp * density).coerceIn(1.2f * density, 24f * density)
        val glow = cfg.bridgeCableGlow.coerceIn(0f, 1.4f)
        val bendX = cfg.bridgeCableCurveX * density
        val bendY = (cfg.bridgeCableCurveY + cfg.bridgeCableSag * 42f) * density
        val coils = cfg.bridgeCableCoilCount.roundToInt().coerceIn(2, 32)
        val coilAmp = (cfg.bridgeCableCoilWidthDp * density).coerceIn(2f * density, 32f * density)
        val baseColor = if (cfg.bridgeCableUseAccent) cfg.splitShellLeftColor else cfg.bridgeCableColor

        val cableBmp = if (cfg.bridgeCableUsePhoto) StudioMediaStore.getCableBitmap(context) else null
        val cableShader: Shader? = cableBmp?.let { bmp ->
            val sh = if (cachedBmp === bmp && cachedShader != null) cachedShader!!
            else BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also {
                cachedBmp = bmp
                cachedShader = it
            }
            val minX = minOf(x1, x2)
            val minY = minOf(y1, y2) - thick * 2f
            val sx = (span + thick * 2f).coerceAtLeast(16f) / bmp.width.coerceAtLeast(1)
            val sy = (thick * 4f + abs(dy)).coerceAtLeast(20f) / bmp.height.coerceAtLeast(1)
            shaderMatrix.reset()
            shaderMatrix.setScale(sx, sy)
            shaderMatrix.postTranslate(minX, minY)
            sh.setLocalMatrix(shaderMatrix)
            sh
        }

        pulsePath.reset()
        when (cfg.bridgeCableStyle) {
            "coiled_aviator" -> drawCoiledAviator(canvas, x1, y1, x2, y2, bendX, bendY, coils, coilAmp, thick, baseColor, glow, cableShader, density)
            "braided_dual" -> drawBraidedDual(canvas, x1, y1, x2, y2, bendX, bendY, coilAmp, thick, baseColor, glow, cableShader, density)
            "neon_tube" -> drawNeonTube(canvas, x1, y1, x2, y2, bendX, bendY, thick, baseColor, glow, cableShader, density)
            "s_curve" -> drawSCurve(canvas, x1, y1, x2, y2, bendX, bendY, coilAmp, thick, baseColor, glow, cableShader, density)
            "cyber_ribbon" -> drawCyberRibbon(canvas, x1, y1, x2, y2, bendX, bendY, thick, baseColor, glow, cableShader, density)
            else -> drawQuadCable(canvas, x1, y1, x2, y2, bendX, bendY, thick, baseColor, glow, cableShader, density)
        }

        val plugScale = cfg.bridgeCablePlugScale.coerceIn(0f, 2.5f)
        if (cfg.bridgeCableShowPlugs && plugScale > 0.05f) {
            val ang = atan2(dy, dx) * 180f / Math.PI.toFloat()
            drawRealisticPlug(canvas, x1, y1, thick * plugScale, facingRight = true, angleDeg = ang, baseColor, density)
            drawRealisticPlug(canvas, x2, y2, thick * plugScale, facingRight = false, angleDeg = ang, baseColor, density)
        }

        if (cfg.bridgeCableTapPulse) {
            val durationMs = cfg.bridgeCableTapSpeedMs.roundToInt().coerceIn(100, 950).toLong()
            val elapsed = SystemClock.uptimeMillis() - pulseStartMs
            if (elapsed in 0..durationMs) {
                val t = elapsed / durationMs.toFloat()
                val progress = if (pulseLeftToRight) t else (1f - t)
                var px = x1 + dx * progress
                var py = y1 + dy * progress
                if (!pulsePath.isEmpty) {
                    pathMeasure.setPath(pulsePath, false)
                    val len = pathMeasure.length
                    if (len > 1f && pathMeasure.getPosTan(len * progress, samplePos, null)) {
                        px = samplePos[0]
                        py = samplePos[1]
                    }
                }
                val alpha = (1f - t * t) * (0.72f + 0.28f * glow.coerceAtMost(1f))
                paint.shader = null
                paint.style = Paint.Style.FILL
                paint.color = withAlpha(baseColor, alpha * 0.45f)
                canvas.drawCircle(px, py, thick * 1.15f, paint)
                paint.color = withAlpha(0xFFFFFFFF.toInt(), alpha * 0.96f)
                canvas.drawCircle(px, py, (thick * 0.38f).coerceAtLeast(2.2f * density), paint)
                viewForAnim?.postInvalidateOnAnimation()
            }
        }
    }

    private fun strokeBraidedCable(
        canvas: Canvas, cablePath: Path, thick: Float, color: Int, glow: Float, photoShader: Shader?, density: Float
    ) {
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND

        paint.shader = null
        paint.strokeWidth = thick * 0.90f
        paint.color = 0xAA020408.toInt()
        canvas.save()
        canvas.translate(0f, 2.2f * density)
        canvas.drawPath(cablePath, paint)
        canvas.restore()

        if (glow > 0.05f) {
            paint.shader = null
            paint.strokeWidth = thick * 1.55f
            paint.color = withAlpha(color, (0.20f * glow).coerceAtMost(0.55f))
            canvas.drawPath(cablePath, paint)
        }

        paint.strokeWidth = thick * 0.80f
        if (photoShader != null) {
            paint.shader = photoShader
            paint.alpha = 255
        } else {
            paint.shader = null
            paint.color = color
        }
        canvas.drawPath(cablePath, paint)
        paint.shader = null

        paint.strokeWidth = thick * 0.72f
        paint.color = withAlpha(darken(color, 0.48f), 0.38f)
        paint.pathEffect = getDashEffect(density)
        canvas.drawPath(cablePath, paint)
        paint.pathEffect = null

        paint.strokeWidth = (thick * 0.20f).coerceAtLeast(1.1f * density)
        paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.46f)
        canvas.save()
        canvas.translate(0f, -thick * 0.14f)
        canvas.drawPath(cablePath, paint)
        canvas.restore()
    }

    private fun drawQuadCable(
        canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float,
        bendX: Float, bendY: Float, thick: Float, color: Int, glow: Float, photoShader: Shader?, density: Float
    ) {
        val cx = (x1 + x2) * 0.5f + bendX
        val cy = (y1 + y2) * 0.5f + bendY
        path.reset()
        path.moveTo(x1, y1)
        path.quadTo(cx, cy, x2, y2)
        pulsePath.set(path)
        strokeBraidedCable(canvas, path, thick, color, glow, photoShader, density)
    }

    private fun drawSCurve(
        canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float,
        bendX: Float, bendY: Float, amp: Float, thick: Float, color: Int, glow: Float, photoShader: Shader?, density: Float
    ) {
        val dx = x2 - x1
        val dy = y2 - y1
        val len = hypot(dx, dy).coerceAtLeast(1f)
        val nx = -dy / len
        val ny = dx / len
        val swing = amp + abs(bendY) * 0.35f
        path.reset()
        path.moveTo(x1, y1)
        path.cubicTo(
            x1 + dx * 0.30f + bendX * 0.5f - nx * swing,
            y1 + dy * 0.30f + bendY * 0.5f - ny * swing,
            x1 + dx * 0.70f + bendX * 0.5f + nx * swing,
            y1 + dy * 0.70f + bendY * 0.5f + ny * swing,
            x2, y2
        )
        pulsePath.set(path)
        strokeBraidedCable(canvas, path, thick, color, glow, photoShader, density)
    }

    private fun evalQuad(t: Float, p0: Float, p1: Float, p2: Float): Float {
        val u = 1f - t
        return u * u * p0 + 2f * u * t * p1 + t * t * p2
    }

    private fun drawCoiledAviator(
        canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float,
        bendX: Float, bendY: Float, coils: Int, coilAmp: Float, thick: Float,
        color: Int, glow: Float, photoShader: Shader?, density: Float
    ) {
        val cx = (x1 + x2) * 0.5f + bendX
        val cy = (y1 + y2) * 0.5f + bendY
        pulsePath.reset()
        pulsePath.moveTo(x1, y1)
        pulsePath.quadTo(cx, cy, x2, y2)

        path.reset()
        for (i in 0 until coils) {
            val t0 = i.toFloat() / coils
            val tm = (i + 0.5f) / coils
            val t1 = (i + 1f) / coils
            val sx = evalQuad(t0, x1, cx, x2)
            val sy = evalQuad(t0, y1, cy, y2)
            val ex = evalQuad(t1, x1, cx, x2)
            val ey = evalQuad(t1, y1, cy, y2)
            val mx = evalQuad(tm, x1, cx, x2)
            val my = evalQuad(tm, y1, cy, y2)
            val segDx = ex - sx
            val segDy = ey - sy
            val segL = hypot(segDx, segDy).coerceAtLeast(1f)
            val nx = -segDy / segL
            val ny = segDx / segL
            path.moveTo(sx + nx * coilAmp * 0.55f, sy + ny * coilAmp * 0.55f)
            path.cubicTo(
                sx + (mx - sx) * 0.35f - nx * coilAmp, sy + (my - sy) * 0.35f - ny * coilAmp,
                ex - (ex - mx) * 0.35f - nx * coilAmp, ey - (ey - my) * 0.35f - ny * coilAmp,
                ex + nx * coilAmp * 0.55f, ey + ny * coilAmp * 0.55f
            )
        }

        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND

        if (glow > 0.05f) {
            paint.shader = null
            paint.strokeWidth = thick * 1.35f
            paint.color = withAlpha(color, (0.22f * glow).coerceAtMost(0.55f))
            canvas.drawPath(path, paint)
        }

        paint.shader = null
        paint.strokeWidth = thick * 0.72f
        paint.color = 0xAA020408.toInt()
        canvas.save()
        canvas.translate(0f, 2.0f * density)
        canvas.drawPath(path, paint)
        canvas.restore()

        paint.strokeWidth = thick * 0.60f
        if (photoShader != null) {
            paint.shader = photoShader
            paint.alpha = 255
        } else {
            paint.shader = null
            paint.color = color
        }
        canvas.drawPath(path, paint)
        paint.shader = null

        paint.strokeWidth = (thick * 0.17f).coerceAtLeast(1.0f * density)
        paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.55f)
        canvas.save()
        canvas.translate(0f, -thick * 0.14f)
        canvas.drawPath(path, paint)
        canvas.restore()
    }

    private fun drawNeonTube(
        canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float,
        bendX: Float, bendY: Float, thick: Float, color: Int, glow: Float, photoShader: Shader?, density: Float
    ) {
        val cx = (x1 + x2) * 0.5f + bendX
        val cy = (y1 + y2) * 0.5f + bendY
        path.reset()
        path.moveTo(x1, y1)
        path.quadTo(cx, cy, x2, y2)
        pulsePath.set(path)

        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        if (glow > 0.04f) {
            paint.shader = null
            paint.strokeWidth = thick * 2.5f
            paint.color = withAlpha(color, (0.14f * glow).coerceAtMost(0.45f))
            canvas.drawPath(path, paint)
            paint.strokeWidth = thick * 1.50f
            paint.color = withAlpha(color, (0.30f * glow).coerceAtMost(0.65f))
            canvas.drawPath(path, paint)
        }
        paint.strokeWidth = thick * 0.85f
        if (photoShader != null) paint.shader = photoShader else { paint.shader = null; paint.color = withAlpha(color, 0.96f) }
        canvas.drawPath(path, paint)
        paint.shader = null
        paint.strokeWidth = (thick * 0.28f).coerceAtLeast(1.2f * density)
        paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.92f)
        canvas.drawPath(path, paint)
    }

    private fun drawBraidedDual(
        canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float,
        bendX: Float, bendY: Float, amp: Float, thick: Float, color: Int, glow: Float, photoShader: Shader?, density: Float
    ) {
        val cx1 = (x1 + x2) * 0.5f + bendX
        val cy1 = (y1 + y2) * 0.5f + bendY - amp
        val cx2 = (x1 + x2) * 0.5f + bendX * 0.6f
        val cy2 = (y1 + y2) * 0.5f + bendY + amp
        path.reset()
        path.moveTo(x1, y1 - thick * 0.35f)
        path.quadTo(cx1, cy1, x2, y2 + thick * 0.35f)
        altPath.reset()
        altPath.moveTo(x1, y1 + thick * 0.35f)
        altPath.quadTo(cx2, cy2, x2, y2 - thick * 0.35f)
        pulsePath.set(path)
        strokeBraidedCable(canvas, altPath, thick * 0.62f, 0xFF475569.toInt(), glow * 0.5f, photoShader, density)
        strokeBraidedCable(canvas, path, thick * 0.68f, color, glow, photoShader, density)
    }

    private fun drawCyberRibbon(
        canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float,
        bendX: Float, bendY: Float, thick: Float, color: Int, glow: Float, photoShader: Shader?, density: Float
    ) {
        val cx = (x1 + x2) * 0.5f + bendX
        val cy = (y1 + y2) * 0.5f + bendY
        path.reset()
        path.moveTo(x1, y1)
        path.quadTo(cx, cy, x2, y2)
        pulsePath.set(path)

        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.BUTT
        if (glow > 0.05f) {
            paint.shader = null
            paint.strokeWidth = thick * 1.45f
            paint.color = withAlpha(color, (0.24f * glow).coerceAtMost(0.55f))
            canvas.drawPath(path, paint)
        }
        paint.strokeWidth = thick * 1.05f
        if (photoShader != null) paint.shader = photoShader else { paint.shader = null; paint.color = 0xFF141B29.toInt() }
        canvas.drawPath(path, paint)
        paint.shader = null
        paint.strokeWidth = (thick * 0.24f).coerceAtLeast(1.1f * density)
        paint.color = withAlpha(color, 0.92f)
        canvas.drawPath(path, paint)
    }

    private fun drawRealisticPlug(
        canvas: Canvas, edgeX: Float, y: Float,
        thick: Float, facingRight: Boolean, angleDeg: Float, color: Int, density: Float
    ) {
        val bodyW = (thick * 1.15f).coerceIn(5.5f * density, 22f * density)
        val bodyH = (thick * 1.05f).coerceIn(5.0f * density, 20f * density)
        val bootW = (thick * 0.65f).coerceIn(3.0f * density, 12f * density)
        val bootH = bodyH * 0.62f

        canvas.save()
        canvas.rotate(angleDeg, edgeX, y)

        val bodyLeft = if (facingRight) edgeX - bodyW * 0.62f else edgeX - bodyW * 0.38f
        val bodyRight = bodyLeft + bodyW
        val bootLeft = if (facingRight) bodyRight - 0.5f * density else bodyLeft - bootW + 0.5f * density
        val bootRight = bootLeft + bootW

        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = 0xAA020408.toInt()
        plugRect.set(bodyLeft, y - bodyH * 0.5f + 1.8f * density, bodyRight, y + bodyH * 0.5f + 1.8f * density)
        canvas.drawRoundRect(plugRect, 2.0f * density, 2.0f * density, paint)

        plugRect.set(bootLeft, y - bootH * 0.5f, bootRight, y + bootH * 0.5f)
        paint.color = 0xFF1A1F28.toInt()
        canvas.drawRoundRect(plugRect, 1.5f * density, 1.5f * density, paint)

        plugRect.set(bodyLeft, y - bodyH * 0.5f, bodyRight, y + bodyH * 0.5f)
        paint.color = 0xFF64748B.toInt()
        canvas.drawRoundRect(plugRect, 2.0f * density, 2.0f * density, paint)

        val collarX = if (facingRight) plugRect.left + bodyW * 0.14f else plugRect.right - bodyW * 0.14f
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.4f * density
        paint.color = 0xFFF59E0B.toInt()
        canvas.drawLine(collarX, plugRect.top + 0.6f * density, collarX, plugRect.bottom - 0.6f * density, paint)

        paint.strokeWidth = 0.9f * density
        paint.color = withAlpha(color, 0.85f)
        canvas.drawRoundRect(plugRect, 2.0f * density, 2.0f * density, paint)

        canvas.restore()
    }
}
