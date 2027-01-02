package org.futo.inputmethod.v2keyboard

import android.content.Context
import android.graphics.Rect
import android.util.Log
import androidx.compose.ui.unit.Dp
import org.futo.inputmethod.keyboard.KeyConsts
import org.futo.inputmethod.keyboard.internal.KeyboardLayoutElement
import org.futo.inputmethod.keyboard.internal.KeyboardParams
import org.futo.inputmethod.latin.R
import org.futo.inputmethod.latin.common.Constants
import org.futo.inputmethod.latin.uix.DynamicThemeProvider
import org.futo.inputmethod.latin.uix.studio.StudioConfigStore
import org.futo.inputmethod.latin.uix.actions.throwIfDebug
import kotlin.math.floor
import kotlin.math.roundToInt

val EPS = 1e-5.toFloat()

// Entries are either a key, or a gap.
// Gaps are added if the row is mostly regular-width keys and there are fewer keys in this row
// e.g.
// q w e r t y u i o p
// _a s d f g h j k l_
// ___z x c v b n m___
// ^^^ gap     gap ^^^
sealed class LayoutEntry(val widthPx: Float) {
    class Key(val data: ComputedKeyData, widthPx: Float, val rowSpan: Int = 1, val heightOverride: Float? = null) : LayoutEntry(widthPx)
    class Gap(widthPx: Float, val expandHitbox: Boolean = true): LayoutEntry(widthPx)
}

// Split a row into two, for split keyboard layouts.
// If there is an even number of entries, it will be split in the middle
// If there is an odd number, the middle entry will be duplicated
fun List<LayoutEntry>.splitRow(): Pair<List<LayoutEntry>, List<LayoutEntry>> {
    val row0 = subList(0, (size / 2.0f).roundToInt() )
    val row1 = subList(floor(size / 2.0f).roundToInt(), size)

    return Pair(row0, row1)
}

// Adds gaps, keeping anchored keys anchored.
// If only one side has an anchored key, the entire gap will be added
// to the side without an anchored key
fun List<LayoutEntry.Key>.addGap(totalGap: Float): List<LayoutEntry> {
    if(totalGap == 0.0f) {
        return this
    } else {
        val firstGapIdx = indexOfFirst { !it.data.anchored }.let {
            if(it == -1) 0 else it
        }
        val finalGapIdx = indexOfLast { !it.data.anchored }.let {
            if(it == -1) size - 1 else it
        }

        if(firstGapIdx == -1) return this

        val hasAnchorLeft = firstGapIdx != 0
        val hasAnchorRight = finalGapIdx != size - 1

        return filterIsInstance<LayoutEntry>().toMutableList().apply {
            var gapLeft =  totalGap / 2.0f
            var gapRight = totalGap / 2.0f

            if(hasAnchorLeft && !hasAnchorRight) {
                gapLeft = 0.0f
                gapRight = totalGap
            } else if(hasAnchorRight && !hasAnchorLeft) {
                gapLeft = totalGap
                gapRight = 0.0f
            }

            add(firstGapIdx, LayoutEntry.Gap(gapLeft))
            add(finalGapIdx + 2, LayoutEntry.Gap(gapRight))
        }
    }
}

data class LayoutRow(
    val entries: List<LayoutEntry>,
    val widths: Map<KeyWidth, Float>,
    val height: Float,
    val splittable: Boolean,
    val splitHalvesOverride: Pair<List<LayoutEntry>, List<LayoutEntry>>? = null
)

val ArrowRow = Row(
    letters = listOf(
        BaseKey("!icon/action_up|!code/action_up"),
        BaseKey("!icon/action_down|!code/action_down"),
        BaseKey("!icon/action_left|!code/action_left"),
        BaseKey("!icon/action_right|!code/action_right"),
    ),
    attributes = KeyAttributes(
        width = KeyWidth.Grow,
        style = KeyVisualStyle.Raised,
        showPopup = false,
        repeatableEnabled = true
    ),
    splittable = false,
    rowHeight = 1.5
)

data class LayoutParams(
    val size: ComputedKeyboardSize,
    val gap: Dp,
    val standardRowHeight: Double,
    val element: KeyboardLayoutElement,
)

