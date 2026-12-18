@file:OptIn(ExperimentalFoundationApi::class)

package com.wchaoq.reader.ui.reader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import com.caverock.androidsvg.SVG
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wchaoq.reader.format.Block
import com.wchaoq.reader.format.BlockKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.LinkedHashMap
import java.net.URL
import java.io.ByteArrayOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 分页快照：blocks 与 pages 必须成对替换，绝不出现「新章的块 + 旧章的页」。
 * chapterId 仅在切换章节时递增，用于重建阅读器的滚动状态并一次定位到位；
 * 调整字号/行距等样式重排不改变它，阅读器不会重建、位置不丢失。
 */
data class PagesState(
    val blocks: List<Block> = emptyList(),
    val pages: List<Page> = emptyList(),
    val complete: Boolean = false,
    val chapterId: Int = 0,
    /** Global block index where this page window's chapter begins. */
    val chapterStart: Int = 0,
)

/**
 * 章间衔接页：连续滚动向后切章时，把切章前屏幕上可见的旧章末尾几页原样
 * 保留在新列表最前面，并以同样的滚动偏移初始化列表。替换前后屏幕内容一致，
 * 用户继续滑动时新章首页才从下方进入，而不是突然「跳到屏幕上方」。
 * 衔接页自带上一章的 blocks，与新章页面互不干扰。
 */
data class ChapterBridge(
    /** Source-block slices visible at the old chapter tail; no synthetic pagination objects. */
    val slices: List<Slice>,
    val blocks: List<Block>,
    val offsetPx: Int,
)

/** Avoid carrying a short, non-fullscreen chapter into the next chapter's content. */
internal fun shouldPreserveChapterBridge(lastVisibleBottom: Int, viewportEndOffset: Int): Boolean =
    lastVisibleBottom >= viewportEndOffset - 1

/**
 * 后台整章预分页。切章时保留上一章完整画面，直到新章排版完成才【原子替换】，
 * 因此没有「正在排版…」空白闪断、没有页数渐进增长引起的滚动抖动，也不会有残留帧。
 */
@Composable
fun rememberPages(
    blocks: List<Block>,
    style: ReaderStyle,
    widthPx: Int,
    heightPx: Int,
    enabled: Boolean = true,
    chapterStartIndices: Set<Int> = emptySet(),
    activeChapterStart: Int = 0,
    activeChapterEnd: Int = blocks.size,
): State<PagesState> {
    val density = LocalDensity.current
    val resolver = LocalFontFamilyResolver.current
    val direction = LocalLayoutDirection.current
    val measurer = remember(resolver, density, direction) {
        TextMeasurer(resolver, density, direction, cacheSize = 48)
    }
    val state = remember { mutableStateOf(PagesState()) }
    val paginateMutex = remember { Mutex() }
    val chapterId = remember { mutableIntStateOf(0) }
    // Cache only the current chapter and its immediate neighbors. The cache is tied to
    // the exact typography/viewport snapshot, so stale pages can never survive reflow.
    val pageCache = remember(blocks, style, widthPx, heightPx, enabled, chapterStartIndices) {
        LinkedHashMap<Int, List<Page>>()
    }

    LaunchedEffect(blocks, activeChapterStart, enabled) { if (enabled) chapterId.intValue += 1 }

    LaunchedEffect(blocks, style, widthPx, heightPx, enabled, chapterStartIndices, activeChapterStart, activeChapterEnd) {
        if (!enabled) {
            state.value = PagesState(blocks, listOf(Page(emptyList())), true, chapterId.intValue, activeChapterStart)
            return@LaunchedEffect
        }
        val start = activeChapterStart.coerceIn(0, blocks.size)
        val end = activeChapterEnd.coerceIn(start, blocks.size)
        if (start == end || widthPx <= 0 || heightPx <= 0) {
            state.value = PagesState(blocks, listOf(Page(emptyList())), true, chapterId.intValue, start)
            return@LaunchedEffect
        }

        // Chapter boundaries are global block indices. Empty chapters are skipped by the
        // ViewModel's active range; these sorted boundaries identify adjacent non-empty ranges.
        val boundaries = (chapterStartIndices + 0 + blocks.size).sorted()
        val previousStart = boundaries.lastOrNull { it < start } ?: start
        val nextStart = boundaries.firstOrNull { it >= end }
        val nextEnd = nextStart?.let { n -> boundaries.firstOrNull { it > n } ?: blocks.size }
        val keep = buildSet {
            add(start)
            if (previousStart < start) add(previousStart)
            if (nextStart != null) add(nextStart)
        }
        pageCache.keys.retainAll(keep)

        suspend fun paginateRange(rangeStart: Int, rangeEnd: Int): List<Page> {
            if (rangeStart >= rangeEnd) return listOf(Page(emptyList()))
            val localPages = withContext(Dispatchers.Default) {
                paginateMutex.withLock {
                    Paginator(measurer).paginate(
                        blocks.subList(rangeStart, rangeEnd), style, density, widthPx, heightPx,
                        cancelled = { !coroutineContext.isActive },
                    )
                }
            }
            // Paginator works on a chapter-local sub-list; publish only full-book indices.
            return localPages.map { page ->
                Page(page.slices.map { slice -> slice.copy(blockIndex = slice.blockIndex + rangeStart) })
            }
        }

        // A cached adjacent chapter is already fully paginated; publish it immediately.
        // The previous unconditional delay added a visible pause at every chapter edge.
        try {
            val currentPages = pageCache[start] ?: paginateRange(start, end).also { pageCache[start] = it }
            state.value = PagesState(blocks, currentPages, true, chapterId.intValue, start)

            // Warm one chapter in either direction after the active chapter is usable.
            if (previousStart < start && previousStart !in pageCache) {
                paginateRange(previousStart, start).also { pageCache[previousStart] = it }
            }
            if (nextStart != null && nextEnd != null && nextStart < nextEnd && nextStart !in pageCache) {
                paginateRange(nextStart, nextEnd).also { pageCache[nextStart] = it }
            }
        } catch (c: CancellationException) {
            throw c
        } catch (_: Throwable) {
            state.value = PagesState(blocks, emptyList(), true, chapterId.intValue, start)
        }
    }
    return state
}

