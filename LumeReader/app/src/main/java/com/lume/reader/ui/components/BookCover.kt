package com.lume.reader.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lume.reader.data.Book
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

val coverPalettes: List<List<Color>> = listOf(
    listOf(Color(0xFF5B52D6), Color(0xFF9C8BF2)),
    listOf(Color(0xFF257466), Color(0xFF6EC7A9)),
    listOf(Color(0xFFB0552F), Color(0xFFE9A97B)),
    listOf(Color(0xFFA32E5E), Color(0xFFE28AAE)),
    listOf(Color(0xFF2F608E), Color(0xFF7FAAD0)),
    listOf(Color(0xFF6B4E32), Color(0xFFC4A484)),
)

fun paletteFor(book: Book): List<Color> = coverPalettes[book.accentIndex.mod(coverPalettes.size)]

/**
 * 书籍封面。有真实封面图（EPUB 内嵌）时铺满显示；无图时用「实体书装帧」占位。
 *
 * 排版在任意尺寸下都一致：格式胶囊 / 斜向光泽 / 装饰短线 / 衬线书名 / 作者 /
 * 右下格式水印 / 左侧书脊高光，所有元素恒定存在，只按 titleSize 等比缩放，
 * 不再因为封面变小就删掉装饰线或作者——网格、列表、继续阅读卡里的封面观感统一。
 */
@Composable
fun BookCover(
    book: Book,
    modifier: Modifier = Modifier,
    corner: Dp = 14.dp,
    titleSize: Int = 13,
) {
    val coverFile = remember(book.coverFile) {
        book.coverFile?.let { File(it) }?.takeIf { it.exists() && it.length() > 0 }
    }
    val colors = remember(book.accentIndex) { paletteFor(book) }
    val brush = remember(colors) { Brush.linearGradient(colors) }

    Box(
        modifier
            .clip(RoundedCornerShape(corner))
            .background(brush)
    ) {
        if (coverFile != null) {
            // 轻量按需解码封面（RGB_565 减半内存）；带小容量缓存，
            // 书架来回滚动时同一张封面不再反复解码，也不会「先空白后出现」闪一下。
            val path = coverFile.absolutePath
            // 同一路径的封面只解码一次：缓存命中时 produceState 直接从初值开始，
            // 不再为每个书架卡片各起一个 IO 协程重复检查/解码。
            val bitmap by produceState<Bitmap?>(initialValue = CoverCache.get(path), path) {
                if (value == null) {
                    val decoded = withContext(Dispatchers.IO) {
                        runCatching { decodeSampled(path) }.getOrNull()
                    }
                    if (decoded != null) CoverCache.put(path, decoded)
                    value = decoded
                }
            }
            val bmp = bitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = book.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                // 顶部轻微压暗，让格式胶囊在任何封面图上都清晰
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.26f),
                                0.28f to Color.Transparent,
                            )
                        )
                )
                CoverFormatTag(book, titleSize)
            } else {
                PlaceholderCover(book, titleSize)
            }
        } else {
            PlaceholderCover(book, titleSize)
        }

        // 书脊：左侧装订处的立体阴影 + 一条竖向高光，模拟实体书翻口
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to Color.Black.copy(alpha = 0.26f),
                        0.045f to Color.Transparent,
                        0.93f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.12f),
                    )
                )
        )
        Box(
            Modifier
                .align(Alignment.TopStart)
                .fillMaxHeight()
                .width(1.dp)
                .background(Color.White.copy(alpha = 0.18f))
        )
    }
}

