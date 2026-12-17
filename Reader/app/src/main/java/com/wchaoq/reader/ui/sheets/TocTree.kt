package com.wchaoq.reader.ui.sheets

/**
 * 扁平目录项的层级布局。
 *
 * 目录以**先序**存放（父项一定排在其后代之前），[TocItem.level] 只用于比较深浅，
 * 起点不要求一致：Markdown 用 1..6、EPUB 用 0 起、纯文本用 1/2。
 * 这里换算成父索引、相对深度与「是否有子项」，供目录面板缩进和折叠。
 * 纯 Kotlin，无 Android / Compose 依赖，可直接 JVM 单测。
 */
data class TocLayout(
    /** 每项的父项索引，顶层为 -1。 */
    val parent: IntArray,
    /** 每项的相对深度，顶层为 0（即使原始 level 跳级也连续）。 */
    val depth: IntArray,
    /** 该项是否有直接子项。 */
    val hasChildren: BooleanArray,
)

object TocTree {

    fun layout(levels: List<Int>): TocLayout {
        val n = levels.size
        val parent = IntArray(n) { -1 }
        val depth = IntArray(n)
        val hasChildren = BooleanArray(n)
        val stack = IntArray(n)
        var top = -1
        for (i in 0 until n) {
            val lv = levels[i]
            // 找最近一个层级更浅的项作为父节点；level 跳级（如 1 → 3 → 2）也能正确归位
            while (top >= 0 && levels[stack[top]] >= lv) top--
            val p = if (top >= 0) stack[top] else -1
            parent[i] = p
            depth[i] = if (p >= 0) depth[p] + 1 else 0
            if (p >= 0) hasChildren[p] = true
            stack[++top] = i
        }
        return TocLayout(parent, depth, hasChildren)
    }

    /**
     * 按折叠状态算出可见项索引。折叠节点的所有后代（深度更大者）隐藏，
     * 直到遇到深度不大于它的兄弟项为止——兄弟及其后代仍正常显示。
     */
    fun visible(layout: TocLayout, collapsedIds: Set<String>, ids: List<String>): List<Int> {
        val out = ArrayList<Int>(ids.size)
        var hiddenDepth = Int.MAX_VALUE
        for (i in ids.indices) {
            val d = layout.depth[i]
            if (d > hiddenDepth) continue
            hiddenDepth = Int.MAX_VALUE
            out += i
            if (layout.hasChildren[i] && ids[i] in collapsedIds) hiddenDepth = d
        }
        return out
    }

    /** 某项的祖先 id 链（由父到根），用于打开目录时自动展开当前章节所在路径。 */
    fun ancestorIds(layout: TocLayout, index: Int, ids: List<String>): List<String> {
        val out = ArrayList<String>()
        var p = if (index in ids.indices) layout.parent[index] else -1
        while (p >= 0) {
            out += ids[p]
            p = layout.parent[p]
        }
        return out
    }
}
