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
 * Solves three big problems at once:
 *  1) Custom braided-coil cables cross freely from the monitors down onto the keys (zero invisible seam!).
 *  2) Chunky cooling vents, heat-pipes, and spinning ARGB fans sit freely in the outer left/right margins!
 *  3) Fan animations run ONLY inside this tiny isolated Canvas (~30 fps cap), so they NEVER force
 *     KeyboardView or ActionBar suggestions to redraw -> zero typing/suggestion lag!
 */
object StudioDeckOverlay {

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

    private fun argbRingColor(phaseDeg: Float, offsetDeg: Float, alpha: Float): Color {
        val hue = ((phaseDeg + offsetDeg) % 360f + 360f) % 360f
        return Color.hsv(hue, 0.92f, 1.0f, alpha.coerceIn(0f, 1f))
    }

    /** Computes a straight, flush connector angle so bending/sagging the wire NEVER twists the plug! */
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
            // "auto": lock straight vertical on monitor/top/bottom sockets, horizontal on outer side edges!
            val distTop = y
            val distBot = fullH - y
            val nearMonitorBand = y in (fullH * 0.14f)..(fullH * 0.34f)
            val distLeft = x
            val distRight = fullW - x
            val minSide = minOf(distLeft, distRight)
            when {
                nearMonitorBand || distTop < fullH * 0.16f -> (PI / 2.0).toFloat() // straight down from monitor
                distBot < fullH * 0.10f -> (-PI / 2.0).toFloat() // straight up from bottom edge
                minSide < fullW * 0.12f -> if (distLeft <= distRight) 0f else PI.toFloat() // straight inward from side
                else -> (PI / 2.0).toFloat() // clean vertical socket on keycap area
            }
        }
    }

    private fun DrawScope.drawPlugBoot(
        x: Float,
        y: Float,
        angleRad: Float,
        plugStyle: String,
        accent: Color,
        d: Float
    ) {
        if (plugStyle == "bare") return
        val len = when (plugStyle) {
            "hdmi" -> 11.5f * d
            "aviator" -> 12.5f * d
            else -> 9.2f * d
        }
        val hw = when (plugStyle) {
            "hdmi" -> 5.4f * d
            "aviator" -> 5.6f * d
            else -> 4.0f * d
        }
        val bodyCol = when (plugStyle) {
            "aviator" -> Color(0xFF64748B)
            "hdmi" -> Color(0xFF1E293B)
            else -> Color(0xFF334155)
        }
        val deg = (angleRad * 180.0 / PI).toFloat()
        rotate(degrees = deg, pivot = Offset(x, y)) {
            // Subtle drop shadow
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.72f),
                topLeft = Offset(x - len * 0.35f, y - hw + 1.2f * d),
                size = Size(len, hw * 2f),
                cornerRadius = CornerRadius(1.8f * d)
            )
            // Metallic prongs tip entering socket
            drawRect(
                color = Color(0xFFCBD5E1),
                topLeft = Offset(x - len * 0.48f, y - hw * 0.58f),
                size = Size(len * 0.25f, hw * 1.16f)
            )
            // Main rigid boot housing
            drawRoundRect(
                color = bodyCol,
                topLeft = Offset(x - len * 0.32f, y - hw),
                size = Size(len * 0.96f, hw * 2f),
                cornerRadius = CornerRadius(1.6f * d)
            )
            drawRoundRect(
                color = Color(0xFFE2E8F0).copy(alpha = 0.55f),
                topLeft = Offset(x - len * 0.32f, y - hw),
                size = Size(len * 0.96f, hw * 2f),
                cornerRadius = CornerRadius(1.6f * d),
                style = Stroke(width = 0.9f * d)
            )
            // Strain relief collar + accent band
            drawRect(
                color = if (plugStyle == "aviator") Color(0xFFE2E8F0) else accent.copy(alpha = 0.95f),
                topLeft = Offset(x + len * 0.16f, y - hw * 0.85f),
                size = Size(2.0f * d, hw * 1.7f)
            )
            // Cable exit neck
            drawRoundRect(
                color = Color(0xFF0F172A),
                topLeft = Offset(x + len * 0.56f, y - hw * 0.48f),
                size = Size(3.2f * d, hw * 0.96f),
                cornerRadius = CornerRadius(1.0f * d)
            )
        }
    }

    private fun DrawScope.drawCustomCable(item: CustomCableItem, fullW: Float, fullH: Float, d: Float) {
        val x1 = item.startX.coerceIn(-0.04f, 1.04f) * fullW
        val y1 = item.startY.coerceIn(-0.04f, 1.04f) * fullH
        val x2 = item.endX.coerceIn(-0.04f, 1.04f) * fullW
        val y2 = item.endY.coerceIn(-0.04f, 1.04f) * fullH
        val cx = (x1 + x2) * 0.5f + item.curveX * d
        val cy = (y1 + y2) * 0.5f + item.curveY * d

        // Compute straight/flush plug directions FIRST, then launch the wire cleanly out of each boot tail!
        val a1 = resolvePlugAngleRad(x1, y1, cx, cy, fullW, fullH, item.plugAngle)
        val a2 = resolvePlugAngleRad(x2, y2, cx, cy, fullW, fullH, item.plugAngle)
        val lead = if (item.plugStyle == "bare") 0f else 7.5f * d
        val wx1 = x1 + cos(a1) * lead
        val wy1 = y1 + sin(a1) * lead
        val wx2 = x2 + cos(a2) * lead
        val wy2 = y2 + sin(a2) * lead

        val thick = item.thicknessDp.coerceIn(1.5f, 10f) * d
        val coils = item.coilCount.coerceIn(3, 22)
        val coilAmp = item.coilWidthDp.coerceIn(3f, 24f) * d
        val col = Color(item.color)
        val glow = item.glow.coerceIn(0f, 1f)

        val mainPath = Path()
        val altPath = Path()

        when (item.style) {
            "braided_coil", "coiled" -> {
                val isBraided = item.style == "braided_coil"
                val steps = (coils * 10).coerceAtMost(160)
                for (i in 0..steps) {
                    val t = i.toFloat() / steps.toFloat()
                    val px = evalQuad(t, wx1, cx, wx2)
                    val py = evalQuad(t, wy1, cy, wy2)
                    val tNext = (t + 0.012f).coerceAtMost(1f)
                    val dx = evalQuad(tNext, wx1, cx, wx2) - px
                    val dy = evalQuad(tNext, wy1, cy, wy2) - py
                    val len = hypot(dx, dy).coerceAtLeast(0.001f)
                    val nx = -dy / len
                    val ny = dx / len
                    val env = sin(t * PI).toFloat().coerceIn(0f, 1f)
                    val amp = coilAmp * (0.14f + 0.86f * env)
                    val wave = sin(t * coils * 2.0 * PI).toFloat() * amp
                    val sx = px + nx * wave
                    val sy = py + ny * wave
                    if (i == 0) {
                        mainPath.moveTo(sx, sy)
                        if (isBraided) {
                            val w2 = sin(t * coils * 2.0 * PI + PI).toFloat() * amp * 0.62f
                            altPath.moveTo(px + nx * w2, py + ny * w2)
                        }
                    } else {
                        mainPath.lineTo(sx, sy)
                        if (isBraided) {
                            val w2 = sin(t * coils * 2.0 * PI + PI).toFloat() * amp * 0.62f
                            altPath.lineTo(px + nx * w2, py + ny * w2)
                        }
                    }
                }
                if (glow > 0.04f) {
                    drawPath(mainPath, col.copy(alpha = glow * 0.32f), style = Stroke(thick * 1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                drawPath(mainPath, Color.Black.copy(alpha = 0.65f), style = Stroke(thick * 1.08f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(mainPath, col, style = Stroke(thick * 0.82f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                if (isBraided) {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(2.8f * d, 2.4f * d), 0f)
                    drawPath(altPath, lighten(col, 0.25f).copy(alpha = 0.88f), style = Stroke(thick * 0.56f, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = dash))
                    drawPath(mainPath, Color.Black.copy(alpha = 0.34f), style = Stroke(thick * 0.65f, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = dash))
                }
                drawPath(mainPath, Color.White.copy(alpha = 0.45f), style = Stroke((thick * 0.22f).coerceAtLeast(1.0f * d), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }

            "dual_wire" -> {
                val off = thick * 0.72f
                listOf(-off, off).forEach { side ->
                    val p = Path().apply {
                        moveTo(wx1 + side, wy1)
                        quadraticBezierTo(cx + side, cy, wx2 + side, wy2)
                    }
                    if (glow > 0.04f) {
                        drawPath(p, col.copy(alpha = glow * 0.3f), style = Stroke(thick * 1.45f, cap = StrokeCap.Round))
                    }
                    drawPath(p, Color.Black.copy(alpha = 0.65f), style = Stroke(thick * 0.76f, cap = StrokeCap.Round))
                    drawPath(p, if (side < 0f) col else lighten(col, 0.28f), style = Stroke(thick * 0.58f, cap = StrokeCap.Round))
                }
            }

            "ribbon" -> {
                val p = Path().apply {
                    moveTo(wx1, wy1)
                    quadraticBezierTo(cx, cy, wx2, wy2)
                }
                drawPath(p, Color.Black.copy(alpha = 0.65f), style = Stroke(thick * 1.7f, cap = StrokeCap.Butt))
                drawPath(p, Color(0xFF334155), style = Stroke(thick * 1.5f, cap = StrokeCap.Butt))
                drawPath(p, col, style = Stroke((thick * 0.3f).coerceAtLeast(1.2f * d), cap = StrokeCap.Butt))
            }

            else -> { // thick_usb
                val p = Path().apply {
                    moveTo(wx1, wy1)
                    quadraticBezierTo(cx, cy, wx2, wy2)
                }
                if (glow > 0.04f) {
                    drawPath(p, col.copy(alpha = glow * 0.34f), style = Stroke(thick * 1.85f, cap = StrokeCap.Round))
                }
                drawPath(p, Color.Black.copy(alpha = 0.65f), style = Stroke(thick * 1.15f, cap = StrokeCap.Round))
                drawPath(p, col, style = Stroke(thick * 0.94f, cap = StrokeCap.Round))
                drawPath(p, Color.White.copy(alpha = 0.42f), style = Stroke((thick * 0.22f).coerceAtLeast(1.1f * d), cap = StrokeCap.Round))
            }
        }

        // Plug boots drawn cleanly on top, straight & flush!
        drawPlugBoot(x1, y1, a1, item.plugStyle, col, d)
        drawPlugBoot(x2, y2, a2, item.plugStyle, col, d)
    }

    private fun DrawScope.drawArgbFan(
        center: Offset,
        radius: Float,
        spinDeg: Float,
        rgbPhase: Float,
        cfg: StudioDesignConfig,
        d: Float
    ) {
        val housing = radius * 1.14f
        val baseGlow = cfg.sideFanGlow.coerceIn(0f, 1f)
        val solidCol = Color(cfg.edgeAccessoryColor)
        val ringCol = if (cfg.sideFanArgb) argbRingColor(rgbPhase, 0f, 0.96f) else solidCol

        // Ambient ARGB glow halo behind the fan housing
        if (baseGlow > 0.04f) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ringCol.copy(alpha = 0.45f * baseGlow), Color.Transparent),
                    center = center,
                    radius = radius * 1.65f
                ),
                center = center,
                radius = radius * 1.65f
            )
        }

        // Thick square anodized fan frame
        drawRoundRect(
            color = Color(0xFF0A0D12).copy(alpha = 0.94f),
            topLeft = Offset(center.x - housing, center.y - housing),
            size = Size(housing * 2f, housing * 2f),
            cornerRadius = CornerRadius(4.2f * d)
        )
        drawRoundRect(
            color = Color(0xFF475569).copy(alpha = 0.85f),
            topLeft = Offset(center.x - housing, center.y - housing),
            size = Size(housing * 2f, housing * 2f),
            cornerRadius = CornerRadius(4.2f * d),
            style = Stroke(width = 1.1f * d)
        )

        // 4 corner hex mounting screws
        val sr = housing * 0.78f
        listOf(
            Offset(center.x - sr, center.y - sr),
            Offset(center.x + sr, center.y - sr),
            Offset(center.x - sr, center.y + sr),
            Offset(center.x + sr, center.y + sr)
        ).forEach { s ->
            drawCircle(Color(0xFF94A3B8), radius = 1.55f * d, center = s)
            drawCircle(Color(0xFF0F172A), radius = 0.65f * d, center = s)
        }

        // Dark circular bore inside shroud
        drawCircle(Color(0xFF04060A), radius = radius * 0.94f, center = center)

        // Spinning 7-blade ARGB impeller!
        rotate(degrees = spinDeg, pivot = center) {
            val bladeCount = 7
            for (i in 0 until bladeCount) {
                val bAng = i * (360f / bladeCount)
                val bCol = if (cfg.sideFanArgb) {
                    argbRingColor(rgbPhase, bAng, 0.86f)
                } else {
                    lighten(solidCol, 0.16f).copy(alpha = 0.86f)
                }
                rotate(degrees = bAng, pivot = center) {
                    val bp = Path().apply {
                        moveTo(center.x + radius * 0.22f, center.y - radius * 0.10f)
                        quadraticBezierTo(
                            center.x + radius * 0.62f, center.y - radius * 0.34f,
                            center.x + radius * 0.88f, center.y - radius * 0.08f
                        )
                        lineTo(center.x + radius * 0.84f, center.y + radius * 0.22f)
                        quadraticBezierTo(
                            center.x + radius * 0.50f, center.y + radius * 0.12f,
                            center.x + radius * 0.22f, center.y + radius * 0.14f
                        )
                        close()
                    }
                    drawPath(bp, bCol)
                }
            }
        }

        // Glowing segmented ARGB LED diffuser ring around the bore!
        val segCount = if (cfg.sideFanArgb) 12 else 1
        val segSweep = 360f / segCount
        for (i in 0 until segCount) {
            val c = if (cfg.sideFanArgb) argbRingColor(rgbPhase, i * segSweep, 0.96f) else solidCol
            drawArc(
                color = c,
                startAngle = i * segSweep,
                sweepAngle = segSweep + 1f,
                useCenter = false,
                topLeft = Offset(center.x - radius * 0.93f, center.y - radius * 0.93f),
                size = Size(radius * 1.86f, radius * 1.86f),
                style = Stroke(width = (2.3f * d).coerceAtLeast(1.8f))
            )
        }

        // Brushed metallic center hub cap
        drawCircle(Color(0xFF1E293B), radius = radius * 0.30f, center = center)
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFFE2E8F0), Color(0xFF475569)), center = Offset(center.x - radius * 0.06f, center.y - radius * 0.06f), radius = radius * 0.28f),
            radius = radius * 0.24f,
            center = center
        )
        drawCircle(ringCol, radius = radius * 0.08f, center = center)
    }

    private fun DrawScope.drawIndustrialVent(
        center: Offset,
        w: Float,
        h: Float,
        col: Color,
        glow: Float,
        d: Float
    ) {
        val left = center.x - w * 0.5f
        val top = center.y - h * 0.5f
        // Anodized bezel frame
        drawRoundRect(
            color = Color(0xFF0C1016).copy(alpha = 0.95f),
            topLeft = Offset(left, top),
            size = Size(w, h),
            cornerRadius = CornerRadius(3.5f * d)
        )
        drawRoundRect(
            color = Color(0xFF64748B).copy(alpha = 0.85f),
            topLeft = Offset(left, top),
            size = Size(w, h),
            cornerRadius = CornerRadius(3.5f * d),
            style = Stroke(width = 1.2f * d)
        )
        // Deep backlit cooling louver slits!
        val slitPad = 3.2f * d
        val slitW = (w - slitPad * 2f).coerceAtLeast(4f)
        var y = top + 5.5f * d
        while (y < top + h - 4f * d) {
            // Backlit exhaust glow inside slot
            if (glow > 0.04f) {
                drawLine(col.copy(alpha = 0.55f * glow), Offset(left + slitPad, y + 1.2f * d), Offset(left + slitPad + slitW, y - 0.6f * d), strokeWidth = 2.0f * d, cap = StrokeCap.Round)
            }
            // Dark louver recess
            drawLine(Color(0xFF020408), Offset(left + slitPad, y), Offset(left + slitPad + slitW, y - 1.8f * d), strokeWidth = 2.2f * d, cap = StrokeCap.Round)
            // Metallic top blade highlight
            drawLine(Color(0xFF94A3B8).copy(alpha = 0.72f), Offset(left + slitPad, y - 1.1f * d), Offset(left + slitPad + slitW, y - 2.9f * d), strokeWidth = 0.9f * d, cap = StrokeCap.Round)
            y += 6.0f * d
        }
        // Tiny top & bottom hex bolts
        drawCircle(Color(0xFFCBD5E1), 1.3f * d, Offset(center.x, top + 2.8f * d))
        drawCircle(Color(0xFFCBD5E1), 1.3f * d, Offset(center.x, top + h - 2.8f * d))
    }

    private fun DrawScope.drawHeatpipeRadiator(
        center: Offset,
        w: Float,
        h: Float,
        col: Color,
        glow: Float,
        d: Float
    ) {
        val left = center.x - w * 0.5f
        val top = center.y - h * 0.5f
        drawRoundRect(
            color = Color(0xFF111827).copy(alpha = 0.94f),
            topLeft = Offset(left, top),
            size = Size(w, h),
            cornerRadius = CornerRadius(3f * d)
        )
        // Copper/chrome vertical heat-pipes running straight through radiator fins
        listOf(0.28f, 0.72f).forEach { frac ->
            val px = left + w * frac
            drawLine(Color(0xFFD97706), Offset(px, top + 2f * d), Offset(px, top + h - 2f * d), strokeWidth = 3.2f * d, cap = StrokeCap.Round)
            drawLine(Color(0xFFFDE68A).copy(alpha = 0.65f), Offset(px - 0.6f * d, top + 3f * d), Offset(px - 0.6f * d, top + h - 3f * d), strokeWidth = 0.9f * d)
        }
        // Stacked silver horizontal cooling fins
        var fy = top + 4f * d
        while (fy < top + h - 3f * d) {
            drawLine(Color(0xFF94A3B8).copy(alpha = 0.85f), Offset(left + 1.5f * d, fy), Offset(left + w - 1.5f * d, fy), strokeWidth = 1.4f * d)
            fy += 4.5f * d
        }
        if (glow > 0.04f) {
            drawRoundRect(
                color = col.copy(alpha = 0.55f * glow),
                topLeft = Offset(left, top),
                size = Size(w, h),
                cornerRadius = CornerRadius(3f * d),
                style = Stroke(width = 1.4f * d)
            )
        }
    }

    @Composable
    fun FullWidthOverlay(
        cfg: StudioDesignConfig,
        modifier: Modifier = Modifier
    ) {
        val showCables = cfg.customCablesOverlayMode && cfg.customCablesEnabled && cfg.customCables.isNotEmpty()
        val showSideRig = cfg.sideFanEnabled && cfg.sideFanStyle != "off"
        if (!showCables && !showSideRig) return

        val needsSpin = showSideRig &&
            cfg.sideFanSpeed > 0.02f &&
            (cfg.sideFanStyle == "argb_fan" || cfg.sideFanStyle == "dual_mini_fans" || cfg.sideFanStyle == "cyber_vents_fan")

        var spinDeg by remember { mutableFloatStateOf(0f) }
        var rgbPhase by remember { mutableFloatStateOf(0f) }

        // Smooth isolated ~30fps clock ONLY for this tiny overlay Canvas (zero KeyboardView redraws!)
        LaunchedEffect(needsSpin, cfg.sideFanSpeed, cfg.sideFanArgb) {
            if (!needsSpin) return@LaunchedEffect
            var lastNs = 0L
            while (true) {
                withFrameNanos { now ->
                    if (lastNs == 0L) {
                        lastNs = now
                    } else if (now - lastNs >= 32_000_000L) {
                        val dt = ((now - lastNs) / 1_000_000_000f).coerceAtMost(0.1f)
                        lastNs = now
                        spinDeg = (spinDeg + dt * 210f * cfg.sideFanSpeed) % 360f
                        if (cfg.sideFanArgb) {
                            rgbPhase = (rgbPhase + dt * 95f) % 360f
                        }
                    }
                }
            }
        }

        Canvas(
            modifier = modifier.graphicsLayer { clip = false }
        ) {
            val d = 1.dp.toPx()
            val fullW = size.width
            val fullH = size.height
            if (fullW < 20f || fullH < 20f) return@Canvas

            // 1. Chunky side cooling vents, heat-pipes & spinning ARGB fans in the outer strips!
            if (showSideRig) {
                val sides = when (cfg.sideFanSides) {
                    "left" -> listOf(true)
                    "right" -> listOf(false)
                    else -> listOf(true, false)
                }
                val fanR = (cfg.sideFanSizeDp.coerceIn(20f, 64f) * 0.5f) * d
                val offX = cfg.sideFanOffsetXDp * d
                val cy = (cfg.sideFanY.coerceIn(0.28f, 0.88f)) * fullH
                val ventCol = if (cfg.sideFanArgb) argbRingColor(rgbPhase, 0f, 0.95f) else Color(cfg.edgeAccessoryColor)
                val glow = cfg.sideFanGlow.coerceIn(0f, 1f)

                sides.forEach { isLeft ->
                    val cx = if (isLeft) (fanR + offX).coerceAtLeast(fanR * 0.45f)
                    else (fullW - fanR - offX).coerceAtMost(fullW - fanR * 0.45f)

                    when (cfg.sideFanStyle) {
                        "argb_fan" -> {
                            drawArgbFan(Offset(cx, cy), fanR, spinDeg, rgbPhase, cfg, d)
                        }
                        "dual_mini_fans" -> {
                            val mr = fanR * 0.72f
                            val gap = mr * 1.32f
                            // Vertical copper heat-pipe tying both fans together!
                            drawLine(Color(0xFFD97706), Offset(cx, cy - gap), Offset(cx, cy + gap), strokeWidth = 3.2f * d)
                            drawArgbFan(Offset(cx, cy - gap), mr, spinDeg, rgbPhase, cfg, d)
                            drawArgbFan(Offset(cx, cy + gap), mr, -spinDeg * 1.15f, (rgbPhase + 140f) % 360f, cfg, d)
                        }
                        "industrial_vent" -> {
                            drawIndustrialVent(Offset(cx, cy), fanR * 1.45f, fanR * 4.2f, ventCol, glow, d)
                        }
                        "heatpipe_vent" -> {
                            drawHeatpipeRadiator(Offset(cx, cy), fanR * 1.35f, fanR * 4.0f, ventCol, glow, d)
                        }
                        "cyber_vents_fan" -> {
                            val vw = fanR * 1.55f
                            val vh = fanR * 2.1f
                            drawIndustrialVent(Offset(cx, cy - fanR * 1.35f), vw, vh, ventCol, glow, d)
                            drawArgbFan(Offset(cx, cy + fanR * 0.95f), fanR * 0.88f, spinDeg, rgbPhase, cfg, d)
                        }
                    }
                }
            }

            // 2. Full-width unclipped custom braided-coil cables connecting monitors <-> keys!
            if (showCables) {
                cfg.customCables.forEach { item ->
                    if (item.enabled) {
                        drawCustomCable(item, fullW, fullH, d)
                    }
                }
            }
        }
    }

    /** Live mini preview of the Side Fan & Cooling Vent style inside Studio Designer */
    @Composable
    fun SideRigPreview(cfg: StudioDesignConfig, modifier: Modifier = Modifier) {
        Box(modifier = modifier) {
            FullWidthOverlay(
                cfg = cfg.copy(
                    customCablesEnabled = false,
                    sideFanSides = "both",
                    sideFanY = 0.50f,
                    sideFanSizeDp = cfg.sideFanSizeDp.coerceIn(24f, 44f)
                ),
                modifier = Modifier.matchParentSize()
            )
        }
    }
}
