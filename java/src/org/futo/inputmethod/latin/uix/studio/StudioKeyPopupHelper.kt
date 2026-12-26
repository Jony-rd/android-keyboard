package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import org.futo.inputmethod.latin.uix.theme.KeyBackground

/**
 * 10 unique, crisp, high-visibility key-press popup styles + duration, scale & float height!
 * Draws strictly inside the visible floating badge region (respects KeyPreviewChoreographer's
 * bottomPadding so popups float cleanly ABOVE your thumb instead of stretching over the key).
 */
object StudioKeyPopupHelper {
    val styles: List<Pair<String, String>> = listOf(
        "keycap_3d" to "3D Keycap",
        "hud_reticle" to "HUD Reticle",
        "typewriter_stamp" to "Brass Stamp",
        "desk_bubble" to "Desk Bubble",
        "crt_chip" to "CRT Readout",
        "ribbon_banner" to "Pennant Tag",
        "holo_prism" to "Holo Prism",
        "gauge_dial" to "Gauge Tile",
        "comic_pop" to "Bold Pop",
        "stealth_rim" to "Stealth Rim",
        "classic" to "Classic",
        "hidden" to "Hidden"
    )

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    private fun mix(c1: Int, c2: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        val r = (((c1 ushr 16) and 0xFF) * (1f - k) + ((c2 ushr 16) and 0xFF) * k).toInt().coerceIn(0, 255)
        val g = (((c1 ushr 8) and 0xFF) * (1f - k) + ((c2 ushr 8) and 0xFF) * k).toInt().coerceIn(0, 255)
        val b = ((c1 and 0xFF) * (1f - k) + (c2 and 0xFF) * k).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun darken(c: Int, factor: Float): Int = mix(0xFF000000.toInt(), c, factor)
    private fun lighten(c: Int, amount: Float): Int = mix(c, 0xFFFFFFFF.toInt(), amount)

    @JvmStatic
    fun shouldHidePopup(context: Context): Boolean {
        return StudioConfigStore.get(context).popupStyle == "hidden"
    }

    @JvmStatic
    fun isCustomPopupActive(context: Context): Boolean {
        val s = StudioConfigStore.get(context).popupStyle
        return s != "classic" && s != "hidden"
    }

    @JvmStatic
    fun getPopupDurationMs(context: Context): Long {
        return StudioConfigStore.get(context).popupDurationMs.coerceIn(120f, 900f).toLong()
    }

    @JvmStatic
    fun getPopupScale(context: Context): Float {
        return StudioConfigStore.get(context).popupScale.coerceIn(0.8f, 1.7f)
    }

    @JvmStatic
    fun getPopupRisePx(context: Context): Int {
        val cfg = StudioConfigStore.get(context)
        val d = context.resources.displayMetrics.density
        return (cfg.popupRiseDp.coerceIn(0f, 28f) * d).toInt()
    }

    @JvmStatic
    fun resolveAccent(cfg: StudioDesignConfig): Int {
        return if (cfg.popupUseThemeAccent) cfg.splitShellLeftColor else cfg.popupAccentColor
    }

    @JvmStatic
    fun resolveForegroundColor(style: String, accent: Int): Int {
        return when (style) {
            "typewriter_stamp" -> 0xFF1F160E.toInt()
            "crt_chip" -> lighten(accent, 0.58f)
            "comic_pop" -> 0xFF0F172A.toInt()
            "desk_bubble" -> 0xFFFFFFFF.toInt()
            "keycap_3d" -> 0xFFF8FAFC.toInt()
            else -> 0xFFFFFFFF.toInt()
        }
    }

    fun buildDrawable(
        style: String,
        accent: Int,
        bgOpacity: Float,
        density: Float,
        bottomPaddingPx: Int = 0
    ): Drawable = PopupBadgeDrawable(style, accent, bgOpacity, density, bottomPaddingPx)

    @JvmStatic
    fun resolvePopupBackground(context: Context, fallback: KeyBackground): KeyBackground {
        return resolvePopupBackgroundWithPadding(context, fallback, 0)
    }

    @JvmStatic
    fun resolvePopupBackgroundWithPadding(
        context: Context,
        fallback: KeyBackground,
        bottomPaddingPx: Int
    ): KeyBackground {
        val cfg = StudioConfigStore.get(context)
        val style = cfg.popupStyle
        if (style == "classic" || style == "hidden") return fallback
        val density = context.resources.displayMetrics.density
        val accent = resolveAccent(cfg)
        val pad = (6f * density).toInt()
        val drawable = PopupBadgeDrawable(style, accent, cfg.popupBgOpacity.coerceIn(0.35f, 1f), density, bottomPaddingPx)
        return KeyBackground(
            foregroundColor = resolveForegroundColor(style, accent),
            outlineColor = null,
            padding = Rect(pad, pad, pad, pad),
            background = drawable
        )
    }

    private class PopupBadgeDrawable(
        private val style: String,
        private val accent: Int,
        private val bgOpacity: Float,
        private val density: Float,
        private val bottomPaddingPx: Int
    ) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val r = RectF()
        private val subR = RectF()
        private val path = Path()
        private var cachedL = 0f
        private var cachedT = 0f
        private var cachedR = 0f
        private var cachedB = 0f
        private var gradBody: LinearGradient? = null
        private var gradRim: LinearGradient? = null

        private fun ensureShaders(l: Float, t: Float, ri: Float, bt: Float) {
            if (gradBody != null && l == cachedL && t == cachedT && ri == cachedR && bt == cachedB) return
            cachedL = l; cachedT = t; cachedR = ri; cachedB = bt
            gradBody = when (style) {
                "keycap_3d" -> LinearGradient(
                    l, t, l, bt,
                    withAlpha(0xFF28313E.toInt(), bgOpacity),
                    withAlpha(0xFF131820.toInt(), bgOpacity),
                    Shader.TileMode.CLAMP
                )
                "desk_bubble" -> LinearGradient(
                    l, t, l, bt,
                    withAlpha(lighten(accent, 0.24f), bgOpacity),
                    withAlpha(darken(accent, 0.68f), bgOpacity),
                    Shader.TileMode.CLAMP
                )
                "typewriter_stamp" -> LinearGradient(
                    l, t, l, bt,
                    withAlpha(0xFFF6EEDB.toInt(), bgOpacity),
                    withAlpha(0xFFE5D3B3.toInt(), bgOpacity),
                    Shader.TileMode.CLAMP
                )
                "holo_prism" -> LinearGradient(
                    l, t, ri, bt,
                    withAlpha(0xFF111B2E.toInt(), bgOpacity),
                    withAlpha(0xFF0A0F1A.toInt(), bgOpacity),
                    Shader.TileMode.CLAMP
                )
                "ribbon_banner" -> LinearGradient(
                    l, t, l, bt,
                    withAlpha(0xFF222630.toInt(), bgOpacity),
                    withAlpha(0xFF101318.toInt(), bgOpacity),
                    Shader.TileMode.CLAMP
                )
                "gauge_dial" -> LinearGradient(
                    l, t, l, bt,
                    withAlpha(0xFF1B2330.toInt(), bgOpacity),
                    withAlpha(0xFF0C1017.toInt(), bgOpacity),
                    Shader.TileMode.CLAMP
                )
                "stealth_rim" -> LinearGradient(
                    l, t, l, bt,
                    withAlpha(0xFF151921.toInt(), bgOpacity),
                    withAlpha(0xFF0A0C10.toInt(), bgOpacity),
                    Shader.TileMode.CLAMP
                )
                else -> null
            }
            gradRim = LinearGradient(
                l, t, l, bt,
                withAlpha(0xFFFFFFFF.toInt(), 0.45f),
                withAlpha(accent, 0.90f),
                Shader.TileMode.CLAMP
            )
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.isEmpty) return
            val inset = 2.5f * density
            val usableBottom = if (bottomPaddingPx > 0 && b.height() > bottomPaddingPx + 20f * density) {
                (b.bottom - bottomPaddingPx).toFloat()
            } else {
                b.bottom.toFloat()
            }
            r.set(b.left + inset, b.top + inset, b.right - inset, (usableBottom - inset).coerceAtLeast(b.top + inset + 12f))
            if (r.width() <= 2f || r.height() <= 2f) return
            ensureShaders(r.left, r.top, r.right, r.bottom)
            paint.shader = null

            when (style) {
                "keycap_3d" -> {
                    val rad = 8f * density
                    val skirt = 5.5f * density
                    // Grounded shadow
                    paint.style = Paint.Style.FILL
                    paint.color = withAlpha(0xFF000000.toInt(), 0.48f)
                    subR.set(r.left + 0.5f * density, r.top + 3.5f * density, r.right - 0.5f * density, r.bottom + 2.2f * density)
                    canvas.drawRoundRect(subR, rad, rad, paint)
                    // Vertical 3D skirt wall
                    paint.color = withAlpha(darken(accent, 0.34f), bgOpacity)
                    canvas.drawRoundRect(r, rad, rad, paint)
                    // Elevated sculpted top cap
                    subR.set(r.left, r.top, r.right, (r.bottom - skirt).coerceAtLeast(r.top + 10f))
                    paint.shader = gradBody
                    canvas.drawRoundRect(subR, rad * 0.9f, rad * 0.9f, paint)
                    paint.shader = null
                    // Top bright bevel rim
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 1.25f * density
                    paint.shader = gradRim
                    canvas.drawRoundRect(subR, rad * 0.9f, rad * 0.9f, paint)
                    paint.shader = null
                }
                "hud_reticle" -> {
                    val rad = 4f * density
                    paint.style = Paint.Style.FILL
                    paint.color = withAlpha(0xFF070B12.toInt(), bgOpacity * 0.94f)
                    canvas.drawRoundRect(r, rad, rad, paint)
                    // Soft inner glow border
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 1.0f * density
                    paint.color = withAlpha(accent, 0.38f)
                    canvas.drawRoundRect(r, rad, rad, paint)
                    // Crisp L-shaped targeting corner brackets
                    val arm = minOf(r.width(), r.height()) * 0.24f
                    paint.strokeWidth = 2.0f * density
                    paint.strokeCap = Paint.Cap.SQUARE
                    paint.color = withAlpha(accent, 1.0f)
                    // TL
                    canvas.drawLine(r.left, r.top + arm, r.left, r.top, paint)
                    canvas.drawLine(r.left, r.top, r.left + arm, r.top, paint)
                    // TR
                    canvas.drawLine(r.right - arm, r.top, r.right, r.top, paint)
                    canvas.drawLine(r.right, r.top, r.right, r.top + arm, paint)
                    // BL
                    canvas.drawLine(r.left, r.bottom - arm, r.left, r.bottom, paint)
                    canvas.drawLine(r.left, r.bottom, r.left + arm, r.bottom, paint)
                    // BR
                    canvas.drawLine(r.right - arm, r.bottom, r.right, r.bottom, paint)
                    canvas.drawLine(r.right, r.bottom, r.right, r.bottom - arm, paint)
                    paint.strokeCap = Paint.Cap.ROUND
                    // Subtle micro crosshair ticks
                    paint.strokeWidth = 1.0f * density
                    paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.55f)
                    val cx = r.centerX()
                    canvas.drawLine(cx - 3f * density, r.bottom - 3.5f * density, cx + 3f * density, r.bottom - 3.5f * density, paint)
                }
                "typewriter_stamp" -> {
                    val rad = 6f * density
                    // Hard warm shadow
                    paint.style = Paint.Style.FILL
                    paint.color = withAlpha(0xFF2B1C10.toInt(), 0.55f)
                    subR.set(r.left + 1f * density, r.top + 3.2f * density, r.right + 1f * density, r.bottom + 2.5f * density)
                    canvas.drawRoundRect(subR, rad, rad, paint)
                    // Ivory paper body
                    paint.shader = gradBody
                    canvas.drawRoundRect(r, rad, rad, paint)
                    paint.shader = null
                    // Outer brass border
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 1.8f * density
                    paint.color = withAlpha(0xFFB45309.toInt(), 0.92f)
                    canvas.drawRoundRect(r, rad, rad, paint)
                    // Inner stamp double ring
                    val pad = 3.2f * density
                    subR.set(r.left + pad, r.top + pad, r.right - pad, r.bottom - pad)
                    paint.strokeWidth = 0.85f * density
                    paint.color = withAlpha(0xFF78350F.toInt(), 0.55f)
                    canvas.drawRoundRect(subR, (rad - 2f).coerceAtLeast(2f), (rad - 2f).coerceAtLeast(2f), paint)
                }
                "desk_bubble" -> {
                    val rad = minOf(r.width(), r.height()) * 0.44f
                    // Grounded desk shadow
                    paint.style = Paint.Style.FILL
                    paint.color = withAlpha(0xFF000000.toInt(), 0.42f)
                    subR.set(r.left + 0.5f * density, r.top + 4f * density, r.right - 0.5f * density, r.bottom + 2.5f * density)
                    canvas.drawRoundRect(subR, rad, rad, paint)
                    // Plump colored dome body
                    paint.shader = gradBody
                    canvas.drawRoundRect(r, rad, rad, paint)
                    paint.shader = null
                    // Top specular ridge
                    paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.36f)
                    subR.set(r.left + r.width() * 0.16f, r.top + 2.5f * density, r.right - r.width() * 0.16f, r.top + r.height() * 0.28f)
                    canvas.drawRoundRect(subR, rad, rad, paint)
                    // Rim highlight
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 1.3f * density
                    paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.48f)
                    canvas.drawRoundRect(r, rad, rad, paint)
                }
                "crt_chip" -> {
                    val rad = 5f * density
                    paint.style = Paint.Style.FILL
                    paint.color = withAlpha(0xFF04080D.toInt(), bgOpacity)
                    canvas.drawRoundRect(r, rad, rad, paint)
                    // Phosphor scanlines
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 0.7f * density
                    paint.color = withAlpha(accent, 0.16f)
                    var sy = r.top + 3f * density
                    while (sy < r.bottom - 2f * density) {
                        canvas.drawLine(r.left + 2f * density, sy, r.right - 2f * density, sy, paint)
                        sy += 3.2f * density
                    }
                    // Glowing bezel frame
                    paint.strokeWidth = 1.7f * density
                    paint.color = withAlpha(accent, 0.96f)
                    canvas.drawRoundRect(r, rad, rad, paint)
                }
                "ribbon_banner" -> {
                    val tail = 6.5f * density
                    val bodyB = (r.bottom - tail).coerceAtLeast(r.top + 12f)
                    val cx = r.centerX()
                    path.reset()
                    path.moveTo(r.left + 4f * density, r.top)
                    path.lineTo(r.right - 4f * density, r.top)
                    path.lineTo(r.right, r.top + 4f * density)
                    path.lineTo(r.right, bodyB)
                    path.lineTo(cx + 6.5f * density, bodyB)
                    path.lineTo(cx, r.bottom)
                    path.lineTo(cx - 6.5f * density, bodyB)
                    path.lineTo(r.left, bodyB)
                    path.lineTo(r.left, r.top + 4f * density)
                    path.close()
                    paint.style = Paint.Style.FILL
                    paint.shader = gradBody
                    canvas.drawPath(path, paint)
                    paint.shader = null
                    // Top accent bar stripe
                    paint.color = withAlpha(accent, 0.95f)
                    canvas.drawRect(r.left + 3f * density, r.top + 1.5f * density, r.right - 3f * density, r.top + 4.5f * density, paint)
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 1.2f * density
                    paint.color = withAlpha(accent, 0.85f)
                    canvas.drawPath(path, paint)
                }
                "holo_prism" -> {
                    val c = 7.5f * density
                    path.reset()
                    path.moveTo(r.left + c, r.top)
                    path.lineTo(r.right - c * 0.4f, r.top)
                    path.lineTo(r.right, r.top + c * 0.4f)
                    path.lineTo(r.right, r.bottom - c)
                    path.lineTo(r.right - c, r.bottom)
                    path.lineTo(r.left + c * 0.4f, r.bottom)
                    path.lineTo(r.left, r.bottom - c * 0.4f)
                    path.lineTo(r.left, r.top + c)
                    path.close()
                    paint.style = Paint.Style.FILL
                    paint.shader = gradBody
                    canvas.drawPath(path, paint)
                    paint.shader = null
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 3.0f * density
                    paint.color = withAlpha(accent, 0.28f)
                    canvas.drawPath(path, paint)
                    paint.strokeWidth = 1.4f * density
                    paint.shader = gradRim
                    canvas.drawPath(path, paint)
                    paint.shader = null
                }
                "gauge_dial" -> {
                    val rad = 7f * density
                    paint.style = Paint.Style.FILL
                    paint.shader = gradBody
                    canvas.drawRoundRect(r, rad, rad, paint)
                    paint.shader = null
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 1.1f * density
                    paint.color = withAlpha(0xFF64748B.toInt(), 0.72f)
                    canvas.drawRoundRect(r, rad, rad, paint)
                    // Bottom glowing LED meter strip
                    val barY = r.bottom - 5.5f * density
                    val barPad = 6f * density
                    paint.style = Paint.Style.FILL
                    paint.color = withAlpha(0xFF0A0D12.toInt(), 0.9f)
                    subR.set(r.left + barPad, barY, r.right - barPad, barY + 3f * density)
                    canvas.drawRoundRect(subR, 2f * density, 2f * density, paint)
                    paint.color = withAlpha(accent, 0.98f)
                    subR.set(r.left + barPad, barY, r.right - barPad, barY + 3f * density)
                    canvas.drawRoundRect(subR, 2f * density, 2f * density, paint)
                }
                "comic_pop" -> {
                    val rad = 7f * density
                    // Bold crisp hard offset shadow
                    paint.style = Paint.Style.FILL
                    paint.color = withAlpha(0xFF090D14.toInt(), 0.92f)
                    subR.set(r.left + 2.8f * density, r.top + 3.2f * density, r.right + 2.8f * density, r.bottom + 3.2f * density)
                    canvas.drawRoundRect(subR, rad, rad, paint)
                    // Bright crisp pop face
                    paint.color = withAlpha(lighten(accent, 0.45f), bgOpacity)
                    canvas.drawRoundRect(r, rad, rad, paint)
                    // Thick graphic border
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 2.2f * density
                    paint.color = 0xFF0F172A.toInt()
                    canvas.drawRoundRect(r, rad, rad, paint)
                }
                else -> { // "stealth_rim"
                    val rad = 8f * density
                    paint.style = Paint.Style.FILL
                    paint.shader = gradBody
                    canvas.drawRoundRect(r, rad, rad, paint)
                    paint.shader = null
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 1.15f * density
                    paint.color = withAlpha(0xFFFFFFFF.toInt(), 0.22f)
                    canvas.drawRoundRect(r, rad, rad, paint)
                    // Crisp bright top rim bar
                    paint.strokeWidth = 2.0f * density
                    paint.strokeCap = Paint.Cap.ROUND
                    paint.color = withAlpha(accent, 0.95f)
                    canvas.drawLine(r.left + rad, r.top + 0.8f * density, r.right - rad, r.top + 0.8f * density, paint)
                }
            }
        }

        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
