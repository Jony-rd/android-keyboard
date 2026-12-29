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
 * Renders glowing glass Nixie Tube racks over the keyboard's number row (1..0).
 * Supports 7 styles modeled after real IN-14 / IN-18 / IN-16 & freeform point-to-point Nixie clocks:
 *  - walnut_in14      : Warm natural oak/walnut split bases + steel sockets + hex anode mesh + neon digits
 *  - brushed_brass    : Steampunk brushed brass split rails + hex bolts + amber chimneys
 *  - dark_cyber       : Stealth CNC anodized black split bases + smoked quartz tubes
 *  - vintage_bakelite : Wide IN-18 bell tubes on dark reddish bakelite split strips + chrome trim
 *  - neon_ice         : Tall slim IN-16 crystal tubes on clear edge-lit acrylic split bars
 *  - naked_socket     : Individual floating brushed chrome ceramic sockets (no base bar)
 *  - freeform_wire    : Exposed point-to-point "dead-bug" DIY open-frame Nixie build (brass standoffs,
 *                       heavy copper bus rails, criss-crossing red/amber/black/teal jumpers, tiny
 *                       axial color-band resistors, glass diodes & solder beads — zero bulky case!)
 *
 * Drawing via [drawLiveOverlay] on the full-height unclipped StudioDeckOverlay prevents the
 * invisible top-of-KeyboardView clipping line from slicing off Nixie tube domes!
 */
object StudioNixieRowRenderer {

    val styles: List<Pair<String, String>> = listOf(
        "walnut_in14" to "Walnut Classic",
        "brushed_brass" to "Brushed Brass",
        "dark_cyber" to "Smoked Cyber",
        "vintage_bakelite" to "Bakelite Amp",
        "neon_ice" to "Crystal Acrylic",
        "naked_socket" to "Floating Sockets",
        "freeform_wire" to "Open-Wire (Freeform)"
    )

    data class LiveDigitBox(
        val digit: Char,
        val left: Float,
        val top: Float,
        val width: Float,
        val height: Float
    )

