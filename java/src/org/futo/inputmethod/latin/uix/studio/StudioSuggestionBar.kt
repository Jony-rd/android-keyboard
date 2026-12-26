package org.futo.inputmethod.latin.uix.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 17 genuinely distinct cyberdeck hardware monitor displays & attachable cable engine.
 * Cables between multi-pod screens draw BEHIND the word pods so text never gets covered!
 */
object StudioSuggestionBar {
    val styles: List<Pair<String, String>> = listOf(
        "quad_monitors" to "Quad Monitor Rig",
        "crt_amber" to "Retro CRT + Knobs",
        "ultrawide_visor" to "Slanted Ultrawide",
        "dual_deck" to "Wood Briefcase Dual",
        "open_frame" to "Open-Frame Pi + Ports",
        "lattice_deck" to "Hex-Lattice Dual",
        "sticker_cream" to "Cream Retro Deck",
        "steam_bar" to "Handheld + Velcro",
        "split_visor" to "Split Twin-Wing HUD",
        "oscilloscope" to "Lab Oscilloscope",
        "synth_tape" to "VU Meter Synth",
        "industrial_rack" to "19\" Studio Rack",
        "angled_tablet" to "Chrome Desk Tablet",
        "word_pods" to "3D Word Pods",
        "led_ticker" to "LED Matrix Sign",
        "floating_glass" to "Floating Clear Lip",
        "classic" to "Classic Flat"
    )

    val cableStyles: List<Pair<String, String>> = listOf(
        "coiled" to "Coiled",
        "thick_usb" to "Thick USB",
        "braided" to "Braided",
        "dual_parallel" to "Dual Wire",
        "ribbon" to "Flat Ribbon",
        "off" to "Off"
    )

    val plugStyles: List<Pair<String, String>> = listOf(
        "hdmi_chunky" to "Chunky HDMI",
        "usb_c" to "USB-C Boot",
        "aviator" to "Aviator",
        "bare" to "Bare"
    )

    fun accentColor(cfg: StudioDesignConfig): Color =
        Color(if (cfg.suggestionBarMatchAccent) cfg.splitShellLeftColor else cfg.suggestionBarAccentColor)

    private fun chassisColor(cfg: StudioDesignConfig): Color = Color(cfg.suggestionBarChassisColor)

    private fun cableColor(cfg: StudioDesignConfig): Color = Color(cfg.suggestionBarCableColor)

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

    private fun tintedSurface(accent: Color, darkness: Float): Color {
        val r = (0.06f + accent.red * 0.12f) * darkness
        val g = (0.07f + accent.green * 0.11f) * darkness
        val b = (0.08f + accent.blue * 0.12f) * darkness
        return Color(r.coerceIn(0f, 1f), g.coerceIn(0f, 1f), b.coerceIn(0f, 1f), 1f)
    }

    /** True if this style uses individual monitor pods instead of a single wide chassis */
    fun isMultiPod(style: String): Boolean =
        style in setOf("quad_monitors", "dual_deck", "word_pods", "lattice_deck", "split_visor")

    private fun DrawScope.drawBolt(center: Offset, radius: Float, metal: Color = Color(0xFFCBD5E1)) {
        drawCircle(Color.Black.copy(alpha = 0.65f), radius = radius + 0.6f, center = Offset(center.x, center.y + 0.7f))
        drawCircle(darken(metal, 0.52f), radius = radius, center = center)
        drawCircle(metal.copy(alpha = 0.92f), radius = radius * 0.74f, center = Offset(center.x - radius * 0.14f, center.y - radius * 0.14f))
        val slot = radius * 0.50f
        drawLine(Color(0xFF1E293B), Offset(center.x - slot, center.y), Offset(center.x + slot, center.y), strokeWidth = 0.8f)
        drawLine(Color(0xFF1E293B), Offset(center.x, center.y - slot), Offset(center.x, center.y + slot), strokeWidth = 0.8f)
    }

    private fun DrawScope.drawScreenSheen(width: Float, height: Float, accent: Color, scanlines: Boolean) {
        val p = Path().apply {
            moveTo(0f, 0f)
            lineTo(width * 0.36f, 0f)
            lineTo(width * 0.14f, height)
            lineTo(0f, height)
            close()
        }
        drawPath(
            p,
            brush = Brush.linearGradient(
                listOf(Color.White.copy(alpha = 0.13f), Color.White.copy(alpha = 0.02f), Color.Transparent),
                start = Offset(0f, 0f),
                end = Offset(width * 0.32f, height)
            )
        )
        if (scanlines) {
            var y = 2.dp.toPx()
            val step = 2.8.dp.toPx()
            while (y < height - 1f) {
                drawLine(accent.copy(alpha = 0.075f), Offset(0f, y), Offset(width, y), strokeWidth = 0.7.dp.toPx())
                y += step
            }
        }
    }

