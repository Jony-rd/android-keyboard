package org.futo.inputmethod.latin.uix.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Single full-width, unclipped, touch-pass-through cyberdeck hardware overlay covering
 * BOTH the top monitor bar AND the keyboard underneath!
 *
 * Upgraded with:
 *  - Tight glossy spring coils (matching the bottom-center cyan aviator cable) + IRL dual/triple looms,
 *    quad flat ribbon, Y-splitters, corrugated power hoses & paracord-sleeved cables!
 *  - 9 ultra-detailed connector plugs seated into recessed chassis socket collars!
 *  - Crisp PC-style fan lighting (custom color, brightness, dual-tone, ice pulse, fire ember, smooth halo).
 *  - Unlimited add/remove side hardware modules: fans, dual fans, cooling vents, heat-pipes,
 *    USB-C glow hubs, mini OLED meters, toggle switch banks & 3.5mm audio jacks!
 */
object StudioDeckOverlay {

    val cableStyleOptions: List<Pair<String, String>> = listOf(
        "tight_coil" to "Tight Coil",
        "dual_coil" to "Dual Coil",
        "dual_braid" to "Dual Braid",
        "triple_loom" to "Triple Loom",
        "quad_ribbon" to "Quad Ribbon",
        "sleeved_thick" to "Sleeved USB",
        "braided_split_y" to "Y-Splitter",
        "power_hose" to "Flex Conduit"
    )

    val plugStyleOptions: List<Pair<String, String>> = listOf(
        "aviator_gx16" to "GX16 Aviator",
        "usb_c_boot" to "USB-C Boot",
        "hdmi_latch" to "HDMI Latch",
        "dc_barrel" to "DC Barrel",
        "rj45_clip" to "RJ45 Ethernet",
        "molex_4pin" to "Molex 4-Pin",
        "aux_35mm" to "3.5mm Aux",
        "banana_plug" to "Banana Plug",
        "bare" to "Bare Wire"
    )

    val sideModuleOptions: List<Pair<String, String>> = listOf(
        "fan" to "Cooling Fan",
        "dual_fan" to "Dual Fans",
        "vent" to "Exhaust Vent",
        "heatpipe" to "Heat-Pipe",
        "usb_hub" to "USB Glow Hub",
        "oled_meter" to "OLED Meter",
        "toggle_bank" to "Toggle Bank",
        "audio_jacks" to "Audio Jacks"
    )

    val fanModeOptions: List<Pair<String, String>> = listOf(
        "solid" to "Solid Color",
        "dual_tone" to "Dual Tone",
        "ice_pulse" to "Ice Pulse",
        "fire_ember" to "Fire Ember",
        "rainbow_ring" to "Smooth Halo"
    )

    private fun evalQuad(t: Float, p0: Float, p1: Float, p2: Float): Float {
        val u = 1f - t
        return u * u * p0 + 2f * u * t * p1 + t * t * p2
    }

    private fun lighten(c: Color, amt: Float): Color = Color(
        red = (c.red + (1f - c.red) * amt).coerceIn(0f, 1f),
        green = (c.green + (1f - c.green) * amt).coerceIn(0f, 1f),
        blue = (c.blue + (1f - c.blue) * amt).coerceIn(0f, 1f),
        alpha = c.alpha
    )

    private fun darken(c: Color, factor: Float): Color = Color(
        red = (c.red * factor).coerceIn(0f, 1f),
        green = (c.green * factor).coerceIn(0f, 1f),
        blue = (c.blue * factor).coerceIn(0f, 1f),
        alpha = c.alpha
    )

    private fun brighten(c: Color, b: Float): Color = Color(
        red = (c.red * b).coerceIn(0f, 1f),
        green = (c.green * b).coerceIn(0f, 1f),
        blue = (c.blue * b).coerceIn(0f, 1f),
        alpha = c.alpha
    )

    /** Resolves straight, flush connector angle so bending/sagging the wire NEVER twists the plug! */
    fun resolvePlugAngleRad(
        x: Float,
        y: Float,
        cx: Float,
        cy: Float,
        fullW: Float,
        fullH: Float,
        mode: String
    ): Float = when (mode) {
        "vertical" -> if (y < fullH * 0.5f) (PI / 2.0).toFloat() else (-PI / 2.0).toFloat()
        "horizontal" -> if (x < fullW * 0.5f) 0f else PI.toFloat()
        "follow" -> atan2(cy - y, cx - x)
        else -> {
            val nearMonitorBand = y in (fullH * 0.14f)..(fullH * 0.34f)
            val minSide = minOf(x, fullW - x)
            when {
                nearMonitorBand || y < fullH * 0.16f -> (PI / 2.0).toFloat()
                fullH - y < fullH * 0.10f -> (-PI / 2.0).toFloat()
                minSide < fullW * 0.12f -> if (x <= fullW - x) 0f else PI.toFloat()
                else -> (PI / 2.0).toFloat()
            }
        }
    }

    private fun normalizePlugStyle(raw: String): String = when (raw) {
        "usb_c" -> "usb_c_boot"
        "hdmi" -> "hdmi_latch"
        "aviator" -> "aviator_gx16"
        else -> raw
    }

