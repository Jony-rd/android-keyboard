package org.futo.inputmethod.latin.uix.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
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
 * Calm, elevated 3D suggestion bar wrappers so predicted words stand out clearly
 * from the number row beneath them without flashy clutter:
 * - "oled_visor": Sleek dark frosted visor dock with crisp rim & subtle primary underline
 * - "word_pods": Separate raised matte-glass rounded pods for each suggested word
 * - "minimal_rim": Subtle tinted bar with crisp top/bottom hairline rim
 * - "classic": Original built-in flat look
 */
object StudioSuggestionBar {
    val styles: List<Pair<String, String>> = listOf(
        "oled_visor" to "OLED Visor",
        "word_pods" to "Word Pods",
        "minimal_rim" to "Minimal Rim",
        "classic" to "Classic"
    )

    fun accentColor(cfg: StudioDesignConfig): Color =
        Color(if (cfg.suggestionBarMatchAccent) cfg.splitShellLeftColor else cfg.suggestionBarAccentColor)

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
        val op = cfg.suggestionBarOpacity.coerceIn(0.2f, 1.0f)
        val botGap = cfg.suggestionBarBottomGapDp.coerceIn(0f, 10f).dp

        when (style) {
            "oled_visor" -> {
                val shape = RoundedCornerShape(12.dp)
                Box(
                    modifier = modifier
                        .padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = botGap)
                        .clip(shape)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xFF0E1525).copy(alpha = op),
                                    Color(0xFF060A14).copy(alpha = (op + 0.08f).coerceAtMost(0.96f))
                                )
                            )
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.horizontalGradient(
                                listOf(accent.copy(alpha = 0.25f), accent.copy(alpha = 0.65f), accent.copy(alpha = 0.25f))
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
                        .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = botGap),
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }

            else -> { // "minimal_rim"
                Box(
                    modifier = modifier
                        .padding(bottom = botGap)
                        .background(Color(0xFF090E18).copy(alpha = op * 0.78f))
                        .drawBehind {
                            val stroke = 1.dp.toPx()
                            drawLine(Color.White.copy(alpha = 0.14f), Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = stroke)
                            drawLine(accent.copy(alpha = 0.55f), Offset(0f, size.height - stroke * 0.5f), Offset(size.width, size.height - stroke * 0.5f), strokeWidth = stroke)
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
        val op = cfg.suggestionBarOpacity.coerceIn(0.2f, 1.0f)
        return when (cfg.suggestionBarStyle) {
            "word_pods" -> {
                val shape = RoundedCornerShape(9.dp)
                val borderCol = if (isAutocorrect && cfg.suggestionBarHighlightPrimary) accent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.14f)
                val bgCol = if (isAutocorrect && cfg.suggestionBarHighlightPrimary) Color(0xFF162238).copy(alpha = (op + 0.08f).coerceAtMost(0.98f)) else Color(0xFF0D1422).copy(alpha = op * 0.90f)
                base
                    .padding(horizontal = 3.dp, vertical = 3.dp)
                    .clip(shape)
                    .background(bgCol)
                    .border(width = if (isAutocorrect) 1.2.dp else 0.8.dp, color = borderCol, shape = shape)
            }
            "oled_visor" -> {
                if (isAutocorrect && cfg.suggestionBarHighlightPrimary) {
                    base.drawBehind {
                        val h = 2.dp.toPx()
                        val pad = size.width * 0.18f
                        drawLine(
                            accent.copy(alpha = 0.92f),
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