    private fun DrawScope.drawPlugBoot(
        pos: Offset,
        angleRad: Float,
        plugStyle: String,
        accent: Color,
        scale: Float = 1f
    ) {
        if (plugStyle == "bare") return
        val cosA = cos(angleRad)
        val sinA = sin(angleRad)
        val px = -sinA
        val py = cosA
        val (len, halfW, bodyCol) = when (plugStyle) {
            "hdmi_chunky" -> Triple(7.5.dp.toPx() * scale, 4.0.dp.toPx() * scale, Color(0xFF1E293B))
            "aviator" -> Triple(8.0.dp.toPx() * scale, 4.4.dp.toPx() * scale, Color(0xFF64748B))
            else -> Triple(6.0.dp.toPx() * scale, 3.0.dp.toPx() * scale, Color(0xFF334155))
        }
        val tip = Offset(pos.x - cosA * len * 0.35f, pos.y - sinA * len * 0.35f)
        val tail = Offset(pos.x + cosA * len * 0.65f, pos.y + sinA * len * 0.65f)
        val poly = Path().apply {
            moveTo(tip.x + px * halfW, tip.y + py * halfW)
            lineTo(tail.x + px * halfW, tail.y + py * halfW)
            lineTo(tail.x - px * halfW, tail.y - py * halfW)
            lineTo(tip.x - px * halfW, tip.y - py * halfW)
            close()
        }
        drawPath(poly, Color.Black.copy(alpha = 0.65f), style = Stroke(width = 1.4.dp.toPx(), join = StrokeJoin.Round))
        drawPath(poly, bodyCol)
        drawLine(
            Color.White.copy(alpha = 0.38f),
            Offset(tip.x + px * halfW * 0.55f, tip.y + py * halfW * 0.55f),
            Offset(tail.x + px * halfW * 0.55f, tail.y + py * halfW * 0.55f),
            strokeWidth = 0.9.dp.toPx()
        )
        val mid = Offset((tip.x + tail.x) * 0.5f, (tip.y + tail.y) * 0.5f)
        drawLine(
            if (plugStyle == "aviator") Color(0xFFE2E8F0) else accent.copy(alpha = 0.92f),
            Offset(mid.x + px * halfW * 0.85f, mid.y + py * halfW * 0.85f),
            Offset(mid.x - px * halfW * 0.85f, mid.y - py * halfW * 0.85f),
            strokeWidth = if (plugStyle == "aviator") 1.6.dp.toPx() else 1.2.dp.toPx()
        )
    }

