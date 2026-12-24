package org.futo.inputmethod.latin.uix.studio

import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File

/**
 * Renders an animated GIF, animated WebP, or static photo smoothly behind the keyboard keys
 * (and inside Studio Designer's preview card). Uses hardware-accelerated AnimatedImageDrawable
 * on Android 9+ and cleanly stops playback whenever the view leaves composition to save battery.
 */
@Composable
fun StudioLiveBackgroundView(
    file: File,
    dimAlpha: Float,
    modifier: Modifier = Modifier,
    reloadKey: Int = 0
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
        Box(modifier = modifier) {
            AndroidView(
                factory = { ctx ->
                    ImageView(ctx).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        setImageDrawable(drawable)
                    }
                },
                update = { view ->
                    if (view.drawable !== drawable) {
                        view.setImageDrawable(drawable)
                    }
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
