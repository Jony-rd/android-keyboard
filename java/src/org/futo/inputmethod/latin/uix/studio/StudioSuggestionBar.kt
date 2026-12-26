package org.futo.inputmethod.latin.uix.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * 10 angled physical desk-display styles for the Suggestion bar (plus classic fallback)!
 * Designed so words never clip, with optional ultra-compact gaps (0 / 0.1 / 0.5 dp)
 * and tiny jumper cables connecting multi-monitor displays so your fireplace GIF peeks through!
 */
object StudioSuggestionBar {
    val styles: List<Pair<String, String>> = listOf(
        "ultrawide_visor" to "Ultrawide Visor",
        "quad_monitors" to "Quad Monitors + Cables",
        "dual_deck" to "Dual Split Decks",
        "crt_amber" to "Retro CRT Hood",
        "word_pods" to "3D Word Pods",
        "angled_tablet" to "Angled Desk Tablet",
        "led_ticker" to "LED Matrix Rack",
        "floating_glass" to "Floating Clear Lip",
        "industrial_rack" to "19\" Studio Rack",
        "minimal_rim" to "Minimal Hairline",
        "classic" to "Classic Flat"
    )

    fun accentColor(cfg: StudioDesignConfig): Color =
        Color(if (cfg.suggestionBarMatchAccent) cfg.splitShellLeftColor else cfg.suggestionBarAccentColor)

    private fun cableColor(cfg: StudioDesignConfig): Color =
        Color(cfg.suggestionBarCableColor)