/**
 * 原生阅读器：0 = 左右翻页（HorizontalPager），1 = 上下连续滚动（LazyColumn）。
 * 两种模式共用同一套分页结果（Page/Slice），只保留可视页附近的组合。
 *
 * 章间自动续翻：滑过章尾继续朝前（或章首朝后）拖动/甩动，越过阈值即自动切章，
 * 全程没有任何手动按钮。需要关闭系统的过度滚动效果——拉伸效果会吃掉边界处的
 * 剩余位移，导致拿不到「用户还在继续滑」的信号。
 */
@Composable
fun NativeReaderView(
    blocks: List<Block>,
    chapterStartIndices: Set<Int> = emptySet(),
    pages: List<Page>,
    style: ReaderStyle,
    pageHeightPx: Int,
    pageWidthPx: Int,
    marginPx: Int,
    /** 阅读器实例创建时的起始页：切章时一次落到目标页，不再先显示第 0 页再动画跳过去。 */
    initialPage: Int = 0,
    /** 恢复位置时首个可见项已滚出的比例（相对该项高度），用于还原页内偏移。 */
    targetScrollFraction: Float = 0f,
    targetPage: Int?,
    targetGeneration: Long,
    onTargetConsumed: (Long) -> Unit,
    onPageChanged: (Int, Int) -> Unit,
    /** 高频滚动采样：页首内容锚点 + 页内比例，只写普通字段、不触发重组。 */
    onScrollSample: (Int, Int, Float) -> Unit = { _, _, _ -> },
    onTap: (Float, Float) -> Unit,
    imageLoader: (String, Int) -> Bitmap?,
    vertical: Boolean = false,
    ready: Boolean = true,
    hasPrev: Boolean = false,
    hasNext: Boolean = false,
    onFlipPastStart: () -> Unit = {},
    onFlipPastEnd: () -> Unit = {},
    /** 连续滚动向后续翻时用于保持画面连续的「旧章末尾几页」。 */
    bridge: ChapterBridge? = null,
    /** 续翻触发时把旧章末尾画面交给上层，供新章列表原样复现。 */
    onBoundaryFlip: (forward: Boolean, carry: ChapterBridge?) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    if (pages.isEmpty()) {
        Box(modifier.fillMaxSize())
        return
    }

    // 切换到左右模式后，分页快照可能还在后台生成。此时先继续显示连续列表，
    // 避免把空哨兵页短暂绘制成整屏空白；分页完成后再无缝切到 Pager。
    val waitingForPages = !vertical && blocks.isNotEmpty() &&
        pages.size == 1 && pages.firstOrNull()?.slices.isNullOrEmpty()
    val renderVertical = vertical || waitingForPages

    // 章间续翻检测：接收列表/翻页器在边界处「吃不掉」的剩余位移与剩余速度
    val density = LocalDensity.current
    val handler = remember(renderVertical) { ChapterFlipHandler(renderVertical) }
    // 列表状态提升到此：续翻触发的同一帧即可读到精确的滚动偏移，
    // 供上层构造衔接页；切章后阅读器随 chapterId 重建，此时按该偏移初始化。
    val last = pages.lastIndex.coerceAtLeast(0)
    // 估算单项高度（页面 + 分割线），把持久化的滚动比例还原成像素偏移；
    // 用比例而非像素存档，横竖屏 / 字号变化后仍落在同一处。
    val itemHeightPx = pageHeightPx + with(density) { 23.dp.toPx() }.roundToInt()
    // ContinuousReader has exactly one LazyColumn item per source block.
    // Never derive its index by summing slices from a paginated snapshot.
    val initialListIndex = if (renderVertical) {
        initialPage.coerceIn(0, blocks.lastIndex.coerceAtLeast(0))
    } else 0
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = if (bridge != null) 0 else initialListIndex,
        initialFirstVisibleItemScrollOffset = bridge?.offsetPx?.coerceAtLeast(0)
            ?: (targetScrollFraction * itemHeightPx).roundToInt().coerceAtLeast(0),
    )
    handler.dragThreshold = with(density) { 52.dp.toPx() }
    handler.flingThreshold = with(density) { 620.dp.toPx() }
    // 连续模式是一条贯通全书的 LazyColumn，不存在章节边界翻页事件。
    handler.canBackward = !renderVertical && ready && hasPrev
    handler.canForward = !renderVertical && ready && hasNext

    // 触发续翻时截取旧章当前可见位置之后的剩余块，连同滚动偏移交给新章列表。
    fun captureBridge(): ChapterBridge? {
        if (!vertical || blocks.isEmpty()) return null
        val carryCount = bridge?.slices?.size ?: 0
        // 只保留当前视口真实可见的旧章块。旧实现一直保留到章末，
        // 图片密集章节会在切章时把大量图片项重新组合，造成明显掉帧。
        val layoutInfo = listState.layoutInfo
        val visibleItems = layoutInfo.visibleItemsInfo
        if (visibleItems.isEmpty()) return null
        // Only bridge when the previous chapter actually reaches the viewport bottom.
        // A short, single-image chapter must not be copied above the next chapter.
        val lastVisibleItem = visibleItems.maxByOrNull { it.index } ?: return null
        if (!shouldPreserveChapterBridge(
                lastVisibleItem.offset + lastVisibleItem.size,
                layoutInfo.viewportEndOffset,
            )
        ) return null
        val visible = visibleItems
            .map { it.index - carryCount }
            .filter { it in 0 until blocks.size }
            .distinct()
            .sorted()
        if (visible.isEmpty()) return null
        val first = visible.first()
        val lastVisible = visible.last()
        val carry = (first..lastVisible).map { Slice(it, 0, 0) }
        return ChapterBridge(carry, blocks, listState.firstVisibleItemScrollOffset.coerceAtLeast(0))
    }
    handler.onBackward = {
        onBoundaryFlip(false, null)
        onFlipPastStart()
    }
    handler.onForward = {
        onBoundaryFlip(true, captureBridge())
        onFlipPastEnd()
    }

    // 切章后清零累计并进入冷却，避免同一次手势连续跳两章
    LaunchedEffect(blocks) { handler.reset() }

    // 阅读方式切换使用轻微位移 + 淡入；这与翻页手势动画无关，
    // 只在上下滚动布局和左右分页布局之间切换时播放。
    val modeProgress by animateFloatAsState(
        targetValue = if (renderVertical) 0f else 1f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "readerModeTransition",
    )
    CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
        // 模式切换的位移动画不能作为常驻 Modifier：旧实现以 renderVertical
        // 作为动画目标，连续滚动模式最终停在 -20dp，导致正文整体向左偏移。
        // 这里仅保留淡入过渡，布局本身始终使用原始宽度与居中约束。
        val readerModifier = modifier
            .nestedScroll(handler)
            .graphicsLayer {
                alpha = 0.92f + 0.08f * modeProgress
            }
        if (renderVertical) {
            ContinuousReader(
                blocks = blocks,
                chapterStartIndices = chapterStartIndices,
                style = style,
                pageHeightPx = pageHeightPx,
                pageWidthPx = pageWidthPx,
                marginPx = marginPx,
                targetPage = targetPage,
                targetGeneration = targetGeneration,
                targetScrollFraction = targetScrollFraction,
                itemHeightPx = itemHeightPx,
                onTargetConsumed = onTargetConsumed,
                onPageChanged = onPageChanged,
                onScrollSample = onScrollSample,
                onTap = onTap,
                imageLoader = imageLoader,
                listState = listState,
                bridge = bridge,
                modifier = readerModifier,
            )
        } else {
            PagerReader(
                pages = pages,
                blocks = blocks,
                style = style,
                pageHeightPx = pageHeightPx,
                pageWidthPx = pageWidthPx,
                marginPx = marginPx,
                initialPage = initialPage,
                targetPage = targetPage,
                targetGeneration = targetGeneration,
                onTargetConsumed = onTargetConsumed,
                onPageChanged = onPageChanged,
                onScrollSample = onScrollSample,
                onTap = onTap,
                imageLoader = imageLoader,
                modifier = readerModifier,
            )
        }
    }
}

