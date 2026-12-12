package com.lume.reader.format

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.Closeable
import java.io.File
import kotlin.math.roundToInt

/**
 * PdfRenderer 封装。PdfRenderer 同一时刻只允许打开一页，这里统一加锁串行访问。
 */
class PdfBook private constructor(
    private val pfd: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
) : Closeable {

    private val lock = Any()
    private val sizes = HashMap<Int, Pair<Int, Int>>()
    @Volatile
    private var released = false

    val pageCount: Int
        get() = runCatching { renderer.pageCount }.getOrDefault(0)

    fun pageSize(index: Int): Pair<Int, Int> {
        sizes[index]?.let { return it }
        synchronized(lock) {
            if (released) return 1 to 1
            return runCatching {
                renderer.openPage(index).use { page ->
                    val size = page.width to page.height
                    sizes[index] = size
                    size
                }
            }.getOrDefault(1 to 1)
        }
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
                    var width = targetWidth
                    var height = (width * page.height.toFloat() / page.width.toFloat()).roundToInt()
                    // 极高页面：按总像素上限等比缩小渲染宽度（显示时按位图真实比例复原，不会裁剪）
                    if (height > MAX_BITMAP_DIM) {
                        width = (width.toLong() * MAX_BITMAP_DIM / height).toInt().coerceAtLeast(64)
                        height = (width * page.height.toFloat() / page.width.toFloat()).roundToInt()
                            .coerceAtMost(MAX_BITMAP_DIM)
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
            runCatching { renderer.close() }
            runCatching { pfd.close() }
        }
    }

    companion object {
        /** 位图单边像素上限：ARGB_8888 下约 32MB/页，防止超高页面内存失控。 */
        private const val MAX_BITMAP_DIM = 8192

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
