package org.futo.inputmethod.latin.uix.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

/**
 * 10 distinct 3D-angled cyberdeck mini-display setups modeled directly from real cyberdeck rigs:
 *  - quad_monitors : 3D Orange Quad Rig (4 tilted pods on orange frame + overhead jumper wires)
 *  - crt_top_knobs : 3D Retro CRT + Top Knobs (rotary dials sticking UP + front radar bay + cord)
 *  - yarhio_wedge  : 3D Ultrawide Wedge (slanted louver vents + glowing cyan OLED readout strip)
 *  - pi_port_wing  : 3D Pi Exposed-Ports Wing (metallic USB-3/Ethernet stack + silver hinges + coil)
 *  - sticker_deck  : 3D Sticker Cyberdeck (cream bezel + corner decals + white left USB plug/wire)
 *  - acrylic_wired : 3D Acrylic + Top Plugs (smoked acrylic + hex ears + top dongles + side cables)
 *  - hex_truss_case: 3D Hex-Truss Handle Case (orange lattice frame + top carry handle bar)
 *  - wood_dual_deck: 3D Wood-Framed Dual (walnut grain box + brass hinges/latch + recessed pods)
 *  - handheld_rig  : 3D Handheld + Harness (side micro buttons/d-pad + red/purple Velcro wire bundle)
 *  - classic       : Classic Flat
 */
object StudioSuggestionBar {
    val styles: List<Pair<String, String>> = listOf(
        "quad_monitors" to "3D Orange Quad Rig",
        "quad_slim_oled" to "Quad Slim OLED",
        "quad_glass_bridge" to "Quad Smoked Glass",
        "quad_mech_pod" to "Quad Studio Aluminum",
        "quad_split_twin" to "Quad Split Twins",
        "crt_top_knobs" to "CRT + Top Knobs",
        "yarhio_wedge" to "Ultrawide Wedge",
        "pi_port_wing" to "Pi Ports Wing",
        "sticker_deck" to "Sticker Cyberdeck",
        "acrylic_wired" to "Acrylic + Top Plugs",
        "hex_truss_case" to "Hex Truss + Handle",
        "wood_dual_deck" to "Wood Dual Deck",
        "handheld_rig" to "Handheld + Harness",
        "server_rack" to "1U Server Rack",
        "flight_cockpit" to "Flight MFD Cockpit",
        "oscilloscope" to "Lab Oscilloscope",
        "cassette_deck" to "Retro Cassette Deck",
        "classic" to "Classic Flat"
    )

    val topAddons: List<Pair<String, String>> = listOf(
        "auto" to "Match Style",
        "knobs" to "Top Knobs",
        "handle" to "Carry Handle",
        "antennas" to "Whip Antennas",
        "dongles" to "Top Plugs",
        "none" to "Clean Top"
    )

    val screenTints: List<Pair<String, String>> = listOf(
        "cyber_teal" to "Cyber Teal",
        "amber_crt" to "Amber CRT",
        "matrix_green" to "Matrix Green",
        "ice_blue" to "Ice Blue",
        "synth_purple" to "Synth Purple",
        "warm_fire" to "Warm Fire",
        "pure_oled" to "Pure OLED"
    )

    private fun resolveStyle(raw: String): String = when (raw) {
        "crt_amber" -> "crt_top_knobs"
        "quad_monitors", "quad_slim_oled", "quad_glass_bridge", "quad_mech_pod", "quad_split_twin",
        "crt_top_knobs", "yarhio_wedge", "pi_port_wing",
        "sticker_deck", "acrylic_wired", "hex_truss_case", "wood_dual_deck",
        "handheld_rig", "server_rack", "flight_cockpit", "oscilloscope", "cassette_deck", "classic" -> raw
        else -> "quad_monitors"
    }

    private fun resolveTopAddon(cfg: StudioDesignConfig): String {
        if (cfg.suggestionBarTopAddon != "auto") return cfg.suggestionBarTopAddon
        return when (resolveStyle(cfg.suggestionBarStyle)) {
            "crt_top_knobs" -> "knobs"
            "hex_truss_case" -> "handle"
            "acrylic_wired" -> "dongles"
            "pi_port_wing" -> "antennas"
            else -> "none"
        }
    }

    fun isMultiPod(style: String): Boolean = when (resolveStyle(style)) {
        "quad_monitors", "quad_slim_oled", "quad_glass_bridge", "quad_mech_pod", "quad_split_twin",
        "hex_truss_case", "wood_dual_deck", "server_rack", "flight_cockpit" -> true
        else -> false
    }

    fun accentColor(cfg: StudioDesignConfig): Color =
        Color(if (cfg.suggestionBarMatchAccent) cfg.splitShellLeftColor else cfg.suggestionBarAccentColor)

    private fun chassisColor(cfg: StudioDesignConfig): Color = Color(cfg.suggestionBarChassisColor)

    /** Returns (baseScreenColor, phosphorGlowColor) for the active screen tint */
    fun screenColors(tintId: String): Pair<Color, Color> = when (tintId) {
        "amber_crt" -> Color(0xFF1A1106) to Color(0xFFF59E0B)
        "matrix_green" -> Color(0xFF04180D) to Color(0xFF22C55E)
        "ice_blue" -> Color(0xFF071324) to Color(0xFF38BDF8)
        "synth_purple" -> Color(0xFF140821) to Color(0xFFA855F7)
        "warm_fire" -> Color(0xFF1C0C07) to Color(0xFFFB923C)
        "pure_oled" -> Color(0xFF040507) to Color(0xFF94A3B8)
        else -> Color(0xFF06161C) to Color(0xFF22D3EE) // cyber_teal
    }

    private fun darken(c: Color, factor: Float): Color = Color(
        red = (c.red * factor).coerceIn(0f, 1f),
        green = (c.green * factor).coerceIn(0f, 1f),
        blue = (c.blue * factor).coerceIn(0f, 1f),
        alpha = c.alpha
    )

    private fun lighten(c: Color, amt: Float): Color = Color(
        red = (c.red + (1f - c.red) * amt).coerceIn(0f, 1f),
        green = (c.green + (1f - c.green) * amt).coerceIn(0f, 1f),
        blue = (c.blue + (1f - c.blue) * amt).coerceIn(0f, 1f),
        alpha = c.alpha
    )

    private fun brighten(c: Color, brightness: Float): Color = Color(
        red = (c.red * brightness).coerceIn(0f, 1f),
        green = (c.green * brightness).coerceIn(0f, 1f),
        blue = (c.blue * brightness).coerceIn(0f, 1f),
        alpha = c.alpha
    )

    private fun DrawScope.drawBolt(center: Offset, radius: Float, brass: Boolean = false) {
        drawCircle(Color.Black.copy(alpha = 0.72f), radius = radius + 0.6f, center = Offset(center.x, center.y + 0.7f))
        drawCircle(if (brass) Color(0xFF92400E) else Color(0xFF475569), radius = radius, center = center)
        drawCircle(
            if (brass) Color(0xFFFBBF24) else Color(0xFFCBD5E1),
            radius = radius * 0.70f,
            center = Offset(center.x - radius * 0.14f, center.y - radius * 0.14f)
        )
        val slot = radius * 0.48f
        drawLine(Color(0xFF0F172A), Offset(center.x - slot, center.y), Offset(center.x + slot, center.y), strokeWidth = 0.75f)
        drawLine(Color(0xFF0F172A), Offset(center.x, center.y - slot), Offset(center.x, center.y + slot), strokeWidth = 0.75f)
    }

