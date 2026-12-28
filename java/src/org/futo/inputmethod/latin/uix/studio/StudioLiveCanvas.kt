package org.futo.inputmethod.latin.uix.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.hypot
import kotlin.math.roundToInt

private data class SnapPort(val x: Float, val y: Float, val dir: String)

private val snapPorts = listOf(
    // Monitor bottom ports (plug exits straight DOWN)
    SnapPort(0.145f, 0.26f, "down"),
    SnapPort(0.32f, 0.26f, "down"),
    SnapPort(0.50f, 0.26f, "down"),
    SnapPort(0.68f, 0.26f, "down"),
    SnapPort(0.855f, 0.26f, "down"),
    // Left outer margin (fans/vents/lights)
    SnapPort(0.048f, 0.41f, "up"),
    SnapPort(0.048f, 0.49f, "down"),
    SnapPort(0.048f, 0.72f, "right"),
    // Right outer margin
    SnapPort(0.952f, 0.41f, "up"),
    SnapPort(0.952f, 0.49f, "down"),
    SnapPort(0.952f, 0.72f, "left"),
    // Left split outer wall (plug exits LEFT)
    SnapPort(0.118f, 0.44f, "left"),
    SnapPort(0.118f, 0.56f, "left"),
    SnapPort(0.118f, 0.70f, "left"),
    SnapPort(0.118f, 0.84f, "left"),
    // Right split outer wall (plug exits RIGHT)
    SnapPort(0.882f, 0.44f, "right"),
    SnapPort(0.882f, 0.56f, "right"),
    SnapPort(0.882f, 0.70f, "right"),
    SnapPort(0.882f, 0.84f, "right"),
    // Center split inner walls
    SnapPort(0.445f, 0.45f, "right"),
    SnapPort(0.445f, 0.65f, "right"),
    SnapPort(0.555f, 0.45f, "left"),
    SnapPort(0.555f, 0.65f, "left")
)

private val liveSwatches = listOf(
    0xFFF59E0B.toInt() to "Warm Amp",
    0xFFFFE4B5.toInt() to "Clear Bulb",
    0xFFEF4444.toInt() to "Ruby Jewel",
    0xFF22C55E.toInt() to "Emerald",
    0xFF22D3EE.toInt() to "Cyber Cyan",
    0xFF38BDF8.toInt() to "Ice Blue",
    0xFFF97316.toInt() to "Amber",
    0xFFA855F7.toInt() to "Violet"
)

/**
 * Interactive touch-to-customize WYSIWYG Live Rig Builder!
 * Tap any fan, vent, amp jewel light, VU meter, vacuum tube, or cable endpoint
 * and drag it directly across an accurate scaled model of your real keyboard.
 */