/**
 * 章间自动续翻：聚合边界处的剩余位移与剩余甩动速度，越阈值自动切章。
 * 负值 = 朝章节末尾方向（列表向下 / 翻页向左），正值 = 朝章节开头方向。
 */
private class ChapterFlipHandler(private val vertical: Boolean) : NestedScrollConnection {
    var dragThreshold: Float = 160f
    var flingThreshold: Float = 1400f
    var canBackward: Boolean = false
    var canForward: Boolean = false
    var onBackward: () -> Unit = {}
    var onForward: () -> Unit = {}

    private var acc = 0f
    private var lastFlipAt = 0L

    fun reset() {
        acc = 0f
    }

    private fun coolingDown(): Boolean = System.currentTimeMillis() - lastFlipAt < 480

    private fun fire(forward: Boolean) {
        lastFlipAt = System.currentTimeMillis()
        acc = 0f
        if (forward) onForward() else onBackward()
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        val delta = if (vertical) available.y else available.x
        if (delta == 0f) return Offset.Zero
        // 方向反转时重新累计
        acc = if (acc * delta < 0f) delta else acc + delta
        if (coolingDown()) return Offset.Zero
        when {
            acc <= -dragThreshold && canForward -> fire(forward = true)
            acc >= dragThreshold && canBackward -> fire(forward = false)
        }
        return Offset.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        val v = if (vertical) available.y else available.x
        if (abs(v) > flingThreshold && !coolingDown()) {
            when {
                v < 0f && canForward -> fire(forward = true)
                v > 0f && canBackward -> fire(forward = false)
            }
        }
        acc = 0f
        return Velocity.Zero
    }
}