    private fun DrawScope.drawScreenEffects(
        cfg: StudioDesignConfig,
        phosphor: Color
    ) {
        val bright = cfg.suggestionBarScreenBrightness.coerceIn(0.25f, 1.4f)
        val glow = cfg.suggestionBarScreenGlow.coerceIn(0f, 1f)

        // Inner radial phosphor LCD backlight bloom
        if (glow > 0.03f) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        phosphor.copy(alpha = (0.28f * glow * bright).coerceIn(0f, 0.58f)),
                        phosphor.copy(alpha = (0.08f * glow * bright).coerceIn(0f, 0.25f)),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.45f),
                    radius = (maxOf(size.width, size.height) * 0.74f).coerceAtLeast(8f)
                )
            )
        }

        // Crisp subtle CRT phosphor scanlines
        if (cfg.suggestionBarScreenScanlines) {
            var y = 1.6.dp.toPx()
            val step = 2.6.dp.toPx()
            while (y < size.height - 1f) {
                drawLine(Color.Black.copy(alpha = 0.24f), Offset(0f, y), Offset(size.width, y), strokeWidth = 0.8.dp.toPx())
                y += step
            }
        }

        // Glass glare reflection
        if (cfg.suggestionBarScreenGlare) {
            val p = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width * 0.34f, 0f)
                lineTo(size.width * 0.14f, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(
                p,
                brush = Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.03f), Color.Transparent),
                    start = Offset(0f, 0f),
                    end = Offset(size.width * 0.30f, size.height)
                )
            )
            drawLine(
                Color.White.copy(alpha = 0.28f),
                Offset(2.dp.toPx(), 1.dp.toPx()),
                Offset(size.width - 2.dp.toPx(), 1.dp.toPx()),
                strokeWidth = 0.9.dp.toPx()
            )
        }

        // Recessed inner screen bezel shadow
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.62f),
            topLeft = Offset(0f, 0f),
            size = Size(size.width, size.height),
            cornerRadius = CornerRadius(3.dp.toPx()),
            style = Stroke(width = 2.4.dp.toPx())
        )
    }

    /** Draws protruding hardware sticking UP above y = 0 (knobs, carry handle, antennas, top dongles) */
    private fun DrawScope.drawTopAddon(addon: String, phosphor: Color, accent: Color) {
        val d = 1.dp.toPx()
        when (addon) {
            "knobs" -> {
                // 3 chunky knurled rotary knobs sticking UP out of the top bezel (like CRT rig!)
                listOf(
                    Triple(size.width * 0.72f, 9.5f * d, 6.2f * d),
                    Triple(size.width * 0.81f, 7.2f * d, 5.2f * d),
                    Triple(size.width * 0.89f, 5.8f * d, 4.4f * d)
                ).forEachIndexed { idx, (cx, w, h) ->
                    val topY = -h + 2.2f * d
                    // Drop shadow
                    drawRoundRect(Color.Black.copy(alpha = 0.55f), Offset(cx - w * 0.5f, topY + 1.5f * d), Size(w, h), CornerRadius(1.5f * d))
                    // Base collar
                    drawRect(Color(0xFF475569), Offset(cx - w * 0.58f, -1.2f * d), Size(w * 1.16f, 2.8f * d))
                    // Knurled drum body
                    drawRoundRect(
                        Brush.horizontalGradient(listOf(Color(0xFF0F172A), Color(0xFF334155), Color(0xFF1E293B))),
                        Offset(cx - w * 0.5f, topY),
                        Size(w, h),
                        CornerRadius(1.4f * d)
                    )
                    // Knurl ridges
                    var kx = cx - w * 0.34f
                    while (kx < cx + w * 0.38f) {
                        drawLine(Color(0xFF94A3B8).copy(alpha = 0.45f), Offset(kx, topY + 0.8f * d), Offset(kx, topY + h - 1.2f * d), strokeWidth = 0.7f * d)
                        kx += 1.6f * d
                    }
                    // Bright top indicator tick on main knob
                    if (idx == 0) {
                        drawLine(phosphor, Offset(cx, topY + 0.5f * d), Offset(cx, topY + 3.2f * d), strokeWidth = 1.4f * d, cap = StrokeCap.Round)
                    } else {
                        drawLine(Color(0xFFF59E0B), Offset(cx, topY + 0.4f * d), Offset(cx, topY + 2.6f * d), strokeWidth = 1.1f * d, cap = StrokeCap.Round)
                    }
                }
            }
            "handle" -> {
                // Chunky metallic suitcase carry handle arcing UP over the top edge (IMG_140022 top!)
                val lx = size.width * 0.30f
                val rx = size.width * 0.70f
                val barY = -6.8f * d
                // Mounting brackets on bezel edge
                listOf(lx, rx).forEach { bx ->
                    drawRoundRect(Color(0xFF475569), Offset(bx - 5.5f * d, -2.5f * d), Size(11f * d, 5f * d), CornerRadius(1.2f * d))
                    drawBolt(Offset(bx, 0f), 1.3f * d)
                }
                val hp = Path().apply {
                    moveTo(lx, 0f)
                    lineTo(lx + 4.5f * d, barY)
                    lineTo(rx - 4.5f * d, barY)
                    lineTo(rx, 0f)
                }
                // Shadow
                drawPath(hp, Color.Black.copy(alpha = 0.5f), style = Stroke(width = 4.6f * d, cap = StrokeCap.Round, join = StrokeJoin.Round))
                // Metallic grip tube
                drawPath(hp, Color(0xFF94A3B8), style = Stroke(width = 3.2f * d, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawLine(Color(0xFFE2E8F0), Offset(lx + 7f * d, barY - 0.6f * d), Offset(rx - 7f * d, barY - 0.6f * d), strokeWidth = 1.1f * d, cap = StrokeCap.Round)
                // Dark rubberized center grip
                val gx1 = size.width * 0.42f
                val gx2 = size.width * 0.58f
                drawLine(Color(0xFF1E293B), Offset(gx1, barY), Offset(gx2, barY), strokeWidth = 4.0f * d, cap = StrokeCap.Round)
            }
            "antennas" -> {
                // Dual angled stubby cyberdeck whip antennas sticking UP left & right
                val bases = listOf(
                    Offset(size.width * 0.14f, 0.5f * d) to Offset(size.width * 0.11f, -10.5f * d),
                    Offset(size.width * 0.86f, 0.5f * d) to Offset(size.width * 0.89f, -9.0f * d)
                )
                bases.forEach { (b, t) ->
                    drawRoundRect(Color(0xFF475569), Offset(b.x - 3f * d, -2.2f * d), Size(6f * d, 3.8f * d), CornerRadius(1f * d))
                    drawLine(Color(0xFF0F172A), b, t, strokeWidth = 2.2f * d, cap = StrokeCap.Round)
                    drawLine(Color(0xFF64748B), Offset(b.x - 0.3f * d, b.y), Offset(t.x - 0.3f * d, t.y), strokeWidth = 0.8f * d, cap = StrokeCap.Round)
                    drawCircle(phosphor, radius = 1.55f * d, center = t)
                }
            }
            "dongles" -> {
                // Black HDMI/USB top plug + white Wi-Fi dongle sticking straight UP (IMG_140118 middle!)
                val bx = size.width * 0.28f
                drawRoundRect(Color(0xFF0F172A), Offset(bx - 3.8f * d, -8.2f * d), Size(7.6f * d, 10f * d), CornerRadius(1.5f * d))
                drawRect(Color(0xFF64748B), Offset(bx - 3.0f * d, -2.0f * d), Size(6.0f * d, 2.5f * d))
                drawCircle(Color(0xFF22C55E), radius = 1.0f * d, center = Offset(bx, -5.6f * d))

                val wx = size.width * 0.66f
                drawRoundRect(Color(0xFFF1F5F9), Offset(wx - 4.2f * d, -9.2f * d), Size(8.4f * d, 10.5f * d), CornerRadius(1.6f * d))
                drawRect(Color(0xFF94A3B8), Offset(wx - 3.2f * d, -1.8f * d), Size(6.4f * d, 2.2f * d))
                drawCircle(accent, radius = 1.1f * d, center = Offset(wx, -6.2f * d))

                // Short arched wire leaping off top plug
                val wp = Path().apply {
                    moveTo(bx, -8.2f * d)
                    quadraticBezierTo(bx + 18f * d, -13f * d, bx + 34f * d, -1f * d)
                }
                drawPath(wp, Color(0xFF1E293B), style = Stroke(width = 1.6f * d, cap = StrokeCap.Round))
            }
        }
    }

    /** Draws built-in side ports, cable harnesses, stickers, hinges, vents, or rear frames */
    private fun DrawScope.drawRigChromeBehind(
        style: String,
        cfg: StudioDesignConfig,
        phosphor: Color,
        accent: Color,
        op: Float
    ) {
        val d = 1.dp.toPx()
        val wires = cfg.suggestionBarRigWires

        when (style) {
            "quad_monitors" -> {
                // Bright safety-orange 3D-printed hinged frame brackets peeking behind all 4 pods!
                val railColor = Color(0xFFEA580C).copy(alpha = (op * 0.96f).coerceIn(0.4f, 1f))
                val railDark = Color(0xFF9A3412).copy(alpha = op)
                val ry = size.height * 0.44f
                val rh = 7.5f * d
                drawRoundRect(railDark, Offset(6f * d, ry + 2f * d), Size((size.width - 12f * d).coerceAtLeast(10f), rh), CornerRadius(2f * d))
                drawRoundRect(railColor, Offset(6f * d, ry), Size((size.width - 12f * d).coerceAtLeast(10f), rh), CornerRadius(2f * d))
                // Vertical hinge struts between pods
                listOf(0.24f, 0.50f, 0.76f).forEach { frac ->
                    val sx = size.width * frac
                    drawRoundRect(railColor, Offset(sx - 2.6f * d, size.height * 0.14f), Size(5.2f * d, size.height * 0.78f), CornerRadius(1.5f * d))
                    drawBolt(Offset(sx, size.height * 0.52f), 1.4f * d)
                }
                // Overhead black jumper wires arcing UP out of one monitor top & into the next!
                if (wires) {
                    val arcs = listOf(
                        Triple(0.18f, 0.36f, -8.5f * d),
                        Triple(0.44f, 0.62f, -10.5f * d),
                        Triple(0.68f, 0.84f, -7.8f * d)
                    )
                    arcs.forEach { (f1, f2, peakY) ->
                        val x1 = size.width * f1
                        val x2 = size.width * f2
                        val p = Path().apply {
                            moveTo(x1, 3f * d)
                            quadraticBezierTo((x1 + x2) * 0.5f, peakY, x2, 3f * d)
                        }
                        val wireCol = listOf(Color(0xFFF97316), phosphor, Color(0xFFE2E8F0))[arcs.indexOf(Triple(f1, f2, peakY)).coerceIn(0, 2)]
                        drawPath(p, Color.Black.copy(alpha = 0.85f), style = Stroke(width = 3.4f * d, cap = StrokeCap.Round))
                        drawPath(p, wireCol, style = Stroke(width = 2.1f * d, cap = StrokeCap.Round))
                        drawPath(p, Color.White.copy(alpha = 0.45f), style = Stroke(width = 0.7f * d, cap = StrokeCap.Round))
                        // Realistic metallic socket boots seated flush on top monitor bezel!
                        listOf(x1, x2).forEach { sx ->
                            drawRoundRect(Color(0xFF0F172A), Offset(sx - 2.6f * d, -1.6f * d), Size(5.2f * d, 4.4f * d), CornerRadius(0.9f * d))
                            drawRoundRect(Color(0xFFCBD5E1), Offset(sx - 2.6f * d, -1.6f * d), Size(5.2f * d, 4.4f * d), CornerRadius(0.9f * d), style = Stroke(0.75f * d))
                            drawRect(wireCol, Offset(sx - 1.4f * d, -1.2f * d), Size(2.8f * d, 1.4f * d))
                        }
                    }
                }
            }

            "pi_port_wing" -> {
                // Chunky metallic USB-3 / Ethernet / HDMI port stack protruding OUT the left edge!
                val px = -7.5f * d
                // Top silver Ethernet block
                drawRoundRect(Color(0xFF94A3B8), Offset(px, size.height * 0.14f), Size(9f * d, 10f * d), CornerRadius(1.2f * d))
                drawRect(Color(0xFF0F172A), Offset(px + 1f * d, size.height * 0.18f), Size(4.5f * d, 6.5f * d))
                // Middle blue USB-3 ports
                drawRoundRect(Color(0xFFCBD5E1), Offset(px, size.height * 0.42f), Size(9f * d, 10f * d), CornerRadius(1.2f * d))
                drawRect(Color(0xFF2563EB), Offset(px + 1f * d, size.height * 0.46f), Size(4.8f * d, 2.2f * d))
                drawRect(Color(0xFF2563EB), Offset(px + 1f * d, size.height * 0.52f), Size(4.8f * d, 2.2f * d))
                // Bottom black HDMI plug + looping coil wire
                drawRoundRect(Color(0xFF1E293B), Offset(px - 2f * d, size.height * 0.68f), Size(11f * d, 6.5f * d), CornerRadius(1.2f * d))
                if (wires) {
                    val p = Path().apply {
                        moveTo(px - 1f * d, size.height * 0.75f)
                        quadraticBezierTo(-13f * d, size.height * 0.96f, 6f * d, size.height + 5f * d)
                    }
                    drawPath(p, Color(0xFF0F172A), style = Stroke(width = 2.4f * d, cap = StrokeCap.Round))
                    drawPath(p, Color(0xFF475569), style = Stroke(width = 0.8f * d, cap = StrokeCap.Round))
                }
                // Dual heavy silver barrel hinges along bottom
                listOf(0.26f, 0.74f).forEach { frac ->
                    val hx = size.width * frac - 9f * d
                    drawRoundRect(
                        Brush.verticalGradient(listOf(Color(0xFFE2E8F0), Color(0xFF475569), Color(0xFF1E293B))),
                        Offset(hx, size.height - 2.2f * d),
                        Size(18f * d, 5.2f * d),
                        CornerRadius(2.4f * d)
                    )
                }
            }

            "sticker_deck" -> {
                // Twin dark hinge arms on bottom
                listOf(0.24f, 0.76f).forEach { frac ->
                    drawRoundRect(Color(0xFF1E293B), Offset(size.width * frac - 5f * d, size.height - 2.5f * d), Size(10f * d, 6f * d), CornerRadius(1.5f * d))
                }
                // White chunky USB plug sticking OUT left side + white loop cable!
                drawRoundRect(Color(0xFFF8FAFC), Offset(-7.5f * d, size.height * 0.42f), Size(10f * d, 7.5f * d), CornerRadius(2f * d))
                drawRect(Color(0xFFCBD5E1), Offset(-1.5f * d, size.height * 0.45f), Size(3f * d, 4.5f * d))
                if (wires) {
                    val p = Path().apply {
                        moveTo(-7f * d, size.height * 0.50f)
                        quadraticBezierTo(-13f * d, size.height * 0.88f, 4f * d, size.height + 5f * d)
                    }
                    drawPath(p, Color(0xFFF1F5F9), style = Stroke(width = 2.3f * d, cap = StrokeCap.Round))
                }
            }

            "acrylic_wired" -> {
                // Twin black curved side cables plugging into left edge
                if (wires) {
                    listOf(0.28f to -11f * d, 0.60f to -14f * d).forEach { (fy, bend) ->
                        val sy = size.height * fy
                        drawRoundRect(Color(0xFF111827), Offset(-6.5f * d, sy - 3f * d), Size(9f * d, 6f * d), CornerRadius(1.2f * d))
                        val p = Path().apply {
                            moveTo(-6f * d, sy)
                            quadraticBezierTo(bend, sy + 12f * d, 6f * d, size.height + 4f * d)
                        }
                        drawPath(p, Color(0xFF0F172A), style = Stroke(width = 2.3f * d, cap = StrokeCap.Round))
                    }
                }
            }

            "hex_truss_case" -> {
                // Bottom heavy twin latches/hinges
                listOf(0.22f, 0.78f).forEach { frac ->
                    drawRoundRect(Color(0xFF475569), Offset(size.width * frac - 6f * d, size.height - 2.5f * d), Size(12f * d, 5.5f * d), CornerRadius(1.5f * d))
                }
                // Center patch cable drooping from the middle truss
                if (wires) {
                    val p = Path().apply {
                        moveTo(size.width * 0.44f, size.height - 2f * d)
                        quadraticBezierTo(size.width * 0.50f, size.height + 6f * d, size.width * 0.56f, size.height - 2f * d)
                    }
                    drawPath(p, Color(0xFF111827), style = Stroke(width = 2.2f * d, cap = StrokeCap.Round))
                }
            }

            "handheld_rig" -> {
                // Dual metal support rail ends peeking at corners
                drawRect(Color(0xFF94A3B8), Offset(-4f * d, size.height * 0.16f), Size(size.width + 8f * d, 2.2f * d))
                drawRect(Color(0xFF94A3B8), Offset(-4f * d, size.height * 0.80f), Size(size.width + 8f * d, 2.2f * d))
                // Left-side multi-wire cable harness bundled with red & purple Velcro straps!
                if (wires) {
                    listOf(-3.5f * d, -6f * d, -8.5f * d).forEachIndexed { idx, ox ->
                        val p = Path().apply {
                            moveTo(0f, size.height * (0.28f + idx * 0.16f))
                            quadraticBezierTo(ox - 5f * d, size.height * 0.58f, ox + 2f * d, size.height + 4f * d)
                        }
                        drawPath(p, if (idx == 1) Color(0xFF334155) else Color(0xFF0F172A), style = Stroke(width = 2.0f * d, cap = StrokeCap.Round))
                    }
                    // Red & purple Velcro straps binding the left harness!
                    drawRoundRect(Color(0xFFDC2626), Offset(-9.5f * d, size.height * 0.42f), Size(8f * d, 3.0f * d), CornerRadius(1f * d))
                    drawRoundRect(Color(0xFF7C3AED), Offset(-9.5f * d, size.height * 0.66f), Size(8f * d, 3.0f * d), CornerRadius(1f * d))
                }
            }

            "crt_top_knobs" -> {
                // Front-right hanging patch cord looping down into keyboard!
                if (wires) {
                    val p = Path().apply {
                        moveTo(size.width - 7f * d, size.height * 0.64f)
                        quadraticBezierTo(size.width + 7f * d, size.height * 0.84f, size.width - 2f * d, size.height + 6f * d)
                    }
                    drawPath(p, Color(0xFF0F172A), style = Stroke(width = 2.4f * d, cap = StrokeCap.Round))
                    drawPath(p, phosphor.copy(alpha = 0.35f), style = Stroke(width = 0.9f * d, cap = StrokeCap.Round))
                }
            }
        }
    }

    @Composable
    fun BarContainer(
        cfg: StudioDesignConfig,
        modifier: Modifier = Modifier,
        content: @Composable () -> Unit
    ) {
        val style = resolveStyle(cfg.suggestionBarStyle)
        if (style == "classic") {
            Box(modifier = modifier) { content() }
            return
        }
        val op = cfg.suggestionBarOpacity.coerceIn(0.25f, 1.0f)
        val tilt = cfg.suggestionBarTiltDeg.coerceIn(-38f, 38f)
        val absTilt = kotlin.math.abs(tilt)
        val (baseScr, phosphor) = screenColors(cfg.suggestionBarScreenTint)
        val bright = cfg.suggestionBarScreenBrightness.coerceIn(0.25f, 1.4f)
        val litScr = brighten(baseScr, bright)
        val accent = accentColor(cfg)
        val addon = resolveTopAddon(cfg)

        // Real 3D desk-monitor tilt: negative swings the TOP forward toward your eyes; positive leans back!
        val tiltModifier = Modifier
            .graphicsLayer {
                clip = false
                transformOrigin = if (tilt < 0f) TransformOrigin(0.5f, 0.88f) else TransformOrigin(0.5f, 0.5f)
                rotationX = tilt
                cameraDistance = if (tilt < 0f) 9.5f * density else 11f * density
            }
            .drawBehind {
                if (absTilt > 2f) {
                    val shadowH = (3.5f + absTilt * 0.18f).dp.toPx()
                    drawRoundRect(
                        color = Color.Black.copy(alpha = if (tilt < 0f) 0.70f else 0.62f),
                        topLeft = Offset(3.dp.toPx(), size.height - shadowH * 0.55f),
                        size = Size((size.width - 6.dp.toPx()).coerceAtLeast(8f), shadowH),
                        cornerRadius = CornerRadius(4.dp.toPx())
                    )
                    if (tilt < -4f) {
                        val rimAlpha = ((absTilt / 38f) * 0.30f).coerceIn(0f, 0.30f)
                        drawLine(
                            color = Color.White.copy(alpha = rimAlpha),
                            start = Offset(6.dp.toPx(), 1.dp.toPx()),
                            end = Offset((size.width - 6.dp.toPx()).coerceAtLeast(8f), 1.dp.toPx()),
                            strokeWidth = 1.4.dp.toPx()
                        )
                    }
                }
                drawRigChromeBehind(style, cfg, phosphor, accent, op)
            }

        val topAddonOverlay = Modifier.drawWithContent {
            drawContent()
            drawTopAddon(addon, phosphor, accent)
        }

        when (style) {
            "crt_top_knobs" -> {
                val outerShape = RoundedCornerShape(10.dp)
                val innerShape = RoundedCornerShape(7.dp)
                Box(
                    modifier = modifier
                        .then(tiltModifier)
                        .then(topAddonOverlay)
                        .padding(horizontal = 3.dp, vertical = 1.dp)
                        .background(Color(0xFF18181B).copy(alpha = op), outerShape)
                        .padding(bottom = 4.2.dp)
                        .background(Brush.verticalGradient(listOf(Color(0xFF5A5A63).copy(alpha = op), Color(0xFF2B2B30).copy(alpha = op))), outerShape)
                        .border(1.4.dp, Color(0xFF94A3B8).copy(alpha = 0.68f), outerShape)
                        .padding(start = 6.dp, end = 36.dp, top = 3.5.dp, bottom = 3.5.dp)
                        .drawBehind {
                            if (cfg.suggestionBarBoltsEnabled) {
                                // Circular Ergo Touchpad radar bay
                                val rx = size.width + 21.dp.toPx()
                                val ry = size.height * 0.48f
                                drawCircle(Color(0xFF18181B), 9.dp.toPx(), Offset(rx, ry))
                                drawCircle(Color(0xFF64748B), 9.dp.toPx(), Offset(rx, ry), style = Stroke(1.dp.toPx()))
                                drawCircle(phosphor.copy(alpha = 0.55f), 4.5.dp.toPx(), Offset(rx, ry), style = Stroke(0.9.dp.toPx()))
                                drawCircle(phosphor.copy(alpha = 0.85f), 1.5.dp.toPx(), Offset(rx, ry))
                                // 3 vertical micro rotary dials
                                val kx = size.width + 8.dp.toPx()
                                listOf(0.22f, 0.50f, 0.78f).forEach { frac ->
                                    val ky = size.height * frac
                                    drawCircle(Color(0xFF18181B), 3.1.dp.toPx(), Offset(kx, ky))
                                    drawCircle(Color(0xFF94A3B8), 2.1.dp.toPx(), Offset(kx, ky), style = Stroke(0.8.dp.toPx()))
                                    drawLine(phosphor, Offset(kx, ky), Offset(kx + 1.6.dp.toPx(), ky - 1.4.dp.toPx()), strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round)
                                }
                                // Tiny front-right jack socket
                                drawCircle(Color(0xFF0F172A), 2.4.dp.toPx(), Offset(size.width + 30.dp.toPx(), size.height * 0.72f))
                                drawCircle(Color(0xFFCBD5E1), 1.3.dp.toPx(), Offset(size.width + 30.dp.toPx(), size.height * 0.72f))
                            }
                        }
                        .clip(innerShape)
                        .background(Brush.verticalGradient(listOf(lighten(litScr, 0.14f).copy(alpha = (op + 0.08f).coerceAtMost(0.99f)), litScr.copy(alpha = (op + 0.1f).coerceAtMost(0.99f)))))
                        .border(1.4.dp, phosphor.copy(alpha = (0.45f + 0.4f * cfg.suggestionBarScreenGlow).coerceAtMost(0.98f)), innerShape)
                        .drawWithContent {
                            drawContent()
                            drawScreenEffects(cfg, phosphor)
                        },
                    contentAlignment = Alignment.Center
                ) { content() }
            }

            "yarhio_wedge" -> {
                // Slanted cream/slate ultrawide deck with bottom louver vents + tiny glowing OLED voltage strip!
                val outerShape = RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
                val innerShape = RoundedCornerShape(4.dp)
                Box(
                    modifier = modifier
                        .then(tiltModifier)
                        .then(topAddonOverlay)
                        .padding(horizontal = 3.dp, vertical = 1.dp)
                        .background(Color(0xFF334155).copy(alpha = op), outerShape)
                        .padding(bottom = 6.5.dp)
                        .background(Brush.verticalGradient(listOf(Color(0xFFD6D3CD).copy(alpha = op), Color(0xFF94989E).copy(alpha = op))), outerShape)
                        .border(1.2.dp, Color(0xFFE5E7EB).copy(alpha = 0.72f), outerShape)
                        .drawBehind {
                            // Tiny glowing OLED voltage strip on bottom-left chin!
                            val d = 1.dp.toPx()
                            val vx = 10f * d
                            val vy = size.height - 5.2f * d
                            drawRoundRect(Color(0xFF041820), Offset(vx, vy), Size(28f * d, 4.0f * d), CornerRadius(1f * d))
                            drawRect(Color(0xFF22D3EE).copy(alpha = 0.9f), Offset(vx + 2f * d, vy + 1.4f * d), Size(14f * d, 1.2f * d))
                            drawRect(Color(0xFF38BDF8).copy(alpha = 0.75f), Offset(vx + 18f * d, vy + 1.4f * d), Size(7f * d, 1.2f * d))
                            // Angled cooling vent louver slits across the chin!
                            var lx = 44f * d
                            while (lx < size.width - 10f * d) {
                                drawLine(Color(0xFF1F2937).copy(alpha = 0.75f), Offset(lx, size.height - 5.0f * d), Offset(lx + 1.4f * d, size.height - 1.2f * d), strokeWidth = 1.3f * d)
                                lx += 4.2f * d
                            }
                        }
                        .padding(start = 5.dp, end = 5.dp, top = 3.dp, bottom = 7.dp)
                        .clip(innerShape)
                        .background(Brush.verticalGradient(listOf(lighten(litScr, 0.14f).copy(alpha = (op + 0.08f).coerceAtMost(0.99f)), litScr.copy(alpha = (op + 0.12f).coerceAtMost(0.99f)))))
                        .border(1.2.dp, phosphor.copy(alpha = 0.52f), innerShape)
                        .drawWithContent {
                            drawContent()
                            drawScreenEffects(cfg, phosphor)
                        },
                    contentAlignment = Alignment.Center
                ) { content() }
            }

            "pi_port_wing" -> {
                // Sleek angled matte-black tablet with exposed left USB-3/Ethernet port stack & silver barrel hinges!
                val outerShape = RoundedCornerShape(7.dp)
                val innerShape = RoundedCornerShape(4.dp)
                Box(
                    modifier = modifier
                        .then(tiltModifier)
                        .then(topAddonOverlay)
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                        .background(Color(0xFF090B10).copy(alpha = op), outerShape)
                        .padding(bottom = 4.0.dp)
                        .background(Brush.verticalGradient(listOf(Color(0xFF2B313C).copy(alpha = op), Color(0xFF11151C).copy(alpha = op))), outerShape)
                        .border(1.2.dp, Color(0xFF64748B).copy(alpha = 0.6f), outerShape)
                        .padding(start = 5.dp, end = 5.dp, top = 3.dp, bottom = 3.dp)
                        .clip(innerShape)
                        .background(Brush.verticalGradient(listOf(lighten(litScr, 0.14f).copy(alpha = (op + 0.08f).coerceAtMost(0.99f)), litScr.copy(alpha = (op + 0.12f).coerceAtMost(0.99f)))))
                        .border(1.1.dp, phosphor.copy(alpha = 0.52f), innerShape)
                        .drawWithContent {
                            drawContent()
                            drawScreenEffects(cfg, phosphor)
                        },
                    contentAlignment = Alignment.Center
                ) { content() }
            }

            "sticker_deck" -> {
                // Cream/beige vintage monitor housing decorated with colorful mini corner stickers!
                val outerShape = RoundedCornerShape(8.dp)
                val innerShape = RoundedCornerShape(4.5.dp)
                Box(
                    modifier = modifier
                        .then(tiltModifier)
                        .then(topAddonOverlay)
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                        .background(Color(0xFFB5A892).copy(alpha = op), outerShape)
                        .padding(bottom = 4.2.dp)
                        .background(Brush.verticalGradient(listOf(Color(0xFFEDE6D6).copy(alpha = op), Color(0xFFD6CCB8).copy(alpha = op))), outerShape)
                        .border(1.2.dp, Color(0xFFF8F4EA).copy(alpha = 0.8f), outerShape)
                        .padding(start = 10.dp, end = 10.dp, top = 3.5.dp, bottom = 4.dp)
                        .drawWithContent {
                            drawContent()
                            val d = 1.dp.toPx()
                            // Magenta warning tape sticker top-left!
                            drawRoundRect(Color(0xFFEC4899), Offset(-7f * d, -2.5f * d), Size(10f * d, 4.2f * d), CornerRadius(0.8f * d))
                            // Yellow smiley dot sticker bottom-left!
                            drawCircle(Color(0xFFFACC15), radius = 3.1f * d, center = Offset(-4.8f * d, size.height - 2.5f * d))
                            drawCircle(Color(0xFF1F2937), radius = 0.5f * d, center = Offset(-5.8f * d, size.height - 3.0f * d))
                            drawCircle(Color(0xFF1F2937), radius = 0.5f * d, center = Offset(-3.8f * d, size.height - 3.0f * d))
                            // Teal + Orange decals on right bezel!
                            drawRoundRect(Color(0xFF22C55E), Offset(size.width + 0.5f * d, 1.5f * d), Size(6.5f * d, 5.2f * d), CornerRadius(1f * d))
                            drawRoundRect(Color(0xFFF97316), Offset(size.width + 1.0f * d, size.height - 7.5f * d), Size(6f * d, 5f * d), CornerRadius(1.2f * d))
                        }
                        .clip(innerShape)
                        .background(Brush.verticalGradient(listOf(lighten(litScr, 0.14f).copy(alpha = (op + 0.08f).coerceAtMost(0.99f)), litScr.copy(alpha = (op + 0.12f).coerceAtMost(0.99f)))))
                        .border(1.1.dp, Color(0xFF27272A), innerShape)
                        .drawWithContent {
                            drawContent()
                            drawScreenEffects(cfg, phosphor)
                        },
                    contentAlignment = Alignment.Center
                ) { content() }
            }

            "acrylic_wired" -> {
                // Dark translucent smoked-acrylic frame with chunky bolted corner ears + top dongles!
                val outerShape = RoundedCornerShape(6.dp)
                val innerShape = RoundedCornerShape(3.5.dp)
                Box(
                    modifier = modifier
                        .then(tiltModifier)
                        .then(topAddonOverlay)
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                        .background(Color(0xFF0A0F18).copy(alpha = (op * 0.72f).coerceIn(0.35f, 0.9f)), outerShape)
                        .padding(bottom = 3.8.dp)
                        .background(Brush.verticalGradient(listOf(Color(0xFF334155).copy(alpha = (op * 0.55f).coerceIn(0.25f, 0.8f)), Color(0xFF0F172A).copy(alpha = (op * 0.78f).coerceIn(0.35f, 0.92f)))), outerShape)
                        .border(1.4.dp, Color(0xFF94A3B8).copy(alpha = 0.52f), outerShape)
                        .drawWithContent {
                            drawContent()
                            val d = 1.dp.toPx()
                            // Corner hex-bolt ears
                            listOf(
                                Offset(3f * d, 3f * d),
                                Offset(size.width - 3f * d, 3f * d),
                                Offset(3f * d, size.height - 3f * d),
                                Offset(size.width - 3f * d, size.height - 3f * d)
                            ).forEach { c ->
                                drawBolt(c, 2.0f * d)
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .clip(innerShape)
                        .background(Brush.verticalGradient(listOf(lighten(litScr, 0.16f).copy(alpha = (op + 0.08f).coerceAtMost(0.99f)), litScr.copy(alpha = (op + 0.12f).coerceAtMost(0.99f)))))
                        .border(1.0.dp, phosphor.copy(alpha = 0.6f), innerShape)
                        .drawWithContent {
                            drawContent()
                            drawScreenEffects(cfg, phosphor)
                        },
                    contentAlignment = Alignment.Center
                ) { content() }
            }

            "hex_truss_case" -> {
                // Cream outer suitcase + safety-orange diagonal truss lattice behind recessed pods + top carry handle!
                val outerShape = RoundedCornerShape(7.dp)
                Box(
                    modifier = modifier
                        .then(tiltModifier)
                        .then(topAddonOverlay)
                        .padding(horizontal = 3.dp, vertical = 1.dp)
                        .background(Color(0xFF7C2D12).copy(alpha = op), outerShape)
                        .padding(bottom = 4.0.dp)
                        .background(Color(0xFFE7E2D8).copy(alpha = op), outerShape)
                        .border(1.5.dp, Color(0xFFEA580C), outerShape)
                        .drawBehind {
                            val d = 1.dp.toPx()
                            // Bright safety-orange diagonal hex-truss lattice!
                            val orange = Color(0xFFF97316).copy(alpha = 0.85f)
                            var x = 0f
                            val step = 12f * d
                            while (x < size.width) {
                                drawLine(orange, Offset(x, 0f), Offset(x + step, size.height), strokeWidth = 1.6f * d)
                                drawLine(orange, Offset(x + step, 0f), Offset(x, size.height), strokeWidth = 1.6f * d)
                                x += step
                            }
                        }
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) { content() }
            }

            "wood_dual_deck" -> {
                // Warm natural bamboo/walnut wood-grain box frame with brass side latch!
                val outerShape = RoundedCornerShape(6.dp)
                Box(
                    modifier = modifier
                        .then(tiltModifier)
                        .then(topAddonOverlay)
                        .padding(horizontal = 3.dp, vertical = 1.dp)
                        .background(Color(0xFF451A03).copy(alpha = op), outerShape)
                        .padding(bottom = 4.4.dp)
                        .background(Brush.verticalGradient(listOf(Color(0xFFB47B44).copy(alpha = op), Color(0xFF7C4D25).copy(alpha = op))), outerShape)
                        .border(1.3.dp, Color(0xFFD9A66E).copy(alpha = 0.72f), outerShape)
                        .drawBehind {
                            val d = 1.dp.toPx()
                            // Subtle horizontal wood grain streaks
                            var gy = 3f * d
                            while (gy < size.height - 2f * d) {
                                drawLine(Color(0xFF451A03).copy(alpha = 0.22f), Offset(2f * d, gy), Offset(size.width - 2f * d, gy + 0.6f * d), strokeWidth = 0.8f * d)
                                gy += 4.2f * d
                            }
                            // Tiny brass latch clasp on right edge
                            drawRoundRect(Color(0xFFF59E0B), Offset(size.width - 3f * d, size.height * 0.36f), Size(4.5f * d, 9f * d), CornerRadius(1f * d))
                            drawBolt(Offset(size.width - 0.8f * d, size.height * 0.48f), 1.1f * d, brass = true)
                        }
                        .padding(horizontal = 5.dp, vertical = 3.5.dp),
                    contentAlignment = Alignment.Center
                ) { content() }
            }

            "handheld_rig" -> {
                // Rugged amber/dark handheld console bar with left D-pad/stick & right ABXY micro buttons!
                val outerShape = RoundedCornerShape(12.dp)
                val innerShape = RoundedCornerShape(5.dp)
                Box(
                    modifier = modifier
                        .then(tiltModifier)
                        .then(topAddonOverlay)
                        .padding(horizontal = 3.dp, vertical = 1.dp)
                        .background(Color(0xFF1C1917).copy(alpha = op), outerShape)
                        .padding(bottom = 4.2.dp)
                        .background(Brush.horizontalGradient(listOf(Color(0xFFD97706).copy(alpha = op), Color(0xFF292524).copy(alpha = op), Color(0xFF292524).copy(alpha = op), Color(0xFFB45309).copy(alpha = op))), outerShape)
                        .border(1.3.dp, Color(0xFFF59E0B).copy(alpha = 0.62f), outerShape)
                        .padding(start = 24.dp, end = 24.dp, top = 3.dp, bottom = 3.dp)
                        .drawBehind {
                            val d = 1.dp.toPx()
                            // Left micro thumb-stick + D-pad cross
                            drawCircle(Color(0xFF0C0A09), 4.2f * d, Offset(-13f * d, size.height * 0.32f))
                            drawCircle(Color(0xFF57534E), 2.8f * d, Offset(-13f * d, size.height * 0.32f))
                            val dx = -13f * d
                            val dy = size.height * 0.72f
                            drawRect(Color(0xFF0C0A09), Offset(dx - 4f * d, dy - 1.3f * d), Size(8f * d, 2.6f * d))
                            drawRect(Color(0xFF0C0A09), Offset(dx - 1.3f * d, dy - 4f * d), Size(2.6f * d, 8f * d))
                            // Right micro stick + 4 ABXY buttons
                            val rx = size.width + 13f * d
                            drawCircle(Color(0xFF0C0A09), 4.2f * d, Offset(rx, size.height * 0.70f))
                            drawCircle(Color(0xFF57534E), 2.8f * d, Offset(rx, size.height * 0.70f))
                            listOf(
                                Offset(rx, size.height * 0.20f),
                                Offset(rx, size.height * 0.42f),
                                Offset(rx - 3.6f * d, size.height * 0.31f),
                                Offset(rx + 3.6f * d, size.height * 0.31f)
                            ).forEach { bc -> drawCircle(Color(0xFF0C0A09), 1.6f * d, bc) }
                        }
                        .clip(innerShape)
                        .background(Brush.verticalGradient(listOf(lighten(litScr, 0.14f).copy(alpha = (op + 0.08f).coerceAtMost(0.99f)), litScr.copy(alpha = (op + 0.12f).coerceAtMost(0.99f)))))
                        .border(1.1.dp, phosphor.copy(alpha = 0.56f), innerShape)
                        .drawWithContent {
                            drawContent()
                            drawScreenEffects(cfg, phosphor)
                        },
                    contentAlignment = Alignment.Center
                ) { content() }
            }

            "server_rack" -> {
                // 1U Server Rack with side mounting ears, hex bolts, blinky status LEDs & patch ports!
                val outerShape = RoundedCornerShape(4.dp)
                Box(
                    modifier = modifier
                        .then(tiltModifier)
                        .then(topAddonOverlay)
                        .padding(horizontal = 3.dp, vertical = 1.dp)
                        .background(Color(0xFF05070B).copy(alpha = op), outerShape)
                        .padding(bottom = 3.8.dp)
                        .background(Color(0xFF1F2937).copy(alpha = op), outerShape)
                        .border(1.2.dp, Color(0xFF64748B).copy(alpha = 0.85f), outerShape)
                        .drawBehind {
                            val d = 1.dp.toPx()
                            // Left & right rack ears + mounting bolts + link LEDs
                            listOf(0f, size.width - 10f * d).forEach { ex ->
                                drawRect(Color(0xFF334155), Offset(ex, 0f), Size(10f * d, size.height))
                                drawBolt(Offset(ex + 5f * d, 6f * d), 1.8f * d)
                                drawBolt(Offset(ex + 5f * d, size.height - 6f * d), 1.8f * d)
                                drawCircle(Color(0xFF22C55E), 1.5f * d, Offset(ex + 5f * d, size.height * 0.42f))
                                drawCircle(phosphor, 1.5f * d, Offset(ex + 5f * d, size.height * 0.60f))
                            }
                        }
                        .padding(start = 12.dp, end = 12.dp, top = 3.dp, bottom = 3.dp),
                    contentAlignment = Alignment.Center
                ) { content() }
            }

            "flight_cockpit" -> {
                // Aviation MFD Cockpit bezel with micro tactical edge buttons & amber caution trim!
                val outerShape = RoundedCornerShape(6.dp)
                Box(
                    modifier = modifier
                        .then(tiltModifier)
                        .then(topAddonOverlay)
                        .padding(horizontal = 3.dp, vertical = 1.dp)
                        .background(Color(0xFF090C10).copy(alpha = op), outerShape)
                        .padding(bottom = 4.2.dp)
                        .background(Color(0xFF1E242B).copy(alpha = op), outerShape)
                        .border(1.4.dp, Color(0xFFF59E0B).copy(alpha = 0.82f), outerShape)
                        .drawBehind {
                            val d = 1.dp.toPx()
                            // Micro MFD soft-keys along top & bottom bezels!
                            var bx = 18f * d
                            while (bx < size.width - 18f * d) {
                                drawRoundRect(Color(0xFF475569), Offset(bx, 1.2f * d), Size(6f * d, 2.5f * d), CornerRadius(0.6f * d))
                                drawRoundRect(Color(0xFF475569), Offset(bx, size.height - 3.7f * d), Size(6f * d, 2.5f * d), CornerRadius(0.6f * d))
                                bx += 14f * d
                            }
                        }
                        .padding(start = 6.dp, end = 6.dp, top = 4.5.dp, bottom = 4.5.dp),
                    contentAlignment = Alignment.Center
                ) { content() }
            }

            "oscilloscope" -> {
                // Retro Lab Oscilloscope bezel with grid ticks, micro BNC connector & side gain dial!
                val outerShape = RoundedCornerShape(8.dp)
                val innerShape = RoundedCornerShape(5.dp)
                Box(
                    modifier = modifier
                        .then(tiltModifier)
                        .then(topAddonOverlay)
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                        .background(Color(0xFF14181D).copy(alpha = op), outerShape)
                        .padding(bottom = 4.2.dp)
                        .background(Brush.verticalGradient(listOf(Color(0xFF4B5563).copy(alpha = op), Color(0xFF272E38).copy(alpha = op))), outerShape)
                        .border(1.3.dp, Color(0xFF9CA3AF).copy(alpha = 0.78f), outerShape)
                        .padding(start = 6.dp, end = 34.dp, top = 3.5.dp, bottom = 3.5.dp)
                        .drawBehind {
                            val d = 1.dp.toPx()
                            // Side rotary gain knob + BNC coax jack
                            val kx = size.width + 16f * d
                            drawCircle(Color(0xFF111827), 7.5f * d, Offset(kx, size.height * 0.34f))
                            drawCircle(Color(0xFFCBD5E1), 6.0f * d, Offset(kx, size.height * 0.34f), style = Stroke(1.0f * d))
                            drawLine(Color(0xFF22C55E), Offset(kx, size.height * 0.34f), Offset(kx + 3.5f * d, size.height * 0.24f), strokeWidth = 1.4f * d, cap = StrokeCap.Round)
                            drawCircle(Color(0xFFE2E8F0), 4.0f * d, Offset(kx, size.height * 0.74f))
                            drawCircle(Color(0xFF0F172A), 2.1f * d, Offset(kx, size.height * 0.74f))
                        }
                        .clip(innerShape)
                        .background(Color(0xFF041A12).copy(alpha = (op + 0.08f).coerceAtMost(0.99f)))
                        .border(1.3.dp, Color(0xFF22C55E).copy(alpha = 0.85f), innerShape)
                        .drawWithContent {
                            val d = 1.dp.toPx()
                            // Faint oscilloscope graticule grid
                            var gx = size.width * 0.16f
                            while (gx < size.width) {
                                drawLine(Color(0xFF22C55E).copy(alpha = 0.18f), Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 0.8f * d)
                                gx += size.width * 0.16f
                            }
                            drawLine(Color(0xFF22C55E).copy(alpha = 0.22f), Offset(0f, size.height * 0.5f), Offset(size.width, size.height * 0.5f), strokeWidth = 0.8f * d)
                            drawContent()
                            drawScreenEffects(cfg, Color(0xFF22C55E))
                        },
                    contentAlignment = Alignment.Center
                ) { content() }
            }

            "cassette_deck" -> {
                // Retro Walkman / cyber-cassette window with dual mini tape reels & metallic transport strip!
                val outerShape = RoundedCornerShape(9.dp)
                val innerShape = RoundedCornerShape(4.dp)
                Box(
                    modifier = modifier
                        .then(tiltModifier)
                        .then(topAddonOverlay)
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                        .background(Color(0xFF0F172A).copy(alpha = op), outerShape)
                        .padding(bottom = 4.5.dp)
                        .background(Brush.verticalGradient(listOf(Color(0xFFD6D3D1).copy(alpha = op), Color(0xFF78716C).copy(alpha = op))), outerShape)
                        .border(1.3.dp, Color(0xFFF5F5F4).copy(alpha = 0.8f), outerShape)
                        .padding(start = 24.dp, end = 24.dp, top = 3.5.dp, bottom = 4.0.dp)
                        .drawBehind {
                            val d = 1.dp.toPx()
                            // Twin mini tape reels flanking the word display!
                            listOf(-12f * d, size.width + 12f * d).forEach { rx ->
                                val ry = size.height * 0.50f
                                drawCircle(Color(0xFF1C1917), 7.2f * d, Offset(rx, ry))
                                drawCircle(Color(0xFFF8FAFC), 4.6f * d, Offset(rx, ry), style = Stroke(1.3f * d))
                                drawCircle(Color(0xFFF97316), 1.9f * d, Offset(rx, ry))
                            }
                        }
                        .clip(innerShape)
                        .background(Brush.verticalGradient(listOf(lighten(litScr, 0.14f).copy(alpha = (op + 0.08f).coerceAtMost(0.99f)), litScr.copy(alpha = (op + 0.12f).coerceAtMost(0.99f)))))
                        .border(1.2.dp, Color(0xFFF97316).copy(alpha = 0.85f), innerShape)
                        .drawWithContent {
                            drawContent()
                            drawScreenEffects(cfg, phosphor)
                        },
                    contentAlignment = Alignment.Center
                ) { content() }
            }

            "quad_slim_oled" -> {
                // Ultra-clean anodized titanium slim quad strip (minimal shadow rail, maximum crisp text!)
                Box(
                    modifier = modifier
                        .then(tiltModifier)
                        .then(topAddonOverlay)
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                        .drawBehind {
                            val d = 1.dp.toPx()
                            // Thin sleek mounting spine behind the pods
                            drawRoundRect(
                                Color(0xFF0A0E14).copy(alpha = (op * 0.55f).coerceIn(0f, 0.85f)),
                                Offset(10f * d, size.height * 0.50f - 2.5f * d),
                                Size((size.width - 20f * d).coerceAtLeast(10f), 5f * d),
                                CornerRadius(2.5f * d)
                            )
                        },
                    contentAlignment = Alignment.Center
                ) { content() }
            }

            "quad_glass_bridge" -> {
                // Floating translucent smoked-glass quad monitors so live BG GIF shines right between gaps!
                Box(
                    modifier = modifier
                        .then(tiltModifier)
                        .then(topAddonOverlay)
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                        .drawBehind {
                            val d = 1.dp.toPx()
                            // Hairline glass-rail connectors along top edge only
                            drawLine(
                                phosphor.copy(alpha = 0.35f),
                                Offset(14f * d, 1.5f * d),
                                Offset(size.width - 14f * d, 1.5f * d),
                                strokeWidth = 1.1f * d,
                                cap = StrokeCap.Round
                            )
                        },
                    contentAlignment = Alignment.Center
                ) { content() }
            }

            "quad_mech_pod" -> {
                // Studio machined aluminum crossbar holding 4 razor-clean tilted display pods!
                Box(
                    modifier = modifier
                        .then(tiltModifier)
                        .then(topAddonOverlay)
                        .padding(horizontal = 3.dp, vertical = 1.dp)
                        .drawBehind {
                            val d = 1.dp.toPx()
                            // Brushed aluminum horizontal gantry bar + tiny end-cap screws
                            drawRoundRect(
                                Brush.verticalGradient(listOf(Color(0xFF64748B), Color(0xFF334155))),
                                Offset(2f * d, size.height * 0.36f),
                                Size((size.width - 4f * d).coerceAtLeast(10f), 6.5f * d),
                                CornerRadius(2f * d)
                            )
                            drawBolt(Offset(5f * d, size.height * 0.36f + 3.25f * d), 1.6f * d)
                            drawBolt(Offset(size.width - 5f * d, size.height * 0.36f + 3.25f * d), 1.6f * d)
                        }
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) { content() }
            }

            "quad_split_twin" -> {
                // Two twin angled monitor pairs separated by a clean center split bridge!
                Box(
                    modifier = modifier
                        .then(tiltModifier)
                        .then(topAddonOverlay)
                        .padding(horizontal = 3.dp, vertical = 1.dp)
                        .drawBehind {
                            val d = 1.dp.toPx()
                            val mid = size.width * 0.5f
                            val barH = 3.4f * d
                            // Left & right twin rails
                            drawRoundRect(Color(0xFF1F2937).copy(alpha = 0.85f), Offset(6f * d, size.height * 0.50f - barH * 0.5f), Size((mid - 16f * d).coerceAtLeast(8f), barH), CornerRadius(1.5f * d))
                            drawRoundRect(Color(0xFF1F2937).copy(alpha = 0.85f), Offset(mid + 10f * d, size.height * 0.50f - barH * 0.5f), Size((mid - 16f * d).coerceAtLeast(8f), barH), CornerRadius(1.5f * d))
                            // Subtle glowing center bridge link wire matching the split keyboard divider!
                            drawLine(accent.copy(alpha = 0.72f), Offset(mid - 10f * d, size.height * 0.50f), Offset(mid + 10f * d, size.height * 0.50f), strokeWidth = 1.6f * d, cap = StrokeCap.Round)
                            drawCircle(accent.copy(alpha = 0.90f), 1.8f * d, Offset(mid, size.height * 0.50f))
                        },
                    contentAlignment = Alignment.Center
                ) { content() }
            }

            else -> {
                // Default: 3D Orange Quad Monitor Rig (4 curved tilted pods + orange bracket + overhead jumper wires!)
                Box(
                    modifier = modifier
                        .then(tiltModifier)
                        .then(topAddonOverlay)
                        .padding(horizontal = 2.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) { content() }
            }
        }
    }

    /**
     * Wraps an individual suggestion word slot. On multi-pod rigs, angles outer pods inward
     * in real 3D perspective (`rotationY` cockpit curve!) so the rig wraps around your thumbs!
     */
    fun wordSlotModifier(
        base: Modifier,
        cfg: StudioDesignConfig,
        isAutocorrect: Boolean,
        slotIndex: Int = 0,
        totalSlots: Int = 1
    ): Modifier {
        val style = resolveStyle(cfg.suggestionBarStyle)
        if (style == "classic") return base

        val (baseScr, phosphor) = screenColors(cfg.suggestionBarScreenTint)
        val bright = cfg.suggestionBarScreenBrightness.coerceIn(0.25f, 1.4f)
        val litScr = brighten(baseScr, if (isAutocorrect) bright * 1.28f else bright)
        val chassis = chassisColor(cfg)
        val op = cfg.suggestionBarOpacity.coerceIn(0.25f, 1.0f)
        val accent = accentColor(cfg)
        val slotGap = (cfg.suggestionBarGapDp * 0.5f).coerceIn(0.5f, 5.0f).dp

        if (!isMultiPod(style)) {
            return if (isAutocorrect && cfg.suggestionBarHighlightPrimary) {
                base.drawBehind {
                    val h = 2.2.dp.toPx()
                    val pad = size.width * 0.16f
                    drawLine(
                        phosphor.copy(alpha = 0.96f),
                        Offset(pad, size.height - h),
                        Offset(size.width - pad, size.height - h),
                        strokeWidth = h,
                        cap = StrokeCap.Round
                    )
                }
            } else base
        }

        // Sleek 3D pod rotationY — gentler clamp so suggestion text stays razor-readable on all 4 pods!
        val isCleanQuad = style == "quad_slim_oled" || style == "quad_glass_bridge" || style == "quad_mech_pod" || style == "quad_split_twin"
        val curve = cfg.suggestionBarCurveDeg.coerceIn(0f, if (isCleanQuad) 14f else 18f)
        val norm = if (totalSlots > 1) ((slotIndex.toFloat() / (totalSlots - 1).toFloat()) * 2f - 1f) else 0f
        val isCenterGapRight = (style == "quad_split_twin" && totalSlots >= 2 && slotIndex == totalSlots / 2)
        val isCenterGapLeft = (style == "quad_split_twin" && totalSlots >= 2 && slotIndex == (totalSlots / 2) - 1)
        val curveMod = Modifier.graphicsLayer {
            clip = false
            rotationY = -norm * curve
            translationY = abs(norm) * (if (isCleanQuad) 1.2.dp else 1.5.dp).toPx()
            cameraDistance = 12f * density
        }

        // Authentic sleek palettes per multi-pod rig (wide clean unobstructed text area!)
        val (bezelTop, bezelBot, lipCol, bezelRim) = when (style) {
            "quad_slim_oled" -> listOf(Color(0xFF14181F), Color(0xFF07090D), Color(0xFF020305), if (isAutocorrect) accent else Color(0xFF334155))
            "quad_glass_bridge" -> listOf(Color(0xFF1E293B), Color(0xFF0F172A), Color(0xFF020617), if (isAutocorrect) phosphor else Color(0xFF64748B).copy(alpha = 0.65f))
            "quad_mech_pod" -> listOf(Color(0xFF4B5563), Color(0xFF1F2937), Color(0xFF0F172A), if (isAutocorrect) Color(0xFFF97316) else Color(0xFF94A3B8))
            "quad_split_twin" -> listOf(Color(0xFF232832), Color(0xFF101319), Color(0xFF05070A), if (isAutocorrect) accent else Color(0xFF475569))
            "hex_truss_case" -> listOf(Color(0xFF475569), Color(0xFF1E293B), Color(0xFF0F172A), Color(0xFFEA580C))
            "wood_dual_deck" -> listOf(Color(0xFF27272A), Color(0xFF0F172A), Color(0xFF09090B), Color(0xFFD97706))
            "server_rack" -> listOf(Color(0xFF334155), Color(0xFF0F172A), Color(0xFF05070B), Color(0xFF38BDF8))
            "flight_cockpit" -> listOf(Color(0xFF293038), Color(0xFF10141A), Color(0xFF070A0E), Color(0xFFF59E0B))
            else -> listOf(
                lighten(chassis, if (isAutocorrect) 0.24f else 0.14f),
                darken(chassis, 0.72f),
                darken(chassis, 0.34f),
                if (isAutocorrect && cfg.suggestionBarHighlightPrimary) Color(0xFFF97316) else darken(chassis, 0.55f)
            )
        }
        val scrBorder = when {
            style == "quad_slim_oled" || style == "quad_glass_bridge" -> Color.Transparent
            isAutocorrect && cfg.suggestionBarHighlightPrimary -> accent.copy(alpha = 0.90f)
            else -> phosphor.copy(alpha = 0.36f)
        }
        val outerShape = when (style) {
            "quad_slim_oled" -> RoundedCornerShape(6.dp)
            "quad_glass_bridge" -> RoundedCornerShape(8.dp)
            "quad_mech_pod" -> RoundedCornerShape(5.dp)
            "quad_split_twin" -> RoundedCornerShape(6.dp)
            else -> RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 5.dp, bottomEnd = 5.dp)
        }
        val screenShape = RoundedCornerShape(if (isCleanQuad) 4.dp else 3.5.dp)
        val startGap = if (isCenterGapRight) 6.dp else slotGap.coerceAtLeast(1.6.dp)
        val endGap = if (isCenterGapLeft) 6.dp else slotGap.coerceAtLeast(1.6.dp)
        val lipH = when (style) {
            "quad_slim_oled" -> 1.8.dp
            "quad_glass_bridge" -> 1.4.dp
            "quad_mech_pod" -> 2.8.dp
            "quad_split_twin" -> 2.6.dp
            else -> 2.6.dp
        }
        val innerPadH = if (isCleanQuad) 1.5.dp else 2.0.dp
        val innerPadV = if (isCleanQuad) 1.5.dp else 2.0.dp
        val scrAlpha = when (style) {
            "quad_glass_bridge" -> (op * 0.58f).coerceIn(0.24f, 0.78f)
            "quad_slim_oled" -> (op * 0.88f).coerceIn(0.35f, 0.95f)
            else -> (op + 0.04f).coerceAtMost(0.96f)
        }

        return base
            .then(curveMod)
            .padding(start = startGap, end = endGap, top = 1.dp, bottom = 1.dp)
            .background(lipCol.copy(alpha = if (style == "quad_glass_bridge") op * 0.45f else op), outerShape)
            .padding(bottom = lipH)
            .background(Brush.verticalGradient(listOf(bezelTop.copy(alpha = if (style == "quad_glass_bridge") op * 0.55f else op), bezelBot.copy(alpha = if (style == "quad_glass_bridge") op * 0.65f else op))), outerShape)
            .border(if (isCleanQuad) 1.0.dp else 1.1.dp, bezelRim, outerShape)
            .padding(start = innerPadH, end = innerPadH, top = innerPadV, bottom = innerPadV)
            .clip(screenShape)
            .background(Brush.verticalGradient(listOf(lighten(litScr, 0.14f).copy(alpha = scrAlpha), litScr.copy(alpha = (scrAlpha + 0.04f).coerceAtMost(0.98f)))))
            .then(if (scrBorder != Color.Transparent) Modifier.border(0.8.dp, scrBorder, screenShape) else Modifier)
            .drawWithContent {
                drawContent()
                // Crisp bottom accent rail for active autocorrect word (never covers text!)
                if (isAutocorrect && cfg.suggestionBarHighlightPrimary) {
                    val railH = 2.0.dp.toPx()
                    drawLine(
                        phosphor.copy(alpha = 0.95f),
                        Offset(size.width * 0.18f, size.height - railH * 0.6f),
                        Offset(size.width * 0.82f, size.height - railH * 0.6f),
                        strokeWidth = railH,
                        cap = StrokeCap.Round
                    )
                }
                // Subtle glass highlight line at top bezel (zero obstruction!)
                if (style == "quad_glass_bridge" || style == "quad_slim_oled") {
                    drawLine(
                        Color.White.copy(alpha = 0.22f),
                        Offset(4.dp.toPx(), 1.dp.toPx()),
                        Offset(size.width - 4.dp.toPx(), 1.dp.toPx()),
                        strokeWidth = 0.8.dp.toPx()
                    )
                }
                // Corner micro-bolts strictly on non-minimal rigs, pushed cleanly to outer rim corners
                if (cfg.suggestionBarBoltsEnabled && (style == "quad_monitors" || style == "wood_dual_deck" || style == "quad_mech_pod")) {
                    val br = 1.05.dp.toPx()
                    val isBrass = (style == "wood_dual_deck")
                    drawBolt(Offset(2.5.dp.toPx(), 2.5.dp.toPx()), br, brass = isBrass)
                    drawBolt(Offset(size.width - 2.5.dp.toPx(), 2.5.dp.toPx()), br, brass = isBrass)
                }
                if (cfg.suggestionBarBoltsEnabled && style != "quad_slim_oled" && style != "quad_glass_bridge") {
                    drawCircle(
                        if (isAutocorrect) Color(0xFF22C55E) else phosphor,
                        radius = 1.1.dp.toPx(),
                        center = Offset(size.width - 3.dp.toPx(), size.height - 2.5.dp.toPx())
                    )
                }
            }
    }

    /** Live interactive preview bar rendered inside Studio Designer (with unclipped headroom!) */
    @Composable
    fun PreviewBar(cfg: StudioDesignConfig, modifier: Modifier = Modifier) {
        val sampleWords = listOf("AND", "ALSO", "OR", "ETC")
        val headroom = if (resolveStyle(cfg.suggestionBarStyle) == "classic") 0.dp else cfg.suggestionBarHeadroomDp.coerceIn(6f, 18f).dp
        Box(
            modifier = modifier
                .padding(top = headroom, bottom = 6.dp, start = 10.dp, end = 10.dp)
                .graphicsLayer { clip = false }
        ) {
            BarContainer(
                cfg = cfg,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(cfg.suggestionBarHeightDp.coerceIn(38f, 68f).dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    sampleWords.forEachIndexed { idx, word ->
                        val isMain = (idx == 1)
                        Box(
                            modifier = wordSlotModifier(
                                Modifier.weight(1f).fillMaxHeight(),
                                cfg,
                                isMain,
                                idx,
                                sampleWords.size
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = word,
                                color = if (isMain) Color.White else Color(0xFFE2E8F0),
                                fontSize = if (isMain) 12.sp else 11.sp,
                                fontWeight = if (isMain) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