@Composable
fun StudioLiveRigTab(
    config: StudioDesignConfig,
    onUpdate: (StudioDesignConfig) -> Unit
) {
    // Selection: either a module index OR a cable index (never both)
    var selKind by remember { mutableStateOf("none") } // "none", "mod", "cable"
    var selIdx by remember { mutableStateOf(0) }
    var showSnap by remember { mutableStateOf(true) }
    var canvasPx by remember { mutableStateOf(IntSize(1, 1)) }

    // Drag target captured when finger touches down
    var dragTarget by remember { mutableStateOf("none") } // "mod", "c_start", "c_end"

    val curCfg by rememberUpdatedState(config)
    val curUpdate by rememberUpdatedState(onUpdate)

    fun nearestSnap(nx: Float, ny: Float): SnapPort? {
        if (!showSnap) return null
        var best: SnapPort? = null
        var bestDist = 0.048f
        snapPorts.forEach { sp ->
            val dist = hypot(sp.x - nx, sp.y - ny)
            if (dist < bestDist) {
                bestDist = dist
                best = sp
            }
        }
        return best
    }

    fun addModule(style: String, color: Int, sizeDp: Float = 26f, y: Float = 0.42f) {
        val nextId = "m_${System.currentTimeMillis() % 100000}"
        val nextItem = SideModuleItem(
            id = nextId,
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
        val updated = curCfg.sideModules + nextItem
        selKind = "mod"
        selIdx = updated.size - 1
        curUpdate(curCfg.copy(sideModulesEnabled = true, sideModules = updated))
    }

    fun addCable() {
        val nextItem = CustomCableItem(
            id = "c_${System.currentTimeMillis() % 100000}",
            enabled = true,
            style = "tight_coil",
            startX = 0.145f,
            startY = 0.26f,
            endX = 0.118f,
            endY = 0.56f,
            curveX = -14f,
            curveY = 10f,
            coilCount = 8,
            coilWidthDp = 5.4f,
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
        val updated = curCfg.customCables + nextItem
        selKind = "cable"
        selIdx = updated.size - 1
        curUpdate(curCfg.copy(customCablesEnabled = true, customCablesOverlayMode = true, customCables = updated))
    }

    Text(
        "Live Touch Rig Builder",
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp
    )
    Text(
        "Tap & drag any light, fan, vent, or cable plug dot (Cyan = Start, Amber = End) directly on the keyboard below.",
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    // Full-width accurate interactive WYSIWYG canvas matching StudioDeckOverlay 0..1 coordinates!
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(296.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0A0D12))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
            .onSizeChanged { canvasPx = it }
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    val w = canvasPx.width.coerceAtLeast(1).toFloat()
                    val h = canvasPx.height.coerceAtLeast(1).toFloat()
                    val nx = pos.x / w
                    val ny = pos.y / h
                    // 1. Check cable endpoint dots first
                    if (curCfg.customCablesEnabled) {
                        curCfg.customCables.forEachIndexed { idx, c ->
                            if (c.enabled && (hypot(c.startX - nx, c.startY - ny) < 0.065f || hypot(c.endX - nx, c.endY - ny) < 0.065f)) {
                                selKind = "cable"
                                selIdx = idx
                                return@detectTapGestures
                            }
                        }
                    }
                    // 2. Check side/deck modules (fans, vents, amp lights, VU meters, tubes)
                    if (curCfg.sideModulesEnabled) {
                        curCfg.sideModules.forEachIndexed { idx, m ->
                            if (m.enabled && hypot(m.x - nx, m.y - ny) < 0.085f) {
                                selKind = "mod"
                                selIdx = idx
                                return@detectTapGestures
                            }
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { start ->
                        val w = canvasPx.width.coerceAtLeast(1).toFloat()
                        val h = canvasPx.height.coerceAtLeast(1).toFloat()
                        val nx = start.x / w
                        val ny = start.y / h
                        dragTarget = "none"
                        // Priority 1: currently selected cable endpoints
                        if (curCfg.customCablesEnabled) {
                            curCfg.customCables.forEachIndexed { idx, c ->
                                if (!c.enabled) return@forEachIndexed
                                if (hypot(c.startX - nx, c.startY - ny) < 0.075f) {
                                    selKind = "cable"; selIdx = idx; dragTarget = "c_start"; return@detectDragGestures
                                }
                                if (hypot(c.endX - nx, c.endY - ny) < 0.075f) {
                                    selKind = "cable"; selIdx = idx; dragTarget = "c_end"; return@detectDragGestures
                                }
                            }
                        }
                        // Priority 2: any module center
                        if (curCfg.sideModulesEnabled) {
                            curCfg.sideModules.forEachIndexed { idx, m ->
                                if (m.enabled && hypot(m.x - nx, m.y - ny) < 0.095f) {
                                    selKind = "mod"; selIdx = idx; dragTarget = "mod"; return@detectDragGestures
                                }
                            }
                        }
                    },
                    onDragEnd = { dragTarget = "none" },
                    onDragCancel = { dragTarget = "none" },
                    onDrag = { change, _ ->
                        if (dragTarget == "none") return@detectDragGestures
                        change.consume()
                        val w = canvasPx.width.coerceAtLeast(1).toFloat()
                        val h = canvasPx.height.coerceAtLeast(1).toFloat()
                        val rawX = (change.position.x / w).coerceIn(0.01f, 0.99f)
                        val rawY = (change.position.y / h).coerceIn(0.04f, 0.96f)
                        when (dragTarget) {
                            "mod" -> {
                                val mods = curCfg.sideModules
                                if (selIdx in mods.indices) {
                                    val next = mods.toMutableList()
                                    next[selIdx] = next[selIdx].copy(x = rawX, y = rawY)
                                    curUpdate(curCfg.copy(sideModules = next))
                                }
                            }
                            "c_start" -> {
                                val cables = curCfg.customCables
                                if (selIdx in cables.indices) {
                                    val snap = nearestSnap(rawX, rawY)
                                    val next = cables.toMutableList()
                                    val old = next[selIdx]
                                    next[selIdx] = old.copy(
                                        startX = snap?.x ?: rawX,
                                        startY = snap?.y ?: rawY,
                                        startPlugAngle = snap?.dir ?: old.startPlugAngle
                                    )
                                    curUpdate(curCfg.copy(customCables = next))
                                }
                            }
                            "c_end" -> {
                                val cables = curCfg.customCables
                                if (selIdx in cables.indices) {
                                    val snap = nearestSnap(rawX, rawY)
                                    val next = cables.toMutableList()
                                    val old = next[selIdx]
                                    next[selIdx] = old.copy(
                                        endX = snap?.x ?: rawX,
                                        endY = snap?.y ?: rawY,
                                        endPlugAngle = snap?.dir ?: old.endPlugAngle
                                    )
                                    curUpdate(curCfg.copy(customCables = next))
                                }
                            }
                        }
                    }
                )
            }
    ) {
        // Scaled accurate background model matching real keyboard proportions
        Column(modifier = Modifier.fillMaxSize()) {
            StudioTopBarConsole.PreviewBar(
                cfg = config,
                modifier = Modifier.fillMaxWidth().height(34.dp)
            )
            StudioSuggestionBar.PreviewBar(
                cfg = config,
                modifier = Modifier.fillMaxWidth().height(42.dp)
            )
            // Accurate split keyboard mockup canvas occupying bottom ~74%
            Canvas(modifier = Modifier.fillMaxWidth().weight(1f)) {
                val w = size.width
                val h = size.height
                val sideMargin = w * 0.115f
                val gapHalf = w * 0.055f
                val shellTop = h * 0.14f
                val shellH = h * 0.80f
                val leftW = (w * 0.5f - gapHalf) - sideMargin
                val rightL = w * 0.5f + gapHalf
                val rightW = (w - sideMargin) - rightL
                val lRim = Color(config.splitShellLeftColor)
                val rRim = Color(if (config.splitShellSyncColors) config.splitShellLeftColor else config.splitShellRightColor)
                val keyCol = Color(0xFF1F242E)
                val keyStroke = Color(0xFF475569).copy(alpha = 0.55f)

                // Number row hint across top
                val numW = (leftW - 12f) / 5f
                for (i in 0 until 5) {
                    drawRoundRect(keyCol.copy(alpha = 0.5f), Offset(sideMargin + 4f + i * numW, h * 0.02f), Size(numW - 3f, h * 0.09f), CornerRadius(3f))
                    drawRoundRect(keyCol.copy(alpha = 0.5f), Offset(rightL + 4f + i * numW, h * 0.02f), Size(numW - 3f, h * 0.09f), CornerRadius(3f))
                }

                // Left & Right split shells
                listOf(Triple(sideMargin, leftW, lRim), Triple(rightL, rightW, rRim)).forEach { (sx, sw, rim) ->
                    drawRoundRect(Color(0xFF12161E), Offset(sx, shellTop), Size(sw, shellH), CornerRadius(10f))
                    drawRoundRect(rim.copy(alpha = 0.72f), Offset(sx, shellTop), Size(sw, shellH), CornerRadius(10f), style = Stroke(2.2f))
                    val rowH = (shellH - 22f) / 4f
                    for (r in 0 until 4) {
                        val cols = if (r == 3) 3 else 5
                        val kw = (sw - 14f) / cols
                        val ky = shellTop + 6f + r * (rowH + 3f)
                        for (c in 0 until cols) {
                            drawRoundRect(keyCol, Offset(sx + 7f + c * kw, ky), Size(kw - 4f, rowH - 2f), CornerRadius(4f))
                            drawRoundRect(keyStroke, Offset(sx + 7f + c * kw, ky), Size(kw - 4f, rowH - 2f), CornerRadius(4f), style = Stroke(0.8f))
                        }
                    }
                }
            }
        }

        // Real live StudioDeckOverlay drawn 1-to-1 on top!
        StudioDeckOverlay.FullWidthOverlay(
            cfg = config,
            modifier = Modifier.matchParentSize()
        )

        // Selection handles + Snap port guide dots
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            if (showSnap) {
                snapPorts.forEach { sp ->
                    drawCircle(Color(0xFF38BDF8).copy(alpha = 0.35f), 4.5.dp.toPx(), Offset(sp.x * w, sp.y * h))
                    drawCircle(Color(0xFFE2E8F0).copy(alpha = 0.65f), 2.0.dp.toPx(), Offset(sp.x * w, sp.y * h))
                }
            }
            if (config.sideModulesEnabled) {
                config.sideModules.forEachIndexed { idx, m ->
                    if (!m.enabled) return@forEachIndexed
                    val isSel = selKind == "mod" && selIdx == idx
                    if (isSel) {
                        drawCircle(Color(0xFFFACC15), 22.dp.toPx(), Offset(m.x * w, m.y * h), style = Stroke(2.dp.toPx()))
                    }
                }
            }
            if (config.customCablesEnabled) {
                config.customCables.forEachIndexed { idx, c ->
                    if (!c.enabled) return@forEachIndexed
                    val isSel = selKind == "cable" && selIdx == idx
                    val rStart = if (isSel) 9.dp.toPx() else 6.dp.toPx()
                    val rEnd = if (isSel) 9.dp.toPx() else 6.dp.toPx()
                    drawCircle(Color(0xFF06B6D4).copy(alpha = if (isSel) 0.92f else 0.55f), rStart, Offset(c.startX * w, c.startY * h))
                    drawCircle(Color.White, if (isSel) 3.dp.toPx() else 1.8.dp.toPx(), Offset(c.startX * w, c.startY * h))
                    drawCircle(Color(0xFFF59E0B).copy(alpha = if (isSel) 0.92f else 0.55f), rEnd, Offset(c.endX * w, c.endY * h))
                    drawCircle(Color.White, if (isSel) 3.dp.toPx() else 1.8.dp.toPx(), Offset(c.endX * w, c.endY * h))
                }
            }
        }
    }

    // One-tap Quick-Add strip!
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterChip(
            selected = showSnap,
            onClick = { showSnap = !showSnap },
            label = { Text(if (showSnap) "Snap: ON" else "Snap: OFF", fontSize = 12.sp) }
        )
        OutlinedButton(onClick = { addModule("amp_lamp", 0xFFF59E0B.toInt(), 24f, 0.34f) }) { Text("+ Amp Light", fontSize = 12.sp) }
        OutlinedButton(onClick = { addModule("vu_meter", 0xFFF59E0B.toInt(), 28f, 0.35f) }) { Text("+ VU Meter", fontSize = 12.sp) }
        OutlinedButton(onClick = { addModule("vacuum_tube", 0xFFF97316.toInt(), 26f, 0.38f) }) { Text("+ Tube", fontSize = 12.sp) }
        OutlinedButton(onClick = { addModule("fan", 0xFF22D3EE.toInt(), 28f, 0.44f) }) { Text("+ Fan", fontSize = 12.sp) }
        OutlinedButton(onClick = { addModule("vent", 0xFFF97316.toInt(), 28f, 0.72f) }) { Text("+ Vent", fontSize = 12.sp) }
        OutlinedButton(onClick = { addCable() }) { Text("+ Cable", fontSize = 12.sp) }
    }

    // Smart Context Inspector for whichever item you just tapped!
    if (selKind == "mod" && selIdx in config.sideModules.indices) {
        val m = config.sideModules[selIdx]
        fun patch(fn: (SideModuleItem) -> SideModuleItem) {
            val next = config.sideModules.toMutableList()
            next[selIdx] = fn(m)
            onUpdate(config.copy(sideModules = next))
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Selected Module #${selIdx + 1}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    OutlinedButton(onClick = {
                        val next = config.sideModules.toMutableList().apply { removeAt(selIdx) }
                        selKind = "none"
                        onUpdate(config.copy(sideModules = next))
                    }) { Text("Delete", fontSize = 12.sp) }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudioDeckOverlay.sideModuleOptions.forEach { (id, label) ->
                        FilterChip(selected = m.style == id, onClick = { patch { it.copy(style = id) } }, label = { Text(label, fontSize = 11.sp) })
                    }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    liveSwatches.forEach { (col, name) ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(col))
                                .border(if (m.color == col) 2.5.dp else 1.dp, if (m.color == col) Color.White else Color.Black.copy(alpha = 0.4f), CircleShape)
                                .clickable { patch { it.copy(color = col) } }
                        )
                    }
                }
                Text("Size: ${m.sizeDp.roundToInt()} dp", fontSize = 12.sp)
                Slider(value = m.sizeDp, onValueChange = { v -> patch { it.copy(sizeDp = v) } }, valueRange = 16f..56f)
                Text("Brightness: ${(m.brightness * 100).roundToInt()}%", fontSize = 12.sp)
                Slider(value = m.brightness, onValueChange = { v -> patch { it.copy(brightness = v) } }, valueRange = 0.3f..1.6f)
                Text("Glow: ${(m.glow * 100).roundToInt()}%", fontSize = 12.sp)
                Slider(value = m.glow, onValueChange = { v -> patch { it.copy(glow = v) } }, valueRange = 0f..1f)
            }
        }
    } else if (selKind == "cable" && selIdx in config.customCables.indices) {
        val c = config.customCables[selIdx]
        val sDir = c.startPlugAngle.ifBlank { c.plugAngle }
        val eDir = c.endPlugAngle.ifBlank { c.plugAngle }
        val dirs = listOf("auto" to "Auto", "down" to "Down ↓", "up" to "Up ↑", "right" to "Right →", "left" to "Left ←", "follow" to "Follow")
        fun patch(fn: (CustomCableItem) -> CustomCableItem) {
            val next = config.customCables.toMutableList()
            next[selIdx] = fn(c)
            onUpdate(config.copy(customCables = next))
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Selected Cable #${selIdx + 1}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    OutlinedButton(onClick = {
                        val next = config.customCables.toMutableList().apply { removeAt(selIdx) }
                        selKind = "none"
                        onUpdate(config.copy(customCables = next))
                    }) { Text("Delete", fontSize = 12.sp) }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudioDeckOverlay.cableStyleOptions.forEach { (id, label) ->
                        FilterChip(selected = c.style == id, onClick = { patch { it.copy(style = id) } }, label = { Text(label, fontSize = 11.sp) })
                    }
                }
                Text("Start direction (Cyan dot)", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    dirs.forEach { (id, label) ->
                        FilterChip(selected = sDir == id, onClick = { patch { it.copy(startPlugAngle = id) } }, label = { Text(label, fontSize = 11.sp) })
                    }
                }
                Text("End direction (Amber dot)", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    dirs.forEach { (id, label) ->
                        FilterChip(selected = eDir == id, onClick = { patch { it.copy(endPlugAngle = id) } }, label = { Text(label, fontSize = 11.sp) })
                    }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    liveSwatches.forEach { (col, _) ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(col))
                                .border(if (c.color == col) 2.5.dp else 1.dp, if (c.color == col) Color.White else Color.Black.copy(alpha = 0.4f), CircleShape)
                                .clickable { patch { it.copy(color = col) } }
                        )
                    }
                }
                Text("Sag / Curve: ${c.curveY.roundToInt()} dp", fontSize = 12.sp)
                Slider(value = c.curveY, onValueChange = { v -> patch { it.copy(curveY = v) } }, valueRange = -60f..60f)
                Text("Thickness: ${String.format("%.1f", c.thicknessDp)} dp", fontSize = 12.sp)
                Slider(value = c.thicknessDp, onValueChange = { v -> patch { it.copy(thicknessDp = v) } }, valueRange = 1.5f..8f)
            }
        }
    } else {
        Spacer(Modifier.height(4.dp))
        Text(
            "Tip: tap any glowing Cyan/Amber cable dot or hardware module above to edit it here!",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
