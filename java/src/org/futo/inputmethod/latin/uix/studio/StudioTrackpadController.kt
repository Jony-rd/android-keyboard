package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.inputmethodservice.InputMethodService
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import org.futo.inputmethod.keyboard.Keyboard
import org.futo.inputmethod.keyboard.KeyboardActionListener
import kotlin.math.abs

/**
 * Turns the center split divider gap into a live glowing laptop-style cursor trackpad!
 * - Touch & drag inside the center divider gap to slide your cursor smoothly left/right
 *   (and optionally up/down).
 * - Lights up a bright glowing touch node right beneath your thumb as you drag.
 * - Releases cleanly if you tap elsewhere, never interfering with normal fast typing!
 */
object StudioTrackpadController {

    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var lastX = 0f
    private var lastY = 0f
    private var accumX = 0f
    private var accumY = 0f
    @Volatile var isDragging = false
        private set
    @Volatile var touchX = 0f
        private set
    @Volatile var touchY = 0f
        private set

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    @JvmStatic
    fun handleTouchEvent(
        view: View,
        keyboard: Keyboard?,
        event: MotionEvent,
        listener: KeyboardActionListener?
    ): Boolean {
        if (keyboard == null || listener == null) return false
        val context = view.context
        val cfg = StudioConfigStore.get(context)
        if (!cfg.trackpadEnabled) return false

        val density = context.resources.displayMetrics.density
        val action = event.actionMasked

        if (action == MotionEvent.ACTION_DOWN) {
            val gap = StudioSplitDividerRenderer.findSplitGapBounds(keyboard, density) ?: return false
            val padLeft = view.paddingLeft.toFloat()
            val padTop = view.paddingTop.toFloat()
            val hitPad = 8f * density
            val left = gap.left + padLeft - hitPad
            val right = gap.right + padLeft + hitPad
            val top = gap.top + padTop
            val bottom = gap.bottom + padTop
            val tx = event.x
            val ty = event.y
            if (tx in left..right && ty in top..bottom) {
                activePointerId = event.getPointerId(0)
                lastX = tx
                lastY = ty
                touchX = tx
                touchY = ty
                accumX = 0f
                accumY = 0f
                isDragging = true
                if (cfg.trackpadHaptics) {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                }
                view.invalidate()
                return true
            }
            return false
        }

        if (!isDragging || activePointerId == MotionEvent.INVALID_POINTER_ID) return false
        val idx = event.findPointerIndex(activePointerId)
        if (idx < 0) {
            reset(view)
            return false
        }

        when (action) {
            MotionEvent.ACTION_MOVE -> {
                val tx = event.getX(idx)
                val ty = event.getY(idx)
                val dx = tx - lastX
                val dy = ty - lastY
                lastX = tx
                lastY = ty
                touchX = tx
                touchY = ty

                val sens = cfg.trackpadSensitivity.coerceIn(0.4f, 2.5f)
                val stepX = (14f * density) / sens
                val stepY = (24f * density) / sens

                accumX += dx
                accumY += dy

                val hSteps = (accumX / stepX).toInt()
                if (hSteps != 0) {
                    accumX -= hSteps * stepX
                    listener.onMovePointer(hSteps)
                    if (cfg.trackpadHaptics && abs(hSteps) >= 1) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                }

                if (cfg.trackpadVertical) {
                    val vSteps = (accumY / stepY).toInt()
                    if (vSteps != 0) {
                        accumY -= vSteps * stepY
                        val keyCode = if (vSteps > 0) KeyEvent.KEYCODE_DPAD_DOWN else KeyEvent.KEYCODE_DPAD_UP
                        sendVerticalKey(context, keyCode, abs(vSteps))
                        if (cfg.trackpadHaptics) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                    }
                }
                view.invalidate()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                reset(view)
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                val upId = event.getPointerId(event.actionIndex)
                if (upId == activePointerId) {
                    reset(view)
                }
                return true
            }
        }
        return true
    }

    private fun sendVerticalKey(context: Context, keyCode: Int, count: Int) {
        val ims = context as? InputMethodService ?: return
        val ic = ims.currentInputConnection ?: return
        repeat(count.coerceAtMost(4)) {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        }
    }

    private fun reset(view: View) {
        activePointerId = MotionEvent.INVALID_POINTER_ID
        isDragging = false
        accumX = 0f
        accumY = 0f
        view.invalidate()
    }

    @JvmStatic
    fun drawActiveGlow(canvas: Canvas, context: Context) {
        if (!isDragging) return
        val cfg = StudioConfigStore.get(context)
        val density = context.resources.displayMetrics.density
        val glow = cfg.trackpadGlow.coerceIn(0f, 1f)
        if (glow <= 0.02f) return
        val accent = cfg.splitShellLeftColor
        glowPaint.style = Paint.Style.FILL
        glowPaint.color = withAlpha(accent, 0.24f * glow)
        canvas.drawCircle(touchX, touchY, 22f * density, glowPaint)
        glowPaint.color = withAlpha(accent, 0.50f * glow)
        canvas.drawCircle(touchX, touchY, 10f * density, glowPaint)
        glowPaint.color = withAlpha(0xFFFFFFFF.toInt(), 0.92f)
        canvas.drawCircle(touchX, touchY, 4.2f * density, glowPaint)
    }
}
