package org.futo.inputmethod.latin.uix.studio

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import org.futo.inputmethod.keyboard.Key
import org.futo.inputmethod.latin.common.Constants
import org.futo.inputmethod.latin.uix.theme.CrystalKeyDrawable
import org.futo.inputmethod.v2keyboard.KeyVisualStyle

/**
 * Single live source of truth for bright bottom arrow keys (and optionally Delete).
 * Called directly from KeyboardView.onDrawKey so changes in Studio Designer apply
 * IMMEDIATELY even when KeyboardView still holds an older cached theme provider!
 */
object StudioArrowKeyHelper {
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val backingPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val backingRect = RectF()

    @JvmStatic
    fun isArrowKey(key: Key): Boolean {
        val icon = key.iconId
        return icon == "action_up" || icon == "action_down" || icon == "action_left" || icon == "action_right"
    }

    @JvmStatic
    fun appliesToKey(key: Key, cfg: StudioDesignConfig): Boolean {
        if (isArrowKey(key)) return true
        if (cfg.arrowApplyToDelete && (key.code == Constants.CODE_DELETE || key.visualStyle == KeyVisualStyle.Raised)) {
            return true
        }
        return false
    }

    private fun luminance(color: Int): Double {
        val r = ((color ushr 16) and 0xFF) / 255.0
        val g = ((color ushr 8) and 0xFF) / 255.0
        val b = (color and 0xFF) / 255.0
        return 0.299 * r + 0.587 * g + 0.114 * b
    }

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    @JvmStatic
    fun resolveAccent(cfg: StudioDesignConfig, fallbackPrimary: Int): Int =
        if (cfg.arrowUseCustomColor) cfg.arrowAccentColor else fallbackPrimary

