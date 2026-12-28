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

/**
 * Renders an authentic, glowing glass Nixie Tube rack over the keyboard's number row (1..0).
 * 6 distinct styles modeled after real IN-14 / IN-18 / IN-16 Nixie tube clocks:
 *  - walnut_in14      : Warm natural oak/walnut plinth + steel sockets + hex anode mesh + neon-orange digits
 *  - brushed_brass    : Steampunk brushed brass rail + hex bolts + amber chimneys + golden filaments
 *  - dark_cyber       : Stealth CNC anodized black base + smoked quartz tubes + crisp glowing wire digits
 *  - vintage_bakelite : Wide IN-18 bell tubes on dark reddish tube-amp bakelite strip + chrome trim
 *  - neon_ice         : Tall slim IN-16 crystal tubes on clear edge-lit acrylic bar
 *  - naked_socket     : Individual floating brushed chrome ceramic sockets (no connecting plinth!)
 */
object StudioNixieRowRenderer {

    val styles: List<Pair<String, String>> = listOf(
        "walnut_in14" to "Walnut Classic",
        "brushed_brass" to "Brushed Brass",
        "dark_cyber" to "Smoked Cyber",
        "vintage_bakelite" to "Bakelite Amp",
        "neon_ice" to "Crystal Acrylic",
        "naked_socket" to "Floating Sockets"
    )

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
    }
    private val rect = RectF()
    private val domePath = Path()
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
                else -> intArrayOf(0xFFC88D55.toInt(), 0xFF9F6736.toInt(), 0xFF6B421F.toInt()) // walnut_in14
            }
            cachedPlinthShader = LinearGradient(0f, top, 0f, bot, colors, null, Shader.TileMode.CLAMP)
        }
        return cachedPlinthShader!!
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
        val cfg = StudioConfigStore.get(context)
        if (!cfg.nixieEnabled) return
        val density = context.resources.displayMetrics.density

        // Locate visible single-digit number row keys (1..0) at the top of the keyboard
        digitKeys.clear()
        var minY = Int.MAX_VALUE
        for (k in keyboard.sortedKeys) {
            if (k.y < minY) minY = k.y
        }
        if (minY == Int.MAX_VALUE) return
        val topBand = minY + (keyboard.mOccupiedHeight * 0.14f).toInt().coerceAtLeast((36f * density).toInt())
        for (k in keyboard.sortedKeys) {
            val lbl = k.label
            if (k.y <= topBand && lbl.length == 1 && lbl[0] in '0'..'9') {
                digitKeys.add(k)
            }
        }
        if (digitKeys.size < 6) return

        val style = cfg.nixieStyle
        val scale = cfg.nixieScale.coerceIn(0.65f, 1.55f)
        val spacing = cfg.nixieSpacingScale.coerceIn(0.80f, 1.20f)
        val offY = cfg.nixieOffsetYDp.coerceIn(-20f, 20f) * density
        val baseGlow = cfg.nixieGlow.coerceIn(0f, 1f)
        val bright = cfg.nixieBrightness.coerceIn(0.4f, 1.6f)
        val spill = cfg.nixieBaseSpill.coerceIn(0f, 1f)

        // Speed-reactive warmth + individual digit flare on tap
        val reactStrength = if (cfg.lightsReactToTyping) cfg.lightsReactiveStrength.coerceIn(0f, 1.2f) else 0f
        val energy = if (reactStrength > 0.01f) StudioTapRippleController.getTypingEnergy() else 0f
        val reactBoost = energy * reactStrength * 0.55f

        val now = SystemClock.uptimeMillis()
        val lastDigit = StudioTapRippleController.getLastDigitTapped()
        val digitElapsed = now - StudioTapRippleController.getLastDigitTapMs()
        val digitFlareActive = lastDigit in 0..9 && digitElapsed in 0L..260L

        // Row geometry
        var rowL = Float.MAX_VALUE
        var rowR = -Float.MAX_VALUE
        var rowT = Float.MAX_VALUE
        var rowB = -Float.MAX_VALUE
        for (k in digitKeys) {
            val l = (k.drawX + padLeft).toFloat()
            val t = (k.y + padTop).toFloat() + offY
            val r = l + k.drawWidth
            val b = t + k.height
            if (l < rowL) rowL = l
            if (r > rowR) rowR = r
            if (t < rowT) rowT = t
            if (b > rowB) rowB = b
        }
        val rowCenterX = (rowL + rowR) * 0.5f
        val rowH = (rowB - rowT).coerceAtLeast(24f * density)

        // Optional connecting plinth base bar right below/behind the tubes (matching the attached photo!)
        val showBase = cfg.nixieShowBase && style != "naked_socket"
        val plinthTop = rowB - rowH * 0.25f
        val plinthBot = rowB + (5.2f * density * scale).coerceAtMost(9.5f * density)
        if (showBase) {
            val plinthPad = 7.5f * density * scale
            val pLeft = (rowL - plinthPad).coerceAtLeast(2f * density)
            val pRight = (rowR + plinthPad).coerceAtMost(canvas.width - 2f * density)
            val rad = if (style == "vintage_bakelite" || style == "brushed_brass") 4.5f * density else 6.0f * density

            // Drop shadow under plinth
            fillPaint.shader = null
            fillPaint.color = 0xAA020407.toInt()
            rect.set(pLeft, plinthTop + 2.2f * density, pRight, plinthBot + 2.8f * density)
            canvas.drawRoundRect(rect, rad, rad, fillPaint)

            // Rich plinth body (walnut wood / brushed brass / CNC black / bakelite / crystal acrylic)
            rect.set(pLeft, plinthTop, pRight, plinthBot)
            fillPaint.shader = getPlinthShader(style, plinthTop, plinthBot)
            canvas.drawRoundRect(rect, rad, rad, fillPaint)
            fillPaint.shader = null

            // Subtle wood grain lines for walnut_in14
            if (style == "walnut_in14") {
                strokePaint.strokeWidth = 0.8f * density
                strokePaint.color = 0x263E230F
                var gy = plinthTop + 3.0f * density
                while (gy < plinthBot - 1.5f * density) {
                    canvas.drawLine(pLeft + 6f * density, gy, pRight - 6f * density, gy + 0.6f * density, strokePaint)
                    gy += 3.6f * density
                }
            }

            // Edge highlight & trim for realism
            strokePaint.strokeWidth = 1.0f * density
            strokePaint.color = when (style) {
                "neon_ice" -> withAlpha(cfg.nixieColor, 0.72f)
                "brushed_brass" -> 0xFFFDE68A.toInt()
                "vintage_bakelite" -> 0xFFCBD5E1.toInt()
                "dark_cyber" -> 0x8864748B.toInt()
                else -> 0x66FDE68A
            }
            canvas.drawRoundRect(rect, rad, rad, strokePaint)

            // Corner brass bolts for brushed_brass
            if (style == "brushed_brass") {
                fillPaint.color = 0xFF3F2D0E.toInt()
                listOf(pLeft + 4.5f * density, pRight - 4.5f * density).forEach { bx ->
                    canvas.drawCircle(bx, (plinthTop + plinthBot) * 0.5f, 1.8f * density, fillPaint)
                }
            }
        }

        // Draw each individual glowing glass Nixie tube!
        val filamentBase = cfg.nixieColor
        val hotCore = mix(filamentBase, Color.WHITE, 0.74f)
        val glassTint = when (style) {
            "dark_cyber" -> 0x3A1E293B
            "brushed_brass" -> 0x24F59E0B
            "neon_ice" -> 0x28E0F2FE
            "vintage_bakelite" -> 0x26FB923C
            else -> 0x22E2E8F0
        }

        for (k in digitKeys) {
            val digitChar = k.label[0]
            val digitNum = digitChar - '0'
            val rawCx = (k.drawX + padLeft + k.drawWidth * 0.5f)
            val cx = rowCenterX + (rawCx - rowCenterX) * spacing
            val keyTop = (k.y + padTop).toFloat() + offY
            val keyBot = keyTop + k.height

            val widthFactor = when (style) {
                "vintage_bakelite" -> 0.88f
                "neon_ice" -> 0.64f
                else -> 0.78f
            }
            val heightFactor = when (style) {
                "neon_ice" -> 1.18f
                "vintage_bakelite" -> 1.06f
                else -> 1.10f
            }
            val tw = (k.drawWidth * widthFactor * scale).coerceIn(16f * density, 46f * density)
            val th = (rowH * heightFactor * scale).coerceIn(28f * density, 68f * density)
            val sockH = (5.8f * density * scale).coerceIn(4.0f * density, 9.5f * density)
            val botY = keyBot - rowH * 0.08f
            val tubeBot = botY - sockH * 0.45f
            val tubeTop = (tubeBot - th).coerceAtLeast(-2f * density)
            val tubeW = tw * 0.90f
            val tl = cx - tubeW * 0.5f
            val tr = cx + tubeW * 0.5f

            val tapBoost = if (digitFlareActive && lastDigit == digitNum) {
                (1f - digitElapsed / 260f).let { it * it } * 0.85f
            } else 0f
            val litPower = (bright + reactBoost + tapBoost).coerceIn(0.35f, 2.2f)
            val glowAlpha = ((baseGlow * (0.55f + 0.35f * litPower)) * (if (tapBoost > 0.05f) 1.35f else 1f)).coerceIn(0f, 0.92f)

            // 1. Warm light puddle spilling down onto the wood/metal plinth (signature look from photo!)
            if (spill > 0.02f) {
                fillPaint.shader = null
                fillPaint.color = withAlpha(filamentBase, (0.28f * spill * litPower).coerceAtMost(0.58f))
                rect.set(cx - tw * 0.82f, tubeBot - 2f * density, cx + tw * 0.82f, botY + 8.5f * density * scale)
                canvas.drawOval(rect, fillPaint)
                fillPaint.color = withAlpha(hotCore, (0.20f * spill * litPower).coerceAtMost(0.45f))
                rect.set(cx - tw * 0.45f, tubeBot, cx + tw * 0.45f, botY + 4.5f * density * scale)
                canvas.drawOval(rect, fillPaint)
            }

            // 2. Soft ambient filament bloom radiating behind the glass tube
            if (glowAlpha > 0.03f) {
                fillPaint.shader = null
                fillPaint.color = withAlpha(filamentBase, glowAlpha * 0.24f)
                rect.set(tl - 4.5f * density, tubeTop - 2f * density, tr + 4.5f * density, tubeBot + 2f * density)
                canvas.drawRoundRect(rect, tubeW * 0.6f, tubeW * 0.6f, fillPaint)
            }

            // 3. Cylindrical glass dome envelope
            val crownR = tubeW * 0.44f
            domePath.reset()
            rect.set(tl, tubeTop, tr, tubeBot)
            domePath.addRoundRect(
                rect,
                floatArrayOf(crownR, crownR, crownR, crownR, 3f * density, 3f * density, 3f * density, 3f * density),
                Path.Direction.CW
            )
            fillPaint.shader = null
            fillPaint.color = if (style == "dark_cyber") 0xD2080B10.toInt() else 0xB8090B0E.toInt()
            canvas.drawPath(domePath, fillPaint)
            fillPaint.color = glassTint
            canvas.drawPath(domePath, fillPaint)

            // 4. Fine dark wire anode mesh cage inside the glass dome (exact signature of real Nixies!)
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

            // 5. Internal warm orange reflection lining the inside back of the glass
            fillPaint.color = withAlpha(filamentBase, (0.14f * litPower).coerceAtMost(0.32f))
            rect.set(meshL, meshTop + 1f * density, meshR, meshBot)
            canvas.drawRoundRect(rect, 3f * density, 3f * density, fillPaint)

            // 6. Faint unlit stacked digit silhouette behind the active glowing filament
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

            // 7. TRIPLE-LAYER glowing neon filament numeral!
            // Outer hazy warm halo stroke
            textPaint.style = Paint.Style.STROKE
            textPaint.strokeWidth = (3.8f * density * (0.85f + 0.15f * litPower)).coerceAtMost(6.0f * density)
            textPaint.color = withAlpha(filamentBase, (0.34f * litPower).coerceAtMost(0.70f))
            canvas.drawText(digitText, cx, textY, textPaint)
            // Vibrant saturated glowing cathode wire
            textPaint.strokeWidth = 1.9f * density
            textPaint.color = withAlpha(filamentBase, 0.98f)
            canvas.drawText(digitText, cx, textY, textPaint)
            // Razor-sharp white-hot tungsten filament core!
            textPaint.style = Paint.Style.FILL
            textPaint.color = withAlpha(hotCore, (0.88f + 0.12f * tapBoost).coerceIn(0.65f, 1.0f))
            canvas.drawText(digitText, cx, textY, textPaint)

            // 8. Glass dome rim & vertical specular light reflections (makes it pop like real glass!)
            strokePaint.strokeWidth = 1.05f * density
            strokePaint.color = when (style) {
                "dark_cyber" -> 0x9994A3B8.toInt()
                "neon_ice" -> 0xCCF0F9FF.toInt()
                else -> 0xAAFFFFFF.toInt()
            }
            canvas.drawPath(domePath, strokePaint)
            // Left curved glare streak
            strokePaint.strokeWidth = 1.45f * density
            strokePaint.color = 0x99FFFFFF.toInt()
            canvas.drawLine(tl + 2.6f * density, tubeTop + crownR * 0.85f, tl + 2.6f * density, tubeBot - 3.0f * density, strokePaint)
            // Subtle right counter-reflection
            strokePaint.strokeWidth = 0.8f * density
            strokePaint.color = withAlpha(filamentBase, 0.55f)
            canvas.drawLine(tr - 2.3f * density, tubeTop + crownR * 1.1f, tr - 2.3f * density, tubeBot - 3.5f * density, strokePaint)

            // 9. Brushed steel / copper / chrome circular socket collar sitting flush on plinth!
            val sLeft = cx - tw * 0.52f
            val sRight = cx + tw * 0.52f
            val sTop = tubeBot - 1.2f * density
            val sBot = botY + 1.8f * density
            fillPaint.shader = null
            fillPaint.color = when (style) {
                "brushed_brass" -> 0xFFD97706.toInt()
                "dark_cyber" -> 0xFF334155.toInt()
                "vintage_bakelite" -> 0xFF94A3B8.toInt()
                else -> 0xFFCBD5E1.toInt()
            }
            rect.set(sLeft, sTop, sRight, sBot)
            canvas.drawRoundRect(rect, 2.8f * density, 2.8f * density, fillPaint)
            // Dark recessed socket groove
            fillPaint.color = 0x881E293B.toInt()
            rect.set(sLeft + 1f * density, sTop + (sBot - sTop) * 0.55f, sRight - 1f * density, sBot)
            canvas.drawRoundRect(rect, 2.0f * density, 2.0f * density, fillPaint)
            // Crisp specular top lip on socket collar
            strokePaint.strokeWidth = 0.9f * density
            strokePaint.color = 0xEEFFFFFF.toInt()
            canvas.drawLine(sLeft + 2f * density, sTop + 0.8f * density, sRight - 2f * density, sTop + 0.8f * density, strokePaint)
        }

        // Only keep animating while a tapped digit is still flaring down!
        if (digitFlareActive) {
            view?.postInvalidateOnAnimation()
        }
    }
}
