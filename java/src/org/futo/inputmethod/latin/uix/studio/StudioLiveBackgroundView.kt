package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import kotlin.math.max

/**
 * ImageView that positions an animated GIF / WebP / photo using a cover matrix
 * plus user-chosen zoom (1x..3.5x) and pan offsets (-1..+1) with zero stretching
 * or black borders, and updates cleanly whenever the view resizes.
 */
private class FramingBgImageView(context: Context) : ImageView(context) {
    private val bgMatrix = Matrix()
    var cropScale: Float = 1.0f
    var cropOffsetX: Float = 0.0f
    var cropOffsetY: Float = 0.0f

    init {
        scaleType = ScaleType.MATRIX
    }

    fun updateFraming(scale: Float, offsetX: Float, offsetY: Float) {
        val s = scale.coerceIn(1.0f, 3.5f)
        val ox = offsetX.coerceIn(-1.0f, 1.0f)
        val oy = offsetY.coerceIn(-1.0f, 1.0f)
        if (cropScale != s || cropOffsetX != ox || cropOffsetY != oy) {
            cropScale = s
            cropOffsetX = ox
            cropOffsetY = oy
        }
        applyBgMatrix()
    }

    override fun setImageDrawable(drawable: Drawable?) {
        super.setImageDrawable(drawable)
        applyBgMatrix()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        applyBgMatrix()
    }

    fun applyBgMatrix() {
        val d = drawable ?: return
        val vw = width.toFloat()
        val vh = height.toFloat()
        if (vw <= 0f || vh <= 0f) return
        val dw = d.intrinsicWidth.toFloat()
        val dh = d.intrinsicHeight.toFloat()
        if (dw <= 0f || dh <= 0f) {
            scaleType = ScaleType.CENTER_CROP
            return
        }
        if (scaleType != ScaleType.MATRIX) {
            scaleType = ScaleType.MATRIX
        }
        val baseScale = max(vw / dw, vh / dh)
        val totalScale = baseScale * cropScale.coerceIn(1.0f, 3.5f)
        val sw = dw * totalScale
        val sh = dh * totalScale
        val maxPanX = max(0f, (sw - vw) * 0.5f)
        val maxPanY = max(0f, (sh - vh) * 0.5f)
        val tx = (vw - sw) * 0.5f + cropOffsetX.coerceIn(-1.0f, 1.0f) * maxPanX
        val ty = (vh - sh) * 0.5f + cropOffsetY.coerceIn(-1.0f, 1.0f) * maxPanY
        bgMatrix.reset()
        bgMatrix.setScale(totalScale, totalScale)
        bgMatrix.postTranslate(tx, ty)
        imageMatrix = bgMatrix
    }
}

/**
 * Renders an animated GIF, animated WebP, or static photo smoothly behind the keyboard keys
 * (and inside Studio Designer's preview / framing box). Uses hardware-accelerated
 * AnimatedImageDrawable on Android 9+ and stops playback when leaving composition.
 */
@Composable
fun StudioLiveBackgroundView(
    file: File,
    dimAlpha: Float,
    modifier: Modifier = Modifier,
    reloadKey: Int = 0,
    scale: Float = 1.0f,
    offsetX: Float = 0.0f,
    offsetY: Float = 0.0f
) {
    val context = LocalContext.current
    val drawable: Drawable? = remember(file.absolutePath, file.lastModified(), reloadKey) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val src = ImageDecoder.createSource(file)
                ImageDecoder.decodeDrawable(src).also { d ->
                    if (d is AnimatedImageDrawable) {
                        d.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                    }
                }
            } else {
                val bmp = BitmapFactory.decodeFile(file.absolutePath)
                bmp?.let { BitmapDrawable(context.resources, it) }
            }
        } catch (_: Throwable) {
            null
        }
    }

    DisposableEffect(drawable) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && drawable is AnimatedImageDrawable) {
            drawable.start()
        }
        onDispose {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && drawable is AnimatedImageDrawable) {
                drawable.stop()
            }
        }
    }

    if (drawable != null) {
        Box(modifier = modifier.clipToBounds()) {
            AndroidView(
                factory = { ctx ->
                    FramingBgImageView(ctx).apply {
                        setImageDrawable(drawable)
                        updateFraming(scale, offsetX, offsetY)
                    }
                },
                update = { view ->
                    if (view.drawable !== drawable) {
                        view.setImageDrawable(drawable)
                    }
                    view.updateFraming(scale, offsetX, offsetY)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && drawable is AnimatedImageDrawable && !drawable.isRunning) {
                        drawable.start()
                    }
                },
                modifier = Modifier.matchParentSize()
            )
            if (dimAlpha > 0.005f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Color.Black.copy(alpha = dimAlpha.coerceIn(0f, 0.85f)))
                )
            }
        }
    }
}