/** 左右翻页模式：HorizontalPager + 页间淡分割线。 */
@Composable
private fun PagerReader(
    pages: List<Page>,
    blocks: List<Block>,
    style: ReaderStyle,
    pageHeightPx: Int,
    pageWidthPx: Int,
    marginPx: Int,
    initialPage: Int,
    targetPage: Int?,
    targetGeneration: Long,
    onTargetConsumed: (Long) -> Unit,
    onPageChanged: (Int, Int) -> Unit,
    onScrollSample: (Int, Int, Float) -> Unit,
    onTap: (Float, Float) -> Unit,
    imageLoader: (String, Int) -> Bitmap?,
    modifier: Modifier,
) {
    val last = pages.lastIndex.coerceAtLeast(0)
    val pagerState = rememberPagerState(
        initialPage = initialPage.coerceIn(0, last),
        pageCount = { pages.size },
    )

    LaunchedEffect(targetPage, targetGeneration, pages) {
        val target = targetPage ?: return@LaunchedEffect
        try {
            val clamped = target.coerceIn(0, last)
            if (pagerState.currentPage != clamped) pagerState.scrollToPage(clamped)
        } finally {
            onTargetConsumed(targetGeneration)
        }
    }

    LaunchedEffect(pagerState, pages) {
        snapshotFlow { pagerState.currentPage }.collect { idx ->
            val page = idx.coerceIn(0, last)
            val a = pages.getOrNull(page)?.slices?.firstOrNull()
            // 首次从连续滚动切换时，分页任务尚未完成，暂时展示的是空哨兵页。
            // 不能把这个空页的 -1 锚点写回去，否则会覆盖刚捕获的滚动位置。
            if (a != null) {
                // 翻页模式页内无滚动，比例恒为 0；锚点仍要上报，供退出时精确落盘
                onScrollSample(a.blockIndex, a.start, 0f)
            }
            onPageChanged(page, pages.size)
        }
    }

    HorizontalPager(
        state = pagerState,
        modifier = modifier.fillMaxSize(),
        beyondViewportPageCount = 1,
        pageSpacing = 14.dp,
    ) { index ->
        val page = pages.getOrNull(index)
        if (page != null) {
            val pageOffset = (pagerState.currentPage - index) + pagerState.currentPageOffsetFraction
            ReaderPage(
                page = page,
                blocks = blocks,
                style = style,
                pageHeightPx = pageHeightPx,
                pageWidthPx = pageWidthPx,
                marginPx = marginPx,
                imageLoader = imageLoader,
                onTap = { x, y -> onTap(x, y) },
                edgeLine = true,
                modifier = Modifier,
            )
        }
    }
}

