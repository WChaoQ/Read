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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextLayoutResult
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

/** 上下连续滚动模式：LazyColumn 直接按源块懒加载，不生成分页副本。 */
@Composable
internal fun ContinuousReader(
    blocks: List<Block>,
    chapterStartIndices: Set<Int>,
    style: ReaderStyle,
    pageHeightPx: Int,
    pageWidthPx: Int,
    marginPx: Int,
    targetPage: Int?,
    targetGeneration: Long,
    targetScrollFraction: Float,
    targetCharacterOffset: Int,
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
    // Real Compose text layout is retained per composed block. This lets scroll
    // sampling map a vertical position to a glyph offset instead of assuming
    // character count is proportional to rendered height.
    // Text layout and coordinates are valid only for the typography/viewport that produced them.
    // Drop the cache when either changes so a seek can never align against a detached or
    // pre-reflow glyph position from the previous reader configuration.
    // Lazy items are composed on demand, but a plain map would retain every layout
    // ever visited during a long book. Keep a small access-ordered window around the
    // viewport/most recent seek so layout objects and coordinates cannot grow with book length.
    val textLayouts = remember(blocks, style, pageWidthPx, marginPx) {
        object : LinkedHashMap<Int, Triple<Int, TextLayoutResult, LayoutCoordinates?>>(128, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<Int, Triple<Int, TextLayoutResult, LayoutCoordinates?>>?
            ): Boolean = size > 96
        }
    }
    var viewportCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // Display text length is queried on every scroll sample. Memoize only a bounded
    // working set so long books do not retain a second full-book string/index structure.
    val displayLengths = remember(blocks, style) {
        object : LinkedHashMap<Int, Int>(320, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Int>?): Boolean =
                size > 256
        }
    }
    fun displayLengthAt(blockIndex: Int, block: Block): Int =
        displayLengths[blockIndex] ?: style.display(block, false).length.also {
            displayLengths[blockIndex] = it
        }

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

    LaunchedEffect(targetPage, targetGeneration, blocks, carryCount, targetScrollFraction, targetCharacterOffset) {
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
                // Wait until the target block is composed and its real TextLayoutResult
                // is available. A character anchor can then be aligned by its actual
                // glyph line rather than by character-count / block-height estimation.
                // Compose reports text layout and global coordinates in separate callbacks.
                // Give both a frame to settle after the destination item is brought into view;
                // the cache itself is recreated whenever typography or available width changes.
                withFrameNanos { }
                withFrameNanos { }
                val measured = textLayouts[target]
                val textLayout = measured?.second
                val textCoordinates = measured?.third
                val viewport = viewportCoordinates
                val textLength = textLayout?.layoutInput?.text?.length ?: 0
                val localOffset = (targetCharacterOffset - (measured?.first ?: 0))
                    .coerceIn(0, (textLength - 1).coerceAtLeast(0))
                // Resolve the glyph's real screen position, including paragraph and
                // container insets, then convert it into LazyColumn viewport coordinates.
                val exactOffset = if (textLayout != null && textLength > 0 &&
                    textCoordinates != null && viewport != null &&
                    textCoordinates.isAttached && viewport.isAttached
                ) {
                    val cursorTop = textLayout.getCursorRect(localOffset).top
                    viewport.localPositionOf(textCoordinates, Offset(0f, cursorTop)).y.roundToInt().coerceAtLeast(0)
                } else null
                if (exactOffset != null) {
                    listState.scrollToItem(itemIndex, exactOffset)
                } else if (targetScrollFraction > 0f) {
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
            // A cancelled older seek must not reveal content while its replacement is
            // still restoring the new anchor. Only the currently active request releases it.
            if (coroutineContext.isActive) restoreOffsetReady = true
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
            val displayLength = if (block != null && entry != null && entry.slice.blockIndex in blocks.indices) displayLengthAt(entry.slice.blockIndex, block) else 0
            val measuredLayout = entry?.slice?.blockIndex?.let { textLayouts[it] }
            val viewport = viewportCoordinates
            val textCoordinates = measuredLayout?.third
            val characterOffset = if (
                measuredLayout != null && measuredLayout.second.size.height > 0 &&
                viewport != null && textCoordinates != null &&
                viewport.isAttached && textCoordinates.isAttached
            ) {
                // Sample the glyph intersecting the actual viewport top. The LazyColumn
                // item fraction includes margins/spacers and is not the same coordinate
                // space as TextLayoutResult's glyph box, especially for tall image/table
                // blocks and multi-paragraph content.
                val (sliceStart, layout) = measuredLayout
                val textOrigin = viewport.localPositionOf(textCoordinates, Offset.Zero)
                val localY = (-textOrigin.y).coerceIn(0f, layout.size.height.toFloat())
                val localOffset = layout.getOffsetForPosition(Offset(0f, localY))
                    .coerceIn(0, (layout.layoutInput.text.length - 1).coerceAtLeast(0))
                (sliceStart + localOffset).coerceIn(0, (displayLength - 1).coerceAtLeast(0))
            } else if (displayLength > 0) {
                // Non-text blocks and not-yet-composed blocks keep a safe fallback.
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
            // Keep image prefetch proportional to the device heap: large books often
            // contain full-page scans, and decoding too many ahead can evict visible images.
            val lowMemory = Runtime.getRuntime().maxMemory() < 512L * 1024L * 1024L
            val selected = (
                nearby.filter { it.second < first }.asReversed().take(if (lowMemory) 1 else 2) +
                    nearby.filter { it.second > lastVisible }.take(if (lowMemory) 2 else 5)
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
        }.onGloballyPositioned { viewportCoordinates = it }.pointerInput(onTap) {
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
            // Do not resolve a source block from contentType: Compose may ask for
            // item types while measuring beyond the visible window. ChapterBlockList.get()
            // can decompress and parse an uncached EPUB chapter, so doing that here would
            // move ZIP/XHTML work onto the UI thread before the item is even composed.
            // All source blocks share one renderer; a stable type is sufficient.
            contentType = { "source-block" },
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
                        trackTextCoordinates = targetPage == blockIndex,
                        onTextLayout = { blockIndex, sliceStart, layout, coordinates ->
                            textLayouts[blockIndex] = Triple(sliceStart, layout, coordinates)
                        },
                    )
                    if (index == itemCount - 1) Spacer(Modifier.height(28.dp))
                }
            }
        }
    }
}

