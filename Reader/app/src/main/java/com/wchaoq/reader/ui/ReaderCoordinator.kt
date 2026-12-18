package com.wchaoq.reader.ui

import android.app.Activity
import android.os.SystemClock
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.automirrored.rounded.Toc
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.wchaoq.reader.ReaderApp
import com.wchaoq.reader.format.Paper
import com.wchaoq.reader.ui.reader.ChapterBridge
import com.wchaoq.reader.ui.reader.EpubImageCache
import com.wchaoq.reader.ui.reader.NativeReaderView
import com.wchaoq.reader.ui.reader.Page
import com.wchaoq.reader.ui.reader.EpubReaderView
import com.wchaoq.reader.ui.reader.ReaderStyle
import com.wchaoq.reader.format.Block
import com.wchaoq.reader.ui.reader.findPageByAnchor
import com.wchaoq.reader.ui.reader.relocateOnRelayout
import com.wchaoq.reader.ui.reader.rememberPages
import com.wchaoq.reader.ui.sheets.ReaderSettingsSheet
import com.wchaoq.reader.ui.sheets.TocSheet
import com.wchaoq.reader.vm.ReaderViewModel
import com.wchaoq.reader.vm.SeekTarget
import com.wchaoq.reader.vm.resolveFlowBlockFraction
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

internal fun resolveContinuousTargetBlock(blockCount: Int, ratio: Float): Int {
    if (blockCount <= 1) return 0
    return (ratio.coerceIn(0f, 1f) * (blockCount - 1)).roundToInt()
}

/**
 * 章间续翻的瞬时信息。刻意不用 Compose State：只在手势事件与副作用之间传递，
 * 写入不会触发重组，避免切章前把衔接页提前插进上一章的列表里。
 */
private class FlipRef(var forward: Boolean = false, var bridge: ChapterBridge? = null)
private class BridgeHolder(var value: ChapterBridge? = null)

/**
 * 当前页号。刻意不用 Compose State：只服务于点击事件回调，
 * 翻页时写它不会触发阅读器重组，滑动手感更稳、也更省电。
 */
private class PageMemo {
    var index: Int = 0
}

/**
 * 样式重排（字号 / 行距 / 边距 / 字体 / 对齐）时用于「停在同一行」的位置快照。
 *
 * 全部是普通字段而非 Compose State：高频滚动采样每帧写入都不会引起重组。
 * [pages] 记录这份位置对应哪一版分页结果；章节不变但分页结果被替换，就说明
 * 发生了重排，需要用 [blockIndex] / [offset] 这个与排版无关的内容锚点重新找到
 * 目标页，并用 [fraction] 还原页内已滚出的比例（旧实现把它清零，正是偏移主因）。
 */
private class RelayoutMemo {
    var pages: List<Page>? = null
    var chapterId: Int = -1
    var hasPosition = false
    var blockIndex: Int = -1
    var offset: Int = 0
    var fraction: Float = 0f
    /** 定位进行中冻结采样：避免「新分页 + 旧列表索引」产生错误锚点污染落盘进度。 */
    var suppress = false
    var version = 0
    var targetPage: Int? = null
    var targetFraction = 0f
}

