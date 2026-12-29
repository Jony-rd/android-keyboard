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
    private val helixPath1 = Path()
    private val helixPath2 = Path()
    private val scratchMeasure = PathMeasure()
    private val scratchPos = FloatArray(2)
    private val scratchTan = FloatArray(2)
    private var cachedChainDash1: DashPathEffect? = null
    private var cachedChainDash2: DashPathEffect? = null
    private var cachedChainDensity: Float = -1f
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
        if (keyboard == null || !keyboard.mId.mIsSplitLayout || StudioLiveMetrics.isOneHandedMode) return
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
            "trrs_armored" -> drawTrrsArmored(canvas, x1, y1, x2, y2, bendX, bendY, thick, baseColor, glow, density)
            "fiber_optic" -> drawFiberOptic(canvas, x1, y1, x2, y2, bendX, bendY, thick, baseColor, glow, density)
            "ribbon_ide" -> drawRibbonIde(canvas, x1, y1, x2, y2, bendX, bendY, thick, baseColor, glow, density)
            "usb_c_braid" -> drawUsbCBraid(canvas, x1, y1, x2, y2, bendX, bendY, thick, baseColor, glow, cableShader, density)
            "twin_copper" -> drawTwinCopper(canvas, x1, y1, x2, y2, bendX, bendY, thick, baseColor, glow, density)
            "helical_dna" -> drawHelicalDna(canvas, x1, y1, x2, y2, bendX, bendY, coils, coilAmp, thick, baseColor, glow, density)
            "chain_links" -> drawChainLinks(canvas, x1, y1, x2, y2, bendX, bendY, thick, baseColor, glow, density)
            "plasma_conduit" -> drawPlasmaConduit(canvas, x1, y1, x2, y2, bendX, bendY, thick, baseColor, glow, density)
            "zip_tied_loom" -> drawZipTiedLoom(canvas, x1, y1, x2, y2, bendX, bendY, thick, baseColor, glow, density)
            "bungee_loop" -> drawBungeeLoop(canvas, x1, y1, x2, y2, bendX, bendY, coilAmp, thick, baseColor, glow, cableShader, density)
            "neon_tube" -> drawNeonTube(canvas, x1, y1, x2, y2, bendX, bendY, thick, baseColor, glow, cableShader, density)
            "s_curve" -> drawSCurve(canvas, x1, y1, x2, y2, bendX, bendY, coilAmp, thick, baseColor, glow, cableShader, density)
            "cyber_ribbon" -> drawCyberRibbon(canvas, x1, y1, x2, y2, bendX, bendY, thick, baseColor, glow, cableShader, density)
            else -> drawQuadCable(canvas, x1, y1, x2, y2, bendX, bendY, thick, baseColor, glow, cableShader, density)
        }

        val plugScale = cfg.bridgeCablePlugScale.coerceIn(0f, 2.5f)
        if (cfg.bridgeCableShowPlugs && plugScale > 0.05f) {
            val sStyle = cfg.bridgeCableStartPlugStyle.ifBlank { "aviator_gx16" }
            val eStyle = cfg.bridgeCableEndPlugStyle.ifBlank { "aviator_gx16" }
            val a1Deg = resolveBridgePlugAngleDeg(cfg.bridgeCableStartPlugAngle, x1, y1, (x1 + x2) * 0.5f + bendX, (y1 + y2) * 0.5f + bendY, defaultDeg = 0f)
            val a2Deg = resolveBridgePlugAngleDeg(cfg.bridgeCableEndPlugAngle, x2, y2, (x1 + x2) * 0.5f + bendX, (y1 + y2) * 0.5f + bendY, defaultDeg = 180f)
            drawTypedPlug(canvas, x1, y1, thick * plugScale, a1Deg, sStyle, baseColor, density)
            drawTypedPlug(canvas, x2, y2, thick * plugScale, a2Deg, eStyle, baseColor, density)
        }

        val glowStyle = cfg.bridgeCableGlowStyle
        val glowColor = if (cfg.bridgeCableGlowUseCustomColor) cfg.bridgeCableGlowColor else baseColor
        if (glowStyle != "off" && !pulsePath.isEmpty) {
            pathMeasure.setPath(pulsePath, false)
            val totalLen = pathMeasure.length
            // Always-on ambient glow layers (fiber core / neon halo)
            if (totalLen > 1f && (glowStyle == "fiber_core" || glowStyle == "neon_halo")) {
                val breathe = 0.72f + 0.28f * kotlin.math.sin((SystemClock.uptimeMillis() % 2400L) / 2400.0 * 2.0 * Math.PI).toFloat()
                val gAlpha = (0.35f + 0.55f * glow.coerceAtMost(1.2f)) * breathe
                paint.shader = null
                paint.style = Paint.Style.STROKE
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.ROUND
                if (glowStyle == "neon_halo") {
                    paint.strokeWidth = thick * 2.35f
                    paint.color = withAlpha(glowColor, (gAlpha * 0.28f).coerceAtMost(0.55f))
                    canvas.drawPath(pulsePath, paint)
                    paint.strokeWidth = thick * 1.45f
                    paint.color = withAlpha(glowColor, (gAlpha * 0.48f).coerceAtMost(0.75f))
                    canvas.drawPath(pulsePath, paint)
                    paint.strokeWidth = (thick * 0.26f).coerceAtLeast(1.4f * density)
                    paint.color = withAlpha(0xFFFFFFFF.toInt(), (gAlpha * 0.78f).coerceAtMost(0.95f))
                    canvas.drawPath(pulsePath, paint)
                } else {
                    paint.strokeWidth = thick * 0.85f
                    paint.color = withAlpha(glowColor, (gAlpha * 0.52f).coerceAtMost(0.75f))
                    canvas.drawPath(pulsePath, paint)
                    paint.strokeWidth = (thick * 0.22f).coerceAtLeast(1.2f * density)
                    paint.color = withAlpha(0xFFFFFFFF.toInt(), (gAlpha * 0.82f).coerceAtMost(0.95f))
                    canvas.drawPath(pulsePath, paint)
                }
                // Do NOT spam continuous 60-120fps full-keyboard redraws while idle!
                // Ambient glow still renders crisply on every draw/tap without delaying typing or suggestions.
            }

            if (cfg.bridgeCableTapPulse && totalLen > 1f) {
                val durationMs = cfg.bridgeCableTapSpeedMs.roundToInt().coerceIn(100, 950).toLong()
                val elapsed = SystemClock.uptimeMillis() - pulseStartMs
                if (elapsed in 0..durationMs) {
                    val t = elapsed / durationMs.toFloat()
                    val progress = if (pulseLeftToRight) t else (1f - t)
                    val alpha = (1f - t * t) * (0.76f + 0.24f * glow.coerceAtMost(1f))
                    val dir = if (pulseLeftToRight) 1f else -1f
                    paint.shader = null
                    when (glowStyle) {
                        "comet_orb" -> {
                            paint.style = Paint.Style.FILL
                            for (i in 0..6) {
                                val tp = (progress - dir * i * 0.036f).coerceIn(0f, 1f)
                                if (pathMeasure.getPosTan(totalLen * tp, samplePos, null)) {
                                    val frac = 1f - i / 7f
                                    paint.color = withAlpha(glowColor, alpha * frac * 0.52f)
                                    canvas.drawCircle(samplePos[0], samplePos[1], thick * (0.35f + frac * 0.85f), paint)
                                    if (i <= 2) {
                                        paint.color = withAlpha(0xFFFFFFFF.toInt(), alpha * frac * 0.96f)
                                        canvas.drawCircle(samplePos[0], samplePos[1], (thick * 0.34f * frac).coerceAtLeast(1.6f * density), paint)
                                    }
                                }
                            }
                        }
                        "plasma_bolt" -> {
                            val segStart = (progress - 0.18f).coerceIn(0f, 1f)
                            val segEnd = (progress + 0.18f).coerceIn(0f, 1f)
                            altPath.reset()
                            val steps = 10
                            var first = true
                            val seed = (elapsed / 28L).toInt()
                            for (i in 0..steps) {
                                val frac = segStart + (segEnd - segStart) * (i / steps.toFloat())
                                if (pathMeasure.getPosTan(totalLen * frac, samplePos, scratchTan)) {
                                    val nx = -scratchTan[1]
                                    val ny = scratchTan[0]
                                    val env = if (i == 0 || i == steps) 0f else 1f
                                    val hash = (((i * 37 + seed * 17) % 11) - 5) / 5f
                                    val jitter = hash * thick * 1.15f * env
                                    val px = samplePos[0] + nx * jitter
                                    val py = samplePos[1] + ny * jitter
                                    if (first) { altPath.moveTo(px, py); first = false } else altPath.lineTo(px, py)
                                }
                            }
                            paint.style = Paint.Style.STROKE
                            paint.strokeCap = Paint.Cap.ROUND
                            paint.strokeJoin = Paint.Join.ROUND
                            paint.strokeWidth = thick * 1.05f
                            paint.color = withAlpha(glowColor, alpha * 0.45f)
                            canvas.drawPath(altPath, paint)
                            paint.strokeWidth = (thick * 0.28f).coerceAtLeast(1.6f * density)
                            paint.color = withAlpha(0xFFFFFFFF.toInt(), alpha * 0.98f)
                            canvas.drawPath(altPath, paint)
                        }
                        "data_packets" -> {
                            paint.style = Paint.Style.STROKE
                            paint.strokeCap = Paint.Cap.ROUND
                            for (pIdx in 0..2) {
                                val head = (progress - dir * pIdx * 0.14f).coerceIn(0f, 1f)
                                val tail = (head - dir * 0.065f).coerceIn(0f, 1f)
                                val s0 = minOf(head, tail) * totalLen
                                val s1 = maxOf(head, tail) * totalLen
                                if (s1 - s0 > 1f) {
                                    altPath.reset()
                                    pathMeasure.getSegment(s0, s1, altPath, true)
                                    val pAlpha = alpha * (1f - pIdx * 0.22f)
                                    paint.strokeWidth = thick * 0.95f
                                    paint.color = withAlpha(glowColor, pAlpha * 0.50f)
                                    canvas.drawPath(altPath, paint)
                                    paint.strokeWidth = (thick * 0.34f).coerceAtLeast(1.8f * density)
                                    paint.color = withAlpha(0xFFFFFFFF.toInt(), pAlpha * 0.95f)
                                    canvas.drawPath(altPath, paint)
                                }
                            }
                        }
                        "dual_collision" -> {
                            paint.style = Paint.Style.FILL
                            val pA = (t * 0.52f).coerceIn(0f, 0.52f)
                            val pB = (1f - t * 0.52f).coerceIn(0.48f, 1f)
                            for (pos in floatArrayOf(pA, pB)) {
                                if (pathMeasure.getPosTan(totalLen * pos, samplePos, null)) {
                                    paint.color = withAlpha(glowColor, alpha * 0.52f)
                                    canvas.drawCircle(samplePos[0], samplePos[1], thick * 1.10f, paint)
                                    paint.color = withAlpha(0xFFFFFFFF.toInt(), alpha * 0.96f)
                                    canvas.drawCircle(samplePos[0], samplePos[1], (thick * 0.36f).coerceAtLeast(2f * density), paint)
                                }
                            }
                            if (t > 0.72f && pathMeasure.getPosTan(totalLen * 0.5f, samplePos, null)) {
                                val flash = (t - 0.72f) / 0.28f
                                paint.color = withAlpha(glowColor, (1f - flash) * 0.72f)
                                canvas.drawCircle(samplePos[0], samplePos[1], thick * (1.2f + flash * 1.9f), paint)
                                paint.color = withAlpha(0xFFFFFFFF.toInt(), (1f - flash) * 0.95f)
                                canvas.drawCircle(samplePos[0], samplePos[1], thick * (0.45f + flash * 0.6f), paint)
                            }
                        }
                        "heartbeat_wave" -> {
                            paint.style = Paint.Style.STROKE
                            paint.strokeCap = Paint.Cap.ROUND
                            for (waveIdx in 0..1) {
                                val wt = ((t - waveIdx * 0.22f).coerceIn(0f, 1f))
                                val wp = if (pulseLeftToRight) wt else (1f - wt)
                                val wAlpha = (1f - wt * wt) * 0.92f
                                val s0 = (wp - 0.09f).coerceIn(0f, 1f) * totalLen
                                val s1 = (wp + 0.09f).coerceIn(0f, 1f) * totalLen
                                if (s1 - s0 > 1f) {
                                    altPath.reset()
                                    pathMeasure.getSegment(s0, s1, altPath, true)
                                    paint.strokeWidth = thick * 1.45f
                                    paint.color = withAlpha(glowColor, wAlpha * 0.36f)
                                    canvas.drawPath(altPath, paint)
                                    paint.strokeWidth = (thick * 0.44f).coerceAtLeast(2f * density)
                                    paint.color = withAlpha(0xFFFFFFFF.toInt(), wAlpha * 0.92f)
                                    canvas.drawPath(altPath, paint)
                                }
                            }
                        }
                        "fiber_core", "neon_halo" -> {
                            // Bright surge traveling over the continuous glowing core
                            val s0 = (progress - 0.14f).coerceIn(0f, 1f) * totalLen
                            val s1 = (progress + 0.14f).coerceIn(0f, 1f) * totalLen
                            if (s1 - s0 > 1f) {
                                altPath.reset()
                                pathMeasure.getSegment(s0, s1, altPath, true)
                                paint.style = Paint.Style.STROKE
                                paint.strokeCap = Paint.Cap.ROUND
                                paint.strokeWidth = thick * 1.65f
                                paint.color = withAlpha(glowColor, alpha * 0.55f)
                                canvas.drawPath(altPath, paint)
                                paint.strokeWidth = (thick * 0.42f).coerceAtLeast(2f * density)
                                paint.color = withAlpha(0xFFFFFFFF.toInt(), alpha * 0.98f)
                                canvas.drawPath(altPath, paint)
                            }
                        }
                        else -> { // "spark_dot"
                            if (pathMeasure.getPosTan(totalLen * progress, samplePos, null)) {
                                paint.style = Paint.Style.FILL
                                paint.color = withAlpha(glowColor, alpha * 0.45f)
                                canvas.drawCircle(samplePos[0], samplePos[1], thick * 1.15f, paint)
                                paint.color = withAlpha(0xFFFFFFFF.toInt(), alpha * 0.96f)
                                canvas.drawCircle(samplePos[0], samplePos[1], (thick * 0.38f).coerceAtLeast(2.2f * density), paint)
                            }
                        }
                    }
                    viewForAnim?.postInvalidateOnAnimation()
                }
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

    private fun drawTrrsArmored(
        canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float,
        bendX: Float, bendY: Float, thick: Float, color: Int, glow: Float, density: Float
    ) {
        val cx = (x1 + x2) * 0.5f + bendX
        val cy = (y1 + y2) * 0.5f + bendY
        path.reset(); path.moveTo(x1, y1); path.quadTo(cx, cy, x2, y2); pulsePath.set(path)
        paint.style = Paint.Style.STROKE; paint.strokeCap = Paint.Cap.ROUND; paint.shader = null
        // Steel armor shadow
        paint.strokeWidth = thick * 1.12f; paint.color = 0xAA030508.toInt()
        canvas.save(); canvas.translate(0f, 2f * density); canvas.drawPath(path, paint); canvas.restore()
        // Brushed dark steel sleeve
        paint.strokeWidth = thick * 0.96f; paint.color = 0xFF334155.toInt(); canvas.drawPath(path, paint)
        // Ribbed armor segments
        paint.strokeWidth = thick * 0.88f; paint.color = 0xFF64748B.toInt()
        paint.pathEffect = DashPathEffect(floatArrayOf(2.8f * density, 2.2f * density), 0f)
        canvas.drawPath(path, paint); paint.pathEffect = null
        // Inner glowing center tracer line
        paint.strokeWidth = (thick * 0.22f).coerceAtLeast(1.2f * density)
        paint.color = withAlpha(color, (0.65f + 0.35f * glow).coerceAtMost(1f)); canvas.drawPath(path, paint)
    }

    private fun drawFiberOptic(
        canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float,
        bendX: Float, bendY: Float, thick: Float, color: Int, glow: Float, density: Float
    ) {
        val cx = (x1 + x2) * 0.5f + bendX
        val cy = (y1 + y2) * 0.5f + bendY
        paint.style = Paint.Style.STROKE; paint.strokeCap = Paint.Cap.ROUND; paint.shader = null
        val offsets = floatArrayOf(-thick * 0.55f, -thick * 0.18f, thick * 0.18f, thick * 0.55f)
        offsets.forEachIndexed { idx, off ->
            path.reset(); path.moveTo(x1, y1 + off * 0.5f); path.quadTo(cx + off * 0.4f, cy + off, x2, y2 + off * 0.5f)
            if (idx == 1) pulsePath.set(path)
            if (glow > 0.05f) {
                paint.strokeWidth = (thick * 0.52f).coerceAtLeast(2.2f * density)
                paint.color = withAlpha(color, 0.26f * glow); canvas.drawPath(path, paint)
            }
            paint.strokeWidth = (thick * 0.22f).coerceAtLeast(1.2f * density)
            paint.color = if (idx % 2 == 0) withAlpha(color, 0.96f) else withAlpha(0xFFFFFFFF.toInt(), 0.88f)
            canvas.drawPath(path, paint)
        }
    }

    private fun drawRibbonIde(
        canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float,
        bendX: Float, bendY: Float, thick: Float, color: Int, glow: Float, density: Float
    ) {
        val cx = (x1 + x2) * 0.5f + bendX
        val cy = (y1 + y2) * 0.5f + bendY
        paint.style = Paint.Style.STROKE; paint.strokeCap = Paint.Cap.BUTT; paint.shader = null
        path.reset(); path.moveTo(x1, y1); path.quadTo(cx, cy, x2, y2); pulsePath.set(path)
        paint.strokeWidth = thick * 1.45f; paint.color = 0xAA020408.toInt()
        canvas.save(); canvas.translate(0f, 2f * density); canvas.drawPath(path, paint); canvas.restore()
        paint.strokeWidth = thick * 1.38f; paint.color = 0xFF475569.toInt(); canvas.drawPath(path, paint)
        val rdx = x2 - x1; val rdy = y2 - y1
        val rlen = hypot(rdx, rdy).coerceAtLeast(1f)
        val rnx = -rdy / rlen; val rny = rdx / rlen
        for (i in -2..2) {
            val off = i * (thick * 0.24f)
            val ox = rnx * off; val oy = rny * off
            altPath.reset(); altPath.moveTo(x1 + ox, y1 + oy); altPath.quadTo(cx + ox, cy + oy, x2 + ox, y2 + oy)
            paint.strokeWidth = (thick * 0.14f).coerceAtLeast(0.8f * density)
            paint.color = if (i == -2) 0xFFEF4444.toInt() else withAlpha(if (i == 0) color else 0xFF94A3B8.toInt(), 0.92f)
            canvas.drawPath(altPath, paint)
        }
    }

    private fun drawUsbCBraid(
        canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float,
        bendX: Float, bendY: Float, thick: Float, color: Int, glow: Float, photoShader: Shader?, density: Float
    ) {
        val cx = (x1 + x2) * 0.5f + bendX
        val cy = (y1 + y2) * 0.5f + bendY
        path.reset(); path.moveTo(x1, y1); path.quadTo(cx, cy, x2, y2); pulsePath.set(path)
        strokeBraidedCable(canvas, path, thick * 1.15f, color, glow, photoShader, density)
        // Gold strain-relief collars near both ends
        scratchMeasure.setPath(path, false)
        paint.style = Paint.Style.FILL; paint.shader = null
        for (f in floatArrayOf(0.12f, 0.88f)) {
            if (scratchMeasure.getPosTan(scratchMeasure.length * f, scratchPos, null)) {
                val pos = scratchPos
                paint.color = 0xFFEAB308.toInt()
                canvas.drawCircle(pos[0], pos[1], (thick * 0.52f).coerceAtLeast(3f * density), paint)
                paint.color = 0xFF1F2937.toInt()
                canvas.drawCircle(pos[0], pos[1], (thick * 0.25f).coerceAtLeast(1.4f * density), paint)
            }
        }
    }

    private fun drawTwinCopper(
        canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float,
        bendX: Float, bendY: Float, thick: Float, color: Int, glow: Float, density: Float
    ) {
        val cx = (x1 + x2) * 0.5f + bendX
        val cy = (y1 + y2) * 0.5f + bendY
        val sep = thick * 0.58f
        paint.style = Paint.Style.STROKE; paint.strokeCap = Paint.Cap.ROUND; paint.shader = null
        val tdx = x2 - x1; val tdy = y2 - y1
        val tlen = hypot(tdx, tdy).coerceAtLeast(1f)
        val tnx = -tdy / tlen; val tny = tdx / tlen
        for (side in floatArrayOf(-sep, sep)) {
            val ox = tnx * side; val oy = tny * side
            path.reset(); path.moveTo(x1 + ox, y1 + oy); path.quadTo(cx + ox, cy + oy, x2 + ox, y2 + oy)
            if (side < 0f) pulsePath.set(path)
            paint.strokeWidth = thick * 0.48f; paint.color = 0xAA020408.toInt()
            canvas.save(); canvas.translate(0f, 1.8f * density); canvas.drawPath(path, paint); canvas.restore()
            paint.strokeWidth = thick * 0.42f; paint.color = if (side < 0f) 0xFFD97706.toInt() else 0xFFB45309.toInt()
            canvas.drawPath(path, paint)
            paint.strokeWidth = (thick * 0.14f).coerceAtLeast(0.8f * density); paint.color = 0xFFFDE68A.toInt()
            canvas.drawPath(path, paint)
        }
        // Insulator clamps aligned perpendicular to the cable tangent!
        path.reset(); path.moveTo(x1, y1); path.quadTo(cx, cy, x2, y2)
        scratchMeasure.setPath(path, false)
        paint.style = Paint.Style.FILL; paint.color = 0xFF1E293B.toInt()
        for (f in floatArrayOf(0.28f, 0.50f, 0.72f)) {
            if (scratchMeasure.getPosTan(scratchMeasure.length * f, scratchPos, scratchTan)) {
                val deg = Math.toDegrees(atan2(scratchTan[1].toDouble(), scratchTan[0].toDouble())).toFloat()
                canvas.save()
                canvas.translate(scratchPos[0], scratchPos[1])
                canvas.rotate(deg)
                plugRect.set(-2.6f * density, -sep - 2.2f * density, 2.6f * density, sep + 2.2f * density)
                canvas.drawRoundRect(plugRect, 1.5f * density, 1.5f * density, paint)
                canvas.restore()
            }
        }
    }

    private fun drawHelicalDna(
        canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float,
        bendX: Float, bendY: Float, coils: Int, amp: Float, thick: Float, color: Int, glow: Float, density: Float
    ) {
        val steps = (coils * 6).coerceIn(24, 96)
        helixPath1.reset(); helixPath2.reset(); val p1 = helixPath1; val p2 = helixPath2
        val cx = (x1 + x2) * 0.5f + bendX
        val cy = (y1 + y2) * 0.5f + bendY
        val dx = x2 - x1; val dy = y2 - y1
        val len = hypot(dx, dy).coerceAtLeast(1f)
        val nx = -dy / len; val ny = dx / len
        val waveAmp = (amp * 0.65f).coerceIn(4f * density, 18f * density)
        paint.style = Paint.Style.STROKE; paint.strokeCap = Paint.Cap.ROUND; paint.shader = null
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            val it = 1f - t
            val bx = it * it * x1 + 2f * it * t * cx + t * t * x2
            val by = it * it * y1 + 2f * it * t * cy + t * t * y2
            val s = kotlin.math.sin(t * Math.PI * 2.0 * (coils * 0.45)).toFloat() * waveAmp
            val ax = bx + nx * s; val ay = by + ny * s
            val qx = bx - nx * s; val qy = by - ny * s
            if (i == 0) { p1.moveTo(ax, ay); p2.moveTo(qx, qy) } else { p1.lineTo(ax, ay); p2.lineTo(qx, qy) }
            if (i % 6 == 0) {
                paint.strokeWidth = 1.1f * density; paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.45f)
                canvas.drawLine(ax, ay, qx, qy, paint)
            }
        }
        pulsePath.set(p1)
        paint.strokeWidth = thick * 0.46f; paint.color = withAlpha(color, 0.96f); canvas.drawPath(p1, paint)
        paint.color = withAlpha(0xFF38BDF8.toInt(), 0.92f); canvas.drawPath(p2, paint)
    }

    private fun drawChainLinks(
        canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float,
        bendX: Float, bendY: Float, thick: Float, color: Int, glow: Float, density: Float
    ) {
        val cx = (x1 + x2) * 0.5f + bendX
        val cy = (y1 + y2) * 0.5f + bendY
        path.reset(); path.moveTo(x1, y1); path.quadTo(cx, cy, x2, y2); pulsePath.set(path)
        paint.style = Paint.Style.STROKE; paint.strokeCap = Paint.Cap.SQUARE; paint.shader = null
        paint.strokeWidth = thick * 1.18f; paint.color = 0xAA020408.toInt()
        canvas.save(); canvas.translate(0f, 2f * density); canvas.drawPath(path, paint); canvas.restore()
        paint.strokeWidth = thick * 1.02f; paint.color = 0xFF1F2937.toInt()
        if (cachedChainDash1 == null || cachedChainDensity != density) {
            cachedChainDensity = density
            cachedChainDash1 = DashPathEffect(floatArrayOf(5.5f * density, 2.2f * density), 0f)
            cachedChainDash2 = DashPathEffect(floatArrayOf(2.4f * density, 5.3f * density), 1.5f * density)
        }
        paint.pathEffect = cachedChainDash1
        canvas.drawPath(path, paint)
        paint.strokeWidth = thick * 0.30f; paint.color = withAlpha(color, 0.92f)
        paint.pathEffect = cachedChainDash2
        canvas.drawPath(path, paint); paint.pathEffect = null
    }

    private fun drawPlasmaConduit(
        canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float,
        bendX: Float, bendY: Float, thick: Float, color: Int, glow: Float, density: Float
    ) {
        val cx = (x1 + x2) * 0.5f + bendX
        val cy = (y1 + y2) * 0.5f + bendY
        path.reset(); path.moveTo(x1, y1); path.quadTo(cx, cy, x2, y2); pulsePath.set(path)
        paint.style = Paint.Style.STROKE; paint.strokeCap = Paint.Cap.ROUND; paint.shader = null
        if (glow > 0.04f) {
            paint.strokeWidth = thick * 2.2f; paint.color = withAlpha(color, 0.25f * glow); canvas.drawPath(path, paint)
        }
        // Glass casing
        paint.strokeWidth = thick * 1.12f; paint.color = withAlpha(0xFF0F172A.toInt(), 0.72f); canvas.drawPath(path, paint)
        // Jagged electric plasma filament inside tube
        scratchMeasure.setPath(path, false)
        val m = scratchMeasure
        val pos = scratchPos
        val tan = scratchTan
        altPath.reset()
        val segs = 14
        for (i in 0..segs) {
            val f = i / segs.toFloat()
            if (m.getPosTan(m.length * f, pos, tan)) {
                val jitter = if (i == 0 || i == segs) 0f else (if (i % 2 == 0) 1f else -1f) * thick * 0.28f
                val px = pos[0] - tan[1] * jitter
                val py = pos[1] + tan[0] * jitter
                if (i == 0) altPath.moveTo(px, py) else altPath.lineTo(px, py)
            }
        }
        paint.strokeWidth = (thick * 0.34f).coerceAtLeast(1.8f * density); paint.color = withAlpha(color, 0.98f); canvas.drawPath(altPath, paint)
        paint.strokeWidth = (thick * 0.14f).coerceAtLeast(1.0f * density); paint.color = 0xFFFFFFFF.toInt(); canvas.drawPath(altPath, paint)
    }

    private fun drawZipTiedLoom(
        canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float,
        bendX: Float, bendY: Float, thick: Float, color: Int, glow: Float, density: Float
    ) {
        val cx = (x1 + x2) * 0.5f + bendX
        val cy = (y1 + y2) * 0.5f + bendY
        val palette = intArrayOf(color, 0xFFCBD5E1.toInt(), darken(color, 0.65f))
        paint.style = Paint.Style.STROKE; paint.strokeCap = Paint.Cap.ROUND; paint.shader = null
        val zdx = x2 - x1; val zdy = y2 - y1
        val zlen = hypot(zdx, zdy).coerceAtLeast(1f)
        val znx = -zdy / zlen; val zny = zdx / zlen
        for (i in -1..1) {
            val off = i * thick * 0.36f
            val ox = znx * off; val oy = zny * off
            path.reset(); path.moveTo(x1 + ox, y1 + oy); path.quadTo(cx + ox * 1.1f, cy + oy * 1.1f, x2 + ox, y2 + oy)
            if (i == 0) pulsePath.set(path)
            paint.strokeWidth = thick * 0.34f; paint.color = palette[i + 1]; canvas.drawPath(path, paint)
        }
        // Zip-tie collars aligned perpendicular to the cable tangent!
        scratchMeasure.setPath(pulsePath, false)
        paint.style = Paint.Style.FILL; paint.color = 0xFF0F172A.toInt()
        for (f in floatArrayOf(0.25f, 0.50f, 0.75f)) {
            if (scratchMeasure.getPosTan(scratchMeasure.length * f, scratchPos, scratchTan)) {
                val deg = Math.toDegrees(atan2(scratchTan[1].toDouble(), scratchTan[0].toDouble())).toFloat()
                canvas.save()
                canvas.translate(scratchPos[0], scratchPos[1])
                canvas.rotate(deg)
                plugRect.set(-1.8f * density, -thick * 0.68f, 1.8f * density, thick * 0.68f)
                canvas.drawRoundRect(plugRect, 1f * density, 1f * density, paint)
                canvas.restore()
            }
        }
    }

    private fun drawBungeeLoop(
        canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float,
        bendX: Float, bendY: Float, amp: Float, thick: Float, color: Int, glow: Float, photoShader: Shader?, density: Float
    ) {
        val cx = (x1 + x2) * 0.5f + bendX
        val drop = maxOf(22f * density, abs(bendY) + amp * 1.2f)
        path.reset(); path.moveTo(x1, y1); path.cubicTo(cx - 24f * density, y1 + drop, cx + 24f * density, y2 + drop, x2, y2)
        altPath.reset(); altPath.moveTo(x1, y1); altPath.cubicTo(cx - 12f * density, y1 + drop * 0.55f, cx + 12f * density, y2 + drop * 0.55f, x2, y2)
        pulsePath.set(path)
        strokeBraidedCable(canvas, altPath, thick * 0.45f, 0xFF64748B.toInt(), glow * 0.35f, photoShader, density)
        strokeBraidedCable(canvas, path, thick * 0.72f, color, glow, photoShader, density)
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

    private fun resolveBridgePlugAngleDeg(mode: String, x: Float, y: Float, cx: Float, cy: Float, defaultDeg: Float): Float = when (mode) {
        "right" -> 0f
        "down" -> 90f
        "left" -> 180f
        "up" -> -90f
        "follow" -> (atan2((cy - y).toDouble(), (cx - x).toDouble()) * 180.0 / Math.PI).toFloat()
        else -> defaultDeg
    }

    private fun drawTypedPlug(
        canvas: Canvas, edgeX: Float, y: Float,
        thick: Float, angleDeg: Float, rawStyle: String, color: Int, density: Float
    ) {
        val style = when (rawStyle) {
            "usb_c" -> "usb_c_boot"
            "hdmi" -> "hdmi_latch"
            "aviator" -> "aviator_gx16"
            else -> rawStyle
        }
        if (style == "bare") return
        val bodyW = (thick * 1.15f).coerceIn(5.5f * density, 22f * density)
        val bodyH = (thick * 1.05f).coerceIn(5.0f * density, 20f * density)
        val bootW = (thick * 0.65f).coerceIn(3.0f * density, 12f * density)
        val bootH = bodyH * 0.62f

        canvas.save()
        canvas.rotate(angleDeg, edgeX, y)

        // Recessed dark socket slot cut flush into wall (zero exposed pins!)
        val sockW = (4.2f * density).coerceAtLeast(bodyH * 0.36f)
        val sockH = when (style) {
            "hdmi_latch", "rj45_clip", "molex_4pin" -> bodyH * 1.50f
            "aux_35mm", "banana_plug" -> bodyH * 1.12f
            else -> bodyH * 1.36f
        }
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = 0xFF020408.toInt()
        canvas.drawRoundRect(edgeX - sockW * 0.85f, y - sockH * 0.5f, edgeX + sockW * 0.15f, y + sockH * 0.5f, 1.8f * density, 1.8f * density, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 0.95f * density
        paint.color = 0xBB94A3B8.toInt()
        canvas.drawRoundRect(edgeX - sockW * 0.85f, y - sockH * 0.5f, edgeX + sockW * 0.15f, y + sockH * 0.5f, 1.8f * density, 1.8f * density, paint)

        // Shadow under plug shell
        paint.style = Paint.Style.FILL
        paint.color = 0xAA020408.toInt()
        plugRect.set(edgeX - 0.3f * density, y - bodyH * 0.5f + 1.6f * density, edgeX + bodyW, y + bodyH * 0.5f + 1.6f * density)
        canvas.drawRoundRect(plugRect, 2.0f * density, 2.0f * density, paint)

        // Strain-relief boot
        plugRect.set(edgeX + bodyW - 0.6f * density, y - bootH * 0.5f, edgeX + bodyW + bootW, y + bootH * 0.5f)
        paint.color = 0xFF1A1F28.toInt()
        canvas.drawRoundRect(plugRect, 1.4f * density, 1.4f * density, paint)

        // Main shell tailored per connector type
        plugRect.set(edgeX - 0.3f * density, y - bodyH * 0.5f, edgeX + bodyW, y + bodyH * 0.5f)
        val bodyCol = when (style) {
            "usb_c_boot" -> 0xFF334155.toInt()
            "hdmi_latch" -> 0xFF1E293B.toInt()
            "dc_barrel" -> 0xFF0F172A.toInt()
            "rj45_clip" -> 0xFF475569.toInt()
            "molex_4pin" -> 0xFFD6D3D1.toInt()
            "aux_35mm" -> 0xFF78716C.toInt()
            "banana_plug" -> 0xFF1E293B.toInt()
            else -> 0xFF64748B.toInt() // aviator_gx16
        }
        paint.color = bodyCol
        canvas.drawRoundRect(plugRect, if (style == "usb_c_boot" || style == "aux_35mm") bodyH * 0.45f else 2.0f * density, if (style == "usb_c_boot" || style == "aux_35mm") bodyH * 0.45f else 2.0f * density, paint)

        // Signature detail band/collar per connector
        paint.style = Paint.Style.STROKE
        when (style) {
            "aviator_gx16" -> {
                paint.strokeWidth = 1.3f * density
                paint.color = 0xFFF59E0B.toInt()
                canvas.drawLine(edgeX + bodyW * 0.16f, plugRect.top + 0.6f * density, edgeX + bodyW * 0.16f, plugRect.bottom - 0.6f * density, paint)
                paint.strokeWidth = 0.8f * density
                paint.color = 0xFFCBD5E1.toInt()
                canvas.drawLine(edgeX + bodyW * 0.52f, plugRect.top + 0.8f * density, edgeX + bodyW * 0.52f, plugRect.bottom - 0.8f * density, paint)
                canvas.drawLine(edgeX + bodyW * 0.72f, plugRect.top + 0.8f * density, edgeX + bodyW * 0.72f, plugRect.bottom - 0.8f * density, paint)
            }
            "hdmi_latch" -> {
                paint.strokeWidth = 1.4f * density
                paint.color = withAlpha(color, 0.90f)
                canvas.drawLine(edgeX + bodyW * 0.25f, y, edgeX + bodyW * 0.78f, y, paint)
            }
            "rj45_clip" -> {
                paint.style = Paint.Style.FILL
                paint.color = 0xFFF59E0B.toInt()
                canvas.drawRect(edgeX + bodyW * 0.20f, plugRect.top - 1.3f * density, edgeX + bodyW * 0.58f, plugRect.top + 0.8f * density, paint)
                paint.style = Paint.Style.STROKE
            }
            "banana_plug" -> {
                paint.strokeWidth = 1.5f * density
                paint.color = withAlpha(color, 0.95f)
                canvas.drawLine(edgeX + bodyW * 0.35f, plugRect.top + 0.6f * density, edgeX + bodyW * 0.35f, plugRect.bottom - 0.6f * density, paint)
            }
            "molex_4pin" -> {
                paint.strokeWidth = 0.9f * density
                paint.color = 0xFF0F172A.toInt()
                canvas.drawLine(edgeX + bodyW * 0.33f, plugRect.top + 0.8f * density, edgeX + bodyW * 0.33f, plugRect.bottom - 0.8f * density, paint)
                canvas.drawLine(edgeX + bodyW * 0.66f, plugRect.top + 0.8f * density, edgeX + bodyW * 0.66f, plugRect.bottom - 0.8f * density, paint)
            }
            else -> {
                paint.strokeWidth = 1.2f * density
                paint.color = withAlpha(color, 0.90f)
                canvas.drawLine(edgeX + bodyW * 0.20f, plugRect.top + 0.8f * density, edgeX + bodyW * 0.20f, plugRect.bottom - 0.8f * density, paint)
            }
        }
        paint.strokeWidth = 0.9f * density
        paint.color = withAlpha(color, 0.80f)
        canvas.drawRoundRect(plugRect, 2.0f * density, 2.0f * density, paint)
        canvas.restore()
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

        // Recessed chassis socket flange so the plug looks physically seated INTO the keyboard wall!
        val sockW = (4.2f * density).coerceAtLeast(bodyH * 0.38f)
        val sockH = bodyH * 1.36f
        val sockLeft = if (facingRight) edgeX - sockW * 0.85f else edgeX - sockW * 0.15f
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = 0xFF020408.toInt()
        canvas.drawRoundRect(sockLeft, y - sockH * 0.5f, sockLeft + sockW, y + sockH * 0.5f, 1.8f * density, 1.8f * density, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.0f * density
        paint.color = 0xBB94A3B8.toInt()
        canvas.drawRoundRect(sockLeft, y - sockH * 0.5f, sockLeft + sockW, y + sockH * 0.5f, 1.8f * density, 1.8f * density, paint)

        // Molded connector shell seats dead-flush right into the dark recessed port slot (no exposed pin or gap!)
        val bodyLeft = if (facingRight) edgeX - 0.4f * density else edgeX - bodyW + 0.4f * density
        val bodyRight = bodyLeft + bodyW
        val bootLeft = if (facingRight) bodyRight - 0.6f * density else bodyLeft - bootW + 0.6f * density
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
