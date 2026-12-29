package org.futo.inputmethod.latin.uix.studio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.futo.inputmethod.keyboard.Keyboard

data class NormalizedKeyBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val label: String,
    val isNumber: Boolean
)

data class LiveKeyboardSnapshot(
    val overlayWidthPx: Int = 0,
    val overlayHeightPx: Int = 0,
    val kbTopFrac: Float = 0.24f,
    val kbBottomFrac: Float = 1.0f,
    val leftShell: FloatArray? = null,  // l, t, r, b in 0..1 of FULL overlay
    val rightShell: FloatArray? = null, // l, t, r, b in 0..1 of FULL overlay
    val keys: List<NormalizedKeyBox> = emptyList()
) {
    val hasRealMetrics: Boolean get() = overlayWidthPx > 120 && overlayHeightPx > 120 && keys.isNotEmpty()
    val aspectRatio: Float
        get() = if (overlayWidthPx > 0 && overlayHeightPx > 0) {
            (overlayWidthPx.toFloat() / overlayHeightPx.toFloat()).coerceIn(0.85f, 3.2f)
        } else 1.24f
}

/**
 * Records the REAL measured dimensions and key coordinates from the user's live keyboard
 * so the Blender/Photoshop-style Workspace canvas matches 1:1 with zero guesswork!
 */
object StudioLiveMetrics {
    @Volatile var overlayW: Int = 0
    @Volatile var overlayH: Int = 0
    @Volatile var kbTopPx: Int = 0
    @Volatile var kbHeightPx: Int = 0
    @Volatile var overlayRootY: Float = 0f
    @Volatile var kbRootY: Float = 0f
    @Volatile var isOneHandedMode: Boolean = false
    @Volatile var isOverlayActive: Boolean = false

    @JvmStatic
    fun updateKbTopFromRootY(kbY: Float) {
        kbRootY = kbY
        if (overlayRootY > 0f || kbY > 0f) {
            val delta = (kbY - overlayRootY).toInt()
            if (delta >= 0) kbTopPx = delta
        }
    }

    private val _snapshot = MutableStateFlow(LiveKeyboardSnapshot())
    val snapshot: StateFlow<LiveKeyboardSnapshot> = _snapshot.asStateFlow()

    // Cached so we don't rebuild NormalizedKeyBox list every frame while typing
    @Volatile private var lastSig: Int = 0

    @JvmStatic
    fun updateOverlayBounds(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        overlayW = w
        overlayH = h
    }

    @JvmStatic
    fun updateKeyboardBounds(topInOverlayPx: Int, heightPx: Int) {
        if (heightPx <= 0) return
        kbTopPx = topInOverlayPx.coerceAtLeast(0)
        kbHeightPx = heightPx
    }

    @JvmStatic
    fun updateFromKeyboard(keyboard: Keyboard?, padLeft: Int, padTop: Int, viewW: Int, viewH: Int) {
        if (keyboard == null || viewW <= 0 || viewH <= 0) return
        val fullW = (if (overlayW > 0) overlayW else viewW).toFloat().coerceAtLeast(1f)
        val fullH = (if (overlayH > 0) overlayH else (kbTopPx + viewH)).toFloat().coerceAtLeast(1f)
        val topOff = if (overlayH > viewH) (overlayH - viewH).coerceAtMost(kbTopPx.takeIf { it > 0 } ?: (overlayH - viewH)) else 0
        val sig = (fullW.toInt() * 31 + fullH.toInt()) * 31 + keyboard.sortedKeys.size * 17 + topOff
        if (sig == lastSig && _snapshot.value.hasRealMetrics) return
        lastSig = sig

        val list = ArrayList<NormalizedKeyBox>(keyboard.sortedKeys.size)
        var ll = 1f; var lt = 1f; var lr = 0f; var lb = 0f
        var rl = 1f; var rt = 1f; var rr = 0f; var rb = 0f
        val midX = viewW * 0.5f

        var minTop = Int.MAX_VALUE
        for (k in keyboard.sortedKeys) {
            if (k.y < minTop) minTop = k.y
        }
        val numRowLimit = minTop + (viewH * 0.14f).toInt()

        for (k in keyboard.sortedKeys) {
            val lPx = (k.drawX + padLeft).toFloat()
            val tPx = (k.y + padTop + topOff).toFloat()
            val rPx = lPx + k.drawWidth
            val bPx = tPx + k.height
            val nl = (lPx / fullW).coerceIn(0f, 1f)
            val nt = (tPx / fullH).coerceIn(0f, 1f)
            val nr = (rPx / fullW).coerceIn(0f, 1f)
            val nb = (bPx / fullH).coerceIn(0f, 1f)
            val lbl = k.label
            val isNum = k.y <= numRowLimit && lbl.length == 1 && lbl[0] in '0'..'9'
            list.add(NormalizedKeyBox(nl, nt, nr, nb, lbl, isNum))
            if (!isNum && k.y > numRowLimit - 1) {
                val centerX = lPx + k.drawWidth * 0.5f
                if (centerX < midX) {
                    if (nl < ll) ll = nl; if (nt < lt) lt = nt; if (nr > lr) lr = nr; if (nb > lb) lb = nb
                } else {
                    if (nl < rl) rl = nl; if (nt < rt) rt = nt; if (nr > rr) rr = nr; if (nb > rb) rb = nb
                }
            }
        }
        val leftShell = if (lr > ll) floatArrayOf(ll, lt, lr, lb) else null
        val rightShell = if (rr > rl) floatArrayOf(rl, rt, rr, rb) else null
        _snapshot.value = LiveKeyboardSnapshot(
            overlayWidthPx = fullW.toInt(),
            overlayHeightPx = fullH.toInt(),
            kbTopFrac = (topOff / fullH).coerceIn(0f, 0.7f),
            kbBottomFrac = ((topOff + viewH) / fullH).coerceIn(0.3f, 1f),
            leftShell = leftShell,
            rightShell = rightShell,
            keys = list
        )
    }
}

/**
 * Ultra-lightweight shared typing-speed glow value (0..1) so Amp Jewel Lights,
 * Warm VU Meters, Vacuum Tubes, and Nixie Number Row tubes glow & react to typing!
 * Goes completely silent (0 updates) once idle.
 */
object StudioReactiveBus {
    private val _energy = MutableStateFlow(0f)
    val energy: StateFlow<Float> = _energy.asStateFlow()

    @JvmStatic
    fun pushEnergy(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        if (kotlin.math.abs(_energy.value - clamped) > 0.015f || (clamped == 0f && _energy.value != 0f)) {
            _energy.value = clamped
        }
    }
}
