package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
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

/**
 * Pure cosmetic 3D physical bridge cables linking the two solid split keyboard blocks!
 * Routes:
 * - "top_arc": Classic TRRS patch cable arching cleanly over the top split gap (like Photo 3)
 * - "s_curve": Organic draped S-curve cable weaving naturally across the gap
 * - "coiled_aviator": Thick glossy coiled spring with inline cylindrical machined aviator coupling
 * - "braided_dual": Twin crossing woven TRRS cables (like Photo 1!)
 * - "neon_tube": Glowing curved LED fiber-optic tube with white-hot core filament
 * - "spacebar_bridge": Low-profile jumper cable bridging neatly across the spacebar gap
 * - "cyber_ribbon": Flat beveled armored data ribbon with glowing center traces
 *
 * Features realistic machined plugs (drop shadow, strain-relief rubber boot, knurled grip ribs,
 * gold collar rings), adjustable arc/sag bend (-1..1), vertical position, thickness, glow,
 * custom photo masking, AND the animated glowing spark dot zipping along the exact cable path!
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

    @Volatile
    private var pulseStartMs = 0L

    @Volatile
    private var pulseLeftToRight = true

    @JvmStatic
    fun notifyTap(key: Key, keyboardWidth: Int) {
        pulseStartMs = SystemClock.uptimeMillis()
        pulseLeftToRight = (key.x + key.width * 0.5f) < (keyboardWidth * 0.5f)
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
        val gap = StudioSplitDividerRenderer.findSplitGapBounds(keyboard, density) ?: return
        val xL = padLeft + gap.left - 1.5f * density
        val xR = padLeft + gap.right + 1.5f * density
        val spanW = xR - xL
        if (spanW < 8f * density) return

        val yTop = padTop + gap.top
        val yBot = padTop + gap.bottom
        val y = if (cfg.bridgeCableStyle == "spacebar_bridge") {
            padTop + keyboard.mOccupiedHeight - 24f * density
        } else {
            yTop + (yBot - yTop) * cfg.bridgeCablePosition.coerceIn(0.02f, 0.96f)
        }
        val thick = cfg.bridgeCableThicknessDp * density
        val glow = cfg.bridgeCableGlow.coerceIn(0f, 1f)
        val sag = cfg.bridgeCableSag.coerceIn(-1f, 1f)
        val baseColor = if (cfg.bridgeCableUseAccent) cfg.splitShellLeftColor else cfg.bridgeCableColor

        // Custom photo shader clipped right inside the cable geometry!
        val cableBmp = if (cfg.bridgeCableUsePhoto) StudioMediaStore.getCableBitmap(context) else null
        val cableShader: Shader? = cableBmp?.let { bmp ->
            val sx = (spanW + thick).coerceAtLeast(16f) / bmp.width.coerceAtLeast(1)
            val sy = (thick * 4.0f).coerceAtLeast(16f) / bmp.height.coerceAtLeast(1)
            shaderMatrix.reset()
            shaderMatrix.setScale(sx, sy)
            shaderMatrix.postTranslate(xL, y - thick * 2.0f)
            BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(shaderMatrix)
            }
        }

        pulsePath.reset()

        // Maximum upward lift allowed so top arches never clip above KeyboardView!
        val maxUp = (y - padTop - thick * 0.75f).coerceAtLeast(4f * density)
        when (cfg.bridgeCableStyle) {
            "top_arc" -> drawTopArc(canvas, xL, xR, y, thick, sag, maxUp, baseColor, glow, cableShader, density)
            "s_curve" -> drawSCurve(canvas, xL, xR, y, thick, sag, maxUp, baseColor, glow, cableShader, density)
            "coiled_aviator" -> drawCoiledAviator(canvas, xL, xR, y, thick, sag, baseColor, glow, cableShader, density)
            "braided_dual" -> drawBraidedDual(canvas, xL, xR, y, thick, sag, maxUp, baseColor, glow, cableShader, density)
            "neon_tube" -> drawNeonTube(canvas, xL, xR, y, thick, sag, maxUp, baseColor, glow, cableShader, density)
            "spacebar_bridge" -> drawSpacebarBridge(canvas, xL, xR, y, thick, sag, baseColor, glow, cableShader, density)
            "cyber_ribbon" -> drawCyberRibbon(canvas, xL, xR, y, thick, baseColor, glow, cableShader, density)
            else -> drawTopArc(canvas, xL, xR, y, thick, sag, maxUp, baseColor, glow, cableShader, density)
        }

        // Realistic machined TRRS/Aviator plugs gripping both inner block edges
        if (cfg.bridgeCableShowPlugs) {
            drawRealisticPlug(canvas, xL - 0.5f * density, y, thick, facingRight = true, baseColor, density)
            drawRealisticPlug(canvas, xR + 0.5f * density, y, thick, facingRight = false, baseColor, density)
        }

        // Favorite animated glowing energy spark dot riding accurately along the cable path!
        if (cfg.bridgeCableTapPulse) {
            val elapsed = SystemClock.uptimeMillis() - pulseStartMs
            if (elapsed in 0..360L) {
                val t = elapsed / 360f
                val progress = if (pulseLeftToRight) t else (1f - t)
                var px = xL + spanW * progress
                var py = y
                if (!pulsePath.isEmpty) {
                    pathMeasure.setPath(pulsePath, false)
                    val len = pathMeasure.length
                    if (len > 1f && pathMeasure.getPosTan(len * progress, samplePos, null)) {
                        px = samplePos[0]
                        py = samplePos[1]
                    }
                }
                val alpha = (1f - t * t) * (0.72f + 0.28f * glow)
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
        canvas: Canvas,
        cablePath: Path,
        thick: Float,
        color: Int,
        glow: Float,
        photoShader: Shader?,
        density: Float
    ) {
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND

        // Soft drop shadow beneath physical cable
        paint.shader = null
        paint.strokeWidth = thick * 0.90f
        paint.color = 0xAA020408.toInt()
        canvas.save()
        canvas.translate(0f, 2.2f * density)
        canvas.drawPath(cablePath, paint)
        canvas.restore()

        // Optional ambient glow halo
        if (glow > 0.05f) {
            paint.shader = null
            paint.strokeWidth = thick * 1.55f
            paint.color = withAlpha(color, 0.20f * glow)
            canvas.drawPath(cablePath, paint)
        }

        // Main outer jacket (custom photo shader OR rich shaded braided sleeve)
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

        // Subtle dark paracord weave cross-texture along the jacket
        paint.strokeWidth = thick * 0.72f
        paint.color = withAlpha(darken(color, 0.48f), 0.38f)
        paint.pathEffect = android.graphics.DashPathEffect(
            floatArrayOf(2.4f * density, 3.0f * density),
            0f
        )
        canvas.drawPath(cablePath, paint)
        paint.pathEffect = null

        // Top glossy specular ridge
        paint.strokeWidth = (thick * 0.20f).coerceAtLeast(1.1f * density)
        paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.46f)
        canvas.save()
        canvas.translate(0f, -thick * 0.14f)
        canvas.drawPath(cablePath, paint)
        canvas.restore()
    }

    private fun drawTopArc(
        canvas: Canvas, xL: Float, xR: Float, y: Float,
        thick: Float, sag: Float, maxUp: Float, color: Int, glow: Float, photoShader: Shader?, density: Float
    ) {
        val midX = (xL + xR) * 0.5f
        // Quad Bezier apex is at y + 0.5 * ctrlOffset, so ctrlOffset = -2 * maxUp keeps apex inside view!
        val desiredBend = (-thick * 3.4f) + (sag * 44f * density)
        val bend = desiredBend.coerceAtLeast(-maxUp * 1.95f)
        path.reset()
        path.moveTo(xL, y)
        path.quadTo(midX, y + bend, xR, y)
        pulsePath.set(path)
        strokeBraidedCable(canvas, path, thick, color, glow, photoShader, density)
    }

    private fun drawSCurve(
        canvas: Canvas, xL: Float, xR: Float, y: Float,
        thick: Float, sag: Float, maxUp: Float, color: Int, glow: Float, photoShader: Shader?, density: Float
    ) {
        val span = xR - xL
        val amp = (thick * 2.6f + sag * 24f * density).coerceIn(-maxUp * 1.5f, maxUp * 1.6f)
        path.reset()
        path.moveTo(xL, y)
        path.cubicTo(
            xL + span * 0.30f, y - amp,
            xR - span * 0.30f, y + amp,
            xR, y
        )
        pulsePath.set(path)
        strokeBraidedCable(canvas, path, thick, color, glow, photoShader, density)
    }

    private fun drawSpacebarBridge(
        canvas: Canvas, xL: Float, xR: Float, y: Float,
        thick: Float, sag: Float, color: Int, glow: Float, photoShader: Shader?, density: Float
    ) {
        val midX = (xL + xR) * 0.5f
        val bend = (thick * 2.1f) + (sag * 24f * density)
        path.reset()
        path.moveTo(xL, y)
        path.quadTo(midX, y + bend, xR, y)
        pulsePath.set(path)
        strokeBraidedCable(canvas, path, thick * 0.85f, color, glow, photoShader, density)
    }

    private fun drawCoiledAviator(
        canvas: Canvas, xL: Float, xR: Float, y: Float,
        thick: Float, sag: Float, color: Int, glow: Float, photoShader: Shader?, density: Float
    ) {
        val span = xR - xL
        val coils = (span / (thick * 0.72f)).toInt().coerceIn(5, 16)
        val step = span / coils
        val amp = thick * 1.15f
        val bendY = sag * 16f * density
        path.reset()
        pulsePath.reset()
        pulsePath.moveTo(xL, y)
        pulsePath.quadTo((xL + xR) * 0.5f, y + bendY, xR, y)

        for (i in 0 until coils) {
            val sx = xL + i * step
            val mx = sx + step * 0.5f
            val ex = sx + step
            val t = (i + 0.5f) / coils
            val yOff = 4f * t * (1f - t) * bendY
            path.moveTo(sx, y + yOff + amp * 0.65f)
            path.cubicTo(
                sx + step * 0.1f, y + yOff - amp,
                mx + step * 0.15f, y + yOff - amp,
                ex, y + yOff + amp * 0.65f
            )
        }

        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND

        if (glow > 0.05f) {
            paint.shader = null
            paint.strokeWidth = thick * 1.35f
            paint.color = withAlpha(color, 0.22f * glow)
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
            paint.shader = LinearGradient(xL, y - amp, xL, y + amp, 0xFFFFFFFF.toInt(), color, Shader.TileMode.CLAMP)
        }
        canvas.drawPath(path, paint)
        paint.shader = null

        paint.strokeWidth = (thick * 0.17f).coerceAtLeast(1.0f * density)
        paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.55f)
        canvas.save()
        canvas.translate(0f, -thick * 0.14f)
        canvas.drawPath(path, paint)
        canvas.restore()

        // Inline cylindrical machined GX16 aviator coupling right in the middle if gap is wide enough
        if (span > 28f * density) {
            val midX = (xL + xR) * 0.5f
            val midY = y + bendY
            val cw = (thick * 1.75f).coerceIn(10f * density, 18f * density)
            val ch = (thick * 1.15f).coerceIn(6f * density, 12f * density)
            plugRect.set(midX - cw * 0.5f, midY - ch * 0.5f, midX + cw * 0.5f, midY + ch * 0.5f)
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(
                plugRect.left, plugRect.top, plugRect.left, plugRect.bottom,
                0xFFE2E8F0.toInt(), 0xFF334155.toInt(), Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(plugRect, 2.2f * density, 2.2f * density, paint)
            paint.shader = null
            // Knurled grip rings on aviator barrel
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 0.85f * density
            paint.color = 0xAA0F172A.toInt()
            canvas.drawLine(midX - cw * 0.16f, plugRect.top + 1f * density, midX - cw * 0.16f, plugRect.bottom - 1f * density, paint)
            canvas.drawLine(midX + cw * 0.16f, plugRect.top + 1f * density, midX + cw * 0.16f, plugRect.bottom - 1f * density, paint)
            // Gold center collar ring
            paint.strokeWidth = 1.4f * density
            paint.color = 0xFFEAB308.toInt()
            canvas.drawLine(midX, plugRect.top + 0.5f * density, midX, plugRect.bottom - 0.5f * density, paint)
        }
    }

    private fun drawNeonTube(
        canvas: Canvas, xL: Float, xR: Float, y: Float,
        thick: Float, sag: Float, maxUp: Float, color: Int, glow: Float, photoShader: Shader?, density: Float
    ) {
        val midX = (xL + xR) * 0.5f
        val lift = ((-thick * 3.4f) + (sag * 42f * density)).coerceAtLeast(-maxUp * 1.95f)
        path.reset()
        path.moveTo(xL, y)
        path.quadTo(midX, y + lift, xR, y)
        pulsePath.set(path)

        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        if (glow > 0.04f) {
            paint.shader = null
            paint.strokeWidth = thick * 2.5f
            paint.color = withAlpha(color, 0.14f * glow)
            canvas.drawPath(path, paint)
            paint.strokeWidth = thick * 1.50f
            paint.color = withAlpha(color, 0.30f * glow)
            canvas.drawPath(path, paint)
        }
        paint.strokeWidth = thick * 0.85f
        if (photoShader != null) {
            paint.shader = photoShader
        } else {
            paint.shader = null
            paint.color = withAlpha(color, 0.96f)
        }
        canvas.drawPath(path, paint)
        paint.shader = null
        paint.strokeWidth = (thick * 0.28f).coerceAtLeast(1.2f * density)
        paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.92f)
        canvas.drawPath(path, paint)
    }

    private fun drawBraidedDual(
        canvas: Canvas, xL: Float, xR: Float, y: Float,
        thick: Float, sag: Float, maxUp: Float, color: Int, glow: Float, photoShader: Shader?, density: Float
    ) {
        val midX = (xL + xR) * 0.5f
        val span = xR - xL
        val bendA = (-thick * 2.9f + sag * 30f * density).coerceAtLeast(-maxUp * 1.75f)
        val bendB = thick * 2.2f + sag * 26f * density

        // Crossing twin cables (inspired by Photo 1!)
        path.reset()
        path.moveTo(xL, y - thick * 0.45f)
        path.cubicTo(xL + span * 0.32f, y + bendA, xR - span * 0.32f, y + bendB * 0.5f, xR, y + thick * 0.45f)

        altPath.reset()
        altPath.moveTo(xL, y + thick * 0.45f)
        altPath.cubicTo(xL + span * 0.32f, y + bendB, xR - span * 0.32f, y + bendA * 0.5f, xR, y - thick * 0.45f)

        pulsePath.set(path)
        strokeBraidedCable(canvas, altPath, thick * 0.62f, 0xFF475569.toInt(), glow * 0.5f, photoShader, density)
        strokeBraidedCable(canvas, path, thick * 0.68f, color, glow, photoShader, density)
    }

    private fun drawCyberRibbon(
        canvas: Canvas, xL: Float, xR: Float, y: Float,
        thick: Float, color: Int, glow: Float, photoShader: Shader?, density: Float
    ) {
        val hh = thick * 0.65f
        plugRect.set(xL, y - hh, xR, y + hh)
        pulsePath.reset()
        pulsePath.moveTo(xL, y)
        pulsePath.lineTo(xR, y)

        if (glow > 0.05f) {
            paint.shader = null
            paint.style = Paint.Style.FILL
            paint.color = withAlpha(color, 0.22f * glow)
            canvas.drawRoundRect(xL, y - hh - 2.5f * density, xR, y + hh + 2.5f * density, hh, hh, paint)
        }
        paint.style = Paint.Style.FILL
        if (photoShader != null) {
            paint.shader = photoShader
        } else {
            paint.shader = LinearGradient(xL, y - hh, xL, y + hh, 0xFF1E293B.toInt(), 0xFF0A0F1C.toInt(), Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(plugRect, 2.5f * density, 2.5f * density, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.1f * density
        paint.color = withAlpha(color, 0.92f)
        canvas.drawLine(xL + 2f * density, y - hh * 0.35f, xR - 2f * density, y - hh * 0.35f, paint)
        canvas.drawLine(xL + 2f * density, y + hh * 0.35f, xR - 2f * density, y + hh * 0.35f, paint)
    }

    /**
     * Draws a realistic machined TRRS/Aviator plug housing:
     * drop shadow, strain-relief rubber boot, knurled aluminum barrel with grip ribs,
     * and bright gold collar rings!
     */
    private fun drawRealisticPlug(
        canvas: Canvas, edgeX: Float, y: Float,
        thick: Float, facingRight: Boolean, color: Int, density: Float
    ) {
        val dir = if (facingRight) 1f else -1f
        val bodyW = (thick * 1.15f).coerceIn(6.5f * density, 13f * density)
        val bodyH = (thick * 1.05f).coerceIn(6f * density, 11.5f * density)
        val bootW = (thick * 0.65f).coerceIn(3.5f * density, 7f * density)
        val bootH = bodyH * 0.62f

        val bodyLeft = if (facingRight) edgeX - bodyW * 0.62f else edgeX - bodyW * 0.38f
        val bodyRight = bodyLeft + bodyW
        val bootLeft = if (facingRight) bodyRight - 0.5f * density else bodyLeft - bootW + 0.5f * density
        val bootRight = bootLeft + bootW

        // Subtle drop shadow underneath plug
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = 0xAA020408.toInt()
        plugRect.set(bodyLeft, y - bodyH * 0.5f + 1.8f * density, bodyRight, y + bodyH * 0.5f + 1.8f * density)
        canvas.drawRoundRect(plugRect, 2.0f * density, 2.0f * density, paint)

        // Tapered black rubber strain-relief boot where cable exits housing
        plugRect.set(bootLeft, y - bootH * 0.5f, bootRight, y + bootH * 0.5f)
        paint.color = 0xFF1A1F28.toInt()
        canvas.drawRoundRect(plugRect, 1.5f * density, 1.5f * density, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 0.8f * density
        paint.color = 0x55FFFFFF
        canvas.drawLine(bootLeft + bootW * 0.5f, plugRect.top + 0.8f * density, bootLeft + bootW * 0.5f, plugRect.bottom - 0.8f * density, paint)

        // Brushed/machined anodized aluminum barrel
        plugRect.set(bodyLeft, y - bodyH * 0.5f, bodyRight, y + bodyH * 0.5f)
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(
            plugRect.left, plugRect.top, plugRect.left, plugRect.bottom,
            0xFFCBD5E1.toInt(), 0xFF1E293B.toInt(), Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(plugRect, 2.0f * density, 2.0f * density, paint)
        paint.shader = null

        // Knurled grip ribs across barrel
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 0.75f * density
        paint.color = 0x880F172A.toInt()
        val r1 = plugRect.left + bodyW * 0.28f
        val r2 = plugRect.left + bodyW * 0.50f
        val r3 = plugRect.left + bodyW * 0.72f
        canvas.drawLine(r1, plugRect.top + 1.1f * density, r1, plugRect.bottom - 1.1f * density, paint)
        canvas.drawLine(r2, plugRect.top + 1.1f * density, r2, plugRect.bottom - 1.1f * density, paint)
        canvas.drawLine(r3, plugRect.top + 1.1f * density, r3, plugRect.bottom - 1.1f * density, paint)

        // Gold TRRS collar ring near socket side
        val collarX = if (facingRight) plugRect.left + bodyW * 0.14f else plugRect.right - bodyW * 0.14f
        paint.strokeWidth = 1.4f * density
        paint.color = 0xFFF59E0B.toInt()
        canvas.drawLine(collarX, plugRect.top + 0.6f * density, collarX, plugRect.bottom - 0.6f * density, paint)

        // Crisp accent/rim highlight
        paint.strokeWidth = 0.9f * density
        paint.color = withAlpha(color, 0.85f)
        canvas.drawRoundRect(plugRect, 2.0f * density, 2.0f * density, paint)

        // Top metallic specular catch-light
        paint.strokeWidth = 0.85f * density
        paint.color = 0xAAFFFFFF.toInt()
        val inset = 1.2f * density
        canvas.drawLine(
            plugRect.left + inset + (if (dir > 0) 0f else 0f),
            plugRect.top + inset,
            plugRect.right - inset,
            plugRect.top + inset,
            paint
        )
    }
}