    private fun tintedSurface(accent: Color, darkness: Float): Color {
        val r = (0.07f + accent.red * 0.14f) * darkness
        val g = (0.08f + accent.green * 0.13f) * darkness
        val b = (0.09f + accent.blue * 0.13f) * darkness
        return Color(r.coerceIn(0f, 1f), g.coerceIn(0f, 1f), b.coerceIn(0f, 1f), 1f)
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
        val cColor = cableColor(cfg)
        val op = cfg.suggestionBarOpacity.coerceIn(0.20f, 1.0f)
        val botGap = cfg.suggestionBarGapDp.coerceIn(0f, 10f).dp
        val topTint = tintedSurface(accent, 1.22f)
        val botTint = tintedSurface(accent, 0.56f)

        when (style) {
            "quad_monitors", "word_pods", "dual_deck" -> {
                // Separate physical display objects with open transparent space + optional jumper cables!
                Box(
                    modifier = modifier
                        .padding(start = 3.dp, end = 3.dp, top = 1.dp, bottom = botGap)
                        .drawBehind {
                            if (cfg.suggestionBarMonitorCables && style != "word_pods") {
                                val cy = size.height * 0.58f
                                val cableW = 2.6.dp.toPx()
                                val anchors = if (style == "dual_deck") {
                                    listOf(size.width * 0.44f to size.width * 0.56f)
                                } else {
                                    listOf(
                                        size.width * 0.22f to size.width * 0.29f,
                                        size.width * 0.46f to size.width * 0.54f,
                                        size.width * 0.71f to size.width * 0.78f
                                    )
                                }
                                anchors.forEach { (x1, x2) ->
                                    val p = Path().apply {
                                        moveTo(x1, cy)
                                        quadraticBezierTo((x1 + x2) * 0.5f, cy + 10.dp.toPx(), x2, cy)
                                    }
                                    drawPath(p, Color.Black.copy(alpha = 0.65f), style = Stroke(width = cableW + 2.dp.toPx(), cap = StrokeCap.Round))
                                    drawPath(p, cColor.copy(alpha = 0.92f), style = Stroke(width = cableW, cap = StrokeCap.Round))
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }
            "ultrawide_visor", "angled_tablet" -> {
                val corner = if (style == "angled_tablet") 10.dp else 7.dp
                val shape = RoundedCornerShape(topStart = corner, topEnd = corner, bottomStart = 5.dp, bottomEnd = 5.dp)
                Box(
                    modifier = modifier
                        .padding(start = if (style == "angled_tablet") 8.dp else 4.dp, end = if (style == "angled_tablet") 8.dp else 4.dp, top = 2.dp, bottom = botGap)
                        .drawBehind {
                            // Angled desk monitor perspective lip / stand shadow underneath
                            val standH = 4.dp.toPx()
                            drawRoundRect(
                                color = Color(0xFF04060A).copy(alpha = (op + 0.08f).coerceAtMost(0.98f)),
                                topLeft = Offset(3.dp.toPx(), size.height - standH),
                                size = Size(size.width - 6.dp.toPx(), standH),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            )
                            if (cfg.suggestionBarMonitorCables) {
                                val lx = size.width * 0.14f
                                val rx = size.width * 0.86f
                                drawLine(cColor.copy(alpha = 0.78f), Offset(lx, size.height - 4.dp.toPx()), Offset(lx - 9.dp.toPx(), size.height - 0.5.dp.toPx()), strokeWidth = 2.2.dp.toPx(), cap = StrokeCap.Round)
                                drawLine(cColor.copy(alpha = 0.78f), Offset(rx, size.height - 4.dp.toPx()), Offset(rx + 9.dp.toPx(), size.height - 0.5.dp.toPx()), strokeWidth = 2.2.dp.toPx(), cap = StrokeCap.Round)
                            }
                        }
                        .padding(bottom = 3.dp)
                        .clip(shape)
                        .background(
                            Brush.verticalGradient(
                                listOf(topTint.copy(alpha = op), botTint.copy(alpha = (op + 0.08f).coerceAtMost(0.98f)))
                            )
                        )
                        .border(
                            width = 1.15.dp,
                            brush = Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.34f), accent.copy(alpha = 0.78f))
                            ),
                            shape = shape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }
            "crt_amber" -> {
                val shape = RoundedCornerShape(9.dp)
                Box(
                    modifier = modifier
                        .padding(start = 5.dp, end = 5.dp, top = 2.dp, bottom = botGap)
                        .clip(shape)
                        .background(Color(0xFF2B241C).copy(alpha = op))
                        .padding(2.5.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF14110C).copy(alpha = (op + 0.08f).coerceAtMost(0.98f)))
                        .drawBehind {
                            // Subtle CRT horizontal scanlines
                            var y = 2.dp.toPx()
                            while (y < size.height) {
                                drawLine(accent.copy(alpha = 0.07f), Offset(0f, y), Offset(size.width, y), strokeWidth = 0.8.dp.toPx())
                                y += 3.dp.toPx()
                            }
                        }
                        .border(1.1.dp, accent.copy(alpha = 0.68f), RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }
            "industrial_rack" -> {
                val shape = RoundedCornerShape(3.dp)
                Box(
                    modifier = modifier
                        .padding(start = 3.dp, end = 3.dp, top = 2.dp, bottom = botGap)
                        .clip(shape)
                        .background(Color(0xFF0A0D12).copy(alpha = op))
                        .border(1.2.dp, Color(0xFF475569).copy(alpha = 0.9f), shape)
                        .drawBehind {
                            val r = 2.2.dp.toPx()
                            val pad = 5.dp.toPx()
                            listOf(
                                Offset(pad, pad), Offset(size.width - pad, pad),
                                Offset(pad, size.height - pad), Offset(size.width - pad, size.height - pad)
                            ).forEach { pt ->
                                drawCircle(Color(0xFF94A3B8), radius = r, center = pt)
                            }
                            // Power LED on top-right
                            drawCircle(accent, radius = 2.dp.toPx(), center = Offset(size.width - 14.dp.toPx(), size.height * 0.5f))
                        }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }
            "led_ticker" -> {
                val shape = RoundedCornerShape(4.dp)
                Box(
                    modifier = modifier
                        .padding(start = 4.dp, end = 4.dp, top = 3.dp, bottom = botGap)
                        .clip(shape)
                        .background(Color(0xFF05070B).copy(alpha = op))
                        .border(1.dp, accent.copy(alpha = 0.55f), shape)
                        .drawBehind {
                            val step = 6.dp.toPx()
                            var x = step
                            while (x < size.width) {
                                drawCircle(accent.copy(alpha = 0.12f), radius = 1.dp.toPx(), center = Offset(x, 3.dp.toPx()))
                                drawCircle(accent.copy(alpha = 0.12f), radius = 1.dp.toPx(), center = Offset(x, size.height - 3.dp.toPx()))
                                x += step
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }
            "floating_glass" -> {
                Box(
                    modifier = modifier
                        .padding(start = 6.dp, end = 6.dp, bottom = botGap)
                        .drawBehind {
                            val stroke = 1.6.dp.toPx()
                            drawLine(accent.copy(alpha = 0.85f), Offset(0f, size.height - stroke), Offset(size.width, size.height - stroke), strokeWidth = stroke)
                            drawLine(Color.White.copy(alpha = 0.18f), Offset(10.dp.toPx(), 1.dp.toPx()), Offset(size.width - 10.dp.toPx(), 1.dp.toPx()), strokeWidth = 0.9.dp.toPx())
                        },
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }
            else -> { // "minimal_rim"
                Box(
                    modifier = modifier
                        .padding(bottom = botGap)
                        .background(botTint.copy(alpha = op * 0.72f))
                        .drawBehind {
                            val stroke = 1.1.dp.toPx()
                            drawLine(Color.White.copy(alpha = 0.22f), Offset(0f, stroke * 0.5f), Offset(size.width, stroke * 0.5f), strokeWidth = stroke)
                            drawLine(accent.copy(alpha = 0.72f), Offset(0f, size.height - stroke * 0.5f), Offset(size.width, size.height - stroke * 0.5f), strokeWidth = stroke)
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
        val op = cfg.suggestionBarOpacity.coerceIn(0.20f, 1.0f)
        val podTop = tintedSurface(accent, if (isAutocorrect) 1.55f else 1.08f)
        val podBot = tintedSurface(accent, if (isAutocorrect) 0.88f else 0.62f)
        val slotGap = (cfg.suggestionBarGapDp * 0.5f).coerceIn(0f, 5.0f).dp
        return when (cfg.suggestionBarStyle) {
            "quad_monitors" -> {
                val shape = RoundedCornerShape(6.dp)
                val rim = if (isAutocorrect && cfg.suggestionBarHighlightPrimary) accent.copy(alpha = 0.95f) else Color(0xFF64748B).copy(alpha = 0.68f)
                base
                    .padding(horizontal = slotGap, vertical = 2.dp)
                    .clip(shape)
                    .background(Color(0xFF04060A).copy(alpha = 0.95f))
                    .padding(bottom = 3.dp)
                    .clip(shape)
                    .background(Brush.verticalGradient(listOf(podTop.copy(alpha = op), podBot.copy(alpha = (op + 0.08f).coerceAtMost(0.98f)))))
                    .border(width = if (isAutocorrect) 1.4.dp else 1.0.dp, color = rim, shape = shape)
            }
            "dual_deck" -> {
                val shape = RoundedCornerShape(5.dp)
                val rim = if (isAutocorrect && cfg.suggestionBarHighlightPrimary) accent.copy(alpha = 0.94f) else accent.copy(alpha = 0.36f)
                base
                    .padding(horizontal = slotGap, vertical = 2.dp)
                    .clip(shape)
                    .background(Color(0xFF05070C).copy(alpha = 0.92f))
                    .padding(bottom = 2.5.dp)
                    .clip(shape)
                    .background(Brush.verticalGradient(listOf(podTop.copy(alpha = op), podBot.copy(alpha = op))))
                    .border(1.dp, rim, shape)
            }
            "word_pods" -> {
                val shape = RoundedCornerShape(7.dp)
                val borderCol = if (isAutocorrect && cfg.suggestionBarHighlightPrimary) {
                    accent.copy(alpha = 0.95f)
                } else {
                    Color.White.copy(alpha = 0.20f)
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
            "ultrawide_visor", "angled_tablet", "industrial_rack", "crt_amber", "led_ticker", "floating_glass" -> {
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
            else -> base
        }
    }
}