data class LayoutEngine(
    val context: Context,
    val keyboard: Keyboard,
    val params: KeyboardParams,
    val layoutParams: LayoutParams
) {
    private val studioCfg = StudioConfigStore.get(context)
    val horizontalGap = layoutParams.gap * studioCfg.horizontalGapScale
    val verticalGap = layoutParams.gap * 2 * studioCfg.verticalGapScale

    val effectiveRows = keyboard.getEffectiveRows(params.mId.mNumberRowMode)

    private val rows = run {
        val filteredRows = effectiveRows.filter {
            // Filter the Number row, when it's not active
            when(keyboard.numberRowMode) {
                NumberRowMode.UserConfigurable -> !it.isNumberRow || params.mId.mNumberRow
                NumberRowMode.AlwaysEnabled    -> !it.isNumberRow || it.isNumberRow
                NumberRowMode.AlwaysDisabled   -> !it.isNumberRow
            }
        }.filter {
            // Display filler rows only when number row is explicitly active
            it.numRowMode.displayByDefault ||
                    (it.numRowMode.displayWhenExplicitlyActive && params.mId.mNumberRow) ||
                    (it.numRowMode.displayWhenExplicitlyInactive && !params.mId.mNumberRow)
        }

        val finalRows = filteredRows +
                if(params.mId.mArrowRow) { listOf(ArrowRow) } else { emptyList() }

        finalRows
    }

    private val density = context.resources.displayMetrics.density
    private val deleteLeftGapPx = studioCfg.deleteLeftGapDp * density
    private val spacebarTopGapPx = studioCfg.spacebarTopGapDp * density
    private val arrowRowTopGapPx = if (rows.any { it === ArrowRow }) studioCfg.arrowRowTopGapDp * density else 0.0f
    private val hasNumberRowActive = rows.any { it.isNumberRow }
    private val numberRowBottomGapPx = if (layoutParams.size is SplitKeyboardSize && hasNumberRowActive && studioCfg.splitNumberRowMode != "split_halves") {
        studioCfg.numberRowBottomGapDp * density
    } else 0.0f


    private val totalRowHeight = params.mId.mHeight.toFloat()

    private val horizontalGapPx = (horizontalGap.value * density)
    private val verticalGapPx = (verticalGap.value * density)
    private val rowWeightSum = rows.filter { !it.isBottomRow }.sumOf {
        if (it === ArrowRow) it.rowHeight * studioCfg.arrowRowHeightScale else it.rowHeight
    }
    private val effectiveTotalRowHeight = (totalRowHeight - spacebarTopGapPx - arrowRowTopGapPx - numberRowBottomGapPx).coerceAtLeast(100.0f)
    private fun computeRowHeight(): Double {
        val normalKeyboardHeight = effectiveTotalRowHeight
        return when(keyboard.bottomRowHeightMode) {
            BottomRowHeightMode.Fixed -> ((normalKeyboardHeight - layoutParams.standardRowHeight) / rowWeightSum.coerceAtLeast(0.5))
            BottomRowHeightMode.Flexible -> (normalKeyboardHeight) / (rowWeightSum + rows.filter { it.isBottomRow }.sumOf { it.rowHeight }).coerceAtLeast(0.5)
        }
    }
    private val rowHeightPx = computeRowHeight()
    private val bottomRowHeightPx = when(keyboard.bottomRowHeightMode) {
        BottomRowHeightMode.Fixed -> layoutParams.standardRowHeight
        BottomRowHeightMode.Flexible -> rowHeightPx
    }

    private val isSplitLayout = layoutParams.size is SplitKeyboardSize
    private val isOneHandedLayout = layoutParams.size is OneHandedKeyboardSize
    private val deleteRightExtraPx = when (val sz = layoutParams.size) {
        is SplitKeyboardSize -> sz.deleteRightExtraPx.toFloat()
        is RegularKeyboardSize -> sz.deleteRightExtraPx.toFloat()
        else -> 0.0f
    }
    private val normalRightEdgePx = (params.mId.mWidth - deleteRightExtraPx).coerceAtLeast(100.0f)

    private val layoutWidth = if(isSplitLayout) {
        (layoutParams.size as SplitKeyboardSize).splitLayoutWidth
    } else if(isOneHandedLayout) {
        (layoutParams.size as OneHandedKeyboardSize).layoutWidth
    } else {
        normalRightEdgePx.roundToInt()
    }

    private val unsplitLayoutWidth = if(isSplitLayout) {
        normalRightEdgePx.roundToInt()
    } else {
        layoutWidth
    }
    private val numberRowFullWidth = params.mId.mWidth

    private val minimumBottomFunctionalKeyWidth = (layoutWidth * keyboard.minimumBottomRowFunctionalKeyWidth)

    private val regularKeyWidth = computeRegularKeyWidth()
    private val unsplitRegularKeyWidth = computeRegularKeyWidth(unsplitLayoutWidth)
    private val minimumKeyWidth = regularKeyWidth / 2

    private val minFunctionalKeyWidth = layoutWidth * keyboard.minimumFunctionalKeyWidth
    private val maxFunctionalKeyWidth = (layoutWidth * maxOf(0.15f,
        keyboard.overrideWidths[KeyWidth.FunctionalKey] ?: 0.15f))

    private val bottomRegularKeyWidth = 0.1f * layoutWidth


    private fun computeRegularKeyWidth(layoutWidth: Int = this.layoutWidth): Float {
        return keyboard.overrideWidths[KeyWidth.Regular]?.let { it * layoutWidth.toFloat() } ?: run {
            (layoutWidth.toFloat() / effectiveRows.filter { it.isLetterRow }.maxOf { it.keys.size }.toFloat()) - EPS
        }
    }

    private fun computeRowWidths(row: List<LayoutEntry.Key>, regularKeyWidth: Float, layoutWidth: Float, functionalWidth: Float? = null): Map<KeyWidth, Float> {
        var availableSpace = layoutWidth

        val counts = mutableMapOf<KeyWidth, Int>().apply {
            KeyWidth.entries.forEach {
                set(it, row.count { key -> key.data.width == it })
            }
        }

        val rowWidths = keyboard.overrideWidths.mapValues {
            it.value * layoutWidth
        }.toMutableMap()


        // Special case: shrink regular key width for this row, if needed to fit functional keys
        val localRegularKeyWidth = run {
            if(functionalWidth != null) {
                val remainingSpace = availableSpace - counts.entries.sumOf {
                    if(it.value == 0) {
                        0.0
                    } else when(it.key) {
                        KeyWidth.Regular -> 0.0
                        KeyWidth.FunctionalKey -> functionalWidth.toDouble() * it.value
                        KeyWidth.Grow -> Double.NaN // TODO: Not sure what to do if a Grow is in the same row
                        else -> (rowWidths[it.key]?.toDouble() ?: 0.0) * it.value
                    }
                }.toFloat()

                val maxRegularKeyWidth = if(remainingSpace.isNaN()) {
                    Float.POSITIVE_INFINITY
                } else {
                    remainingSpace / counts[KeyWidth.Regular]!!.toFloat()
                }

                regularKeyWidth.coerceAtMost(maxRegularKeyWidth)
            } else {
                regularKeyWidth
            }
        }.let {
            if(it.isInfinite() || it.isNaN()) {
                throwIfDebug(Exception("Infinite or NaN regular key width: ${it}"))
                1.0f
            } else it
        }

        // Subtract regular keys
        rowWidths.putIfAbsent(KeyWidth.Regular, localRegularKeyWidth)
        availableSpace -= rowWidths[KeyWidth.Regular]!! * counts[KeyWidth.Regular]!!
        assert(availableSpace >= 0) {
            "Ran out of space!\nWidths: $rowWidths\nLayout width: $layoutWidth\nAvailable space: $availableSpace\nCounts: $counts"
        }
        counts.remove(KeyWidth.Regular)

        // Calculate functional key width, or use the provided one
        rowWidths.putIfAbsent(KeyWidth.FunctionalKey, functionalWidth ?:
            if(counts[KeyWidth.FunctionalKey]!! > 0) {
                if(counts[KeyWidth.Grow]!! > 0) {
                    // The width of functional keys is indeterminate within this row,
                    // we will need to do a second pass to find a fitting width.
                    // For now, set it to minimum width.
                    minimumKeyWidth
                } else {
                    // The width of functional keys fills the available space.
                    availableSpace / counts[KeyWidth.FunctionalKey]!!.toFloat()
                }
            } else {
                0.0f
            }
        )

        availableSpace -= rowWidths[KeyWidth.FunctionalKey]!! * counts[KeyWidth.FunctionalKey]!!.toFloat()
        //assert(availableSpace >= 0)
        counts.remove(KeyWidth.FunctionalKey)

        // Subtract remaining custom keys
        counts.forEach {
            if(it.key != KeyWidth.Grow && it.value > 0) {
                availableSpace -= it.value * (rowWidths[it.key] ?: throw IllegalStateException("Custom width ${it.key} is present, but width undeclared. Declared widths: $rowWidths"))
            }
        }

        // Set grow key width
        rowWidths.putIfAbsent(KeyWidth.Grow, if(counts[KeyWidth.Grow]!! > 0) {
            availableSpace / counts[KeyWidth.Grow]!!.toFloat()
        } else {
            0.0f
        })
        //assert(availableSpace >= 0.0f)

        return rowWidths
    }

    private fun measureSplitHalfTargetWidth(rows: List<LayoutRow>): Float {
        if (!isSplitLayout) return layoutWidth.toFloat()
        val maxLetterHalf = rows.mapIndexed { i, row ->
            val src = this.rows.getOrNull(i)
            if (!row.splittable || src?.isBottomRow == true || src === ArrowRow) {
                0.0f
            } else if (row.entries.firstOrNull { it is LayoutEntry.Key && it.data.width == KeyWidth.Grow } != null) {
                0.0f
            } else {
                row.entries.splitRow().first.sumOf { it.widthPx.toDouble() }.toFloat()
            }
        }.maxOrNull() ?: 0.0f
        return if (maxLetterHalf > 1.0f) maxLetterHalf else (layoutWidth * 0.5f)
    }

    private fun alignForSplitLayout(rows: List<LayoutRow>): List<LayoutRow> {
        if(!isSplitLayout) return rows

        val splitWidths = rows.mapIndexed { i, row ->
            val src = this.rows.getOrNull(i)
            if(!row.splittable || src?.isBottomRow == true || src === ArrowRow) {
                0.0f
            } else if(row.entries.firstOrNull { it is LayoutEntry.Key && it.data.width == KeyWidth.Grow } != null) {
                0.0f
            } else {
                row.entries.splitRow().first.sumOf { it.widthPx.toDouble() }.toFloat()
            }
        }

        val maxSplitWidth = splitWidths.maxOrNull() ?: 0.0f
        if (maxSplitWidth <= 0.0f) return rows

        return rows.mapIndexed { i, row ->
            val src = this.rows.getOrNull(i)
            if(!row.splittable || src?.isBottomRow == true || src === ArrowRow) return@mapIndexed row

            val currentRowWidth = splitWidths[i].let { width ->
                if(width == 0.0f) {
                    row.entries.sumOf {
                        if(it is LayoutEntry.Key && it.data.width == KeyWidth.Grow) {
                            0.0f
                        } else {
                            it.widthPx
                        }.toDouble()
                    }.toFloat()
                } else {
                    width
                }
            }

            val extraSpace = maxSplitWidth - currentRowWidth

            val growTarget = if(splitWidths[i] == 0.0f) {
                KeyWidth.Grow
            } else {
                KeyWidth.Regular
            }

            val growableKeyCount = row.entries.filterIsInstance<LayoutEntry.Key>().count {
                it.data.width == growTarget
            }
            if (growableKeyCount <= 0) return@mapIndexed row

            val widthPerKey = 2 * extraSpace / growableKeyCount
            LayoutRow(
                entries = row.entries.map { entry ->
                    if(entry is LayoutEntry.Key && entry.data.width == growTarget) {
                        LayoutEntry.Key(entry.data, if(growTarget == KeyWidth.Regular) {
                            entry.widthPx + widthPerKey
                        } else {
                            widthPerKey
                        }, rowSpan = entry.rowSpan, heightOverride = entry.heightOverride)
                    } else {
                        entry
                    }
                },
                widths = row.widths,
                height = row.height,
                splittable = row.splittable,
                splitHalvesOverride = row.splitHalvesOverride
            )
        }
    }

    private fun formatBottomAndArrowRows(rows: List<LayoutRow>): List<LayoutRow> {
        val bottomGapPx = (studioCfg.bottomKeyGapDp * density).coerceIn(0f, 14f * density)
        val funcScale = studioCfg.bottomFunctionalWidthScale.coerceIn(0.65f, 1.35f)
        val commaScale = studioCfg.commaWidthScale.coerceIn(0.65f, 2.2f)
        val emojiScale = studioCfg.emojiWidthScale.coerceIn(0.55f, 1.5f)
        val commaEmojiGapPx = (studioCfg.commaEmojiExtraGapDp * density).coerceIn(0f, 14f * density)
        val splitHalfW = measureSplitHalfTargetWidth(rows)

        fun isCommaKey(k: LayoutEntry.Key): Boolean =
            k.data.code == ','.code || k.data.label == ","
        fun isEmojiKey(k: LayoutEntry.Key): Boolean =
            k.data.code == Constants.CODE_EMOJI || k.data.icon.contains("emoji", ignoreCase = true)
        fun keyScaleFor(k: LayoutEntry.Key): Float = when {
            isCommaKey(k) -> funcScale * commaScale
            isEmojiKey(k) -> funcScale * emojiScale
            else -> funcScale
        }
        fun extraGapAfter(a: LayoutEntry.Key, b: LayoutEntry.Key?): Float =
            if (b != null && ((isCommaKey(a) && isEmojiKey(b)) || (isEmojiKey(a) && isCommaKey(b)))) {
                commaEmojiGapPx
            } else 0f

        // Safe spacebar stick-out toward center (positive = stick out closer to center, negative = tuck in!)
        val maxSafeStickOut = ((normalRightEdgePx - 2f * splitHalfW) * 0.5f - (studioCfg.splitCenterGapMinDp * 0.55f * density).coerceAtLeast(5f * density))
            .coerceAtLeast(0f)
        val rawStickOutPx = studioCfg.splitSpacebarStickOutDp * density
        val effStickOutPx = rawStickOutPx.coerceIn((-splitHalfW * 0.25f), maxSafeStickOut)

        fun buildSplitBottomHalf(
            funcs: List<LayoutEntry.Key>,
            spaceKey: LayoutEntry.Key,
            halfW: Float,
            spaceFirst: Boolean
        ): List<LayoutEntry> {
            val targetHalfW = (halfW + effStickOutPx).coerceAtLeast(halfW * 0.65f)
            val gapCount = funcs.size
            val pairExtra = buildList {
                for (j in 0 until (funcs.size - 1)) add(extraGapAfter(funcs[j], funcs[j + 1]))
            }.sum()
            val minSpaceW = (targetHalfW * 0.20f).coerceAtLeast(22f * density)
            val maxNonSpaceW = (targetHalfW - minSpaceW).coerceAtLeast(0f)
            val rawFuncsW = funcs.sumOf { (it.widthPx * keyScaleFor(it)).toDouble() }.toFloat()
            val rawGapsW = gapCount * bottomGapPx + pairExtra

            var effScale = 1.0f
            var effGap = bottomGapPx
            var effPairScale = 1.0f
            if (rawFuncsW + rawGapsW > maxNonSpaceW) {
                val roomForGaps = (maxNonSpaceW - rawFuncsW).coerceAtLeast(0f)
                if (rawGapsW > 0.5f) {
                    val gRatio = (roomForGaps / rawGapsW).coerceIn(0f, 1f)
                    effGap = bottomGapPx * gRatio
                    effPairScale = gRatio
                } else {
                    effGap = 0f
                    effPairScale = 0f
                }
                if (rawFuncsW > maxNonSpaceW && rawFuncsW > 1f) {
                    effScale = (maxNonSpaceW / rawFuncsW).coerceIn(0.30f, 1f)
                }
            }
            val actualFuncsW = funcs.sumOf { (it.widthPx * keyScaleFor(it) * effScale).toDouble() }.toFloat()
            val actualGapsW = gapCount * effGap + pairExtra * effPairScale
            val spaceW = (targetHalfW - actualFuncsW - actualGapsW).coerceAtLeast(minSpaceW)

            return buildList {
                if (spaceFirst) {
                    add(LayoutEntry.Key(spaceKey.data, spaceW, spaceKey.rowSpan, spaceKey.heightOverride))
                    funcs.forEachIndexed { idx, fk ->
                        val g = effGap + (if (idx > 0) extraGapAfter(funcs[idx - 1], fk) * effPairScale else 0f)
                        if (g > 0.5f) add(LayoutEntry.Gap(g, expandHitbox = false))
                        add(LayoutEntry.Key(fk.data, fk.widthPx * keyScaleFor(fk) * effScale, fk.rowSpan, fk.heightOverride))
                    }
                } else {
                    funcs.forEachIndexed { idx, fk ->
                        add(LayoutEntry.Key(fk.data, fk.widthPx * keyScaleFor(fk) * effScale, fk.rowSpan, fk.heightOverride))
                        val nextFk = funcs.getOrNull(idx + 1)
                        val g = effGap + extraGapAfter(fk, nextFk) * effPairScale
                        if (g > 0.5f) add(LayoutEntry.Gap(g, expandHitbox = false))
                    }
                    add(LayoutEntry.Key(spaceKey.data, spaceW, spaceKey.rowSpan, spaceKey.heightOverride))
                }
            }
        }

        fun buildEqualArrowEntries(group: List<LayoutEntry.Key>, totalW: Float): List<LayoutEntry> {
            val gaps = (group.size - 1).coerceAtLeast(0)
            val effGap = if (gaps > 0) bottomGapPx.coerceAtMost((totalW * 0.35f) / gaps) else 0f
            val keyW = ((totalW - gaps * effGap) / group.size.coerceAtLeast(1)).coerceAtLeast(8f * density)
            return buildList {
                group.forEachIndexed { kIdx, k ->
                    if (kIdx > 0 && effGap > 0.5f) add(LayoutEntry.Gap(effGap, expandHitbox = false))
                    add(LayoutEntry.Key(k.data, keyW, k.rowSpan, k.heightOverride))
                }
            }
        }

        return rows.mapIndexed { i, row ->
            val src = this.rows.getOrNull(i) ?: return@mapIndexed row
            when {
                src.isBottomRow -> {
                    val allKeys = row.entries.filterIsInstance<LayoutEntry.Key>()
                    val spaceIdx = allKeys.indexOfFirst { it.data.code == Constants.CODE_SPACE || it.data.width == KeyWidth.Grow }
                    if (spaceIdx == -1) return@mapIndexed row

                    val spaceKey = allKeys[spaceIdx]
                    if (isSplitLayout && studioCfg.splitBottomRow) {
                        val leftFuncs = allKeys.subList(0, spaceIdx)
                        val rightFuncs = allKeys.subList(spaceIdx + 1, allKeys.size)
                        val leftHalf = buildSplitBottomHalf(leftFuncs, spaceKey, splitHalfW, spaceFirst = false)
                        val rightHalf = buildSplitBottomHalf(rightFuncs, spaceKey, splitHalfW, spaceFirst = true)
                        row.copy(splittable = true, splitHalvesOverride = Pair(leftHalf, rightHalf))
                    } else {
                        val totalRowW = row.entries.sumOf { it.widthPx.toDouble() }.toFloat()
                            .let { if (it > 1f) it else unsplitLayoutWidth.toFloat() }
                        val nonSpaceKeys = allKeys.filterIndexed { idx2, _ -> idx2 != spaceIdx }
                        val gapCount = (allKeys.size - 1).coerceAtLeast(0)
                        val pairExtra = buildList {
                            for (j in 0 until (allKeys.size - 1)) add(extraGapAfter(allKeys[j], allKeys[j + 1]))
                        }.sum()
                        val minSpaceW = (totalRowW * 0.20f).coerceAtLeast(36f * density)
                        val maxNonSpaceW = (totalRowW - minSpaceW).coerceAtLeast(0f)
                        val rawFuncsW = nonSpaceKeys.sumOf { (it.widthPx * keyScaleFor(it)).toDouble() }.toFloat()
                        val rawGapsW = gapCount * bottomGapPx + pairExtra

                        var effScale = 1.0f
                        var effGap = bottomGapPx
                        var effPairScale = 1.0f
                        if (rawFuncsW + rawGapsW > maxNonSpaceW) {
                            val roomForGaps = (maxNonSpaceW - rawFuncsW).coerceAtLeast(0f)
                            if (rawGapsW > 0.5f) {
                                val gRatio = (roomForGaps / rawGapsW).coerceIn(0f, 1f)
                                effGap = bottomGapPx * gRatio
                                effPairScale = gRatio
                            } else {
                                effGap = 0f
                                effPairScale = 0f
                            }
                            if (rawFuncsW > maxNonSpaceW && rawFuncsW > 1f) {
                                effScale = (maxNonSpaceW / rawFuncsW).coerceIn(0.30f, 1f)
                            }
                        }
                        val actualFuncsW = nonSpaceKeys.sumOf { (it.widthPx * keyScaleFor(it) * effScale).toDouble() }.toFloat()
                        val actualGapsW = gapCount * effGap + pairExtra * effPairScale
                        val spaceW = (totalRowW - actualFuncsW - actualGapsW).coerceAtLeast(minSpaceW)

                        val entries = buildList {
                            allKeys.forEachIndexed { idx2, k ->
                                if (idx2 > 0) {
                                    val g = effGap + extraGapAfter(allKeys[idx2 - 1], k) * effPairScale
                                    if (g > 0.5f) add(LayoutEntry.Gap(g, expandHitbox = false))
                                }
                                val w = if (idx2 == spaceIdx) spaceW else k.widthPx * keyScaleFor(k) * effScale
                                add(LayoutEntry.Key(k.data, w, k.rowSpan, k.heightOverride))
                            }
                        }
                        row.copy(entries = entries, splittable = false, splitHalvesOverride = null)
                    }
                }
                src === ArrowRow -> {
                    val allKeys = row.entries.filterIsInstance<LayoutEntry.Key>()
                    if (allKeys.size < 2) return@mapIndexed row
                    if (isSplitLayout && studioCfg.splitArrowRow) {
                        val splitAt = (allKeys.size + 1) / 2
                        val leftHalf = buildEqualArrowEntries(allKeys.subList(0, splitAt), splitHalfW)
                        val rightHalf = buildEqualArrowEntries(allKeys.subList(splitAt, allKeys.size), splitHalfW)
                        row.copy(splittable = true, splitHalvesOverride = Pair(leftHalf, rightHalf))
                    } else {
                        val totalRowW = row.entries.sumOf { it.widthPx.toDouble() }.toFloat()
                            .let { if (it > 1f) it else unsplitLayoutWidth.toFloat() }
                        val entries = buildEqualArrowEntries(allKeys, totalRowW)
                        row.copy(entries = entries, splittable = false, splitHalvesOverride = null)
                    }
                }
                else -> row
            }
        }
    }

    private fun buildLayoutRow(
        computedRowWithoutWidths: List<LayoutEntry.Key>,
        widths: Map<KeyWidth, Float>,
        height: Float,
        splittable: Boolean,
        explicitLayoutWidth: Float
    ): LayoutRow {
        val computedRow = computedRowWithoutWidths.map { key ->
            LayoutEntry.Key(key.data, widths[key.data.width]!!, key.rowSpan)
        }

        val totalRowWidth = computedRow.sumOf { it.widthPx.toDouble() }.toFloat()

        val rowLayoutWidth = explicitLayoutWidth
        val entries = mergeDuplicates(computedRow.addGap(rowLayoutWidth - totalRowWidth))

        return LayoutRow(
            entries = entries,
            widths = widths,
            height = height,
            splittable = splittable
        )
    }

    private fun computeRows(rows: List<Row>): List<LayoutRow> {
        fun isEffectiveSplittable(r: Row): Boolean = when {
            r.isNumberRow -> isSplitLayout && studioCfg.splitNumberRowMode == "split_halves"
            r.isBottomRow -> isSplitLayout && studioCfg.splitBottomRow
            r === ArrowRow -> isSplitLayout && studioCfg.splitArrowRow
            else -> r.splittable
        }
        val rowLayoutWidths = rows.map {
            when {
                it.isNumberRow && isSplitLayout && studioCfg.splitNumberRowMode == "separate_full" -> numberRowFullWidth
                isEffectiveSplittable(it) -> layoutWidth
                else -> unsplitLayoutWidth
            }.toFloat()
        }

        val numberRowRegularWidth = computeRegularKeyWidth(numberRowFullWidth)
        val rowRegularKeyWidths = rows.map {
            // Special case: action row uses regular key width to match the other rows
            if(it.isBottomRow) {
                bottomRegularKeyWidth
            } else if(it.isNumberRow && isSplitLayout && studioCfg.splitNumberRowMode == "separate_full") {
                numberRowRegularWidth
            } else if(isEffectiveSplittable(it)) {
                regularKeyWidth
            } else {
                unsplitRegularKeyWidth
            }.toFloat()
        }

        // Measure key coordinate
        val numColumnsPerRow = mutableListOf<Int>()
        rows.forEach { row ->
            val numColumns = row.keys.sumOf { if(it.countsToKeyCoordinate(params, row, keyboard)) (1 as Int) else 0 }
            if(numColumns > 0) {
                numColumnsPerRow.add(numColumns)
            }
        }

        val keyCoordinateMeasurement = KeyCoordinateMeasurement(
            totalRows = numColumnsPerRow.size,
            numColumnsByRow = numColumnsPerRow.toList()
        )

        var regularRow = 0
        val computedRowWithoutWidths = rows.map { row ->
            var regularColumn = 0
            row.keys.mapNotNull { key ->
                val coordinate = KeyCoordinate(
                    regularRow,
                    regularColumn,
                    layoutParams.element,
                    keyCoordinateMeasurement
                )

                key.computeData(params, row, keyboard, coordinate)?.let { data ->
                    if(data.countsToKeyCoordinate) {
                        regularColumn += 1
                    }

                    LayoutEntry.Key(data, widthPx = -1.0f, rowSpan = data.rowSpan)
                }
            }.let {
                if (regularColumn > 0) {
                    regularRow += 1
                }
                it
            }
        }

        val rowWidths = computedRowWithoutWidths.mapIndexed { i, it ->
            computeRowWidths(
                row = it,
                regularKeyWidth = rowRegularKeyWidths[i],
                layoutWidth = rowLayoutWidths[i]
            )
        }.let { preWidths ->
            // Find the smallest functional key width
            val functionalWidth = (
                preWidths.map { it[KeyWidth.FunctionalKey]!! }
                    .filter { it > minimumKeyWidth }
                    .minOrNull() ?: minimumKeyWidth
            ).coerceIn(minFunctionalKeyWidth, maxFunctionalKeyWidth)

            computedRowWithoutWidths.mapIndexed { i, it ->
                computeRowWidths(
                    row = it,
                    regularKeyWidth = rowRegularKeyWidths[i],
                    layoutWidth = rowLayoutWidths[i],
                    functionalWidth = if (rows[i].isBottomRow && keyboard.bottomRowWidthMode.separateFunctional) {
                        maxOf(minimumBottomFunctionalKeyWidth, functionalWidth)
                    } else {
                        functionalWidth
                    }
                )
            }
        }


        val computedRowWithWidths = computedRowWithoutWidths.mapIndexed { i, row ->
            val height = if(rows[i].isBottomRow) {
                bottomRowHeightPx
            } else if (rows[i] === ArrowRow) {
                (rows[i].rowHeight * studioCfg.arrowRowHeightScale * rowHeightPx)
            } else {
                (rows[i].rowHeight * rowHeightPx)
            }

            buildLayoutRow(
                row,
                rowWidths[i],
                height.toFloat(),
                isEffectiveSplittable(rows[i]),
                rowLayoutWidths[i]
            )
        }

        var result = computedRowWithWidths
        result = processRowSpan(result)
        result = mirrorForOneHanded(result)
        result = alignForSplitLayout(result)
        result = formatBottomAndArrowRows(result)

        return result
    }

    private fun processRowSpan(rows: List<LayoutRow>): List<LayoutRow> {
        // Post-process rowSpan: set heightOverride on spanning keys and replace
        // corresponding entries in subsequent rows with gaps
        val rowSpanProcessed = rows.toMutableList()
        for (rowIdx in rowSpanProcessed.indices) {
            val row = rowSpanProcessed[rowIdx]
            val newEntries = row.entries.mapIndexed { entryIdx, entry ->
                if (entry is LayoutEntry.Key && entry.rowSpan > 1) {
                    // Accumulate height from this row and the next (rowSpan - 1) rows
                    var totalHeight = row.height
                    for (spanOffset in 1 until entry.rowSpan) {
                        val targetRowIdx = rowIdx + spanOffset
                        if (targetRowIdx < rowSpanProcessed.size) {
                            totalHeight += rowSpanProcessed[targetRowIdx].height

                            // Replace the matching entry in the subsequent row with a gap
                            val targetRow = rowSpanProcessed[targetRowIdx]
                            val targetEntries = targetRow.entries.toMutableList()

                            // Find the entry at the same horizontal position
                            var currentX = 0.0f
                            var sourceX = 0.0f
                            for (j in 0 until entryIdx) {
                                sourceX += row.entries[j].widthPx
                            }

                            for (j in targetEntries.indices) {
                                if (Math.abs(currentX - sourceX) < 1.0f &&
                                    Math.abs(targetEntries[j].widthPx - entry.widthPx) < 1.0f) {
                                    targetEntries[j] = LayoutEntry.Gap(targetEntries[j].widthPx)
                                    break
                                }
                                currentX += targetEntries[j].widthPx
                            }

                            rowSpanProcessed[targetRowIdx] = targetRow.copy(entries = targetEntries)
                        }
                    }
                    LayoutEntry.Key(entry.data, entry.widthPx, entry.rowSpan, heightOverride = totalHeight)
                } else {
                    entry
                }
            }
            rowSpanProcessed[rowIdx] = row.copy(entries = newEntries)
        }

        return rowSpanProcessed
    }

    private fun mirrorForOneHanded(rows: List<LayoutRow>): List<LayoutRow> {
        if(!isOneHandedLayout || !keyboard.mirrorInOneHanded) return rows

        val direction = (layoutParams.size as OneHandedKeyboardSize).direction
        if(direction != OneHandedDirection.Left) return rows

        return rows.map { row ->
            row.copy(entries = swapOuterKeys(row.entries))
        }
    }

    // Swap the leading and trailing non-Regular-width entries (functional keys, gaps, grow keys)
    // while keeping the inner letter keys in their original order.
    private fun swapOuterKeys(entries: List<LayoutEntry>): List<LayoutEntry> {
        fun isOuter(entry: LayoutEntry): Boolean = when(entry) {
            is LayoutEntry.Gap -> true
            is LayoutEntry.Key -> entry.data.width != KeyWidth.Regular && entry.data.anchored
        }

        val leadingCount = entries.indexOfFirst { !isOuter(it) }.let { if(it == -1) entries.size else it }
        val trailingCount = entries.asReversed().indexOfFirst { !isOuter(it) }.let { if(it == -1) entries.size else it }

        if(leadingCount == 0 && trailingCount == 0) return entries
        if(leadingCount + trailingCount >= entries.size) return entries

        val leading = entries.subList(0, leadingCount)
        val middle = entries.subList(leadingCount, entries.size - trailingCount)
        val trailing = entries.subList(entries.size - trailingCount, entries.size)

        return trailing + middle + leading
    }

    private fun mergeDuplicates(row: List<LayoutEntry>): List<LayoutEntry> {
        if(row.isEmpty()) return emptyList()

        return row.fold(mutableListOf()) { acc, curr ->
            if(acc.isEmpty()) {
                acc.add(curr)
            } else {
                val last = acc.last()
                if (last is LayoutEntry.Key && curr is LayoutEntry.Key && last.data == curr.data) {
                    val lastVal = acc.removeAt(acc.size - 1)
                    acc.add(LayoutEntry.Key(
                        data = curr.data,
                        widthPx = last.widthPx + curr.widthPx,
                        rowSpan = curr.rowSpan
                    ))
                } else {
                    acc.add(curr)
                }
            }

            acc
        }
    }

    private val validNumbersForHint = "1234567890".map { it.toString() }.map { params.mTextsSet.resolveTextReference("!text/keyspec_symbols_$it") ?: it }.toSet()
    private val englishNumbers = "1234567890".map { it.toString() }.toSet()
    private val blacklistedHintsForNumbers = buildList {
        // Subscripts/superscripts, fractions
        addAll((0x2070 .. 0x208E).map { it.toChar() })
        addAll((0x2150 .. 0x215F).map { it.toChar() })
        add('\u00B0')
        add('\u00B2')
        add('\u00B3')
        add('\u00B9')
        add('\u00BC')
        add('\u00BD')
        add('\u00BE')
    }.map { it.toString() }.toSet()
    private val showAllHintsSetting = params.mId.mLongPressKeySettings.showHints

    private fun computedKeyToKey(row: Int, col: Int, data: ComputedKeyData, x: Int, y: Int, width: Int, height: Int, leftGap: LayoutEntry.Gap?, rightGap: LayoutEntry.Gap?): org.futo.inputmethod.keyboard.Key? {
        // These keys are empty keys and do not get added, leaving an empty gap in place of the key
        // The hitbox of other keys does not get expanded to include this gap though, unlike
        // gaps added for centering rows
        if(data.label.isEmpty() && data.icon.isEmpty() && data.code == Constants.CODE_UNSPECIFIED)
            return null


        val actionsFlags = if(!data.showPopup) { KeyConsts.ACTION_FLAGS_NO_KEY_PREVIEW } else { 0 } or
                if(data.longPressEnabled) { KeyConsts.ACTION_FLAGS_ENABLE_LONG_PRESS } else { 0 } or
                if(data.repeatable) { KeyConsts.ACTION_FLAGS_IS_REPEATABLE } else { 0 }

        // Raised key rows (arrow row) intentionally draw taller than a standard row, so they must
        // not be clamped back down to the standard height
        val verticalGapForKey = when {
            keyboard.rowHeightMode.clampHeight
                    && data.style != KeyVisualStyle.Raised
                    && height > data.rowSpan * layoutParams.standardRowHeight ->
                height - data.rowSpan * layoutParams.standardRowHeight

            else ->
                0.0
        } + verticalGapPx

        val hasExplicitHint = data.hint.isNotEmpty()

        val hint = when {
            // If we have an explicit hint, use the specified hint
            hasExplicitHint -> data.hint

            // If we have no explicit hint, and show hints setting is disabled,
            // then either show a number or nothing
            !showAllHintsSetting -> //&& params.mId.mElement.kind.isAlphabet ->
                data.moreKeys.mapNotNull { it.mLabel }.firstOrNull { validNumbersForHint.contains(it) && it != data.label } ?: ""

            // In the situation that this is a number, only show a hint if it's not a tiny little
            // superscript or subscript
            englishNumbers.contains(data.label) && validNumbersForHint.contains(data.label)
                ->
                data.moreKeys.firstOrNull {
                    it.mLabel != null
                            && !blacklistedHintsForNumbers.contains(it.mLabel)
                            && it.mLabel != data.label
                }?.mLabel ?: ""

            // If we have no explicit hint and show hints setting is enabled (or we are in symbols menu),
            // set this to null which will later automatically select a hint based on
            // the first element of moreKeys
            else -> null
        }

        // For the spacebar specifically, extend the hitbox all the way down to include the padded area,
        // unless arrow row is active
        val extendedBottomPadding = if(data.style == KeyVisualStyle.Spacebar && data.code == Constants.CODE_SPACE && !params.mId.mArrowRow) {
            layoutParams.size.padding.bottom
        } else {
            0
        }

        return org.futo.inputmethod.keyboard.Key(
            code = data.code,
            label = data.label,
            width = width - horizontalGapPx.roundToInt(),
            height = height - verticalGapForKey.roundToInt(),
            iconId = data.icon,
            x = x,
            y = y,
            actionFlags = actionsFlags,
            horizontalGap = horizontalGapPx.roundToInt(),
            verticalGap = verticalGapForKey.roundToInt(),
            labelFlags = data.labelFlags,
            moreKeys = data.moreKeys,
            moreKeysColumnAndFlags = data.moreKeyFlags,
            visualStyle = data.style,
            outputText = data.outputText,
            hintLabel = hint,
            isFastLongPress = data.fastLongPress,

            // Add leftGap and rightGap to the hitbox
            // This makes the following area tappable,
            // otherwise taps there wouldn't be registered
            // q w e r t y u i o p
            // #a s d f g h j k l#
            // ^                 ^
            // taps A       taps L
            // Also add bottom padding for spacebar
            hitBox = Rect(
                x - (leftGap?.widthPx?.roundToInt() ?: 0),
                y,
                x + width + (rightGap?.widthPx?.roundToInt() ?: 0),
                y + height + extendedBottomPadding
            ),

            // Add flick keys
            flickKeys = data.flick?.let {
                it.directions
                    .mapValues { computedKeyToKey(0, 0, it.value, x, y, width, height, null, null) }
                    .filterValues { it != null }
                    .mapValues { it.value!! }
            },

            labelOverride = data.flick?.label,
            iconOverride = data.flick?.icon,

            row = row,
            column = col,
            swipeCodeOverride = data.swipeLetter?.let {
                it.firstNotNullOfOrNull { it.code }
            }
        )
    }

    private fun addKey(row: Int, col: Int, data: ComputedKeyData, x: Int, y: Int, width: Int, height: Int, leftGap: LayoutEntry.Gap?, rightGap: LayoutEntry.Gap?) {
        val key = computedKeyToKey(row, col, data, x, y, width, height, leftGap, rightGap) ?: return
        params.onAddKey(key)
    }

    private fun addRow(idx: Int, row: List<LayoutEntry>, x: Float, y: Int, height: Int) {
        var currentX = x
        var colNum = 0
        row.forEachIndexed { i, entry ->
            when(entry) {
                is LayoutEntry.Gap -> { }
                is LayoutEntry.Key -> {
                    // Adding gaps is only applicable on unanchored keys on the correct side of the keyboard
                    val leftGap = if(i < row.size / 2 && !entry.data.anchored) { (row.getOrNull(i - 1) as? LayoutEntry.Gap)?.takeIf { it.expandHitbox } } else { null }
                    val rightGap = if(i >= row.size / 2 && !entry.data.anchored) { (row.getOrNull(i + 1) as? LayoutEntry.Gap)?.takeIf { it.expandHitbox } } else { null }

                    val keyHeight = entry.heightOverride?.roundToInt() ?: height
                    addKey(idx, colNum, entry.data, currentX.roundToInt(), y, entry.widthPx.roundToInt(), keyHeight, leftGap, rightGap)

                    // i != colNum because of Gap entries
                    colNum += 1
                }
            }

            currentX += entry.widthPx
        }
    }

    private fun addRowAlignLeft(idx: Int, row: List<LayoutEntry>, y: Int, height: Int)
            = addRow(idx, row, 0.0f, y, height)

    private fun addRowAlignRight(idx: Int, row: List<LayoutEntry>, y: Int, height: Int, allowOuterDeleteOverflow: Boolean = false) {
        val totalW = row.sumOf { it.widthPx.toDouble() }.toFloat()
        val rightEdge = if (allowOuterDeleteOverflow) params.mId.mWidth.toFloat() else normalRightEdgePx
        val startingOffset = (rightEdge - totalW).coerceAtLeast(0.0f)
        addRow(idx, row, startingOffset, y, height)
    }

    /**
     * Pushes ONLY the Delete key rightward into the free outer screen margin (deleteRightExtraPx)
     * so every single letter key stays 100% full width and never gets squished!
     */
    private fun applyDeletePushRight(entries: List<LayoutEntry>): Pair<List<LayoutEntry>, Boolean> {
        if (deleteLeftGapPx <= 0.5f) return entries to false
        val delIdx = entries.indexOfFirst { it is LayoutEntry.Key && it.data.code == Constants.CODE_DELETE }
        if (delIdx <= 0) return entries to false

        val pushPx = if (studioCfg.neverSquishLettersForDelete) {
            deleteRightExtraPx.coerceIn(0.0f, deleteLeftGapPx)
        } else {
            deleteLeftGapPx
        }
        if (pushPx <= 0.5f) return entries to false

        val spacer = LayoutEntry.Gap(pushPx, expandHitbox = false)
        if (studioCfg.neverSquishLettersForDelete) {
            val out = entries.toMutableList()
            out.add(delIdx, spacer)
            return out to true
        }

        // Only if user explicitly turned off "never squish letters"
        val origWidth = entries.sumOf { it.widthPx.toDouble() }.toFloat()
        val extraFromOuter = deleteRightExtraPx.coerceIn(0.0f, pushPx)
        val remainingToCompress = (pushPx - extraFromOuter).coerceAtLeast(0.0f)
        if (remainingToCompress <= 0.5f) {
            val out = entries.toMutableList()
            out.add(delIdx, spacer)
            return out to true
        }
        val scale = ((origWidth - remainingToCompress) / origWidth.coerceAtLeast(1f)).coerceIn(0.75f, 1.0f)
        val scaled = buildList {
            for (i in entries.indices) {
                if (i == delIdx) add(spacer)
                val e = entries[i]
                add(
                    when (e) {
                        is LayoutEntry.Key -> LayoutEntry.Key(e.data, e.widthPx * scale, e.rowSpan, e.heightOverride)
                        is LayoutEntry.Gap -> LayoutEntry.Gap(e.widthPx * scale, e.expandHitbox)
                    }
                )
            }
        }
        return scaled to true
    }
    private val firstLetterRowIndex: Int = rows.indexOfFirst {
        !it.isNumberRow && !it.isBottomRow && it !== ArrowRow && it.letters != null
    }

    private fun addRow(idx: Int, row: LayoutRow, y: Int) {
        val srcRow = this.rows.getOrNull(idx)
        val isSpecialBottom = srcRow?.isBottomRow == true || srcRow === ArrowRow
        if(isSplitLayout && row.splittable) {
            val splitRows = row.splitHalvesOverride ?: row.entries.splitRow()
            var leftEntries = splitRows.first
            val (rightEntriesRaw, pushOuter) = if (isSpecialBottom) {
                splitRows.second to false
            } else {
                applyDeletePushRight(splitRows.second)
            }
            var rightEntries = rightEntriesRaw

            // Duplicate 'y' (first key of right top letter row) onto left split without squeezing!
            if (studioCfg.splitDuplicateY && params.mId.isAlphabetKeyboard() && idx == firstLetterRowIndex && rightEntries.isNotEmpty()) {
                val firstRightKey = rightEntries.firstOrNull { it is LayoutEntry.Key } as? LayoutEntry.Key
                val lastLeftKey = leftEntries.lastOrNull { it is LayoutEntry.Key } as? LayoutEntry.Key
                if (firstRightKey != null && (lastLeftKey == null || lastLeftKey.data.code != firstRightKey.data.code)) {
                    val dupY = LayoutEntry.Key(
                        firstRightKey.data,
                        firstRightKey.widthPx,
                        firstRightKey.rowSpan,
                        firstRightKey.heightOverride
                    )
                    leftEntries = leftEntries + dupY
                    // Enforce user's minimum center gap so Left 'Y' NEVER crowds or touches Right 'Y'!
                    val minGapPx = (studioCfg.splitCenterGapMinDp * density).coerceAtLeast(8f * density)
                    val availW = (if (pushOuter) params.mId.mWidth.toFloat() else normalRightEdgePx)
                    val totalW = leftEntries.sumOf { it.widthPx.toDouble() }.toFloat() +
                            rightEntries.sumOf { it.widthPx.toDouble() }.toFloat()
                    if (totalW + minGapPx > availW && totalW > 1f) {
                        val s = ((availW - minGapPx) / totalW).coerceIn(0.80f, 1.0f)
                        leftEntries = leftEntries.map { e ->
                            when (e) {
                                is LayoutEntry.Key -> LayoutEntry.Key(e.data, e.widthPx * s, e.rowSpan, e.heightOverride)
                                is LayoutEntry.Gap -> LayoutEntry.Gap(e.widthPx * s, e.expandHitbox)
                            }
                        }
                        rightEntries = rightEntries.map { e ->
                            when (e) {
                                is LayoutEntry.Key -> LayoutEntry.Key(e.data, e.widthPx * s, e.rowSpan, e.heightOverride)
                                is LayoutEntry.Gap -> LayoutEntry.Gap(e.widthPx * s, e.expandHitbox)
                            }
                        }
                    }
                }
            }

            addRowAlignLeft(idx, leftEntries, y, row.height.toInt())
            addRowAlignRight(idx, rightEntries, y, row.height.toInt(), allowOuterDeleteOverflow = pushOuter)
        } else {
            val (fullEntries, _) = applyDeletePushRight(row.entries)
            addRowAlignLeft(idx, fullEntries, y, row.height.toInt())
        }
    }
    private fun addKeys(rows: List<LayoutRow>): Int {
        var currentY = 0.0f
        rows.forEachIndexed { i, row ->
            if (this.rows.getOrNull(i)?.isBottomRow == true && spacebarTopGapPx > 0.5f) {
                currentY += spacebarTopGapPx
            }
            if (this.rows.getOrNull(i) === ArrowRow && arrowRowTopGapPx > 0.5f) {
                currentY += arrowRowTopGapPx
            }
            addRow(i, row, currentY.toInt())
            currentY += row.height
            if (this.rows.getOrNull(i)?.isNumberRow == true && numberRowBottomGapPx > 0.5f) {
                currentY += numberRowBottomGapPx
            }
        }
        return currentY.roundToInt()
    }

    fun build(): org.futo.inputmethod.keyboard.Keyboard {
        params.mMoreKeysTemplate = R.xml.kbd_more_keys_keyboard_template
        params.mMaxMoreKeysKeyboardColumn = 5

        params.GRID_WIDTH = context.resources.getInteger(R.integer.config_keyboard_grid_width)
        params.GRID_HEIGHT = context.resources.getInteger(R.integer.config_keyboard_grid_height)

        val rows = computeRows(this.rows)

        val totalKeyboardHeight = addKeys(rows).let { totalRowHeight.roundToInt() } + layoutParams.size.padding.bottom

        params.mOccupiedHeight = totalKeyboardHeight - verticalGapPx.roundToInt()
        params.mOccupiedWidth = params.mId.mWidth
        params.mTopPadding    = 0
        params.mBottomPadding = layoutParams.size.padding.bottom
        params.mLeftPadding   = 0
        params.mRightPadding  = 0

        params.mBaseWidth = params.mOccupiedWidth
        params.mDefaultKeyWidth = regularKeyWidth.roundToInt()
        params.mHorizontalGap = 0
        params.mVerticalGap = 0
        params.mBaseHeight = totalKeyboardHeight
        params.mDefaultRowHeight = rowHeightPx.roundToInt()
        params.mAutoShift = keyboard.autoShift

        try {
            val provider = DynamicThemeProvider.obtainFromContext(context)
            params.mIconsSet.loadIcons(null, provider)
        } catch(_: IllegalArgumentException) {
            Log.w("LayoutEngine", "Unable to load icons, this may cause an exception if it's used later")
        }

        params.mThemeId = 3
        params.mTextsSet.setLocale(params.mId.locale, context)

        params.mProximityCharsCorrectionEnabled = true

        params.mAllowRedundantMoreKeys = true
        params.removeRedundantMoreKeys()

        params.mMostCommonKeyWidth = regularKeyWidth.roundToInt()

        return org.futo.inputmethod.keyboard.Keyboard(params)
    }
}