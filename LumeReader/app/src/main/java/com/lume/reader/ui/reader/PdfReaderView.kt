package com.lume.reader.ui.reader

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lume.reader.format.PaperColors
import com.lume.reader.format.PdfBook
import com.lume.reader.vm.ReaderCommand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * PDF 阅读视图：逐页平铺展示，无页码、无圆角。
 * 单页支持双指缩放与双击放大；未放大时单指拖动交给列表滚动。
 */
@Composable
fun PdfReaderView(
    pdf: PdfBook,
    colors: PaperColors,
    initialPage: Int,
    /** 恢复时该页已滚出屏幕的比例，避免再次打开时对齐到页首造成位置偏移。 */
    initialScrollFraction: Float = 0f,
    commands: Flow<ReaderCommand>,
    onPageChanged: (Int) -> Unit,
    /** 高频上报页内滚动比例；PDF 无固定内容锚点，块参数传 -1。 */
    onScrollSample: (Int, Int, Float) -> Unit = { _, _, _ -> },
    onTap: () -> Unit,
    horizontal: Boolean = false,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val context = LocalContext.current
        val memoryClass = remember(context) {
            context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        }
        val isLowRam = memoryClass?.isLowRamDevice == true
        // 缓存预算随设备内存等级变化；低内存设备只保留少量页，避免 PDF 阅读挤压其他应用。
        val cacheBudget = remember(memoryClass) {
            val availableClass = (memoryClass?.memoryClass ?: 128).toLong() * 1024L * 1024L
            val budget = availableClass / 12L
            if (isLowRam) 8L * 1024L * 1024L
            else budget.coerceIn(12L * 1024L * 1024L, 24L * 1024L * 1024L)
        }
        // 按屏幕实际宽度渲染（上限放宽，高分屏放大更少），保证清晰且不放大失真
        val pageWidthPx = with(density) { maxWidth.toPx().toInt() }.coerceIn(240, 2048)
        // 页位图按「内存预算」缓存，而不是固定页数：高分屏单页可达 20MB，
        // 固定页数在大小页混排时既容易撑爆内存，又容易把刚看的页误逐出。
        // 逐出时交给 GC，不强行 recycle（位图可能仍在上一帧的绘制队列里）。
        val bitmapCache = remember(pdf, pageWidthPx, cacheBudget) { PdfBitmapCache(maxBytes = cacheBudget) }
        DisposableEffect(bitmapCache) {
            onDispose { bitmapCache.clear() }
        }

        // 页面按屏幕宽度等比缩放，项高度 = 屏宽 × 高宽比；比例乘上它即得像素偏移
        fun itemHeightPx(pageIndex: Int): Float {
            val (w, h) = runCatching { pdf.pageSize(pageIndex) }.getOrDefault(1 to 1)
            return if (w > 0) pageWidthPx * (h.toFloat() / w) else pageWidthPx * 1.414f
        }
        val initialOffset = remember(initialPage, initialScrollFraction, pageWidthPx) {
            (initialScrollFraction * itemHeightPx(initialPage)).roundToInt().coerceAtLeast(0)
        }
        val listState = rememberLazyListState(
            initialFirstVisibleItemIndex = initialPage.coerceIn(0, (pdf.pageCount - 1).coerceAtLeast(0)),
            initialFirstVisibleItemScrollOffset = initialOffset,
        )

        if (horizontal) {
            val pagerState = rememberPagerState(
                initialPage = initialPage.coerceIn(0, (pdf.pageCount - 1).coerceAtLeast(0)),
                pageCount = { pdf.pageCount },
            )
            LaunchedEffect(pagerState, pdf) {
                snapshotFlow { pagerState.currentPage }
                    .distinctUntilChanged()
                    .collect { onPageChanged(it) }
            }
            LaunchedEffect(pdf, pageWidthPx) {
                commands.collect { command ->
                    if (command is ReaderCommand.PdfPage) {
                        val target = command.page.coerceIn(0, (pdf.pageCount - 1).coerceAtLeast(0))
                        if (command.animated) pagerState.animateScrollToPage(target)
                        else pagerState.scrollToPage(target)
                    }
                }
            }
            LaunchedEffect(pagerState) { snapshotFlow { pagerState.currentPage }.collect { onScrollSample(-1, 0, 0f) } }
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize().clipToBounds(),
                key = { it },
            ) { index ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    PdfPage(
                        pdf = pdf,
                        index = index,
                        targetWidth = pageWidthPx,
                        colors = colors,
                        cache = bitmapCache,
                        onTap = onTap,
                        fitHeight = true,
                    )
                }
            }
        } else {
            LaunchedEffect(listState, pdf) {
                snapshotFlow { listState.firstVisibleItemIndex }
                    .distinctUntilChanged()
                    .collect { onPageChanged(it) }
            }

            // 高频采样只写普通字段，不触发重组；退出落盘时读取的就是当前页内偏移
            LaunchedEffect(listState, pdf) {
                snapshotFlow {
                    val item = listState.firstVisibleItemIndex
                    val h = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == item }?.size ?: 0
                    if (h > 0) {
                        (listState.firstVisibleItemScrollOffset.toFloat() / h).coerceIn(0f, 1f)
                    } else 0f
                }.collect { f -> onScrollSample(-1, 0, f) }
            }

            LaunchedEffect(pdf, pageWidthPx) {
                commands.collect { command ->
                    if (command is ReaderCommand.PdfPage) {
                        val target = command.page.coerceIn(0, (pdf.pageCount - 1).coerceAtLeast(0))
                        val offset = (command.scrollFraction * itemHeightPx(target)).roundToInt().coerceAtLeast(0)
                        if (command.animated) listState.animateScrollToItem(target, offset)
                        else listState.scrollToItem(target, offset)
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().clipToBounds(),
                contentPadding = PaddingValues(top = 0.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(count = pdf.pageCount, key = { it }) { index ->
                    PdfPage(
                        pdf = pdf,
                        index = index,
                        targetWidth = pageWidthPx,
                        colors = colors,
                        cache = bitmapCache,
                        onTap = onTap,
                    )
                }
            }
        }
    }
}

