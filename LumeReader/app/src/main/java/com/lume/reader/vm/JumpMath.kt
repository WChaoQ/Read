package com.lume.reader.vm

import kotlin.math.roundToInt

/**
 * 跳转面板的纯换算逻辑，与 Android / Compose 无关，便于 JVM 单测。
 *
 * 三种格式的「全书比例」分母并不相同，若统一按 `n / total` 换算会稳定地偏一页：
 * - PDF：`seekTo` 用 `(ratio * pageCount).roundToInt()` 取页   → 分母 pageCount
 * - EPUB：`seekTo` 用 `ratio * chapterCount` 取章              → 分母 chapterCount
 * - TEXT：`seekTo` 用 `ratio * (totalPages - 1)` 取页          → 分母 totalPages - 1
 */
object JumpMath {

    /** 「第 number 页/章」（1 起）→ 全书比例，使 seekTo 反算后恰好落在目标位置。 */
    fun numberToRatio(number: Int, total: Int, kind: ReaderKind): Float {
        if (total <= 1) return 0f
        val n = number.coerceIn(1, total)
        return when (kind) {
            ReaderKind.PDF, ReaderKind.EPUB -> (n - 1).toFloat() / total
            ReaderKind.TEXT -> (n - 1).toFloat() / (total - 1)
        }.coerceIn(0f, 1f)
    }

    /** 比例 → 1 起的页码/章号，用于拖动 Slider 时的实时预览。与 [numberToRatio] 互逆。 */
    fun ratioToNumber(ratio: Float, total: Int, kind: ReaderKind): Int {
        if (total <= 1) return 1
        val r = ratio.coerceIn(0f, 1f)
        return when (kind) {
            ReaderKind.PDF, ReaderKind.EPUB -> (r * total).roundToInt() + 1
            ReaderKind.TEXT -> (r * (total - 1)).roundToInt() + 1
        }.coerceIn(1, total)
    }

    /** 输入框单位：EPUB 按章跳，PDF / 文本按页跳。 */
    fun unit(kind: ReaderKind): String = when (kind) {
        ReaderKind.EPUB -> "章"
        else -> "页"
    }

    /** 面板里显示的总量。 */
    fun total(state: ReaderState): Int = when (state.kind) {
        ReaderKind.PDF -> state.pageCount
        ReaderKind.EPUB -> state.chapterCount
        ReaderKind.TEXT -> state.totalPages
    }.coerceAtLeast(1)

    /**
     * 当前位置对应的 1 起页码/章号。直接取索引而非用进度反算：
     * EPUB 的 progress 含章内比例，反算会在章后半段偏到下一章。
     */
    fun currentNumber(state: ReaderState): Int = when (state.kind) {
        ReaderKind.EPUB -> state.chapterIndex + 1
        else -> state.pageIndex + 1
    }.coerceIn(1, total(state))
}