/** 上下连续滚动模式：LazyColumn 直接按源块懒加载，不生成分页副本。 */
@Composable
private fun ContinuousReader(
    blocks: List<Block>,
    chapterStartIndices: Set<Int>,
    style: ReaderStyle,
    pageHeightPx: Int,
    pageWidthPx: Int,
    marginPx: Int,
    targetPage: Int?,
    targetGeneration: Long,
    targetScrollFraction: Float,
    itemHeightPx: Int,
    onTargetConsumed: (Long) -> Unit,
    onPageChanged: (Int, Int) -> Unit,
    onScrollSample: (Int, Int, Float) -> Unit,
    onTap: (Float, Float) -> Unit,
    imageLoader: (String, Int) -> Bitmap?,
    listState: LazyListState,
    bridge: ChapterBridge?,
    modifier: Modifier,
) {
    val last = blocks.lastIndex.coerceAtLeast(0)
    // LazyList effects outlive ordinary recompositions. Keep their callbacks current:
    // otherwise the effect may retain the initial onPageChanged closure (often while
    // the restore seek is non-null), permanently suppressing chapter/progress updates.
    val currentOnPageChanged by rememberUpdatedState(onPageChanged)
    val currentOnScrollSample by rememberUpdatedState(onScrollSample)
    val carrySlices = bridge?.slices.orEmpty()
    val carryBlocks = bridge?.blocks.orEmpty()
    val carryEntries = remember(carrySlices, carryBlocks) {
        buildList {
            carrySlices.forEach { slice ->
                val block = carryBlocks.getOrNull(slice.blockIndex)
                if (block != null) {
                    add(FlowEntry(carryBlocks, slice, "carry:${slice.blockIndex}:${slice.start}", block.kind))
                }
            }
        }
    }
    val carryCount = carryEntries.size
    val itemCount = carryCount + blocks.size
    var restoreOffsetReady by remember(blocks) { mutableStateOf(false) }
    // Keep position callbacks suppressed until the LazyColumn has actually reached a
    // requested destination. scrollToItem() and snapshotFlow collectors are independent
    // coroutines; without this gate an old visible item can overwrite a TOC destination.
    // Pair each pending destination with its request generation. A cancelled or superseded
    // scroll must never leave a stale item gate that suppresses all future position samples.
    var pendingPageCallbackItem by remember { mutableStateOf<Pair<Long, Int>?>(null) }
    var pendingSampleCallbackItem by remember { mutableStateOf<Pair<Long, Int>?>(null) }

    // Resolve only the item requested by LazyColumn. Avoid a second FlowEntry for every block.
    fun entryAt(index: Int): FlowEntry? {
        if (index !in 0 until itemCount) return null
        if (index < carryCount) return carryEntries[index]
        val blockIndex = index - carryCount
        val block = blocks.getOrNull(blockIndex) ?: return null
        return FlowEntry(blocks, Slice(blockIndex, 0, 0), "block:$blockIndex", block.kind)
    }

    LaunchedEffect(targetPage, targetGeneration, blocks, carryCount, targetScrollFraction) {
        val target = targetPage ?: return@LaunchedEffect
        restoreOffsetReady = false
        val itemIndex = carryCount + target.coerceIn(0, last)
        try {
            if (itemIndex in 0 until itemCount) {
                // Always issue the scroll: equal item indices can still have stale offsets,
                // and a new generation must replay a repeated same-target request.
                val needsItemChange = listState.firstVisibleItemIndex != itemIndex
                pendingPageCallbackItem = itemIndex.takeIf { needsItemChange }?.let { targetGeneration to it }
                pendingSampleCallbackItem = itemIndex.takeIf { needsItemChange }?.let { targetGeneration to it }
                listState.scrollToItem(itemIndex)
                if (targetScrollFraction > 0f) {
                    withFrameNanos { }
                    val height = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == itemIndex }?.size ?: 0
                    if (height > 0) listState.scrollToItem(itemIndex, (height * targetScrollFraction.coerceIn(0f, 0.95f)).roundToInt())
                }
            }
        } finally {
            // On cancellation, release only this request's gates. On success, keep them
            // until snapshotFlow observes the destination item; otherwise a queued stale
            // pre-seek sample could slip through between scroll completion and collection.
            if (!coroutineContext.isActive) {
                if (pendingPageCallbackItem?.first == targetGeneration) pendingPageCallbackItem = null
                if (pendingSampleCallbackItem?.first == targetGeneration) pendingSampleCallbackItem = null
            }
            restoreOffsetReady = true
            // The owner validates this generation before clearing the request.
            onTargetConsumed(targetGeneration)
        }
    }

    LaunchedEffect(listState, blocks, carryCount) {
        snapshotFlow { listState.firstVisibleItemIndex }.distinctUntilChanged().collect { item ->
            val pending = pendingPageCallbackItem
            if (pending != null) {
                if (item != pending.second) return@collect
                if (pendingPageCallbackItem == pending) pendingPageCallbackItem = null
            }
            // Carry entries already contain full-book block indices. Never convert a
            // LazyColumn item index into a guessed block index: the two are different spaces.
            val blockIndex = entryAt(item)?.slice?.blockIndex ?: -1
            if (blockIndex in blocks.indices) currentOnPageChanged(blockIndex, blocks.size)
        }
    }

    LaunchedEffect(listState, itemCount, carryCount) {
        snapshotFlow {
            val item = listState.firstVisibleItemIndex
            val height = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == item }?.size ?: 0
            val fraction = if (height > 0) (listState.firstVisibleItemScrollOffset.toFloat() / height).coerceIn(0f, 0.98f) else 0f
            item to fraction
        }.collect { (item, fraction) ->
            val pending = pendingSampleCallbackItem
            if (pending != null) {
                if (item != pending.second) return@collect
                if (pendingSampleCallbackItem == pending) pendingSampleCallbackItem = null
            }
            val entry = entryAt(item)
            val block = entry?.let { it.blocks.getOrNull(it.slice.blockIndex) }
            // LazyColumn 的 itemFraction 是块内垂直位置的稳定近似。
            // 将其映射到字符偏移，供切换到分页模式时定位到同一段落的相近位置。
            val displayLength = if (block != null) style.display(block, false).length else 0
            val characterOffset = if (displayLength > 0) {
                (displayLength * fraction).toInt().coerceIn(0, (displayLength - 1).coerceAtLeast(0))
            } else {
                entry?.slice?.start ?: 0
            }
            currentOnScrollSample(entry?.slice?.blockIndex ?: -1, characterOffset, fraction)
        }
    }

    // Decode against the actual inner column width (outer margins are removed here),
    // so cached bitmaps are not needlessly larger than the pixels that will be drawn.
    val contentWidthPx = (pageWidthPx - marginPx * 2).coerceAtLeast(1)

    // 图片密集章节：优先预热前方 3 张、后方 1 张图片。collectLatest 会丢弃
    // 已经滚过的旧预取队列，避免快速滑动时后台仍解码一串用户暂时看不到的图片。
    // 这里只预热位图缓存，不提前组合整章 LazyColumn 项。
    LaunchedEffect(listState, blocks, carryCount, contentWidthPx, imageLoader) {
        snapshotFlow {
            val visible = listState.layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) emptyList()
            else {
                val first = visible.minOf { it.index }
                val lastVisible = visible.maxOf { it.index }
                ((first - 2).coerceAtLeast(0)..(lastVisible + 6).coerceAtMost(itemCount - 1)).toList()
            }
        }.distinctUntilChanged().collectLatest { candidates ->
            val visible = listState.layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) return@collectLatest
            val first = visible.minOf { it.index }
            val lastVisible = visible.maxOf { it.index }
            val nearby = candidates.mapNotNull { index ->
                if (index in first..lastVisible) return@mapNotNull null
                val entry = entryAt(index) ?: return@mapNotNull null
                val block = entry.blocks.getOrNull(entry.slice.blockIndex) ?: return@mapNotNull null
                if (block.kind != BlockKind.IMAGE || block.rawContent != null) return@mapNotNull null
                block.imagePath?.takeIf { it.isNotBlank() }?.let { it to index }
            }
            val selected = (
                nearby.filter { it.second < first }.asReversed().take(2) +
                    nearby.filter { it.second > lastVisible }.take(5)
                ).distinctBy { it.first }
            val targetWidth = contentWidthPx.coerceAtLeast(64)
            withContext(Dispatchers.IO) {
                selected.forEach { (path, _) ->
                    if (!coroutineContext.isActive) return@withContext
                    imageLoader(path, targetWidth)
                }
            }
        }
    }

    val horizontalMargin = with(LocalDensity.current) { marginPx.toDp() }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize().graphicsLayer {
            alpha = if (targetPage != null && targetScrollFraction > 0f && !restoreOffsetReady) 0f else 1f
        }.pointerInput(onTap) {
            detectTapGestures { offset ->
                onTap((offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f), (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f))
            }
        },
    ) {
        items(
            count = itemCount,
            key = { index ->
                if (index < carryCount) carryEntries[index].key
                else "block:${index - carryCount}"
            },
            contentType = { index ->
                if (index < carryCount) carryEntries[index].kind
                else blocks[index - carryCount].kind
            },
        ) { index ->
            val entry = entryAt(index)
            val block = entry?.blocks?.getOrNull(entry.slice.blockIndex)
            if (entry != null && block != null) {
                Column(Modifier.fillMaxWidth().padding(horizontal = horizontalMargin)) {
                    val blockIndex = index - carryCount
                    if (blockIndex in chapterStartIndices) {
                        // 章节只是同一条滚动流中的自然分段，不重置列表或滚动偏移。
                        Spacer(Modifier.height(28.dp))
                    } else if (index > 0) {
                        Spacer(Modifier.height(style.spaceBefore(block)))
                    }
                    BlockView(
                        block = block,
                        slice = entry.slice,
                        style = style,
                        // 连续滚动模式使用与解码后相同的 2 屏高度上限，避免占位图
                        // 初始被压成 0.92 屏、解码后突然扩张造成整列重新测量。
                        pageHeightPx = pageHeightPx.coerceAtLeast(1),
                        pageWidthPx = contentWidthPx,
                        imageLoader = imageLoader,
                        continuousMode = true,
                    )
                    if (index == itemCount - 1) Spacer(Modifier.height(28.dp))
                }
            }
        }
    }
}

