package org.futo.inputmethod.latin.uix.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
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
import android.graphics.Paint
import android.graphics.Typeface
import java.util.Calendar
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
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
        "amp_lamp" to "Amp Jewel Light",
        "vu_meter" to "Warm VU Meter",
        "vacuum_tube" to "Vacuum Tube",
        "fan" to "Cooling Fan",
        "dual_fan" to "Dual Fans",
        "vent" to "Exhaust Vent",
        "heatpipe" to "Heat-Pipe",
        "usb_hub" to "USB Glow Hub",
        "led_ladder" to "LED Peak Ladder",
        "oscilloscope" to "CRT Oscilloscope",
        "nixie_wpm" to "Plasma Speed Tube",
        "cassette_reel" to "Mini Tape Reels",
        "oled_meter" to "OLED Meter",
        "desk_clock" to "Amber Desk Clock",
        "campfire_lamp" to "Hearth Lantern",
        "rotary_knob" to "Brass Audio Knob",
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

    private fun evalCubic(t: Float, p0: Float, c1: Float, c2: Float, p3: Float): Float {
        val u = 1f - t
        val u2 = u * u
        val t2 = t * t
        return u2 * u * p0 + 3f * u2 * t * c1 + 3f * u * t2 * c2 + t2 * t * p3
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

    /** Resolves independent straight, flush connector angle per endpoint (wire exits OUT along this angle). */
    fun resolvePlugAngleRad(
        x: Float,
        y: Float,
        cx: Float,
        cy: Float,
        fullW: Float,
        fullH: Float,
        mode: String
    ): Float = when (mode) {
        "down" -> (PI / 2.0).toFloat()
        "up" -> (-PI / 2.0).toFloat()
        "right" -> 0f
        "left" -> PI.toFloat()
        "vertical" -> if (y < fullH * 0.5f) (PI / 2.0).toFloat() else (-PI / 2.0).toFloat()
        "horizontal" -> if (x < fullW * 0.5f) 0f else PI.toFloat()
        "follow" -> atan2(cy - y, cx - x)
        else -> {
            val nx = (x / fullW.coerceAtLeast(1f))
            val ny = (y / fullH.coerceAtLeast(1f))
            when {
                // Bottom edge of monitor bar -> plug exits straight DOWN
                ny in 0.16f..0.33f -> (PI / 2.0).toFloat()
                // Bottom edge of keyboard -> exits UP
                ny >= 0.90f -> (-PI / 2.0).toFloat()
                // Outer left side wall of left split -> exits LEFT into side margin
                nx in 0.09f..0.18f -> PI.toFloat()
                // Outer right side wall of right split -> exits RIGHT into side margin
                nx in 0.82f..0.91f -> 0f
                // Left margin fans/vents -> exits RIGHT toward keyboard
                nx < 0.09f -> 0f
                // Right margin fans/vents -> exits LEFT toward keyboard
                nx > 0.91f -> PI.toFloat()
                // Inner split walls -> face toward center gap
                nx in 0.40f..0.485f -> 0f
                nx in 0.515f..0.60f -> PI.toFloat()
                // Fallback: snap to nearest cardinal direction toward control point
                else -> {
                    val ang = atan2(cy - y, cx - x)
                    val q = kotlin.math.round(ang / (PI / 2.0)) * (PI / 2.0)
                    q.toFloat()
                }
            }
        }
    }

    private fun normalizePlugStyle(raw: String): String = when (raw) {
        "usb_c" -> "usb_c_boot"
        "hdmi" -> "hdmi_latch"
        "aviator" -> "aviator_gx16"
        else -> raw
    }

    /**
     * Flush seated connector plug:
     * - Dark recessed chassis port slot + chamfered metallic bezel sits FLAT on the hardware wall.
     * - Molded plug housing starts right at the port face (x = 0) and extends purely outward.
     * - ZERO exposed metal pins, prongs, blades, or tips visible outside the socket!
     */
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
            // 1. Flush dark recessed socket cavity cut INTO the hardware surface (pins live inside here, hidden!)
            val flangeH = when (plugStyle) {
                "hdmi_latch", "rj45_clip", "molex_4pin" -> 13.8f * d
                "aviator_gx16" -> 12.6f * d
                "aux_35mm", "banana_plug" -> 9.6f * d
                else -> 11.2f * d
            }
            val sockW = 4.6f * d
            // Outer bezel rim sitting flush on the chassis
            drawRoundRect(
                color = Color(0xFF020407),
                topLeft = Offset(x - sockW + 1.0f * d, y - flangeH * 0.5f),
                size = Size(sockW, flangeH),
                cornerRadius = CornerRadius(1.8f * d)
            )
            // Subtle dark interior slot lip shadow
            drawRoundRect(
                color = Color(0xFF94A3B8).copy(alpha = 0.78f),
                topLeft = Offset(x - sockW + 1.0f * d, y - flangeH * 0.5f),
                size = Size(sockW, flangeH),
                cornerRadius = CornerRadius(1.8f * d),
                style = Stroke(width = 0.95f * d)
            )
            // Tiny dark recessed port shadow line right where the plug enters the socket
            drawLine(
                color = Color.Black,
                start = Offset(x + 0.1f * d, y - flangeH * 0.42f),
                end = Offset(x + 0.1f * d, y + flangeH * 0.42f),
                strokeWidth = 1.4f * d
            )

            // 2. Molded connector shell seated flush at x = 0 extending outward (NO exposed pins!)
            when (plugStyle) {
                "aviator_gx16" -> {
                    val len = 12.8f * d
                    val hw = 4.6f * d
                    drawRoundRect(Color.Black.copy(alpha = 0.65f), Offset(x, y - hw + 1.1f * d), Size(len, hw * 2f), CornerRadius(1.4f * d))
                    // Brushed silver knurled coupling nut threaded flush against bulkhead
                    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE2E8F0), Color(0xFF64748B), Color(0xFF1E293B))), Offset(x, y - hw), Size(5.0f * d, hw * 2f), CornerRadius(1.1f * d))
                    listOf(1.2f, 2.5f, 3.8f).forEach { ox ->
                        drawLine(Color(0xFF0F172A).copy(alpha = 0.55f), Offset(x + ox * d, y - hw + 0.8f * d), Offset(x + ox * d, y + hw - 0.8f * d), strokeWidth = 0.8f * d)
                    }
                    // Rear barrel + accent ring + ribbed strain relief
                    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF94A3B8), Color(0xFF334155))), Offset(x + 4.8f * d, y - hw * 0.78f), Size(5.6f * d, hw * 1.56f), CornerRadius(1.3f * d))
                    drawRect(accent.copy(alpha = 0.96f), Offset(x + 6.5f * d, y - hw * 0.76f), Size(1.5f * d, hw * 1.52f))
                    drawRoundRect(Color(0xFF0F172A), Offset(x + 10.2f * d, y - hw * 0.44f), Size(3.8f * d, hw * 0.88f), CornerRadius(1.0f * d))
                }

                "dc_barrel" -> {
                    // Molded right-seated power barrel plug (metal tip hidden inside socket!)
                    drawRoundRect(Color(0xFF111827), Offset(x, y - 3.9f * d), Size(9.4f * d, 7.8f * d), CornerRadius(1.5f * d))
                    drawRoundRect(Color(0xFF64748B).copy(alpha = 0.65f), Offset(x, y - 3.9f * d), Size(9.4f * d, 7.8f * d), CornerRadius(1.5f * d), style = Stroke(0.85f * d))
                    drawRect(Color(0xFFFACC15).copy(alpha = 0.95f), Offset(x + 1.4f * d, y - 3.5f * d), Size(1.2f * d, 7.0f * d))
                    drawRect(accent, Offset(x + 4.6f * d, y - 3.5f * d), Size(1.5f * d, 7.0f * d))
                    drawRoundRect(Color(0xFF0F172A), Offset(x + 9.2f * d, y - 1.9f * d), Size(3.6f * d, 3.8f * d), CornerRadius(0.9f * d))
                }

                "rj45_clip" -> {
                    // Flush-seated smoked Ethernet boot with molded clip & link LED (gold pins hidden inside jack!)
                    drawRoundRect(Color(0xFF0F172A), Offset(x, y - 5.1f * d), Size(10.0f * d, 10.2f * d), CornerRadius(1.4f * d))
                    drawRoundRect(Color(0xFF64748B).copy(alpha = 0.82f), Offset(x, y - 5.1f * d), Size(10.0f * d, 10.2f * d), CornerRadius(1.4f * d), style = Stroke(0.9f * d))
                    // Molded anti-snag rubber boot tab + grip ridges
                    listOf(2.8f, 4.6f).forEach { ox ->
                        drawLine(Color(0xFF475569), Offset(x + ox * d, y - 3.8f * d), Offset(x + ox * d, y + 3.8f * d), strokeWidth = 0.9f * d)
                    }
                    // Tiny green link LED on the jack housing
                    drawCircle(Color(0xFF22C55E), radius = 1.15f * d, center = Offset(x + 6.9f * d, y - 3.0f * d))
                    drawRoundRect(Color(0xFF1E293B), Offset(x + 9.8f * d, y - 2.6f * d), Size(3.8f * d, 5.2f * d), CornerRadius(1.0f * d))
                }

                "molex_4pin" -> {
                    // Flush industrial 4-pin power housing with rear wire harness colors (metal pins hidden inside header!)
                    drawRoundRect(Color(0xFFE5E7EB), Offset(x, y - 5.3f * d), Size(8.8f * d, 10.6f * d), CornerRadius(1.3f * d))
                    drawRoundRect(Color(0xFF334155), Offset(x, y - 5.3f * d), Size(8.8f * d, 10.6f * d), CornerRadius(1.3f * d), style = Stroke(0.9f * d))
                    listOf(-3.0f, -1.0f, 1.0f, 3.0f).forEachIndexed { idx, oy ->
                        drawRect(
                            if (idx == 0) Color(0xFFDC2626) else if (idx == 3) Color(0xFFFACC15) else Color(0xFF111827),
                            Offset(x + 4.4f * d, y + (oy - 0.7f) * d),
                            Size(3.8f * d, 1.4f * d)
                        )
                    }
                    drawRoundRect(Color(0xFF1E293B), Offset(x + 8.6f * d, y - 3.4f * d), Size(3.8f * d, 6.8f * d), CornerRadius(1.0f * d))
                }

                "aux_35mm" -> {
                    // Flush panel-jack barrel plug (TRRS metal pin hidden completely inside the socket!)
                    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF64748B), Color(0xFF0F172A))), Offset(x, y - 3.2f * d), Size(9.4f * d, 6.4f * d), CornerRadius(1.6f * d))
                    drawRoundRect(Color(0xFF94A3B8).copy(alpha = 0.65f), Offset(x, y - 3.2f * d), Size(9.4f * d, 6.4f * d), CornerRadius(1.6f * d), style = Stroke(0.8f * d))
                    drawRect(accent, Offset(x + 5.8f * d, y - 3.0f * d), Size(1.3f * d, 6.0f * d))
                    drawRoundRect(Color(0xFF0F172A), Offset(x + 9.2f * d, y - 1.6f * d), Size(3.6f * d, 3.2f * d), CornerRadius(0.9f * d))
                }

                "banana_plug" -> {
                    // Flush shrouded lab banana boot (gold pin hidden inside insulating turret jack!)
                    drawRoundRect(accent, Offset(x, y - 3.5f * d), Size(9.0f * d, 7.0f * d), CornerRadius(1.8f * d))
                    listOf(2.0f, 4.2f, 6.4f).forEach { ox ->
                        drawLine(Color.Black.copy(alpha = 0.45f), Offset(x + ox * d, y - 3.2f * d), Offset(x + ox * d, y + 3.2f * d), strokeWidth = 0.9f * d)
                    }
                    drawRoundRect(Color(0xFF111827), Offset(x + 8.8f * d, y - 1.9f * d), Size(3.4f * d, 3.8f * d), CornerRadius(0.9f * d))
                }

                "hdmi_latch" -> {
                    // Flush chamfered HDMI boot seated tight into bezel port (blades completely hidden!)
                    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF334155), Color(0xFF0F172A))), Offset(x, y - 5.2f * d), Size(10.8f * d, 10.4f * d), CornerRadius(1.4f * d))
                    drawRoundRect(Color(0xFF94A3B8).copy(alpha = 0.68f), Offset(x, y - 5.2f * d), Size(10.8f * d, 10.4f * d), CornerRadius(1.4f * d), style = Stroke(0.9f * d))
                    listOf(2.6f, 4.6f, 6.6f).forEach { ox ->
                        drawLine(Color(0xFF64748B).copy(alpha = 0.55f), Offset(x + ox * d, y - 4.0f * d), Offset(x + ox * d, y + 4.0f * d), strokeWidth = 0.9f * d)
                    }
                    drawRect(accent.copy(alpha = 0.95f), Offset(x + 7.8f * d, y - 3.8f * d), Size(1.5f * d, 7.6f * d))
                    drawRoundRect(Color(0xFF0F172A), Offset(x + 10.6f * d, y - 2.5f * d), Size(3.6f * d, 5.0f * d), CornerRadius(1.0f * d))
                }

                else -> { // usb_c_boot: aluminum shell seated dead-flush inside socket (NO exposed silver metal tip!)
                    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF475569), Color(0xFF1E293B))), Offset(x, y - 3.8f * d), Size(9.2f * d, 7.6f * d), CornerRadius(1.7f * d))
                    drawRoundRect(Color(0xFFCBD5E1).copy(alpha = 0.65f), Offset(x, y - 3.8f * d), Size(9.2f * d, 7.6f * d), CornerRadius(1.7f * d), style = Stroke(0.85f * d))
                    drawRect(accent, Offset(x + 4.4f * d, y - 3.4f * d), Size(1.5f * d, 6.8f * d))
                    drawRoundRect(Color(0xFF0F172A), Offset(x + 9.0f * d, y - 2.0f * d), Size(3.6f * d, 4.0f * d), CornerRadius(0.9f * d))
                }
            }
        }
    }

    /** Glossy tight spring-coil path following a cubic Bezier so both ends exit straight from their boots! */
    private fun DrawScope.strokeTightSpringCoilCubic(
        wx1: Float, wy1: Float, c1x: Float, c1y: Float, c2x: Float, c2y: Float, wx2: Float, wy2: Float,
        coils: Int, coilAmp: Float, thick: Float, col: Color, glow: Float, d: Float
    ) {
        val steps = (coils * 12).coerceIn(56, 180)
        val p = Path()
        for (i in 0..steps) {
            val t = i.toFloat() / steps.toFloat()
            val px = evalCubic(t, wx1, c1x, c2x, wx2)
            val py = evalCubic(t, wy1, c1y, c2y, wy2)
            val tNext = (t + 0.01f).coerceAtMost(1f)
            val dx = evalCubic(tNext, wx1, c1x, c2x, wx2) - px
            val dy = evalCubic(tNext, wy1, c1y, c2y, wy2) - py
            val len = hypot(dx, dy).coerceAtLeast(0.001f)
            val nx = -dy / len
            val ny = dx / len
            // Smooth zero-amplitude envelope at both ends so coil transitions cleanly into straight boot tails!
            val env = sin(t * PI).toFloat().coerceIn(0f, 1f)
            val wave = sin(t * coils * 2.0 * PI).toFloat() * coilAmp * (env * env * 0.15f + env * 0.85f)
            val tx = dx / len
            val ty = dy / len
            val lean = cos(t * coils * 2.0 * PI).toFloat() * coilAmp * 0.24f * env
            val sx = px + nx * wave + tx * lean
            val sy = py + ny * wave + ty * lean
            if (i == 0) p.moveTo(sx, sy) else p.lineTo(sx, sy)
        }
        if (glow > 0.04f) {
            drawPath(p, col.copy(alpha = glow * 0.34f), style = Stroke(thick * 2.1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        drawPath(p, Color(0xFF04070B).copy(alpha = 0.88f), style = Stroke(thick * 1.32f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(p, darken(col, 0.78f), style = Stroke(thick * 0.96f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(p, lighten(col, 0.42f).copy(alpha = 0.88f), style = Stroke((thick * 0.34f).coerceAtLeast(1.1f * d), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }

    private fun DrawScope.drawCustomCable(item: CustomCableItem, fullW: Float, fullH: Float, d: Float) {
        val x1 = item.startX.coerceIn(-0.04f, 1.04f) * fullW
        val y1 = item.startY.coerceIn(-0.04f, 1.04f) * fullH
        val x2 = item.endX.coerceIn(-0.04f, 1.04f) * fullW
        val y2 = item.endY.coerceIn(-0.04f, 1.04f) * fullH
        val midX = (x1 + x2) * 0.5f + item.curveX * d
        val midY = (y1 + y2) * 0.5f + item.curveY * d

        // Independent start & end directions + plug styles!
        val startDir = item.startPlugAngle.ifBlank { item.plugAngle }
        val endDir = item.endPlugAngle.ifBlank { item.plugAngle }
        val startPlug = normalizePlugStyle(item.startPlugStyle.ifBlank { item.plugStyle })
        val endPlug = normalizePlugStyle(item.endPlugStyle.ifBlank { item.plugStyle })

        val a1 = resolvePlugAngleRad(x1, y1, midX, midY, fullW, fullH, startDir)
        val a2 = resolvePlugAngleRad(x2, y2, midX, midY, fullW, fullH, endDir)

        val lead1 = if (startPlug == "bare") 0f else 10.6f * d
        val lead2 = if (endPlug == "bare") 0f else 10.6f * d
        val wx1 = x1 + cos(a1) * lead1
        val wy1 = y1 + sin(a1) * lead1
        val wx2 = x2 + cos(a2) * lead2
        val wy2 = y2 + sin(a2) * lead2

        // Push cubic control points STRAIGHT OUT of each connector boot so wires never kink sideways!
        val span = hypot(wx2 - wx1, wy2 - wy1).coerceAtLeast(18f * d)
        val tanLen = (span * 0.42f).coerceIn(18f * d, 88f * d)
        val c1x = wx1 + cos(a1) * tanLen + item.curveX * d * 0.45f
        val c1y = wy1 + sin(a1) * tanLen + item.curveY * d * 0.45f
        val c2x = wx2 + cos(a2) * tanLen + item.curveX * d * 0.45f
        val c2y = wy2 + sin(a2) * tanLen + item.curveY * d * 0.45f

        val thick = item.thicknessDp.coerceIn(1.5f, 10f) * d
        val coils = item.coilCount.coerceIn(4, 22)
        val coilAmp = item.coilWidthDp.coerceIn(3f, 16f) * d
        val col = Color(item.color)
        val glow = item.glow.coerceIn(0f, 1f)

        val dx = wx2 - wx1
        val dy = wy2 - wy1
        val len = hypot(dx, dy).coerceAtLeast(1f)
        val nx = -dy / len
        val ny = dx / len

        when (item.style) {
            "tight_coil", "braided_coil", "coiled" -> {
                strokeTightSpringCoilCubic(wx1, wy1, c1x, c1y, c2x, c2y, wx2, wy2, coils, coilAmp, thick, col, glow, d)
            }

            "dual_coil" -> {
                val off = coilAmp * 0.72f
                strokeTightSpringCoilCubic(wx1 - nx * off, wy1 - ny * off, c1x - nx * off, c1y - ny * off, c2x - nx * off, c2y - ny * off, wx2 - nx * off, wy2 - ny * off, coils, coilAmp * 0.58f, thick * 0.78f, col, glow, d)
                strokeTightSpringCoilCubic(wx1 + nx * off, wy1 + ny * off, c1x + nx * off, c1y + ny * off, c2x + nx * off, c2y + ny * off, wx2 + nx * off, wy2 + ny * off, coils, coilAmp * 0.58f, thick * 0.78f, Color(0xFF94A3B8), glow * 0.4f, d)
            }

            "dual_braid", "dual_wire" -> {
                val off = thick * 0.68f
                val dash = PathEffect.dashPathEffect(floatArrayOf(3.0f * d, 2.2f * d), 0f)
                listOf(-off to col, off to Color(0xFF64748B)).forEach { (shift, sc) ->
                    val p = Path().apply {
                        moveTo(wx1 + nx * shift, wy1 + ny * shift)
                        cubicTo(c1x + nx * shift, c1y + ny * shift, c2x + nx * shift, c2y + ny * shift, wx2 + nx * shift, wy2 + ny * shift)
                    }
                    if (glow > 0.04f && shift < 0f) {
                        drawPath(p, col.copy(alpha = glow * 0.34f), style = Stroke(thick * 1.9f, cap = StrokeCap.Round))
                    }
                    drawPath(p, Color.Black.copy(alpha = 0.78f), style = Stroke(thick * 1.05f, cap = StrokeCap.Round))
                    drawPath(p, sc, style = Stroke(thick * 0.76f, cap = StrokeCap.Round))
                    drawPath(p, Color.Black.copy(alpha = 0.30f), style = Stroke(thick * 0.72f, cap = StrokeCap.Round, pathEffect = dash))
                }
                listOf(0.33f, 0.67f).forEach { t ->
                    val mx = evalCubic(t, wx1, c1x, c2x, wx2)
                    val my = evalCubic(t, wy1, c1y, c2y, wy2)
                    drawLine(Color(0xFF0F172A), Offset(mx - nx * (off + thick * 0.65f), my - ny * (off + thick * 0.65f)), Offset(mx + nx * (off + thick * 0.65f), my + ny * (off + thick * 0.65f)), strokeWidth = 3.2f * d, cap = StrokeCap.Butt)
                    drawLine(Color(0xFF94A3B8).copy(alpha = 0.75f), Offset(mx - nx * (off + thick * 0.45f), my - ny * (off + thick * 0.45f)), Offset(mx + nx * (off + thick * 0.45f), my + ny * (off + thick * 0.45f)), strokeWidth = 1.1f * d, cap = StrokeCap.Butt)
                }
            }

            "triple_loom" -> {
                val step = thick * 0.78f
                val wireCols = listOf(-step to col, 0f to Color(0xFFCBD5E1), step to darken(col, 0.72f))
                wireCols.forEach { (shift, sc) ->
                    val p = Path().apply {
                        moveTo(wx1 + nx * shift, wy1 + ny * shift)
                        cubicTo(c1x + nx * shift, c1y + ny * shift, c2x + nx * shift, c2y + ny * shift, wx2 + nx * shift, wy2 + ny * shift)
                    }
                    if (glow > 0.04f && shift == 0f) {
                        drawPath(p, col.copy(alpha = glow * 0.32f), style = Stroke(thick * 3.0f, cap = StrokeCap.Round))
                    }
                    drawPath(p, Color.Black.copy(alpha = 0.80f), style = Stroke(thick * 0.86f, cap = StrokeCap.Round))
                    drawPath(p, sc, style = Stroke(thick * 0.56f, cap = StrokeCap.Round))
                }
                listOf(0.28f, 0.50f, 0.72f).forEach { t ->
                    val mx = evalCubic(t, wx1, c1x, c2x, wx2)
                    val my = evalCubic(t, wy1, c1y, c2y, wy2)
                    drawLine(Color(0xFF0F172A), Offset(mx - nx * (step + thick * 0.55f), my - ny * (step + thick * 0.55f)), Offset(mx + nx * (step + thick * 0.55f), my + ny * (step + thick * 0.55f)), strokeWidth = 3.0f * d, cap = StrokeCap.Butt)
                }
            }

            "quad_ribbon", "ribbon" -> {
                val p = Path().apply { moveTo(wx1, wy1); cubicTo(c1x, c1y, c2x, c2y, wx2, wy2) }
                drawPath(p, Color(0xFF020408).copy(alpha = 0.85f), style = Stroke(thick * 2.45f, cap = StrokeCap.Butt))
                drawPath(p, Color(0xFF334155), style = Stroke(thick * 2.15f, cap = StrokeCap.Butt))
                listOf(-0.78f, -0.26f, 0.26f, 0.78f).forEachIndexed { idx, frac ->
                    val shift = thick * frac
                    val lp = Path().apply {
                        moveTo(wx1 + nx * shift, wy1 + ny * shift)
                        cubicTo(c1x + nx * shift, c1y + ny * shift, c2x + nx * shift, c2y + ny * shift, wx2 + nx * shift, wy2 + ny * shift)
                    }
                    drawPath(lp, if (idx == 0) col else Color(0xFF64748B), style = Stroke((thick * 0.34f).coerceAtLeast(1.0f * d), cap = StrokeCap.Butt))
                }
            }

            "braided_split_y" -> {
                val mx = evalCubic(0.48f, wx1, c1x, c2x, wx2)
                val my = evalCubic(0.48f, wy1, c1y, c2y, wy2)
                val spread = thick * 1.65f
                listOf(-spread, spread).forEach { sh ->
                    val br = Path().apply {
                        moveTo(wx1 + nx * sh, wy1 + ny * sh)
                        cubicTo(c1x + nx * sh * 0.55f, c1y + ny * sh * 0.55f, mx + nx * sh * 0.25f, my + ny * sh * 0.25f, mx, my)
                    }
                    drawPath(br, Color.Black.copy(alpha = 0.78f), style = Stroke(thick * 0.85f, cap = StrokeCap.Round))
                    drawPath(br, if (sh < 0f) col else Color(0xFF94A3B8), style = Stroke(thick * 0.58f, cap = StrokeCap.Round))
                }
                val trunk = Path().apply { moveTo(mx, my); cubicTo((mx + c2x) * 0.5f, (my + c2y) * 0.5f, c2x, c2y, wx2, wy2) }
                if (glow > 0.04f) {
                    drawPath(trunk, col.copy(alpha = glow * 0.34f), style = Stroke(thick * 2.0f, cap = StrokeCap.Round))
                }
                drawPath(trunk, Color.Black.copy(alpha = 0.80f), style = Stroke(thick * 1.25f, cap = StrokeCap.Round))
                drawPath(trunk, col, style = Stroke(thick * 0.92f, cap = StrokeCap.Round))
                drawCircle(Color(0xFF334155), radius = thick * 0.95f, center = Offset(mx, my))
                drawCircle(Color(0xFFCBD5E1), radius = thick * 0.95f, center = Offset(mx, my), style = Stroke(1.0f * d))
            }

            "power_hose" -> {
                val p = Path().apply { moveTo(wx1, wy1); cubicTo(c1x, c1y, c2x, c2y, wx2, wy2) }
                val ribDash = PathEffect.dashPathEffect(floatArrayOf(2.4f * d, 2.4f * d), 0f)
                if (glow > 0.04f) {
                    drawPath(p, col.copy(alpha = glow * 0.32f), style = Stroke(thick * 2.2f, cap = StrokeCap.Round))
                }
                drawPath(p, Color(0xFF06090D), style = Stroke(thick * 1.6f, cap = StrokeCap.Round))
                drawPath(p, Color(0xFF334155), style = Stroke(thick * 1.32f, cap = StrokeCap.Round))
                drawPath(p, col.copy(alpha = 0.85f), style = Stroke(thick * 1.15f, cap = StrokeCap.Butt, pathEffect = ribDash))
            }

            else -> { // sleeved_thick / thick_usb
                val p = Path().apply { moveTo(wx1, wy1); cubicTo(c1x, c1y, c2x, c2y, wx2, wy2) }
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

        // Flush recessed sockets + boots seated independently on both ends (NO exposed pins!)
        drawPlugBoot(x1, y1, a1, startPlug, col, d)
        drawPlugBoot(x2, y2, a2, endPlug, col, d)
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
            val ga = (0.28f * glow * brightness).coerceAtMost(0.45f)
            drawCircle(color = primaryRing.copy(alpha = ga * 0.42f), center = center, radius = radius * 1.56f)
            drawCircle(color = primaryRing.copy(alpha = ga * 0.78f), center = center, radius = radius * 1.22f)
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
        drawCircle(Color(0xFF94A3B8), radius = radius * 0.23f, center = center)
        drawCircle(Color(0xFFE2E8F0), radius = radius * 0.14f, center = Offset(center.x - radius * 0.04f, center.y - radius * 0.04f))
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

    private fun DrawScope.drawOledMeter(center: Offset, w: Float, h: Float, col: Color, glow: Float, d: Float, react: Float = 0f, phase: Float = 0f) {
        val left = center.x - w * 0.5f
        val top = center.y - h * 0.5f
        drawRoundRect(Color(0xFF1E293B), Offset(left, top), Size(w, h), CornerRadius(3.2f * d))
        drawRoundRect(Color(0xFF041016), Offset(left + 2.2f * d, top + 2.2f * d), Size(w - 4.4f * d, h - 4.4f * d), CornerRadius(2f * d))
        val base = floatArrayOf(0.45f, 0.30f, 0.58f, 0.25f, 0.42f)
        for (idx in base.indices) {
            val wave = if (react > 0.02f) (0.5f + 0.5f * sin(phase * 0.14f + idx * 1.4f)) * react * 0.65f else 0f
            val frac = (base[idx] + wave).coerceIn(0.12f, 1.0f)
            val by = top + 6f * d + idx * ((h - 12f * d) / 5f)
            val bw = (w - 8f * d) * frac
            drawLine(col.copy(alpha = (0.55f + 0.45f * glow + react * 0.25f).coerceAtMost(1f)), Offset(left + 4f * d, by), Offset(left + 4f * d + bw, by), strokeWidth = 2.1f * d, cap = StrokeCap.Round)
        }
        drawRoundRect(col.copy(alpha = (0.65f + react * 0.3f).coerceAtMost(1f)), Offset(left, top), Size(w, h), CornerRadius(3.2f * d), style = Stroke(0.9f * d))
    }

    /** Dual-channel studio LED peak ladder (green -> amber -> red) with glowing peak cap! */
    private fun DrawScope.drawLedLadder(center: Offset, w: Float, h: Float, col: Color, brightness: Float, glow: Float, d: Float, react: Float = 0f, phase: Float = 0f) {
        val left = center.x - w * 0.5f
        val top = center.y - h * 0.5f
        drawRoundRect(Color(0xFF0A0D12), Offset(left, top), Size(w, h), CornerRadius(3.2f * d))
        drawRoundRect(Color(0xFF64748B).copy(alpha = 0.8f), Offset(left, top), Size(w, h), CornerRadius(3.2f * d), style = Stroke(1.0f * d))
        val segs = 9
        val padX = 3.2f * d
        val padY = 3.5f * d
        val colGap = 2.0f * d
        val colW = ((w - padX * 2f - colGap) * 0.5f).coerceAtLeast(3f)
        val segH = ((h - padY * 2f) / segs)
        val levelL = (0.20f + react * 0.78f + (if (react > 0.03f) sin(phase * 0.18f) * 0.08f else 0f)).coerceIn(0.10f, 1.0f)
        val levelR = (0.16f + react * 0.74f + (if (react > 0.03f) cos(phase * 0.21f) * 0.10f else 0f)).coerceIn(0.10f, 1.0f)
        val peakL = (levelL + 0.11f).coerceAtMost(1.0f)
        val peakR = (levelR + 0.11f).coerceAtMost(1.0f)
        for (i in 0 until segs) {
            val frac = (i + 1).toFloat() / segs.toFloat()
            val baseC = when {
                frac > 0.80f -> Color(0xFFEF4444)
                frac > 0.55f -> Color(0xFFF59E0B)
                else -> col
            }
            val litC = brighten(baseC, brightness)
            val sy = top + h - padY - (i + 1) * segH + 1.0f * d
            val sh = (segH - 2.0f * d).coerceAtLeast(1.8f * d)
            val onL = frac <= levelL || (i == ((peakL * segs).toInt() - 1).coerceIn(0, segs - 1))
            val onR = frac <= levelR || (i == ((peakR * segs).toInt() - 1).coerceIn(0, segs - 1))
            val cL = if (onL) litC else baseC.copy(alpha = 0.16f)
            val cR = if (onR) litC else baseC.copy(alpha = 0.16f)
            if (onL && glow > 0.05f) drawRoundRect(litC.copy(alpha = 0.26f * glow), Offset(left + padX - 1f * d, sy - 0.8f * d), Size(colW + 2f * d, sh + 1.6f * d), CornerRadius(1.4f * d))
            if (onR && glow > 0.05f) drawRoundRect(litC.copy(alpha = 0.26f * glow), Offset(left + padX + colW + colGap - 1f * d, sy - 0.8f * d), Size(colW + 2f * d, sh + 1.6f * d), CornerRadius(1.4f * d))
            drawRoundRect(cL, Offset(left + padX, sy), Size(colW, sh), CornerRadius(1.1f * d))
            drawRoundRect(cR, Offset(left + padX + colW + colGap, sy), Size(colW, sh), CornerRadius(1.1f * d))
        }
    }

    /** Mini retro CRT oscilloscope with phosphor graticule & live typing waveform! */
    private fun DrawScope.drawOscilloscope(center: Offset, w: Float, h: Float, col: Color, brightness: Float, glow: Float, d: Float, react: Float = 0f, phase: Float = 0f) {
        val left = center.x - w * 0.5f
        val top = center.y - h * 0.5f
        val trace = brighten(col, (brightness + react * 0.4f).coerceAtMost(1.9f))
        if (glow > 0.04f) {
            drawRoundRect(trace.copy(alpha = (0.24f * glow).coerceAtMost(0.40f)), Offset(left - 2.5f * d, top - 2.5f * d), Size(w + 5f * d, h + 5f * d), CornerRadius(5f * d))
        }
        drawRoundRect(Color(0xFF131820), Offset(left, top), Size(w, h), CornerRadius(3.8f * d))
        drawRoundRect(Color(0xFF94A3B8).copy(alpha = 0.72f), Offset(left, top), Size(w, h), CornerRadius(3.8f * d), style = Stroke(1.0f * d))
        val pad = 2.6f * d
        val sw = (w - pad * 2f).coerceAtLeast(8f)
        val sh = (h - pad * 2f).coerceAtLeast(8f)
        val sl = left + pad
        val st = top + pad
        drawRoundRect(Color(0xFF020C0B), Offset(sl, st), Size(sw, sh), CornerRadius(2.2f * d))
        // Subtle graticule grid
        val gridC = trace.copy(alpha = 0.16f)
        for (i in 1..3) {
            val gx = sl + sw * (i / 4f)
            drawLine(gridC, Offset(gx, st), Offset(gx, st + sh), strokeWidth = 0.6f * d)
        }
        drawLine(gridC, Offset(sl, st + sh * 0.5f), Offset(sl + sw, st + sh * 0.5f), strokeWidth = 0.6f * d)
        // Live sine/harmonic waveform
        val amp = (sh * (0.08f + react * 0.36f)).coerceAtMost(sh * 0.44f)
        val freq = 2.4f + react * 2.2f
        val path = Path()
        val steps = 22
        for (i in 0..steps) {
            val u = i.toFloat() / steps.toFloat()
            val px = sl + u * sw
            val env = sin(u * PI).toFloat()
            val yOff = sin(u * freq * 2f * PI.toFloat() + phase * 0.28f) * amp * (0.45f + 0.55f * env)
            val py = st + sh * 0.5f + yOff
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        if (glow > 0.04f) {
            drawPath(path, trace.copy(alpha = (0.38f * glow).coerceAtMost(0.55f)), style = Stroke(3.2f * d, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        drawPath(path, lighten(trace, 0.45f), style = Stroke(1.35f * d, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(Color.White.copy(alpha = 0.30f), Offset(sl + 2f * d, st + 1.8f * d), Offset(sl + sw - 4f * d, st + 1.8f * d), strokeWidth = 0.9f * d, cap = StrokeCap.Round)
    }

    /** IN-13 style vertical plasma bargraph tube that climbs as you type faster! */
    private fun DrawScope.drawNixieWpm(center: Offset, w: Float, h: Float, col: Color, brightness: Float, glow: Float, d: Float, react: Float = 0f) {
        val lit = brighten(col, (brightness + react * 0.45f).coerceAtMost(2.0f))
        val core = lighten(lit, 0.70f)
        val left = center.x - w * 0.5f
        val top = center.y - h * 0.5f
        val capH = (h * 0.12f).coerceAtLeast(4f * d)
        val tubeH = (h - capH * 2f).coerceAtLeast(10f * d)
        val tubeTop = top + capH
        val tubeW = (w * 0.68f).coerceAtLeast(7f * d)
        val tubeLeft = center.x - tubeW * 0.5f
        // Smoked glass cylinder
        drawRoundRect(Color(0xFF0B0E14).copy(alpha = 0.92f), Offset(tubeLeft, tubeTop), Size(tubeW, tubeH), CornerRadius(tubeW * 0.45f))
        val fillFrac = (0.14f + react * 0.80f).coerceIn(0.10f, 0.96f)
        val barH = (tubeH - 4f * d) * fillFrac
        val barTop = tubeTop + tubeH - 2f * d - barH
        if (glow > 0.03f) {
            drawRoundRect(lit.copy(alpha = (0.30f * (glow + react * 0.4f)).coerceAtMost(0.60f)), Offset(tubeLeft - 3.5f * d, barTop - 2f * d), Size(tubeW + 7f * d, barH + 4f * d), CornerRadius(tubeW * 0.6f))
        }
        drawRoundRect(lit, Offset(tubeLeft + 2.2f * d, barTop), Size((tubeW - 4.4f * d).coerceAtLeast(2f), barH), CornerRadius(2f * d))
        drawLine(core, Offset(center.x, barTop + 1.5f * d), Offset(center.x, tubeTop + tubeH - 2.5f * d), strokeWidth = 1.6f * d, cap = StrokeCap.Round)
        // Tiny graduation tick marks along glass side
        for (i in 1..4) {
            val ty = tubeTop + tubeH * (i / 5f)
            drawLine(Color(0xFFE2E8F0).copy(alpha = 0.45f), Offset(tubeLeft + 1.2f * d, ty), Offset(tubeLeft + 4.2f * d, ty), strokeWidth = 0.8f * d)
        }
        // Glass rim + highlight
        drawRoundRect(Color(0xFFE2E8F0).copy(alpha = 0.55f), Offset(tubeLeft, tubeTop), Size(tubeW, tubeH), CornerRadius(tubeW * 0.45f), style = Stroke(0.95f * d))
        drawLine(Color.White.copy(alpha = 0.48f), Offset(tubeLeft + 2.6f * d, tubeTop + 3f * d), Offset(tubeLeft + 2.6f * d, tubeTop + tubeH - 4f * d), strokeWidth = 1.0f * d, cap = StrokeCap.Round)
        // Brass end caps
        listOf(top, top + h - capH).forEach { cy ->
            drawRoundRect(Color(0xFF292524), Offset(tubeLeft - 1.5f * d, cy), Size(tubeW + 3f * d, capH), CornerRadius(2.0f * d))
            drawRoundRect(Color(0xFFD97706).copy(alpha = 0.90f), Offset(tubeLeft - 1.5f * d, cy), Size(tubeW + 3f * d, capH), CornerRadius(2.0f * d), style = Stroke(0.9f * d))
        }
    }

    /** Cozy retro cassette dual tape reels spinning whenever you type! */
    private fun DrawScope.drawCassetteReels(center: Offset, w: Float, h: Float, col: Color, brightness: Float, glow: Float, d: Float, react: Float = 0f, phase: Float = 0f) {
        val left = center.x - w * 0.5f
        val top = center.y - h * 0.5f
        val lit = brighten(col, brightness)
        drawRoundRect(Color(0xFF1C1917), Offset(left, top), Size(w, h), CornerRadius(3.5f * d))
        drawRoundRect(Color(0xFFD97706).copy(alpha = 0.72f), Offset(left, top), Size(w, h), CornerRadius(3.5f * d), style = Stroke(1.0f * d))
        val winPad = 2.6f * d
        drawRoundRect(Color(0xFF0C0A09), Offset(left + winPad, top + winPad), Size(w - winPad * 2f, h - winPad * 2f), CornerRadius(2.2f * d))
        if (glow > 0.03f) {
            drawRoundRect(lit.copy(alpha = (0.16f + react * 0.22f) * glow), Offset(left + winPad, top + winPad), Size(w - winPad * 2f, h - winPad * 2f), CornerRadius(2.2f * d))
        }
        val reelR = (minOf(w * 0.24f, h * 0.34f)).coerceAtLeast(3.5f * d)
        val spin = phase * (1.2f + react * 4.5f)
        listOf(center.x - w * 0.22f, center.x + w * 0.22f).forEachIndexed { idx, rx ->
            val rc = Offset(rx, center.y)
            drawCircle(Color(0xFF44403C), radius = reelR * 1.12f, center = rc)
            drawCircle(Color(0xFF1C1917), radius = reelR * 0.85f, center = rc)
            rotate(degrees = if (idx == 0) spin else spin * 0.92f, pivot = rc) {
                for (s in 0 until 6) {
                    val a = s * (PI / 3.0)
                    drawLine(
                        color = lighten(lit, 0.35f),
                        start = Offset(rx + (cos(a) * reelR * 0.30f).toFloat(), center.y + (sin(a) * reelR * 0.30f).toFloat()),
                        end = Offset(rx + (cos(a) * reelR * 0.82f).toFloat(), center.y + (sin(a) * reelR * 0.82f).toFloat()),
                        strokeWidth = 1.15f * d,
                        cap = StrokeCap.Round
                    )
                }
            }
            drawCircle(lit, radius = reelR * 0.24f, center = rc)
        }
        drawLine(Color.White.copy(alpha = 0.28f), Offset(left + 4f * d, top + 3.2f * d), Offset(left + w - 5f * d, top + 3.2f * d), strokeWidth = 0.9f * d, cap = StrokeCap.Round)
    }

    /** Cozy surprise: mini retro amber desk clock showing live HH:MM time! */
    private fun DrawScope.drawDeskClock(center: Offset, w: Float, h: Float, col: Color, brightness: Float, glow: Float, d: Float) {
        val left = center.x - w * 0.5f
        val top = center.y - h * 0.5f
        val lit = brighten(col, brightness)
        if (glow > 0.04f) {
            drawRoundRect(lit.copy(alpha = 0.22f * glow), Offset(left - 2.5f * d, top - 2.5f * d), Size(w + 5f * d, h + 5f * d), CornerRadius(5f * d))
        }
        drawRoundRect(Color(0xFF1A1410), Offset(left, top), Size(w, h), CornerRadius(4.0f * d))
        drawRoundRect(Color(0xFFB45309).copy(alpha = 0.88f), Offset(left, top), Size(w, h), CornerRadius(4.0f * d), style = Stroke(1.1f * d))
        drawRoundRect(Color(0xFF0A0705), Offset(left + 2.2f * d, top + 2.2f * d), Size(w - 4.4f * d, h - 4.4f * d), CornerRadius(2.4f * d))
        val cal = Calendar.getInstance()
        val hr = cal.get(Calendar.HOUR_OF_DAY)
        val mn = cal.get(Calendar.MINUTE)
        val sep = if (cal.get(Calendar.SECOND) % 2 == 0) ":" else " "
        val text = String.format("%02d%s%02d", hr, sep, mn)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.MONOSPACE
            isFakeBoldText = true
            textSize = (h * 0.56f).coerceIn(8f * d, 18f * d)
            color = android.graphics.Color.argb(
                255,
                (lit.red * 255).toInt().coerceIn(0, 255),
                (lit.green * 255).toInt().coerceIn(0, 255),
                (lit.blue * 255).toInt().coerceIn(0, 255)
            )
            if (glow > 0.05f) {
                setShadowLayer(4.5f * d * glow, 0f, 0f, color)
            }
        }
        val baseY = center.y - (paint.descent() + paint.ascent()) * 0.5f
        drawContext.canvas.nativeCanvas.drawText(text, center.x, baseY, paint)
        drawLine(Color.White.copy(alpha = 0.25f), Offset(left + 4f * d, top + 3.2f * d), Offset(left + w - 4f * d, top + 3.2f * d), strokeWidth = 0.8f * d, cap = StrokeCap.Round)
    }

    /** Cozy surprise: tiny warm brass Edison lantern with gentle candlelight flicker! */
    private fun DrawScope.drawCampfireLamp(center: Offset, w: Float, h: Float, col: Color, brightness: Float, glow: Float, d: Float, react: Float = 0f, phase: Float = 0f) {
        val flicker = 0.88f + 0.12f * sin(phase * 0.22f) + 0.06f * cos(phase * 0.37f)
        val lit = brighten(col, (brightness * flicker + react * 0.45f).coerceAtMost(2.0f))
        val core = lighten(lit, 0.78f)
        val r = minOf(w, h) * 0.44f
        if (glow > 0.02f) {
            val ga = ((0.30f + react * 0.30f) * glow * flicker).coerceAtMost(0.68f)
            drawCircle(lit.copy(alpha = ga * 0.28f), radius = r * 2.4f, center = center)
            drawCircle(lit.copy(alpha = ga * 0.56f), radius = r * 1.45f, center = center)
        }
        val left = center.x - w * 0.44f
        val top = center.y - h * 0.44f
        val bw = w * 0.88f
        val bh = h * 0.88f
        // Brass top cap & handle
        drawRoundRect(Color(0xFF451A03), Offset(center.x - bw * 0.38f, top), Size(bw * 0.76f, bh * 0.16f), CornerRadius(2f * d))
        drawRoundRect(Color(0xFFD97706), Offset(center.x - bw * 0.38f, top), Size(bw * 0.76f, bh * 0.16f), CornerRadius(2f * d), style = Stroke(0.9f * d))
        // Glass lantern chamber
        val glassTop = top + bh * 0.14f
        val glassH = bh * 0.66f
        drawRoundRect(Color(0xFF1C140D).copy(alpha = 0.82f), Offset(left + 2f * d, glassTop), Size(bw - 4f * d, glassH), CornerRadius(4f * d))
        drawCircle(lit.copy(alpha = 0.85f), radius = r * 0.55f, center = Offset(center.x, glassTop + glassH * 0.55f))
        drawCircle(core, radius = r * 0.26f, center = Offset(center.x, glassTop + glassH * 0.52f))
        // Cage bars + glass rim
        drawLine(Color(0xFF78350F), Offset(left + 2f * d, glassTop + glassH * 0.5f), Offset(left + bw - 2f * d, glassTop + glassH * 0.5f), strokeWidth = 0.9f * d)
        drawRoundRect(Color(0xFFF59E0B).copy(alpha = 0.65f), Offset(left + 2f * d, glassTop), Size(bw - 4f * d, glassH), CornerRadius(4f * d), style = Stroke(0.9f * d))
        // Brass base
        drawRoundRect(Color(0xFF292524), Offset(left, top + bh * 0.78f), Size(bw, bh * 0.22f), CornerRadius(2.4f * d))
        drawRoundRect(Color(0xFFD97706).copy(alpha = 0.88f), Offset(left, top + bh * 0.78f), Size(bw, bh * 0.22f), CornerRadius(2.4f * d), style = Stroke(0.9f * d))
    }

    /** Tech surprise: ribbed machined brass rotary dial with reactive LED ring! */
    private fun DrawScope.drawRotaryKnob(center: Offset, r: Float, col: Color, brightness: Float, glow: Float, d: Float, react: Float = 0f) {
        val lit = brighten(col, brightness)
        if (glow > 0.03f) {
            drawCircle(lit.copy(alpha = (0.24f * glow).coerceAtMost(0.45f)), radius = r * 1.38f, center = center)
        }
        // Tick arc showing live typing "gain"
        drawArc(Color(0xFF334155), startAngle = 135f, sweepAngle = 270f, useCenter = false, topLeft = Offset(center.x - r * 1.18f, center.y - r * 1.18f), size = Size(r * 2.36f, r * 2.36f), style = Stroke(1.8f * d, cap = StrokeCap.Round))
        val activeSweep = (40f + react * 225f).coerceIn(25f, 270f)
        drawArc(lit, startAngle = 135f, sweepAngle = activeSweep, useCenter = false, topLeft = Offset(center.x - r * 1.18f, center.y - r * 1.18f), size = Size(r * 2.36f, r * 2.36f), style = Stroke(2.0f * d, cap = StrokeCap.Round))
        // Knurled outer skirt
        drawCircle(Color(0xFF18181B), radius = r * 0.96f, center = center)
        drawCircle(Color(0xFF78716C), radius = r * 0.96f, center = center, style = Stroke(1.1f * d))
        // Brushed top face
        drawCircle(Color(0xFF27272A), radius = r * 0.74f, center = center)
        drawCircle(Color(0xFFD97706).copy(alpha = 0.78f), radius = r * 0.74f, center = center, style = Stroke(0.95f * d))
        val angleRad = ((135f + activeSweep) * PI / 180.0).toFloat()
        drawLine(
            color = lighten(lit, 0.55f),
            start = Offset(center.x + cos(angleRad) * r * 0.22f, center.y + sin(angleRad) * r * 0.22f),
            end = Offset(center.x + cos(angleRad) * r * 0.70f, center.y + sin(angleRad) * r * 0.70f),
            strokeWidth = 2.0f * d,
            cap = StrokeCap.Round
        )
        drawCircle(Color(0xFF52525B), radius = r * 0.18f, center = center)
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

    /** Classic guitar-amp pilot jewel lamp: serrated chrome bezel + clear faceted glass dome + warm glowing filament core! */
    private fun DrawScope.drawAmpJewelLamp(center: Offset, r: Float, col: Color, brightness: Float, glow: Float, d: Float, react: Float = 0f) {
        val lit = brighten(col, (brightness + react * 0.55f).coerceAtMost(2.0f))
        val rGlow = (glow + react * 0.45f).coerceAtMost(1.25f)
        val core = lighten(lit, 0.72f)
        // Soft warm ambient halo spilling onto surrounding keyboard chassis (zero per-frame gradient alloc!)
        if (rGlow > 0.03f) {
            val ga = (0.34f * rGlow * (brightness + react * 0.4f)).coerceAtMost(0.72f)
            drawCircle(lit.copy(alpha = ga * 0.28f), radius = r * 2.05f, center = center)
            drawCircle(lit.copy(alpha = ga * 0.54f), radius = r * 1.48f, center = center)
        }
        // Dark recessed chassis mounting collar
        drawCircle(Color(0xFF0A0D12), radius = r * 1.18f, center = center)
        // Brushed chrome knurled/serrated bezel ring
        drawCircle(Color(0xFF64748B), radius = r * 1.08f, center = center)
        drawCircle(Color(0xFFE2E8F0), radius = r * 1.00f, center = center, style = Stroke(width = 1.4f * d))
        for (i in 0 until 12) {
            val a = i * (2.0 * PI / 12.0)
            drawLine(
                color = Color(0xFF1E293B).copy(alpha = 0.65f),
                start = Offset(center.x + (cos(a) * r * 0.88f).toFloat(), center.y + (sin(a) * r * 0.88f).toFloat()),
                end = Offset(center.x + (cos(a) * r * 1.08f).toFloat(), center.y + (sin(a) * r * 1.08f).toFloat()),
                strokeWidth = 1.0f * d
            )
        }
        // Rich translucent dome glass
        drawCircle(darken(lit, 0.72f), radius = r * 0.84f, center = center)
        drawCircle(lit.copy(alpha = 0.92f), radius = r * 0.70f, center = center)
        // Diamond facet cross-highlights simulating cut jewel glass!
        for (i in 0 until 6) {
            val a = i * (PI / 3.0) + 0.25
            drawLine(
                color = core.copy(alpha = 0.55f),
                start = Offset(center.x + (cos(a) * r * 0.12f).toFloat(), center.y + (sin(a) * r * 0.12f).toFloat()),
                end = Offset(center.x + (cos(a) * r * 0.68f).toFloat(), center.y + (sin(a) * r * 0.68f).toFloat()),
                strokeWidth = 1.2f * d,
                cap = StrokeCap.Round
            )
        }
        // Warm glowing tungsten filament center + crisp glass specular glint
        drawCircle(core.copy(alpha = 0.95f), radius = r * 0.34f, center = center)
        drawCircle(Color.White.copy(alpha = 0.92f), radius = r * 0.15f, center = Offset(center.x - r * 0.22f, center.y - r * 0.22f))
    }

    /** Vintage hi-fi warm backlit VU meter dial with curved scale, red peak zone & angled needle! */
    private fun DrawScope.drawVuMeter(center: Offset, w: Float, h: Float, col: Color, brightness: Float, glow: Float, d: Float, react: Float = 0f) {
        val left = center.x - w * 0.5f
        val top = center.y - h * 0.5f
        val warm = brighten(col, (brightness + react * 0.35f).coerceAtMost(1.9f))
        if (glow > 0.03f) {
            drawRoundRect(warm.copy(alpha = (0.28f * glow).coerceAtMost(0.42f)), Offset(left - 3f * d, top - 3f * d), Size(w + 6f * d, h + 6f * d), CornerRadius(5f * d))
        }
        // Dark brushed metal frame
        drawRoundRect(Color(0xFF0C1016), Offset(left, top), Size(w, h), CornerRadius(3.4f * d))
        drawRoundRect(Color(0xFF94A3B8).copy(alpha = 0.78f), Offset(left, top), Size(w, h), CornerRadius(3.4f * d), style = Stroke(1.05f * d))
        // Warm backlit cream/amber glass window
        val winPad = 2.4f * d
        val winW = (w - winPad * 2f).coerceAtLeast(6f)
        val winH = (h - winPad * 2f).coerceAtLeast(6f)
        drawRoundRect(darken(warm, 0.75f).copy(alpha = 0.88f), Offset(left + winPad, top + winPad), Size(winW, winH), CornerRadius(2.0f * d))
        drawRoundRect(lighten(warm, 0.52f).copy(alpha = (0.72f * brightness).coerceAtMost(0.92f)), Offset(left + winPad + 1.2f * d, top + winPad + 1.2f * d), Size(winW - 2.4f * d, winH - 2.4f * d), CornerRadius(1.6f * d))
        // Curved dB scale arc + red peak zone
        val arcTop = top + winPad + winH * 0.28f
        val arcSize = Size(winW * 1.15f, winH * 1.15f)
        val arcLeft = center.x - arcSize.width * 0.5f
        drawArc(Color(0xFF1E1B18), startAngle = 218f, sweepAngle = 72f, useCenter = false, topLeft = Offset(arcLeft, arcTop), size = arcSize, style = Stroke(1.2f * d))
        drawArc(Color(0xFFDC2626), startAngle = 290f, sweepAngle = 32f, useCenter = false, topLeft = Offset(arcLeft, arcTop), size = arcSize, style = Stroke(1.4f * d))
        // Classic resting needle pointing slightly right of center
        val pivX = center.x
        val pivY = top + h - winPad * 1.1f
        val needleLen = winH * 0.82f
        val needleAng = (-PI / 2.0 - 0.52 + (react * 1.12f).coerceIn(0f, 1.18f)).toFloat()
        drawLine(Color(0xFF0F172A), Offset(pivX, pivY), Offset(pivX + cos(needleAng) * needleLen, pivY + sin(needleAng) * needleLen), strokeWidth = 1.35f * d, cap = StrokeCap.Round)
        drawCircle(Color(0xFF1E293B), radius = 2.0f * d, center = Offset(pivX, pivY))
        // Top glass glare reflection streak
        drawLine(Color.White.copy(alpha = 0.45f), Offset(left + winPad + 2f * d, top + winPad + 2.2f * d), Offset(left + w - winPad - 4f * d, top + winPad + 2.2f * d), strokeWidth = 1.1f * d, cap = StrokeCap.Round)
    }

    /** Clear glass amplifier vacuum tube with glowing warm tungsten filament inside! */
    private fun DrawScope.drawVacuumTube(center: Offset, w: Float, h: Float, col: Color, brightness: Float, glow: Float, d: Float, react: Float = 0f) {
        val lit = brighten(col, (brightness + react * 0.55f).coerceAtMost(2.0f))
        val core = lighten(lit, 0.72f)
        val left = center.x - w * 0.5f
        val top = center.y - h * 0.5f
        val baseH = h * 0.28f
        val glassH = h - baseH
        if (glow > 0.03f) {
            drawCircle(lit.copy(alpha = (0.34f * (glow + react * 0.45f) * (brightness + react * 0.4f)).coerceAtMost(0.72f)), radius = h * (0.62f + react * 0.14f), center = Offset(center.x, top + glassH * 0.52f))
        }
        // Clear glass envelope dome
        drawRoundRect(Color(0xFFCBD5E1).copy(alpha = 0.20f), Offset(left + 1.5f * d, top), Size(w - 3f * d, glassH + 3f * d), CornerRadius((w - 3f * d) * 0.5f))
        drawRoundRect(Color(0xFFE2E8F0).copy(alpha = 0.58f), Offset(left + 1.5f * d, top), Size(w - 3f * d, glassH + 3f * d), CornerRadius((w - 3f * d) * 0.5f), style = Stroke(1.0f * d))
        // Internal mica plates
        val plateW = w * 0.48f
        drawRect(Color(0xFF334155).copy(alpha = 0.85f), Offset(center.x - plateW * 0.5f, top + glassH * 0.28f), Size(plateW, glassH * 0.48f))
        // Glowing warm filament coils peeking out top & bottom of plate!
        drawLine(lit, Offset(center.x - plateW * 0.34f, top + glassH * 0.26f), Offset(center.x + plateW * 0.34f, top + glassH * 0.26f), strokeWidth = 2.6f * d, cap = StrokeCap.Round)
        drawLine(core, Offset(center.x - plateW * 0.26f, top + glassH * 0.26f), Offset(center.x + plateW * 0.26f, top + glassH * 0.26f), strokeWidth = 1.2f * d, cap = StrokeCap.Round)
        drawLine(lit, Offset(center.x - plateW * 0.30f, top + glassH * 0.72f), Offset(center.x + plateW * 0.30f, top + glassH * 0.72f), strokeWidth = 2.4f * d, cap = StrokeCap.Round)
        drawLine(core, Offset(center.x - plateW * 0.22f, top + glassH * 0.72f), Offset(center.x + plateW * 0.22f, top + glassH * 0.72f), strokeWidth = 1.1f * d, cap = StrokeCap.Round)
        // Curved glass reflection highlight
        drawLine(Color.White.copy(alpha = 0.62f), Offset(left + 4.2f * d, top + glassH * 0.18f), Offset(left + 4.2f * d, top + glassH * 0.72f), strokeWidth = 1.4f * d, cap = StrokeCap.Round)
        // Brushed metallic/bakelite tube socket base collar
        drawRoundRect(Color(0xFF1E293B), Offset(left, top + glassH - 1f * d), Size(w, baseH + 1f * d), CornerRadius(2.2f * d))
        drawRoundRect(Color(0xFF94A3B8).copy(alpha = 0.75f), Offset(left, top + glassH - 1f * d), Size(w, baseH + 1f * d), CornerRadius(2.2f * d), style = Stroke(0.9f * d))
        drawRect(Color(0xFFD97706).copy(alpha = 0.85f), Offset(left + 1.5f * d, top + glassH + baseH * 0.25f), Size(w - 3f * d, 1.4f * d))
    }

    @Composable
    fun FullWidthOverlay(
        cfg: StudioDesignConfig,
        modifier: Modifier = Modifier,
        isLiveKeyboardOverlay: Boolean = false
    ) {
        val showCables = cfg.customCablesOverlayMode && cfg.customCablesEnabled && cfg.customCables.isNotEmpty()
        val showLegacyFan = cfg.sideFanEnabled && cfg.sideFanStyle != "off"
        val showModules = cfg.sideModulesEnabled && cfg.sideModules.isNotEmpty()
        val showLiveNixie = isLiveKeyboardOverlay && cfg.nixieEnabled
        val showLiveEdgeAcc = isLiveKeyboardOverlay && cfg.splitShellEnabled && cfg.splitShellStyle != "off" && cfg.edgeAccessoryStyle != "none"
        if (!showCables && !showLegacyFan && !showModules && !showLiveNixie && !showLiveEdgeAcc && !cfg.ambientDeskGlowEnabled) return

        val anyModuleSpins = showModules && cfg.sideModules.any { it.enabled && it.speed > 0.02f && (it.style == "fan" || it.style == "dual_fan") }
        val legacySpins = showLegacyFan && cfg.sideFanSpeed > 0.02f && (cfg.sideFanStyle == "argb_fan" || cfg.sideFanStyle == "dual_mini_fans" || cfg.sideFanStyle == "cyber_vents_fan")
        val needsAnim = anyModuleSpins || legacySpins || (showLegacyFan && cfg.sideFanMode != "solid")
        val reactiveStyles = setOf("amp_lamp", "vu_meter", "vacuum_tube", "led_ladder", "oscilloscope", "nixie_wpm", "cassette_reel", "oled_meter", "campfire_lamp", "rotary_knob", "desk_clock")
        val hasReactiveLights = showModules && (cfg.lightsReactToTyping || cfg.sideModules.any { it.enabled && (it.style == "desk_clock" || it.style == "campfire_lamp") }) && cfg.sideModules.any {
            it.enabled && it.style in reactiveStyles
        }

        Box(modifier = modifier.graphicsLayer { clip = false }) {
            // Ambient cozy hearth / desk under-glow (surprise toggle in Effects!)
            if (cfg.ambientDeskGlowEnabled && cfg.ambientDeskGlowStrength > 0.02f) {
                AmbientDeskGlowLayer(cfg = cfg, modifier = Modifier.matchParentSize())
            }
            // LAYER 1: Static hardware + cables + plugs — ZERO animation reads, GPU-cached during typing!
            Canvas(modifier = Modifier.matchParentSize().graphicsLayer { clip = false }) {
                val d = 1.dp.toPx()
                val fullW = size.width
                val fullH = size.height
                if (fullW < 20f || fullH < 20f) return@Canvas

                if (showModules) {
                    cfg.sideModules.forEach { mod ->
                        if (!mod.enabled) return@forEach
                        val isFan = mod.style == "fan" || mod.style == "dual_fan"
                        if (isFan && mod.speed > 0.02f) return@forEach // drawn in spinning layer below
                        val isLight = mod.style in reactiveStyles
                        if (isLight && hasReactiveLights) return@forEach // drawn in lightweight reactive layer below
                        val cx = mod.x.coerceIn(0.01f, 0.99f) * fullW
                        val cy = mod.y.coerceIn(0.04f, 0.96f) * fullH
                        val r = (mod.sizeDp.coerceIn(16f, 56f) * 0.5f) * d
                        val mCol = Color(mod.color)
                        val br = mod.brightness.coerceIn(0.3f, 1.6f)
                        val gl = mod.glow.coerceIn(0f, 1f)
                        when (mod.style) {
                            "fan" -> drawCrispFan(Offset(cx, cy), r, 0f, 0f, mCol, cfg.sideFanMode, br, gl, d)
                            "dual_fan" -> {
                                val mr = r * 0.72f
                                val gap = mr * 1.30f
                                drawLine(Color(0xFFD97706), Offset(cx, cy - gap), Offset(cx, cy + gap), strokeWidth = 3.0f * d)
                                drawCrispFan(Offset(cx, cy - gap), mr, 0f, 0f, mCol, cfg.sideFanMode, br, gl, d)
                                drawCrispFan(Offset(cx, cy + gap), mr, 0f, 120f, mCol, cfg.sideFanMode, br, gl, d)
                            }
                            "vent" -> drawIndustrialVent(Offset(cx, cy), r * 1.45f, r * 3.1f, brighten(mCol, br), gl, d)
                            "heatpipe" -> drawHeatpipeRadiator(Offset(cx, cy), r * 1.35f, r * 3.1f, brighten(mCol, br), gl, d)
                            "usb_hub" -> drawUsbHubModule(Offset(cx, cy), r * 1.38f, r * 2.8f, brighten(mCol, br), gl, d)
                            "oled_meter" -> drawOledMeter(Offset(cx, cy), r * 1.45f, r * 2.5f, brighten(mCol, br), gl, d)
                            "toggle_bank" -> drawToggleBank(Offset(cx, cy), r * 1.38f, r * 2.8f, brighten(mCol, br), d)
                            "audio_jacks" -> drawAudioJacks(Offset(cx, cy), r * 1.32f, r * 2.8f, brighten(mCol, br), d)
                            "led_ladder" -> drawLedLadder(Offset(cx, cy), r * 1.45f, r * 3.0f, mCol, br, gl, d)
                            "oscilloscope" -> drawOscilloscope(Offset(cx, cy), r * 2.7f, r * 1.65f, mCol, br, gl, d)
                            "nixie_wpm" -> drawNixieWpm(Offset(cx, cy), r * 1.25f, r * 3.0f, mCol, br, gl, d)
                            "cassette_reel" -> drawCassetteReels(Offset(cx, cy), r * 2.6f, r * 1.55f, mCol, br, gl, d)
                            "desk_clock" -> drawDeskClock(Offset(cx, cy), r * 2.75f, r * 1.38f, mCol, br, gl, d)
                            "campfire_lamp" -> drawCampfireLamp(Offset(cx, cy), r * 1.65f, r * 2.45f, mCol, br, gl, d)
                            "rotary_knob" -> drawRotaryKnob(Offset(cx, cy), r * 0.95f, mCol, br, gl, d)
                            "amp_lamp" -> drawAmpJewelLamp(Offset(cx, cy), r * 0.92f, mCol, br, gl, d)
                            "vu_meter" -> drawVuMeter(Offset(cx, cy), r * 2.5f, r * 1.55f, mCol, br, gl, d)
                            "vacuum_tube" -> drawVacuumTube(Offset(cx, cy), r * 1.35f, r * 2.45f, mCol, br, gl, d)
                        }
                    }
                }

                if (showLegacyFan && !needsAnim) {
                    drawLegacyFans(cfg, 0f, 0f, fullW, fullH, d)
                }

                if (showCables) {
                    cfg.customCables.forEach { item ->
                        if (item.enabled) drawCustomCable(item, fullW, fullH, d)
                    }
                }
            }

            // LAYER 1a0: Unclipped Side Hardware Accessories (seated cleanly on the OUTSIDE of split blocks!)
            if (showLiveEdgeAcc) {
                LiveEdgeAccessoriesLayer(cfg = cfg, modifier = Modifier.matchParentSize())
            }

            // LAYER 1a: Unclipped Live Nixie Tube Number Row (domes rise cleanly with ZERO top-of-row clipping line!)
            if (showLiveNixie) {
                LiveNixieLayer(cfg = cfg, modifier = Modifier.matchParentSize())
            }

            // LAYER 1b: Speed-reactive Amp Jewel Lights, Warm VU Meters & Vacuum Tubes (0 frames when idle!)
            if (hasReactiveLights) {
                ReactiveLightsLayer(cfg = cfg, modifier = Modifier.matchParentSize())
            }

            // LAYER 2: Lightweight spinning fans only (~20fps via delay, NEVER hijacks 120Hz choreographer!)
            if (needsAnim) {
                SpinningFansLayer(
                    cfg = cfg,
                    showModules = showModules,
                    showLegacyFan = showLegacyFan,
                    modifier = Modifier.matchParentSize()
                )
            }
        }
    }

    private fun DrawScope.drawLegacyFans(
        cfg: StudioDesignConfig,
        spinDeg: Float,
        rgbPhase: Float,
        fullW: Float,
        fullH: Float,
        d: Float
    ) {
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

    @Composable
    private fun SpinningFansLayer(
        cfg: StudioDesignConfig,
        showModules: Boolean,
        showLegacyFan: Boolean,
        modifier: Modifier = Modifier
    ) {
        var spinDeg by remember { mutableFloatStateOf(0f) }
        var rgbPhase by remember { mutableFloatStateOf(0f) }

        LaunchedEffect(cfg.sideFanSpeed, cfg.sideFanMode) {
            val stepMs = 50L
            val dt = stepMs / 1000f
            while (true) {
                delay(stepMs)
                spinDeg = (spinDeg + dt * 210f * cfg.sideFanSpeed.coerceAtLeast(0.6f)) % 360f
                rgbPhase = (rgbPhase + dt * 65f) % 360f
            }
        }

        Canvas(modifier = modifier.graphicsLayer { clip = false }) {
            val d = 1.dp.toPx()
            val fullW = size.width
            val fullH = size.height
            if (fullW < 20f || fullH < 20f) return@Canvas

            if (showModules) {
                cfg.sideModules.forEach { mod ->
                    if (!mod.enabled || mod.speed <= 0.02f) return@forEach
                    if (mod.style != "fan" && mod.style != "dual_fan") return@forEach
                    val cx = mod.x.coerceIn(0.01f, 0.99f) * fullW
                    val cy = mod.y.coerceIn(0.04f, 0.96f) * fullH
                    val r = (mod.sizeDp.coerceIn(16f, 56f) * 0.5f) * d
                    val mCol = Color(mod.color)
                    val br = mod.brightness.coerceIn(0.3f, 1.6f)
                    val gl = mod.glow.coerceIn(0f, 1f)
                    val modSpin = spinDeg * mod.speed / cfg.sideFanSpeed.coerceAtLeast(0.6f)
                    if (mod.style == "fan") {
                        drawCrispFan(Offset(cx, cy), r, modSpin, rgbPhase, mCol, cfg.sideFanMode, br, gl, d)
                    } else {
                        val mr = r * 0.72f
                        val gap = mr * 1.30f
                        drawLine(Color(0xFFD97706), Offset(cx, cy - gap), Offset(cx, cy + gap), strokeWidth = 3.0f * d)
                        drawCrispFan(Offset(cx, cy - gap), mr, modSpin, rgbPhase, mCol, cfg.sideFanMode, br, gl, d)
                        drawCrispFan(Offset(cx, cy + gap), mr, -modSpin * 1.12f, rgbPhase + 120f, mCol, cfg.sideFanMode, br, gl, d)
                    }
                }
            }

            if (showLegacyFan) {
                drawLegacyFans(cfg, spinDeg, rgbPhase, fullW, fullH, d)
            }
        }
    }

    @Composable
    private fun AmbientDeskGlowLayer(cfg: StudioDesignConfig, modifier: Modifier = Modifier) {
        val energy by StudioReactiveBus.energy.collectAsState()
        val strength = cfg.ambientDeskGlowStrength.coerceIn(0f, 1f)
        val react = if (cfg.lightsReactToTyping) (energy * cfg.lightsReactiveStrength.coerceIn(0f, 1.2f)) else 0f
        val glowCol = Color(cfg.ambientDeskGlowColor)
        Canvas(modifier = modifier.graphicsLayer { clip = false }) {
            val w = size.width
            val h = size.height
            if (w < 20f || h < 20f) return@Canvas
            val alpha = (strength * 0.34f + react * 0.14f).coerceIn(0f, 0.55f)
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, glowCol.copy(alpha = alpha * 0.45f), glowCol.copy(alpha = alpha)),
                    startY = h * 0.45f,
                    endY = h
                )
            )
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(glowCol.copy(alpha = alpha * 0.55f), Color.Transparent, Color.Transparent, glowCol.copy(alpha = alpha * 0.55f))
                )
            )
        }
    }

    @Composable
    private fun ReactiveLightsLayer(cfg: StudioDesignConfig, modifier: Modifier = Modifier) {
        val energy by StudioReactiveBus.energy.collectAsState()
        val react = if (cfg.lightsReactToTyping) (energy * cfg.lightsReactiveStrength.coerceIn(0f, 1.2f)).coerceIn(0f, 1.2f) else 0f
        val hasAmbient = cfg.sideModules.any { it.enabled && (it.style == "campfire_lamp" || it.style == "desk_clock") }
        var phase by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(react > 0.02f, hasAmbient) {
            if (react <= 0.02f && !hasAmbient) return@LaunchedEffect
            val stepMs = if (react > 0.02f) 60L else 500L
            while (true) {
                delay(stepMs)
                phase = (phase + if (react > 0.02f) 1.5f else 0.8f) % 10000f
            }
        }
        Canvas(modifier = modifier.graphicsLayer { clip = false }) {
            val d = 1.dp.toPx()
            val fullW = size.width
            val fullH = size.height
            if (fullW < 20f || fullH < 20f) return@Canvas
            cfg.sideModules.forEach { mod ->
                if (!mod.enabled) return@forEach
                val cx = mod.x.coerceIn(0.01f, 0.99f) * fullW
                val cy = mod.y.coerceIn(0.04f, 0.96f) * fullH
                val r = (mod.sizeDp.coerceIn(16f, 56f) * 0.5f) * d
                val mCol = Color(mod.color)
                val br = mod.brightness.coerceIn(0.3f, 1.6f)
                val gl = mod.glow.coerceIn(0f, 1f)
                when (mod.style) {
                    "amp_lamp" -> drawAmpJewelLamp(Offset(cx, cy), r * 0.92f, mCol, br, gl, d, react)
                    "vu_meter" -> drawVuMeter(Offset(cx, cy), r * 2.5f, r * 1.55f, mCol, br, gl, d, react)
                    "vacuum_tube" -> drawVacuumTube(Offset(cx, cy), r * 1.35f, r * 2.45f, mCol, br, gl, d, react)
                    "led_ladder" -> drawLedLadder(Offset(cx, cy), r * 1.45f, r * 3.0f, mCol, br, gl, d, react, phase)
                    "oscilloscope" -> drawOscilloscope(Offset(cx, cy), r * 2.7f, r * 1.65f, mCol, br, gl, d, react, phase)
                    "nixie_wpm" -> drawNixieWpm(Offset(cx, cy), r * 1.25f, r * 3.0f, mCol, br, gl, d, react)
                    "cassette_reel" -> drawCassetteReels(Offset(cx, cy), r * 2.6f, r * 1.55f, mCol, br, gl, d, react, phase)
                    "oled_meter" -> drawOledMeter(Offset(cx, cy), r * 1.45f, r * 2.5f, brighten(mCol, br), gl, d, react, phase)
                    "desk_clock" -> drawDeskClock(Offset(cx, cy), r * 2.75f, r * 1.38f, mCol, br, gl, d)
                    "campfire_lamp" -> drawCampfireLamp(Offset(cx, cy), r * 1.65f, r * 2.45f, mCol, br, gl, d, react, phase)
                    "rotary_knob" -> drawRotaryKnob(Offset(cx, cy), r * 0.95f, mCol, br, gl, d, react)
                }
            }
        }
    }

    @Composable
    private fun LiveEdgeAccessoriesLayer(cfg: StudioDesignConfig, modifier: Modifier = Modifier) {
        val ctx = LocalContext.current
        val liveCfg by StudioConfigStore.state.collectAsState()
        val geomVer by StudioLiveMetrics.geometryVersion.collectAsState()
        val snap by StudioLiveMetrics.snapshot.collectAsState()
        Canvas(modifier = modifier.graphicsLayer { clip = false }) {
            val activeCfg = if (liveCfg.edgeAccessoryStyle != "none") liveCfg else cfg
            val _force = activeCfg.edgeAccessoryStyle.length +
                activeCfg.edgeAccessoryColor +
                (activeCfg.edgeAccessoryGlow * 100f).toInt() +
                (if (activeCfg.splitShellEnabled) 1 else 0) +
                activeCfg.splitShellStyle.length +
                (activeCfg.splitShellPaddingDp * 10f).toInt() +
                geomVer +
                snap.overlayWidthPx
            if (_force != Int.MIN_VALUE && activeCfg.splitShellEnabled && activeCfg.edgeAccessoryStyle != "none") {
                StudioSplitShellRenderer.drawEdgeAccessoriesOverlay(
                    canvas = drawContext.canvas.nativeCanvas,
                    context = ctx,
                    cfg = activeCfg,
                    kbLeftOffsetX = StudioLiveMetrics.getKbOffsetXInOverlay(),
                    kbTopOffsetY = StudioLiveMetrics.getKbOffsetYInOverlay()
                )
            }
        }
    }

    @Composable
    private fun LiveNixieLayer(cfg: StudioDesignConfig, modifier: Modifier = Modifier) {
        val ctx = LocalContext.current
        // Read live config state directly so slider/style/size changes redraw INSTANTLY while KB stays open!
        val liveCfg by StudioConfigStore.state.collectAsState()
        val energy by StudioReactiveBus.energy.collectAsState()
        val geomVer by StudioLiveMetrics.geometryVersion.collectAsState()
        val snap by StudioLiveMetrics.snapshot.collectAsState()
        Canvas(modifier = modifier.graphicsLayer { clip = false }) {
            val activeCfg = if (liveCfg.nixieEnabled) liveCfg else cfg
            // Explicitly read reactive inputs inside DrawScope so Compose always invalidates on change!
            val _force = activeCfg.nixieStyle.length +
                activeCfg.nixieColor +
                (if (activeCfg.nixieShowBase) 1 else 0) +
                geomVer +
                snap.overlayWidthPx +
                (activeCfg.nixieScale * 100f).toInt() +
                (activeCfg.nixieHeightScale * 100f).toInt() +
                (activeCfg.nixieOffsetYDp * 10f).toInt() +
                (activeCfg.nixieSpacingScale * 100f).toInt() +
                (activeCfg.nixieBrightness * 100f).toInt() +
                (activeCfg.nixieGlow * 100f).toInt() +
                (activeCfg.nixieBaseSpill * 100f).toInt() +
                (energy * 100f).toInt()
            if (_force != Int.MIN_VALUE && activeCfg.nixieEnabled) {
                val kbLeftPx = StudioLiveMetrics.getKbOffsetXInOverlay()
                val kbTopPx = StudioLiveMetrics.getKbOffsetYInOverlay()
                StudioNixieRowRenderer.drawLiveOverlay(
                    canvas = drawContext.canvas.nativeCanvas,
                    context = ctx,
                    cfg = activeCfg,
                    kbLeftOffsetX = kbLeftPx,
                    kbTopOffsetY = kbTopPx,
                    viewForAnim = null
                )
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
