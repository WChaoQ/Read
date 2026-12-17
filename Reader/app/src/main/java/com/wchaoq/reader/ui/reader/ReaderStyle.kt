package com.wchaoq.reader.ui.reader

import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wchaoq.reader.data.ReaderSettings
import com.wchaoq.reader.format.Block
import com.wchaoq.reader.format.BlockKind
import com.wchaoq.reader.format.PaperColors

/**
 * 排版度量：分页与绘制共用同一套 TextStyle / 间距，保证「算出来的行」和「画出来的行」完全一致。
 * 纯计算类，可在后台线程使用。
 */
class ReaderStyle(
    val settings: ReaderSettings,
    val colors: PaperColors,
    customFontFamily: FontFamily? = null,
) {
    val ink: Color = Color(AndroidColor.parseColor(colors.fg))
    val muted: Color = Color(AndroidColor.parseColor(colors.muted))
    val accent: Color = Color(AndroidColor.parseColor(colors.accent))
    val surface: Color = Color(AndroidColor.parseColor(colors.surface))
    val border: Color = Color(AndroidColor.parseColor(colors.border))

    private val base = settings.fontSize.toFloat()
    private val lh = settings.lineHeight

    private val custom: FontFamily? = customFontFamily
    private val family: FontFamily = custom ?: when (settings.fontFamily) {
        1 -> FontFamily.SansSerif
        2 -> FontFamily.Monospace
        else -> FontFamily.Serif
    }
    /** 标题等粗体场景：自定义字体没有字重变体时，Compose 会自动合成伪粗体。 */
    val usesCustomFont: Boolean get() = custom != null

    private fun sizeOf(block: Block): Float = when (block.kind) {
        BlockKind.HEADING -> when (block.level) {
            1 -> base * 1.58f
            2 -> base * 1.32f
            3 -> base * 1.14f
            else -> base * 1.04f
        }
        BlockKind.CODE -> base * 0.86f
        BlockKind.QUOTE -> base * 0.98f
        else -> base
    }

    private fun heightOf(block: Block): Float = when (block.kind) {
        BlockKind.HEADING -> sizeOf(block) * 1.34f
        BlockKind.CODE -> sizeOf(block) * 1.55f
        else -> sizeOf(block) * lh
    }

    fun textStyle(block: Block, continuation: Boolean): TextStyle {
        // 同类型、同级别的块共用一份 TextStyle：
        // 滚动、翻页、重排时不再为每个块每帧新建对象，减少分配与 GC 压力。
        val key = StyleKey(block.kind, block.level, continuation)
        textStyles[key]?.let { return it }
        return buildTextStyle(block, continuation).also { textStyles[key] = it }
    }

    private fun buildTextStyle(block: Block, continuation: Boolean): TextStyle {
        val fs = sizeOf(block)
        val align = when {
            block.kind == BlockKind.CODE -> TextAlign.Start
            block.kind == BlockKind.HEADING -> TextAlign.Start
            block.kind == BlockKind.LIST -> if (settings.justify) TextAlign.Justify else TextAlign.Start
            else -> if (settings.justify) TextAlign.Justify else TextAlign.Start
        }
        val indent = when {
            // continuation / level>0 都是「同一段落的后续切片」，不再重复首行缩进
            block.kind != BlockKind.PARAGRAPH || continuation || block.level > 0 -> TextIndent.None
            else -> TextIndent(firstLine = (fs * 2f).sp)
        }
        return TextStyle(
            color = when (block.kind) {
                BlockKind.QUOTE -> muted
                else -> ink
            },
            fontFamily = when (block.kind) {
                BlockKind.CODE -> FontFamily.Monospace
                else -> family
            },
            fontSize = fs.sp,
            lineHeight = heightOf(block).sp,
            fontWeight = when (block.kind) {
                BlockKind.HEADING -> if (block.level <= 2) FontWeight.SemiBold else FontWeight.Medium
                BlockKind.CODE -> FontWeight.Normal
                else -> FontWeight.Normal
            },
            textAlign = align,
            textIndent = indent,
            // 段落级断行策略：中文标点不再被顶到行首，混排更接近纸书
            lineBreak = LineBreak.Paragraph,
            letterSpacing = when (block.kind) {
                BlockKind.HEADING -> 0.2.sp
                else -> 0.sp
            },
        )
    }

    /** 块的左侧留白（列表缩进 / 引用线 / 代码块内边距）。 */
    fun insetLeft(block: Block): Dp = when (block.kind) {
        BlockKind.LIST -> (6 + block.level.coerceAtMost(4) * 14).dp
        BlockKind.PARAGRAPH -> (block.level.coerceAtMost(4) * 14).dp
        BlockKind.QUOTE -> 14.dp
        BlockKind.CODE -> (13 + block.level.coerceAtMost(4) * 14).dp
        else -> 0.dp
    }

    fun insetRight(block: Block): Dp = when (block.kind) {
        BlockKind.PARAGRAPH -> (block.level.coerceAtMost(4) * 14).dp
        BlockKind.CODE -> (13 + block.level.coerceAtMost(4) * 14).dp
        else -> 0.dp
    }

    /** 块间距统一用「前间距」表达，保证分页累加与绘制完全一致。 */
    fun spaceBefore(block: Block): Dp = when (block.kind) {
        // 标题层级拉开：一级最疏、三级以下贴近正文，长文结构一眼可辨
        BlockKind.HEADING -> when (block.level) {
            1 -> (base * 2.0f).dp
            2 -> (base * 1.55f).dp
            else -> (base * 1.0f).dp
        }
        BlockKind.PARAGRAPH -> (base * 0.55f).dp
        BlockKind.LIST -> (base * 0.22f).dp
        BlockKind.QUOTE -> (base * 0.4f).dp
        BlockKind.CODE -> (base * 0.6f).dp
        BlockKind.TABLE -> (base * 0.6f).dp
        BlockKind.RULE -> (base * 0.7f).dp
        BlockKind.IMAGE -> (base * 0.6f).dp
        else -> (base * 0.4f).dp
    }

    fun spaceAfter(block: Block): Dp = 0.dp

    /** 代码块、引用、表格的容器内边距（上下）。 */
    fun boxPadding(block: Block): Dp = when (block.kind) {
        BlockKind.CODE -> 11.dp
        else -> 0.dp
    }

    /** 列表符号单独占一列，不参与正文文本，保证分页与绘制宽度一致。 */
    fun markerWidth(block: Block): Dp =
        if (block.kind == BlockKind.LIST && block.marker != null) 24.dp else 0.dp

    /** 真正参与布局的文本（含主题化的链接与行内代码样式）。 */
    fun display(block: Block, continuation: Boolean): AnnotatedString = themedCached(block.text)

    /** 行内链接 / 行内代码需要按主题着色：按原文身份缓存，滚动时不重复重建 */
    private fun themedCached(src: AnnotatedString): AnnotatedString {
        if (src.spanStyles.isEmpty() && src.getStringAnnotations("url", 0, src.length).isEmpty()) {
            return src
        }
        synchronized(themedCache) {
            themedCache[src]?.let { return it }
            val themed = themed(src)
            // 旧章的主题化结果不会再次命中，缓存到量后整体清空，避免长时阅读持续增长
            if (themedCache.size >= THEMED_CACHE_MAX) themedCache.clear()
            themedCache[src] = themed
            return themed
        }
    }

    /** 切章时释放上一章的主题化缓存（这些对象不会再被访问）。 */
    fun clearChapterCaches() {
        synchronized(themedCache) { themedCache.clear() }
    }

    private val themedCache = java.util.IdentityHashMap<AnnotatedString, AnnotatedString>()

    private data class StyleKey(val kind: BlockKind, val level: Int, val continuation: Boolean)

    /** TextStyle 复用池：后台分页线程与 UI 线程都会调用，用并发容器免加锁。 */
    private val textStyles = java.util.concurrent.ConcurrentHashMap<StyleKey, TextStyle>(32)

    /** 行内链接 / 行内代码需要按主题着色，这里统一重建一次。 */
    private fun themed(src: AnnotatedString): AnnotatedString {
        if (src.spanStyles.isEmpty() && src.getStringAnnotations("url", 0, src.length).isEmpty()) {
            return src
        }
        return buildAnnotatedString {
            append(src)
            for (range in src.getStringAnnotations("url", 0, src.length)) {
                addStyle(
                    SpanStyle(color = accent, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline),
                    range.start,
                    range.end,
                )
            }
            for (span in src.spanStyles) {
                if (span.item.fontFamily == FontFamily.Monospace) {
                    addStyle(SpanStyle(background = surface), span.start, span.end)
                }
            }
        }
    }

    private companion object {
        /** 主题化缓存条数上限。 */
        const val THEMED_CACHE_MAX = 128
    }
}
