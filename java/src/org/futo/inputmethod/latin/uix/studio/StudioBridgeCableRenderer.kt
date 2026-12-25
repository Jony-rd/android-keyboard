package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import org.futo.inputmethod.keyboard.Key
import org.futo.inputmethod.keyboard.Keyboard
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure cosmetic 3D bridge cables linking the two sculpted split keyboard halves!
 * Styles:
 * - "coiled_aviator": Thick glossy coiled mechanical cable + metallic jack connectors
 * - "neon_tube": Glowing curved LED fiber-optic tube linking both halves
 * - "braided_dual": Twin braided TRRS cables arcing neatly across the gap
 * - "cyber_ribbon": Flat beveled armored data ribbon with glowing center traces
 *
 * Supports custom photo masking (any image you pick becomes the cable's texture!),
 * adjustable thickness/position/glow, and live energy spark pulses on every key tap!
 */
object StudioBridgeCableRenderer {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val plugRect = RectF()
    private val shaderMatrix = Matrix()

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
        val y = yTop + (yBot - yTop) * cfg.bridgeCablePosition.coerceIn(0.04f, 0.92f)
        val thick = cfg.bridgeCableThicknessDp * density
        val glow = cfg.bridgeCableGlow.coerceIn(0f, 1f)
        val baseColor = if (cfg.bridgeCableUseAccent) cfg.splitShellLeftColor else cfg.bridgeCableColor

        // Custom photo shader clipped right inside the cable geometry!
        val cableBmp = if (cfg.bridgeCableUsePhoto) StudioMediaStore.getCableBitmap(context) else null
        val cableShader: Shader? = cableBmp?.let { bmp ->
            val sx = (spanW + thick).coerceAtLeast(16f) / bmp.width.coerceAtLeast(1)
            val sy = (thick * 3.0f).coerceAtLeast(16f) / bmp.height.coerceAtLeast(1)
            shaderMatrix.reset()
            shaderMatrix.setScale(sx, sy)
            shaderMatrix.postTranslate(xL, y - thick * 1.5f)
            BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(shaderMatrix)
            }
        }

        // Draw cable body according to selected style
        when (cfg.bridgeCableStyle) {
            "coiled_aviator" -> drawCoiled(canvas, xL, xR, y, thick, baseColor, glow, cableShader, density)
            "neon_tube" -> drawNeonTube(canvas, xL, xR, y, thick, baseColor, glow, cableShader, density)
            "braided_dual" -> drawBraidedDual(canvas, xL, xR, y, thick, baseColor, glow, cableShader, density)
            "cyber_ribbon" -> drawCyberRibbon(canvas, xL, xR, y, thick, baseColor, glow, cableShader, density)
        }

        // Metallic aviator/TRRS connector plugs gripping the inner edges of both halves
        if (cfg.bridgeCableShowPlugs) {
            drawPlug(canvas, xL - 1f * density, y, thick, facingRight = true, baseColor, density)
            drawPlug(canvas, xR + 1f * density, y, thick, facingRight = false, baseColor, density)
        }

        // Reactive glowing energy pulse traveling across the cable on every key tap!
        if (cfg.bridgeCableTapPulse) {
            val elapsed = SystemClock.uptimeMillis() - pulseStartMs
            if (elapsed in 0..340L) {
                val t = elapsed / 340f
                val progress = if (pulseLeftToRight) t else (1f - t)
                val px = xL + spanW * progress
                val arcDip = if (cfg.bridgeCableStyle == "neon_tube") sin(progress * Math.PI).toFloat() * thick * 1.6f else 0f
                val py = y - arcDip
                val alpha = (1f - t * t) * (0.65f + 0.35f * glow)
                paint.shader = null
                paint.style = Paint.Style.FILL
                paint.color = withAlpha(baseColor, alpha * 0.45f)
                canvas.drawCircle(px, py, thick * 1.15f, paint)
                paint.color = withAlpha(0xFFFFFFFF.toInt(), alpha * 0.95f)
                canvas.drawCircle(px, py, thick * 0.42f, paint)
                viewForAnim?.postInvalidateOnAnimation()
            }
        }
    }

    private fun drawCoiled(
        canvas: Canvas, xL: Float, xR: Float, y: Float,
        thick: Float, color: Int, glow: Float, photoShader: Shader?, density: Float
    ) {
        val span = xR - xL
        val coils = (span / (thick * 0.72f)).toInt().coerceIn(5, 16)
        val step = span / coils
        val amp = thick * 1.15f

        path.reset()
        for (i in 0 until coils) {
            val sx = xL + i * step
            val mx = sx + step * 0.5f
            val ex = sx + step
            path.moveTo(sx, y + amp * 0.65f)
            path.cubicTo(sx + step * 0.1f, y - amp, mx + step * 0.15f, y - amp, ex, y + amp * 0.65f)
        }

        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND

        // Soft glow halo underneath coils
        if (glow > 0.05f) {
            paint.shader = null
            paint.strokeWidth = thick * 1.35f
            paint.color = withAlpha(color, 0.24f * glow)
            canvas.drawPath(path, paint)
        }
        // Subtle drop shadow
        paint.shader = null
        paint.strokeWidth = thick * 0.72f
        paint.color = 0xAA020408.toInt()
        canvas.save()
        canvas.translate(0f, 1.8f * density)
        canvas.drawPath(path, paint)
        canvas.restore()

        // Main coiled body (custom photo shader OR rich glossy color)
        paint.strokeWidth = thick * 0.62f
        if (photoShader != null) {
            paint.shader = photoShader
            paint.alpha = 255
        } else {
            paint.shader = LinearGradient(xL, y - amp, xL, y + amp, 0xFFFFFFFF.toInt(), color, Shader.TileMode.CLAMP)
        }
        canvas.drawPath(path, paint)
        paint.shader = null

        // Crisp specular highlight crest along top of coils
        paint.strokeWidth = (thick * 0.18f).coerceAtLeast(1.1f * density)
        paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.55f)
        canvas.save()
        canvas.translate(0f, -thick * 0.14f)
        canvas.drawPath(path, paint)
        canvas.restore()
    }

    private fun drawNeonTube(
        canvas: Canvas, xL: Float, xR: Float, y: Float,
        thick: Float, color: Int, glow: Float, photoShader: Shader?, density: Float
    ) {
        val midX = (xL + xR) * 0.5f
        val lift = thick * 2.1f
        path.reset()
        path.moveTo(xL, y)
        path.quadTo(midX, y - lift * 2f, xR, y)

        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND

        if (glow > 0.04f) {
            paint.shader = null
            paint.strokeWidth = thick * 2.6f
            paint.color = withAlpha(color, 0.14f * glow)
            canvas.drawPath(path, paint)
            paint.strokeWidth = thick * 1.55f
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

        // Bright white-hot neon inner filament
        paint.strokeWidth = (thick * 0.28f).coerceAtLeast(1.2f * density)
        paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.92f)
        canvas.drawPath(path, paint)
    }

    private fun drawBraidedDual(
        canvas: Canvas, xL: Float, xR: Float, y: Float,
        thick: Float, color: Int, glow: Float, photoShader: Shader?, density: Float
    ) {
        val midX = (xL + xR) * 0.5f
        val offsets = floatArrayOf(-thick * 0.45f, thick * 0.45f)
        val bends = floatArrayOf(-thick * 1.1f, thick * 0.9f)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        for (i in offsets.indices) {
            path.reset()
            path.moveTo(xL, y + offsets[i])
            path.quadTo(midX, y + bends[i], xR, y + offsets[i])
            if (glow > 0.05f) {
                paint.shader = null
                paint.strokeWidth = thick * 0.95f
                paint.color = withAlpha(color, 0.22f * glow)
                canvas.drawPath(path, paint)
            }
            paint.strokeWidth = thick * 0.42f
            if (photoShader != null) {
                paint.shader = photoShader
            } else {
                paint.shader = null
                paint.color = if (i == 0) color else 0xFF334155.toInt()
            }
            canvas.drawPath(path, paint)
            paint.shader = null
            paint.strokeWidth = 0.9f * density
            paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.42f)
            canvas.drawPath(path, paint)
        }
    }

    private fun drawCyberRibbon(
        canvas: Canvas, xL: Float, xR: Float, y: Float,
        thick: Float, color: Int, glow: Float, photoShader: Shader?, density: Float
    ) {
        val hh = thick * 0.65f
        plugRect.set(xL, y - hh, xR, y + hh)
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
        // Twin glowing trace lines along ribbon
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.1f * density
        paint.color = withAlpha(color, 0.92f)
        canvas.drawLine(xL + 2f * density, y - hh * 0.35f, xR - 2f * density, y - hh * 0.35f, paint)
        canvas.drawLine(xL + 2f * density, y + hh * 0.35f, xR - 2f * density, y + hh * 0.35f, paint)
    }

    private fun drawPlug(
        canvas: Canvas, edgeX: Float, y: Float,
        thick: Float, facingRight: Boolean, color: Int, density: Float
    ) {
        val plugW = (thick * 0.95f).coerceIn(5f * density, 12f * density)
        val plugH = (thick * 0.92f).coerceIn(5f * density, 12f * density)
        val left = if (facingRight) edgeX - plugW * 0.45f else edgeX - plugW * 0.55f
        plugRect.set(left, y - plugH * 0.5f, left + plugW, y + plugH * 0.5f)
        paint.shader = LinearGradient(
            plugRect.left, plugRect.top, plugRect.left, plugRect.bottom,
            0xFF94A3B8.toInt(), 0xFF1E293B.toInt(), Shader.TileMode.CLAMP
        )
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(plugRect, 2.2f * density, 2.2f * density, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.1f * density
        paint.color = withAlpha(color, 0.92f)
        canvas.drawRoundRect(plugRect, 2.2f * density, 2.2f * density, paint)
    }
}