    private fun DrawScope.drawStyledCable(
        start: Offset,
        end: Offset,
        ctrl: Offset,
        cfg: StudioDesignConfig,
        accent: Color
    ) {
        val style = cfg.suggestionBarCableStyle
        if (!cfg.suggestionBarMonitorCables || style == "off") return
        val baseCol = cableColor(cfg)
        val thick = cfg.suggestionBarCableThicknessDp.coerceIn(1.5f, 6.5f).dp.toPx()
        val glow = cfg.suggestionBarCableGlow.coerceIn(0f, 1f)
        val coils = cfg.suggestionBarCableCoilCount.coerceIn(4, 18)

        fun evalQuad(t: Float): Offset {
            val u = 1f - t
            return Offset(
                u * u * start.x + 2f * u * t * ctrl.x + t * t * end.x,
                u * u * start.y + 2f * u * t * ctrl.y + t * t * end.y
            )
        }

        val cablePath = Path()
        when (style) {
            "coiled" -> {
                val steps = coils * 10
                val amp = thick * 1.45f
                var first = true
                for (i in 0..steps) {
                    val t = i.toFloat() / steps.toFloat()
                    val p = evalQuad(t)
                    val p2 = evalQuad((t + 0.01f).coerceAtMost(1f))
                    val dx = p2.x - p.x
                    val dy = p2.y - p.y
                    val len = hypot(dx, dy).coerceAtLeast(0.001f)
                    val nx = -dy / len
                    val ny = dx / len
                    val env = sin(t * PI).toFloat().coerceIn(0f, 1f)
                    val wave = sin(t * coils * 2.0 * PI).toFloat() * amp * (0.25f + 0.75f * env)
                    val pt = Offset(p.x + nx * wave, p.y + ny * wave)
                    if (first) { cablePath.moveTo(pt.x, pt.y); first = false } else cablePath.lineTo(pt.x, pt.y)
                }
            }
            else -> {
                cablePath.moveTo(start.x, start.y)
                cablePath.quadraticBezierTo(ctrl.x, ctrl.y, end.x, end.y)
            }
        }

        val strokeW = when (style) {
            "coiled" -> (thick * 0.56f).coerceAtLeast(1.2.dp.toPx())
            "ribbon" -> thick * 1.65f
            "thick_usb" -> thick * 1.18f
            "dual_parallel" -> thick * 0.52f
            else -> thick
        }

        if (glow > 0.04f) {
            drawPath(
                cablePath,
                accent.copy(alpha = glow * 0.44f),
                style = Stroke(width = strokeW + 5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        drawPath(
            cablePath,
            Color.Black.copy(alpha = 0.62f),
            style = Stroke(width = strokeW + 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        if (style == "dual_parallel") {
            val offsetAmt = strokeW * 1.25f
            val p1 = Path().apply {
                moveTo(start.x, start.y - offsetAmt)
                quadraticBezierTo(ctrl.x, ctrl.y - offsetAmt, end.x, end.y - offsetAmt)
            }
            val p2 = Path().apply {
                moveTo(start.x, start.y + offsetAmt)
                quadraticBezierTo(ctrl.x, ctrl.y + offsetAmt, end.x, end.y + offsetAmt)
            }
            drawPath(p1, baseCol, style = Stroke(width = strokeW, cap = StrokeCap.Round))
            drawPath(p2, lighten(accent, 0.08f).copy(alpha = 0.92f), style = Stroke(width = strokeW, cap = StrokeCap.Round))
        } else {
            drawPath(cablePath, baseCol, style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (style == "braided") {
                val segs = 12
                for (i in 1 until segs) {
                    val t = i.toFloat() / segs.toFloat()
                    val p = evalQuad(t)
                    drawCircle(lighten(baseCol, 0.34f).copy(alpha = 0.72f), radius = strokeW * 0.24f, center = p)
                }
            } else if (style == "ribbon") {
                val mid = Path().apply {
                    moveTo(start.x, start.y)
                    quadraticBezierTo(ctrl.x, ctrl.y, end.x, end.y)
                }
                drawPath(mid, Color.Black.copy(alpha = 0.45f), style = Stroke(width = 0.9.dp.toPx()))
                drawPath(mid, accent.copy(alpha = 0.65f), style = Stroke(width = 0.8.dp.toPx()))
            } else {
                drawPath(
                    cablePath,
                    lighten(baseCol, 0.36f).copy(alpha = 0.48f),
                    style = Stroke(width = (strokeW * 0.32f).coerceAtLeast(0.8.dp.toPx()), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }

        val startAngle = atan2(ctrl.y - start.y, ctrl.x - start.x)
        val endAngle = atan2(ctrl.y - end.y, ctrl.x - end.x)
        drawPlugBoot(start, startAngle, cfg.suggestionBarCablePlugStyle, accent, scale = 0.84f)
        drawPlugBoot(end, endAngle, cfg.suggestionBarCablePlugStyle, accent, scale = 0.84f)
    }

    private fun DrawScope.drawExposedSidePorts(isLeft: Boolean, midY: Float, accent: Color) {
        val pw = 6.dp.toPx()
        val ph = 6.5.dp.toPx()
        val x = if (isLeft) 0f else size.width - pw
        drawRoundRect(Color(0xFF334155), Offset(x, midY - ph - 1.5.dp.toPx()), Size(pw, ph), CornerRadius(1.5.dp.toPx()))
        drawRect(Color(0xFF0EA5E9), Offset(x + 1.dp.toPx(), midY - ph + 0.8.dp.toPx()), Size(pw - 2.dp.toPx(), 2.dp.toPx()))
        drawRoundRect(Color(0xFF1E293B), Offset(x, midY + 1.5.dp.toPx()), Size(pw, ph), CornerRadius(1.5.dp.toPx()))
        drawRect(accent.copy(alpha = 0.88f), Offset(x + 1.dp.toPx(), midY + 3.2.dp.toPx()), Size(pw - 2.dp.toPx(), 1.8.dp.toPx()))
    }

    @Composable
    fun BarContainer(
        cfg: StudioDesignConfig,
        modifier: Modifier = Modifier,
        content: @Composable () -> Unit
    ) {
        val style = cfg.suggestionBarStyle
        if (style == "classic") {
            Box(modifier = modifier) { content() }
            return
        }
        val accent = accentColor(cfg)
        val chassis = chassisColor(cfg)
        val op = cfg.suggestionBarOpacity.coerceIn(0.20f, 1.0f)
        val topTint = tintedSurface(accent, 1.24f)
        val offX = cfg.suggestionBarCableOffsetXDp.coerceIn(-28f, 28f)
        val sag = cfg.suggestionBarCableSagDp.coerceIn(-8f, 24f)

        // Cables drawn BEHIND the monitor pods/words so text is ALWAYS crystal clear & never covered!
        val cablesBehind: Modifier = Modifier.drawBehind {
            if (cfg.suggestionBarMonitorCables && cfg.suggestionBarCableStyle != "off" && style != "floating_glass" && style != "word_pods") {
                val offPx = offX.dp.toPx()
                val sagPx = sag.dp.toPx()
                val cy = size.height * 0.56f
                when (style) {
                    "quad_monitors" -> {
                        // Continuous chunky jumper bus connecting all 4 monitor pods behind their bezels
                        drawStyledCable(
                            Offset(size.width * 0.08f + offPx * 0.3f, cy),
                            Offset(size.width * 0.92f + offPx * 0.3f, cy),
                            Offset(size.width * 0.50f + offPx * 0.3f, cy + sagPx * 0.72f),
                            cfg,
                            accent
                        )
                        if (cfg.suggestionBarCableDropToKeys) {
                            drawStyledCable(
                                Offset(size.width * 0.16f + offPx * 0.4f, size.height - 3.dp.toPx()),
                                Offset(size.width * 0.10f + offPx * 0.4f, size.height + 2.dp.toPx()),
                                Offset(size.width * 0.07f + offPx * 0.4f, size.height - 1.dp.toPx() + sagPx * 0.25f),
                                cfg,
                                accent
                            )
                            drawStyledCable(
                                Offset(size.width * 0.84f + offPx * 0.4f, size.height - 3.dp.toPx()),
                                Offset(size.width * 0.90f + offPx * 0.4f, size.height + 2.dp.toPx()),
                                Offset(size.width * 0.93f + offPx * 0.4f, size.height - 1.dp.toPx() + sagPx * 0.25f),
                                cfg,
                                accent
                            )
                        }
                    }
                    "dual_deck", "lattice_deck", "split_visor" -> {
                        val x1 = size.width * 0.38f + offPx * 0.4f
                        val x2 = size.width * 0.62f + offPx * 0.4f
                        drawStyledCable(Offset(x1, cy), Offset(x2, cy), Offset((x1 + x2) * 0.5f, cy + sagPx * 0.75f), cfg, accent)
                    }
                    "open_frame", "crt_amber", "steam_bar" -> {
                        drawStyledCable(
                            Offset(3.dp.toPx(), size.height * 0.36f),
                            Offset(11.dp.toPx() + offPx * 0.35f, size.height - 1.dp.toPx()),
                            Offset(-4.dp.toPx(), size.height * 0.68f + sagPx * 0.32f),
                            cfg,
                            accent
                        )
                        if (cfg.suggestionBarCableDropToKeys) {
                            drawStyledCable(
                                Offset(size.width - 3.dp.toPx(), size.height * 0.36f),
                                Offset(size.width - 11.dp.toPx() + offPx * 0.35f, size.height - 1.dp.toPx()),
                                Offset(size.width + 4.dp.toPx(), size.height * 0.68f + sagPx * 0.32f),
                                cfg,
                                accent
                            )
                        }
                    }
                    else -> {
                        if (cfg.suggestionBarCableDropToKeys) {
                            drawStyledCable(
                                Offset(size.width * 0.14f + offPx * 0.5f, size.height - 3.dp.toPx()),
                                Offset(size.width * 0.08f + offPx * 0.5f, size.height + 2.dp.toPx()),
                                Offset(size.width * 0.06f + offPx * 0.5f, size.height - 1.dp.toPx() + sagPx * 0.25f),
                                cfg,
                                accent
                            )
                            drawStyledCable(
                                Offset(size.width * 0.86f + offPx * 0.5f, size.height - 3.dp.toPx()),
                                Offset(size.width * 0.92f + offPx * 0.5f, size.height + 2.dp.toPx()),
                                Offset(size.width * 0.94f + offPx * 0.5f, size.height - 1.dp.toPx() + sagPx * 0.25f),
                                cfg,
                                accent
                            )
                        }
                    }
                }
            }
        }

        when (style) {
            "quad_monitors", "word_pods", "split_visor" -> {
                Box(
                    modifier = modifier
                        .then(cablesBehind)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }
            "dual_deck" -> {
                // Warm walnut/brass dual hinged briefcase deck (Collage #3 middle!)
                val outerShape = RoundedCornerShape(6.dp)
                val woodTop = Color(0xFF8B5E34)
                val woodBot = Color(0xFF533418)
                Box(
                    modifier = modifier
                        .then(cablesBehind)
                        .padding(horizontal = 4.dp, vertical = 1.5.dp)
                        .clip(outerShape)
                        .background(Brush.verticalGradient(listOf(woodTop.copy(alpha = op), woodBot.copy(alpha = op))))
                        .border(1.4.dp, Color(0xFFD4A373).copy(alpha = 0.82f), outerShape)
                        .drawBehind {
                            if (cfg.suggestionBarBoltsEnabled) {
                                // Brass hinge latches in center & corner rivets
                                val brass = Color(0xFFEAB308)
                                drawBolt(Offset(4.dp.toPx(), 4.dp.toPx()), 1.8.dp.toPx(), brass)
                                drawBolt(Offset(size.width - 4.dp.toPx(), 4.dp.toPx()), 1.8.dp.toPx(), brass)
                                drawBolt(Offset(4.dp.toPx(), size.height - 4.dp.toPx()), 1.8.dp.toPx(), brass)
                                drawBolt(Offset(size.width - 4.dp.toPx(), size.height - 4.dp.toPx()), 1.8.dp.toPx(), brass)
                                // Center brass hinge
                                drawRoundRect(brass.copy(alpha = 0.85f), Offset(size.width * 0.5f - 2.dp.toPx(), 0f), Size(4.dp.toPx(), 4.dp.toPx()), CornerRadius(1.dp.toPx()))
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }
            "lattice_deck" -> {
                // Open coral/custom hex-lattice cyberdeck truss frame (Collage #3 top!)
                val frameShape = RoundedCornerShape(6.dp)
                Box(
                    modifier = modifier
                        .then(cablesBehind)
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .clip(frameShape)
                        .background(Color(0xFF120B1F).copy(alpha = (op * 0.80f).coerceIn(0f, 1f)))
                        .border(1.6.dp, chassis.copy(alpha = 0.92f), frameShape)
                        .drawBehind {
                            val strokeW = 1.4.dp.toPx()
                            val trussCol = chassis.copy(alpha = 0.44f)
                            var x = 0f
                            val step = 12.dp.toPx()
                            while (x < size.width + step) {
                                drawLine(trussCol, Offset(x, 0f), Offset(x + step * 0.6f, size.height), strokeWidth = strokeW)
                                drawLine(trussCol, Offset(x + step * 0.6f, 0f), Offset(x, size.height), strokeWidth = strokeW)
                                x += step
                            }
                            // Faint purple synth horizon glow inside lattice frame
                            drawLine(Color(0xFFA855F7).copy(alpha = 0.45f), Offset(0f, size.height * 0.66f), Offset(size.width, size.height * 0.66f), strokeWidth = 1.2.dp.toPx())
                        }
                        .padding(horizontal = 4.dp, vertical = 2.5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }
            "ultrawide_visor" -> {
                val outerShape = RoundedCornerShape(topStart = 9.dp, topEnd = 9.dp, bottomStart = 5.dp, bottomEnd = 5.dp)
                val screenShape = RoundedCornerShape(4.dp)
                Box(
                    modifier = modifier
                        .then(cablesBehind)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                        .clip(outerShape)
                        .background(Brush.verticalGradient(listOf(Color(0xFF6B7280).copy(alpha = op), Color(0xFF374151).copy(alpha = op))))
                        .border(1.2.dp, Color.White.copy(alpha = 0.28f), outerShape)
                        .padding(start = 12.dp, end = 12.dp, top = 3.5.dp, bottom = 4.5.dp)
                        .drawBehind {
                            if (cfg.suggestionBarBoltsEnabled) {
                                val vx = -9.dp.toPx()
                                for (i in 0..3) {
                                    val vy = size.height * (0.20f + i * 0.19f)
                                    drawLine(Color.Black.copy(alpha = 0.72f), Offset(vx, vy), Offset(vx + 5.dp.toPx(), vy), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
                                }
                                // Teal battery/voltage mini readout strip
                                drawRoundRect(Color(0xFF0F172A), Offset(size.width + 2.5.dp.toPx(), size.height * 0.22f), Size(6.dp.toPx(), size.height * 0.56f), CornerRadius(1.5.dp.toPx()))
                                drawRoundRect(Color(0xFF22D3EE).copy(alpha = 0.90f), Offset(size.width + 3.7.dp.toPx(), size.height * 0.34f), Size(3.6.dp.toPx(), size.height * 0.32f), CornerRadius(1.dp.toPx()))
                            }
                        }
                        .clip(screenShape)
                        .background(Brush.verticalGradient(listOf(topTint.copy(alpha = (op + 0.08f).coerceAtMost(0.98f)), Color(0xFF05080D).copy(alpha = (op + 0.1f).coerceAtMost(0.98f)))))
                        .border(1.dp, accent.copy(alpha = 0.65f), screenShape)
                        .drawWithContent {
                            drawContent()
                            if (cfg.suggestionBarSheenEnabled) drawScreenSheen(size.width, size.height, accent, scanlines = true)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }
            "angled_tablet" -> {
                // Sleek brushed dark aluminum desk tablet with bright chrome chin bar
                val outerShape = RoundedCornerShape(10.dp)
                Box(
                    modifier = modifier
                        .then(cablesBehind)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .clip(outerShape)
                        .background(Brush.verticalGradient(listOf(Color(0xFF1E293B).copy(alpha = op), Color(0xFF090D16).copy(alpha = op))))
                        .border(1.5.dp, Color(0xFF94A3B8).copy(alpha = 0.72f), outerShape)
                        .drawBehind {
                            // Chrome angled stand lip at bottom edge
                            drawLine(Color(0xFFE2E8F0).copy(alpha = 0.75f), Offset(size.width * 0.22f, size.height - 1.4.dp.toPx()), Offset(size.width * 0.78f, size.height - 1.4.dp.toPx()), strokeWidth = 2.2.dp.toPx(), cap = StrokeCap.Round)
                        }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .drawWithContent {
                            drawContent()
                            if (cfg.suggestionBarSheenEnabled) drawScreenSheen(size.width, size.height, accent, scanlines = false)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }
            "crt_amber" -> {
                // Chunky gunmetal CRT terminal hood + 3 rotary knobs + mini circular touchpad radar (Collage #1 middle!)
                val outerShape = RoundedCornerShape(10.dp)
                val innerShape = RoundedCornerShape(8.dp)
                Box(
                    modifier = modifier
                        .then(cablesBehind)
                        .padding(horizontal = 4.dp, vertical = 1.5.dp)
                        .clip(outerShape)
                        .background(Brush.verticalGradient(listOf(Color(0xFF52525B).copy(alpha = op), Color(0xFF27272A).copy(alpha = op))))
                        .border(1.4.dp, Color(0xFF71717A).copy(alpha = 0.85f), outerShape)
                        .padding(start = 6.dp, end = 34.dp, top = 3.5.dp, bottom = 4.dp)
                        .drawBehind {
                            if (cfg.suggestionBarBoltsEnabled) {
                                // Mini circular radar/touchpad bay
                                val rx = size.width + 20.dp.toPx()
                                val ry = size.height * 0.50f
                                drawCircle(Color(0xFF18181B), 9.dp.toPx(), Offset(rx, ry))
                                drawCircle(Color(0xFF52525B), 9.dp.toPx(), Offset(rx, ry), style = Stroke(1.dp.toPx()))
                                drawCircle(accent.copy(alpha = 0.45f), 4.5.dp.toPx(), Offset(rx, ry), style = Stroke(0.8.dp.toPx()))
                                // 3 vertical micro rotary knobs between CRT & radar
                                val kx = size.width + 7.5.dp.toPx()
                                listOf(0.22f, 0.50f, 0.78f).forEach { frac ->
                                    val ky = size.height * frac
                                    drawCircle(Color(0xFF18181B), 3.1.dp.toPx(), Offset(kx, ky))
                                    drawCircle(Color(0xFF94A3B8), 2.1.dp.toPx(), Offset(kx, ky), style = Stroke(0.8.dp.toPx()))
                                    drawLine(accent, Offset(kx, ky), Offset(kx + 1.6.dp.toPx(), ky - 1.4.dp.toPx()), strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round)
                                }
                            }
                        }
                        .clip(innerShape)
                        .background(Color(0xFF100D08).copy(alpha = (op + 0.1f).coerceAtMost(0.98f)))
                        .border(1.8.dp, Color(0xFF18181B), innerShape)
                        .drawWithContent {
                            drawContent()
                            if (cfg.suggestionBarSheenEnabled) drawScreenSheen(size.width, size.height, accent, scanlines = true)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }
            "steam_bar" -> {
                // Sleek handheld bar deck with left/right thumb grip cheeks + D-pad/button dots + Velcro side strap (Collage #3 bottom!)
                val outerShape = RoundedCornerShape(14.dp)
                val innerShape = RoundedCornerShape(5.dp)
                Box(
                    modifier = modifier
                        .then(cablesBehind)
                        .padding(horizontal = 4.dp, vertical = 1.5.dp)
                        .clip(outerShape)
                        .background(Brush.horizontalGradient(listOf(darken(chassis, 0.78f).copy(alpha = op), Color(0xFF181C24).copy(alpha = op), darken(chassis, 0.78f).copy(alpha = op))))
                        .border(1.4.dp, chassis.copy(alpha = 0.85f), outerShape)
                        .padding(start = 20.dp, end = 20.dp, top = 3.dp, bottom = 3.5.dp)
                        .drawBehind {
                            if (cfg.suggestionBarBoltsEnabled) {
                                // Left mini D-pad cross + velcro cable band
                                val lx = -10.dp.toPx()
                                val ly = size.height * 0.50f
                                drawLine(Color(0xFFCBD5E1), Offset(lx - 4.dp.toPx(), ly), Offset(lx + 4.dp.toPx(), ly), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                                drawLine(Color(0xFFCBD5E1), Offset(lx, ly - 4.dp.toPx()), Offset(lx, ly + 4.dp.toPx()), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                                // Velcro purple strap accent
                                drawRoundRect(Color(0xFF7C3AED), Offset(-18.dp.toPx(), ly - 5.dp.toPx()), Size(3.dp.toPx(), 10.dp.toPx()), CornerRadius(1.dp.toPx()))
                                // Right 4 micro ABXY dots
                                val rx = size.width + 10.dp.toPx()
                                listOf(
                                    Offset(rx, ly - 3.6.dp.toPx()) to Color(0xFF22C55E),
                                    Offset(rx, ly + 3.6.dp.toPx()) to Color(0xFFEF4444),
                                    Offset(rx - 3.6.dp.toPx(), ly) to Color(0xFF3B82F6),
                                    Offset(rx + 3.6.dp.toPx(), ly) to Color(0xFFF59E0B)
                                ).forEach { (pt, col) -> drawCircle(col, 1.5.dp.toPx(), pt) }
                            }
                        }
                        .clip(innerShape)
                        .background(Color(0xFF06090F).copy(alpha = (op + 0.08f).coerceAtMost(0.98f)))
                        .border(1.dp, accent.copy(alpha = 0.65f), innerShape)
                        .drawWithContent {
                            drawContent()
                            if (cfg.suggestionBarSheenEnabled) drawScreenSheen(size.width, size.height, accent, scanlines = false)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }
            "oscilloscope" -> {
                // Retro laboratory oscilloscope monitor with calibration grid + glowing sine baseline
                val outerShape = RoundedCornerShape(6.dp)
                val innerShape = RoundedCornerShape(5.dp)
                Box(
                    modifier = modifier
                        .then(cablesBehind)
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .clip(outerShape)
                        .background(Color(0xFF1F2937).copy(alpha = op))
                        .border(1.4.dp, Color(0xFF475569), outerShape)
                        .padding(3.5.dp)
                        .clip(innerShape)
                        .background(Color(0xFF041410).copy(alpha = (op + 0.1f).coerceAtMost(0.98f)))
                        .border(1.1.dp, Color(0xFF10B981).copy(alpha = 0.78f), innerShape)
                        .drawBehind {
                            val gridCol = Color(0xFF10B981).copy(alpha = 0.16f)
                            var x = 14.dp.toPx()
                            while (x < size.width) {
                                drawLine(gridCol, Offset(x, 0f), Offset(x, size.height), strokeWidth = 0.7.dp.toPx())
                                x += 14.dp.toPx()
                            }
                            drawLine(gridCol, Offset(0f, size.height * 0.5f), Offset(size.width, size.height * 0.5f), strokeWidth = 0.8.dp.toPx())
                            // Subtle glowing phosphor sine trace along bottom half
                            val wave = Path()
                            val steps = 42
                            for (i in 0..steps) {
                                val t = i / steps.toFloat()
                                val wx = t * size.width
                                val wy = size.height * 0.5f + sin(t * 4.0 * PI).toFloat() * size.height * 0.20f
                                if (i == 0) wave.moveTo(wx, wy) else wave.lineTo(wx, wy)
                            }
                            drawPath(wave, Color(0xFF34D399).copy(alpha = 0.28f), style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round))
                        },
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }
            "synth_tape" -> {
                // Brushed gunmetal analog synth deck with twin glowing VU meter bars flanking words
                val outerShape = RoundedCornerShape(5.dp)
                Box(
                    modifier = modifier
                        .then(cablesBehind)
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .clip(outerShape)
                        .background(Brush.verticalGradient(listOf(Color(0xFF2E3440).copy(alpha = op), Color(0xFF14181F).copy(alpha = op))))
                        .border(1.3.dp, Color(0xFF64748B).copy(alpha = 0.85f), outerShape)
                        .drawBehind {
                            if (cfg.suggestionBarBoltsEnabled) {
                                val barColors = listOf(Color(0xFF22C55E), Color(0xFF22C55E), Color(0xFFEAB308), Color(0xFFEF4444))
                                listOf(6.dp.toPx(), size.width - 14.dp.toPx()).forEach { bx ->
                                    barColors.forEachIndexed { idx, col ->
                                        val by = size.height * (0.72f - idx * 0.16f)
                                        drawRoundRect(col.copy(alpha = 0.88f), Offset(bx, by), Size(8.dp.toPx(), 2.8.dp.toPx()), CornerRadius(1.dp.toPx()))
                                    }
                                }
                            }
                        }
                        .padding(horizontal = 18.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }
            "open_frame" -> {
                val screenShape = RoundedCornerShape(4.dp)
                Box(
                    modifier = modifier
                        .then(cablesBehind)
                        .drawBehind {
                            drawExposedSidePorts(isLeft = true, midY = size.height * 0.50f, accent = accent)
                            drawExposedSidePorts(isLeft = false, midY = size.height * 0.50f, accent = accent)
                        }
                        .padding(start = 7.dp, end = 7.dp, top = 2.dp, bottom = 2.5.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF1E293B).copy(alpha = (op * 0.90f).coerceIn(0f, 1f)))
                        .border(1.5.dp, Color(0xFF94A3B8).copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                        .padding(3.dp)
                        .drawBehind {
                            if (cfg.suggestionBarBoltsEnabled) {
                                val r = 2.1.dp.toPx()
                                listOf(
                                    Offset(0f, 0f), Offset(size.width, 0f),
                                    Offset(0f, size.height), Offset(size.width, size.height)
                                ).forEach { drawBolt(it, r) }
                            }
                        }
                        .clip(screenShape)
                        .background(Color(0xFF070C14).copy(alpha = (op + 0.08f).coerceAtMost(0.98f)))
                        .border(1.dp, accent.copy(alpha = 0.72f), screenShape)
                        .drawWithContent {
                            drawContent()
                            if (cfg.suggestionBarSheenEnabled) drawScreenSheen(size.width, size.height, accent, scanlines = true)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }
            "sticker_cream" -> {
                val outerShape = RoundedCornerShape(8.dp)
                val innerShape = RoundedCornerShape(5.dp)
                Box(
                    modifier = modifier
                        .then(cablesBehind)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                        .clip(outerShape)
                        .background(Brush.verticalGradient(listOf(Color(0xFFE7DEC8).copy(alpha = op), Color(0xFFCFC2A5).copy(alpha = op))))
                        .border(1.2.dp, Color(0xFF9E8F72).copy(alpha = 0.85f), outerShape)
                        .padding(start = 7.dp, end = 7.dp, top = 3.5.dp, bottom = 4.dp)
                        .drawBehind {
                            if (cfg.suggestionBarBoltsEnabled) {
                                drawCircle(Color(0xFFEF4444), 2.2.dp.toPx(), Offset(-3.5.dp.toPx(), size.height * 0.30f))
                                drawCircle(Color(0xFFF59E0B), 1.9.dp.toPx(), Offset(-3.5.dp.toPx(), size.height * 0.70f))
                                drawCircle(Color(0xFF10B981), 2.2.dp.toPx(), Offset(size.width + 3.5.dp.toPx(), size.height * 0.50f))
                            }
                        }
                        .clip(innerShape)
                        .background(Color(0xFF11181C).copy(alpha = (op + 0.08f).coerceAtMost(0.98f)))
                        .border(1.dp, Color(0xFF334155), innerShape)
                        .drawWithContent {
                            drawContent()
                            if (cfg.suggestionBarSheenEnabled) drawScreenSheen(size.width, size.height, Color(0xFF22D3EE), scanlines = true)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }
            "industrial_rack" -> {
                val shape = RoundedCornerShape(3.dp)
                Box(
                    modifier = modifier
                        .then(cablesBehind)
                        .padding(horizontal = 3.dp, vertical = 2.dp)
                        .clip(shape)
                        .background(Color(0xFF0A0D12).copy(alpha = op))
                        .border(1.3.dp, Color(0xFF64748B).copy(alpha = 0.92f), shape)
                        .drawBehind {
                            if (cfg.suggestionBarBoltsEnabled) {
                                val r = 2.2.dp.toPx()
                                val pad = 5.dp.toPx()
                                listOf(
                                    Offset(pad, pad), Offset(size.width - pad, pad),
                                    Offset(pad, size.height - pad), Offset(size.width - pad, size.height - pad)
                                ).forEach { drawBolt(it, r) }
                                drawCircle(Color(0xFF22C55E), radius = 2.1.dp.toPx(), center = Offset(size.width - 13.dp.toPx(), size.height * 0.5f))
                                drawCircle(Color(0xFFF59E0B), radius = 1.6.dp.toPx(), center = Offset(size.width - 18.dp.toPx(), size.height * 0.5f))
                            }
                        }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }
            "led_ticker" -> {
                val shape = RoundedCornerShape(4.dp)
                Box(
                    modifier = modifier
                        .then(cablesBehind)
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .clip(shape)
                        .background(Color(0xFF05070B).copy(alpha = op))
                        .border(1.1.dp, accent.copy(alpha = 0.65f), shape)
                        .drawBehind {
                            val step = 6.dp.toPx()
                            var x = step
                            while (x < size.width) {
                                drawCircle(accent.copy(alpha = 0.16f), radius = 1.dp.toPx(), center = Offset(x, 3.dp.toPx()))
                                drawCircle(accent.copy(alpha = 0.16f), radius = 1.dp.toPx(), center = Offset(x, size.height - 3.dp.toPx()))
                                x += step
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }
            else -> { // "floating_glass"
                Box(
                    modifier = modifier
                        .padding(horizontal = 6.dp)
                        .drawBehind {
                            val stroke = 1.6.dp.toPx()
                            drawLine(accent.copy(alpha = 0.85f), Offset(0f, size.height - stroke), Offset(size.width, size.height - stroke), strokeWidth = stroke)
                            drawLine(Color.White.copy(alpha = 0.22f), Offset(10.dp.toPx(), 1.dp.toPx()), Offset(size.width - 10.dp.toPx(), 1.dp.toPx()), strokeWidth = 0.9.dp.toPx())
                        },
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }
        }
    }

    fun wordSlotModifier(
        base: Modifier,
        cfg: StudioDesignConfig,
        isAutocorrect: Boolean
    ): Modifier {
        val accent = accentColor(cfg)
        val chassis = chassisColor(cfg)
        val op = cfg.suggestionBarOpacity.coerceIn(0.20f, 1.0f)
        val podTop = tintedSurface(accent, if (isAutocorrect) 1.50f else 1.02f)
        val podBot = tintedSurface(accent, if (isAutocorrect) 0.78f else 0.45f)
        val slotGap = (cfg.suggestionBarGapDp * 0.5f).coerceIn(0f, 5.0f).dp
        return when (cfg.suggestionBarStyle) {
            "quad_monitors" -> {
                val outerShape = RoundedCornerShape(6.dp)
                val screenShape = RoundedCornerShape(3.dp)
                val bezelBorder = if (isAutocorrect && cfg.suggestionBarHighlightPrimary) lighten(chassis, 0.26f) else darken(chassis, 0.76f)
                base
                    .padding(horizontal = slotGap.coerceAtLeast(2.2.dp), vertical = 1.5.dp)
                    .clip(outerShape)
                    .background(darken(chassis, 0.42f).copy(alpha = op))
                    .padding(bottom = 2.8.dp)
                    .clip(outerShape)
                    .background(Brush.verticalGradient(listOf(lighten(chassis, 0.16f).copy(alpha = op), chassis.copy(alpha = op))))
                    .border(1.1.dp, bezelBorder, outerShape)
                    .padding(3.2.dp)
                    .clip(screenShape)
                    .background(Brush.verticalGradient(listOf(Color(0xFF0A1420).copy(alpha = (op + 0.08f).coerceAtMost(0.98f)), Color(0xFF05080D).copy(alpha = (op + 0.1f).coerceAtMost(0.98f)))))
                    .border(0.9.dp, if (isAutocorrect && cfg.suggestionBarHighlightPrimary) accent.copy(alpha = 0.95f) else Color(0xFF38BDF8).copy(alpha = 0.35f), screenShape)
                    .drawWithContent {
                        drawContent()
                        if (cfg.suggestionBarSheenEnabled) drawScreenSheen(size.width, size.height, accent, scanlines = true)
                        if (cfg.suggestionBarBoltsEnabled) {
                            drawCircle(if (isAutocorrect) Color(0xFF22C55E) else accent, 1.5.dp.toPx(), Offset(size.width - 3.dp.toPx(), size.height - 3.dp.toPx()))
                        }
                    }
            }
            "split_visor" -> {
                val wingShape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
                val rim = if (isAutocorrect && cfg.suggestionBarHighlightPrimary) accent.copy(alpha = 0.96f) else Color(0xFF64748B).copy(alpha = 0.72f)
                base
                    .padding(horizontal = slotGap.coerceAtLeast(3.dp), vertical = 1.5.dp)
                    .clip(wingShape)
                    .background(Color(0xFF0A0F18).copy(alpha = op))
                    .border(1.2.dp, rim, wingShape)
                    .drawWithContent {
                        drawContent()
                        if (cfg.suggestionBarSheenEnabled) drawScreenSheen(size.width, size.height, accent, scanlines = true)
                    }
            }
            "dual_deck", "lattice_deck" -> {
                val outerShape = RoundedCornerShape(5.dp)
                val screenShape = RoundedCornerShape(3.dp)
                val rim = if (isAutocorrect && cfg.suggestionBarHighlightPrimary) accent.copy(alpha = 0.96f) else Color.White.copy(alpha = 0.25f)
                base
                    .padding(horizontal = slotGap.coerceAtLeast(1.8.dp), vertical = 1.5.dp)
                    .clip(outerShape)
                    .background(darken(chassis, 0.55f).copy(alpha = op))
                    .padding(2.2.dp)
                    .clip(screenShape)
                    .background(Brush.verticalGradient(listOf(podTop.copy(alpha = op), podBot.copy(alpha = op))))
                    .border(1.dp, rim, screenShape)
                    .drawWithContent {
                        drawContent()
                        if (cfg.suggestionBarSheenEnabled) drawScreenSheen(size.width, size.height, accent, scanlines = false)
                    }
            }
            "word_pods" -> {
                val shape = RoundedCornerShape(7.dp)
                val borderCol = if (isAutocorrect && cfg.suggestionBarHighlightPrimary) {
                    accent.copy(alpha = 0.95f)
                } else {
                    Color.White.copy(alpha = 0.22f)
                }
                base
                    .padding(horizontal = slotGap, vertical = 2.dp)
                    .clip(shape)
                    .background(Color(0xFF04060A).copy(alpha = 0.92f))
                    .padding(bottom = 2.8.dp)
                    .clip(shape)
                    .background(Brush.verticalGradient(listOf(podTop.copy(alpha = op), podBot.copy(alpha = (op + 0.08f).coerceAtMost(0.98f)))))
                    .border(width = if (isAutocorrect) 1.3.dp else 0.9.dp, color = borderCol, shape = shape)
            }
            else -> {
                if (isAutocorrect && cfg.suggestionBarHighlightPrimary) {
                    base.drawBehind {
                        val h = 2.4.dp.toPx()
                        val pad = size.width * 0.16f
                        drawLine(
                            accent.copy(alpha = 0.96f),
                            Offset(pad, size.height - h),
                            Offset(size.width - pad, size.height - h),
                            strokeWidth = h,
                            cap = StrokeCap.Round
                        )
                    }
                } else base
            }
        }
    }

    /** Live interactive preview bar rendered inside Studio Designer */
    @Composable
    fun PreviewBar(cfg: StudioDesignConfig, modifier: Modifier = Modifier) {
        val sampleWords = listOf("STUDIO", "CYBERDECK", "KEYS")
        BarContainer(
            cfg = cfg,
            modifier = modifier.height(cfg.suggestionBarHeightDp.coerceIn(34f, 66f).dp)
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
                            isMain
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = word,
                            color = if (isMain) Color.White else Color(0xFFCBD5E1),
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
