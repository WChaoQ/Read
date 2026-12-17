package com.wchaoq.reader.ui.reader

/** 页内片段：blockIndex 指向块，[start,end) 是块文本的字符区间（整块内容用 0,0 表示）。 */
data class Slice(val blockIndex: Int, val start: Int = 0, val end: Int = 0)

data class Page(val slices: List<Slice>) {
    val firstBlockIndex: Int get() = slices.firstOrNull()?.blockIndex ?: 0
}

/**
 * 按「内容锚点」定位页码：块索引 + 块内字符偏移与字号、行距、屏幕尺寸完全无关。
 *
 * 旧实现把位置存成「第几页 / 总页数」的比例，再次打开时按本次分页的页数反算页码；
 * 只要状态栏高度、字体加载时序或阅读设置稍有差异导致页数变化，长书里就会偏好几页。
 * 用锚点则始终指向同一行文字，分页结果怎么变都能精确复原。
 *
 * @return 命中的页号；锚点无效（书籍内容被编辑、旧数据无锚点）时返回 -1，由调用方回退到比例定位。
 */
fun findPageByAnchor(pages: List<Page>, blockIndex: Int, offset: Int): Int {
    if (blockIndex < 0 || pages.isEmpty()) return -1
    // 1) 精确命中：字符偏移落在该页的片段区间内
    for (i in pages.indices) {
        for (s in pages[i].slices) {
            if (s.blockIndex != blockIndex) continue
            if (s.end == 0) {
                // 整块（图片 / 分隔线 / 未被切分的短块）
                if (offset <= 0) return i
            } else if (offset >= s.start && offset < s.end) {
                return i
            }
        }
    }
    // 2) 偏移失效（书被编辑、排版变化使整块不再切分）时退回到该块首次出现的页
    for (i in pages.indices) {
        if (pages[i].slices.any { it.blockIndex == blockIndex }) return i
    }
    return -1
}

/**
 * 样式重排（字号 / 行距 / 边距 / 字体）后把阅读位置映射到新的分页结果。
 *
 * [anchorBlock] / [anchorOffset] 是重排前页首的字符级锚点，与排版参数无关，
 * 因此即使字号变大导致总页数从 100 变 60，也能指向同一行文字；
 * [fraction] 是页内已滚出的比例，**必须原样保留** —— 旧实现一律归零，
 * 于是每次调字号都把用户甩回目标页的页首，这正是「阅读位置偏移」的主因。
 *
 * @return `目标页号 to 页内比例`；锚点在新布局中失效或参数无效时返回 null，
 *         由调用方保持现状，不强行跳转。
 */
fun relocateOnRelayout(
    newPages: List<Page>,
    anchorBlock: Int,
    anchorOffset: Int,
    fraction: Float,
): Pair<Int, Float>? {
    if (newPages.isEmpty() || anchorBlock < 0) return null
    val page = findPageByAnchor(newPages, anchorBlock, anchorOffset)
    if (page < 0) return null
    return page to fraction.coerceIn(0f, 1f)
}
