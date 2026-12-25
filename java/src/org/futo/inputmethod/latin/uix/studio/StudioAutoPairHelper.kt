package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import android.text.InputType
import android.view.inputmethod.EditorInfo

/**
 * Smart coding/typing auto-pair helper:
 * - Inserts matching closer right after opening quote/bracket and places cursor between them.
 * - Optionally skips over an already-present closing quote/bracket instead of doubling it.
 * - Optionally deletes both sides when hitting Backspace inside an empty pair (e.g. `(|)`).
 * - Optionally switches from `?123` / `=\<` back to `ABC` right after inserting a pair.
 */
object StudioAutoPairHelper {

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
    fun shouldSkipInEditor(editorInfo: EditorInfo?): Boolean {
        if (editorInfo == null) return false
        val inputClass = editorInfo.inputType and InputType.TYPE_MASK_CLASS
        if (inputClass == InputType.TYPE_CLASS_NUMBER ||
            inputClass == InputType.TYPE_CLASS_PHONE ||
            inputClass == InputType.TYPE_CLASS_DATETIME
        ) {
            return true
        }
        val variation = editorInfo.inputType and InputType.TYPE_MASK_VARIATION
        return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
    }

    @JvmStatic
    fun closingCharFor(
        context: Context?,
        codePoint: Int,
        textBeforeCursor: CharSequence? = null
    ): Char? {
        if (context == null) return null
        val cfg = StudioConfigStore.get(context)
        if (!cfg.smartAutoPairEnabled) return null
        // Avoid doubling single quotes used as contractions like "don't" or "it's"
        // (while "or '" -> prev is space, so it still becomes "or '|'")
        if (codePoint == '\''.code && !textBeforeCursor.isNullOrEmpty()) {
            val prev = textBeforeCursor[textBeforeCursor.length - 1]
            if (prev.isLetterOrDigit()) return null
        }
        return closingCharFor(cfg, codePoint)
    }

    fun closingCharFor(cfg: StudioDesignConfig, codePoint: Int): Char? {
        if (!cfg.smartAutoPairEnabled) return null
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
