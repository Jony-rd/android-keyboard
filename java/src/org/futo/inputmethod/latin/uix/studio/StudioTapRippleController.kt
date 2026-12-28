package org.futo.inputmethod.latin.uix.studio

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import org.futo.inputmethod.keyboard.Key
import org.futo.inputmethod.keyboard.Keyboard
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight animated tap ripple / water-drop wave / spark splash renderer.
 * Draws directly onto KeyboardView's canvas and stops invalidating immediately when idle.
 */
object StudioTapRippleController {
    val styles: List<Pair<String, String>> = listOf(
        "water_ripple" to "Water Drop",
        "neon_ring" to "Neon Ring",
        "energy_splash" to "Splash Burst",
        "glass_pulse" to "Glass Pulse",
        "off" to "Off"
    )

    private class Ripple(
        val cx: Float,
        val cy: Float,
        val halfW: Float,
        val halfH: Float,
        val startMs: Long,
        val durationMs: Float,
        val color: Int,
        val style: String,
        val sizeScale: Float,
        val intensity: Float,
        val seed: Int
    )

    private val ripples = ArrayList<Ripple>(16)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var nextSeed = 1
    private val beaconPath = Path()
    @Volatile private var lastRowY = -1f
    @Volatile private var lastRowH = 0f
    @Volatile private var lastRowMs = 0L
    @Volatile private var lastTapAccent = 0xFF1F6E73.toInt()
    @Volatile private var typingEnergy = 0f
    @Volatile private var lastEnergyMs = 0L
    @Volatile private var lastDigitTapped = -1
    @Volatile private var lastDigitTapMs = 0L
    private var lastKeyTapMs = 0L

    @JvmStatic
    fun getTypingEnergy(): Float {
        if (typingEnergy <= 0.01f) return 0f
        val idle = (SystemClock.uptimeMillis() - lastEnergyMs).coerceAtLeast(0L)
        val decayed = typingEnergy * kotlin.math.exp((-idle / 900.0)).toFloat()
        if (decayed <= 0.015f) {
            typingEnergy = 0f
            return 0f
        }
        return decayed.coerceIn(0f, 1f)
    }

    @JvmStatic
    fun getLastDigitTapped(): Int = lastDigitTapped

    @JvmStatic
    fun getLastDigitTapMs(): Long = lastDigitTapMs

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    private fun resolveColor(cfg: StudioDesignConfig): Int =
        if (cfg.tapEffectUseAccent) cfg.splitDividerColor else cfg.tapEffectColor

    @JvmStatic
    fun trigger(view: View, key: Key, paddingLeft: Int, paddingTop: Int) {
        val cfg = StudioConfigStore.get(view.context)
        val nowMs = SystemClock.uptimeMillis()
        lastRowY = (key.y + paddingTop).toFloat()
        lastRowH = key.height.toFloat()
        lastRowMs = nowMs
        lastTapAccent = if (cfg.tapEffectUseAccent) cfg.splitShellLeftColor else cfg.tapEffectColor
        val dt = (nowMs - lastKeyTapMs).coerceIn(30L, 1200L)
        lastKeyTapMs = nowMs
        val burst = (190f / dt.toFloat()).coerceIn(0.18f, 0.55f)
        typingEnergy = (typingEnergy * 0.72f + burst).coerceIn(0f, 1.0f)
        lastEnergyMs = nowMs
        val lbl = key.label
        if (lbl.length == 1 && lbl[0] in '0'..'9') {
            lastDigitTapped = lbl[0] - '0'
            lastDigitTapMs = nowMs
        }
        if (cfg.lightsReactToTyping) {
            StudioReactiveBus.pushEnergy(typingEnergy)
        }
        val anyExtra = cfg.activeRowHighlightEnabled || cfg.splitGapBeaconEnabled
        if (!cfg.tapEffectEnabled || cfg.tapEffectStyle == "off") {
            if (anyExtra) view.postInvalidateOnAnimation()
            return
        }

        val cx = key.drawX + paddingLeft + key.drawWidth * 0.5f
        val cy = key.y + paddingTop + key.height * 0.5f
        val hw = key.drawWidth * 0.5f
        val hh = key.height * 0.5f
        val now = SystemClock.uptimeMillis()

        synchronized(ripples) {
            if (ripples.size >= 14) ripples.removeAt(0)
            ripples.add(
                Ripple(
                    cx = cx,
                    cy = cy,
                    halfW = hw,
                    halfH = hh,
                    startMs = now,
                    durationMs = cfg.tapEffectDurationMs.coerceIn(180f, 700f),
                    color = resolveColor(cfg),
                    style = cfg.tapEffectStyle,
                    sizeScale = cfg.tapEffectSize.coerceIn(0.6f, 2.2f),
                    intensity = cfg.tapEffectAlpha.coerceIn(0.15f, 1.0f),
                    seed = nextSeed++
                )
            )
        }
        view.postInvalidateOnAnimation()
    }

