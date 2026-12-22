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

/** 左右翻页模式：HorizontalPager + 页间淡分割线。 */
@Composable
internal fun PagerReader(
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
        key = { pageIndex ->
            pages[pageIndex].slices.firstOrNull()?.let { slice ->
                "${slice.blockIndex}:${slice.start}:${slice.end}"
            } ?: "empty:$pageIndex"
        },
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