private data class FlowEntry(
    val blocks: List<Block>,
    val slice: Slice,
    val key: String,
    val kind: BlockKind,
)


@Composable
private fun ReaderPage(
    page: Page,
    blocks: List<Block>,
    style: ReaderStyle,
    pageHeightPx: Int,
    pageWidthPx: Int,
    marginPx: Int,
    imageLoader: (String, Int) -> Bitmap?,
    onTap: (Float, Float) -> Unit,
    edgeLine: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .drawBehind {
                // 翻页模式下在页尾画一条淡竖线，与相邻页之间形成分割
                if (edgeLine) {
                    val stroke = 1.dp.toPx()
                    val x = size.width - stroke / 2f
                    drawLine(
                        color = style.border.copy(alpha = 0.40f),
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = stroke,
                    )
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onTap(
                        (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                        (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f),
                    )
                }
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = with(density) { marginPx.toDp() }),
            verticalArrangement = Arrangement.Top,
        ) {
            page.slices.forEachIndexed { index, slice ->
                val block = blocks.getOrNull(slice.blockIndex) ?: return@forEachIndexed
                if (index > 0) {
                    Spacer(Modifier.height(style.spaceBefore(block)))
                }
                BlockView(
                    block = block,
                    slice = slice,
                    style = style,
                    pageHeightPx = pageHeightPx,
                    pageWidthPx = pageWidthPx,
                    imageLoader = imageLoader,
                )
            }
        }
    }
}

@Composable
private fun BlockView(
    block: Block,
    slice: Slice,
    style: ReaderStyle,
    pageHeightPx: Int,
    pageWidthPx: Int,
    imageLoader: (String, Int) -> Bitmap?,
    continuousMode: Boolean = false,
) {
    val continuation = slice.start > 0
    val density = LocalDensity.current

    when (block.kind) {
        BlockKind.IMAGE -> {
            val path = block.imagePath.orEmpty()
            val rawSvg = block.rawContent
            val targetWidth = (pageWidthPx - with(density) { (style.insetLeft(block) + style.insetRight(block)).toPx() }).toInt()
            // 图片只在 LazyColumn/Pager 真正组合到可视邻近区域时解码。
            // 使用解码后位图的真实比例修正高度，避免解析整章时预先扫描所有图片。
            val bitmap by produceState<Bitmap?>(initialValue = null, path, rawSvg, targetWidth) {
                value = withContext(Dispatchers.IO) {
                    if (rawSvg != null) decodeInlineSvg(rawSvg, targetWidth) else imageLoader(path, targetWidth)
                }
            }
            val fallbackHeight = if (continuousMode) {
                (targetWidth.coerceAtLeast(1) * block.imageRatio.coerceIn(0.15f, 2.4f))
                    .coerceAtMost(pageHeightPx.coerceAtLeast(1) * 2f)
            } else {
                Paginator.imageHeight(targetWidth.coerceAtLeast(1).toFloat(), pageHeightPx, block.imageRatio)
            }
            // Keep the measured image slot stable before and after decode. Using the
            // decoded bitmap ratio here causes every completed image to remeasure the
            // LazyColumn and shifts the scroll anchor in image-heavy chapters.
            val heightPx = fallbackHeight.roundToInt().coerceAtLeast(1)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = style.insetLeft(block), end = style.insetRight(block))
                    .height(with(density) { heightPx.toDp() }),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = bitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        Modifier
                            .fillMaxWidth(0.72f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(10.dp))
                            .background(style.surface)
                    )
                }
            }
        }

        BlockKind.RULE -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .width(46.dp)
                        .height(1.dp)
                        .background(style.border)
                )
            }
        }

        BlockKind.TABLE -> TableBlockView(block, style)

        BlockKind.MATH -> {
            val mathStyle = style.textStyle(block, false)
            androidx.compose.material3.Text(
                text = block.text,
                style = mathStyle.copy(
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                    fontSize = mathStyle.fontSize * 1.08f,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(style.surface.copy(alpha = 0.55f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            )
        }

        BlockKind.CODE -> {
            val text = rememberSliceText(block, slice, continuation, style)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(style.surface)
                    .padding(horizontal = style.insetLeft(block), vertical = style.boxPadding(block)),
            ) {
                androidx.compose.material3.Text(
                    text = text,
                    style = style.textStyle(block, continuation),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        BlockKind.QUOTE -> {
            val text = rememberSliceText(block, slice, continuation, style)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    // 淡色底衬只做绘制、不占布局，分页高度与绘制高度仍严格一致
                    .drawBehind {
                        drawRoundRect(
                            color = style.surface.copy(alpha = 0.75f),
                            cornerRadius = CornerRadius(10.dp.toPx()),
                        )
                    },
            ) {
                Box(
                    Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(style.accent.copy(alpha = 0.55f))
                )
                Spacer(Modifier.width(12.dp))
                androidx.compose.material3.Text(
                    text = text,
                    style = style.textStyle(block, continuation),
                    modifier = Modifier.weight(1f),
                )
            }
        }

        BlockKind.LIST -> {
            val text = rememberSliceText(block, slice, continuation, style)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = style.insetLeft(block)),
            ) {
                val marker = block.marker
                if (!continuation && marker != null) {
                    androidx.compose.material3.Text(
                        text = marker,
                        style = style.textStyle(block, false).copy(
                            color = style.accent,
                            fontWeight = FontWeight.Medium,
                        ),
                        modifier = Modifier.width(style.markerWidth(block)),
                    )
                } else {
                    Spacer(Modifier.width(style.markerWidth(block)))
                }
                androidx.compose.material3.Text(
                    text = text,
                    style = style.textStyle(block, continuation),
                    modifier = Modifier.weight(1f),
                )
            }
        }

        else -> {
            val text = rememberSliceText(block, slice, continuation, style)
            // 分界线只由 Markdown 的显式 thematic-break（BlockKind.RULE）绘制；
            // 标题不再额外画线，避免与文档中的 --- / *** / ___ 重叠。
            androidx.compose.material3.Text(
                text = text,
                style = style.textStyle(block, continuation),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = style.insetLeft(block), end = style.insetRight(block)),
            )
        }
    }
}