@Composable
internal fun ReaderCoordinator(
    blocks: List<Block>,
    chapterStartIndices: Set<Int> = emptySet(),
    activeChapterStart: Int = 0,
    activeChapterEnd: Int = blocks.size,
    style: ReaderStyle,
    vertical: Boolean,
    seek: SeekTarget?,
    anchor: String?,
    onSeekConsumed: () -> Unit,
    onAnchorConsumed: () -> Unit,
    onPosition: (Int, Int) -> Unit,
    onScrollSample: (Int, Int, Float) -> Unit,
    onTapCenter: () -> Unit,
    hasPrev: Boolean,
    hasNext: Boolean,
    onFlipPastStart: () -> Unit,
    onFlipPastEnd: () -> Unit,
    imageLoader: (String, Int) -> Bitmap?,
    marginPxDp: Int,
    topInset: Dp,
) {
    val density = LocalDensity.current
    val marginPx = with(density) { marginPxDp.dp.roundToPx() }
    val vPad = with(density) { 10.dp.roundToPx() }
    var pageTarget by remember { mutableStateOf<Int?>(null) }
    // Distinguishes repeated requests even when they target the same block.
    var pageTargetGeneration by remember { mutableStateOf(0L) }
    // 恢复位置时首个可见项已滚出的比例；只在定位请求时变化，不高频
    var targetScrollFraction by remember { mutableStateOf(0f) }
    var targetScrollCharacterOffset by remember { mutableStateOf(0) }
    val memo = remember { PageMemo() }
    val relayout = remember { RelayoutMemo() }
    val flipRef = remember { FlipRef() }
    val bridgeHolder = remember { BridgeHolder() }
    var switchingMode by remember { mutableStateOf(false) }
    // 切换期间保留本次 seek 的待消费状态；pageTarget == null 本身不代表定位完成。
    var switchSeekPending by remember { mutableStateOf(false) }
    var previousVertical by remember { mutableStateOf(vertical) }
    var switchStartedAt by remember { mutableStateOf(0L) }

    // 模式变化时显示独立的小型状态窗；分页模式必须等后台分页快照完成，
    // 且定位请求有机会执行后才撤下遮罩，避免短暂暴露旧布局/空哨兵页。
    LaunchedEffect(vertical) {
        if (previousVertical != vertical) {
            previousVertical = vertical
            switchStartedAt = SystemClock.elapsedRealtime()
            switchSeekPending = seek != null
            switchingMode = true
        }
    }

    // topInset 是冻结后的系统栏高度，呼出/隐藏菜单时排版区域保持不变
    BoxWithConstraints(Modifier.fillMaxSize().padding(top = topInset)) {
        val widthPx = (constraints.maxWidth - marginPx * 2).coerceAtLeast(1)
        val heightPx = (constraints.maxHeight - vPad * 2 - with(density) { 2.dp.roundToPx() }).coerceAtLeast(1)
        val snapshot by rememberPages(
            blocks, style, widthPx, heightPx,
            enabled = !vertical,
            chapterStartIndices = chapterStartIndices,
            activeChapterStart = activeChapterStart,
            activeChapterEnd = activeChapterEnd,
        )
        val pages = snapshot.pages
        // 渲染始终使用快照自带的块，与页一一对应，切章时不会出现「新块 + 旧页」残留帧
        val shownBlocks = snapshot.blocks
        val ready = snapshot.complete
        // 连续模式不需要分页；左右模式必须等真实 Slice 页面发布，空哨兵页不算就绪。
        val pagesReady = vertical || blocks.isEmpty() || pages.any { it.slices.isNotEmpty() }
        // 快照是否已追上当前章节：切章排版期间显示的仍是上一章，
        // 此时绝不能拿新章的定位请求去移动旧章阅读器（这正是「跳变」的来源之一）
        val snapshotCurrent = shownBlocks === blocks && snapshot.chapterStart == activeChapterStart

        // ---- 样式重排保持位置 ----
        // 刻意放在组合阶段同步执行：它一定早于子组合（LazyColumn / Pager）里
        // 采样用的 LaunchedEffect 启动，因此能在「新分页 + 旧列表索引」的第一帧
        // 错误采样到达之前就冻结位置快照。全部写普通字段，不写 Compose State。
        if (ready && snapshotCurrent && pages.isNotEmpty()) {
            val prevPages = relayout.pages
            if (relayout.chapterId != snapshot.chapterId) {
                // 切章 / 首次进入：旧位置对新章无效，交给 seek 与衔接页定位
                relayout.chapterId = snapshot.chapterId
                relayout.hasPosition = false
                relayout.blockIndex = -1
                relayout.suppress = false
                relayout.targetPage = null
            } else if (seek == null && anchor == null && relayout.hasPosition &&
                prevPages !== pages && relayout.blockIndex >= 0
            ) {
                // 同一章内分页结果被替换 = 字号 / 行距 / 边距等样式改变。
                // 用重排前记录的内容锚点找回同一行，并原样还原页内比例。
                val relocated = if (vertical) {
                    // 切回连续模式：offset 是切换前记录的块内字符位置，
                    // 将它换算成 LazyColumn item 的归一化偏移，避免总回到段落开头。
                    val textLength = blocks.getOrNull(relayout.blockIndex)?.let { style.display(it, false).length } ?: 0
                    val fraction = if (textLength > 0) {
                        relayout.offset.toFloat() / textLength.toFloat()
                    } else {
                        relayout.fraction
                    }
                    relayout.blockIndex to fraction.coerceIn(0f, 0.98f)
                } else {
                    relocateOnRelayout(pages, relayout.blockIndex, relayout.offset, relayout.fraction)
                }
                if (relocated != null) {
                    relayout.suppress = true
                    relayout.targetPage = relocated.first
                    relayout.targetFraction = relocated.second
                    relayout.version++
                }
            }
            relayout.pages = pages
        }

        // 切章瞬间：把续翻手势捕获到的「旧章末尾画面」交给新章列表复现。
        // 仅「连续滚动 + 向后续翻」启用；目录/书签跳章仍直接落到目标位置。
        LaunchedEffect(blocks, snapshot.chapterStart) {
            bridgeHolder.value = if (vertical && flipRef.forward) flipRef.bridge else null
            flipRef.forward = false
            flipRef.bridge = null
            // 上一章的行内样式缓存不会再用到，主动释放，长时阅读内存保持平稳
            style.clearChapterCaches()
            // 清掉上一章的定位状态（页码 / 待执行的定位请求）
            memo.index = 0
            pageTarget = null
            pageTargetGeneration++
            // 新章开始：清空重排位置快照，避免拿上一章的锚点去定位新章
            relayout.hasPosition = false
            relayout.blockIndex = -1
            relayout.suppress = false
            relayout.targetPage = null
        }

        // 目录锚点跳转
        LaunchedEffect(anchor, ready, pages.size, snapshotCurrent) {
            if (!ready || !snapshotCurrent || pages.isEmpty()) return@LaunchedEffect
            val key = anchor ?: return@LaunchedEffect
            onAnchorConsumed()
            val blockIndex = (blocks as? com.wchaoq.reader.vm.AnchorIndexedBlocks)
                ?.indexOfAnchor(key) ?: blocks.indexOfFirst { it.anchor == key }
            if (blockIndex < 0) return@LaunchedEffect
            val index = pages.indexOfFirst { p -> p.slices.any { it.blockIndex >= blockIndex } }
            pageTarget = if (index >= 0) index else 0
            pageTargetGeneration++
        }

        // 重排后在新的分页结果上落位：目标页与页内比例都由组合阶段算好，
        // 这里只负责写入 State（composition 之后写 State 才安全）。
        LaunchedEffect(relayout.version) {
            val target = relayout.targetPage ?: return@LaunchedEffect
            relayout.targetPage = null
            pageTarget = target
            pageTargetGeneration++
            targetScrollFraction = relayout.targetFraction
            // 兜底解冻：极端情况下 targetPage 未被消费也不能让采样永久冻结，
            // 否则退出时会落盘到过期的锚点。正常路径由 onTargetConsumed 立即解冻。
            delay(600)
            relayout.suppress = false
        }

        // 首次打开 / 切章 / 进度条拖动：等本章快照完整到达后再定位。
        // 优先用持久化的内容锚点（与本次分页页数无关），失效时才回退到页比例。
        // key 用 pages 引用而不是 pages.size：新分页的页数恰好与旧版相同时
        // 也必须重新触发定位，否则 seek 会被漏掉（旧实现在这里丢过位置）。
        LaunchedEffect(seek, vertical, ready, pages, snapshot.chapterId, pagesReady) {
            if (!ready || !snapshotCurrent || pages.isEmpty() || !pagesReady) return@LaunchedEffect
            // 切到分页模式时空哨兵页只是后台排版期间的过渡状态；
            // 不消费定位请求，等真实分页到达后再按内容锚点定位。
            val target = seek ?: return@LaunchedEffect
            // The old layout remains mounted briefly while the settings flow emits.
            // Do not let it consume a seek intended for the destination engine.
            if (target.targetVertical != null && target.targetVertical != vertical) return@LaunchedEffect
            // 续翻衔接页只应跳过普通的边界恢复；目录等显式跳转必须覆盖它。
            if (bridgeHolder.value != null && target.ratio <= 0.001f && !target.force) {
                onSeekConsumed()
                switchSeekPending = false
                return@LaunchedEffect
            }
            onSeekConsumed()
            switchSeekPending = false
            val byAnchor = findPageByAnchor(pages, target.anchorBlock, target.anchorOffset)
            pageTarget = if (vertical) {
                target.anchorBlock.takeIf { it in activeChapterStart until activeChapterEnd }
                    ?: (activeChapterStart + resolveContinuousTargetBlock(activeChapterEnd - activeChapterStart, target.ratio))
            } else if (byAnchor >= 0) {
                byAnchor
            } else {
                (target.ratio.coerceIn(0f, 1f) * (pages.size - 1).coerceAtLeast(0)).roundToInt()
            }
            // Pager pages have no intra-page scroll offset, but they do retain the
            // original character anchor. Approximate its vertical position in the flow
            // block so switching Pager -> Flow does not jump to the block's first line.
            val targetBlock = blocks.getOrNull(target.anchorBlock)
            val targetTextLength = targetBlock?.let { style.display(it, false).length } ?: 0
            targetScrollFraction = if (vertical) {
                resolveFlowBlockFraction(target.anchorOffset, targetTextLength, target.scrollFraction)
            } else {
                target.scrollFraction
            }
            targetScrollCharacterOffset = if (vertical) target.anchorOffset.coerceAtLeast(0) else 0
            pageTargetGeneration++
        }

        // 阅读器实例创建时的起始页：切章瞬间直接落到目标页
        // （下一章开头 / 上一章末页），不再先显示第 0 页再动画跳过去
        val initialPage = remember(snapshot.chapterId, snapshot.chapterStart, vertical, pages) {
            val target = seek
            when {
                target != null -> {
                    val byAnchor = findPageByAnchor(pages, target.anchorBlock, target.anchorOffset)
                    if (vertical || pages.none { it.slices.isNotEmpty() }) {
                        target.anchorBlock.takeIf { it in activeChapterStart until activeChapterEnd }
                            ?: (activeChapterStart + resolveContinuousTargetBlock(activeChapterEnd - activeChapterStart, target.ratio))
                    } else {
                        byAnchor.takeIf { it >= 0 }
                            ?: (target.ratio.coerceIn(0f, 1f) * (pages.size - 1).coerceAtLeast(0)).roundToInt()
                    }
                }
                relayout.hasPosition && relayout.blockIndex >= 0 -> {
                    if (vertical) relayout.blockIndex
                    else findPageByAnchor(pages, relayout.blockIndex, relayout.offset).coerceAtLeast(0)
                }
                else -> 0
            }
        }

        if (pages.isEmpty() && shownBlocks.isEmpty()) {
            // 首次打开，尚无任何章节快照
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("正在打开…", fontSize = 13.sp, color = style.muted)
            }
            return@BoxWithConstraints
        }
        if (pages.isEmpty() && snapshotCurrent) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("本章内容为空或排版失败", fontSize = 13.sp, color = style.muted)
            }
            return@BoxWithConstraints
        }

        // Keep the reader and its PagerState alive across chapter changes. The page
        // snapshot is replaced atomically by rememberPages, while PagerReader's
        // targetPage effect moves the existing pager to the matching page. Recreating
        // HorizontalPager at every chapter edge discarded its gesture/settling state
        // and was a major source of the visible chapter-boundary pause.
        key(vertical, blocks) {
            // 只在章节重建时取出衔接页；调字号/行距不重算，滚动位置得以保留
            val activeBridge = remember(snapshot.chapterId) { bridgeHolder.value }
            NativeReaderView(
                blocks = shownBlocks,
                chapterStartIndices = chapterStartIndices,
                pages = pages,
                style = style,
                pageHeightPx = heightPx,
                pageWidthPx = widthPx,
                marginPx = marginPx,
                initialPage = initialPage,
                targetScrollFraction = targetScrollFraction,
                targetCharacterOffset = targetScrollCharacterOffset,
                targetPage = pageTarget,
                targetGeneration = pageTargetGeneration,
                onTargetConsumed = { consumedGeneration ->
                    if (pageTargetGeneration == consumedGeneration) {
                        pageTarget = null
                        pageTargetGeneration++
                        relayout.suppress = false
                    }
                },
                onPageChanged = { page, total ->
                    memo.index = page
                    // A continuous-list seek keeps the existing LazyColumn alive. Its
                    // initial snapshot can still report the old visible item after a TOC
                    // selection; do not let that stale callback roll the ViewModel back
                    // to the previous chapter while the requested scroll is in flight.
                    if (seek == null && pageTarget == null && !switchingMode) {
                        val positionBlock = if (vertical) page else {
                            pages.getOrNull(page)?.slices?.firstOrNull()?.blockIndex ?: -1
                        }
                        if (positionBlock >= 0) onPosition(positionBlock, total)
                    }
                },
                onScrollSample = { b, o, f ->
                    // 定位进行中不上报：此时列表还停在旧索引，用新分页算出的锚点是错的，
                    // 既会污染重排位置快照，也会把错误的锚点写进退出时落盘的进度。
                    if (!relayout.suppress && !switchingMode) {
                        relayout.blockIndex = b
                        relayout.offset = o
                        relayout.fraction = f
                        relayout.hasPosition = b >= 0
                        onScrollSample(b, o, f)
                    }
                },
                onTap = { x, _ ->
                    when {
                        // 连续滚动模式：点击只呼出/隐藏菜单，前进后退全靠滑动
                        vertical -> onTapCenter()
                        // 翻页模式：左右分区点击翻页；已在章首/章尾时顺延切换章节
                        x < 0.3f -> if (memo.index > 0) { pageTarget = memo.index - 1; pageTargetGeneration++ } else onFlipPastStart()
                        x > 0.7f -> {
                            val last = (pages.size - 1).coerceAtLeast(0)
                            if (memo.index < last) { pageTarget = memo.index + 1; pageTargetGeneration++ } else onFlipPastEnd()
                        }
                        else -> onTapCenter()
                    }
                },
                imageLoader = imageLoader,
                vertical = vertical,
                ready = ready,
                hasPrev = hasPrev,
                hasNext = hasNext,
                onFlipPastStart = onFlipPastStart,
                onFlipPastEnd = onFlipPastEnd,
                bridge = activeBridge,
                onBoundaryFlip = { forward, carry ->
                    flipRef.forward = forward
                    flipRef.bridge = carry
                },
                modifier = Modifier.fillMaxSize().padding(vertical = 10.dp),
            )

            LaunchedEffect(vertical, ready, snapshotCurrent, pages, pagesReady, pageTarget, seek, switchSeekPending) {
                // 不允许把连续模式遗留的空哨兵页当作分页完成；同时确认本次 seek 已消费。
                if (!switchingMode || !ready || !snapshotCurrent || pages.isEmpty() || !pagesReady || switchSeekPending) return@LaunchedEffect
                // 从切换开始至少展示 1.5 秒；分页和定位更慢时则继续等待真实完成。
                while (pageTarget != null) delay(16)
                val elapsed = SystemClock.elapsedRealtime() - switchStartedAt
                val remaining = (1_500L - elapsed).coerceAtLeast(0L)
                if (remaining > 0L) delay(remaining)
                if (ready && snapshotCurrent && pagesReady && !switchSeekPending && pageTarget == null) {
                    switchingMode = false
                }
            }

            if (switchingMode) {
                Box(
                    Modifier.fillMaxSize().background(style.surface.copy(alpha = 0.38f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(style.surface)
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = style.accent,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text("正在切换阅读方式…", color = style.ink, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}
