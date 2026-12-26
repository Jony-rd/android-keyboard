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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Focused, genuinely 3D angled desk-monitor displays for the Suggestion Row.
 * Kept strictly to the favorites the user loved:
 *  - Quad Monitor Rig (default, true 3D tilted chassis with real glowing LCD screen physics)
 *  - Retro CRT + Knobs (chunky angled CRT hood with 3 rotary knobs + circular radar bay)
 *  - Classic Flat
 */
object StudioSuggestionBar {
    val styles: List<Pair<String, String>> = listOf(
        "quad_monitors" to "3D Quad Monitor Rig",
        "crt_amber" to "3D Retro CRT + Knobs",
        "classic" to "Classic Flat"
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

    fun isMultiPod(style: String): Boolean = style == "quad_monitors"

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

    private fun DrawScope.drawBolt(center: Offset, radius: Float) {
        drawCircle(Color.Black.copy(alpha = 0.72f), radius = radius + 0.6f, center = Offset(center.x, center.y + 0.7f))
        drawCircle(Color(0xFF475569), radius = radius, center = center)
        drawCircle(Color(0xFFCBD5E1), radius = radius * 0.70f, center = Offset(center.x - radius * 0.14f, center.y - radius * 0.14f))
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

        // Inner radial phosphor LCD backlight bloom!
        if (glow > 0.03f) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        phosphor.copy(alpha = (0.28f * glow * bright).coerceIn(0f, 0.55f)),
                        phosphor.copy(alpha = (0.08f * glow * bright).coerceIn(0f, 0.25f)),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.45f),
                    radius = (maxOf(size.width, size.height) * 0.72f).coerceAtLeast(8f)
                )
            )
        }

        // Crisp subtle CRT phosphor scanlines
        if (cfg.suggestionBarScreenScanlines) {
            var y = 1.6.dp.toPx()
            val step = 2.6.dp.toPx()
            while (y < size.height - 1f) {
                drawLine(Color.Black.copy(alpha = 0.22f), Offset(0f, y), Offset(size.width, y), strokeWidth = 0.8.dp.toPx())
                y += step
            }
        }

        // Subtle glass glare reflection along top-left corner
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
                    listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.03f), Color.Transparent),
                    start = Offset(0f, 0f),
                    end = Offset(size.width * 0.30f, size.height)
                )
            )
            // Top inner glass specular hairline
            drawLine(
                Color.White.copy(alpha = 0.26f),
                Offset(2.dp.toPx(), 1.dp.toPx()),
                Offset(size.width - 2.dp.toPx(), 1.dp.toPx()),
                strokeWidth = 0.9.dp.toPx()
            )
        }

        // Recessed inner CRT/LCD screen bezel shadow (makes the screen feel sunk INSIDE the housing!)
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.58f),
            topLeft = Offset(0f, 0f),
            size = Size(size.width, size.height),
            cornerRadius = CornerRadius(3.dp.toPx()),
            style = Stroke(width = 2.2.dp.toPx())
        )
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
        val op = cfg.suggestionBarOpacity.coerceIn(0.25f, 1.0f)
        val tilt = cfg.suggestionBarTiltDeg.coerceIn(0f, 38f)
        val (_, phosphor) = screenColors(cfg.suggestionBarScreenTint)
        val bright = cfg.suggestionBarScreenBrightness.coerceIn(0.25f, 1.4f)
        val isCrt = (style == "crt_amber")

        // Real 3D angled desk-monitor tilt perspective + grounded desk stand shadow underneath!
        val tiltModifier = Modifier
            .drawBehind {
                if (tilt > 2f) {
                    val shadowH = (3.5f + tilt * 0.14f).dp.toPx()
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.58f),
                        topLeft = Offset(4.dp.toPx(), size.height - shadowH * 0.65f),
                        size = Size((size.width - 8.dp.toPx()).coerceAtLeast(8f), shadowH),
                        cornerRadius = CornerRadius(4.dp.toPx())
                    )
                }
            }
            .graphicsLayer {
                rotationX = tilt
                cameraDistance = 12f * density
            }

        if (isCrt) {
            val (baseScr, _) = screenColors(cfg.suggestionBarScreenTint)
            val litScr = brighten(baseScr, bright)
            val outerShape = RoundedCornerShape(10.dp)
            val innerShape = RoundedCornerShape(8.dp)
            Box(
                modifier = modifier
                    .then(tiltModifier)
                    .padding(horizontal = 3.dp, vertical = 1.dp)
                    .clip(outerShape)
                    // Lower physical 3D chassis depth skirt
                    .background(Color(0xFF18181B).copy(alpha = op))
                    .padding(bottom = 4.2.dp)
                    .clip(outerShape)
                    .background(Brush.verticalGradient(listOf(Color(0xFF5A5A63).copy(alpha = op), Color(0xFF2B2B30).copy(alpha = op))))
                    .border(1.4.dp, Color(0xFF94A3B8).copy(alpha = 0.68f), outerShape)
                    .padding(start = 6.dp, end = 34.dp, top = 3.5.dp, bottom = 3.5.dp)
                    .drawBehind {
                        if (cfg.suggestionBarBoltsEnabled) {
                            // Mini circular radar/touchpad bay
                            val rx = size.width + 20.dp.toPx()
                            val ry = size.height * 0.50f
                            drawCircle(Color(0xFF18181B), 9.dp.toPx(), Offset(rx, ry))
                            drawCircle(Color(0xFF64748B), 9.dp.toPx(), Offset(rx, ry), style = Stroke(1.dp.toPx()))
                            drawCircle(phosphor.copy(alpha = 0.55f), 4.5.dp.toPx(), Offset(rx, ry), style = Stroke(0.9.dp.toPx()))
                            drawCircle(phosphor.copy(alpha = 0.85f), 1.5.dp.toPx(), Offset(rx, ry))
                            // 3 vertical micro rotary knobs
                            val kx = size.width + 7.5.dp.toPx()
                            listOf(0.22f, 0.50f, 0.78f).forEach { frac ->
                                val ky = size.height * frac
                                drawCircle(Color(0xFF18181B), 3.1.dp.toPx(), Offset(kx, ky))
                                drawCircle(Color(0xFF94A3B8), 2.1.dp.toPx(), Offset(kx, ky), style = Stroke(0.8.dp.toPx()))
                                drawLine(phosphor, Offset(kx, ky), Offset(kx + 1.6.dp.toPx(), ky - 1.4.dp.toPx()), strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round)
                            }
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
            ) {
                content()
            }
        } else {
            // Default: 3D Angled Quad Monitor Rig (each suggestion sits in its own chunky tilted monitor!)
            Box(
                modifier = modifier
                    .then(tiltModifier)
                    .padding(horizontal = 2.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center
            ) {
                content()
            }
        }
    }

    fun wordSlotModifier(
        base: Modifier,
        cfg: StudioDesignConfig,
        isAutocorrect: Boolean
    ): Modifier {
        val style = cfg.suggestionBarStyle
        if (style == "classic") return base
        val (_, phosphor) = screenColors(cfg.suggestionBarScreenTint)
        val (baseScr, _) = screenColors(cfg.suggestionBarScreenTint)
        val bright = cfg.suggestionBarScreenBrightness.coerceIn(0.25f, 1.4f)
        val litScr = brighten(baseScr, if (isAutocorrect) bright * 1.28f else bright)
        val chassis = chassisColor(cfg)
        val op = cfg.suggestionBarOpacity.coerceIn(0.25f, 1.0f)
        val accent = accentColor(cfg)
        val slotGap = (cfg.suggestionBarGapDp * 0.5f).coerceIn(0.5f, 5.0f).dp

        return if (style == "crt_amber") {
            if (isAutocorrect && cfg.suggestionBarHighlightPrimary) {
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
        } else {
            // Chunky 3D-printed angled monitor housing around EVERY suggestion word!
            val outerShape = RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 5.dp, bottomEnd = 5.dp)
            val screenShape = RoundedCornerShape(3.5.dp)
            val bezelTop = lighten(chassis, if (isAutocorrect) 0.24f else 0.14f)
            val bezelBot = darken(chassis, 0.72f)
            val bezelRim = if (isAutocorrect && cfg.suggestionBarHighlightPrimary) lighten(chassis, 0.36f) else darken(chassis, 0.55f)
            val scrBorder = if (isAutocorrect && cfg.suggestionBarHighlightPrimary) accent.copy(alpha = 0.96f) else phosphor.copy(alpha = 0.48f)

            base
                .padding(horizontal = slotGap.coerceAtLeast(1.8.dp), vertical = 1.dp)
                .clip(outerShape)
                // Thick dark 3D bottom desk-foot lip (gives genuine leaning-back desk monitor depth!)
                .background(darken(chassis, 0.34f).copy(alpha = op))
                .padding(bottom = 4.2.dp)
                .clip(outerShape)
                // Sculpted monitor plastic frame bezel
                .background(Brush.verticalGradient(listOf(bezelTop.copy(alpha = op), bezelBot.copy(alpha = op))))
                .border(1.1.dp, bezelRim, outerShape)
                .padding(start = 3.2.dp, end = 3.2.dp, top = 2.8.dp, bottom = 3.2.dp)
                .drawBehind {
                    if (cfg.suggestionBarBoltsEnabled) {
                        val br = 1.4.dp.toPx()
                        drawBolt(Offset(-1.4.dp.toPx(), -1.2.dp.toPx()), br)
                        drawBolt(Offset(size.width + 1.4.dp.toPx(), -1.2.dp.toPx()), br)
                    }
                }
                .clip(screenShape)
                // Backlit LCD screen interior!
                .background(Brush.verticalGradient(listOf(lighten(litScr, 0.16f).copy(alpha = (op + 0.08f).coerceAtMost(0.99f)), litScr.copy(alpha = (op + 0.12f).coerceAtMost(0.99f)))))
                .border(0.95.dp, scrBorder, screenShape)
                .drawWithContent {
                    drawContent()
                    drawScreenEffects(cfg, phosphor)
                    if (cfg.suggestionBarBoltsEnabled) {
                        // Tiny live status power LED in bottom-right of each monitor bezel
                        drawCircle(
                            if (isAutocorrect) Color(0xFF22C55E) else phosphor,
                            radius = 1.45.dp.toPx(),
                            center = Offset(size.width - 3.dp.toPx(), size.height - 2.6.dp.toPx())
                        )
                    }
                }
        }
    }

    /** Live interactive preview bar rendered inside Studio Designer */
    @Composable
    fun PreviewBar(cfg: StudioDesignConfig, modifier: Modifier = Modifier) {
        val sampleWords = listOf("AND", "ALSO", "OR", "ETC")
        BarContainer(
            cfg = cfg,
            modifier = modifier.height(cfg.suggestionBarHeightDp.coerceIn(34f, 68f).dp)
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