/** 切片文本在组合内缓存：滚动/翻页重组时同一片段不再反复 subSequence + 主题化。 */
@Composable
private fun rememberSliceText(
    block: Block,
    slice: Slice,
    continuation: Boolean,
    style: ReaderStyle,
): androidx.compose.ui.text.AnnotatedString = remember(block, slice, continuation, style) {
    sliceText(block, slice, continuation, style)
}

private fun sliceText(
    block: Block,
    slice: Slice,
    continuation: Boolean,
    style: ReaderStyle,
): androidx.compose.ui.text.AnnotatedString {
    val full = style.display(block, continuation)
    if (slice.end <= slice.start) return full
    if (slice.start == 0 && slice.end >= full.length) return full
    // 防御：区间一旦越过当前块文本边界（只可能发生在章节切换的残留帧），
    // 安全收敛而不是抛异常——coerceIn 在最小值大于最大值时会直接崩溃
    if (slice.start >= full.length) return full
    val end = slice.end.coerceIn(slice.start, full.length)
    return full.subSequence(slice.start, end)
}

@Composable
private fun TableBlockView(block: Block, style: ReaderStyle) {
    val cellWidth = 148.dp
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(style.surface)
            .horizontalScroll(rememberScrollState()),
    ) {
        block.rows.forEachIndexed { rowIndex, row ->
            Row(
                modifier = Modifier
                    .height(IntrinsicSize.Min)
                    .heightIn(min = 38.dp)
                    .background(
                        if (rowIndex == 0) style.border.copy(alpha = 0.28f) else Color.Transparent
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                row.forEachIndexed { cellIndex, cell ->
                    androidx.compose.material3.Text(
                        text = cell,
                        fontSize = (style.settings.fontSize * 0.82f).sp,
                        lineHeight = (style.settings.fontSize * 1.22f).sp,
                        color = style.ink,
                        fontWeight = if (rowIndex == 0) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier
                            .width(cellWidth)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                    if (cellIndex < row.lastIndex) {
                        Box(
                            Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(style.border.copy(alpha = 0.45f))
                        )
                    }
                }
            }
            if (rowIndex < block.rows.lastIndex) {
                Box(
                    Modifier
                        .width(cellWidth * (block.rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1))
                        .height(1.dp)
                        .background(style.border.copy(alpha = 0.25f))
                )
            }
        }
    }
}

/** Render embedded Markdown SVG locally; scripts and external references are not executed. */
private fun decodeInlineSvg(source: String, maxWidth: Int): Bitmap? = runCatching {
    val svg = SVG.getFromString(source)
    val viewBox = svg.documentViewBox
    val sourceWidth = (svg.documentWidth.takeIf { it.isFinite() && it > 0f }
        ?: viewBox?.width()?.takeIf { it > 0f } ?: 512f)
    val sourceHeight = (svg.documentHeight.takeIf { it.isFinite() && it > 0f }
        ?: viewBox?.height()?.takeIf { it > 0f } ?: 360f)
    val scale = (maxWidth.coerceAtLeast(1) / sourceWidth).coerceAtMost(1f)
    val width = (sourceWidth * scale).toInt().coerceIn(1, 4096)
    val height = (sourceHeight * scale).toInt().coerceIn(1, 4096)
    require(width.toLong() * height <= 2_500_000L)
    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
        try {
            svg.setDocumentWidth(width.toFloat())
            svg.setDocumentHeight(height.toFloat())
            svg.renderToCanvas(Canvas(bitmap))
        } catch (error: Throwable) {
            bitmap.recycle()
            throw error
        }
    }
}.getOrNull()

/**
 * EPUB 图片按需解码。按「路径 + 目标宽度分档」缓存：横竖屏切换或边距变化后
 * 不会复用另一尺寸的位图；再以字节预算淘汰，避免固定张数在大图下撑爆内存。
 */
class EpubImageCache(private val read: (String) -> ByteArray?) {
    private data class Key(val path: String, val widthBucket: Int)

    private val cache = LinkedHashMap<Key, Bitmap>(8, 0.75f, true)
    @Volatile private var closed = false
    private var bytes = 0L
    // 避免图片密集章节在切章时同时解码大量大图；两个并发足以维持滚动预取。
    private val decodePermits = java.util.concurrent.Semaphore(2)
    // 以应用可用堆的 1/24 作为预算，并设置 4–12 MiB 上下限；
    // 避免在低内存设备上仅缓存就长期占用过多 native bitmap 内存。
    private val maxBytes = (Runtime.getRuntime().maxMemory() / 24L)
        .coerceIn(4L * 1024 * 1024, 12L * 1024 * 1024)
    private companion object {
        const val MAX_SOURCE_BYTES = 16 * 1024 * 1024
        const val MAX_BITMAP_PIXELS = 2_500_000L
    }