    @JvmStatic
    fun draw(view: View, canvas: Canvas, density: Float) {
        val snapshot: List<Ripple>
        val now = SystemClock.uptimeMillis()
        synchronized(ripples) {
            if (ripples.isEmpty()) return
            val it = ripples.iterator()
            while (it.hasNext()) {
                val r = it.next()
                if ((now - r.startMs) >= r.durationMs) it.remove()
            }
            if (ripples.isEmpty()) return
            snapshot = ArrayList(ripples)
        }

        for (r in snapshot) {
            val rawT = ((now - r.startMs) / r.durationMs).coerceIn(0f, 1f)
            // Fast silky ease-out curve
            val ease = 1f - (1f - rawT) * (1f - rawT) * (1f - rawT)
            val fade = (1f - rawT) * (1f - rawT * 0.35f) * r.intensity
            val baseR = maxOf(r.halfW, r.halfH) * 1.15f * r.sizeScale

            when (r.style) {
                "water_ripple" -> {
                    val rad = baseR * (0.28f + 0.92f * ease)
                    // Soft translucent droplet flash inside
                    paint.style = Paint.Style.FILL
                    paint.shader = RadialGradient(
                        r.cx, r.cy, rad.coerceAtLeast(4f),
                        intArrayOf(
                            withAlpha(0xFFFFFFFF.toInt(), fade * 0.28f),
                            withAlpha(r.color, fade * 0.22f),
                            withAlpha(r.color, 0f)
                        ),
                        floatArrayOf(0f, 0.55f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawCircle(r.cx, r.cy, rad, paint)
                    paint.shader = null
                    // Crisp bright water ring + faint second echo wave
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = (2.6f - 1.6f * ease) * density
                    paint.color = withAlpha(0xFFFFFFFF.toInt(), fade * 0.78f)
                    canvas.drawCircle(r.cx, r.cy, rad * 0.94f, paint)
                    if (rawT > 0.14f) {
                        val r2 = baseR * (0.18f + 0.72f * (ease - 0.1f).coerceAtLeast(0f))
                        paint.strokeWidth = 1.6f * density
                        paint.color = withAlpha(r.color, fade * 0.65f)
                        canvas.drawCircle(r.cx, r.cy, r2, paint)
                    }
                }

                "neon_ring" -> {
                    val rad = baseR * (0.30f + 0.96f * ease)
                    paint.shader = null
                    paint.style = Paint.Style.STROKE
                    // Wide glowing halo ring
                    paint.strokeWidth = (7.5f - 4.0f * ease) * density
                    paint.color = withAlpha(r.color, fade * 0.36f)
                    canvas.drawCircle(r.cx, r.cy, rad, paint)
                    // Bright crisp neon core ring
                    paint.strokeWidth = (2.5f - 1.2f * ease) * density
                    paint.color = withAlpha(r.color, fade * 0.98f)
                    canvas.drawCircle(r.cx, r.cy, rad, paint)
                    // White-hot inner edge
                    paint.strokeWidth = 1.0f * density
                    paint.color = withAlpha(0xFFFFFFFF.toInt(), fade * 0.85f)
                    canvas.drawCircle(r.cx, r.cy, rad * 0.96f, paint)
                }

                "energy_splash" -> {
                    val rad = baseR * (0.25f + 0.95f * ease)
                    paint.shader = null
                    paint.style = Paint.Style.FILL
                    val count = 8
                    val phaseOffset = (r.seed % 12) * 0.26f
                    for (i in 0 until count) {
                        val angle = phaseOffset + i * (2.0 * Math.PI / count).toFloat()
                        val distScale = if (i % 2 == 0) 1.0f else 0.74f
                        val dist = rad * distScale
                        val sx = r.cx + cos(angle) * dist
                        val sy = r.cy + sin(angle) * dist
                        val dotR = (if (i % 2 == 0) 3.4f else 2.3f) * density * (1f - ease * 0.65f)
                        paint.color = withAlpha(if (i % 2 == 0) r.color else 0xFFFFFFFF.toInt(), fade * 0.95f)
                        canvas.drawCircle(sx, sy, dotR.coerceAtLeast(0.8f), paint)
                    }
                    // Tiny central spark ring
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 1.8f * density * (1f - ease * 0.6f)
                    paint.color = withAlpha(r.color, fade * 0.75f)
                    canvas.drawCircle(r.cx, r.cy, rad * 0.55f, paint)
                }

                "glass_pulse" -> {
                    val pad = 4f * density * ease * r.sizeScale
                    rect.set(r.cx - r.halfW - pad, r.cy - r.halfH - pad, r.cx + r.halfW + pad, r.cy + r.halfH + pad)
                    val corner = (10f + 6f * ease) * density
                    paint.shader = null
                    paint.style = Paint.Style.FILL
                    paint.color = withAlpha(0xFFFFFFFF.toInt(), fade * 0.22f)
                    canvas.drawRoundRect(rect, corner, corner, paint)
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 2.0f * density
                    paint.color = withAlpha(r.color, fade * 0.85f)
                    canvas.drawRoundRect(rect, corner, corner, paint)
                }
            }
        }
        view.postInvalidateOnAnimation()
    }

    /**
     * Draws subtle cyberdeck micro-feedback:
     * 1) Active Row Laser Guide — crisp soft rail under the row you just tapped
     * 2) Center Gap Typing Beacon — pulsing diamond crosshair inside the split gap
     * 3) Live Typing Energy Bar — razor-thin speed LED along the top keyboard edge
     */
    @JvmStatic
    fun drawFeedback(
        view: View,
        canvas: Canvas,
        keyboard: Keyboard?,
        padLeft: Int,
        padTop: Int,
        density: Float
    ) {
        val cfg = StudioConfigStore.get(view.context)
        val now = SystemClock.uptimeMillis()
        var keepAnimating = false
        val accent = lastTapAccent

        // 1. Active Row Laser Guide
        if (cfg.activeRowHighlightEnabled && lastRowH > 0f) {
            val age = now - lastRowMs
            if (age in 0..420L) {
                keepAnimating = true
                val t = 1f - (age / 420f)
                val alpha = t * t * 0.72f
                val ry = lastRowY + lastRowH + 0.5f * density
                val w = view.width.toFloat().coerceAtLeast(1f)
                paint.shader = null
                paint.style = Paint.Style.STROKE
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeWidth = 3.2f * density
                paint.color = withAlpha(accent, alpha * 0.34f)
                canvas.drawLine(padLeft.toFloat(), ry, w - padLeft.toFloat(), ry, paint)
                paint.strokeWidth = 1.25f * density
                paint.color = withAlpha(accent, alpha)
                canvas.drawLine(padLeft.toFloat(), ry, w - padLeft.toFloat(), ry, paint)
            }
        }

        // 2. Center Gap Typing Beacon (only on true Split keyboards!)
        if (cfg.splitGapBeaconEnabled && keyboard != null && keyboard.mId.mIsSplitLayout) {
            val age = now - lastRowMs
            val gap = StudioSplitDividerRenderer.findSplitGapBounds(keyboard, density)
            if (gap != null) {
                val cx = gap.centerX() + padLeft
                val cy = gap.centerY() + padTop
                val pulse = if (age in 0..320L) {
                    keepAnimating = true
                    (1f - age / 320f).let { it * it }
                } else 0f
                val sz = (3.8f + 3.2f * pulse) * density
                beaconPath.reset()
                beaconPath.moveTo(cx, cy - sz)
                beaconPath.lineTo(cx + sz, cy)
                beaconPath.lineTo(cx, cy + sz)
                beaconPath.lineTo(cx - sz, cy)
                beaconPath.close()
                paint.shader = null
                if (pulse > 0.02f) {
                    paint.style = Paint.Style.FILL
                    paint.color = withAlpha(accent, 0.36f * pulse)
                    canvas.drawCircle(cx, cy, sz * 1.9f, paint)
                }
                paint.style = Paint.Style.FILL
                paint.color = withAlpha(accent, 0.25f + 0.72f * pulse)
                canvas.drawPath(beaconPath, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 0.9f * density
                paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.28f + 0.65f * pulse)
                canvas.drawPath(beaconPath, paint)
            }
        }

        // 3. Removed per user request (thin glow bar above number row permanently disabled)
        if (false && cfg.typingEnergyBarEnabled && typingEnergy > 0.01f) {
            val idle = (now - lastEnergyMs).coerceAtLeast(0L)
            val decayed = typingEnergy * kotlin.math.exp((-idle / 950.0)).toFloat()
            if (decayed > 0.02f) {
                keepAnimating = true
                val vw = view.width.toFloat().coerceAtLeast(1f)
                val barW = vw * (0.14f + 0.78f * decayed.coerceIn(0f, 1f))
                val barL = (vw - barW) * 0.5f
                val barH = (1.8f + 1.1f * decayed) * density
                paint.shader = null
                paint.style = Paint.Style.FILL
                paint.color = withAlpha(accent, 0.30f * decayed)
                canvas.drawRect(barL - 4f * density, 0f, barL + barW + 4f * density, barH + 1.8f * density, paint)
                paint.color = withAlpha(accent, 0.88f * (0.35f + 0.65f * decayed))
                canvas.drawRect(barL, 0f, barL + barW, barH, paint)
            } else {
                typingEnergy = 0f
            }
        }

        if (cfg.lightsReactToTyping && typingEnergy > 0.01f) {
            val e = getTypingEnergy()
            StudioReactiveBus.pushEnergy(e)
            if (e > 0.02f) keepAnimating = true
        }
        if (keepAnimating) {
            view.postInvalidateOnAnimation()
        }
    }
}
