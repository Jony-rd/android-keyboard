package org.futo.inputmethod.latin.uix.studio

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class DockTab(val label: String) {
    Layers("Layers"),
    Add("Add"),
    Edit("Edit"),
    Nixie("Nixie"),
    Displays("Displays"),
    Shells("Shells"),
    Spacing("Spacing"),
    Keycaps("Keycaps"),
    Effects("Effects"),
    Arrows("Arrows"),
    Divider("Divider"),
    Photos("Photos"),
    Coding("Coding"),
    Sounds("Sounds"),
    Presets("Presets")
}

private data class WsSnapPort(val x: Float, val y: Float, val dir: String)

private val wsSwatches = listOf(
    0xFFFF6A00.toInt(),
    0xFFF59E0B.toInt(),
    0xFFFFE4B5.toInt(),
    0xFFEF4444.toInt(),
    0xFF22C55E.toInt(),
    0xFF22D3EE.toInt(),
    0xFF38BDF8.toInt(),
    0xFFEC4899.toInt(),
    0xFFA855F7.toInt(),
    0xFFE2E8F0.toInt()
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Unified Blender / Photoshop-style Studio Workspace!
 * - True 1:1 aspect ratio measured directly from the real keyboard via StudioLiveMetrics
 * - Auto side-by-side layout in Landscape + one-tap Rotate button
 * - Pinch/button Zoom (1x..4x) + Pan for pixel-accurate corner/edge placement
 * - Layers outliner with Select, Hide/Show, Lock (so you never accidentally grab a nearby wire!)
 * - Unified Add, Edit (+ fine nudge arrows), Nixie Tube Number Row, Displays, and 3D Shells dock
 */
@Composable
fun StudioWorkspaceScreen(
    config: StudioDesignConfig,
    mediaVersion: Int,
    onUpdate: (StudioDesignConfig) -> Unit,
    onPickCablePhoto: () -> Unit,
    onRemoveCablePhoto: () -> Unit,
    onPickTrackpadPhoto: () -> Unit,
    onRemoveTrackpadPhoto: () -> Unit,
    extraTabContent: @Composable (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var forcedLandscape by remember { mutableStateOf(false) }

    // Restore user's original orientation cleanly when leaving the workspace
    DisposableEffect(activity) {
        onDispose {
            if (forcedLandscape) {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    val snapshot by StudioLiveMetrics.snapshot.collectAsState()

    var dockTab by remember { mutableStateOf(DockTab.Layers) }
    var selKind by remember { mutableStateOf("none") } // "none", "mod", "cable"
    var selIdx by remember { mutableStateOf(0) }
    var toolMode by remember { mutableStateOf("edit") } // "edit" (drag selected only!), "pan"
    var showSnap by remember { mutableStateOf(true) }

    // Viewport zoom & pan
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var stagePx by remember { mutableStateOf(IntSize(1, 1)) }
    var dragTarget by remember { mutableStateOf("none") } // "mod", "c_start", "c_end"

    val curCfg by rememberUpdatedState(config)
    val curUpdate by rememberUpdatedState(onUpdate)

    // Build accurate snap ports from REAL measured split shell bounds if available!
    val dynamicSnapPorts = remember(snapshot) {
        val ls = snapshot.leftShell
        val rs = snapshot.rightShell
        if (ls != null && rs != null) {
            val monY = (snapshot.kbTopFrac + 0.02f).coerceIn(0.18f, 0.34f)
            listOf(
                // Monitor bottom ports
                WsSnapPort(0.15f, monY, "down"),
                WsSnapPort(0.32f, monY, "down"),
                WsSnapPort(0.50f, monY, "down"),
                WsSnapPort(0.68f, monY, "down"),
                WsSnapPort(0.85f, monY, "down"),
                // Left shell outer wall
                WsSnapPort(ls[0], ls[1] + (ls[3] - ls[1]) * 0.20f, "left"),
                WsSnapPort(ls[0], ls[1] + (ls[3] - ls[1]) * 0.50f, "left"),
                WsSnapPort(ls[0], ls[1] + (ls[3] - ls[1]) * 0.80f, "left"),
                // Right shell outer wall
                WsSnapPort(rs[2], rs[1] + (rs[3] - rs[1]) * 0.20f, "right"),
                WsSnapPort(rs[2], rs[1] + (rs[3] - rs[1]) * 0.50f, "right"),
                WsSnapPort(rs[2], rs[1] + (rs[3] - rs[1]) * 0.80f, "right"),
                // Inner split walls
                WsSnapPort(ls[2], ls[1] + (ls[3] - ls[1]) * 0.28f, "right"),
                WsSnapPort(ls[2], ls[1] + (ls[3] - ls[1]) * 0.65f, "right"),
                WsSnapPort(rs[0], rs[1] + (rs[3] - rs[1]) * 0.28f, "left"),
                WsSnapPort(rs[0], rs[1] + (rs[3] - rs[1]) * 0.65f, "left"),
                // Outer frame margins (for fans/vents/lights)
                WsSnapPort((ls[0] * 0.5f).coerceAtLeast(0.03f), ls[1] + (ls[3] - ls[1]) * 0.25f, "up"),
                WsSnapPort((ls[0] * 0.5f).coerceAtLeast(0.03f), ls[1] + (ls[3] - ls[1]) * 0.50f, "right"),
                WsSnapPort((1f - (1f - rs[2]) * 0.5f).coerceAtMost(0.97f), rs[1] + (rs[3] - rs[1]) * 0.25f, "up"),
                WsSnapPort((1f - (1f - rs[2]) * 0.5f).coerceAtMost(0.97f), rs[1] + (rs[3] - rs[1]) * 0.50f, "left")
            )
        } else {
            listOf(
                WsSnapPort(0.15f, 0.25f, "down"), WsSnapPort(0.50f, 0.25f, "down"), WsSnapPort(0.85f, 0.25f, "down"),
                WsSnapPort(0.048f, 0.42f, "up"), WsSnapPort(0.048f, 0.50f, "down"),
                WsSnapPort(0.952f, 0.42f, "up"), WsSnapPort(0.952f, 0.50f, "down"),
                WsSnapPort(0.12f, 0.55f, "left"), WsSnapPort(0.88f, 0.55f, "right"),
                WsSnapPort(0.445f, 0.48f, "right"), WsSnapPort(0.555f, 0.48f, "left")
            )
        }
    }

    fun nearestSnap(nx: Float, ny: Float): WsSnapPort? {
        if (!showSnap) return null
        val tol = (0.045f / zoom.coerceAtLeast(1f)).coerceAtLeast(0.018f)
        var best: WsSnapPort? = null
        var bestD = tol
        dynamicSnapPorts.forEach { sp ->
            val d = hypot(sp.x - nx, sp.y - ny)
            if (d < bestD) { bestD = d; best = sp }
        }
        return best
    }

    fun addModule(style: String, color: Int, sizeDp: Float = 26f, y: Float = 0.42f) {
        val item = SideModuleItem(
            id = "m_${System.currentTimeMillis() % 100000}",
            enabled = true,
            style = style,
            x = if (style == "amp_lamp" || style == "vu_meter" || style == "vacuum_tube") 0.50f else 0.05f,
            y = y,
            sizeDp = sizeDp,
            color = color,
            brightness = 1.15f,
            speed = if (style == "fan" || style == "dual_fan") 0.9f else 0f,
            glow = 0.85f
        )
        val next = curCfg.sideModules + item
        selKind = "mod"
        selIdx = next.size - 1
        dockTab = DockTab.Edit
        curUpdate(curCfg.copy(sideModulesEnabled = true, sideModules = next))
    }

    fun addCable() {
        val item = CustomCableItem(
            id = "c_${System.currentTimeMillis() % 100000}",
            enabled = true,
            style = "tight_coil",
            startX = 0.15f, startY = 0.25f,
            endX = 0.12f, endY = 0.55f,
            curveX = -14f, curveY = 10f,
            coilCount = 8, coilWidthDp = 5.4f,
            thicknessDp = 2.8f,
            plugStyle = "aviator_gx16",
            plugAngle = "auto",
            startPlugAngle = "down",
            endPlugAngle = "left",
            startPlugStyle = "hdmi_latch",
            endPlugStyle = "aviator_gx16",
            color = 0xFF22D3EE.toInt(),
            glow = 0.40f
        )
        val next = curCfg.customCables + item
        selKind = "cable"
        selIdx = next.size - 1
        dockTab = DockTab.Edit
        curUpdate(curCfg.copy(customCablesEnabled = true, customCablesOverlayMode = true, customCables = next))
    }

    // Reusable Canvas Pane
    val canvasPane: @Composable (Modifier) -> Unit = { paneMod ->
        Column(modifier = paneMod, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // Pro Workspace Toolbar
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = toolMode == "edit",
                    onClick = { toolMode = "edit" },
                    label = { Text("Edit", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = toolMode == "pan",
                    onClick = { toolMode = "pan" },
                    label = { Text("Pan", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = showSnap,
                    onClick = { showSnap = !showSnap },
                    label = { Text("Snap", fontSize = 11.sp) }
                )
                OutlinedButton(onClick = { zoom = (zoom - 0.5f).coerceAtLeast(1f); if (zoom <= 1.01f) { panX = 0f; panY = 0f } }) {
                    Text("−", fontSize = 13.sp)
                }
                Text("${(zoom * 100).roundToInt()}%", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                OutlinedButton(onClick = { zoom = (zoom + 0.5f).coerceAtMost(4f) }) {
                    Text("+", fontSize = 13.sp)
                }
                OutlinedButton(onClick = { zoom = 1f; panX = 0f; panY = 0f }) {
                    Text("Fit", fontSize = 11.sp)
                }
                OutlinedButton(onClick = {
                    val next = !forcedLandscape
                    forcedLandscape = next
                    activity?.requestedOrientation = if (next) {
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    } else {
                        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    }
                }) {
                    Text(if (isLandscape) "Portrait" else "Landscape", fontSize = 11.sp)
                }
            }

            // Zoomable & Pannable 1:1 Accurate Stage
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = true)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF05070A))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    .clipToBounds()
                    .pointerInput(Unit) {
                        // Two-finger pinch zoom & pan always work!
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            val newZoom = (zoom * gestureZoom).coerceIn(1f, 4f)
                            zoom = newZoom
                            if (newZoom > 1.01f) {
                                panX += pan.x
                                panY += pan.y
                            } else {
                                panX = 0f
                                panY = 0f
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(snapshot.aspectRatio)
                        .graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            translationX = panX
                            translationY = panY
                            transformOrigin = TransformOrigin.Center
                        }
                        .background(Color(0xFF0D1117))
                        .onSizeChanged { stagePx = it }
                        .pointerInput(toolMode, selKind, selIdx, zoom) {
                            detectTapGestures { pos ->
                                if (toolMode == "pan") return@detectTapGestures
                                val w = stagePx.width.coerceAtLeast(1).toFloat()
                                val h = stagePx.height.coerceAtLeast(1).toFloat()
                                val nx = pos.x / w
                                val ny = pos.y / h
                                val hitTol = (0.06f / zoom.coerceAtLeast(1f)).coerceAtLeast(0.025f)
                                // Check cables first (unlocked only)
                                if (curCfg.customCablesEnabled) {
                                    curCfg.customCables.forEachIndexed { idx, c ->
                                        if (c.enabled && !c.locked && (hypot(c.startX - nx, c.startY - ny) < hitTol || hypot(c.endX - nx, c.endY - ny) < hitTol)) {
                                            selKind = "cable"; selIdx = idx; dockTab = DockTab.Edit
                                            return@detectTapGestures
                                        }
                                    }
                                }
                                // Check modules (unlocked only)
                                if (curCfg.sideModulesEnabled) {
                                    curCfg.sideModules.forEachIndexed { idx, m ->
                                        if (m.enabled && !m.locked && hypot(m.x - nx, m.y - ny) < hitTol * 1.35f) {
                                            selKind = "mod"; selIdx = idx; dockTab = DockTab.Edit
                                            return@detectTapGestures
                                        }
                                    }
                                }
                            }
                        }
                        .pointerInput(toolMode, selKind, selIdx, zoom, showSnap) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    dragTarget = "none"
                                    if (toolMode == "pan") return@detectDragGestures
                                    val w = stagePx.width.coerceAtLeast(1).toFloat()
                                    val h = stagePx.height.coerceAtLeast(1).toFloat()
                                    val nx = start.x / w
                                    val ny = start.y / h
                                    val hitTol = (0.075f / zoom.coerceAtLeast(1f)).coerceAtLeast(0.03f)

                                    // STRICT SELECTION SAFETY: if an item is selected & unlocked, prioritize its handle so nearby wires are NEVER hijacked!
                                    if (selKind == "cable" && selIdx in curCfg.customCables.indices) {
                                        val c = curCfg.customCables[selIdx]
                                        if (c.enabled && !c.locked) {
                                            if (hypot(c.startX - nx, c.startY - ny) < hitTol * 1.3f) { dragTarget = "c_start"; return@detectDragGestures }
                                            if (hypot(c.endX - nx, c.endY - ny) < hitTol * 1.3f) { dragTarget = "c_end"; return@detectDragGestures }
                                        }
                                    }
                                    if (selKind == "bridge" && curCfg.bridgeCableEnabled) {
                                        val bx1 = if (curCfg.bridgeCableCustomAnchors) curCfg.bridgeCableStartX else 0.44f
                                        val by1 = if (curCfg.bridgeCableCustomAnchors) curCfg.bridgeCableStartY else 0.46f
                                        val bx2 = if (curCfg.bridgeCableCustomAnchors) curCfg.bridgeCableEndX else 0.56f
                                        val by2 = if (curCfg.bridgeCableCustomAnchors) curCfg.bridgeCableEndY else 0.46f
                                        if (hypot(bx1 - nx, by1 - ny) < hitTol * 1.4f) { dragTarget = "b_start"; return@detectDragGestures }
                                        if (hypot(bx2 - nx, by2 - ny) < hitTol * 1.4f) { dragTarget = "b_end"; return@detectDragGestures }
                                    }
                                    if (selKind == "mod" && selIdx in curCfg.sideModules.indices) {
                                        val m = curCfg.sideModules[selIdx]
                                        if (m.enabled && !m.locked && hypot(m.x - nx, m.y - ny) < hitTol * 1.6f) {
                                            dragTarget = "mod"; return@detectDragGestures
                                        }
                                    }
                                },
                                onDragEnd = { dragTarget = "none" },
                                onDragCancel = { dragTarget = "none" },
                                onDrag = { change, dragAmt ->
                                    if (toolMode == "pan") {
                                        change.consume()
                                        panX += dragAmt.x * zoom
                                        panY += dragAmt.y * zoom
                                        return@detectDragGestures
                                    }
                                    if (dragTarget == "none") return@detectDragGestures
                                    change.consume()
                                    val w = stagePx.width.coerceAtLeast(1).toFloat()
                                    val h = stagePx.height.coerceAtLeast(1).toFloat()
                                    val rawX = (change.position.x / w).coerceIn(0.01f, 0.99f)
                                    val rawY = (change.position.y / h).coerceIn(0.04f, 0.96f)
                                    when (dragTarget) {
                                        "mod" -> {
                                            val mods = curCfg.sideModules
                                            if (selIdx in mods.indices && !mods[selIdx].locked) {
                                                val next = mods.toMutableList()
                                                next[selIdx] = next[selIdx].copy(x = rawX, y = rawY)
                                                curUpdate(curCfg.copy(sideModules = next))
                                            }
                                        }
                                        "c_start" -> {
                                            val cables = curCfg.customCables
                                            if (selIdx in cables.indices && !cables[selIdx].locked) {
                                                val sp = nearestSnap(rawX, rawY)
                                                val next = cables.toMutableList()
                                                val old = next[selIdx]
                                                next[selIdx] = old.copy(startX = sp?.x ?: rawX, startY = sp?.y ?: rawY, startPlugAngle = sp?.dir ?: old.startPlugAngle)
                                                curUpdate(curCfg.copy(customCables = next))
                                            }
                                        }
                                        "c_end" -> {
                                            val cables = curCfg.customCables
                                            if (selIdx in cables.indices && !cables[selIdx].locked) {
                                                val sp = nearestSnap(rawX, rawY)
                                                val next = cables.toMutableList()
                                                val old = next[selIdx]
                                                next[selIdx] = old.copy(endX = sp?.x ?: rawX, endY = sp?.y ?: rawY, endPlugAngle = sp?.dir ?: old.endPlugAngle)
                                                curUpdate(curCfg.copy(customCables = next))
                                            }
                                        }
                                        "b_start" -> {
                                            val sp = nearestSnap(rawX, rawY)
                                            curUpdate(curCfg.copy(
                                                bridgeCableCustomAnchors = true,
                                                bridgeCableStartX = sp?.x ?: rawX,
                                                bridgeCableStartY = sp?.y ?: rawY,
                                                bridgeCableStartPlugAngle = sp?.dir ?: curCfg.bridgeCableStartPlugAngle
                                            ))
                                        }
                                        "b_end" -> {
                                            val sp = nearestSnap(rawX, rawY)
                                            curUpdate(curCfg.copy(
                                                bridgeCableCustomAnchors = true,
                                                bridgeCableEndX = sp?.x ?: rawX,
                                                bridgeCableEndY = sp?.y ?: rawY,
                                                bridgeCableEndPlugAngle = sp?.dir ?: curCfg.bridgeCableEndPlugAngle
                                            ))
                                        }
                                    }
                                }
                            )
                        }
                ) {
                    // Background: REAL Top Bar + Display Rig + EXACT Measured Keyboard Keys & Shells!
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.fillMaxWidth().weight(snapshot.kbTopFrac.coerceIn(0.18f, 0.34f))) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                StudioTopBarConsole.PreviewBar(cfg = config, modifier = Modifier.fillMaxWidth().weight(0.46f))
                                StudioSuggestionBar.PreviewBar(cfg = config, modifier = Modifier.fillMaxWidth().weight(0.54f))
                            }
                        }
                        Spacer(modifier = Modifier.weight((1f - snapshot.kbTopFrac).coerceIn(0.66f, 0.82f)))
                    }

                    // Exact measured key map & split shells (or clean fallback ratio before first keyboard open)
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val w = size.width
                        val h = size.height
                        val lRim = Color(config.splitShellLeftColor)
                        val rRim = Color(if (config.splitShellSyncColors) config.splitShellLeftColor else config.splitShellRightColor)
                        val nixCol = Color(config.nixieColor)

                        if (snapshot.hasRealMetrics) {
                            snapshot.leftShell?.let { s ->
                                drawRoundRect(Color(0xFF12161E), Offset(s[0] * w - 4f, s[1] * h - 4f), Size((s[2] - s[0]) * w + 8f, (s[3] - s[1]) * h + 8f), CornerRadius(8f))
                                drawRoundRect(lRim.copy(alpha = 0.78f), Offset(s[0] * w - 4f, s[1] * h - 4f), Size((s[2] - s[0]) * w + 8f, (s[3] - s[1]) * h + 8f), CornerRadius(8f), style = Stroke(1.8f))
                            }
                            snapshot.rightShell?.let { s ->
                                drawRoundRect(Color(0xFF12161E), Offset(s[0] * w - 4f, s[1] * h - 4f), Size((s[2] - s[0]) * w + 8f, (s[3] - s[1]) * h + 8f), CornerRadius(8f))
                                drawRoundRect(rRim.copy(alpha = 0.78f), Offset(s[0] * w - 4f, s[1] * h - 4f), Size((s[2] - s[0]) * w + 8f, (s[3] - s[1]) * h + 8f), CornerRadius(8f), style = Stroke(1.8f))
                            }
                            snapshot.keys.forEach { k ->
                                val kl = k.left * w; val kt = k.top * h; val kw = (k.right - k.left) * w; val kh = (k.bottom - k.top) * h
                                if (k.isNumber && config.nixieEnabled) {
                                    // Accurate glowing Nixie tube silhouette over each real number key!
                                    drawRoundRect(nixCol.copy(alpha = 0.22f * config.nixieBaseSpill), Offset(kl - 2f, kt + kh * 0.45f), Size(kw + 4f, kh * 0.72f), CornerRadius(4f))
                                    drawRoundRect(Color(0xFF0A0D12), Offset(kl + 2f, kt - 2f), Size(kw - 4f, kh * 0.96f), CornerRadius(kw * 0.4f))
                                    drawRoundRect(nixCol.copy(alpha = 0.85f), Offset(kl + 2f, kt - 2f), Size(kw - 4f, kh * 0.96f), CornerRadius(kw * 0.4f), style = Stroke(1.4f))
                                    drawCircle(nixCol.copy(alpha = 0.75f), (kw * 0.20f).coerceAtLeast(2f), Offset(kl + kw * 0.5f, kt + kh * 0.42f))
                                } else {
                                    drawRoundRect(Color(0xFF1F242E), Offset(kl + 0.5f, kt + 0.5f), Size((kw - 1f).coerceAtLeast(2f), (kh - 1f).coerceAtLeast(2f)), CornerRadius(3f))
                                    drawRoundRect(Color(0xFF475569).copy(alpha = 0.48f), Offset(kl + 0.5f, kt + 0.5f), Size((kw - 1f).coerceAtLeast(2f), (kh - 1f).coerceAtLeast(2f)), CornerRadius(3f), style = Stroke(0.6f))
                                }
                            }
                        } else {
                            // Clean accurate fallback before keyboard is first opened
                            val top = h * 0.25f
                            val kbH = h - top
                            val numH = kbH * 0.14f
                            val sL = w * 0.12f; val sW = w * 0.32f; val rL = w * 0.56f
                            for (i in 0 until 10) {
                                val nx = if (i < 5) sL + i * (sW / 5f) else rL + (i - 5) * (sW / 5f)
                                val nw = sW / 5f
                                if (config.nixieEnabled) {
                                    drawRoundRect(nixCol.copy(alpha = 0.24f), Offset(nx, top + numH * 0.4f), Size(nw, numH * 0.7f), CornerRadius(4f))
                                    drawRoundRect(nixCol.copy(alpha = 0.85f), Offset(nx + 2f, top + 2f), Size(nw - 4f, numH - 4f), CornerRadius(nw * 0.4f), style = Stroke(1.3f))
                                } else {
                                    drawRoundRect(Color(0xFF1F242E), Offset(nx + 1f, top + 1f), Size(nw - 2f, numH - 2f), CornerRadius(3f))
                                }
                            }
                            val shT = top + numH + kbH * 0.05f; val shH = kbH * 0.76f
                            drawRoundRect(Color(0xFF12161E), Offset(sL, shT), Size(sW, shH), CornerRadius(8f))
                            drawRoundRect(lRim.copy(alpha = 0.75f), Offset(sL, shT), Size(sW, shH), CornerRadius(8f), style = Stroke(1.8f))
                            drawRoundRect(Color(0xFF12161E), Offset(rL, shT), Size(sW, shH), CornerRadius(8f))
                            drawRoundRect(rRim.copy(alpha = 0.75f), Offset(rL, shT), Size(sW, shH), CornerRadius(8f), style = Stroke(1.8f))
                        }
                    }

                    // Live real StudioDeckOverlay drawn 1-to-1!
                    StudioDeckOverlay.FullWidthOverlay(cfg = config, modifier = Modifier.matchParentSize())

                    // Selection handles & Snap port dots (scaled inversely with zoom so handles stay crisp!)
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val w = size.width
                        val h = size.height
                        val inv = 1f / zoom.coerceAtLeast(1f)
                        if (showSnap) {
                            dynamicSnapPorts.forEach { sp ->
                                drawCircle(Color(0xFF38BDF8).copy(alpha = 0.42f), 4.2.dp.toPx() * inv, Offset(sp.x * w, sp.y * h))
                                drawCircle(Color.White.copy(alpha = 0.72f), 1.6.dp.toPx() * inv, Offset(sp.x * w, sp.y * h))
                            }
                        }
                        if (selKind == "mod" && selIdx in config.sideModules.indices) {
                            val m = config.sideModules[selIdx]
                            drawCircle(if (m.locked) Color(0xFF94A3B8) else Color(0xFFFACC15), 19.dp.toPx() * inv, Offset(m.x * w, m.y * h), style = Stroke(2.dp.toPx() * inv))
                        }
                        if (selKind == "cable" && selIdx in config.customCables.indices) {
                            val c = config.customCables[selIdx]
                            val colS = if (c.locked) Color(0xFF94A3B8) else Color(0xFF06B6D4)
                            val colE = if (c.locked) Color(0xFF94A3B8) else Color(0xFFF59E0B)
                            drawCircle(colS, 8.5.dp.toPx() * inv, Offset(c.startX * w, c.startY * h))
                            drawCircle(Color.White, 2.8.dp.toPx() * inv, Offset(c.startX * w, c.startY * h))
                            drawCircle(colE, 8.5.dp.toPx() * inv, Offset(c.endX * w, c.endY * h))
                            drawCircle(Color.White, 2.8.dp.toPx() * inv, Offset(c.endX * w, c.endY * h))
                        }
                        if (selKind == "bridge") {
                            val bx1 = if (config.bridgeCableCustomAnchors) config.bridgeCableStartX else 0.44f
                            val by1 = if (config.bridgeCableCustomAnchors) config.bridgeCableStartY else 0.46f
                            val bx2 = if (config.bridgeCableCustomAnchors) config.bridgeCableEndX else 0.56f
                            val by2 = if (config.bridgeCableCustomAnchors) config.bridgeCableEndY else 0.46f
                            drawLine(Color(0xFF22D3EE).copy(alpha = 0.65f), Offset(bx1 * w, by1 * h), Offset(bx2 * w, by2 * h), strokeWidth = 2.dp.toPx() * inv)
                            drawCircle(Color(0xFF06B6D4), 8.5.dp.toPx() * inv, Offset(bx1 * w, by1 * h))
                            drawCircle(Color.White, 2.8.dp.toPx() * inv, Offset(bx1 * w, by1 * h))
                            drawCircle(Color(0xFFF59E0B), 8.5.dp.toPx() * inv, Offset(bx2 * w, by2 * h))
                            drawCircle(Color.White, 2.8.dp.toPx() * inv, Offset(bx2 * w, by2 * h))
                        }
                    }
                }
            }

            if (!snapshot.hasRealMetrics) {
                Text(
                    "Open your keyboard once after updating to lock in exact 1:1 key & shell positions!",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    // Reusable Dock Inspector Pane
    val dockPane: @Composable (Modifier) -> Unit = { dMod ->
        Column(modifier = dMod, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                DockTab.entries.forEach { t ->
                    FilterChip(
                        selected = dockTab == t,
                        onClick = { dockTab = t },
                        label = { Text(t.label, fontSize = 12.sp, maxLines = 1) }
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = true).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (dockTab) {
                    DockTab.Layers -> {
                        Text("Tap a layer to select it (never accidentally grab a nearby wire!)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        // First-class Center Bridge Cable layer!
                        run {
                            val isSel = selKind == "bridge"
                            val bCol = Color(if (config.bridgeCableUseAccent) config.splitShellLeftColor else config.bridgeCableColor)
                            Surface(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                                    selKind = "bridge"; dockTab = DockTab.Edit
                                },
                                color = if (isSel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f)
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(Modifier.size(12.dp).clip(CircleShape).background(bCol))
                                    Text("Center Bridge Cable (${config.bridgeCableStyle})", fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text(if (config.bridgeCableEnabled) "ON" else "OFF", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable {
                                        onUpdate(config.copy(bridgeCableEnabled = !config.bridgeCableEnabled))
                                    })
                                }
                            }
                        }
                        config.sideModules.forEachIndexed { idx, m ->
                            val isSel = selKind == "mod" && selIdx == idx
                            val label = StudioDeckOverlay.sideModuleOptions.firstOrNull { it.first == m.style }?.second ?: m.style
                            Surface(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                                    selKind = "mod"; selIdx = idx; dockTab = DockTab.Edit
                                },
                                color = if (isSel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(Modifier.size(12.dp).clip(CircleShape).background(Color(m.color)))
                                    Text("${idx + 1}. $label", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text(if (m.enabled) "ON" else "OFF", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable {
                                        val next = config.sideModules.toMutableList(); next[idx] = m.copy(enabled = !m.enabled); onUpdate(config.copy(sideModules = next))
                                    })
                                    Text(if (m.locked) "🔒" else "🔓", fontSize = 12.sp, modifier = Modifier.clickable {
                                        val next = config.sideModules.toMutableList(); next[idx] = m.copy(locked = !m.locked); onUpdate(config.copy(sideModules = next))
                                    })
                                }
                            }
                        }
                        config.customCables.forEachIndexed { idx, c ->
                            val isSel = selKind == "cable" && selIdx == idx
                            val label = StudioDeckOverlay.cableStyleOptions.firstOrNull { it.first == c.style }?.second ?: c.style
                            Surface(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                                    selKind = "cable"; selIdx = idx; dockTab = DockTab.Edit
                                },
                                color = if (isSel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(Modifier.size(12.dp).clip(CircleShape).background(Color(c.color)))
                                    Text("Cable ${idx + 1}: $label", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text(if (c.enabled) "ON" else "OFF", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable {
                                        val next = config.customCables.toMutableList(); next[idx] = c.copy(enabled = !c.enabled); onUpdate(config.copy(customCables = next))
                                    })
                                    Text(if (c.locked) "🔒" else "🔓", fontSize = 12.sp, modifier = Modifier.clickable {
                                        val next = config.customCables.toMutableList(); next[idx] = c.copy(locked = !c.locked); onUpdate(config.copy(customCables = next))
                                    })
                                }
                            }
                        }
                    }

                    DockTab.Add -> {
                        Text("Add Lights, Hardware & Cables", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        StudioDeckOverlay.sideModuleOptions.chunked(2).forEach { pair ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                pair.forEach { (id, label) ->
                                    val defCol = when (id) {
                                        "amp_lamp", "vu_meter", "desk_clock", "campfire_lamp" -> 0xFFF59E0B.toInt()
                                        "vacuum_tube", "nixie_wpm", "rotary_knob" -> 0xFFFF6A00.toInt()
                                        "led_ladder", "oscilloscope" -> 0xFF22C55E.toInt()
                                        "cassette_reel" -> 0xFFFB923C.toInt()
                                        "fan", "dual_fan", "usb_hub", "oled_meter" -> 0xFF22D3EE.toInt()
                                        else -> 0xFFF97316.toInt()
                                    }
                                    OutlinedButton(onClick = { addModule(id, defCol) }, modifier = Modifier.weight(1f)) {
                                        Text("+ $label", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                        Button(onClick = { addCable() }, modifier = Modifier.fillMaxWidth()) {
                            Text("+ Add Custom Cable", fontSize = 12.sp)
                        }
                    }

                    DockTab.Edit -> {
                        if (selKind == "mod" && selIdx in config.sideModules.indices) {
                            val m = config.sideModules[selIdx]
                            fun patch(fn: (SideModuleItem) -> SideModuleItem) {
                                val next = config.sideModules.toMutableList(); next[selIdx] = fn(m); onUpdate(config.copy(sideModules = next))
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Module #${selIdx + 1}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = {
                                        val dup = m.copy(id = "m_${System.currentTimeMillis() % 100000}", x = (1f - m.x).coerceIn(0.02f, 0.98f), locked = false)
                                        val next = config.sideModules + dup; selIdx = next.size - 1; onUpdate(config.copy(sideModules = next))
                                    }) { Text("Mirror", fontSize = 11.sp) }
                                    OutlinedButton(onClick = { patch { it.copy(locked = !it.locked) } }) { Text(if (m.locked) "Unlock" else "Lock", fontSize = 11.sp) }
                                    OutlinedButton(onClick = {
                                        val next = config.sideModules.toMutableList().apply { removeAt(selIdx) }
                                        selKind = "none"; onUpdate(config.copy(sideModules = next))
                                    }) { Text("Del", fontSize = 11.sp) }
                                }
                            }
                            // Fine nudge D-pad for pixel-accurate corner placement!
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                OutlinedButton(onClick = { patch { it.copy(x = (it.x - 0.005f).coerceIn(0.01f, 0.99f)) } }, modifier = Modifier.weight(1f)) { Text("←", fontSize = 13.sp) }
                                OutlinedButton(onClick = { patch { it.copy(y = (it.y - 0.005f).coerceIn(0.04f, 0.96f)) } }, modifier = Modifier.weight(1f)) { Text("↑", fontSize = 13.sp) }
                                OutlinedButton(onClick = { patch { it.copy(y = (it.y + 0.005f).coerceIn(0.04f, 0.96f)) } }, modifier = Modifier.weight(1f)) { Text("↓", fontSize = 13.sp) }
                                OutlinedButton(onClick = { patch { it.copy(x = (it.x + 0.005f).coerceIn(0.01f, 0.99f)) } }, modifier = Modifier.weight(1f)) { Text("→", fontSize = 13.sp) }
                            }
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                StudioDeckOverlay.sideModuleOptions.forEach { (id, label) ->
                                    FilterChip(selected = m.style == id, onClick = { patch { it.copy(style = id) } }, label = { Text(label, fontSize = 11.sp) })
                                }
                            }
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                wsSwatches.forEach { col ->
                                    Box(Modifier.size(26.dp).clip(CircleShape).background(Color(col)).border(if (m.color == col) 2.5.dp else 1.dp, if (m.color == col) Color.White else Color.Black.copy(alpha = 0.4f), CircleShape).clickable { patch { it.copy(color = col) } })
                                }
                            }
                            Text("Size: ${m.sizeDp.roundToInt()} dp", fontSize = 11.sp)
                            Slider(value = m.sizeDp, onValueChange = { v -> patch { it.copy(sizeDp = v) } }, valueRange = 16f..56f)
                            Text("Brightness: ${(m.brightness * 100).roundToInt()}%", fontSize = 11.sp)
                            Slider(value = m.brightness, onValueChange = { v -> patch { it.copy(brightness = v) } }, valueRange = 0.3f..1.6f)
                            Text("Glow: ${(m.glow * 100).roundToInt()}%", fontSize = 11.sp)
                            Slider(value = m.glow, onValueChange = { v -> patch { it.copy(glow = v) } }, valueRange = 0f..1f)
                            if (m.style == "fan" || m.style == "dual_fan") {
                                Text("Fan spin speed: ${String.format("%.1f", m.speed)}x", fontSize = 11.sp)
                                Slider(value = m.speed, onValueChange = { v -> patch { it.copy(speed = v) } }, valueRange = 0f..2f)
                                Text("Fan LED mode", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    StudioDeckOverlay.fanModeOptions.forEach { (id, lbl) ->
                                        FilterChip(selected = config.sideFanMode == id, onClick = { onUpdate(config.copy(sideFanMode = id)) }, label = { Text(lbl, fontSize = 10.sp) })
                                    }
                                }
                            }
                        } else if (selKind == "cable" && selIdx in config.customCables.indices) {
                            val c = config.customCables[selIdx]
                            val sDir = c.startPlugAngle.ifBlank { c.plugAngle }
                            val eDir = c.endPlugAngle.ifBlank { c.plugAngle }
                            val sPlug = c.startPlugStyle.ifBlank { c.plugStyle }
                            val ePlug = c.endPlugStyle.ifBlank { c.plugStyle }
                            val dirs = listOf("auto" to "Auto", "down" to "↓", "up" to "↑", "right" to "→", "left" to "←", "follow" to "Wire")
                            fun patch(fn: (CustomCableItem) -> CustomCableItem) {
                                val next = config.customCables.toMutableList(); next[selIdx] = fn(c); onUpdate(config.copy(customCables = next))
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Cable #${selIdx + 1}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = {
                                        val flipAngle = { a: String -> when (a) { "left" -> "right"; "right" -> "left"; else -> a } }
                                        val dup = c.copy(
                                            id = "c_${System.currentTimeMillis() % 100000}",
                                            startX = (1f - c.startX).coerceIn(0.01f, 0.99f),
                                            endX = (1f - c.endX).coerceIn(0.01f, 0.99f),
                                            curveX = -c.curveX,
                                            startPlugAngle = flipAngle(c.startPlugAngle),
                                            endPlugAngle = flipAngle(c.endPlugAngle),
                                            locked = false
                                        )
                                        val next = config.customCables + dup; selIdx = next.size - 1; onUpdate(config.copy(customCables = next))
                                    }) { Text("Mirror", fontSize = 11.sp) }
                                    OutlinedButton(onClick = { patch { it.copy(locked = !it.locked) } }) { Text(if (c.locked) "Unlock" else "Lock", fontSize = 11.sp) }
                                    OutlinedButton(onClick = {
                                        val next = config.customCables.toMutableList().apply { removeAt(selIdx) }
                                        selKind = "none"; onUpdate(config.copy(customCables = next))
                                    }) { Text("Del", fontSize = 11.sp) }
                                }
                            }
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                StudioDeckOverlay.cableStyleOptions.forEach { (id, label) ->
                                    FilterChip(selected = c.style == id, onClick = { patch { it.copy(style = id) } }, label = { Text(label, fontSize = 11.sp) })
                                }
                            }
                            Text("Start plug (Cyan dot)", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                dirs.forEach { (id, lbl) -> FilterChip(selected = sDir == id, onClick = { patch { it.copy(startPlugAngle = id) } }, label = { Text(lbl, fontSize = 11.sp) }) }
                            }
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                StudioDeckOverlay.plugStyleOptions.forEach { (id, lbl) -> FilterChip(selected = sPlug == id, onClick = { patch { it.copy(startPlugStyle = id) } }, label = { Text(lbl, fontSize = 10.sp) }) }
                            }
                            Text("End plug (Amber dot)", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                dirs.forEach { (id, lbl) -> FilterChip(selected = eDir == id, onClick = { patch { it.copy(endPlugAngle = id) } }, label = { Text(lbl, fontSize = 11.sp) }) }
                            }
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                StudioDeckOverlay.plugStyleOptions.forEach { (id, lbl) -> FilterChip(selected = ePlug == id, onClick = { patch { it.copy(endPlugStyle = id) } }, label = { Text(lbl, fontSize = 10.sp) }) }
                            }
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                wsSwatches.forEach { col ->
                                    Box(Modifier.size(26.dp).clip(CircleShape).background(Color(col)).border(if (c.color == col) 2.5.dp else 1.dp, if (c.color == col) Color.White else Color.Black.copy(alpha = 0.4f), CircleShape).clickable { patch { it.copy(color = col) } })
                                }
                            }
                            Text("Curve X: ${c.curveX.roundToInt()} dp", fontSize = 11.sp)
                            Slider(value = c.curveX, onValueChange = { v -> patch { it.copy(curveX = v) } }, valueRange = -80f..80f)
                            Text("Curve Y: ${c.curveY.roundToInt()} dp", fontSize = 11.sp)
                            Slider(value = c.curveY, onValueChange = { v -> patch { it.copy(curveY = v) } }, valueRange = -80f..80f)
                            Text("Thickness: ${String.format("%.1f", c.thicknessDp)} dp", fontSize = 11.sp)
                            Slider(value = c.thicknessDp, onValueChange = { v -> patch { it.copy(thicknessDp = v) } }, valueRange = 1.5f..8f)
                            Text("Coil loop count: ${c.coilCount}", fontSize = 11.sp)
                            Slider(value = c.coilCount.toFloat(), onValueChange = { v -> patch { it.copy(coilCount = v.roundToInt().coerceIn(4, 22)) } }, valueRange = 4f..22f)
                            Text("Coil loop width: ${String.format("%.1f", c.coilWidthDp)} dp", fontSize = 11.sp)
                            Slider(value = c.coilWidthDp, onValueChange = { v -> patch { it.copy(coilWidthDp = v) } }, valueRange = 3f..16f)
                            Text("Glow: ${(c.glow * 100).roundToInt()}%", fontSize = 11.sp)
                            Slider(value = c.glow, onValueChange = { v -> patch { it.copy(glow = v) } }, valueRange = 0f..1f)
                            Text("Fine nudge Start (Cyan) / End (Amber)", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                OutlinedButton(onClick = { patch { it.copy(startX = (it.startX - 0.005f).coerceIn(0.01f, 0.99f)) } }, modifier = Modifier.weight(1f)) { Text("S←", fontSize = 10.sp) }
                                OutlinedButton(onClick = { patch { it.copy(startY = (it.startY - 0.005f).coerceIn(0.04f, 0.96f)) } }, modifier = Modifier.weight(1f)) { Text("S↑", fontSize = 10.sp) }
                                OutlinedButton(onClick = { patch { it.copy(startY = (it.startY + 0.005f).coerceIn(0.04f, 0.96f)) } }, modifier = Modifier.weight(1f)) { Text("S↓", fontSize = 10.sp) }
                                OutlinedButton(onClick = { patch { it.copy(startX = (it.startX + 0.005f).coerceIn(0.01f, 0.99f)) } }, modifier = Modifier.weight(1f)) { Text("S→", fontSize = 10.sp) }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                OutlinedButton(onClick = { patch { it.copy(endX = (it.endX - 0.005f).coerceIn(0.01f, 0.99f)) } }, modifier = Modifier.weight(1f)) { Text("E←", fontSize = 10.sp) }
                                OutlinedButton(onClick = { patch { it.copy(endY = (it.endY - 0.005f).coerceIn(0.04f, 0.96f)) } }, modifier = Modifier.weight(1f)) { Text("E↑", fontSize = 10.sp) }
                                OutlinedButton(onClick = { patch { it.copy(endY = (it.endY + 0.005f).coerceIn(0.04f, 0.96f)) } }, modifier = Modifier.weight(1f)) { Text("E↓", fontSize = 10.sp) }
                                OutlinedButton(onClick = { patch { it.copy(endX = (it.endX + 0.005f).coerceIn(0.01f, 0.99f)) } }, modifier = Modifier.weight(1f)) { Text("E→", fontSize = 10.sp) }
                            }
                        } else if (selKind == "bridge") {
                            val bridgeStyles = listOf(
                                "top_arc" to "Top Arc",
                                "coiled_aviator" to "Coiled Aviator",
                                "braided_dual" to "Braided Dual",
                                "helical_dna" to "Helical DNA",
                                "trrs_armored" to "TRRS Armored",
                                "fiber_optic" to "Fiber Optic",
                                "ribbon_ide" to "IDE Ribbon",
                                "usb_c_braid" to "USB-C Braid",
                                "twin_copper" to "Twin Copper",
                                "chain_links" to "Chain Links",
                                "plasma_conduit" to "Plasma Conduit",
                                "zip_tied_loom" to "Zip-Tied Loom",
                                "bungee_loop" to "Bungee Loop",
                                "neon_tube" to "Neon Tube",
                                "s_curve" to "S-Curve",
                                "cyber_ribbon" to "Cyber Ribbon",
                                "spacebar_bridge" to "Spacebar Bridge",
                                "none" to "Hidden"
                            )
                            val dirs = listOf("auto" to "Auto", "right" to "→", "left" to "←", "down" to "↓", "up" to "↑", "follow" to "Wire")
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Center Bridge Cable", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Switch(checked = config.bridgeCableEnabled, onCheckedChange = { onUpdate(config.copy(bridgeCableEnabled = it)) })
                            }
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                bridgeStyles.forEach { (id, lbl) ->
                                    FilterChip(selected = config.bridgeCableStyle == id, onClick = { onUpdate(config.copy(bridgeCableStyle = id)) }, label = { Text(lbl, fontSize = 10.sp) })
                                }
                            }
                            Text("Start plug (Left / Cyan dot)", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                dirs.forEach { (id, lbl) -> FilterChip(selected = config.bridgeCableStartPlugAngle == id, onClick = { onUpdate(config.copy(bridgeCableStartPlugAngle = id)) }, label = { Text(lbl, fontSize = 11.sp) }) }
                            }
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                StudioDeckOverlay.plugStyleOptions.forEach { (id, lbl) -> FilterChip(selected = config.bridgeCableStartPlugStyle == id, onClick = { onUpdate(config.copy(bridgeCableStartPlugStyle = id)) }, label = { Text(lbl, fontSize = 10.sp) }) }
                            }
                            Text("End plug (Right / Amber dot)", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                dirs.forEach { (id, lbl) -> FilterChip(selected = config.bridgeCableEndPlugAngle == id, onClick = { onUpdate(config.copy(bridgeCableEndPlugAngle = id)) }, label = { Text(lbl, fontSize = 11.sp) }) }
                            }
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                StudioDeckOverlay.plugStyleOptions.forEach { (id, lbl) -> FilterChip(selected = config.bridgeCableEndPlugStyle == id, onClick = { onUpdate(config.copy(bridgeCableEndPlugStyle = id)) }, label = { Text(lbl, fontSize = 10.sp) }) }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(selected = config.bridgeCableLayer == "front", onClick = { onUpdate(config.copy(bridgeCableLayer = "front")) }, label = { Text("In Front", fontSize = 11.sp) })
                                FilterChip(selected = config.bridgeCableLayer == "behind_keys", onClick = { onUpdate(config.copy(bridgeCableLayer = "behind_keys")) }, label = { Text("Behind Keys", fontSize = 11.sp) })
                                OutlinedButton(onClick = { onUpdate(config.copy(bridgeCableCustomAnchors = false, bridgeCableStartPlugAngle = "right", bridgeCableEndPlugAngle = "left")) }) { Text("Snap Gap", fontSize = 10.sp) }
                            }
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                wsSwatches.forEach { col ->
                                    Box(Modifier.size(26.dp).clip(CircleShape).background(Color(col)).border(if (!config.bridgeCableUseAccent && config.bridgeCableColor == col) 2.5.dp else 1.dp, if (!config.bridgeCableUseAccent && config.bridgeCableColor == col) Color.White else Color.Black.copy(alpha = 0.4f), CircleShape).clickable { onUpdate(config.copy(bridgeCableUseAccent = false, bridgeCableColor = col)) })
                                }
                            }
                            Text("Coil loop count: ${config.bridgeCableCoilCount.roundToInt()}", fontSize = 11.sp)
                            Slider(value = config.bridgeCableCoilCount, onValueChange = { onUpdate(config.copy(bridgeCableCoilCount = it)) }, valueRange = 2f..32f)
                            Text("Coil loop width: ${String.format("%.1f", config.bridgeCableCoilWidthDp)} dp", fontSize = 11.sp)
                            Slider(value = config.bridgeCableCoilWidthDp, onValueChange = { onUpdate(config.copy(bridgeCableCoilWidthDp = it)) }, valueRange = 2f..24f)
                            Text("Thickness: ${String.format("%.1f", config.bridgeCableThicknessDp)} dp", fontSize = 11.sp)
                            Slider(value = config.bridgeCableThicknessDp, onValueChange = { onUpdate(config.copy(bridgeCableThicknessDp = it)) }, valueRange = 1.5f..18f)
                            Text("Plug scale: ${(config.bridgeCablePlugScale * 100).roundToInt()}%", fontSize = 11.sp)
                            Slider(value = config.bridgeCablePlugScale, onValueChange = { onUpdate(config.copy(bridgeCablePlugScale = it)) }, valueRange = 0f..2.2f)
                            Text("Vertical position in gap: ${(config.bridgeCablePosition * 100).roundToInt()}%", fontSize = 11.sp)
                            Slider(value = config.bridgeCablePosition, onValueChange = { onUpdate(config.copy(bridgeCablePosition = it, bridgeCableCustomAnchors = false)) }, valueRange = 0f..1f)
                            Text("Sag / Arch: ${String.format("%.2f", config.bridgeCableSag)}", fontSize = 11.sp)
                            Slider(value = config.bridgeCableSag, onValueChange = { onUpdate(config.copy(bridgeCableSag = it)) }, valueRange = -2f..2f)
                            Text("Curve X: ${config.bridgeCableCurveX.roundToInt()} dp", fontSize = 11.sp)
                            Slider(value = config.bridgeCableCurveX, onValueChange = { onUpdate(config.copy(bridgeCableCurveX = it)) }, valueRange = -120f..120f)
                            Text("Curve Y: ${config.bridgeCableCurveY.roundToInt()} dp", fontSize = 11.sp)
                            Slider(value = config.bridgeCableCurveY, onValueChange = { onUpdate(config.copy(bridgeCableCurveY = it)) }, valueRange = -120f..120f)
                            Text("Glow: ${(config.bridgeCableGlow * 100).roundToInt()}%", fontSize = 11.sp)
                            Slider(value = config.bridgeCableGlow, onValueChange = { onUpdate(config.copy(bridgeCableGlow = it)) }, valueRange = 0f..1.4f)
                        } else {
                            Text("Pick any item from Layers or tap it on the canvas to edit it here.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    DockTab.Nixie -> {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Nixie Tube Number Row (1..0)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Switch(checked = config.nixieEnabled, onCheckedChange = { onUpdate(config.copy(nixieEnabled = it)) })
                        }
                        if (config.nixieEnabled) {
                            Text("9 glass tube styles (slim 2.5dp split bases!)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            StudioNixieRowRenderer.styles.chunked(2).forEach { pair ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    pair.forEach { (id, label) ->
                                        FilterChip(
                                            selected = config.nixieStyle == id,
                                            onClick = { onUpdate(config.copy(nixieStyle = id)) },
                                            label = { Text(label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Show wood / metal base bar", fontSize = 12.sp)
                                Switch(checked = config.nixieShowBase, onCheckedChange = { onUpdate(config.copy(nixieShowBase = it)) })
                            }
                            Text("Filament Color", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                wsSwatches.forEach { col ->
                                    Box(Modifier.size(26.dp).clip(CircleShape).background(Color(col)).border(if (config.nixieColor == col) 2.5.dp else 1.dp, if (config.nixieColor == col) Color.White else Color.Black.copy(alpha = 0.4f), CircleShape).clickable { onUpdate(config.copy(nixieColor = col)) })
                                }
                            }
                            Text("Tube size: ${(config.nixieScale * 100).roundToInt()}%", fontSize = 11.sp)
                            Slider(value = config.nixieScale, onValueChange = { onUpdate(config.copy(nixieScale = it)) }, valueRange = 0.65f..1.55f)
                            Text("Tube height (vertical): ${(config.nixieHeightScale * 100).roundToInt()}%", fontSize = 11.sp)
                            Slider(value = config.nixieHeightScale, onValueChange = { onUpdate(config.copy(nixieHeightScale = it)) }, valueRange = 0.50f..1.35f)
                            Text("Vertical nudge (Y): ${config.nixieOffsetYDp.roundToInt()} dp", fontSize = 11.sp)
                            Slider(value = config.nixieOffsetYDp, onValueChange = { onUpdate(config.copy(nixieOffsetYDp = it)) }, valueRange = -20f..20f)
                            Text("Spacing width: ${(config.nixieSpacingScale * 100).roundToInt()}%", fontSize = 11.sp)
                            Slider(value = config.nixieSpacingScale, onValueChange = { onUpdate(config.copy(nixieSpacingScale = it)) }, valueRange = 0.80f..1.20f)
                            Text("Brightness: ${(config.nixieBrightness * 100).roundToInt()}%", fontSize = 11.sp)
                            Slider(value = config.nixieBrightness, onValueChange = { onUpdate(config.copy(nixieBrightness = it)) }, valueRange = 0.4f..1.6f)
                            Text("Glow: ${(config.nixieGlow * 100).roundToInt()}%", fontSize = 11.sp)
                            Slider(value = config.nixieGlow, onValueChange = { onUpdate(config.copy(nixieGlow = it)) }, valueRange = 0f..1f)
                            Text("Warm light spill onto base: ${(config.nixieBaseSpill * 100).roundToInt()}%", fontSize = 11.sp)
                            Slider(value = config.nixieBaseSpill, onValueChange = { onUpdate(config.copy(nixieBaseSpill = it)) }, valueRange = 0f..1f)
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Lights react to typing speed", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                Text("Amp lights, VU needle, tubes & Nixies glow hotter as you type!", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = config.lightsReactToTyping, onCheckedChange = { onUpdate(config.copy(lightsReactToTyping = it)) })
                        }
                        if (config.lightsReactToTyping) {
                            Text("Reactive strength: ${(config.lightsReactiveStrength * 100).roundToInt()}%", fontSize = 11.sp)
                            Slider(value = config.lightsReactiveStrength, onValueChange = { onUpdate(config.copy(lightsReactiveStrength = it)) }, valueRange = 0f..1.2f)
                            OutlinedButton(onClick = { StudioReactiveBus.pushEnergy(1f) }) { Text("Test Glow Pulse", fontSize = 11.sp) }
                        }
                    }

                    DockTab.Displays -> {
                        StudioTopBarDockHost(config = config, onUpdate = onUpdate)
                    }

                    DockTab.Shells -> {
                        StudioCyberdeckDockHost(
                            config = config,
                            mediaVersion = mediaVersion,
                            onUpdate = onUpdate,
                            onPickCablePhoto = onPickCablePhoto,
                            onRemoveCablePhoto = onRemoveCablePhoto,
                            onPickTrackpadPhoto = onPickTrackpadPhoto,
                            onRemoveTrackpadPhoto = onRemoveTrackpadPhoto
                        )
                    }

                    DockTab.Spacing,
                    DockTab.Keycaps,
                    DockTab.Effects,
                    DockTab.Arrows,
                    DockTab.Divider,
                    DockTab.Photos,
                    DockTab.Coding,
                    DockTab.Sounds,
                    DockTab.Presets -> {
                        extraTabContent(dockTab.name)
                    }
                }
            }
        }
    }

    // Adaptive Layout: Side-by-side Blender/Photoshop workspace in Landscape, Stacked in Portrait!
    if (isLandscape) {
        Row(
            modifier = modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            canvasPane(Modifier.weight(0.62f).fillMaxHeight())
            dockPane(Modifier.weight(0.38f).fillMaxHeight())
        }
    } else {
        Column(
            modifier = modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            canvasPane(Modifier.fillMaxWidth().weight(0.50f))
            dockPane(Modifier.fillMaxWidth().weight(0.50f))
        }
    }
}
