package org.futo.inputmethod.latin.uix.theme

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable

/**
 * Physical 3D sculpted keycap drawable with real vertical skirt/side wall thickness,
 * beveled top face, concave/pillowed shading, grounded contact shadow, and realistic
 * press travel straight down into the keyboard tray.
 *
 * Performance: caches all Linear/RadialGradient shaders by bounds so steady-state
 * typing allocates ZERO objects per frame.
 */
class SculptedKeycapDrawable(
    private val style: String,
    private val cornerRadiusPx: Float,
    private val depthPx: Float,
    private val bevelStrength: Float,
    private val baseColor: Int,
    private val accentColor: Int,
    private val pressed: Boolean,
    private val isAccentKey: Boolean = false,
    private val density: Float = 2.6f,
    private val rimMode: String = "classic",
    private val rimStrength: Float = 0.65f
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val baseRect = RectF()
    private val skirtRect = RectF()
    private val topRect = RectF()
    private val innerRect = RectF()
    private val shadowRect = RectF()

    // Cached shaders keyed by bounds (zero allocations per frame while typing!)
    private var cL = 0
    private var cT = 0
    private var cR = 0
    private var cB = 0
    private var hasCache = false
    private var cRimMode = ""
    private var cRimStr = -1f
    private var skirtGrad: Shader? = null
    private var cheekGrad: Shader? = null
    private var topGrad: Shader? = null
    private var contourGrad: Shader? = null
    private var rimGrad: Shader? = null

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

    private fun darken(color: Int, factor: Float): Int = mix(0xFF000000.toInt(), color, factor)
    private fun lighten(color: Int, amount: Float): Int = mix(color, 0xFFFFFFFF.toInt(), amount)

    private fun ensureShaders(
        b: Rect,
        bodyColor: Int,
        bev: Float,
        effDepth: Float,
        remainingSkirt: Float
    ) {
        val rStr = rimStrength.coerceIn(0f, 1f)
        if (hasCache && b.left == cL && b.top == cT && b.right == cR && b.bottom == cB &&
            cRimMode == rimMode && kotlin.math.abs(cRimStr - rStr) < 0.01f) return
        cL = b.left; cT = b.top; cR = b.right; cB = b.bottom
        cRimMode = rimMode; cRimStr = rStr
        hasCache = true

        if (style != "flat_solid" && remainingSkirt > 0.4f) {
            val wallMid = when (rimMode) {
                "silver" -> mix(bodyColor, 0xFFCBD5E1.toInt(), 0.25f + 0.45f * rStr)
                "gunmetal" -> mix(bodyColor, 0xFF64748B.toInt(), 0.22f + 0.38f * rStr)
                "accent" -> mix(bodyColor, accentColor, 0.25f + 0.45f * rStr)
                else -> darken(bodyColor, if (style == "machined_metal") 0.72f else 0.66f)
            }
            val wallDark = when (rimMode) {
                "silver" -> mix(bodyColor, 0xFF94A3B8.toInt(), 0.20f + 0.35f * rStr)
                "gunmetal" -> mix(bodyColor, 0xFF475569.toInt(), 0.20f + 0.30f * rStr)
                "accent" -> mix(bodyColor, accentColor, 0.16f + 0.32f * rStr)
                else -> darken(bodyColor, if (style == "pillowed_toy") 0.68f else 0.56f)
            }
            val wallDeep = when (rimMode) {
                "silver" -> mix(0xFF334155.toInt(), 0xFFCBD5E1.toInt(), 0.30f * rStr)
                "gunmetal" -> mix(0xFF1E293B.toInt(), 0xFF64748B.toInt(), 0.28f * rStr)
                "accent" -> mix(0xFF0F172A.toInt(), accentColor, 0.32f * rStr)
                else -> darken(bodyColor, 0.38f)
            }
            skirtGrad = LinearGradient(
                skirtRect.left, skirtRect.top, skirtRect.left, skirtRect.bottom,
                intArrayOf(wallMid, wallDark, wallDeep),
                floatArrayOf(0f, 0.62f, 1f),
                Shader.TileMode.CLAMP
            )
            cheekGrad = if (bev > 0.12f) {
                LinearGradient(
                    skirtRect.left, skirtRect.bottom, skirtRect.right, skirtRect.bottom,
                    intArrayOf(
                        withAlpha(0xFFFFFFFF.toInt(), 0.18f * bev),
                        withAlpha(0xFF000000.toInt(), 0.26f),
                        withAlpha(0xFFFFFFFF.toInt(), 0.16f * bev)
                    ),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
            } else null
        } else {
            skirtGrad = null
            cheekGrad = null
        }

        val topLight = lighten(bodyColor, when (style) {
            "pillowed_toy" -> 0.18f * (0.4f + 0.6f * bev)
            "machined_metal" -> 0.22f * (0.4f + 0.6f * bev)
            "beveled_pbt" -> 0.13f * (0.4f + 0.6f * bev)
            else -> 0.10f * (0.4f + 0.6f * bev)
        })
        val topBot = darken(bodyColor, when (style) {
            "pillowed_toy" -> 0.90f
            "machined_metal" -> 0.84f
            "retro_dish" -> 0.94f
            else -> 0.88f
        })
        topGrad = LinearGradient(
            topRect.left, topRect.top,
            if (style == "machined_metal") topRect.right else topRect.left,
            topRect.bottom,
            topLight, topBot, Shader.TileMode.CLAMP
        )

        contourGrad = when (style) {
            "pillowed_toy" -> {
                val inset = minOf(topRect.width(), topRect.height()) * 0.10f
                innerRect.set(
                    topRect.left + inset,
                    topRect.top + inset * 0.7f,
                    topRect.right - inset,
                    topRect.bottom - inset * 1.15f
                )
                if (innerRect.width() > 2f && innerRect.height() > 2f) {
                    RadialGradient(
                        innerRect.centerX(), topRect.top + topRect.height() * 0.28f,
                        maxOf(innerRect.width(), innerRect.height()) * 0.68f,
                        intArrayOf(
                            withAlpha(0xFFFFFFFF.toInt(), 0.28f * bev),
                            withAlpha(0xFFFFFFFF.toInt(), 0.0f)
                        ),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    )
                } else null
            }
            "retro_dish" -> {
                val insetX = topRect.width() * 0.13f
                val insetY = topRect.height() * 0.14f
                innerRect.set(
                    topRect.left + insetX,
                    topRect.top + insetY * 0.85f,
                    topRect.right - insetX,
                    topRect.bottom - insetY * 1.15f
                )
                if (innerRect.width() > 2f && innerRect.height() > 2f) {
                    LinearGradient(
                        innerRect.left, innerRect.top, innerRect.left, innerRect.bottom,
                        darken(bodyColor, 0.80f),
                        lighten(bodyColor, 0.06f * bev),
                        Shader.TileMode.CLAMP
                    )
                } else null
            }
            "beveled_pbt" -> {
                val inset = minOf(topRect.width(), topRect.height()) * 0.09f
                innerRect.set(
                    topRect.left + inset,
                    topRect.top + inset * 0.7f,
                    topRect.right - inset,
                    topRect.bottom - inset * 0.9f
                )
                if (innerRect.width() > 2f && innerRect.height() > 2f) {
                    LinearGradient(
                        innerRect.left, innerRect.top, innerRect.left, innerRect.bottom,
                        withAlpha(0xFFFFFFFF.toInt(), 0.26f * bev),
                        withAlpha(0xFF000000.toInt(), 0.16f),
                        Shader.TileMode.CLAMP
                    )
                } else null
            }
            "machined_metal" -> {
                LinearGradient(
                    topRect.left, topRect.top, topRect.right, topRect.bottom,
                    intArrayOf(
                        withAlpha(0xFFFFFFFF.toInt(), 0.22f * bev),
                        withAlpha(0xFFFFFFFF.toInt(), 0.0f),
                        withAlpha(0xFFFFFFFF.toInt(), 0.14f * bev),
                        withAlpha(0xFF000000.toInt(), 0.14f)
                    ),
                    floatArrayOf(0f, 0.40f, 0.62f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            else -> null
        }

        val botRimCol = when (rimMode) {
            "silver" -> withAlpha(0xFFE2E8F0.toInt(), 0.35f + 0.48f * rStr)
            "gunmetal" -> withAlpha(0xFF94A3B8.toInt(), 0.32f + 0.44f * rStr)
            "accent" -> withAlpha(accentColor, 0.35f + 0.50f * rStr)
            else -> withAlpha(0xFF000000.toInt(), 0.34f)
        }
        rimGrad = LinearGradient(
            topRect.left, topRect.top, topRect.left, topRect.bottom,
            intArrayOf(
                withAlpha(0xFFFFFFFF.toInt(), ((if (pressed) 0.22f else 0.40f) * bev + if (rimMode != "classic") 0.20f * rStr else 0f).coerceAtMost(0.92f)),
                withAlpha(if (isAccentKey || rimMode == "accent") accentColor else 0xFFFFFFFF.toInt(), if (isAccentKey) 0.50f else if (rimMode == "accent") 0.26f * rStr else 0.10f),
                botRimCol
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        val b: Rect = bounds
        if (b.isEmpty) return

        val sideInset = (0.7f * density).coerceAtMost(b.width() * 0.08f)
        val maxDepth = (b.height() * 0.22f).coerceAtLeast(1f)
        val effDepth = if (style == "flat_solid") 0f else depthPx.coerceIn(0f, maxDepth)
        val pressDrop = if (pressed) effDepth * 0.78f else 0f
        val remainingSkirt = (effDepth - pressDrop).coerceAtLeast(if (style == "flat_solid") 0f else 0.8f * density)

        val r = cornerRadiusPx.coerceAtMost(minOf(b.width(), b.height()) * 0.46f)
        val bev = bevelStrength.coerceIn(0f, 1f)

        baseRect.set(
            b.left + sideInset,
            b.top + (0.6f * density),
            b.right - sideInset,
            b.bottom - (0.8f * density)
        )
        if (baseRect.width() <= 2f || baseRect.height() <= 2f) return

        val topPadBottom = (effDepth * 0.88f)
        topRect.set(
            baseRect.left + if (style == "beveled_pbt") effDepth * 0.16f else 0f,
            baseRect.top + pressDrop,
            baseRect.right - if (style == "beveled_pbt") effDepth * 0.16f else 0f,
            (baseRect.bottom - topPadBottom + pressDrop).coerceAtLeast(baseRect.top + pressDrop + 4f)
        )
        skirtRect.set(
            baseRect.left,
            baseRect.top + pressDrop,
            baseRect.right,
            baseRect.bottom
        )

        val bodyColor = if (pressed) lighten(baseColor, 0.08f) else baseColor
        ensureShaders(b, bodyColor, bev, effDepth, remainingSkirt)

        // 1. Tight grounded contact shadow kept strictly inside key bounds (no row spill!)
        if (!pressed && effDepth > 0.3f) {
            shadowRect.set(
                baseRect.left + 0.3f * density,
                baseRect.top + effDepth * 0.42f,
                baseRect.right - 0.3f * density,
                b.bottom.toFloat()
            )
            paint.shader = null
            paint.style = Paint.Style.FILL
            paint.color = withAlpha(0xFF000000.toInt(), 0.46f)
            canvas.drawRoundRect(shadowRect, r, r, paint)
        }

        // 2. Real vertical 3D skirt / side wall under the keycap
        if (style != "flat_solid" && skirtGrad != null) {
            paint.style = Paint.Style.FILL
            paint.shader = skirtGrad
            canvas.drawRoundRect(skirtRect, r, r, paint)
            paint.shader = null

            cheekGrad?.let { cg ->
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 0.85f * density
                paint.shader = cg
                canvas.drawRoundRect(skirtRect, r, r, paint)
                paint.shader = null
            }
        }

        // 3. Sculpted top face surface
        val topCorner = (if (style == "beveled_pbt") r * 0.82f else r)
            .coerceAtMost(minOf(topRect.width(), topRect.height()) * 0.46f)
        paint.style = Paint.Style.FILL
        paint.shader = topGrad
        canvas.drawRoundRect(topRect, topCorner, topCorner, paint)
        paint.shader = null

        // 4. Inner sculpted contour / concave finger-dish / pillow dome highlight
        val cg = contourGrad
        if (cg != null) {
            when (style) {
                "pillowed_toy" -> {
                    paint.shader = cg
                    canvas.drawRoundRect(innerRect, topCorner * 0.85f, topCorner * 0.85f, paint)
                    paint.shader = null
                }
                "retro_dish" -> {
                    paint.shader = cg
                    canvas.drawRoundRect(innerRect, topCorner * 0.72f, topCorner * 0.72f, paint)
                    paint.shader = null
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 0.75f * density
                    paint.color = withAlpha(0xFF000000.toInt(), 0.20f)
                    canvas.drawRoundRect(innerRect, topCorner * 0.72f, topCorner * 0.72f, paint)
                }
                "beveled_pbt" -> {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 0.9f * density
                    paint.shader = cg
                    canvas.drawRoundRect(innerRect, topCorner * 0.78f, topCorner * 0.78f, paint)
                    paint.shader = null
                }
                "machined_metal" -> {
                    paint.shader = cg
                    canvas.drawRoundRect(topRect, topCorner, topCorner, paint)
                    paint.shader = null
                }
            }
        }

        // 5. Crisp specular top lip & edge rim
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = (if (isAccentKey) 1.25f else 0.95f) * density
        paint.shader = rimGrad
        canvas.drawRoundRect(topRect, topCorner, topCorner, paint)
        paint.shader = null

        if (pressed) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.4f * density
            paint.color = withAlpha(accentColor, 0.72f)
            canvas.drawRoundRect(topRect, topCorner, topCorner, paint)
        }
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
