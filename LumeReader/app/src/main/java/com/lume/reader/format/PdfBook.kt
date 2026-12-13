package com.lume.reader.format

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.Closeable
import java.io.File
import java.util.LinkedHashMap
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * PdfRenderer 封装。PdfRenderer 同一时刻只允许打开一页，这里统一加锁串行访问。
 */
class PdfBook private constructor(
    private val pfd: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
) : Closeable {

    private val lock = Any()
    // PdfRenderer 访问必须串行；尺寸表也在同一把锁内读写，并限制容量，避免翻完整本长 PDF 后无界增长。
    private val sizes = object : LinkedHashMap<Int, Pair<Int, Int>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Pair<Int, Int>>?): Boolean =
            size > MAX_CACHED_PAGE_SIZES
    }
    @Volatile
    private var released = false

    val pageCount: Int
        get() = synchronized(lock) {
            if (released) 0 else runCatching { renderer.pageCount }.getOrDefault(0)
        }

    fun pageSize(index: Int): Pair<Int, Int> = synchronized(lock) {
        if (released) return@synchronized (1 to 1)
        sizes[index]?.let { return@synchronized it }
        runCatching {
            renderer.openPage(index).use { page ->
                (page.width to page.height).also { sizes[index] = it }
            }
        }.getOrDefault(1 to 1)
    }

    /**
     * [cancelled] 在拿到 PdfRenderer 全局锁之后再次检查：快速滚动时，已经滑出屏幕的页
     * 会在队列里等待这把锁，等轮到自己时若已取消就立即放弃，不再 openPage / 创建大位图，
     * 省下可观的 CPU、内存抖动与电量。
     */
    fun render(index: Int, targetWidth: Int, cancelled: () -> Boolean = { false }): Bitmap? {
        if (targetWidth <= 0 || cancelled()) return null
        synchronized(lock) {
            if (released || cancelled()) return null
            return runCatching {
                renderer.openPage(index).use { page ->
                    if (page.width <= 0 || page.height <= 0) return@use null
                    var width = targetWidth.coerceIn(240, 2048)
                    val ratio = page.height.toDouble() / page.width.toDouble()
                    var height = (width * ratio).roundToInt().coerceAtLeast(1)
                    val pixels = width.toLong() * height.toLong()
                    // 同时限制单边尺寸和总像素数。仅限制高度会让高分辨率页面仍分配 30MB+ 位图。
                    if (pixels > MAX_BITMAP_PIXELS || maxOf(width, height) > MAX_BITMAP_DIM) {
                        val pixelScale = sqrt(MAX_BITMAP_PIXELS.toDouble() / pixels.toDouble())
                        val dimensionScale = MAX_BITMAP_DIM.toDouble() / maxOf(width, height)
                        val scale = min(1.0, min(pixelScale, dimensionScale))
                        width = (width * scale).roundToInt().coerceAtLeast(64)
                        height = (width * ratio).roundToInt().coerceAtLeast(1)
                    }
                    if (height > MAX_BITMAP_DIM || width.toLong() * height > MAX_BITMAP_PIXELS) {
                        return@use null
                    }
                    // 排队等锁期间可能已被取消：创建大位图前再确认一次，避免无谓分配
                    if (cancelled()) return@runCatching null
                    // PdfRenderer 只支持 ARGB_8888，其他配置会渲染成空白页
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    try {
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    } catch (t: Throwable) {
                        bitmap.recycle()
                        throw t
                    }
                    // 渲染刚结束时若页面已离屏，回收这张从未交给 UI 的位图，不污染缓存
                    if (cancelled()) {
                        bitmap.recycle()
                        null
                    } else bitmap
                }
            }.getOrNull()
        }
    }

    override fun close() {
        synchronized(lock) {
            if (released) return
            released = true
            sizes.clear()
            runCatching { renderer.close() }
            runCatching { pfd.close() }
        }
    }

    companion object {
        /** 单页最多 8MP（ARGB_8888 约 32MB），并限制单边尺寸，保护低内存设备。 */
        private const val MAX_BITMAP_DIM = 8192
        private const val MAX_BITMAP_PIXELS = 6_000_000L
        private const val MAX_CACHED_PAGE_SIZES = 128

        fun open(pfd: ParcelFileDescriptor): PdfBook = try {
            PdfBook(pfd, PdfRenderer(pfd))
        } catch (t: Throwable) {
            runCatching { pfd.close() }
            throw t
        }

        fun open(file: File): PdfBook = open(
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        )
    }
}