    fun get(path: String, maxWidth: Int): Bitmap? {
        if (closed || path.isEmpty()) return null
        // 64px 分档：1px 级的宽度抖动不会让同一张图反复解码。
        // 以 64px 为最小档，避免小图/极窄布局都落到同一个 0 桶。
        val safeWidth = maxWidth.coerceAtLeast(64)
        val key = Key(path, (safeWidth + 63) / 64)
        synchronized(cache) { cache[key]?.let { return it } }
        // 限制同时读取/解码的图片数量，并在拿到许可后再次查缓存，合并并发重复请求。
        try { decodePermits.acquire() } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            return null
        }
        try {
            synchronized(cache) { cache[key]?.let { return it } }
            // 读取源 zip 也可能因个别条目损坏抛异常，必须兜底，否则会击穿渲染协程。
            val raw = runCatching {
            if (path.startsWith("https://", ignoreCase = true) || path.startsWith("http://", ignoreCase = true)) {
                val connection = URL(path).openConnection().apply {
                    connectTimeout = 6_000
                    readTimeout = 10_000
                    useCaches = true
                }
                connection.getInputStream().use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8 * 1024)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= MAX_SOURCE_BYTES) { "Markdown image is too large" }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
            } else read(path)
        }.getOrNull() ?: return null
        if (raw.size > MAX_SOURCE_BYTES) return null
        val bitmap = runCatching { decodeScaled(raw, safeWidth) }.getOrNull() ?: return null
        synchronized(cache) {
            // Screen disposal may race a decoder running on Dispatchers.IO.
            if (closed) {
                bitmap.recycle()
                return null
            }
            // 多个页面可能同时请求同一图片；只保留先入缓存的实例，防止重复计入预算。
            cache[key]?.let { cached ->
                bitmap.recycle()
                return cached
            }
            cache[key] = bitmap
            bytes += bitmap.allocationByteCount
            while (bytes > maxBytes && cache.size > 1) {
                val eldest = cache.entries.iterator().next()
                bytes -= eldest.value.allocationByteCount
                cache.remove(eldest.key)
            }
        }
            return bitmap
        } finally {
            decodePermits.release()
        }
    }

    /** React to Android memory pressure without closing the cache for the next frame/session. */
    fun trimMemory(level: Int) {
        synchronized(cache) {
            if (closed) return
            if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                level == android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
            ) {
                cache.clear()
                bytes = 0L
            } else if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE) {
                val target = maxBytes / 2
                while (bytes > target && cache.isNotEmpty()) {
                    val eldest = cache.entries.iterator().next()
                    bytes -= eldest.value.allocationByteCount
                    cache.remove(eldest.key)
                }
            }
        }
    }

    /** Called when the reader leaves composition; in-flight decodes cannot repopulate this cache. */
    fun clear() {
        synchronized(cache) {
            closed = true
            // Do not recycle here: a just-disposed Compose draw node may still hold a reference
            // until the current frame completes. Drop ownership and let GC reclaim native pixels.
            cache.clear()
            bytes = 0L
        }
    }

    private fun decodeScaled(bytes: ByteArray, maxWidth: Int): Bitmap? {
        if (looksLikeSvg(bytes)) return decodeSvg(bytes, maxWidth)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) return null
        while (sample < 4096) {
            val scaledW = (w.toLong() + sample - 1L) / sample
            val scaledH = (h.toLong() + sample - 1L) / sample
            if (scaledW <= maxWidth * 1.4f && scaledW * scaledH <= MAX_BITMAP_PIXELS) break
            sample *= 2
        }
        val finalWidth = (w.toLong() + sample - 1L) / sample
        val finalHeight = (h.toLong() + sample - 1L) / sample
        if (finalWidth > maxWidth * 1.4f || finalWidth * finalHeight > MAX_BITMAP_PIXELS) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            // EPUB 图片可能包含透明通道；RGB_565 会把透明 PNG 错误地压成不透明底色。
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }
    private fun looksLikeSvg(bytes: ByteArray): Boolean {
        val head = String(bytes, 0, minOf(bytes.size, 512), Charsets.UTF_8)
            .removePrefix("\uFEFF").trimStart()
        return head.startsWith("<svg", ignoreCase = true) ||
            (head.startsWith("<?xml", ignoreCase = true) && head.contains("<svg", ignoreCase = true))
    }

    private fun decodeSvg(bytes: ByteArray, maxWidth: Int): Bitmap? {
        if (bytes.size > MAX_SOURCE_BYTES) return null
        val svg = SVG.getFromString(bytes.toString(Charsets.UTF_8))
        val viewBox = svg.documentViewBox
        val sourceWidth = (svg.documentWidth.takeIf { it.isFinite() && it > 0f }
            ?: viewBox?.width()?.takeIf { it > 0f } ?: 512f)
        val sourceHeight = (svg.documentHeight.takeIf { it.isFinite() && it > 0f }
            ?: viewBox?.height()?.takeIf { it > 0f } ?: 512f)
        val scale = (maxWidth * 1.4f / sourceWidth).coerceAtMost(1f)
        val width = (sourceWidth * scale).toInt().coerceIn(1, 4096)
        val height = (sourceHeight * scale).toInt().coerceAtLeast(1)
        if (width.toLong() * height > MAX_BITMAP_PIXELS) return null
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        return try {
            svg.setDocumentWidth(width.toFloat())
            svg.setDocumentHeight(height.toFloat())
            svg.renderToCanvas(Canvas(bitmap))
            bitmap
        } catch (error: Exception) {
            bitmap.recycle()
            null
        }
    }
}
