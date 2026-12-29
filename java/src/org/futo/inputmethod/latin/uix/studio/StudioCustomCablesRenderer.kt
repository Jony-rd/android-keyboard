package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import org.futo.inputmethod.keyboard.Keyboard
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Renders an unlimited list of user-positioned, add/remove-able cyberdeck cables
 * anywhere across the full keyboard canvas (including outer side margins & up toward the monitors!).
 * Features realistic twisty "braided_coil" cables, aviator coils, thick USB, ribbon, dual wires,
 * chunky connector plug boots, and glowing energy highlights with zero per-frame allocations.
 */
object StudioCustomCablesRenderer {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val altPath = Path()
    private val plugPath = Path()
    private val scratchRect = RectF()
    private var cachedBraidDensity = -1f
    private var cachedBraidDash: DashPathEffect? = null

    private fun getBraidDash(density: Float): DashPathEffect {
        if (cachedBraidDash == null || cachedBraidDensity != density) {
            cachedBraidDensity = density
            cachedBraidDash = DashPathEffect(floatArrayOf(2.8f * density, 2.4f * density), 0f)
        }
        return cachedBraidDash!!
    }

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    private fun lighten(color: Int, amt: Float): Int {
        val r = ((color ushr 16) and 0xFF)
        val g = ((color ushr 8) and 0xFF)
        val b = (color and 0xFF)
        val nr = (r + (255 - r) * amt).toInt().coerceIn(0, 255)
        val ng = (g + (255 - g) * amt).toInt().coerceIn(0, 255)
        val nb = (b + (255 - b) * amt).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
    }

    private fun evalQuad(t: Float, p0: Float, p1: Float, p2: Float): Float {
        val u = 1f - t
        return u * u * p0 + 2f * u * t * p1 + t * t * p2
    }

