package org.futo.inputmethod.latin.uix.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Elevated 3D physical suggestion bar so predicted words stand out cleanly
 * from the number row beneath them — with independent warm/cozy/stealth color options
 * (NO forced cyan!).
 * - "oled_visor": Raised physical visor dock with 3D lower wall, top bevel & primary underline
 * - "word_pods": Individual tactile raised word keycaps with lower drop-wall
 * - "minimal_rim": Subtle tinted bar with crisp top specular catch-light & accent bottom rail
 * - "classic": Original built-in flat look
 */
object StudioSuggestionBar {
    val styles: List<Pair<String, String>> = listOf(
        "oled_visor" to "3D Visor",
        "word_pods" to "3D Word Pods",
        "minimal_rim" to "Minimal Rim",
        "classic" to "Classic"
    )

    fun accentColor(cfg: StudioDesignConfig): Color =
        Color(if (cfg.suggestionBarMatchAccent) cfg.splitShellLeftColor else cfg.suggestionBarAccentColor)

    private fun tintedSurface(accent: Color, darkness: Float): Color {
        val r = (0.08f + accent.red * 0.14f) * darkness
        val g = (0.09f + accent.green * 0.13f) * darkness
        val b = (0.10f + accent.blue * 0.13f) * darkness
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
        val op = cfg.suggestionBarOpacity.coerceIn(0.25f, 1.0f)
        val botGap = cfg.suggestionBarBottomGapDp.coerceIn(0f, 10f).dp
        val topTint = tintedSurface(accent, 1.15f)
        val botTint = tintedSurface(accent, 0.58f)

        when (style) {
            "oled_visor" -> {
                val shape = RoundedCornerShape(7.dp)
                Box(
                    modifier = modifier
                        .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = botGap)
                        .clip(shape)
                        .background(Color(0xFF04060A).copy(alpha = (op + 0.08f).coerceAtMost(0.98f)))
                        .padding(bottom = 2.5.dp)
                        .clip(shape)
                        .background(
                            Brush.verticalGradient(
                                listOf(topTint.copy(alpha = op), botTint.copy(alpha = (op + 0.06f).coerceAtMost(0.98f)))
                            )
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.24f), accent.copy(alpha = 0.65f))
                            ),
                            shape = shape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }
            "word_pods" -> {
                Box(
                    modifier = modifier
                        .padding(start = 3.dp, end = 3.dp, top = 2.dp, bottom = botGap),
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }
            else -> { // "minimal_rim"
                Box(
                    modifier = modifier
                        .padding(bottom = botGap)
                        .background(botTint.copy(alpha = op * 0.88f))
                        .drawBehind {
                            val stroke = 1.1.dp.toPx()
                            drawLine(Color.White.copy(alpha = 0.20f), Offset(0f, stroke * 0.5f), Offset(size.width, stroke * 0.5f), strokeWidth = stroke)
                            drawLine(accent.copy(alpha = 0.68f), Offset(0f, size.height - stroke * 0.5f), Offset(size.width, size.height - stroke * 0.5f), strokeWidth = stroke)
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
        val op = cfg.suggestionBarOpacity.coerceIn(0.25f, 1.0f)
        val podTop = tintedSurface(accent, if (isAutocorrect) 1.55f else 1.05f)
        val podBot = tintedSurface(accent, if (isAutocorrect) 0.92f else 0.65f)
        return when (cfg.suggestionBarStyle) {
            "word_pods" -> {
                val shape = RoundedCornerShape(6.dp)
                val borderCol = if (isAutocorrect && cfg.suggestionBarHighlightPrimary) {
                    accent.copy(alpha = 0.92f)
                } else {
                    Color.White.copy(alpha = 0.16f)
                }
                base
                    .padding(horizontal = 2.5.dp, vertical = 2.5.dp)
                    .clip(shape)
                    .background(Color(0xFF04060A).copy(alpha = 0.90f))
                    .padding(bottom = 2.dp)
                    .clip(shape)
                    .background(
                        Brush.verticalGradient(
                            listOf(podTop.copy(alpha = op), podBot.copy(alpha = (op + 0.08f).coerceAtMost(0.98f)))
                        )
                    )
                    .border(width = if (isAutocorrect) 1.2.dp else 0.85.dp, color = borderCol, shape = shape)
            }
            "oled_visor" -> {
                if (isAutocorrect && cfg.suggestionBarHighlightPrimary) {
                    base.drawBehind {
                        val h = 2.2.dp.toPx()
                        val pad = size.width * 0.18f
                        drawLine(
                            accent.copy(alpha = 0.94f),
                            Offset(pad, size.height - h),
                            Offset(size.width - pad, size.height - h),
                            strokeWidth = h
                        )
                    }
                } else base
            }
            else -> base
        }
    }
}