    @JvmStatic
    fun resolveForegroundColor(cfg: StudioDesignConfig, fallbackPrimary: Int, fallbackOnPrimary: Int): Int {
        val accent = resolveAccent(cfg, fallbackPrimary)
        val brightness = cfg.arrowIconBrightness.coerceIn(0.6f, 1.0f)
        if (cfg.arrowVisibilityStyle == "solid_accent") {
            // Smart contrast: crisp dark ink on bright fills, pure white on dark fills
            val ink = if (luminance(accent) > 0.52) 0xFF061018.toInt() else 0xFFFFFFFF.toInt()
            return withAlpha(ink, brightness)
        }
        if (cfg.arrowUseCustomColor) {
            // Mix accent 45% toward pure white so icons look luminous & ultra-readable on any photo
            val r = (((accent ushr 16) and 0xFF) * 0.45f + 255f * 0.55f).toInt().coerceIn(0, 255)
            val g = (((accent ushr 8) and 0xFF) * 0.45f + 255f * 0.55f).toInt().coerceIn(0, 255)
            val b = ((accent and 0xFF) * 0.45f + 255f * 0.55f).toInt().coerceIn(0, 255)
            val a = (brightness * 255f).toInt().coerceIn(150, 255)
            return (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        return withAlpha(0xFFFFFFFF.toInt(), brightness)
    }

    @JvmStatic
    fun buildDrawable(
        cfg: StudioDesignConfig,
        density: Float,
        fallbackPrimary: Int,
        pressed: Boolean
    ): CrystalKeyDrawable {
        val accent = resolveAccent(cfg, fallbackPrimary)
        val cornerPx = cfg.glassCornerRadiusDp.coerceIn(2f, 24f) * density
        val shadowBase = 1.6f * density
        return when (cfg.arrowVisibilityStyle) {
            "crystal_bold" -> CrystalKeyDrawable(
                cornerRadiusPx = cornerPx,
                shadowPx = shadowBase + 1.4f * density,
                tint = accent,
                pressed = pressed,
                tintAlpha = 0.34f,
                highlightStrength = (cfg.glassHighlightStrength * 1.25f).coerceIn(0.65f, 1.0f),
                rimBrightness = 1.0f,
                shadowScale = (cfg.glassShadowDepth * 1.2f).coerceIn(0.6f, 1.5f),
                rimWidthScale = 1.75f,
                forcedRimColor = accent
            )
            "neon_rim" -> CrystalKeyDrawable(
                cornerRadiusPx = cornerPx,
                shadowPx = shadowBase + 1.6f * density,
                tint = accent,
                pressed = pressed,
                tintAlpha = 0.22f,
                highlightStrength = (cfg.glassHighlightStrength * 1.15f).coerceIn(0.6f, 1.0f),
                rimBrightness = 1.0f,
                shadowScale = (cfg.glassShadowDepth * 1.15f).coerceIn(0.6f, 1.5f),
                rimWidthScale = 2.65f,
                forcedRimColor = accent
            )
            "glow_glass" -> CrystalKeyDrawable(
                cornerRadiusPx = cornerPx,
                shadowPx = shadowBase + 1.5f * density,
                tint = accent,
                pressed = pressed,
                tintAlpha = 0.28f,
                highlightStrength = 0.95f,
                rimBrightness = 1.0f,
                shadowScale = (cfg.glassShadowDepth * 1.2f).coerceIn(0.6f, 1.5f),
                rimWidthScale = 2.35f,
                forcedRimColor = accent
            )
            "solid_accent" -> CrystalKeyDrawable(
                cornerRadiusPx = cornerPx,
                shadowPx = shadowBase + 1.4f * density,
                tint = accent,
                pressed = pressed,
                tintAlpha = 0.14f,
                highlightStrength = 0.80f,
                rimBrightness = 0.95f,
                shadowScale = 1.15f,
                solidFillAlpha = 0.90f,
                forcedRimColor = 0xFFFFFFFF.toInt()
            )
            else -> CrystalKeyDrawable(
                cornerRadiusPx = cornerPx,
                shadowPx = shadowBase + 0.9f * density,
                tint = accent,
                pressed = pressed,
                tintAlpha = (cfg.glassTintStrength + 0.08f).coerceAtMost(0.45f),
                highlightStrength = cfg.glassHighlightStrength.coerceAtLeast(0.55f),
                rimBrightness = cfg.glassRimBrightness.coerceAtLeast(0.65f),
                shadowScale = cfg.glassShadowDepth,
                rimWidthScale = 1.35f,
                forcedRimColor = if (cfg.arrowUseCustomColor) accent else 0xFFFFFFFF.toInt()
            )
        }
    }

    /**
     * Draws a subtle contrast backing for neon_rim / glow_glass so icons are unmistakable
     * even over super bright or busy background photos/GIFs.
     */
    @JvmStatic
    fun drawBackdropIfNeeded(
        canvas: Canvas,
        width: Float,
        height: Float,
        cfg: StudioDesignConfig,
        density: Float,
        fallbackPrimary: Int
    ) {
        if (width <= 0f || height <= 0f) return
        val style = cfg.arrowVisibilityStyle
        val radius = (cfg.glassCornerRadiusDp * density).coerceAtMost(minOf(width, height) / 2f)
        val inset = 1.5f * density
        backingRect.set(inset, inset, width - inset, height - inset)

        if (style == "neon_rim" || style == "glow_glass") {
            backingPaint.style = Paint.Style.FILL
            backingPaint.shader = null
            backingPaint.color = if (style == "glow_glass") 0x48071020 else 0x5C060D1A
            canvas.drawRoundRect(backingRect, radius, radius, backingPaint)
        }
        if (style == "glow_glass") {
            val accent = resolveAccent(cfg, fallbackPrimary)
            val cx = width * 0.5f
            val cy = height * 0.5f
            val r = minOf(width, height) * 0.62f
            glowPaint.shader = RadialGradient(
                cx, cy, r.coerceAtLeast(4f),
                intArrayOf(withAlpha(accent, 0.55f), withAlpha(accent, 0.0f)),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, r, glowPaint)
            glowPaint.shader = null
        }
    }
}
