package org.futo.inputmethod.latin.uix.studio

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.draw.drawBehind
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
 * Full customizable 3D top action bar console (transparent, chunky 3D desk switches,
 * recessed hardware console, machined metal toggles, spaceship dock, etc.).
 */
object StudioTopBarConsole {
    val styles: List<Pair<String, String>> = listOf(
        "sculpted_3d" to "Sculpted 3D Keys",
        "desk_switches" to "Desk Switches",
        "recessed_console" to "Recessed Console",
        "metal_toggles" to "Metal Toggles",
        "transparent" to "Transparent Float",
        "spaceship" to "Spaceship Dock",
        "cyber_console" to "Cyber Console",
        "neon_pills" to "Neon Pills",
        "glass_dock" to "Glass Dock",
        "plain" to "Plain Built-In"
    )

    private fun accentColors(cfg: StudioDesignConfig): Pair<Color, Color> {
        val primary = Color(if (cfg.topBarUseDividerColor) cfg.splitDividerColor else cfg.topBarAccentColor)
        val secondary = Color(if (cfg.topBarUseDividerColor) cfg.splitDividerSecondaryColor else cfg.splitShellLeftColor)
        return primary to secondary
    }

    private fun buttonShape(style: String): Shape = when (style) {
        "cyber_console", "metal_toggles" -> CutCornerShape(topStart = 5.dp, bottomEnd = 5.dp)
        "neon_pills" -> RoundedCornerShape(999.dp)
        "desk_switches" -> RoundedCornerShape(8.dp)
        "sculpted_3d" -> RoundedCornerShape(7.dp)
        "recessed_console" -> RoundedCornerShape(5.dp)
        "transparent" -> RoundedCornerShape(6.dp)
        "spaceship" -> RoundedCornerShape(7.dp)
        else -> RoundedCornerShape(8.dp)
    }

