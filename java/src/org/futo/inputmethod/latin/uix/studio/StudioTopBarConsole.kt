package org.futo.inputmethod.latin.uix.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.futo.inputmethod.latin.uix.Action

/**
 * Styles the top action console row (undo, redo, floating, split, copy, paste, settings, globe)
 * like a sleek spaceship cockpit strip, spreading buttons cleanly edge-to-edge when full width
 * is enabled.
 */
object StudioTopBarConsole {
    val styles: List<Pair<String, String>> = listOf(
        "spaceship" to "Spaceship",
        "cyber_console" to "Cyber Console",
        "neon_pills" to "Neon Pills",
        "glass_dock" to "Glass Dock",
        "plain" to "Plain"
    )

    fun accentColors(cfg: StudioDesignConfig): Pair<Color, Color> {
        val primary = Color(if (cfg.topBarUseDividerColor) cfg.splitDividerColor else cfg.topBarAccentColor)
        val secondary = Color(if (cfg.topBarUseDividerColor) cfg.splitDividerSecondaryColor else cfg.topBarAccentColor)
        return primary to secondary
    }

    fun buttonShape(style: String): Shape = when (style) {
        "spaceship" -> CutCornerShape(6.dp)
        "cyber_console" -> CutCornerShape(topStart = 7.dp, bottomEnd = 7.dp, topEnd = 2.dp, bottomStart = 2.dp)
        "neon_pills" -> RoundedCornerShape(999.dp)
        "glass_dock" -> RoundedCornerShape(9.dp)
        else -> RoundedCornerShape(8.dp)
    }

    @Composable
    fun Container(
        cfg: StudioDesignConfig,
        modifier: Modifier = Modifier,
        content: @Composable () -> Unit
    ) {
        val style = cfg.topBarStyle
        val (primary, secondary) = accentColors(cfg)
        if (style == "plain") {
            Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                content()
            }
            return
        }

