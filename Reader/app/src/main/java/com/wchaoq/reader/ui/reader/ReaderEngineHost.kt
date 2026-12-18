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
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextLayoutResult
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
    /** Exact character anchor for Pager -> continuous-flow restoration. */
    targetCharacterOffset: Int = 0,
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
                targetCharacterOffset = targetCharacterOffset,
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
