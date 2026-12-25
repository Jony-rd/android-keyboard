package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import android.content.ContextWrapper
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
 * Turns the skinny empty center gap of a split keyboard into a precision 2D cursor trackpad!
 * - Strictly confined inside the empty center gap (hitPad = 0dp, never steals taps from either 'g' key!).
 * - Slide left/right to glide the cursor character-by-character.
 * - Slide up/down to jump across lines (properly unwraps ContextWrapper -> InputMethodService!).
 * - Lights up right underneath your thumb while dragging.
 */
object StudioTrackpadController {
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var lastX = 0f
    private var lastY = 0f
    private var accumX = 0f
    private var accumY = 0f

    @Volatile
    var isDragging: Boolean = false
        private set

    @Volatile
    private var touchX = 0f

    @Volatile
    private var touchY = 0f

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    private fun findInputMethodService(context: Context?): InputMethodService? {
        var ctx = context
        var guard = 0
        while (ctx != null && guard < 12) {
            if (ctx is InputMethodService) return ctx
            ctx = if (ctx is ContextWrapper) ctx.baseContext else null
            guard++
        }
        return null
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
            // Strictly skinny inside the empty gap — ZERO spill over onto left/right 'g' keys!
            val innerInset = (1.5f * density).coerceAtMost((gap.width() * 0.14f))
            val left = gap.left + padLeft + innerInset
            val right = gap.right + padLeft - innerInset
            if (right <= left) return false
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
                val stepY = (20f * density) / sens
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
                        val sent = sendVerticalKey(context, view, keyCode, abs(vSteps))
                        if (sent && cfg.trackpadHaptics) {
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

    private fun sendVerticalKey(context: Context, view: View, keyCode: Int, count: Int): Boolean {
        val ims = findInputMethodService(context)
            ?: findInputMethodService(view.context)
            ?: return false
        val ic = ims.currentInputConnection ?: return false
        val clamped = count.coerceIn(1, 5)
        repeat(clamped) {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        }
        return true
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
        canvas.drawCircle(touchX, touchY, 18f * density, glowPaint)
        glowPaint.color = withAlpha(accent, 0.50f * glow)
        canvas.drawCircle(touchX, touchY, 8.5f * density, glowPaint)
        glowPaint.color = withAlpha(0xFFFFFFFF.toInt(), 0.92f)
        canvas.drawCircle(touchX, touchY, 3.6f * density, glowPaint)
    }
}