    /** Ultra-detailed rigid connector plug seated INTO a recessed metallic chassis socket collar! */
    private fun DrawScope.drawPlugBoot(
        x: Float,
        y: Float,
        angleRad: Float,
        rawPlugStyle: String,
        accent: Color,
        d: Float
    ) {
        val plugStyle = normalizePlugStyle(rawPlugStyle)
        if (plugStyle == "bare") return
        val deg = (angleRad * 180.0 / PI).toFloat()

        rotate(degrees = deg, pivot = Offset(x, y)) {
            // 1. Recessed chassis socket flange sitting flush on the hardware surface!
            val flangeH = when (plugStyle) {
                "hdmi_latch", "rj45_clip", "molex_4pin" -> 13.5f * d
                "aviator_gx16" -> 12.2f * d
                else -> 10.6f * d
            }
            drawRoundRect(
                color = Color(0xFF06080C),
                topLeft = Offset(x - 3.6f * d, y - flangeH * 0.5f),
                size = Size(5.6f * d, flangeH),
                cornerRadius = CornerRadius(1.6f * d)
            )
            drawRoundRect(
                color = Color(0xFF94A3B8).copy(alpha = 0.72f),
                topLeft = Offset(x - 3.6f * d, y - flangeH * 0.5f),
                size = Size(5.6f * d, flangeH),
                cornerRadius = CornerRadius(1.6f * d),
                style = Stroke(width = 0.9f * d)
            )

            // 2. Connector body seated right INTO that socket!
            when (plugStyle) {
                "aviator_gx16" -> {
                    val len = 13.5f * d
                    val hw = 4.6f * d
                    drawRoundRect(Color.Black.copy(alpha = 0.7f), Offset(x - 1.5f * d, y - hw + 1.2f * d), Size(len, hw * 2f), CornerRadius(1.5f * d))
                    // Brushed silver knurled coupling nut
                    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE2E8F0), Color(0xFF64748B), Color(0xFF1E293B))), Offset(x - 1.2f * d, y - hw), Size(5.8f * d, hw * 2f), CornerRadius(1.2f * d))
                    // Knurl ridges
                    listOf(0.4f, 1.9f, 3.4f).forEach { ox ->
                        drawLine(Color(0xFF0F172A).copy(alpha = 0.55f), Offset(x + ox * d, y - hw + 0.8f * d), Offset(x + ox * d, y + hw - 0.8f * d), strokeWidth = 0.8f * d)
                    }
                    // Rear barrel + accent collar + spring strain relief
                    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF94A3B8), Color(0xFF334155))), Offset(x + 4.4f * d, y - hw * 0.78f), Size(6.4f * d, hw * 1.56f), CornerRadius(1.4f * d))
                    drawRect(accent.copy(alpha = 0.96f), Offset(x + 6.4f * d, y - hw * 0.78f), Size(1.6f * d, hw * 1.56f))
                    drawRoundRect(Color(0xFF0F172A), Offset(x + 10.6f * d, y - hw * 0.44f), Size(3.6f * d, hw * 0.88f), CornerRadius(1f * d))
                }

                "dc_barrel" -> {
                    // Classic black power jack with bright yellow/gold ferrule tip
                    drawRect(Color(0xFFFACC15), Offset(x - 2.2f * d, y - 2.8f * d), Size(3.2f * d, 5.6f * d))
                    drawRoundRect(Color(0xFF111827), Offset(x + 0.8f * d, y - 3.8f * d), Size(8.8f * d, 7.6f * d), CornerRadius(1.6f * d))
                    drawRoundRect(Color(0xFF64748B).copy(alpha = 0.55f), Offset(x + 0.8f * d, y - 3.8f * d), Size(8.8f * d, 7.6f * d), CornerRadius(1.6f * d), style = Stroke(0.8f * d))
                    drawRect(accent, Offset(x + 4.0f * d, y - 3.5f * d), Size(1.5f * d, 7.0f * d))
                    drawRoundRect(Color(0xFF0F172A), Offset(x + 9.4f * d, y - 1.9f * d), Size(3.2f * d, 3.8f * d), CornerRadius(0.9f * d))
                }

                "rj45_clip" -> {
                    // Wide transparent-smoked Ethernet plug with latch tab & link LED!
                    drawRoundRect(Color(0xFF0F172A), Offset(x - 1.2f * d, y - 5.2f * d), Size(10.8f * d, 10.4f * d), CornerRadius(1.5f * d))
                    drawRoundRect(Color(0xFF64748B).copy(alpha = 0.8f), Offset(x - 1.2f * d, y - 5.2f * d), Size(10.8f * d, 10.4f * d), CornerRadius(1.5f * d), style = Stroke(0.9f * d))
                    // Gold pin contact stripes
                    listOf(-3.0f, -1.0f, 1.0f, 3.0f).forEach { oy ->
                        drawLine(Color(0xFFF59E0B), Offset(x - 0.6f * d, y + oy * d), Offset(x + 2.2f * d, y + oy * d), strokeWidth = 0.9f * d)
                    }
                    // Tiny green link LED on socket flange!
                    drawCircle(Color(0xFF22C55E), radius = 1.1f * d, center = Offset(x + 6.4f * d, y - 3.1f * d))
                    drawRoundRect(Color(0xFF1E293B), Offset(x + 9.2f * d, y - 2.6f * d), Size(3.6f * d, 5.2f * d), CornerRadius(1f * d))
                }

                "molex_4pin" -> {
                    // Chunky industrial white/cream 4-pin power header with dual wire lanes
                    drawRoundRect(Color(0xFFE5E7EB), Offset(x - 1.2f * d, y - 5.4f * d), Size(9.2f * d, 10.8f * d), CornerRadius(1.4f * d))
                    drawRoundRect(Color(0xFF334155), Offset(x - 1.2f * d, y - 5.4f * d), Size(9.2f * d, 10.8f * d), CornerRadius(1.4f * d), style = Stroke(0.9f * d))
                    listOf(-3.0f, -1.0f, 1.0f, 3.0f).forEachIndexed { idx, oy ->
                        drawRect(if (idx == 0) Color(0xFFDC2626) else if (idx == 3) Color(0xFFFACC15) else Color(0xFF111827), Offset(x + 3.2f * d, y + (oy - 0.7f) * d), Size(4.6f * d, 1.4f * d))
                    }
                    drawRoundRect(Color(0xFF1E293B), Offset(x + 7.8f * d, y - 3.4f * d), Size(3.6f * d, 6.8f * d), CornerRadius(1f * d))
                }

                "aux_35mm" -> {
                    // Slim silver TRRS 3.5mm audio plug with dark insulation rings
                    drawRect(Color(0xFFE2E8F0), Offset(x - 2.6f * d, y - 1.8f * d), Size(4.0f * d, 3.6f * d))
                    drawRect(Color(0xFF0F172A), Offset(x - 0.8f * d, y - 1.8f * d), Size(0.8f * d, 3.6f * d))
                    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF475569), Color(0xFF0F172A))), Offset(x + 1.2f * d, y - 3.2f * d), Size(8.8f * d, 6.4f * d), CornerRadius(1.8f * d))
                    drawRect(accent, Offset(x + 6.4f * d, y - 3.0f * d), Size(1.3f * d, 6.0f * d))
                    drawRoundRect(Color(0xFF0F172A), Offset(x + 9.8f * d, y - 1.6f * d), Size(3.4f * d, 3.2f * d), CornerRadius(0.9f * d))
                }

                "banana_plug" -> {
                    // Lab/synth ribbed red/accent banana jack
                    drawRoundRect(accent, Offset(x - 1.0f * d, y - 3.5f * d), Size(9.4f * d, 7.0f * d), CornerRadius(2.0f * d))
                    listOf(1.2f, 3.4f, 5.6f).forEach { ox ->
                        drawLine(Color.Black.copy(alpha = 0.45f), Offset(x + ox * d, y - 3.2f * d), Offset(x + ox * d, y + 3.2f * d), strokeWidth = 0.9f * d)
                    }
                    drawRect(Color(0xFFFBBF24), Offset(x - 2.4f * d, y - 1.7f * d), Size(1.8f * d, 3.4f * d))
                    drawRoundRect(Color(0xFF111827), Offset(x + 8.2f * d, y - 1.9f * d), Size(3.2f * d, 3.8f * d), CornerRadius(0.9f * d))
                }

                "hdmi_latch" -> {
                    // Wide chamfered HDMI boot with grip ribs & glowing indicator strip
                    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF334155), Color(0xFF0F172A))), Offset(x - 1.2f * d, y - 5.2f * d), Size(11.4f * d, 10.4f * d), CornerRadius(1.5f * d))
                    drawRoundRect(Color(0xFF94A3B8).copy(alpha = 0.65f), Offset(x - 1.2f * d, y - 5.2f * d), Size(11.4f * d, 10.4f * d), CornerRadius(1.5f * d), style = Stroke(0.9f * d))
                    listOf(2.4f, 4.4f, 6.4f).forEach { ox ->
                        drawLine(Color(0xFF64748B).copy(alpha = 0.55f), Offset(x + ox * d, y - 4.0f * d), Offset(x + ox * d, y + 4.0f * d), strokeWidth = 0.9f * d)
                    }
                    drawRect(accent.copy(alpha = 0.95f), Offset(x + 8.0f * d, y - 3.8f * d), Size(1.6f * d, 7.6f * d))
                    drawRoundRect(Color(0xFF0F172A), Offset(x + 10.0f * d, y - 2.5f * d), Size(3.4f * d, 5.0f * d), CornerRadius(1f * d))
                }

                else -> { // usb_c_boot
                    drawRoundRect(Color(0xFFCBD5E1), Offset(x - 2.4f * d, y - 2.6f * d), Size(2.2f * d, 5.2f * d), CornerRadius(0.8f * d))
                    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF475569), Color(0xFF1E293B))), Offset(x - 0.6f * d, y - 3.8f * d), Size(9.4f * d, 7.6f * d), CornerRadius(1.8f * d))
                    drawRoundRect(Color(0xFFCBD5E1).copy(alpha = 0.6f), Offset(x - 0.6f * d, y - 3.8f * d), Size(9.4f * d, 7.6f * d), CornerRadius(1.8f * d), style = Stroke(0.85f * d))
                    drawRect(accent, Offset(x + 4.4f * d, y - 3.4f * d), Size(1.5f * d, 6.8f * d))
                    drawRoundRect(Color(0xFF0F172A), Offset(x + 8.6f * d, y - 2.0f * d), Size(3.4f * d, 4.0f * d), CornerRadius(0.9f * d))
                }
            }
        }
    }

    /** Glossy tight spring-coil path matching the crisp look of the bottom-center cyan aviator cable! */
    private fun DrawScope.strokeTightSpringCoil(
        wx1: Float, wy1: Float, cx: Float, cy: Float, wx2: Float, wy2: Float,
        coils: Int, coilAmp: Float, thick: Float, col: Color, glow: Float, d: Float
    ) {
        val steps = (coils * 14).coerceIn(60, 220)
        val p = Path()
        for (i in 0..steps) {
            val t = i.toFloat() / steps.toFloat()
            val px = evalQuad(t, wx1, cx, wx2)
            val py = evalQuad(t, wy1, cy, wy2)
            val tNext = (t + 0.01f).coerceAtMost(1f)
            val dx = evalQuad(tNext, wx1, cx, wx2) - px
            val dy = evalQuad(tNext, wy1, cy, wy2) - py
            val len = hypot(dx, dy).coerceAtLeast(0.001f)
            val nx = -dy / len
            val ny = dx / len
            val env = sin(t * PI).toFloat().coerceIn(0f, 1f)
            val wave = sin(t * coils * 2.0 * PI).toFloat() * coilAmp * (0.28f + 0.72f * env)
            // Slight helical forward lean makes it look like a REAL 3D cylindrical coiled cord!
            val tx = dx / len
            val ty = dy / len
            val lean = cos(t * coils * 2.0 * PI).toFloat() * coilAmp * 0.28f * env
            val sx = px + nx * wave + tx * lean
            val sy = py + ny * wave + ty * lean
            if (i == 0) p.moveTo(sx, sy) else p.lineTo(sx, sy)
        }
        if (glow > 0.04f) {
            drawPath(p, col.copy(alpha = glow * 0.34f), style = Stroke(thick * 2.1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        // Deep crisp dark outline separating each coil ring!
        drawPath(p, Color(0xFF04070B).copy(alpha = 0.88f), style = Stroke(thick * 1.32f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        // Rich shaded core
        drawPath(p, darken(col, 0.78f), style = Stroke(thick * 0.96f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        // Crisp glossy top-highlight streak
        drawPath(p, lighten(col, 0.42f).copy(alpha = 0.88f), style = Stroke((thick * 0.34f).coerceAtLeast(1.1f * d), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }

    private fun DrawScope.drawCustomCable(item: CustomCableItem, fullW: Float, fullH: Float, d: Float) {
        val x1 = item.startX.coerceIn(-0.04f, 1.04f) * fullW
        val y1 = item.startY.coerceIn(-0.04f, 1.04f) * fullH
        val x2 = item.endX.coerceIn(-0.04f, 1.04f) * fullW
        val y2 = item.endY.coerceIn(-0.04f, 1.04f) * fullH
        val cx = (x1 + x2) * 0.5f + item.curveX * d
        val cy = (y1 + y2) * 0.5f + item.curveY * d

        // Straight/flush plug directions FIRST, then launch wire straight out of each boot tail!
        val a1 = resolvePlugAngleRad(x1, y1, cx, cy, fullW, fullH, item.plugAngle)
        val a2 = resolvePlugAngleRad(x2, y2, cx, cy, fullW, fullH, item.plugAngle)
        val lead = if (item.plugStyle == "bare") 0f else 8.8f * d
        val wx1 = x1 + cos(a1) * lead
        val wy1 = y1 + sin(a1) * lead
        val wx2 = x2 + cos(a2) * lead
        val wy2 = y2 + sin(a2) * lead

        val thick = item.thicknessDp.coerceIn(1.5f, 10f) * d
        val coils = item.coilCount.coerceIn(4, 22)
        val coilAmp = item.coilWidthDp.coerceIn(3f, 16f) * d
        val col = Color(item.color)
        val glow = item.glow.coerceIn(0f, 1f)

        when (item.style) {
            "tight_coil", "braided_coil", "coiled" -> {
                strokeTightSpringCoil(wx1, wy1, cx, cy, wx2, wy2, coils, coilAmp, thick, col, glow, d)
            }

            "dual_coil" -> {
                // Two crisp parallel spring-coiled cables!
                val off = coilAmp * 0.72f
                val dx = wx2 - wx1
                val dy = wy2 - wy1
                val len = hypot(dx, dy).coerceAtLeast(1f)
                val nx = -dy / len
                val ny = dx / len
                strokeTightSpringCoil(wx1 - nx * off, wy1 - ny * off, cx - nx * off, cy - ny * off, wx2 - nx * off, wy2 - ny * off, coils, coilAmp * 0.6f, thick * 0.78f, col, glow, d)
                strokeTightSpringCoil(wx1 + nx * off, wy1 + ny * off, cx + nx * off, cy + ny * off, wx2 + nx * off, wy2 + ny * off, coils, coilAmp * 0.6f, thick * 0.78f, Color(0xFF94A3B8), glow * 0.4f, d)
            }

            "dual_braid", "dual_wire" -> {
                // Clean IRL twin parallel braided cables held with black cable zip-tie clips!
                val dx = wx2 - wx1
                val dy = wy2 - wy1
                val len = hypot(dx, dy).coerceAtLeast(1f)
                val nx = -dy / len
                val ny = dx / len
                val off = thick * 0.68f
                val dash = PathEffect.dashPathEffect(floatArrayOf(3.0f * d, 2.2f * d), 0f)
                listOf(-off to col, off to Color(0xFF64748B)).forEach { (shift, sc) ->
                    val p = Path().apply {
                        moveTo(wx1 + nx * shift, wy1 + ny * shift)
                        quadraticBezierTo(cx + nx * shift, cy + ny * shift, wx2 + nx * shift, wy2 + ny * shift)
                    }
                    if (glow > 0.04f && shift < 0f) {
                        drawPath(p, col.copy(alpha = glow * 0.34f), style = Stroke(thick * 1.9f, cap = StrokeCap.Round))
                    }
                    drawPath(p, Color.Black.copy(alpha = 0.78f), style = Stroke(thick * 1.05f, cap = StrokeCap.Round))
                    drawPath(p, sc, style = Stroke(thick * 0.76f, cap = StrokeCap.Round))
                    drawPath(p, Color.Black.copy(alpha = 0.30f), style = Stroke(thick * 0.72f, cap = StrokeCap.Round, pathEffect = dash))
                }
                // Crisp black zip-tie bands clamping both wires at 33% and 66%!
                listOf(0.33f, 0.67f).forEach { t ->
                    val mx = evalQuad(t, wx1, cx, wx2)
                    val my = evalQuad(t, wy1, cy, wy2)
                    drawLine(Color(0xFF0F172A), Offset(mx - nx * (off + thick * 0.65f), my - ny * (off + thick * 0.65f)), Offset(mx + nx * (off + thick * 0.65f), my + ny * (off + thick * 0.65f)), strokeWidth = 3.2f * d, cap = StrokeCap.Butt)
                    drawLine(Color(0xFF94A3B8).copy(alpha = 0.75f), Offset(mx - nx * (off + thick * 0.45f), my - ny * (off + thick * 0.45f)), Offset(mx + nx * (off + thick * 0.45f), my + ny * (off + thick * 0.45f)), strokeWidth = 1.1f * d, cap = StrokeCap.Butt)
                }
            }

            "triple_loom" -> {
                // Realistic 3-wire IRL harness bundled together with zip-ties!
                val dx = wx2 - wx1
                val dy = wy2 - wy1
                val len = hypot(dx, dy).coerceAtLeast(1f)
                val nx = -dy / len
                val ny = dx / len
                val step = thick * 0.78f
                val wireCols = listOf(-step to col, 0f to Color(0xFFCBD5E1), step to darken(col, 0.72f))
                wireCols.forEach { (shift, sc) ->
                    val p = Path().apply {
                        moveTo(wx1 + nx * shift, wy1 + ny * shift)
                        quadraticBezierTo(cx + nx * shift, cy + ny * shift, wx2 + nx * shift, wy2 + ny * shift)
                    }
                    if (glow > 0.04f && shift == 0f) {
                        drawPath(p, col.copy(alpha = glow * 0.32f), style = Stroke(thick * 3.0f, cap = StrokeCap.Round))
                    }
                    drawPath(p, Color.Black.copy(alpha = 0.80f), style = Stroke(thick * 0.86f, cap = StrokeCap.Round))
                    drawPath(p, sc, style = Stroke(thick * 0.56f, cap = StrokeCap.Round))
                }
                listOf(0.28f, 0.50f, 0.72f).forEach { t ->
                    val mx = evalQuad(t, wx1, cx, wx2)
                    val my = evalQuad(t, wy1, cy, wy2)
                    drawLine(Color(0xFF0F172A), Offset(mx - nx * (step + thick * 0.55f), my - ny * (step + thick * 0.55f)), Offset(mx + nx * (step + thick * 0.55f), my + ny * (step + thick * 0.55f)), strokeWidth = 3.0f * d, cap = StrokeCap.Butt)
                }
            }

            "quad_ribbon", "ribbon" -> {
                // 4-wire flat cyberdeck IDE ribbon cable with colored pin-1 stripe!
                val dx = wx2 - wx1
                val dy = wy2 - wy1
                val len = hypot(dx, dy).coerceAtLeast(1f)
                val nx = -dy / len
                val ny = dx / len
                val p = Path().apply { moveTo(wx1, wy1); quadraticBezierTo(cx, cy, wx2, wy2) }
                drawPath(p, Color(0xFF020408).copy(alpha = 0.85f), style = Stroke(thick * 2.45f, cap = StrokeCap.Butt))
                drawPath(p, Color(0xFF334155), style = Stroke(thick * 2.15f, cap = StrokeCap.Butt))
                listOf(-0.78f, -0.26f, 0.26f, 0.78f).forEachIndexed { idx, frac ->
                    val shift = thick * frac
                    val lp = Path().apply {
                        moveTo(wx1 + nx * shift, wy1 + ny * shift)
                        quadraticBezierTo(cx + nx * shift, cy + ny * shift, wx2 + nx * shift, wy2 + ny * shift)
                    }
                    drawPath(lp, if (idx == 0) col else Color(0xFF64748B), style = Stroke((thick * 0.34f).coerceAtLeast(1.0f * d), cap = StrokeCap.Butt))
                }
            }

            "braided_split_y" -> {
                // Y-splitter: 2 thin side branches converging into one thick trunk with collar!
                val mx = evalQuad(0.48f, wx1, cx, wx2)
                val my = evalQuad(0.48f, wy1, cy, wy2)
                val dx = wx2 - wx1
                val dy = wy2 - wy1
                val len = hypot(dx, dy).coerceAtLeast(1f)
                val nx = -dy / len
                val ny = dx / len
                val spread = thick * 1.65f
                listOf(-spread, spread).forEach { sh ->
                    val br = Path().apply {
                        moveTo(wx1 + nx * sh, wy1 + ny * sh)
                        quadraticBezierTo((wx1 + mx) * 0.5f + nx * sh * 0.45f, (wy1 + my) * 0.5f + ny * sh * 0.45f, mx, my)
                    }
                    drawPath(br, Color.Black.copy(alpha = 0.78f), style = Stroke(thick * 0.85f, cap = StrokeCap.Round))
                    drawPath(br, if (sh < 0f) col else Color(0xFF94A3B8), style = Stroke(thick * 0.58f, cap = StrokeCap.Round))
                }
                val trunk = Path().apply { moveTo(mx, my); quadraticBezierTo((mx + wx2) * 0.5f, (my + wy2) * 0.5f, wx2, wy2) }
                if (glow > 0.04f) {
                    drawPath(trunk, col.copy(alpha = glow * 0.34f), style = Stroke(thick * 2.0f, cap = StrokeCap.Round))
                }
                drawPath(trunk, Color.Black.copy(alpha = 0.80f), style = Stroke(thick * 1.25f, cap = StrokeCap.Round))
                drawPath(trunk, col, style = Stroke(thick * 0.92f, cap = StrokeCap.Round))
                // Metallic Y-splitter collar
                drawCircle(Color(0xFF334155), radius = thick * 0.95f, center = Offset(mx, my))
                drawCircle(Color(0xFFCBD5E1), radius = thick * 0.95f, center = Offset(mx, my), style = Stroke(1.0f * d))
            }

            "power_hose" -> {
                // Chunky corrugated industrial flex conduit tube!
                val p = Path().apply { moveTo(wx1, wy1); quadraticBezierTo(cx, cy, wx2, wy2) }
                val ribDash = PathEffect.dashPathEffect(floatArrayOf(2.4f * d, 2.4f * d), 0f)
                if (glow > 0.04f) {
                    drawPath(p, col.copy(alpha = glow * 0.32f), style = Stroke(thick * 2.2f, cap = StrokeCap.Round))
                }
                drawPath(p, Color(0xFF06090D), style = Stroke(thick * 1.6f, cap = StrokeCap.Round))
                drawPath(p, Color(0xFF334155), style = Stroke(thick * 1.32f, cap = StrokeCap.Round))
                drawPath(p, col.copy(alpha = 0.85f), style = Stroke(thick * 1.15f, cap = StrokeCap.Butt, pathEffect = ribDash))
            }

            else -> { // sleeved_thick / thick_usb
                val p = Path().apply { moveTo(wx1, wy1); quadraticBezierTo(cx, cy, wx2, wy2) }
                val weave = PathEffect.dashPathEffect(floatArrayOf(3.2f * d, 2.0f * d), 0f)
                if (glow > 0.04f) {
                    drawPath(p, col.copy(alpha = glow * 0.36f), style = Stroke(thick * 2.0f, cap = StrokeCap.Round))
                }
                drawPath(p, Color.Black.copy(alpha = 0.80f), style = Stroke(thick * 1.24f, cap = StrokeCap.Round))
                drawPath(p, col, style = Stroke(thick * 0.98f, cap = StrokeCap.Round))
                drawPath(p, Color.Black.copy(alpha = 0.25f), style = Stroke(thick * 0.92f, cap = StrokeCap.Round, pathEffect = weave))
                drawPath(p, Color.White.copy(alpha = 0.42f), style = Stroke((thick * 0.24f).coerceAtLeast(1.1f * d), cap = StrokeCap.Round))
            }
        }

        // Plug boots drawn cleanly on top, straight & seated into recessed chassis sockets!
        drawPlugBoot(x1, y1, a1, item.plugStyle, col, d)
        drawPlugBoot(x2, y2, a2, item.plugStyle, col, d)
    }

    private fun resolveFanRingColor(
        mode: String,
        baseCol: Color,
        brightness: Float,
        rgbPhase: Float,
        segIndex: Int,
        segCount: Int
    ): Color {
        val lit = brighten(baseCol, brightness)
        return when (mode) {
            "rainbow_ring" -> {
                val hue = ((rgbPhase + segIndex * (360f / segCount)) % 360f + 360f) % 360f
                Color.hsv(hue, 0.78f, (0.95f * brightness).coerceIn(0.25f, 1.0f))
            }
            "dual_tone" -> if (segIndex < segCount / 2) lit else brighten(Color(0xFF38BDF8), brightness)
            "ice_pulse" -> {
                val wave = 0.62f + 0.38f * sin((rgbPhase * 2f) * PI / 180.0).toFloat()
                brighten(Color(0xFF38BDF8), brightness * wave)
            }
            "fire_ember" -> {
                val wave = 0.65f + 0.35f * sin((rgbPhase * 2.2f + segIndex * 28f) * PI / 180.0).toFloat()
                val fire = if (segIndex % 2 == 0) Color(0xFFF97316) else Color(0xFFFACC15)
                brighten(fire, brightness * wave)
            }
            else -> lit // "solid"
        }
    }

    /** Crisp real-PC style cooling fan: dark anodized shroud + sleek smoked blades + crisp outer LED halo! */
    private fun DrawScope.drawCrispFan(
        center: Offset,
        radius: Float,
        spinDeg: Float,
        rgbPhase: Float,
        baseCol: Color,
        mode: String,
        brightness: Float,
        glow: Float,
        d: Float
    ) {
        val housing = radius * 1.14f
        val primaryRing = resolveFanRingColor(mode, baseCol, brightness, rgbPhase, 0, 12)

        if (glow > 0.04f) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primaryRing.copy(alpha = (0.48f * glow * brightness).coerceAtMost(0.68f)), Color.Transparent),
                    center = center,
                    radius = radius * 1.68f
                ),
                center = center,
                radius = radius * 1.68f
            )
        }

        // Square dark brushed aluminum housing
        drawRoundRect(
            color = Color(0xFF0A0D12).copy(alpha = 0.96f),
            topLeft = Offset(center.x - housing, center.y - housing),
            size = Size(housing * 2f, housing * 2f),
            cornerRadius = CornerRadius(4.2f * d)
        )
        drawRoundRect(
            color = Color(0xFF64748B).copy(alpha = 0.78f),
            topLeft = Offset(center.x - housing, center.y - housing),
            size = Size(housing * 2f, housing * 2f),
            cornerRadius = CornerRadius(4.2f * d),
            style = Stroke(width = 1.05f * d)
        )

        // 4 corner hex screws
        val sr = housing * 0.78f
        listOf(
            Offset(center.x - sr, center.y - sr),
            Offset(center.x + sr, center.y - sr),
            Offset(center.x - sr, center.y + sr),
            Offset(center.x + sr, center.y + sr)
        ).forEach { s ->
            drawCircle(Color(0xFFCBD5E1), radius = 1.45f * d, center = s)
            drawCircle(Color(0xFF0F172A), radius = 0.6f * d, center = s)
        }

        // Dark circular bore
        drawCircle(Color(0xFF030508), radius = radius * 0.93f, center = center)

        // Sleek dark/frosted curved 7-blade impeller (catches subtle colored reflection — NOT muddy rainbow!)
        rotate(degrees = spinDeg, pivot = center) {
            val bladeFill = darken(lighten(primaryRing, 0.25f), 0.38f).copy(alpha = 0.92f)
            for (i in 0 until 7) {
                rotate(degrees = i * (360f / 7f), pivot = center) {
                    val bp = Path().apply {
                        moveTo(center.x + radius * 0.22f, center.y - radius * 0.08f)
                        quadraticBezierTo(center.x + radius * 0.60f, center.y - radius * 0.34f, center.x + radius * 0.87f, center.y - radius * 0.06f)
                        lineTo(center.x + radius * 0.83f, center.y + radius * 0.20f)
                        quadraticBezierTo(center.x + radius * 0.48f, center.y + radius * 0.12f, center.x + radius * 0.22f, center.y + radius * 0.14f)
                        close()
                    }
                    drawPath(bp, bladeFill)
                    drawPath(bp, primaryRing.copy(alpha = (0.34f * brightness).coerceAtMost(0.65f)), style = Stroke(0.7f * d))
                }
            }
        }

        // Crisp glowing outer LED halo ring!
        val segs = if (mode == "solid") 1 else 16
        val sweep = 360f / segs
        for (i in 0 until segs) {
            val c = resolveFanRingColor(mode, baseCol, brightness, rgbPhase, i, segs)
            drawArc(
                color = c,
                startAngle = i * sweep,
                sweepAngle = sweep + 1.2f,
                useCenter = false,
                topLeft = Offset(center.x - radius * 0.92f, center.y - radius * 0.92f),
                size = Size(radius * 1.84f, radius * 1.84f),
                style = Stroke(width = (2.5f * d).coerceAtLeast(2.0f))
            )
        }

        // Metallic center hub cap + glowing center dot
        drawCircle(Color(0xFF1E293B), radius = radius * 0.30f, center = center)
        drawCircle(Brush.radialGradient(listOf(Color(0xFFE2E8F0), Color(0xFF475569)), center = Offset(center.x - radius * 0.06f, center.y - radius * 0.06f), radius = radius * 0.28f), radius = radius * 0.23f, center = center)
        drawCircle(primaryRing, radius = radius * 0.09f, center = center)
    }

    private fun DrawScope.drawIndustrialVent(center: Offset, w: Float, h: Float, col: Color, glow: Float, d: Float) {
        val left = center.x - w * 0.5f
        val top = center.y - h * 0.5f
        drawRoundRect(Color(0xFF0A0D13).copy(alpha = 0.95f), Offset(left, top), Size(w, h), CornerRadius(3.5f * d))
        drawRoundRect(Color(0xFF64748B).copy(alpha = 0.85f), Offset(left, top), Size(w, h), CornerRadius(3.5f * d), style = Stroke(1.1f * d))
        val pad = 3.0f * d
        val slitW = (w - pad * 2f).coerceAtLeast(4f)
        var y = top + 5.0f * d
        while (y < top + h - 3.5f * d) {
            if (glow > 0.04f) {
                drawLine(col.copy(alpha = 0.62f * glow), Offset(left + pad, y + 1.2f * d), Offset(left + pad + slitW, y - 0.6f * d), strokeWidth = 2.0f * d, cap = StrokeCap.Round)
            }
            drawLine(Color(0xFF020408), Offset(left + pad, y), Offset(left + pad + slitW, y - 1.8f * d), strokeWidth = 2.2f * d, cap = StrokeCap.Round)
            drawLine(Color(0xFF94A3B8).copy(alpha = 0.72f), Offset(left + pad, y - 1.0f * d), Offset(left + pad + slitW, y - 2.8f * d), strokeWidth = 0.9f * d, cap = StrokeCap.Round)
            y += 5.8f * d
        }
        drawCircle(Color(0xFFCBD5E1), 1.2f * d, Offset(center.x, top + 2.6f * d))
        drawCircle(Color(0xFFCBD5E1), 1.2f * d, Offset(center.x, top + h - 2.6f * d))
    }

    private fun DrawScope.drawHeatpipeRadiator(center: Offset, w: Float, h: Float, col: Color, glow: Float, d: Float) {
        val left = center.x - w * 0.5f
        val top = center.y - h * 0.5f
        drawRoundRect(Color(0xFF10141C).copy(alpha = 0.95f), Offset(left, top), Size(w, h), CornerRadius(3f * d))
        listOf(0.28f, 0.72f).forEach { frac ->
            val px = left + w * frac
            drawLine(Color(0xFFD97706), Offset(px, top + 2f * d), Offset(px, top + h - 2f * d), strokeWidth = 3.2f * d, cap = StrokeCap.Round)
            drawLine(Color(0xFFFDE68A).copy(alpha = 0.7f), Offset(px - 0.6f * d, top + 3f * d), Offset(px - 0.6f * d, top + h - 3f * d), strokeWidth = 0.9f * d)
        }
        var fy = top + 4f * d
        while (fy < top + h - 3f * d) {
            drawLine(Color(0xFF94A3B8).copy(alpha = 0.85f), Offset(left + 1.5f * d, fy), Offset(left + w - 1.5f * d, fy), strokeWidth = 1.4f * d)
            fy += 4.5f * d
        }
        if (glow > 0.04f) {
            drawRoundRect(col.copy(alpha = 0.58f * glow), Offset(left, top), Size(w, h), CornerRadius(3f * d), style = Stroke(1.3f * d))
        }
    }

    private fun DrawScope.drawUsbHubModule(center: Offset, w: Float, h: Float, col: Color, glow: Float, d: Float) {
        val left = center.x - w * 0.5f
        val top = center.y - h * 0.5f
        if (glow > 0.04f) {
            drawRoundRect(col.copy(alpha = 0.28f * glow), Offset(left - 2.5f * d, top - 2.5f * d), Size(w + 5f * d, h + 5f * d), CornerRadius(5f * d))
        }
        drawRoundRect(Color(0xFF0E131B), Offset(left, top), Size(w, h), CornerRadius(3.5f * d))
        drawRoundRect(col.copy(alpha = 0.8f), Offset(left, top), Size(w, h), CornerRadius(3.5f * d), style = Stroke(1.0f * d))
        // 3 stacked glowing USB-C / USB-A ports + status dots
        listOf(0.24f, 0.50f, 0.76f).forEach { frac ->
            val py = top + h * frac
            drawRoundRect(Color(0xFF020408), Offset(left + 3.2f * d, py - 3.2f * d), Size(w - 6.4f * d, 6.4f * d), CornerRadius(2.0f * d))
            drawLine(col, Offset(left + 5.2f * d, py), Offset(left + w - 5.2f * d, py), strokeWidth = 1.6f * d, cap = StrokeCap.Round)
        }
    }

    private fun DrawScope.drawOledMeter(center: Offset, w: Float, h: Float, col: Color, glow: Float, d: Float) {
        val left = center.x - w * 0.5f
        val top = center.y - h * 0.5f
        drawRoundRect(Color(0xFF1E293B), Offset(left, top), Size(w, h), CornerRadius(3.2f * d))
        drawRoundRect(Color(0xFF041016), Offset(left + 2.2f * d, top + 2.2f * d), Size(w - 4.4f * d, h - 4.4f * d), CornerRadius(2f * d))
        // Glowing mini waveform / level meter bars!
        listOf(0.85f, 0.55f, 0.92f, 0.40f, 0.72f).forEachIndexed { idx, frac ->
            val by = top + 6f * d + idx * ((h - 12f * d) / 5f)
            val bw = (w - 8f * d) * frac
            drawLine(col.copy(alpha = 0.5f + 0.5f * glow), Offset(left + 4f * d, by), Offset(left + 4f * d + bw, by), strokeWidth = 2.0f * d, cap = StrokeCap.Round)
        }
        drawRoundRect(col.copy(alpha = 0.65f), Offset(left, top), Size(w, h), CornerRadius(3.2f * d), style = Stroke(0.9f * d))
    }

    private fun DrawScope.drawToggleBank(center: Offset, w: Float, h: Float, col: Color, d: Float) {
        val left = center.x - w * 0.5f
        val top = center.y - h * 0.5f
        drawRoundRect(Color(0xFF1F242D), Offset(left, top), Size(w, h), CornerRadius(3f * d))
        drawRoundRect(Color(0xFF64748B), Offset(left, top), Size(w, h), CornerRadius(3f * d), style = Stroke(0.9f * d))
        listOf(0.26f, 0.50f, 0.74f).forEachIndexed { idx, frac ->
            val sy = top + h * frac
            drawCircle(Color(0xFF0B0F17), 3.4f * d, Offset(center.x, sy))
            drawCircle(Color(0xFFCBD5E1), 2.0f * d, Offset(center.x, sy), style = Stroke(0.8f * d))
            val on = (idx != 1)
            drawLine(if (on) Color(0xFFE2E8F0) else Color(0xFF64748B), Offset(center.x, sy), Offset(center.x + (if (on) 3.6f else -3.6f) * d, sy - 1.5f * d), strokeWidth = 1.6f * d, cap = StrokeCap.Round)
            drawCircle(if (on) col else Color(0xFF475569), 1.0f * d, Offset(left + 3.2f * d, sy))
        }
    }

    private fun DrawScope.drawAudioJacks(center: Offset, w: Float, h: Float, col: Color, d: Float) {
        val left = center.x - w * 0.5f
        val top = center.y - h * 0.5f
        drawRoundRect(Color(0xFF181C24), Offset(left, top), Size(w, h), CornerRadius(3f * d))
        drawRoundRect(Color(0xFF64748B), Offset(left, top), Size(w, h), CornerRadius(3f * d), style = Stroke(0.9f * d))
        listOf(0.25f to Color(0xFF22C55E), 0.50f to col, 0.75f to Color(0xFFEC4899)).forEach { (frac, ring) ->
            val jy = top + h * frac
            drawCircle(ring, 4.2f * d, Offset(center.x, jy))
            drawCircle(Color(0xFFE2E8F0), 3.0f * d, Offset(center.x, jy))
            drawCircle(Color(0xFF020408), 1.8f * d, Offset(center.x, jy))
        }
    }

    @Composable
    fun FullWidthOverlay(
        cfg: StudioDesignConfig,
        modifier: Modifier = Modifier
    ) {
        val showCables = cfg.customCablesOverlayMode && cfg.customCablesEnabled && cfg.customCables.isNotEmpty()
        val showLegacyFan = cfg.sideFanEnabled && cfg.sideFanStyle != "off"
        val showModules = cfg.sideModulesEnabled && cfg.sideModules.isNotEmpty()
        if (!showCables && !showLegacyFan && !showModules) return

        val anyModuleSpins = showModules && cfg.sideModules.any { it.enabled && it.speed > 0.02f && (it.style == "fan" || it.style == "dual_fan") }
        val legacySpins = showLegacyFan && cfg.sideFanSpeed > 0.02f && (cfg.sideFanStyle == "argb_fan" || cfg.sideFanStyle == "dual_mini_fans" || cfg.sideFanStyle == "cyber_vents_fan")
        val needsAnim = anyModuleSpins || legacySpins || (showLegacyFan && cfg.sideFanMode != "solid")

        var spinDeg by remember { mutableFloatStateOf(0f) }
        var rgbPhase by remember { mutableFloatStateOf(0f) }

        LaunchedEffect(needsAnim, cfg.sideFanSpeed, cfg.sideFanMode) {
            if (!needsAnim) return@LaunchedEffect
            var lastNs = 0L
            while (true) {
                withFrameNanos { now ->
                    if (lastNs == 0L) {
                        lastNs = now
                    } else if (now - lastNs >= 32_000_000L) {
                        val dt = ((now - lastNs) / 1_000_000_000f).coerceAtMost(0.1f)
                        lastNs = now
                        spinDeg = (spinDeg + dt * 210f * cfg.sideFanSpeed.coerceAtLeast(0.6f)) % 360f
                        rgbPhase = (rgbPhase + dt * 65f) % 360f
                    }
                }
            }
        }

        Canvas(modifier = modifier.graphicsLayer { clip = false }) {
            val d = 1.dp.toPx()
            val fullW = size.width
            val fullH = size.height
            if (fullW < 20f || fullH < 20f) return@Canvas

            // 1. Unlimited custom side hardware modules (fans on top + vents on bottom + hubs + meters!)
            if (showModules) {
                cfg.sideModules.forEach { mod ->
                    if (!mod.enabled) return@forEach
                    val cx = mod.x.coerceIn(0.01f, 0.99f) * fullW
                    val cy = mod.y.coerceIn(0.04f, 0.96f) * fullH
                    val r = (mod.sizeDp.coerceIn(16f, 56f) * 0.5f) * d
                    val mCol = Color(mod.color)
                    val br = mod.brightness.coerceIn(0.3f, 1.6f)
                    val gl = mod.glow.coerceIn(0f, 1f)
                    val modSpin = if (mod.speed > 0.02f) (spinDeg * mod.speed / cfg.sideFanSpeed.coerceAtLeast(0.6f)) else 0f
                    when (mod.style) {
                        "fan" -> drawCrispFan(Offset(cx, cy), r, modSpin, rgbPhase, mCol, cfg.sideFanMode, br, gl, d)
                        "dual_fan" -> {
                            val mr = r * 0.72f
                            val gap = mr * 1.30f
                            drawLine(Color(0xFFD97706), Offset(cx, cy - gap), Offset(cx, cy + gap), strokeWidth = 3.0f * d)
                            drawCrispFan(Offset(cx, cy - gap), mr, modSpin, rgbPhase, mCol, cfg.sideFanMode, br, gl, d)
                            drawCrispFan(Offset(cx, cy + gap), mr, -modSpin * 1.12f, rgbPhase + 120f, mCol, cfg.sideFanMode, br, gl, d)
                        }
                        "vent" -> drawIndustrialVent(Offset(cx, cy), r * 1.45f, r * 3.1f, brighten(mCol, br), gl, d)
                        "heatpipe" -> drawHeatpipeRadiator(Offset(cx, cy), r * 1.35f, r * 3.1f, brighten(mCol, br), gl, d)
                        "usb_hub" -> drawUsbHubModule(Offset(cx, cy), r * 1.38f, r * 2.8f, brighten(mCol, br), gl, d)
                        "oled_meter" -> drawOledMeter(Offset(cx, cy), r * 1.45f, r * 2.5f, brighten(mCol, br), gl, d)
                        "toggle_bank" -> drawToggleBank(Offset(cx, cy), r * 1.38f, r * 2.8f, brighten(mCol, br), d)
                        "audio_jacks" -> drawAudioJacks(Offset(cx, cy), r * 1.32f, r * 2.8f, brighten(mCol, br), d)
                    }
                }
            }

            // 2. Classic symmetrical side fan/vent quick-rig (if enabled alongside or instead of modules)
            if (showLegacyFan) {
                val sides = when (cfg.sideFanSides) {
                    "left" -> listOf(true)
                    "right" -> listOf(false)
                    else -> listOf(true, false)
                }
                val fanR = (cfg.sideFanSizeDp.coerceIn(20f, 64f) * 0.5f) * d
                val offX = cfg.sideFanOffsetXDp * d
                val cy = (cfg.sideFanY.coerceIn(0.28f, 0.88f)) * fullH
                val mode = if (cfg.sideFanArgb && cfg.sideFanMode == "solid") "rainbow_ring" else cfg.sideFanMode
                val baseCol = Color(cfg.sideFanColor)
                val br = cfg.sideFanBrightness.coerceIn(0.3f, 1.6f)
                val glow = cfg.sideFanGlow.coerceIn(0f, 1f)
                sides.forEach { isLeft ->
                    val cx = if (isLeft) (fanR + offX).coerceAtLeast(fanR * 0.45f)
                    else (fullW - fanR - offX).coerceAtMost(fullW - fanR * 0.45f)
                    when (cfg.sideFanStyle) {
                        "argb_fan" -> drawCrispFan(Offset(cx, cy), fanR, spinDeg, rgbPhase, baseCol, mode, br, glow, d)
                        "dual_mini_fans" -> {
                            val mr = fanR * 0.72f
                            val gap = mr * 1.30f
                            drawLine(Color(0xFFD97706), Offset(cx, cy - gap), Offset(cx, cy + gap), strokeWidth = 3.2f * d)
                            drawCrispFan(Offset(cx, cy - gap), mr, spinDeg, rgbPhase, baseCol, mode, br, glow, d)
                            drawCrispFan(Offset(cx, cy + gap), mr, -spinDeg * 1.12f, rgbPhase + 140f, baseCol, mode, br, glow, d)
                        }
                        "industrial_vent" -> drawIndustrialVent(Offset(cx, cy), fanR * 1.45f, fanR * 4.2f, brighten(baseCol, br), glow, d)
                        "heatpipe_vent" -> drawHeatpipeRadiator(Offset(cx, cy), fanR * 1.35f, fanR * 4.0f, brighten(baseCol, br), glow, d)
                        "cyber_vents_fan" -> {
                            drawIndustrialVent(Offset(cx, cy - fanR * 1.35f), fanR * 1.55f, fanR * 2.1f, brighten(baseCol, br), glow, d)
                            drawCrispFan(Offset(cx, cy + fanR * 0.95f), fanR * 0.88f, spinDeg, rgbPhase, baseCol, mode, br, glow, d)
                        }
                    }
                }
            }

            // 3. Full-width unclipped IRL multi-strand & tight spring-coil cables connecting monitors <-> fans <-> keys!
            if (showCables) {
                cfg.customCables.forEach { item ->
                    if (item.enabled) drawCustomCable(item, fullW, fullH, d)
                }
            }
        }
    }

    /** Live mini preview of fans, vents & modules inside Studio Designer */
    @Composable
    fun SideRigPreview(cfg: StudioDesignConfig, modifier: Modifier = Modifier) {
        Box(modifier = modifier) {
            FullWidthOverlay(
                cfg = cfg.copy(
                    customCablesEnabled = false,
                    sideFanY = 0.50f,
                    sideFanSizeDp = cfg.sideFanSizeDp.coerceIn(22f, 40f),
                    sideModules = cfg.sideModules.map { it.copy(sizeDp = it.sizeDp.coerceIn(18f, 26f)) }
                ),
                modifier = Modifier.matchParentSize()
            )
        }
    }
}
