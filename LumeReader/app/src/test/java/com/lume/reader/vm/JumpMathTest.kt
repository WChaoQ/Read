package com.lume.reader.vm

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.roundToInt

class JumpMathTest {

    /**
     * 模拟 ViewModel.seekTo 里按格式反算出的 0-based 页/章索引。
     * PDF 用 ratio * pageCount，TEXT 用 ratio * (totalPages - 1) —— 分母不同，
     * 正是「统一按 n / total 换算会稳定偏一页」的根源。
     */
    private fun seekBack(ratio: Float, total: Int, kind: ReaderKind): Int = when (kind) {
        ReaderKind.PDF, ReaderKind.EPUB -> (ratio * total).roundToInt().coerceIn(0, total - 1)
        ReaderKind.TEXT -> (ratio * (total - 1)).roundToInt().coerceIn(0, total - 1)
    }

    @Test
    fun `指定页码反算后精确落在目标页`() {
        for (total in intArrayOf(2, 7, 30, 137)) {
            for (kind in listOf(ReaderKind.PDF, ReaderKind.TEXT)) {
                for (n in 1..total) {
                    val ratio = JumpMath.numberToRatio(n, total, kind)
                    assertEquals(
                        "kind=$kind total=$total n=$n",
                        n - 1,
                        seekBack(ratio, total, kind),
                    )
                }
            }
        }
    }

    @Test
    fun `拖动预览与输入互为逆运算`() {
        for (total in intArrayOf(2, 8, 30, 99)) {
            for (kind in ReaderKind.entries) {
                for (n in 1..total) {
                    val ratio = JumpMath.numberToRatio(n, total, kind)
                    assertEquals(
                        "kind=$kind total=$total n=$n",
                        n,
                        JumpMath.ratioToNumber(ratio, total, kind),
                    )
                }
            }
        }
    }

    @Test
    fun `比例的上下界对应首尾`() {
        for (kind in ReaderKind.entries) {
            assertEquals(1, JumpMath.ratioToNumber(0f, 30, kind))
            assertEquals(30, JumpMath.ratioToNumber(1f, 30, kind))
            assertEquals(1, JumpMath.ratioToNumber(-2f, 30, kind))
            assertEquals(30, JumpMath.ratioToNumber(5f, 30, kind))
        }
    }

    @Test
    fun `越界输入收敛到合法范围`() {
        assertEquals(0f, JumpMath.numberToRatio(0, 30, ReaderKind.PDF), 0.0001f)
        assertEquals(29f / 30f, JumpMath.numberToRatio(99, 30, ReaderKind.PDF), 0.0001f)
        assertEquals(0f, JumpMath.numberToRatio(-5, 30, ReaderKind.TEXT), 0.0001f)
        // 只有一页/一章时比例恒为 0，避免除以 0
        for (kind in ReaderKind.entries) {
            assertEquals(0f, JumpMath.numberToRatio(1, 1, kind), 0.0001f)
            assertEquals(1, JumpMath.ratioToNumber(0.5f, 1, kind))
        }
    }

    @Test
    fun `总量与当前编号按格式取值`() {
        val pdf = ReaderState(kind = ReaderKind.PDF, pageCount = 30, pageIndex = 11, progress = 0.4f)
        assertEquals(30, JumpMath.total(pdf))
        assertEquals(12, JumpMath.currentNumber(pdf))

        val epub = ReaderState(kind = ReaderKind.EPUB, chapterCount = 8, chapterIndex = 2, progress = 0.31f)
        assertEquals(8, JumpMath.total(epub))
        // 直接用章索引而非全书进度反算：0.31 * 8 ≈ 2.48 会被四舍五入偏到第 4 章
        assertEquals(3, JumpMath.currentNumber(epub))

        val text = ReaderState(kind = ReaderKind.TEXT, totalPages = 40, pageIndex = 5)
        assertEquals(40, JumpMath.total(text))
        assertEquals(6, JumpMath.currentNumber(text))
    }

    @Test
    fun `输入单位按格式区分`() {
        assertEquals("章", JumpMath.unit(ReaderKind.EPUB))
        assertEquals("页", JumpMath.unit(ReaderKind.PDF))
        assertEquals("页", JumpMath.unit(ReaderKind.TEXT))
    }
}
