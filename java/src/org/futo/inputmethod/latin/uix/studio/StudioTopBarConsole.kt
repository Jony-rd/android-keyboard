package org.futo.inputmethod.latin.uix.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import org.futo.inputmethod.latin.uix.Action

/**
 * Styles the top action console row (undo, redo, floating, split, copy, paste, settings, globe)
 * as a solid physical 3D control deck with beveled lower walls, top specular catch-lights,
 * recessed LED pips, and independent warm/cozy/accent color options.
 */
object StudioTopBarConsole {
    val styles: List<Pair<String, String>> = listOf(
        "spaceship" to "3D Deck",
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
        "spaceship" -> RoundedCornerShape(6.dp)
        "cyber_console" -> CutCornerShape(topStart = 7.dp, bottomEnd = 7.dp, topEnd = 2.dp, bottomStart = 2.dp)
        "neon_pills" -> RoundedCornerShape(999.dp)
        "glass_dock" -> RoundedCornerShape(8.dp)
        else -> RoundedCornerShape(6.dp)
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

        val depth = if (cfg.topBar3dEnabled) cfg.topBar3dDepthDp.coerceIn(0f, 6f).dp else 0.dp
        val deckTop = when (style) {
            "spaceship" -> Color(0xF01B232E)
            "cyber_console" -> Color(0xF0141824)
            "neon_pills" -> Color(0x880B1018)
            else -> Color(0x33FFFFFF)
        }
        val deckBot = when (style) {
            "spaceship" -> Color(0xF50C1118)
            "cyber_console" -> Color(0xF5090D16)
            "neon_pills" -> Color(0x6606090F)
            else -> Color(0x18FFFFFF)
        }

        // Physical lower 3D lip underneath the console bar
        Box(
            modifier = modifier
                .fillMaxWidth()
                .background(Color(0xFF04070C))
                .padding(bottom = depth)
                .background(Brush.verticalGradient(listOf(deckTop, deckBot)))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = (1.2f * density).coerceAtLeast(1f)
                // Crisp white top specular catch-light bevel
                drawLine(
                    color = Color.White.copy(alpha = 0.24f),
                    start = Offset(0f, stroke * 0.5f),
                    end = Offset(size.width, stroke * 0.5f),
                    strokeWidth = stroke
                )
                // Accent bottom rail ridge
                val railBrush = Brush.horizontalGradient(
                    listOf(primary.copy(alpha = 0.55f), secondary.copy(alpha = 0.85f), primary.copy(alpha = 0.55f))
                )
                if (style == "spaceship" || style == "cyber_console") {
                    drawLine(
                        brush = railBrush,
                        start = Offset(0f, size.height - stroke * 0.6f),
                        end = Offset(size.width, size.height - stroke * 0.6f),
                        strokeWidth = stroke * 1.15f
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 5.dp, vertical = 3.5.dp),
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
        val depthPad = if (cfg.topBar3dEnabled && style != "plain") cfg.topBar3dDepthDp.coerceIn(0f, 6f).dp else 0.dp
        val borderBrush = when (style) {
            "spaceship" -> Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.28f),
                    if (isMoreButton) secondary.copy(alpha = 0.88f) else primary.copy(alpha = 0.65f)
                )
            )
            "cyber_console" -> Brush.linearGradient(
                listOf(primary.copy(alpha = 0.88f), secondary.copy(alpha = 0.72f))
            )
            "neon_pills" -> Brush.horizontalGradient(
                listOf(
                    if (isMoreButton) secondary.copy(alpha = 0.92f) else primary.copy(alpha = 0.82f),
                    secondary.copy(alpha = 0.50f)
                )
            )
            "glass_dock" -> Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.36f), primary.copy(alpha = 0.45f))
            )
            else -> Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
        }
        val bgColor = when (style) {
            "spaceship" -> if (isMoreButton) primary.copy(alpha = 0.24f) else Color(0xFF202A37)
            "cyber_console" -> if (isMoreButton) secondary.copy(alpha = 0.22f) else Color(0xFF141D2D)
            "neon_pills" -> if (isMoreButton) secondary.copy(alpha = 0.22f) else Color(0x88101824)
            "glass_dock" -> Color.White.copy(alpha = 0.14f)
            else -> Color.Transparent
        }
        val iconTint = if (style == "plain") Color.Unspecified else if (isMoreButton) primary else Color(0xFFF1F5F9)

        Box(
            modifier = modifier
                .then(
                    if (cfg.topBar3dEnabled && style != "plain") {
                        Modifier
                            .clip(shape)
                            .background(Color(0xFF05080D))
                            .padding(bottom = depthPad)
                    } else Modifier
                )
                .clip(shape)
                .background(bgColor)
                .border(
                    width = if (style == "neon_pills" || style == "cyber_console") 1.15.dp else 0.9.dp,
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
                modifier = Modifier.size(cfg.topBarIconSizeDp.coerceIn(14f, 28f).dp)
            )
            if (cfg.topBarLedPips && style != "plain") {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 2.dp)
                        .size(width = 11.dp, height = 2.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isMoreButton) secondary else primary.copy(alpha = 0.88f))
                )
            }
        }
    }

    /** Preview-only mini bar used in Studio Designer */
    @Composable
    fun PreviewBar(cfg: StudioDesignConfig, modifier: Modifier = Modifier) {
        val (primary, secondary) = accentColors(cfg)
        val labels = listOf("•••", "↶", "↷", "⊞", "⧉", "📋", "⚙", "🌐")
        val depthPad = if (cfg.topBar3dEnabled && cfg.topBarStyle != "plain") cfg.topBar3dDepthDp.coerceIn(0f, 5f).dp else 0.dp
        Container(cfg = cfg, modifier = modifier.height(cfg.topBarHeightDp.coerceIn(36f, 68f).dp)) {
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
                                .background(Color(0xFF05080D))
                                .padding(bottom = depthPad)
                                .clip(shape)
                                .background(
                                    when (cfg.topBarStyle) {
                                        "spaceship" -> if (isFirst) primary.copy(alpha = 0.24f) else Color(0xFF202A37)
                                        "cyber_console" -> if (isFirst) secondary.copy(alpha = 0.22f) else Color(0xFF141D2D)
                                        "neon_pills" -> if (isFirst) secondary.copy(alpha = 0.22f) else Color(0x88101824)
                                        else -> Color.White.copy(alpha = 0.14f)
                                    }
                                )
                                .border(
                                    width = 0.9.dp,
                                    brush = Brush.verticalGradient(
                                        listOf(Color.White.copy(alpha = 0.26f), primary.copy(alpha = 0.72f))
                                    ),
                                    shape = shape
                                )
                        }
                    Box(modifier = mod, contentAlignment = Alignment.Center) {
                        Text(
                            text = sym,
                            color = if (isFirst && cfg.topBarStyle != "plain") primary else Color.White,
                            fontSize = TextUnit(11f, TextUnitType.Sp)
                        )
                        if (cfg.topBarLedPips && cfg.topBarStyle != "plain") {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 1.5.dp)
                                    .size(width = 9.dp, height = 1.8.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (isFirst) secondary else primary.copy(alpha = 0.85f))
                            )
                        }
                    }
                }
            }
        }
    }
}