/** 无封面图时的装帧式占位：所有元素恒定存在，仅按 titleSize 等比缩放。 */
@Composable
private fun BoxScope.PlaceholderCover(book: Book, titleSize: Int) {
    // 以 13sp 为基准得到统一缩放系数（收紧下限，避免小封面元素过小 / 过大）
    val scale = (titleSize / 13f).coerceIn(0.62f, 1.35f)

    // 斜向光泽：一层柔光渐变，让纯色渐变有纸面质感
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    0f to Color.White.copy(alpha = 0.13f),
                    0.45f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.08f),
                )
            )
    )

    // 格式水印：超大的格式缩写压在右下角，只露出一部分，营造设计感
    Text(
        text = book.type.name,
        color = Color.White.copy(alpha = 0.09f),
        fontSize = (titleSize * 3f).sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-1f * scale).sp,
        maxLines = 1,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 2.dp, bottom = (18f * scale).dp),
    )

    CoverFormatTag(book, titleSize)

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = (11f * scale).dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .width((26f * scale).dp)
                .height((2f * scale).coerceAtLeast(1f).dp)
                .background(Color.White.copy(alpha = 0.6f))
        )
        Spacer(Modifier.height((10f * scale).dp))
        Text(
            text = book.title,
            color = Color.White,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.SemiBold,
            fontSize = titleSize.sp,
            lineHeight = (titleSize * 1.3f).sp,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        val author = book.author?.takeIf { it.isNotBlank() }
        if (author != null) {
            Spacer(Modifier.height((8f * scale).dp))
            Text(
                text = author,
                color = Color.White.copy(alpha = 0.74f),
                fontSize = ((titleSize - 3f) * scale).coerceAtLeast(6f).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = (6f * scale).dp),
            )
        }
    }
}

/** 左上角格式胶囊：半透明底 + 短格式名，随封面尺寸等比缩放，退到圆角弧线内侧。 */
@Composable
private fun BoxScope.CoverFormatTag(book: Book, titleSize: Int) {
    val scale = (titleSize / 13f).coerceIn(0.62f, 1.35f)
    Box(
        Modifier
            .align(Alignment.TopStart)
            .padding(
                start = (12f * scale).dp,
                top = (11f * scale).dp,
            )
            .clip(RoundedCornerShape((6f * scale).dp))
            .background(Color.White.copy(alpha = 0.20f))
            .padding(horizontal = (7f * scale).dp, vertical = (3f * scale).dp),
    ) {
        Text(
            text = book.type.name,
            color = Color.White,
            fontSize = (9f * scale).coerceAtLeast(6f).sp,
            letterSpacing = (1f * scale).sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** 书架封面最长边上限（px）：卡片最大约 200dp，2 倍密度下 480px 已足够清晰。 */
private const val COVER_MAX_EDGE = 480

/**
 * 按显示尺寸采样解码。EPUB 内嵌封面常是 1500~2500px 的原图，若整张解码，
 * 一张 RGB_565 就占十几 MB；先读边界算 inSampleSize，只保留卡片用得到的像素。
 */
private fun decodeSampled(path: String): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    val longEdge = maxOf(bounds.outWidth, bounds.outHeight)
    var sample = 1
    if (longEdge > 0) {
        while (longEdge / sample > COVER_MAX_EDGE) sample *= 2
    }
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.RGB_565
    }
    return BitmapFactory.decodeFile(path, opts)
}

/**
 * 封面位图 LRU 缓存。书库滚动时同一张封面会反复进出组合，
 * 缓存后不再重复解码（省 IO 与 CPU），也不会出现「先空白后出现」的闪烁。
 * 以字节预算淘汰，避免固定张数在大封面下占用过多内存。
 */
private object CoverCache {
    private val cache = LinkedHashMap<String, Bitmap>(12, 0.75f, true)
    private var bytes = 0L
    private val maxBytes = 12L * 1024 * 1024

    @Synchronized
    fun get(path: String): Bitmap? = cache[path]

    @Synchronized
    fun put(path: String, bitmap: Bitmap) {
        val old = cache.remove(path)
        if (old != null) bytes -= old.allocationByteCount
        cache[path] = bitmap
        bytes += bitmap.allocationByteCount
        while (bytes > maxBytes && cache.size > 1) {
            val eldest = cache.entries.iterator().next()
            val size = eldest.value.allocationByteCount
            cache.remove(eldest.key)
            bytes -= size
        }
    }
}
