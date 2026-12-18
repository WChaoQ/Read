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

internal data class FlowEntry(
    val blocks: List<Block>,
    val slice: Slice,
    val key: Any,
    val kind: BlockKind,
)


@Composable
internal fun BlockView(
    block: Block,
    slice: Slice,
    style: ReaderStyle,
    pageHeightPx: Int,
    pageWidthPx: Int,
    imageLoader: (String, Int) -> Bitmap?,
    continuousMode: Boolean = false,
    /** Global coordinates are expensive during fling; attach only to the active seek target. */
    trackTextCoordinates: Boolean = false,
    onTextLayout: ((Int, Int, TextLayoutResult, LayoutCoordinates?) -> Unit)? = null,
) {
    val continuation = slice.start > 0
    val density = LocalDensity.current
    val textCoordinates = remember(slice.blockIndex, slice.start) { mutableStateOf<LayoutCoordinates?>(null) }
    val latestTextLayout = remember(slice.blockIndex, slice.start) { mutableStateOf<TextLayoutResult?>(null) }
    val reportTextCoordinates: (LayoutCoordinates) -> Unit = { coordinates ->
        textCoordinates.value = coordinates
        latestTextLayout.value?.let { onTextLayout?.invoke(slice.blockIndex, slice.start, it, coordinates) }
    }
    val reportTextLayout: (TextLayoutResult) -> Unit = { layout ->
        latestTextLayout.value = layout
        onTextLayout?.invoke(slice.blockIndex, slice.start, layout, textCoordinates.value)
    }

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
            // Both continuous scrolling and horizontal paging use the same image
            // sizing rule: preserve aspect ratio and cap height at 92% of the page.
            // This keeps the same EPUB image visually identical when switching modes.
            val fallbackHeight = Paginator.imageHeight(
                targetWidth.coerceAtLeast(1).toFloat(),
                pageHeightPx,
                block.imageRatio,
            )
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
                    modifier = Modifier.fillMaxWidth().then(if (trackTextCoordinates) Modifier.onGloballyPositioned { reportTextCoordinates(it) } else Modifier),
                    onTextLayout = { reportTextLayout(it) },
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
                    modifier = Modifier.weight(1f).then(if (trackTextCoordinates) Modifier.onGloballyPositioned { reportTextCoordinates(it) } else Modifier),
                    onTextLayout = { reportTextLayout(it) },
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
                    modifier = Modifier.weight(1f).then(if (trackTextCoordinates) Modifier.onGloballyPositioned { reportTextCoordinates(it) } else Modifier),
                    onTextLayout = { reportTextLayout(it) },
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
                    .padding(start = style.insetLeft(block), end = style.insetRight(block))
                    .then(if (trackTextCoordinates) Modifier.onGloballyPositioned { reportTextCoordinates(it) } else Modifier),
                onTextLayout = { reportTextLayout(it) },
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
