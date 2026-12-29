package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.view.View
import org.futo.inputmethod.keyboard.Key
import org.futo.inputmethod.keyboard.Keyboard
import kotlin.math.abs

/**
 * Photorealistic glowing glass Nixie tube number row (1..5 | 6..0) with 9 hardware styles:
 *  - walnut_in14      : Warm brushed brass + slim walnut-trimmed shelf
 *  - brushed_brass    : Anodized steel & warm brass collars
 *  - dark_cyber       : Smoked obsidian glass on slim dark PCB strip
 *  - vintage_bakelite : Retro brown bakelite amp strip
 *  - neon_ice         : Cool slim tall ice-glass tubes
 *  - naked_socket     : Zero base bar — floating bare sockets
 *  - freeform_wire    : Exposed point-to-point DIY open-frame build (jumpers, resistors, standoffs)
 *  - pcb_tilt_in12    : 3D tilted matte-black PCB stand-up bar on clear acrylic kickstands + IN-12 capsules
 *  - honeycomb_in14   : Crystal glass dome with tapered top exhaust tip + honeycomb anode net + slim brass collar
 *
 * Drawing via [drawLiveOverlay] on the full-height unclipped StudioDeckOverlay prevents
 * tube domes from clipping at the KeyboardView top edge. Translates by BOTH exact window
 * kbLeftOffsetX and kbTopOffsetY so tubes lock 1:1 over keys 1..0 on every layout.
 * Zero per-frame object allocations in steady state.
 */
object StudioNixieRowRenderer {
    val styles: List<Pair<String, String>> = listOf(
        "pcb_tilt_in12" to "Tilted PCB Bar (3D)",
        "honeycomb_in14" to "Honeycomb Net (IN-14)",
        "walnut_in14" to "Walnut IN-14",
        "brushed_brass" to "Brushed Brass",
        "dark_cyber" to "Smoked Cyber",
        "vintage_bakelite" to "Bakelite Amp",
        "neon_ice" to "Crystal Acrylic",
        "naked_socket" to "Floating Sockets",
        "freeform_wire" to "Open-Wire (Freeform)"
    )

    private class LiveDigitBox(
        val digit: Char,
        val left: Float,
        val top: Float,
        val width: Float,
        val height: Float
    )