    @Composable
    fun Container(
        cfg: StudioDesignConfig,
        modifier: Modifier = Modifier,
        content: @Composable () -> Unit
    ) {
        val style = cfg.topBarStyle
        if (style == "plain") {
            Box(modifier = modifier) { content() }
            return
        }
        val (primary, secondary) = accentColors(cfg)
        val op = cfg.topBarBgOpacity.coerceIn(0f, 1f)
        val bgBrush = when (style) {
            "transparent" -> Brush.verticalGradient(listOf(Color.Black.copy(alpha = op * 0.25f), Color.Black.copy(alpha = op * 0.35f)))
            "recessed_console" -> Brush.verticalGradient(listOf(Color(0xFF0A0D12).copy(alpha = op), Color(0xFF131922).copy(alpha = op)))
            "desk_switches" -> Brush.verticalGradient(listOf(Color(0xFF1D1A18).copy(alpha = op * 0.90f), Color(0xFF110F0E).copy(alpha = op)))
            "sculpted_3d" -> Brush.verticalGradient(listOf(Color(0xFF181E27).copy(alpha = op * 0.85f), Color(0xFF0C1016).copy(alpha = op)))
            "metal_toggles" -> Brush.verticalGradient(listOf(Color(0xFF334155).copy(alpha = op), Color(0xFF1E293B).copy(alpha = op)))
            "cyber_console" -> Brush.verticalGradient(listOf(Color(0xFF080D18).copy(alpha = op), Color(0xFF11192A).copy(alpha = op)))
            "neon_pills" -> Brush.verticalGradient(listOf(Color(0xFF0B0E17).copy(alpha = op * 0.72f), Color(0xFF05070C).copy(alpha = op * 0.90f)))
            "glass_dock" -> Brush.verticalGradient(listOf(Color.White.copy(alpha = op * 0.16f), Color.White.copy(alpha = op * 0.06f)))
            else -> Brush.verticalGradient(listOf(Color(0xFF121821).copy(alpha = op), Color(0xFF0A0E14).copy(alpha = op)))
        }
        val showRail = style != "transparent" && op > 0.10f
        Box(
            modifier = modifier
                .background(bgBrush)
                .drawBehind {
                    if (showRail) {
                        val h = 1.6.dp.toPx()
                        drawLine(
                            brush = Brush.horizontalGradient(listOf(Color.Transparent, primary.copy(alpha = 0.78f), secondary.copy(alpha = 0.78f), Color.Transparent)),
                            start = Offset(0f, size.height - h * 0.5f),
                            end = Offset(size.width, size.height - h * 0.5f),
                            strokeWidth = h
                        )
                    }
                }
                .padding(horizontal = 4.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            content()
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
        val op = cfg.topBarBgOpacity.coerceIn(0f, 1f)
        val depthPad = if (cfg.topBar3dEnabled && style != "plain" && style != "transparent") {
            cfg.topBar3dDepthDp.coerceIn(0f, 6f).dp
        } else 0.dp

        val borderBrush = when (style) {
            "transparent" -> Brush.verticalGradient(listOf(Color.White.copy(alpha = op * 0.25f), primary.copy(alpha = op * 0.35f)))
            "desk_switches", "sculpted_3d" -> Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.36f), if (isMoreButton) secondary.copy(alpha = 0.90f) else primary.copy(alpha = 0.62f))
            )
            "metal_toggles" -> Brush.verticalGradient(listOf(Color(0xFFE2E8F0).copy(alpha = 0.78f), Color(0xFF475569).copy(alpha = 0.90f)))
            "cyber_console" -> Brush.linearGradient(listOf(primary.copy(alpha = 0.88f), secondary.copy(alpha = 0.72f)))
            "neon_pills" -> Brush.horizontalGradient(listOf(if (isMoreButton) secondary.copy(alpha = 0.92f) else primary.copy(alpha = 0.82f), secondary.copy(alpha = 0.50f)))
            "glass_dock" -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.36f), primary.copy(alpha = 0.45f)))
            "recessed_console" -> Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.65f), primary.copy(alpha = 0.48f)))
            else -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.26f), primary.copy(alpha = 0.65f)))
        }
        val bgColor = when (style) {
            "transparent" -> if (isMoreButton) primary.copy(alpha = op * 0.22f) else Color.White.copy(alpha = op * 0.08f)
            "desk_switches" -> if (isMoreButton) primary.copy(alpha = 0.90f) else Color(0xFF2B2623).copy(alpha = maxOf(0.55f, op))
            "sculpted_3d" -> if (isMoreButton) primary.copy(alpha = 0.85f) else Color(0xFF252E3B).copy(alpha = maxOf(0.55f, op))
            "metal_toggles" -> if (isMoreButton) secondary.copy(alpha = 0.85f) else Color(0xFF475569).copy(alpha = maxOf(0.65f, op))
            "recessed_console" -> Color(0xFF141A23).copy(alpha = maxOf(0.55f, op))
            "spaceship" -> if (isMoreButton) primary.copy(alpha = 0.24f) else Color(0xFF202A37).copy(alpha = maxOf(0.45f, op))
            "cyber_console" -> if (isMoreButton) secondary.copy(alpha = 0.22f) else Color(0xFF141D2D).copy(alpha = maxOf(0.45f, op))
            "neon_pills" -> if (isMoreButton) secondary.copy(alpha = 0.22f) else Color(0xFF101824).copy(alpha = maxOf(0.35f, op))
            "glass_dock" -> Color.White.copy(alpha = maxOf(0.08f, op * 0.16f))
            else -> Color.Transparent
        }
        val primaryLum = 0.299f * primary.red + 0.587f * primary.green + 0.114f * primary.blue
        val moreFg = if (primaryLum > 0.58f) Color(0xFF0B0E14) else Color(0xFFF8FAFC)
        val iconTint = if (style == "plain") Color.White else if (isMoreButton && (style == "desk_switches" || style == "sculpted_3d")) moreFg else if (isMoreButton) primary else Color(0xFFF1F5F9)

        Box(
            modifier = modifier
                .then(
                    if (depthPad > 0.dp) {
                        Modifier
                            .clip(shape)
                            .background(Color(0xFF05070B))
                            .padding(bottom = depthPad)
                    } else Modifier
                )
                .clip(shape)
                .background(bgColor)
                .then(
                    if (style != "plain") Modifier.border(
                        width = if (style == "desk_switches" || style == "sculpted_3d" || style == "metal_toggles") 1.15.dp else 0.9.dp,
                        brush = borderBrush,
                        shape = shape
                    ) else Modifier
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
                tint = iconTint,
                modifier = Modifier.size(cfg.topBarIconSizeDp.coerceIn(14f, 28f).dp)
            )
            if (cfg.topBarLedPips && style != "plain" && style != "transparent") {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 2.dp)
                        .size(width = 11.dp, height = 2.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isMoreButton) Color.White.copy(alpha = 0.9f) else primary.copy(alpha = 0.88f))
                )
            }
        }
    }

    /** Preview-only mini bar used in Studio Designer */
    @Composable
    fun PreviewBar(cfg: StudioDesignConfig, modifier: Modifier = Modifier) {
        val (primary, secondary) = accentColors(cfg)
        val labels = listOf("•••", "↶", "↷", "⊞", "⧉", "📋", "⚙", "🌐")
        val depthPad = if (cfg.topBar3dEnabled && cfg.topBarStyle != "plain" && cfg.topBarStyle != "transparent") {
            cfg.topBar3dDepthDp.coerceIn(0f, 5f).dp
        } else 0.dp
        val op = cfg.topBarBgOpacity.coerceIn(0f, 1f)
        Container(cfg = cfg, modifier = modifier.height(cfg.topBarHeightDp.coerceIn(36f, 68f).dp)) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(cfg.topBarKeyGapDp.coerceIn(0f, 10f).dp),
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
                                .then(if (depthPad > 0.dp) Modifier.clip(shape).background(Color(0xFF05070B)).padding(bottom = depthPad) else Modifier)
                                .clip(shape)
                                .background(
                                    when (cfg.topBarStyle) {
                                        "transparent" -> if (isFirst) primary.copy(alpha = op * 0.2f) else Color.White.copy(alpha = op * 0.08f)
                                        "desk_switches" -> if (isFirst) primary else Color(0xFF2B2623)
                                        "sculpted_3d" -> if (isFirst) primary else Color(0xFF252E3B)
                                        "metal_toggles" -> if (isFirst) secondary else Color(0xFF475569)
                                        else -> if (isFirst) primary.copy(alpha = 0.24f) else Color(0xFF202A37)
                                    }
                                )
                                .border(
                                    width = 0.9.dp,
                                    brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.30f), primary.copy(alpha = 0.72f))),
                                    shape = shape
                                )
                        }
                    Box(modifier = mod, contentAlignment = Alignment.Center) {
                        Text(
                            text = sym,
                            color = if (isFirst && (cfg.topBarStyle == "desk_switches" || cfg.topBarStyle == "sculpted_3d")) (if (0.299f * primary.red + 0.587f * primary.green + 0.114f * primary.blue > 0.58f) Color(0xFF0B0E14) else Color(0xFFF8FAFC)) else if (isFirst && cfg.topBarStyle != "plain") primary else Color.White,
                            fontSize = TextUnit(11f, TextUnitType.Sp)
                        )
                        if (cfg.topBarLedPips && cfg.topBarStyle != "plain" && cfg.topBarStyle != "transparent") {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 1.5.dp)
                                    .size(width = 9.dp, height = 1.8.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (isFirst) Color.White else primary.copy(alpha = 0.85f))
                            )
                        }
                    }
                }
            }
        }
    }
}