    private fun drawPlug(
        canvas: Canvas,
        x: Float,
        y: Float,
        angleRad: Float,
        plugStyle: String,
        accent: Int,
        density: Float
    ) {
        if (plugStyle == "bare") return
        val cosA = cos(angleRad)
        val sinA = sin(angleRad)
        val px = -sinA
        val py = cosA
        val (len, hw, bodyCol) = when (plugStyle) {
            "hdmi" -> Triple(10.5f * density, 5.2f * density, 0xFF1E293B.toInt())
            "aviator" -> Triple(11.5f * density, 5.5f * density, 0xFF64748B.toInt())
            else -> Triple(8.5f * density, 3.8f * density, 0xFF334155.toInt()) // usb_c
        }
        // Flush recessed dark socket slot on chassis wall (no exposed pin sticking out!)
        val sockThick = 3.2f * density
        val sockHw = hw * 1.24f
        plugPath.reset()
        plugPath.moveTo(x - cosA * sockThick + px * sockHw, y - sinA * sockThick + py * sockHw)
        plugPath.lineTo(x + cosA * 0.8f * density + px * sockHw, y + sinA * 0.8f * density + py * sockHw)
        plugPath.lineTo(x + cosA * 0.8f * density - px * sockHw, y + sinA * 0.8f * density - py * sockHw)
        plugPath.lineTo(x - cosA * sockThick - px * sockHw, y - sinA * sockThick - py * sockHw)
        plugPath.close()
        paint.pathEffect = null
        paint.style = Paint.Style.FILL
        paint.color = 0xFF020408.toInt()
        canvas.drawPath(plugPath, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 0.9f * density
        paint.color = 0xAA94A3B8.toInt()
        canvas.drawPath(plugPath, paint)

        val tipX = x - cosA * 0.4f * density
        val tipY = y - sinA * 0.4f * density
        val tailX = x + cosA * len * 0.92f
        val tailY = y + sinA * len * 0.92f

        plugPath.reset()
        plugPath.moveTo(tipX + px * hw, tipY + py * hw)
        plugPath.lineTo(tailX + px * hw, tailY + py * hw)
        plugPath.lineTo(tailX - px * hw, tailY - py * hw)
        plugPath.lineTo(tipX - px * hw, tipY - py * hw)
        plugPath.close()

        paint.pathEffect = null
        paint.style = Paint.Style.FILL
        paint.color = 0xCC020408.toInt()
        canvas.save()
        canvas.translate(0f, 1.4f * density)
        canvas.drawPath(plugPath, paint)
        canvas.restore()

        paint.color = bodyCol
        canvas.drawPath(plugPath, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.0f * density
        paint.color = 0x88E2E8F0.toInt()
        canvas.drawPath(plugPath, paint)

        // Accent band / metallic collar
        val mx = (tipX + tailX) * 0.5f
        val my = (tipY + tailY) * 0.5f
        paint.strokeWidth = if (plugStyle == "aviator") 2.2f * density else 1.5f * density
        paint.color = if (plugStyle == "aviator") 0xFFE2E8F0.toInt() else withAlpha(accent, 0.95f)
        canvas.drawLine(mx + px * hw * 0.85f, my + py * hw * 0.85f, mx - px * hw * 0.85f, my - py * hw * 0.85f, paint)
    }

    @JvmStatic
    fun drawAll(
        canvas: Canvas,
        keyboard: Keyboard?,
        context: Context,
        view: View?
    ) {
        if (keyboard == null || !keyboard.mId.mIsSplitLayout || StudioLiveMetrics.isOneHandedMode) return
        val cfg = StudioConfigStore.get(context)
        if (!cfg.customCablesEnabled || cfg.customCablesOverlayMode || cfg.customCables.isEmpty()) return

        val density = context.resources.displayMetrics.density
        val fullW = (view?.width?.toFloat() ?: 0f).let { if (it > 1f) it else keyboard.mOccupiedWidth.toFloat() }
        val fullH = (view?.height?.toFloat() ?: 0f).let { if (it > 1f) it else keyboard.mOccupiedHeight.toFloat() }
        if (fullW < 20f || fullH < 20f) return

        // Draw outside clip bounds ONLY if caller allows; canvas itself matches full view size
        for (item in cfg.customCables) {
            if (!item.enabled) continue
            val x1 = item.startX.coerceIn(-0.06f, 1.06f) * fullW
            val y1 = item.startY.coerceIn(-0.06f, 1.06f) * fullH
            val x2 = item.endX.coerceIn(-0.06f, 1.06f) * fullW
            val y2 = item.endY.coerceIn(-0.06f, 1.06f) * fullH
            val cx = (x1 + x2) * 0.5f + item.curveX * density
            val cy = (y1 + y2) * 0.5f + item.curveY * density
            val thick = item.thicknessDp.coerceIn(1.5f, 10f) * density
            val coils = item.coilCount.coerceIn(3, 22)
            val coilAmp = item.coilWidthDp.coerceIn(3f, 24f) * density
            val col = item.color
            val glow = item.glow.coerceIn(0f, 1f)

            paint.shader = null
            paint.pathEffect = null
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND

            when (item.style) {
                "braided_coil", "coiled" -> {
                    val steps = coils * 12
                    path.reset()
                    altPath.reset()
                    var first = true
                    val isBraided = (item.style == "braided_coil")
                    for (i in 0..steps) {
                        val t = i.toFloat() / steps.toFloat()
                        val px = evalQuad(t, x1, cx, x2)
                        val py = evalQuad(t, y1, cy, y2)
                        val tNext = (t + 0.01f).coerceAtMost(1f)
                        val dx = evalQuad(tNext, x1, cx, x2) - px
                        val dy = evalQuad(tNext, y1, cy, y2) - py
                        val len = hypot(dx, dy).coerceAtLeast(0.001f)
                        val nx = -dy / len
                        val ny = dx / len
                        val env = sin(t * PI).toFloat().coerceIn(0f, 1f)
                        val wave = sin(t * coils * 2.0 * PI).toFloat() * coilAmp * (0.18f + 0.82f * env)
                        val wx = px + nx * wave
                        val wy = py + ny * wave
                        if (first) {
                            path.moveTo(wx, wy)
                            if (isBraided) {
                                val wave2 = sin(t * coils * 2.0 * PI + PI).toFloat() * coilAmp * 0.62f * (0.18f + 0.82f * env)
                                altPath.moveTo(px + nx * wave2, py + ny * wave2)
                            }
                            first = false
                        } else {
                            path.lineTo(wx, wy)
                            if (isBraided) {
                                val wave2 = sin(t * coils * 2.0 * PI + PI).toFloat() * coilAmp * 0.62f * (0.18f + 0.82f * env)
                                altPath.lineTo(px + nx * wave2, py + ny * wave2)
                            }
                        }
                    }

                    // Ambient glow halo
                    if (glow > 0.04f) {
                        paint.strokeWidth = thick * 1.9f
                        paint.color = withAlpha(col, glow * 0.34f)
                        canvas.drawPath(path, paint)
                    }
                    // Ground drop shadow
                    paint.strokeWidth = thick * 1.05f
                    paint.color = 0xB0020408.toInt()
                    canvas.save()
                    canvas.translate(0f, 1.8f * density)
                    canvas.drawPath(path, paint)
                    canvas.restore()

                    // Main twisty coil strand
                    paint.strokeWidth = thick * 0.82f
                    paint.color = col
                    canvas.drawPath(path, paint)

                    // Second braided cross-twist strand!
                    if (isBraided) {
                        paint.strokeWidth = thick * 0.56f
                        paint.color = withAlpha(lighten(col, 0.25f), 0.88f)
                        paint.pathEffect = getBraidDash(density)
                        canvas.drawPath(altPath, paint)
                        paint.pathEffect = null
                    }

                    // Braided sleeve weave texture on main strand
                    if (isBraided) {
                        paint.strokeWidth = thick * 0.65f
                        paint.color = 0x55000000
                        paint.pathEffect = getBraidDash(density)
                        canvas.drawPath(path, paint)
                        paint.pathEffect = null
                    }

                    // Crisp specular top sheen
                    paint.strokeWidth = (thick * 0.22f).coerceAtLeast(1.0f * density)
                    paint.color = 0x88FFFFFF.toInt()
                    canvas.save()
                    canvas.translate(0f, -thick * 0.16f)
                    canvas.drawPath(path, paint)
                    canvas.restore()
                }
                "dual_wire" -> {
                    val off = thick * 0.72f
                    for (side in floatArrayOf(-off, off)) {
                        path.reset()
                        path.moveTo(x1 + side, y1)
                        path.quadTo(cx + side, cy, x2 + side, y2)
                        if (glow > 0.04f) {
                            paint.strokeWidth = thick * 1.4f
                            paint.color = withAlpha(col, glow * 0.30f)
                            canvas.drawPath(path, paint)
                        }
                        paint.strokeWidth = thick * 0.72f
                        paint.color = 0xAA020408.toInt()
                        canvas.save(); canvas.translate(0f, 1.5f * density); canvas.drawPath(path, paint); canvas.restore()
                        paint.strokeWidth = thick * 0.56f
                        paint.color = if (side < 0f) col else lighten(col, 0.28f)
                        canvas.drawPath(path, paint)
                    }
                }
                "ribbon" -> {
                    path.reset(); path.moveTo(x1, y1); path.quadTo(cx, cy, x2, y2)
                    paint.strokeCap = Paint.Cap.BUTT
                    paint.strokeWidth = thick * 1.65f; paint.color = 0xAA020408.toInt()
                    canvas.save(); canvas.translate(0f, 1.8f * density); canvas.drawPath(path, paint); canvas.restore()
                    paint.strokeWidth = thick * 1.5f; paint.color = 0xFF334155.toInt(); canvas.drawPath(path, paint)
                    paint.strokeWidth = (thick * 0.28f).coerceAtLeast(1.2f * density); paint.color = col; canvas.drawPath(path, paint)
                }
                else -> { // thick_usb
                    path.reset(); path.moveTo(x1, y1); path.quadTo(cx, cy, x2, y2)
                    if (glow > 0.04f) {
                        paint.strokeWidth = thick * 1.85f
                        paint.color = withAlpha(col, glow * 0.36f)
                        canvas.drawPath(path, paint)
                    }
                    paint.strokeWidth = thick * 1.15f; paint.color = 0xAA020408.toInt()
                    canvas.save(); canvas.translate(0f, 1.8f * density); canvas.drawPath(path, paint); canvas.restore()
                    paint.strokeWidth = thick * 0.95f; paint.color = col; canvas.drawPath(path, paint)
                    paint.strokeWidth = (thick * 0.24f).coerceAtLeast(1.1f * density); paint.color = 0x77FFFFFF; canvas.drawPath(path, paint)
                }
            }

            // Connector plug boots at both endpoints
            val startDir = item.startPlugAngle.ifBlank { item.plugAngle }
            val endDir = item.endPlugAngle.ifBlank { item.plugAngle }
            val startPlug = item.startPlugStyle.ifBlank { item.plugStyle }
            val endPlug = item.endPlugStyle.ifBlank { item.plugStyle }
            val a1 = StudioDeckOverlay.resolvePlugAngleRad(x1, y1, cx, cy, fullW, fullH, startDir)
            val a2 = StudioDeckOverlay.resolvePlugAngleRad(x2, y2, cx, cy, fullW, fullH, endDir)
            drawPlug(canvas, x1, y1, a1, startPlug, col, density)
            drawPlug(canvas, x2, y2, a2, endPlug, col, density)
        }
    }
}