    // Pre-allocated reusable drawing primitives (ZERO GC churn while typing!)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
    }
    private val rect = RectF()
    private val tmpRect = RectF()
    private val domePath = Path()
    private val wirePath = Path()
    private val standPath = Path()
    private val meshPath = Path()

    // Cached geometry of number-row digit keys captured directly from KeyboardView
    @Volatile private var liveDigits: List<LiveDigitBox> = emptyList()
    @Volatile private var lastKbSig: Int = 0

    // Cached plinth gradient shader
    private var cachedPlinthStyle: String = ""
    private var cachedPlinthTop: Float = -1f
    private var cachedPlinthBot: Float = -1f
    private var cachedPlinthShader: Shader? = null

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    private fun mix(a: Int, b: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        val r = (Color.red(a) * (1f - k) + Color.red(b) * k).toInt()
        val g = (Color.green(a) * (1f - k) + Color.green(b) * k).toInt()
        val bl = (Color.blue(a) * (1f - k) + Color.blue(b) * k).toInt()
        return Color.rgb(r, g, bl)
    }

    private fun getPlinthShader(style: String, top: Float, bot: Float): Shader {
        if (cachedPlinthShader == null || cachedPlinthStyle != style ||
            abs(cachedPlinthTop - top) > 0.5f || abs(cachedPlinthBot - bot) > 0.5f
        ) {
            cachedPlinthStyle = style
            cachedPlinthTop = top
            cachedPlinthBot = bot
            val cols = when (style) {
                "brushed_brass" -> intArrayOf(0xFF475569.toInt(), 0xFF1F2937.toInt(), 0xFF0F172A.toInt())
                "dark_cyber" -> intArrayOf(0xFF1E293B.toInt(), 0xFF0B0F17.toInt(), 0xFF05070B.toInt())
                "vintage_bakelite" -> intArrayOf(0xFF4B2E1E.toInt(), 0xFF28160E.toInt(), 0xFF120A06.toInt())
                "neon_ice" -> intArrayOf(0xAA475569.toInt(), 0x991E293B.toInt(), 0xAA0F172A.toInt())
                "freeform_wire" -> intArrayOf(0xFF24272D.toInt(), 0xFF15181D.toInt(), 0xFF0B0D10.toInt())
                "pcb_tilt_in12" -> intArrayOf(0xFF14181F.toInt(), 0xFF0B0E13.toInt(), 0xFF06080B.toInt())
                "honeycomb_in14" -> intArrayOf(0xFFCA8A04.toInt(), 0xFF854D0E.toInt(), 0xFF422006.toInt())
                else -> intArrayOf(0xFF5D3A21.toInt(), 0xFF331D0F.toInt(), 0xFF1A0E07.toInt())
            }
            cachedPlinthShader = LinearGradient(0f, top, 0f, bot, cols, floatArrayOf(0f, 0.50f, 1f), Shader.TileMode.CLAMP)
        }
        return cachedPlinthShader!!
    }

    /** Captures exact number-row digit positions from KeyboardView for unclipped overlay rendering. */
    @JvmStatic
    fun syncLiveGeometry(keyboard: Keyboard?, padLeft: Int, padTop: Int, density: Float) {
        if (keyboard == null) {
            liveDigits = emptyList()
            lastKbSig = 0
            return
        }
        val keys = keyboard.sortedKeys
        val firstK = if (keys.isNotEmpty()) keys[0] else null
        val sig = (((keyboard.mOccupiedWidth * 31 + keyboard.mOccupiedHeight) * 31 +
            keys.size * 17 + padLeft * 7 + padTop) * 31 +
            (firstK?.drawX ?: 0) * 13 + (firstK?.drawWidth ?: 0))
        if (sig == lastKbSig && liveDigits.isNotEmpty()) return
        lastKbSig = sig

        var minY = Int.MAX_VALUE
        for (k in keys) {
            if (k.y < minY) minY = k.y
        }
        if (minY == Int.MAX_VALUE) {
            liveDigits = emptyList()
            return
        }
        val topBand = minY + (keyboard.mOccupiedHeight * 0.14f).toInt().coerceAtLeast((36f * density).toInt())
        val out = ArrayList<LiveDigitBox>(10)
        for (k in keys) {
            val lbl = k.label
            if (k.y <= topBand && lbl.length == 1 && lbl[0] in '0'..'9') {
                out.add(
                    LiveDigitBox(
                        digit = lbl[0],
                        left = (k.drawX + padLeft).toFloat(),
                        top = (k.y + padTop).toFloat(),
                        width = k.drawWidth.toFloat(),
                        height = k.height.toFloat()
                    )
                )
            }
        }
        out.sortBy { it.left }
        liveDigits = out
    }

    /** Draws unclipped live Nixie tubes translated to EXACT KeyboardView window X & Y inside StudioDeckOverlay. */
    @JvmStatic
    fun drawLiveOverlay(
        canvas: Canvas,
        context: Context,
        cfg: StudioDesignConfig,
        kbLeftOffsetX: Float,
        kbTopOffsetY: Float,
        viewForAnim: View? = null
    ) {
        val digits = liveDigits
        if (digits.size < 6 || !cfg.nixieEnabled) return
        val density = context.resources.displayMetrics.density
        canvas.save()
        canvas.translate(kbLeftOffsetX, kbTopOffsetY)
        drawDigits(canvas, digits, cfg, density, viewForAnim, allowAboveZero = true, kbLeftOffsetX = kbLeftOffsetX)
        canvas.restore()
    }

    @JvmStatic
    fun draw(
        canvas: Canvas,
        keyboard: Keyboard?,
        padLeft: Int,
        padTop: Int,
        context: Context,
        view: View?
    ) {
        if (keyboard == null) return
        val density = context.resources.displayMetrics.density
        syncLiveGeometry(keyboard, padLeft, padTop, density)
        // When StudioDeckOverlay is active above KeyboardView, render there so domes never clip!
        if (StudioLiveMetrics.isOverlayActive && !StudioLiveMetrics.isOneHandedMode) return
        val cfg = StudioConfigStore.get(context)
        if (!cfg.nixieEnabled) return
        val digits = liveDigits
        if (digits.size < 6) return
        drawDigits(canvas, digits, cfg, density, view, allowAboveZero = false, kbLeftOffsetX = 0f)
    }

    /** Splits number-row keys into left/right clusters whenever a split gap exists between digits. */
    private fun splitIntoClusters(sortedDigits: List<LiveDigitBox>): List<List<LiveDigitBox>> {
        if (sortedDigits.size < 4) return listOf(sortedDigits)
        var sumW = 0f
        for (d in sortedDigits) sumW += d.width
        val avgW = (sumW / sortedDigits.size).coerceAtLeast(10f)
        var maxGap = 0f
        var splitAt = -1
        for (i in 0 until sortedDigits.size - 1) {
            val g = sortedDigits[i + 1].left - (sortedDigits[i].left + sortedDigits[i].width)
            if (g > maxGap) {
                maxGap = g
                splitAt = i + 1
            }
        }
        return if (splitAt in 2 until sortedDigits.size - 1 && maxGap > avgW * 0.42f) {
            listOf(sortedDigits.subList(0, splitAt), sortedDigits.subList(splitAt, sortedDigits.size))
        } else {
            listOf(sortedDigits)
        }
    }

    /** Builds reusable hexagonal honeycomb anode net path clipped strictly to [l, t, r, b]. */
    private fun buildHoneycombMesh(l: Float, t: Float, r: Float, b: Float, cell: Float) {
        meshPath.reset()
        val dx = cell * 0.86f
        val dy = cell * 0.72f
        var row = 0
        var y = t + dy * 0.4f
        while (y < b - 1f) {
            val xOff = if (row % 2 == 0) 0f else dx * 0.5f
            var x = l + xOff
            while (x < r - 0.5f) {
                val x1 = (x + dx * 0.46f).coerceAtMost(r)
                val y1 = (y + dy * 0.52f).coerceAtMost(b)
                val x0 = x.coerceAtLeast(l)
                val y0 = (y - dy * 0.25f).coerceAtLeast(t)
                val midX = ((x0 + x1) * 0.5f).coerceIn(l, r)
                meshPath.moveTo(x0, y)
                meshPath.lineTo(midX, y0)
                meshPath.lineTo(x1, y)
                meshPath.lineTo(midX, y1)
                meshPath.close()
                x += dx
            }
            y += dy
            row++
        }
    }

    private fun drawDigits(
        canvas: Canvas,
        digits: List<LiveDigitBox>,
        cfg: StudioDesignConfig,
        density: Float,
        view: View?,
        allowAboveZero: Boolean,
        kbLeftOffsetX: Float
    ) {
        val style = cfg.nixieStyle
        val scale = cfg.nixieScale.coerceIn(0.65f, 1.55f)
        val heightScale = cfg.nixieHeightScale.coerceIn(0.50f, 1.35f)
        val spacing = cfg.nixieSpacingScale.coerceIn(0.80f, 1.20f)
        val offY = cfg.nixieOffsetYDp.coerceIn(-20f, 20f) * density
        val baseGlow = cfg.nixieGlow.coerceIn(0f, 1f)
        val bright = cfg.nixieBrightness.coerceIn(0.4f, 1.6f)
        val spill = cfg.nixieBaseSpill.coerceIn(0f, 1f)
        val reactStrength = if (cfg.lightsReactToTyping) cfg.lightsReactiveStrength.coerceIn(0f, 1.2f) else 0f
        val energy = if (reactStrength > 0.01f) StudioTapRippleController.getTypingEnergy() else 0f
        val reactBoost = energy * reactStrength * 0.55f

        val now = SystemClock.uptimeMillis()
        val lastDigit = StudioTapRippleController.getLastDigitTapped()
        val digitElapsed = now - StudioTapRippleController.getLastDigitTapMs()
        val digitFlareActive = lastDigit in 0..9 && digitElapsed in 0L..260L

        val clusters = splitIntoClusters(digits)
        val isSplit = clusters.size > 1
        val showBase = cfg.nixieShowBase && style != "naked_socket"
        val minCanvasX = -kbLeftOffsetX + 1.5f * density
        val maxCanvasX = canvas.width - kbLeftOffsetX - 1.5f * density

        val filamentBase = cfg.nixieColor
        val hotCore = mix(filamentBase, Color.WHITE, 0.74f)
        val glassTint = when (style) {
            "dark_cyber" -> 0x3A1E293B
            "brushed_brass" -> 0x24F59E0B
            "neon_ice" -> 0x28E0F2FE
            "vintage_bakelite" -> 0x26FB923C
            "freeform_wire" -> 0x1EE2E8F0
            "pcb_tilt_in12" -> 0x220F172A
            "honeycomb_in14" -> 0x18FFFFFF
            else -> 0x22E2E8F0
        }

        for (cluster in clusters) {
            var cL = Float.MAX_VALUE
            var cR = -Float.MAX_VALUE
            var cT = Float.MAX_VALUE
            var cB = -Float.MAX_VALUE
            for (dBox in cluster) {
                val l = dBox.left
                val r = l + dBox.width
                val t = dBox.top + offY
                val b = t + dBox.height
                if (l < cL) cL = l
                if (r > cR) cR = r
                if (t < cT) cT = t
                if (b > cB) cB = b
            }
            val cCenterX = (cL + cR) * 0.5f
            val rowH = (cB - cT).coerceAtLeast(24f * density)
            val halfSpan = (cR - cL) * 0.5f * spacing
            val scL = cCenterX - halfSpan
            val scR = cCenterX + halfSpan

            // Slim flat 2.5–3.0dp base shelf across ALL styles (respects tight vertical space!)
            val baseThick = (2.6f * density).coerceAtLeast(2f)
            val shelfBot = cB - rowH * 0.04f
            val shelfTop = shelfBot - baseThick
            val plinthPad = (if (isSplit) 3.2f else 5.5f) * density * scale.coerceAtMost(1.25f)
            val pLeft = (scL - plinthPad).coerceAtLeast(minCanvasX)
            val pRight = (scR + plinthPad).coerceAtMost(maxCanvasX)

            // Pre-compute representative tube height for tilted PCB backing panel
            val repTh = (rowH * 1.05f * scale * heightScale).coerceIn(18f * density, 68f * density)
            val repBotY = cB - rowH * 0.08f
            val repTubeBot = repBotY - (2.4f * density)
            val repTubeTop = if (allowAboveZero) repTubeBot - repTh else (repTubeBot - repTh).coerceAtLeast(-2f * density)

            // --- BACKPLATE / BASE LAYER PER STYLE ---
            if (style == "pcb_tilt_in12") {
                // 3D Standing Matte-Black PCB Bar + Clear Acrylic Triangular Kickstands (Photo 3 TOP!)
                val boardTop = (repTubeTop - 3.0f * density).let { if (allowAboveZero) it else it.coerceAtLeast(-1f * density) }
                val boardBot = shelfBot
                val tiltShift = 3.2f * density // subtle 3D perspective slant as if standing on desk!

                // Ground contact shadow under board & kickstands
                fillPaint.shader = null
                fillPaint.color = 0x99020407.toInt()
                rect.set(pLeft + 1.5f * density, boardBot - 0.5f * density, pRight - 1.5f * density, boardBot + 2.8f * density)
                canvas.drawOval(rect, fillPaint)

                // Dark matte-black PCB tilted trapezoid
                standPath.reset()
                standPath.moveTo(pLeft + tiltShift * 0.6f, boardTop)
                standPath.lineTo(pRight - tiltShift * 0.4f, boardTop - 0.6f * density)
                standPath.lineTo(pRight, boardBot)
                standPath.lineTo(pLeft, boardBot)
                standPath.close()
                fillPaint.shader = getPlinthShader("pcb_tilt_in12", boardTop, boardBot)
                canvas.drawPath(standPath, fillPaint)
                fillPaint.shader = null

                // Crisp PCB edge bevel + faint silver silkscreen traces/vias
                strokePaint.strokeWidth = 0.9f * density
                strokePaint.color = 0x8864748B.toInt()
                canvas.drawPath(standPath, strokePaint)
                strokePaint.strokeWidth = 0.55f * density
                strokePaint.color = 0x33CBD5E1
                canvas.drawLine(pLeft + 5f * density, boardTop + 3.5f * density, pRight - 5f * density, boardTop + 3.5f * density, strokePaint)
                canvas.drawLine(pLeft + 6f * density, boardBot - 4.2f * density, pRight - 6f * density, boardBot - 4.2f * density, strokePaint)

                // Tiny SMD silkscreen dots & copper vias across the board
                fillPaint.color = 0x66CBD5E1
                var vx = pLeft + 7f * density
                while (vx < pRight - 6f * density) {
                    canvas.drawCircle(vx, boardTop + 2.0f * density, 0.7f * density, fillPaint)
                    canvas.drawCircle(vx + 3.5f * density, boardBot - 2.2f * density, 0.65f * density, fillPaint)
                    vx += 11f * density
                }

                // Two crisp translucent clear acrylic triangular kickstands (left & right!)
                for (side in 0..1) {
                    val kx = if (side == 0) pLeft + (pRight - pLeft) * 0.14f else pRight - (pRight - pLeft) * 0.14f
                    val legW = 9.0f * density
                    val legH = 5.5f * density
                    standPath.reset()
                    standPath.moveTo(kx - legW * 0.45f, boardBot - legH * 0.75f)
                    standPath.lineTo(kx + legW * 0.45f, boardBot - legH * 0.40f)
                    standPath.lineTo(kx + legW * 0.70f, boardBot + 1.8f * density)
                    standPath.lineTo(kx - legW * 0.55f, boardBot + 1.8f * density)
                    standPath.close()
                    fillPaint.color = 0x38E2E8F0
                    canvas.drawPath(standPath, fillPaint)
                    strokePaint.strokeWidth = 0.85f * density
                    strokePaint.color = 0x88F8FAFC.toInt()
                    canvas.drawPath(standPath, strokePaint)
                }
                // Ultra-thin 2.2dp front PCB edge rim
                if (showBase) {
                    fillPaint.color = 0xFF1E293B.toInt()
                    rect.set(pLeft, boardBot - 2.2f * density, pRight, boardBot)
                    canvas.drawRoundRect(rect, 1.4f * density, 1.4f * density, fillPaint)
                }
            } else if (style == "freeform_wire") {
                val frameTop = (repTubeTop + 3.5f * density).let { if (allowAboveZero) it else it.coerceAtLeast(0f) }
                val frameBot = shelfBot
                if (showBase) {
                    fillPaint.shader = null
                    fillPaint.color = 0xCC0D1014.toInt()
                    rect.set(pLeft, frameBot - 3.0f * density, pRight, frameBot)
                    canvas.drawRoundRect(rect, 1.8f * density, 1.8f * density, fillPaint)
                    strokePaint.strokeWidth = 0.8f * density
                    strokePaint.color = 0x88475569.toInt()
                    canvas.drawRoundRect(rect, 1.8f * density, 1.8f * density, strokePaint)
                }
                // Twin bare horizontal bus rails (copper + steel)
                val railY1 = frameBot - 5.0f * density
                val railY2 = frameBot - 1.8f * density
                strokePaint.strokeWidth = 1.0f * density
                strokePaint.color = 0xFFD97706.toInt()
                canvas.drawLine(pLeft + 2.5f * density, railY1, pRight - 2.5f * density, railY1, strokePaint)
                strokePaint.color = 0xFF94A3B8.toInt()
                canvas.drawLine(pLeft + 2.5f * density, railY2, pRight - 2.5f * density, railY2, strokePaint)

                // Brass hex corner standoffs
                fillPaint.color = 0xFFD97706.toInt()
                for (sy in floatArrayOf(frameTop + 2f * density, frameBot - 2f * density)) {
                    canvas.drawCircle(pLeft + 2.2f * density, sy, 1.7f * density, fillPaint)
                    canvas.drawCircle(pRight - 2.2f * density, sy, 1.7f * density, fillPaint)
                }

                // Point-to-point criss-crossing jumper wires + tiny axial resistors between adjacent sockets
                val wirePalette = intArrayOf(0xFFEF4444.toInt(), 0xFFF59E0B.toInt(), 0xFF64748B.toInt(), 0xFF14B8A6.toInt())
                strokePaint.strokeCap = Paint.Cap.ROUND
                for (i in 0 until cluster.size - 1) {
                    val a = cluster[i]
                    val b = cluster[i + 1]
                    val ax = cCenterX + ((a.left + a.width * 0.5f) - cCenterX) * spacing
                    val bx = cCenterX + ((b.left + b.width * 0.5f) - cCenterX) * spacing
                    val midX = (ax + bx) * 0.5f
                    strokePaint.strokeWidth = 0.95f * density
                    strokePaint.color = wirePalette[i % wirePalette.size]
                    wirePath.reset()
                    wirePath.moveTo(ax + 3f * density, railY1)
                    wirePath.quadTo(midX, railY1 + (if (i % 2 == 0) 4.2f else -4.6f) * density, bx - 3f * density, railY2)
                    canvas.drawPath(wirePath, strokePaint)
                    // Tiny axial resistor body between sockets
                    val ry = railY1 - 1.2f * density
                    fillPaint.color = if (i % 2 == 0) 0xFF92400E.toInt() else 0xFF1E3A8A.toInt()
                    rect.set(midX - 2.6f * density, ry - 1.1f * density, midX + 2.6f * density, ry + 1.1f * density)
                    canvas.drawRoundRect(rect, 0.8f * density, 0.8f * density, fillPaint)
                    fillPaint.color = 0xFFEAB308.toInt()
                    canvas.drawRect(midX - 1.1f * density, ry - 1.0f * density, midX - 0.5f * density, ry + 1.0f * density, fillPaint)
                    fillPaint.color = 0xFFEF4444.toInt()
                    canvas.drawRect(midX + 0.5f * density, ry - 1.0f * density, midX + 1.1f * density, ry + 1.0f * density, fillPaint)
                }
            } else if (showBase) {
                // Ultra-slim flat 2.6–3.0dp base bar sitting strictly under this split half!
                val rad = 2.0f * density
                fillPaint.shader = null
                fillPaint.color = 0xAA020407.toInt()
                rect.set(pLeft, shelfTop + 1.2f * density, pRight, shelfBot + 1.6f * density)
                canvas.drawRoundRect(rect, rad, rad, fillPaint)
                rect.set(pLeft, shelfTop, pRight, shelfBot)
                fillPaint.shader = getPlinthShader(style, shelfTop, shelfBot)
                canvas.drawRoundRect(rect, rad, rad, fillPaint)
                fillPaint.shader = null
                strokePaint.strokeWidth = 0.75f * density
                strokePaint.color = when (style) {
                    "honeycomb_in14", "brushed_brass" -> 0xCCEAB308.toInt()
                    "dark_cyber" -> withAlpha(filamentBase, 0.55f)
                    "neon_ice" -> 0xAA38BDF8.toInt()
                    else -> 0x66FFFFFF
                }
                canvas.drawLine(pLeft + 2f * density, shelfTop + 0.4f * density, pRight - 2f * density, shelfTop + 0.4f * density, strokePaint)
            }

            // --- INDIVIDUAL NIXIE TUBES ---
            for ((dIdx, dBox) in cluster.withIndex()) {
                val digitChar = dBox.digit
                val digitNum = digitChar - '0'
                val rawCx = dBox.left + dBox.width * 0.5f
                val cx = cCenterX + (rawCx - cCenterX) * spacing
                val keyTop = dBox.top + offY
                val keyBot = keyTop + dBox.height

                val widthFactor = when (style) {
                    "vintage_bakelite" -> 0.88f
                    "pcb_tilt_in12" -> 0.86f
                    "neon_ice" -> 0.64f
                    "honeycomb_in14" -> 0.72f
                    "freeform_wire" -> 0.74f
                    else -> 0.78f
                }
                val heightFactor = when (style) {
                    "neon_ice" -> 1.16f
                    "honeycomb_in14" -> 1.18f
                    "pcb_tilt_in12" -> 0.94f
                    "vintage_bakelite" -> 1.04f
                    "freeform_wire" -> 1.08f
                    else -> 1.06f
                }
                val tw = (dBox.width * widthFactor * scale).coerceIn(15f * density, 46f * density)
                val th = (rowH * heightFactor * scale * heightScale).coerceIn(18f * density, 68f * density)
                // Flat slim 2.2–3.0dp socket collar!
                val sockH = (2.8f * density * scale.coerceAtMost(1.15f)).coerceIn(2.0f * density, 3.6f * density)
                val botY = keyBot - rowH * 0.08f
                val tubeBot = botY - sockH * 0.55f
                val tubeTop = if (allowAboveZero) tubeBot - th else (tubeBot - th).coerceAtLeast(-2f * density)
                val tubeW = tw * 0.92f
                val tl = cx - tubeW * 0.5f
                val tr = cx + tubeW * 0.5f

                val tapBoost = if (digitFlareActive && lastDigit == digitNum) {
                    (1f - digitElapsed / 260f).let { it * it } * 0.85f
                } else 0f
                val litPower = (bright + reactBoost + tapBoost).coerceIn(0.35f, 2.2f)
                val glowAlpha = ((baseGlow * (0.55f + 0.35f * litPower)) * (if (tapBoost > 0.05f) 1.35f else 1f)).coerceIn(0f, 0.92f)

                // Warm light spill cast onto the slim base
                if (spill > 0.02f && showBase) {
                    fillPaint.shader = null
                    fillPaint.color = withAlpha(filamentBase, (0.28f * spill * litPower).coerceAtMost(0.55f))
                    rect.set(cx - tw * 0.78f, tubeBot - 1f * density, cx + tw * 0.78f, shelfBot + 1.5f * density)
                    canvas.drawOval(rect, fillPaint)
                }

                // Soft ambient filament bloom behind glass
                if (glowAlpha > 0.03f) {
                    fillPaint.shader = null
                    fillPaint.color = withAlpha(filamentBase, glowAlpha * 0.26f)
                    rect.set(tl - 4.0f * density, tubeTop - 2f * density, tr + 4.0f * density, tubeBot + 2f * density)
                    canvas.drawRoundRect(rect, tubeW * 0.6f, tubeW * 0.6f, fillPaint)
                }

                if (style == "pcb_tilt_in12") {
                    // 3D Forward-Popping Rounded-Capsule IN-12 Tube (Photo 3 TOP!)
                    val capR = tubeW * 0.32f
                    // Cast shadow onto tilted PCB behind tube
                    fillPaint.color = 0xAA000000.toInt()
                    rect.set(tl + 1.8f * density, tubeTop + 1.8f * density, tr + 2.4f * density, tubeBot + 2.2f * density)
                    canvas.drawRoundRect(rect, capR, capR, fillPaint)

                    // Thick outer glass wall rim (gives strong 3D depth!)
                    fillPaint.color = 0xB8090C11.toInt()
                    rect.set(tl, tubeTop, tr, tubeBot)
                    canvas.drawRoundRect(rect, capR, capR, fillPaint)
                    fillPaint.color = glassTint
                    canvas.drawRoundRect(rect, capR, capR, fillPaint)

                    // Inner recessed dark rounded glass cavity
                    val ins = 2.0f * density
                    tmpRect.set(tl + ins, tubeTop + ins, tr - ins, tubeBot - ins)
                    fillPaint.color = withAlpha(filamentBase, (0.17f * litPower).coerceAtMost(0.36f))
                    canvas.drawRoundRect(tmpRect, (capR - ins).coerceAtLeast(2f * density), (capR - ins).coerceAtLeast(2f * density), fillPaint)

                    // Subtle vertical protective wire grid inside capsule
                    strokePaint.strokeWidth = 0.55f * density
                    strokePaint.color = 0x38CBD5E1
                    var gx = tmpRect.left + 2.5f * density
                    while (gx < tmpRect.right - 1.5f * density) {
                        canvas.drawLine(gx, tmpRect.top + 1.5f * density, gx, tmpRect.bottom - 1.5f * density, strokePaint)
                        gx += 3.0f * density
                    }

                    // Glowing digit
                    val digitText = digitChar.toString()
                    val textSize = (tubeW * 1.15f).coerceIn(11f * density, 28f * density)
                    textPaint.textSize = textSize
                    val fm = textPaint.fontMetrics
                    val textY = (tmpRect.top + tmpRect.bottom) * 0.5f - (fm.ascent + fm.descent) * 0.5f
                    textPaint.style = Paint.Style.STROKE
                    textPaint.strokeWidth = 3.8f * density
                    textPaint.color = withAlpha(filamentBase, (0.38f * litPower).coerceAtMost(0.75f))
                    canvas.drawText(digitText, cx, textY, textPaint)
                    textPaint.strokeWidth = 1.9f * density
                    textPaint.color = withAlpha(filamentBase, 0.98f)
                    canvas.drawText(digitText, cx, textY, textPaint)
                    textPaint.style = Paint.Style.FILL
                    textPaint.color = withAlpha(hotCore, (0.90f + 0.10f * tapBoost).coerceIn(0.7f, 1.0f))
                    canvas.drawText(digitText, cx, textY, textPaint)

                    // Dual curved 3D glass capsule rims + specular glare streaks!
                    strokePaint.strokeWidth = 1.25f * density
                    strokePaint.color = 0xBBFFFFFF.toInt()
                    canvas.drawRoundRect(rect, capR, capR, strokePaint)
                    strokePaint.strokeWidth = 0.7f * density
                    strokePaint.color = withAlpha(filamentBase, 0.55f)
                    canvas.drawRoundRect(tmpRect, (capR - ins).coerceAtLeast(2f * density), (capR - ins).coerceAtLeast(2f * density), strokePaint)
                    strokePaint.strokeWidth = 1.5f * density
                    strokePaint.color = 0x99FFFFFF.toInt()
                    canvas.drawLine(tl + 2.5f * density, tubeTop + capR * 0.75f, tl + 2.5f * density, tubeBot - capR * 0.65f, strokePaint)

                    // Tiny glowing amber colon separator dot between pairs (like Photo 3 TOP!)
                    if ((dIdx == 1 || dIdx == 3) && dIdx < cluster.size - 1) {
                        val nextBox = cluster[dIdx + 1]
                        val nextCx = cCenterX + ((nextBox.left + nextBox.width * 0.5f) - cCenterX) * spacing
                        val sepX = (cx + nextCx) * 0.5f
                        val sepY = tubeBot - (tubeBot - tubeTop) * 0.30f
                        fillPaint.color = withAlpha(filamentBase, 0.42f * litPower)
                        canvas.drawCircle(sepX, sepY, 2.8f * density, fillPaint)
                        fillPaint.color = hotCore
                        canvas.drawCircle(sepX, sepY, 1.2f * density, fillPaint)
                    }
                    continue
                }

                // --- TALL DOME TUBES (honeycomb_in14 + all classic styles!) ---
                val crownR = when (style) {
                    "freeform_wire" -> tubeW * 0.30f
                    "honeycomb_in14" -> tubeW * 0.48f
                    else -> tubeW * 0.44f
                }
                domePath.reset()
                rect.set(tl, tubeTop, tr, tubeBot)
                domePath.addRoundRect(
                    rect,
                    floatArrayOf(crownR, crownR, crownR, crownR, 2.5f * density, 2.5f * density, 2.5f * density, 2.5f * density),
                    Path.Direction.CW
                )
                fillPaint.shader = null
                fillPaint.color = when (style) {
                    "dark_cyber" -> 0xD2080B10.toInt()
                    "honeycomb_in14" -> 0xA807090C.toInt()
                    "freeform_wire" -> 0xA8080A0D.toInt()
                    else -> 0xB8090B0E.toInt()
                }
                canvas.drawPath(domePath, fillPaint)
                fillPaint.color = glassTint
                canvas.drawPath(domePath, fillPaint)

                // Authentic tapered glass exhaust nipple tip (Photo 3 BOTTOM + classic IN-14/freeform!)
                if (style == "honeycomb_in14" || style == "freeform_wire" || style == "walnut_in14") {
                    val tipH = (if (style == "honeycomb_in14") 4.2f else 2.6f) * density * scale.coerceAtMost(1.25f)
                    standPath.reset()
                    standPath.moveTo(cx - tubeW * 0.16f, tubeTop + 0.5f * density)
                    standPath.lineTo(cx - tubeW * 0.06f, tubeTop - tipH)
                    standPath.lineTo(cx + tubeW * 0.06f, tubeTop - tipH)
                    standPath.lineTo(cx + tubeW * 0.16f, tubeTop + 0.5f * density)
                    standPath.close()
                    fillPaint.color = 0x77E2E8F0
                    canvas.drawPath(standPath, fillPaint)
                    strokePaint.strokeWidth = 0.7f * density
                    strokePaint.color = 0xAAFFFFFF.toInt()
                    canvas.drawPath(standPath, strokePaint)
                }

                // Internal anode mesh / honeycomb net cage!
                val meshTop = tubeTop + crownR * (if (style == "honeycomb_in14") 0.85f else 0.55f)
                val meshBot = tubeBot - 2.0f * density
                val meshL = tl + 2.2f * density
                val meshR = tr - 2.2f * density
                if (style == "honeycomb_in14") {
                    // Authentic hexagonal/diamond anode honeycomb net (Photo 3 BOTTOM!)
                    buildHoneycombMesh(meshL, meshTop, meshR, meshBot, (4.8f * density).coerceAtLeast(3.5f * density))
                    strokePaint.strokeWidth = 0.65f * density
                    strokePaint.color = 0x78CBD5E1
                    canvas.drawPath(meshPath, strokePaint)
                    // Horizontal metal ceramic top disc plate + twin vertical anode rods
                    strokePaint.strokeWidth = 1.25f * density
                    strokePaint.color = 0xCCE2E8F0.toInt()
                    canvas.drawLine(meshL - 0.5f * density, meshTop, meshR + 0.5f * density, meshTop, strokePaint)
                    strokePaint.strokeWidth = 0.7f * density
                    strokePaint.color = 0x8894A3B8.toInt()
                    canvas.drawLine(meshL + 1.0f * density, meshTop, meshL + 1.0f * density, tubeBot, strokePaint)
                    canvas.drawLine(meshR - 1.0f * density, meshTop, meshR - 1.0f * density, tubeBot, strokePaint)
                } else {
                    strokePaint.strokeWidth = 0.65f * density
                    strokePaint.color = if (style == "dark_cyber") 0x3A64748B else 0x3A92400E
                    var my = meshTop + 2.5f * density
                    while (my < meshBot) {
                        canvas.drawLine(meshL, my, meshR, my, strokePaint)
                        my += 3.6f * density
                    }
                    var mx = meshL + 3.0f * density
                    while (mx < meshR) {
                        canvas.drawLine(mx, meshTop, mx, meshBot, strokePaint)
                        mx += 3.8f * density
                    }
                }

                // Internal warm glass back-glow reflection
                fillPaint.color = withAlpha(filamentBase, (0.14f * litPower).coerceAtMost(0.32f))
                rect.set(meshL, meshTop + 1f * density, meshR, meshBot)
                canvas.drawRoundRect(rect, 2.5f * density, 2.5f * density, fillPaint)

                if (style == "freeform_wire") {
                    strokePaint.strokeWidth = 0.7f * density
                    strokePaint.color = 0x6694A3B8
                    canvas.drawLine(tl + 3.0f * density, tubeBot, tl + 4.2f * density, meshTop + 5f * density, strokePaint)
                    canvas.drawLine(tr - 3.0f * density, tubeBot, tr - 4.2f * density, meshTop + 7f * density, strokePaint)
                }

                // Faint unlit stacked ghost cathode digit behind lit filament
                val digitText = digitChar.toString()
                val textSize = (tubeW * 1.15f).coerceIn(11f * density, 29f * density)
                textPaint.textSize = textSize
                val fm = textPaint.fontMetrics
                val textY = (meshTop + meshBot) * 0.5f - (fm.ascent + fm.descent) * 0.5f
                textPaint.style = Paint.Style.STROKE
                textPaint.strokeWidth = 0.75f * density
                textPaint.color = if (style == "honeycomb_in14") 0x4478350F else 0x3378350F
                val ghostChar = if (digitNum == 9) "0" else (digitNum + 1).toString()
                canvas.drawText(ghostChar, cx + 0.8f * density, textY - 0.9f * density, textPaint)

                // Triple-layer glowing neon filament numeral
                textPaint.style = Paint.Style.STROKE
                textPaint.strokeWidth = (3.6f * density * (0.85f + 0.15f * litPower)).coerceAtMost(5.8f * density)
                textPaint.color = withAlpha(filamentBase, (0.36f * litPower).coerceAtMost(0.74f))
                canvas.drawText(digitText, cx, textY, textPaint)
                textPaint.strokeWidth = 1.85f * density
                textPaint.color = withAlpha(filamentBase, 0.98f)
                canvas.drawText(digitText, cx, textY, textPaint)
                textPaint.style = Paint.Style.FILL
                textPaint.color = withAlpha(hotCore, (0.88f + 0.12f * tapBoost).coerceIn(0.65f, 1.0f))
                canvas.drawText(digitText, cx, textY, textPaint)

                // Glass rim & dual specular vertical reflections
                strokePaint.strokeWidth = 1.05f * density
                strokePaint.color = when (style) {
                    "dark_cyber" -> 0x9994A3B8.toInt()
                    "neon_ice" -> 0xCCF0F9FF.toInt()
                    else -> 0xBBFFFFFF.toInt()
                }
                canvas.drawPath(domePath, strokePaint)
                strokePaint.strokeWidth = 1.4f * density
                strokePaint.color = 0xAAFFFFFF.toInt()
                canvas.drawLine(tl + 2.4f * density, tubeTop + crownR * 0.85f, tl + 2.4f * density, tubeBot - 2.5f * density, strokePaint)
                strokePaint.strokeWidth = 0.8f * density
                strokePaint.color = withAlpha(filamentBase, 0.55f)
                canvas.drawLine(tr - 2.1f * density, tubeTop + crownR * 1.05f, tr - 2.1f * density, tubeBot - 3.0f * density, strokePaint)

                // Ultra-low slim 2.5dp brushed brass / socket collar!
                val sLeft = cx - tw * 0.51f
                val sRight = cx + tw * 0.51f
                val sTop = tubeBot - 0.8f * density
                val sBot = botY + 1.0f * density
                if (style == "freeform_wire") {
                    strokePaint.strokeWidth = 0.9f * density
                    strokePaint.color = 0xFFD97706.toInt()
                    for (p in -2..2) {
                        val px = cx + p * (tw * 0.16f)
                        canvas.drawLine(px, tubeBot - 0.4f * density, px + (if (p % 2 == 0) 0.35f else -0.35f) * density, sBot + 1.2f * density, strokePaint)
                    }
                    fillPaint.color = 0xFF1F2329.toInt()
                    rect.set(sLeft + 1f * density, sTop + 0.4f * density, sRight - 1f * density, sBot - 0.4f * density)
                    canvas.drawRoundRect(rect, 1.5f * density, 1.5f * density, fillPaint)
                    strokePaint.strokeWidth = 0.75f * density
                    strokePaint.color = 0xFF92400E.toInt()
                    canvas.drawRoundRect(rect, 1.5f * density, 1.5f * density, strokePaint)
                } else {
                    fillPaint.shader = null
                    fillPaint.color = when (style) {
                        "honeycomb_in14" -> 0xFFD4AF37.toInt()
                        "brushed_brass" -> 0xFFD97706.toInt()
                        "dark_cyber" -> 0xFF334155.toInt()
                        "vintage_bakelite" -> 0xFF94A3B8.toInt()
                        else -> 0xFFCBD5E1.toInt()
                    }
                    rect.set(sLeft, sTop, sRight, sBot)
                    canvas.drawRoundRect(rect, 1.6f * density, 1.6f * density, fillPaint)
                    // Specular metallic highlight streak on low brass collar
                    strokePaint.strokeWidth = 0.8f * density
                    strokePaint.color = 0xAAFEF08A.toInt()
                    canvas.drawLine(sLeft + 2f * density, sTop + 0.7f * density, sRight - 2f * density, sTop + 0.7f * density, strokePaint)
                }

                // Mini glass neon separator dot bulb between digit pairs on honeycomb_in14 (Photo 3 BOTTOM!)
                if (style == "honeycomb_in14" && (dIdx == 1 || dIdx == 3) && dIdx < cluster.size - 1) {
                    val nextBox = cluster[dIdx + 1]
                    val nextCx = cCenterX + ((nextBox.left + nextBox.width * 0.5f) - cCenterX) * spacing
                    val bx = (cx + nextCx) * 0.5f
                    val bulbTop = sTop - 7.5f * density
                    // Brass collar
                    fillPaint.color = 0xFFD4AF37.toInt()
                    rect.set(bx - 1.8f * density, sTop - 1.5f * density, bx + 1.8f * density, sBot)
                    canvas.drawRoundRect(rect, 0.8f * density, 0.8f * density, fillPaint)
                    // Glass mini bulb + orange neon glow
                    fillPaint.color = 0x880B0F14.toInt()
                    rect.set(bx - 1.5f * density, bulbTop, bx + 1.5f * density, sTop - 1.0f * density)
                    canvas.drawRoundRect(rect, 1.5f * density, 1.5f * density, fillPaint)
                    fillPaint.color = withAlpha(filamentBase, 0.55f * litPower)
                    canvas.drawCircle(bx, bulbTop + 3.2f * density, 2.2f * density, fillPaint)
                    fillPaint.color = hotCore
                    canvas.drawCircle(bx, bulbTop + 3.2f * density, 0.9f * density, fillPaint)
                }
            }
        }

        if (digitFlareActive && view != null) {
            view.postInvalidateDelayed(18L)
        }
    }
}