        val bgBrush = when (style) {
            "spaceship" -> Brush.verticalGradient(
                listOf(Color(0xE8060B16), Color(0xD80B1426), Color(0xE8060B16))
            )
            "cyber_console" -> Brush.horizontalGradient(
                listOf(Color(0xE60B0E1D), Color(0xCC120D24), Color(0xE6091622))
            )
            "neon_pills" -> Brush.verticalGradient(
                listOf(Color(0x66040812), Color(0x44040812))
            )
            else -> Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.04f))
            )
        }

        Box(
            modifier = modifier
                .fillMaxWidth()
                .background(bgBrush)
        ) {
            // Glowing top & bottom cockpit rail lines + subtle micro tick accents
            Canvas(modifier = Modifier.fillMaxSize()) {
                val railBrush = Brush.horizontalGradient(listOf(primary.copy(alpha = 0.85f), secondary.copy(alpha = 0.85f), primary.copy(alpha = 0.85f)))
                if (style == "spaceship" || style == "cyber_console") {
                    drawLine(railBrush, Offset(0f, 1f), Offset(size.width, 1f), strokeWidth = 1.6f * density)
                    drawLine(railBrush, Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), strokeWidth = 1.4f * density)
                    // Subtle telemetry ticks along outer edges
                    val tickColor = primary.copy(alpha = 0.45f)
                    for (i in 0..3) {
                        val x = (8f + i * 7f) * density
                        drawLine(tickColor, Offset(x, size.height - 4f * density), Offset(x, size.height), strokeWidth = 1.2f * density)
                        val rx = size.width - x
                        drawLine(secondary.copy(alpha = 0.45f), Offset(rx, 0f), Offset(rx, 4f * density), strokeWidth = 1.2f * density)
                    }
                } else if (style == "glass_dock") {
                    drawLine(Color.White.copy(alpha = 0.45f), Offset(0f, 1f), Offset(size.width, 1f), strokeWidth = 1.0f * density)
                    drawLine(Color.Black.copy(alpha = 0.30f), Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), strokeWidth = 1.0f * density)
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                content()
            }
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    fun ConsoleButton(
        cfg: StudioDesignConfig,
        action: Action,
        onSelect: (Action) -> Unit,
        onLongSelect: (Action) -> Unit,
        modifier: Modifier = Modifier,
        isMoreButton: Boolean = false
    ) {
        val style = cfg.topBarStyle
        val (primary, secondary) = accentColors(cfg)
        val shape = buttonShape(style)
        val borderBrush = when (style) {
            "spaceship" -> Brush.linearGradient(
                listOf(
                    if (isMoreButton) secondary.copy(alpha = 0.90f) else primary.copy(alpha = 0.65f),
                    primary.copy(alpha = 0.18f)
                )
            )
            "cyber_console" -> Brush.linearGradient(
                listOf(primary.copy(alpha = 0.85f), secondary.copy(alpha = 0.72f))
            )
            "neon_pills" -> Brush.horizontalGradient(
                listOf(
                    if (isMoreButton) secondary.copy(alpha = 0.95f) else primary.copy(alpha = 0.85f),
                    secondary.copy(alpha = 0.55f)
                )
            )
            "glass_dock" -> Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.45f), primary.copy(alpha = 0.35f))
            )
            else -> Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
        }
        val bgColor = when (style) {
            "spaceship" -> if (isMoreButton) primary.copy(alpha = 0.18f) else Color(0x99102038)
            "cyber_console" -> if (isMoreButton) secondary.copy(alpha = 0.22f) else Color(0xAA0C1528)
            "neon_pills" -> if (isMoreButton) secondary.copy(alpha = 0.20f) else Color(0x660B1726)
            "glass_dock" -> if (isMoreButton) primary.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.10f)
            else -> Color.Transparent
        }
        val iconTint = when {
            isMoreButton && (style == "spaceship" || style == "cyber_console" || style == "neon_pills") -> primary
            style == "plain" -> Color.Unspecified
            else -> Color.White.copy(alpha = 0.95f)
        }

        val depthPad = if (cfg.topBar3dEnabled && style != "plain") cfg.topBar3dDepthDp.coerceIn(0f, 6f).dp else 0.dp
        Box(
            modifier = modifier
                .fillMaxHeight()
                .then(
                    if (cfg.topBar3dEnabled && style != "plain") {
                        Modifier
                            .clip(shape)
                            .background(Color(0xFF04070E).copy(alpha = 0.92f))
                            .padding(bottom = depthPad)
                    } else Modifier
                )
                .clip(shape)
                .background(bgColor)
                .border(
                    width = if (style == "neon_pills" || style == "cyber_console") 1.15.dp else 0.85.dp,
                    brush = borderBrush,
                    shape = shape
                )
                .combinedClickable(
                    onLongClick = action.altPressImpl?.let { { onLongSelect(action) } },
                    onClick = { onSelect(action) }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = action.icon),
                contentDescription = stringResource(action.name),
                tint = if (iconTint == Color.Unspecified) Color.White else iconTint,
                modifier = Modifier.size(17.dp)
            )
            if (cfg.topBarLedPips && style != "plain") {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 2.dp)
                        .size(width = 10.dp, height = 2.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isMoreButton) secondary else primary.copy(alpha = 0.85f))
                )
            }
        }
    }

    /** Preview-only mini bar used in Studio Designer */
    @Composable
    fun PreviewBar(cfg: StudioDesignConfig, modifier: Modifier = Modifier) {
        val (primary, secondary) = accentColors(cfg)
        val labels = listOf("•••", "↶", "↷", "⊞", "⧉", "📋", "⚙", "🌐")
        Container(cfg = cfg, modifier = modifier.height(34.dp)) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(if (cfg.topBarStyle == "plain") 2.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                labels.forEachIndexed { idx, sym ->
                    val shape = buttonShape(cfg.topBarStyle)
                    val isFirst = idx == 0
                    val mod = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .let { m ->
                            if (cfg.topBarStyle == "plain") m
                            else m
                                .clip(shape)
                                .background(
                                    when (cfg.topBarStyle) {
                                        "spaceship" -> if (isFirst) primary.copy(alpha = 0.22f) else Color(0x99102038)
                                        "cyber_console" -> if (isFirst) secondary.copy(alpha = 0.22f) else Color(0xAA0C1528)
                                        "neon_pills" -> if (isFirst) secondary.copy(alpha = 0.22f) else Color(0x660B1726)
                                        else -> Color.White.copy(alpha = 0.12f)
                                    }
                                )
                                .border(
                                    width = 0.9.dp,
                                    brush = Brush.linearGradient(listOf(primary.copy(alpha = 0.78f), secondary.copy(alpha = 0.55f))),
                                    shape = shape
                                )
                        }
                    Box(modifier = mod, contentAlignment = Alignment.Center) {
                        androidx.compose.material3.Text(
                            text = sym,
                            color = if (isFirst && cfg.topBarStyle != "plain") primary else Color.White,
                            fontSize = androidx.compose.ui.unit.TextUnit(11f, androidx.compose.ui.unit.TextUnitType.Sp)
                        )
                    }
                }
            }
        }
    }
}
