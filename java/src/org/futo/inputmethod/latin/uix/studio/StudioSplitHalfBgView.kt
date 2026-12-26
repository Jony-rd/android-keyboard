package org.futo.inputmethod.latin.uix.studio

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext

/**
 * Renders separate left and right artwork behind the two halves of a split keyboard
 * (with optional frosted/matte blur and dim overlay so glass keys stay crisp!).
 */
@Composable
fun StudioSplitHalfBgView(
    cfg: StudioDesignConfig,
    mediaVersion: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val leftBmp = remember(mediaVersion, cfg.splitHalfBgBlur, cfg.splitHalfBgEnabled) {
        if (cfg.splitHalfBgEnabled) StudioMediaStore.getSplitHalfBitmap(context, true, cfg.splitHalfBgBlur) else null
    }
    val rightBmp = remember(mediaVersion, cfg.splitHalfBgBlur, cfg.splitHalfBgEnabled) {
        if (cfg.splitHalfBgEnabled) StudioMediaStore.getSplitHalfBitmap(context, false, cfg.splitHalfBgBlur) else null
    }
    // When block_wrap is active, StudioSplitShellRenderer clips each photo strictly to its stepped 3D split block!
    if (cfg.splitShellEnabled && cfg.splitShellStyle != "off" && cfg.splitHalfPhotoWrapMode == "block_wrap") return
    if (leftBmp == null && rightBmp == null) return

    Box(modifier = modifier) {
        Row(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                if (leftBmp != null) {
                    Image(
                        bitmap = leftBmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alpha = cfg.splitHalfBgOpacity,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                if (rightBmp != null) {
                    Image(
                        bitmap = rightBmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alpha = cfg.splitHalfBgOpacity,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        if (cfg.splitHalfBgDimAlpha > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = cfg.splitHalfBgDimAlpha.coerceIn(0f, 0.85f)))
            )
        }
    }
}