    @Volatile private var liveDigits: List<LiveDigitBox> = emptyList()
    @Volatile private var lastKbSig: Int = 0
    @Volatile private var liveKbWidth: Float = 0f

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
    }
    private val rect = RectF()
    private val domePath = Path()
    private val wirePath = Path()
    private val digitKeys = ArrayList<Key>(12)

    private var cachedPlinthStyle = ""
    private var cachedPlinthTop = -1f
    private var cachedPlinthBot = -1f
    private var cachedPlinthShader: Shader? = null

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    private fun mix(a: Int, b: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val r = (Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt().coerceIn(0, 255)
        val g = (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt().coerceIn(0, 255)
        val bl = (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt().coerceIn(0, 255)
        return Color.argb(255, r, g, bl)
    }

    private fun getPlinthShader(style: String, top: Float, bot: Float): Shader {
        if (cachedPlinthShader == null || cachedPlinthStyle != style || cachedPlinthTop != top || cachedPlinthBot != bot) {
            cachedPlinthStyle = style
            cachedPlinthTop = top
            cachedPlinthBot = bot
            val colors = when (style) {
                "brushed_brass" -> intArrayOf(0xFFE0B45C.toInt(), 0xFFB08434.toInt(), 0xFF6B4C18.toInt())
                "dark_cyber" -> intArrayOf(0xFF2B323E.toInt(), 0xFF141820.toInt(), 0xFF090C11.toInt())
                "vintage_bakelite" -> intArrayOf(0xFF5A2A22.toInt(), 0xFF3A1812.toInt(), 0xFF1E0B08.toInt())
                "neon_ice" -> intArrayOf(0x66E2E8F0, 0x3394A3B8, 0x55475569)
                "freeform_wire" -> intArrayOf(0xFF24272D.toInt(), 0xFF15181D.toInt(), 0xFF0B0D10.toInt())
                else -> intArrayOf(0xFFC88D55.toInt(), 0xFF9F6736.toInt(), 0xFF6B421F.toInt()) // walnut_in14
            }
            cachedPlinthShader = LinearGradient(0f, top, 0f, bot, colors, null, Shader.TileMode.CLAMP)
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
        val sig = ((keyboard.mOccupiedWidth * 31 + keyboard.mOccupiedHeight) * 31 +
            keyboard.sortedKeys.size * 17 + padLeft * 7 + padTop)
        if (sig == lastKbSig && liveDigits.isNotEmpty()) return
        lastKbSig = sig
        liveKbWidth = keyboard.mOccupiedWidth.toFloat()

        var minY = Int.MAX_VALUE
        for (k in keyboard.sortedKeys) {
            if (k.y < minY) minY = k.y
        }
        if (minY == Int.MAX_VALUE) {
            liveDigits = emptyList()
            return
        }
        val topBand = minY + (keyboard.mOccupiedHeight * 0.14f).toInt().coerceAtLeast((36f * density).toInt())
        val out = ArrayList<LiveDigitBox>(10)
        for (k in keyboard.sortedKeys) {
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

    /** Draws unclipped live Nixie tubes on StudioDeckOverlay translated to exact KeyboardView top Y. */
    @JvmStatic
    fun drawLiveOverlay(
        canvas: Canvas,
        context: Context,
        kbTopOffsetY: Float,
        viewForAnim: View? = null
    ) {
        val digits = liveDigits
        if (digits.size < 6) return
        val cfg = StudioConfigStore.get(context)
        if (!cfg.nixieEnabled) return
        val density = context.resources.displayMetrics.density
        canvas.save()
        canvas.translate(0f, kbTopOffsetY)
        drawDigits(canvas, digits, cfg, density, viewForAnim, allowAboveZero = true)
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
        // When StudioDeckOverlay is mounted above KeyboardView, render there so tube domes never clip!
        if (StudioLiveMetrics.isOverlayActive && !StudioLiveMetrics.isOneHandedMode) return
        val cfg = StudioConfigStore.get(context)
        if (!cfg.nixieEnabled) return
        val digits = liveDigits
        if (digits.size < 6) return
        drawDigits(canvas, digits, cfg, density, view, allowAboveZero = false)
    }

    /** Splits number-row keys into left/right blocks whenever a split gap exists between digits. */
    private fun splitIntoClusters(sortedDigits: List<LiveDigitBox>): List<List<LiveDigitBox>> {
        if (sortedDigits.size < 4) return listOf(sortedDigits)
        val avgW = sortedDigits.map { it.width }.average().toFloat().coerceAtLeast(10f)
        // Find largest horizontal gap between adjacent digit keys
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

    private fun drawDigits(
        canvas: Canvas,
        digits: List<LiveDigitBox>,
        cfg: StudioDesignConfig,
        density: Float,
        view: View?,
        allowAboveZero: Boolean
    ) {
        val style = cfg.nixieStyle
        val scale = cfg.nixieScale.coerceIn(0.65f, 1.55f)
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

        // Partition into separate left/right split bases when a split keyboard gap exists!
        val clusters = splitIntoClusters(digits)
        val isSplit = clusters.size > 1

        // Draw each split half's plinth base strictly on top of that split block!
        val showBase = cfg.nixieShowBase && style != "naked_socket"
        for ((cIdx, cluster) in clusters.withIndex()) {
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

            // Apply horizontal spacing around each half's own center (keeps split gap intact!)
            val halfSpan = (cR - cL) * 0.5f * spacing
            val scL = cCenterX - halfSpan
            val scR = cCenterX + halfSpan

            val plinthTop = cB - rowH * 0.25f
            val plinthBot = cB + (5.2f * density * scale).coerceAtMost(9.5f * density)

            if (showBase && style != "freeform_wire") {
                val plinthPad = (if (isSplit) 4.2f else 7.5f) * density * scale
                val pLeft = (scL - plinthPad).coerceAtLeast(2f * density)
                val pRight = (scR + plinthPad).coerceAtMost(canvas.width - 2f * density)
                val rad = if (style == "vintage_bakelite" || style == "brushed_brass") 4.5f * density else 6.0f * density

                fillPaint.shader = null
                fillPaint.color = 0xAA020407.toInt()
                rect.set(pLeft, plinthTop + 2.2f * density, pRight, plinthBot + 2.8f * density)
                canvas.drawRoundRect(rect, rad, rad, fillPaint)

                rect.set(pLeft, plinthTop, pRight, plinthBot)
                fillPaint.shader = getPlinthShader(style, plinthTop, plinthBot)
                canvas.drawRoundRect(rect, rad, rad, fillPaint)
                fillPaint.shader = null

                if (style == "walnut_in14") {
                    strokePaint.strokeWidth = 0.8f * density
                    strokePaint.color = 0x263E230F
                    var gy = plinthTop + 3.0f * density
                    while (gy < plinthBot - 1.5f * density) {
                        canvas.drawLine(pLeft + 5f * density, gy, pRight - 5f * density, gy + 0.6f * density, strokePaint)
                        gy += 3.6f * density
                    }
                }

                strokePaint.strokeWidth = 1.0f * density
                strokePaint.color = when (style) {
                    "neon_ice" -> withAlpha(cfg.nixieColor, 0.72f)
                    "brushed_brass" -> 0xFFFDE68A.toInt()
                    "vintage_bakelite" -> 0xFFCBD5E1.toInt()
                    "dark_cyber" -> 0x8864748B.toInt()
                    else -> 0x66FDE68A
                }
                canvas.drawRoundRect(rect, rad, rad, strokePaint)

                if (style == "brushed_brass") {
                    fillPaint.color = 0xFF3F2D0E.toInt()
                    listOf(pLeft + 4.2f * density, pRight - 4.2f * density).forEach { bx ->
                        canvas.drawCircle(bx, (plinthTop + plinthBot) * 0.5f, 1.7f * density, fillPaint)
                    }
                }
            }

            // Open-Wire Freeform base rail: thin dark perfboard skeleton + copper bus bars + brass standoffs + messy point-to-point wires & resistors!
            if (style == "freeform_wire") {
                val pPad = 4.0f * density * scale
                val pLeft = (scL - pPad).coerceAtLeast(2f * density)
                val pRight = (scR + pPad).coerceAtMost(canvas.width - 2f * density)
                val railTop = cB - rowH * 0.20f
                val railBot = cB + 4.5f * density * scale

                if (showBase) {
                    // Thin open dark perfboard backing plate
                    fillPaint.shader = null
                    fillPaint.color = 0xCC11151B.toInt()
                    rect.set(pLeft, railTop, pRight, railBot)
                    canvas.drawRoundRect(rect, 3.0f * density, 3.0f * density, fillPaint)
                    strokePaint.strokeWidth = 0.85f * density
                    strokePaint.color = 0x8864748B.toInt()
                    canvas.drawRoundRect(rect, 3.0f * density, 3.0f * density, strokePaint)

                    // Tiny perfboard solder hole grid
                    fillPaint.color = 0x55B45309
                    var hx = pLeft + 6f * density
                    while (hx < pRight - 5f * density) {
                        canvas.drawCircle(hx, railTop + (railBot - railTop) * 0.35f, 0.85f * density, fillPaint)
                        canvas.drawCircle(hx, railTop + (railBot - railTop) * 0.72f, 0.85f * density, fillPaint)
                        hx += 5.5f * density
                    }

                    // Corner brass hex standoffs
                    listOf(pLeft + 3.5f * density, pRight - 3.5f * density).forEach { sx ->
                        val sy = (railTop + railBot) * 0.5f
                        fillPaint.color = 0xFFD97706.toInt()
                        canvas.drawCircle(sx, sy, 2.2f * density, fillPaint)
                        fillPaint.color = 0xFF451A03.toInt()
                        canvas.drawCircle(sx, sy, 0.9f * density, fillPaint)
                    }
                }

                // Heavy-gauge structural copper bus wires weaving horizontally across tube bases
                val busY1 = cB - rowH * 0.14f
                val busY2 = cB - rowH * 0.04f
                strokePaint.strokeWidth = 1.6f * density
                strokePaint.color = 0xFFD97706.toInt()
                canvas.drawLine(scL + 2f * density, busY1, scR - 2f * density, busY1 + 1.1f * density, strokePaint)
                strokePaint.strokeWidth = 1.15f * density
                strokePaint.color = 0xFF94A3B8.toInt()
                canvas.drawLine(scL + 4f * density, busY2, scR - 4f * density, busY2 - 0.8f * density, strokePaint)

                // Authentic messy-cool point-to-point insulated jumpers + axial resistors between adjacent tubes!
                val jumperPalette = intArrayOf(
                    0xFFEF4444.toInt(), // classic red HV anode lead
                    0xFFF59E0B.toInt(), // amber signal wire
                    0xFF1E293B.toInt(), // matte black ground lead
                    0xFF06B6D4.toInt(), // teal clock data jumper
                    0xFFB45309.toInt()  // bare enamel copper wire
                )
                for (i in 0 until cluster.size - 1) {
                    val a = cluster[i]
                    val b = cluster[i + 1]
                    val ax = cCenterX + ((a.left + a.width * 0.5f) - cCenterX) * spacing
                    val bx = cCenterX + ((b.left + b.width * 0.5f) - cCenterX) * spacing
                    val seed = i * 3 + cIdx * 7

                    // Criss-crossing curved insulated jumper 1
                    wirePath.reset()
                    val jY1 = cB - rowH * (0.19f - (seed % 3) * 0.05f)
                    val jY2 = cB - rowH * (0.04f + ((seed + 1) % 3) * 0.05f)
                    val ctrlY = jY1 + ((if (seed % 2 == 0) 1f else -1f) * (6.5f + (seed % 4) * 2.1f) * density)
                    wirePath.moveTo(ax + 3f * density, jY1)
                    wirePath.quadTo((ax + bx) * 0.5f, ctrlY, bx - 3f * density, jY2)
                    strokePaint.strokeWidth = 1.15f * density
                    strokePaint.color = jumperPalette[seed % jumperPalette.size]
                    canvas.drawPath(wirePath, strokePaint)

                    // Second thin copper/black fly lead underneath
                    wirePath.reset()
                    wirePath.moveTo(ax - 1.5f * density, busY2 + 1.2f * density)
                    wirePath.quadTo((ax + bx) * 0.5f + (if (i % 2 == 0) 3f else -3f) * density, railBot + 2.2f * density, bx + 2f * density, busY1)
                    strokePaint.strokeWidth = 0.85f * density
                    strokePaint.color = jumperPalette[(seed + 2) % jumperPalette.size]
                    canvas.drawPath(wirePath, strokePaint)

                    // Tiny exposed axial resistor between every pair (tan cylinder + color bands!)
                    val rx = (ax + bx) * 0.5f
                    val ry = cB - rowH * (0.10f + (if ((i + cIdx) % 2 == 0) 0.05f else -0.02f))
                    val rw = 5.4f * density * scale.coerceAtMost(1.25f)
                    val rh = 2.4f * density * scale.coerceAtMost(1.25f)
                    strokePaint.strokeWidth = 0.7f * density
                    strokePaint.color = 0xFFCBD5E1.toInt()
                    canvas.drawLine(rx - rw * 0.95f, ry, rx + rw * 0.95f, ry, strokePaint)
                    fillPaint.color = if ((i + cIdx) % 3 == 0) 0xFF60A5FA.toInt() else 0xFFD6B88C.toInt()
                    rect.set(rx - rw * 0.5f, ry - rh * 0.5f, rx + rw * 0.5f, ry + rh * 0.5f)
                    canvas.drawRoundRect(rect, 0.9f * density, 0.9f * density, fillPaint)
                    // Resistor color bands
                    fillPaint.color = 0xFFDC2626.toInt()
                    canvas.drawRect(rx - rw * 0.25f, ry - rh * 0.5f, rx - rw * 0.12f, ry + rh * 0.5f, fillPaint)
                    fillPaint.color = 0xFF7C2D12.toInt()
                    canvas.drawRect(rx + rw * 0.05f, ry - rh * 0.5f, rx + rw * 0.17f, ry + rh * 0.5f, fillPaint)

                    // Tiny shiny solder-blob beads at junctions
                    fillPaint.color = 0xFFE2E8F0.toInt()
                    canvas.drawCircle(ax + 3f * density, jY1, 1.05f * density, fillPaint)
                    canvas.drawCircle(bx - 3f * density, jY2, 1.05f * density, fillPaint)
                }
            }

            // Now draw every individual glass Nixie tube inside this half-cluster!
            val filamentBase = cfg.nixieColor
            val hotCore = mix(filamentBase, Color.WHITE, 0.74f)
            val glassTint = when (style) {
                "dark_cyber" -> 0x3A1E293B
                "brushed_brass" -> 0x24F59E0B
                "neon_ice" -> 0x28E0F2FE
                "vintage_bakelite" -> 0x26FB923C
                "freeform_wire" -> 0x1EE2E8F0
                else -> 0x22E2E8F0
            }

            for ((dIdx, dBox) in cluster.withIndex()) {
                val digitChar = dBox.digit
                val digitNum = digitChar - '0'
                val rawCx = dBox.left + dBox.width * 0.5f
                val cx = cCenterX + (rawCx - cCenterX) * spacing
                val keyTop = dBox.top + offY
                val keyBot = keyTop + dBox.height

                val widthFactor = when (style) {
                    "vintage_bakelite" -> 0.88f
                    "neon_ice" -> 0.64f
                    "freeform_wire" -> 0.74f
                    else -> 0.78f
                }
                val heightFactor = when (style) {
                    "neon_ice" -> 1.18f
                    "vintage_bakelite" -> 1.06f
                    "freeform_wire" -> 1.12f
                    else -> 1.10f
                }
                val tw = (dBox.width * widthFactor * scale).coerceIn(16f * density, 46f * density)
                val th = (rowH * heightFactor * scale).coerceIn(28f * density, 68f * density)
                val sockH = (5.8f * density * scale).coerceIn(4.0f * density, 9.5f * density)
                val botY = keyBot - rowH * 0.08f
                val tubeBot = botY - sockH * 0.45f
                // Only clamp at 0 when clipped inside KeyboardView; in full-height overlay let domes rise cleanly!
                val tubeTop = if (allowAboveZero) tubeBot - th else (tubeBot - th).coerceAtLeast(-2f * density)
                val tubeW = tw * 0.90f
                val tl = cx - tubeW * 0.5f
                val tr = cx + tubeW * 0.5f

                val tapBoost = if (digitFlareActive && lastDigit == digitNum) {
                    (1f - digitElapsed / 260f).let { it * it } * 0.85f
                } else 0f
                val litPower = (bright + reactBoost + tapBoost).coerceIn(0.35f, 2.2f)
                val glowAlpha = ((baseGlow * (0.55f + 0.35f * litPower)) * (if (tapBoost > 0.05f) 1.35f else 1f)).coerceIn(0f, 0.92f)

                // 1. Warm light puddle spilling down onto plinth/base
                if (spill > 0.02f) {
                    fillPaint.shader = null
                    fillPaint.color = withAlpha(filamentBase, (0.28f * spill * litPower).coerceAtMost(0.58f))
                    rect.set(cx - tw * 0.82f, tubeBot - 2f * density, cx + tw * 0.82f, botY + 8.5f * density * scale)
                    canvas.drawOval(rect, fillPaint)
                    fillPaint.color = withAlpha(hotCore, (0.20f * spill * litPower).coerceAtMost(0.45f))
                    rect.set(cx - tw * 0.45f, tubeBot, cx + tw * 0.45f, botY + 4.5f * density * scale)
                    canvas.drawOval(rect, fillPaint)
                }

                // 2. Soft ambient filament bloom radiating behind glass tube
                if (glowAlpha > 0.03f) {
                    fillPaint.shader = null
                    fillPaint.color = withAlpha(filamentBase, glowAlpha * 0.24f)
                    rect.set(tl - 4.5f * density, tubeTop - 2f * density, tr + 4.5f * density, tubeBot + 2f * density)
                    canvas.drawRoundRect(rect, tubeW * 0.6f, tubeW * 0.6f, fillPaint)
                }

                // 3. Cylindrical glass dome envelope (flat top exhaust nib for freeform_wire!)
                val crownR = if (style == "freeform_wire") tubeW * 0.30f else tubeW * 0.44f
                domePath.reset()
                rect.set(tl, tubeTop, tr, tubeBot)
                domePath.addRoundRect(
                    rect,
                    floatArrayOf(crownR, crownR, crownR, crownR, 3f * density, 3f * density, 3f * density, 3f * density),
                    Path.Direction.CW
                )
                fillPaint.shader = null
                fillPaint.color = if (style == "dark_cyber") 0xD2080B10.toInt() else if (style == "freeform_wire") 0xA8080A0D.toInt() else 0xB8090B0E.toInt()
                canvas.drawPath(domePath, fillPaint)
                fillPaint.color = glassTint
                canvas.drawPath(domePath, fillPaint)

                // Exhaust glass tip nib on top of classic Soviet IN-14 / freeform tubes
                if (style == "freeform_wire" || style == "walnut_in14") {
                    val nibW = tubeW * 0.14f
                    val nibH = 2.6f * density * scale.coerceAtMost(1.25f)
                    fillPaint.color = 0x88E2E8F0.toInt()
                    rect.set(cx - nibW * 0.5f, tubeTop - nibH * 0.72f, cx + nibW * 0.5f, tubeTop + 1f * density)
                    canvas.drawRoundRect(rect, nibW * 0.4f, nibW * 0.4f, fillPaint)
                }

                // 4. Fine dark wire anode mesh cage inside glass dome
                val meshTop = tubeTop + crownR * 0.55f
                val meshBot = tubeBot - 2.0f * density
                val meshL = tl + 2.4f * density
                val meshR = tr - 2.4f * density
                strokePaint.strokeWidth = 0.65f * density
                strokePaint.color = if (style == "dark_cyber") 0x3A64748B else 0x3A92400E
                var my = meshTop + 2.5f * density
                while (my < meshBot) {
                    canvas.drawLine(meshL, my, meshR, my, strokePaint)
                    my += 3.4f * density
                }
                var mx = meshL + 3.0f * density
                while (mx < meshR) {
                    canvas.drawLine(mx, meshTop, mx, meshBot, strokePaint)
                    mx += 3.6f * density
                }

                // 5. Internal warm reflection lining inside back of glass
                fillPaint.color = withAlpha(filamentBase, (0.14f * litPower).coerceAtMost(0.32f))
                rect.set(meshL, meshTop + 1f * density, meshR, meshBot)
                canvas.drawRoundRect(rect, 3f * density, 3f * density, fillPaint)

                // Freeform internal fine vertical lead wires visible rising from base pins inside the glass!
                if (style == "freeform_wire") {
                    strokePaint.strokeWidth = 0.7f * density
                    strokePaint.color = 0x6694A3B8
                    canvas.drawLine(tl + 3.2f * density, tubeBot, tl + 4.4f * density, meshTop + 6f * density, strokePaint)
                    canvas.drawLine(tr - 3.2f * density, tubeBot, tr - 4.4f * density, meshTop + 8f * density, strokePaint)
                }

                // 6. Faint unlit stacked digit silhouette
                val digitText = digitChar.toString()
                val textSize = (tubeW * 1.18f).coerceIn(13f * density, 30f * density)
                textPaint.textSize = textSize
                val fm = textPaint.fontMetrics
                val textY = (tubeTop + crownR * 0.45f + tubeBot) * 0.5f - (fm.ascent + fm.descent) * 0.5f
                textPaint.style = Paint.Style.STROKE
                textPaint.strokeWidth = 0.8f * density
                textPaint.color = 0x3378350F
                val ghostChar = if (digitNum == 9) "0" else (digitNum + 1).toString()
                canvas.drawText(ghostChar, cx + 0.9f * density, textY - 1.0f * density, textPaint)

                // 7. Triple-layer glowing neon filament numeral
                textPaint.style = Paint.Style.STROKE
                textPaint.strokeWidth = (3.8f * density * (0.85f + 0.15f * litPower)).coerceAtMost(6.0f * density)
                textPaint.color = withAlpha(filamentBase, (0.34f * litPower).coerceAtMost(0.70f))
                canvas.drawText(digitText, cx, textY, textPaint)
                textPaint.strokeWidth = 1.9f * density
                textPaint.color = withAlpha(filamentBase, 0.98f)
                canvas.drawText(digitText, cx, textY, textPaint)
                textPaint.style = Paint.Style.FILL
                textPaint.color = withAlpha(hotCore, (0.88f + 0.12f * tapBoost).coerceIn(0.65f, 1.0f))
                canvas.drawText(digitText, cx, textY, textPaint)

                // 8. Glass dome rim & vertical specular streaks
                strokePaint.strokeWidth = 1.05f * density
                strokePaint.color = when (style) {
                    "dark_cyber" -> 0x9994A3B8.toInt()
                    "neon_ice" -> 0xCCF0F9FF.toInt()
                    else -> 0xAAFFFFFF.toInt()
                }
                canvas.drawPath(domePath, strokePaint)
                strokePaint.strokeWidth = 1.45f * density
                strokePaint.color = 0x99FFFFFF.toInt()
                canvas.drawLine(tl + 2.6f * density, tubeTop + crownR * 0.85f, tl + 2.6f * density, tubeBot - 3.0f * density, strokePaint)
                strokePaint.strokeWidth = 0.8f * density
                strokePaint.color = withAlpha(filamentBase, 0.55f)
                canvas.drawLine(tr - 2.3f * density, tubeTop + crownR * 1.1f, tr - 2.3f * density, tubeBot - 3.5f * density, strokePaint)

                // 9. Socket collar (exposed pin-legs & ceramic ring for freeform_wire!)
                val sLeft = cx - tw * 0.52f
                val sRight = cx + tw * 0.52f
                val sTop = tubeBot - 1.2f * density
                val sBot = botY + 1.8f * density
                if (style == "freeform_wire") {
                    // Visible exposed wire pins dropping from glass bottom seal into open ceramic wafer
                    strokePaint.strokeWidth = 0.95f * density
                    strokePaint.color = 0xFFD97706.toInt()
                    for (p in -2..2) {
                        val px = cx + p * (tw * 0.17f)
                        canvas.drawLine(px, tubeBot - 0.5f * density, px + (if (p % 2 == 0) 0.4f else -0.4f) * density, sBot + 1.8f * density, strokePaint)
                    }
                    // Dark open phenolic/ceramic socket ring
                    fillPaint.color = 0xFF1F2329.toInt()
                    rect.set(sLeft + 1f * density, sTop + 0.5f * density, sRight - 1f * density, sBot - 0.5f * density)
                    canvas.drawRoundRect(rect, 1.8f * density, 1.8f * density, fillPaint)
                    strokePaint.strokeWidth = 0.8f * density
                    strokePaint.color = 0xFF92400E.toInt()
                    canvas.drawRoundRect(rect, 1.8f * density, 1.8f * density, strokePaint)
                    // Subtle stray angled jumper wire flicking upward on alternating tubes
                    if (dIdx % 2 == 0) {
                        strokePaint.strokeWidth = 0.9f * density
                        strokePaint.color = if (dIdx % 4 == 0) 0xFFEF4444.toInt() else 0xFFF59E0B.toInt()
                        wirePath.reset()
                        wirePath.moveTo(sLeft + 2f * density, sBot)
                        wirePath.quadTo(sLeft - 3.5f * density, sTop - 4f * density, sLeft + 1.5f * density, tubeBot - 6f * density)
                        canvas.drawPath(wirePath, strokePaint)
                    }
                } else {
                    fillPaint.shader = null
                    fillPaint.color = when (style) {
                        "brushed_brass" -> 0xFFD97706.toInt()
                        "dark_cyber" -> 0xFF334155.toInt()
                        "vintage_bakelite" -> 0xFF94A3B8.toInt()
                        else -> 0xFFCBD5E1.toInt()
                    }
                    rect.set(sLeft, sTop, sRight, sBot)
                    canvas.drawRoundRect(rect, 2.8f * density, 2.8f * density, fillPaint)
                    fillPaint.color = 0x881E293B.toInt()
                    rect.set(sLeft + 1f * density, sTop + (sBot - sTop) * 0.55f, sRight - 1f * density, sBot)
                    canvas.drawRoundRect(rect, 2.0f * density, 2.0f * density, fillPaint)
                    strokePaint.strokeWidth = 0.9f * density
                    strokePaint.color = 0xEEFFFFFF.toInt()
                    canvas.drawLine(sLeft + 2f * density, sTop + 0.8f * density, sRight - 2f * density, sTop + 0.8f * density, strokePaint)
                }
            }
        }

        if (digitFlareActive) {
            view?.postInvalidateOnAnimation()
        }
    }
}