@Composable
private fun PdfPage(
    pdf: PdfBook,
    index: Int,
    targetWidth: Int,
    colors: PaperColors,
    cache: PdfBitmapCache,
    onTap: () -> Unit,
    fitHeight: Boolean = false,
) {
    val (pageW, pageH) = remember(index, pdf) { pdf.pageSize(index) }
    // aspectRatio 的参数是「宽 / 高」：以前误传成「高 / 宽」，容器被算成矮胖矩形，
    // Fit 会把页面缩小去适配高度，宽度自然填不满屏幕。这里改为真实宽高比。
    val ratio = if (pageH > 0) pageW.toFloat() / pageH else 0.707f
    var bitmap by remember(index) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(index) { mutableStateOf(false) }
    var scale by remember(index) { mutableFloatStateOf(1f) }
    var offset by remember(index) { mutableStateOf(Offset.Zero) }
    val hintColor = remember(colors.muted) { Color(android.graphics.Color.parseColor(colors.muted)) }

    LaunchedEffect(index, targetWidth) {
        if (bitmap == null && !failed) {
            // 先查缓存：刚翻过去的页再回来时无需重新渲染，既省电也没有空白闪断
            val cached = cache.get(index)
            if (cached != null) {
                bitmap = cached
                return@LaunchedEffect
            }
            // 把协程取消状态透传给渲染：该页一旦滚出屏幕，PdfBook 便能在等锁/渲染前后
            // 及时放弃，不再为不可见的页消耗 CPU 与一张大位图。
            val bmp = withContext(Dispatchers.IO) {
                val ctx = currentCoroutineContext()
                pdf.render(index, targetWidth) { !ctx.isActive }
            }
            if (bmp == null) {
                // 因取消而返回 null 时不标记为失败，页面再次进入视口会重新渲染
                if (isActive) failed = true
            } else {
                cache.put(index, bmp)
                bitmap = bmp
            }
        }
    }

    Box(
        modifier = (if (fitHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            }
            .pointerInput(index) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        if (scale > 1.01f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.2f
                        }
                    },
                )
            }
            .pointerInput(index) {
                // 双指缩放始终可用；单指拖动只在已放大时接管，否则交给列表滚动
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        if (fingers >= 2 || scale > 1.01f) {
                            val next = (scale * zoom).coerceIn(1f, 4f)
                            scale = next
                offset = if (next <= 1.01f) {
                    Offset.Zero
                } else {
                    val maxX = size.width * (next - 1f) / 2f
                    val maxY = size.height * (next - 1f) / 2f
                    Offset(
                        (offset.x + pan.x).coerceIn(-maxX, maxX),
                        (offset.y + pan.y).coerceIn(-maxY, maxY),
                    )
                }
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        val bmp = bitmap
        if (bmp != null) {
            // 容器宽高比直接取位图本身的「宽 / 高」：fillMaxWidth 让页面宽度始终等于屏幕宽度，
            // 高度按真实比例推导，配合 Fit 既不裁剪也不留白，横竖屏 / 任意页面比例都自适应
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "第 ${index + 1} 页",
                contentScale = ContentScale.Fit,
                modifier = if (fitHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(
                    bmp.width.toFloat() / bmp.height.coerceAtLeast(1)
                ),
            )
        } else {
            Box(
                if (fitHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(ratio),
                contentAlignment = Alignment.Center,
            ) {
                if (failed) {
                    Text("此页无法渲染", fontSize = 12.sp, color = hintColor)
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = hintColor,
                    )
                }
            }
        }
    }
}

/**
 * PDF 页位图的按内存预算 LRU 缓存（按页号）。
 * 以位图实际占用的字节数为准：大页少留几张、小页多留几张，翻回去时命中即可见，
 * 又不会因混排大页把内存撑爆（单页 ARGB_8888 可达 20MB+）。
 */
private class PdfBitmapCache(private val maxBytes: Long) {
    private val map = LinkedHashMap<Int, Bitmap>(4, 0.75f, true)
    private var bytes = 0L

    @Synchronized
    fun get(index: Int): Bitmap? = map[index]

    @Synchronized
    fun put(index: Int, bitmap: Bitmap) {
        val old = map.remove(index)
        if (old != null) bytes -= old.allocationByteCount
        map[index] = bitmap
        bytes += bitmap.allocationByteCount
        // 至少保留当前刚放入的这一页；其余按最久未用逐出，直到回到预算内。
        while (bytes > maxBytes && map.size > 1) {
            val eldest = map.entries.iterator().next()
            bytes -= eldest.value.allocationByteCount
            map.remove(eldest.key)
        }
    }

    /** 页面离开组合后清空强引用；不主动 recycle，避免与最后一帧绘制竞争。 */
    @Synchronized
    fun clear() {
        map.clear()
        bytes = 0L
    }
}
