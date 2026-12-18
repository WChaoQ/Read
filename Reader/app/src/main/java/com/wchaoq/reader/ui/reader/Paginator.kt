package com.wchaoq.reader.ui.reader

import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.wchaoq.reader.format.Block
import com.wchaoq.reader.format.BlockKind
import kotlin.math.min

/**
 * 统一分页系统：md / txt / epub 的全部正文都走这一套逻辑（PDF 为固定页，无需重排）。
 *
 * 性能关键点：每个文本块只做【一次】整块测量，之后按行高与行尾偏移把行分配到页，
 * 复杂度为 O(总字数)；旧实现每切一页都重新测量「剩余全文」，为 O(页数 × 字数)，
 * 大章节（典型 EPUB）会卡死数秒。续页片段从行首切分且不带首行缩进，与整块布局
 * 的第 2 行起完全一致，渲染与度量不会错位。
 */
class Paginator(private val measurer: TextMeasurer) {

    fun paginate(
        blocks: List<Block>,
        style: ReaderStyle,
        density: Density,
        pageWidth: Int,
        pageHeight: Int,
        /** 章节起始块必须从新页开始，不能与上一章末尾内容拼在同一页。 */
        chapterStartIndices: Set<Int> = emptySet(),
        /** 协作式取消：调用方协程被取消时分页尽快退出，避免与新分页并发跑在同一 TextMeasurer 上。 */
        cancelled: () -> Boolean = { false },
        /** 每排好 BATCH 页回调一次，用于「边排边显示」，长文打开即可先读前几页。 */
        onBatch: ((List<Page>) -> Unit)? = null,
    ): List<Page> {
        if (pageWidth <= 0 || pageHeight <= 0) return listOf(Page(emptyList()))
        if (blocks.isEmpty()) return listOf(Page(emptyList()))

        val pages = ArrayList<Page>(64)
        var slices = ArrayList<Slice>(24)
        var y = 0f

        fun flushPage() {
            if (slices.isNotEmpty()) {
                pages += Page(slices)
                slices = ArrayList(24)
                if (onBatch != null && pages.size % BATCH == 0) onBatch(pages.toList())
            }
            y = 0f
        }

        for (i in blocks.indices) {
            if (cancelled()) return pages
            // 章节边界是硬分页边界：即使上一章末页还有空白，也不允许下一章接排。
            if (i in chapterStartIndices && slices.isNotEmpty()) flushPage()
            val block = blocks[i]
            val before = with(density) { style.spaceBefore(block).toPx() }

            when (block.kind) {
                BlockKind.IMAGE -> {
                    val left = with(density) { style.insetLeft(block).toPx() }
                    val right = with(density) { style.insetRight(block).toPx() }
                    val w = (pageWidth - left - right).coerceAtLeast(1f)
                    val h = imageHeight(w, pageHeight, block.imageRatio)
                    if (slices.isNotEmpty()) {
                        if (y + before + h > pageHeight) flushPage() else y += before
                    }
                    slices += Slice(i)
                    y += h
                }

                BlockKind.RULE -> {
                    val h = with(density) { 22.dp.toPx() }
                    if (slices.isNotEmpty()) {
                        if (y + before + h > pageHeight) flushPage() else y += before
                    }
                    slices += Slice(i)
                    y += h
                }

                BlockKind.TABLE -> {
                    val rowH = with(density) { 34.dp.toPx() }
                    val h = block.rows.size * rowH + with(density) { 6.dp.toPx() }
                    if (h > pageHeight * 0.94f) {
                        // 超长表格独占一页，页内可纵向滚动
                        flushPage()
                        slices += Slice(i)
                        flushPage()
                    } else {
                        if (slices.isNotEmpty()) {
                            if (y + before + h > pageHeight) flushPage() else y += before
                        }
                        slices += Slice(i)
                        y += h
                    }
                }

                else -> {
                    val left = with(density) { style.insetLeft(block).toPx() }
                    val right = with(density) { style.insetRight(block).toPx() }
                    val marker = with(density) { style.markerWidth(block).toPx() }
                    val width = (pageWidth - left - right - marker).toInt().coerceAtLeast(1)

                    val full = style.display(block, false)
                    if (full.isEmpty()) continue
                    val vPad = with(density) { style.boxPadding(block).toPx() }
                    val total = full.length

                    // 一次性测量整块，随后按行切页
                    val layout = measurer.measure(
                        text = full,
                        style = style.textStyle(block, false),
                        overflow = TextOverflow.Clip,
                        constraints = Constraints(maxWidth = width),
                        maxLines = Int.MAX_VALUE,
                    )

                    var line = 0
                    var consumed = 0
                    while (line < layout.lineCount) {
                        // 块在新页上起始时，先计块前间距；
                        // 标题额外要求后面至少能跟两行正文，避免标题孤悬页尾
                        if (consumed == 0 && slices.isNotEmpty()) {
                            var need = before
                            if (block.kind == BlockKind.HEADING) {
                                var acc = 0f
                                var k = 0
                                while (k < minOf(3, layout.lineCount)) {
                                    acc += layout.getLineBottom(k) - layout.getLineTop(k)
                                    k++
                                }
                                need += acc
                            }
                            if (y + need > pageHeight) flushPage() else y += before
                        }
                        var localY = y + vPad
                        val limit = pageHeight - vPad
                        val firstLine = line
                        var fitted = false
                        while (line < layout.lineCount) {
                            val h = layout.getLineBottom(line) - layout.getLineTop(line)
                            if (localY + h > limit + 0.5f) break
                            localY += h
                            line++
                            fitted = true
                        }
                        if (!fitted) {
                            if (slices.isEmpty()) {
                                // 极端窄高：至少放一行，避免死循环
                                localY += layout.getLineBottom(firstLine) - layout.getLineTop(firstLine)
                                line = firstLine + 1
                            } else {
                                flushPage()
                                continue
                            }
                        }
                        val end = if (line >= layout.lineCount) total else layout.getLineEnd(line - 1)
                        if (end <= consumed) break // 防御：无进展则退出，避免死循环
                        slices += Slice(i, consumed, end)
                        consumed = end
                        y = localY + vPad
                        if (consumed < total) flushPage()
                    }
                }
            }
        }

        flushPage()
        if (pages.isEmpty()) pages += Page(emptyList())
        return pages
    }

    companion object {
        /** 渐进式回调的批大小。 */
        const val BATCH = 24

        /** 图片高度：按宽度等比，最高不超过页高的 92%。 */
        fun imageHeight(width: Float, pageHeight: Int, ratio: Float): Float {
            val r = ratio.coerceIn(0.15f, 2.4f)
            return min(width * r, pageHeight * 0.92f)
        }
    }
}
