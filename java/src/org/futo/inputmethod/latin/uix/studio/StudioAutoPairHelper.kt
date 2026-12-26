package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import android.text.InputType
import android.view.inputmethod.EditorInfo

/**
 * Clean, crash-proof auto-pair helper for quotes, brackets, and angle/backtick pairs.
 * Built without ever using InputConnection.commitText(..., 0) so FUTO's
 * InputConnectionInternalComposingWrapper never throws in unstable/debug builds.
 */
object StudioAutoPairHelper {

    @Volatile
    private var pendingSwitchToAbc: Boolean = false

    @JvmStatic
    fun isEnabled(context: Context?): Boolean {
        if (context == null) return false
        return StudioConfigStore.get(context).smartAutoPairEnabled
    }

    @JvmStatic
    fun shouldSwitchToAbc(context: Context?): Boolean {
        if (context == null) return false
        val cfg = StudioConfigStore.get(context)
        return cfg.smartAutoPairEnabled && cfg.smartAutoPairSwitchToAbc
    }

    @JvmStatic
    fun queueSwitchToAbcIfEnabled(context: Context?) {
        if (shouldSwitchToAbc(context)) {
            pendingSwitchToAbc = true
        }
    }

    @JvmStatic
    fun consumePendingSwitchToAbc(): Boolean {
        val pending = pendingSwitchToAbc
        pendingSwitchToAbc = false
        return pending
    }

    @JvmStatic
    fun shouldSkipInEditor(editorInfo: EditorInfo?): Boolean {
        if (editorInfo == null) return false
        val inputType = editorInfo.inputType
        val klass = inputType and InputType.TYPE_MASK_CLASS
        if (klass == InputType.TYPE_CLASS_NUMBER ||
            klass == InputType.TYPE_CLASS_PHONE ||
            klass == InputType.TYPE_CLASS_DATETIME
        ) {
            return true
        }
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
    }

    @JvmStatic
    fun closingCharFor(
        context: Context?,
        codePoint: Int,
        textBeforeCursor: CharSequence?
    ): Char? = closingCharFor(context, codePoint, textBeforeCursor, null)

    @JvmStatic
    fun closingCharFor(
        context: Context?,
        codePoint: Int,
        textBeforeCursor: CharSequence?,
        textAfterCursor: CharSequence?
    ): Char? {
        if (context == null) return null
        val cfg = StudioConfigStore.get(context)
        if (!cfg.smartAutoPairEnabled) return null

        val prevChar: Char? = if (!textBeforeCursor.isNullOrEmpty()) {
            textBeforeCursor[textBeforeCursor.length - 1]
        } else {
            null
        }
        val nextChar: Char? = if (!textAfterCursor.isNullOrEmpty()) {
            textAfterCursor[0]
        } else {
            null
        }

        // Single quote adjacent to a letter/digit (don't, it's, OR |test -> 'test) should stay single.
        if (codePoint == '\''.code && (
                (prevChar != null && Character.isLetterOrDigit(prevChar)) ||
                (nextChar != null && Character.isLetterOrDigit(nextChar))
            )
        ) {
            return null
        }

        return closingCharFor(cfg, codePoint)
    }

    private fun closingCharFor(cfg: StudioDesignConfig, codePoint: Int): Char? {
        return when (codePoint) {
            '"'.code -> if (cfg.smartAutoPairQuotes) '"' else null
            '\''.code -> if (cfg.smartAutoPairQuotes) '\'' else null
            '('.code -> if (cfg.smartAutoPairBrackets) ')' else null
            '['.code -> if (cfg.smartAutoPairBrackets) ']' else null
            '{'.code -> if (cfg.smartAutoPairBrackets) '}' else null
            '<'.code -> if (cfg.smartAutoPairAngles) '>' else null
            '`'.code -> if (cfg.smartAutoPairBacktick) '`' else null
            else -> null
        }
    }

    @JvmStatic
    fun shouldSkipCloser(
        context: Context?,
        codePoint: Int,
        textAfterCursor: CharSequence?
    ): Boolean {
        if (context == null || textAfterCursor.isNullOrEmpty()) return false
        val cfg = StudioConfigStore.get(context)
        if (!cfg.smartAutoPairEnabled || !cfg.smartAutoPairSkipCloser) return false
        val next = textAfterCursor[0]
        if (next.code != codePoint) return false
        return when (codePoint) {
            ')'.code, ']'.code, '}'.code -> cfg.smartAutoPairBrackets
            '>'.code -> cfg.smartAutoPairAngles
            '"'.code, '\''.code -> cfg.smartAutoPairQuotes
            '`'.code -> cfg.smartAutoPairBacktick
            else -> false
        }
    }

    @JvmStatic
    fun isMatchingEmptyPair(
        context: Context?,
        textBeforeCursor: CharSequence?,
        textAfterCursor: CharSequence?
    ): Boolean {
        if (context == null || textBeforeCursor.isNullOrEmpty() || textAfterCursor.isNullOrEmpty()) {
            return false
        }
        val cfg = StudioConfigStore.get(context)
        if (!cfg.smartAutoPairEnabled || !cfg.smartAutoPairDeleteBoth) return false
        val open = textBeforeCursor[textBeforeCursor.length - 1]
        val close = textAfterCursor[0]
        val expected = closingCharFor(cfg, open.code)
        return expected != null && expected == close
    }
}
