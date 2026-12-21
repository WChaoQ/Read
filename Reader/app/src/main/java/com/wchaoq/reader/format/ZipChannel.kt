package com.wchaoq.reader.format

import java.io.Closeable
import java.io.EOFException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.zip.Inflater
import java.util.zip.CRC32
import java.util.Locale

/**
 * 极简 ZIP 随机读取器：直接在 FileChannel 上解析 central directory，
 * 按需读取单个 entry（支持 STORED / DEFLATE）。
 * 配合 SAF 的 ParcelFileDescriptor 使用，可以对源文件零拷贝随机访问。
 */
class ZipChannel(private val channel: FileChannel) : Closeable {

    data class Entry(
        val name: String,
        val method: Int,
        val compressedSize: Long,
        val size: Long,
        val crc32: Long,
        val headerOffset: Long,
    )

    private val entries = LinkedHashMap<String, Entry>()
    private val lowerCaseNames = HashMap<String, String>()
    @Volatile private var closed = false

    private companion object {
        // EPUB 是不可信输入。限制目录与单条目分配，避免畸形 ZIP / 压缩炸弹耗尽应用内存。
        const val MAX_CENTRAL_DIRECTORY_BYTES = 16 * 1024 * 1024
        const val MAX_ENTRIES = 100_000
        const val MAX_COMPRESSED_ENTRY_BYTES = 64L * 1024 * 1024
        const val MAX_UNCOMPRESSED_ENTRY_BYTES = 96L * 1024 * 1024
    }

    val names: Set<String> get() = entries.keys

    /** O(1) fallback for EPUB archives whose href casing differs from ZIP entry names. */
    fun findNameIgnoreCase(name: String): String? =
        if (closed) null else lowerCaseNames[name.lowercase(Locale.ROOT)]

    /** 返回条目声明的解压大小，供图片等资源在分配内存前执行更严格的专用上限。 */
    fun entrySize(name: String): Long? = if (closed) null else entries[name]?.size

    fun entryCompressedSize(name: String): Long? = if (closed) null else entries[name]?.compressedSize

    init {
        parseCentralDirectory()
    }

    private fun parseCentralDirectory() {
        val fileSize = channel.size()
        val window = minOf(fileSize, 66_000L).toInt()
        val tail = ByteBuffer.allocate(window)
        var read = 0
        while (read < window) {
            val n = channel.read(ByteBuffer.wrap(tail.array(), read, window - read), fileSize - window + read)
            if (n <= 0) break
            read += n
        }
        if (read != window) throw EOFException("ZIP 文件尾部读取不完整")
        val buf = tail.array()
        // 从后向前找 End Of Central Directory
        var eocd = -1
        var i = window - 22
        while (i >= 0) {
            if (buf[i] == 0x50.toByte() && buf[i + 1] == 0x4B.toByte() && buf[i + 2] == 0x05.toByte() && buf[i + 3] == 0x06.toByte() &&
                i + 22 + u16(buf, i + 20) == window
            ) {
                eocd = i
                break
            }
            i--
        }
        if (eocd < 0) throw IllegalArgumentException("不是有效的 ZIP / EPUB 文件")

        val diskNumber = u16(buf, eocd + 4)
        val directoryDisk = u16(buf, eocd + 6)
        val entriesOnDisk = u16(buf, eocd + 8)
        val count = u16(buf, eocd + 10)
        val cdSizeLong = u32(buf, eocd + 12)
        val cdOffset = u32(buf, eocd + 16)
        val eocdOffset = fileSize - window + eocd
        if (diskNumber != 0 || directoryDisk != 0 || entriesOnDisk != count ||
            count == 0xFFFF || count > MAX_ENTRIES ||
            cdSizeLong > MAX_CENTRAL_DIRECTORY_BYTES ||
            cdOffset + cdSizeLong > eocdOffset
        ) {
            throw IllegalArgumentException("EPUB 目录过大或使用了暂不支持的 ZIP64 格式")
        }
        val cdSize = cdSizeLong.toInt()

        val cd = ByteBuffer.allocate(cdSize)
        var got = 0
        while (got < cdSize) {
            val n = channel.read(ByteBuffer.wrap(cd.array(), got, cdSize - got), cdOffset + got)
            if (n <= 0) break
            got += n
        }
        if (got != cdSize) throw EOFException("ZIP 中央目录读取不完整")
        val b = cd.array()
        var pos = 0
        repeat(count) {
            if (pos.toLong() + 46L > cdSize || u32(b, pos) != 0x02014B50L) {
                throw IllegalArgumentException("ZIP 中央目录条目损坏")
            }
            val method = u16(b, pos + 10)
            val compSize = u32(b, pos + 20)
            val size = u32(b, pos + 24)
            val crc32 = u32(b, pos + 16)
            val nameLen = u16(b, pos + 28)
            val extraLen = u16(b, pos + 30)
            val commentLen = u16(b, pos + 32)
            val localOffset = u32(b, pos + 42)
            val recordEnd = pos.toLong() + 46L + nameLen + extraLen + commentLen
            if (recordEnd > cdSize || localOffset + 30L > fileSize) {
                throw IllegalArgumentException("ZIP 中央目录条目越界")
            }
            val name = String(b, pos + 46, nameLen, Charsets.UTF_8)
            if (name.isBlank() || entries.containsKey(name)) {
                throw IllegalArgumentException("ZIP 条目名称为空或重复")
            }
            entries[name] = Entry(name, method, compSize, size, crc32, localOffset)
            lowerCaseNames.putIfAbsent(name.lowercase(Locale.ROOT), name)
            pos = recordEnd.toInt()
        }
        if (pos != cdSize) throw IllegalArgumentException("ZIP 中央目录长度与条目数量不一致")
    }

    /**
     * 只取条目的前 [max] 字节。DEFLATE 边读边喂、输出一满就停，
     * 既不用解压出整章，也不用分配与整章等大的数组。
     * 典型场景：导入时为几百个 spine 章节读取 <title>，旧实现会把每一章都完整解压一遍。
     */
    fun readPrefix(name: String, max: Int): ByteArray? = runCatching {
        if (closed) return null
        val entry = entries[name] ?: return null
        if (max <= 0) return ByteArray(0)
        val header = ByteArray(30)
        readFully(header, entry.headerOffset)
        if (u32(header, 0) != 0x04034B50L || u16(header, 8) != entry.method) return null
        val dataOffset = entry.headerOffset + 30 + u16(header, 26) + u16(header, 28)
        if (!hasValidDataRange(entry, dataOffset)) return null
        val want = minOf(max.toLong(), entry.size).toInt().coerceAtLeast(0)
        if (want == 0) return ByteArray(0)
        when (entry.method) {
            0 -> {
                val out = ByteArray(want)
                readFully(out, dataOffset, want)
                return out
            }
            8 -> return inflatePrefix(entry, dataOffset, want)
            else -> return null
        }
    }.getOrNull()

    /** 分块喂入压缩数据，输出缓冲到 [want] 字节即结束，Inflater 的 native 缓冲在 finally 中释放。 */
    private fun inflatePrefix(entry: Entry, dataOffset: Long, want: Int): ByteArray {
        val out = ByteArray(want)
        val inflater = Inflater(true)
        try {
            val input = ByteArray(8 * 1024)
            var written = 0
            var fed = 0L
            var stall = 0
            while (written < want && !inflater.finished()) {
                if (inflater.needsInput()) {
                    if (fed >= entry.compressedSize) break
                    val chunk = minOf(input.size.toLong(), entry.compressedSize - fed).toInt()
                    readFully(input, dataOffset + fed, chunk)
                    fed += chunk
                    inflater.setInput(input, 0, chunk)
                }
                val n = inflater.inflate(out, written, want - written)
                if (n > 0) {
                    written += n
                    stall = 0
                } else if (inflater.finished() || inflater.needsDictionary() ||
                    (inflater.needsInput() && fed >= entry.compressedSize) || ++stall > 4
                ) {
                    break
                }
            }
            return if (written == want) out else out.copyOf(written)
        } finally {
            inflater.end()
        }
    }

    /** 读取单个条目并解压；任何损坏（数据不完整/解压失败）一律返回 null，不向上抛异常。 */
    fun read(name: String): ByteArray? = if (closed) null else runCatching { readInternal(name) }.getOrNull()

    private fun readInternal(name: String): ByteArray? {
        val entry = entries[name] ?: return null
        if (entry.compressedSize !in 0..MAX_COMPRESSED_ENTRY_BYTES ||
            entry.size !in 0..MAX_UNCOMPRESSED_ENTRY_BYTES
        ) return null
        val header = ByteArray(30)
        readFully(header, entry.headerOffset)
        if (u32(header, 0) != 0x04034B50L) return null
        val nameLen = u16(header, 26)
        val extraLen = u16(header, 28)
        val dataOffset = entry.headerOffset + 30 + nameLen + extraLen
        if (u16(header, 8) != entry.method || !hasValidDataRange(entry, dataOffset)) return null

        return when (entry.method) {
            0 -> {
                if (entry.size != entry.compressedSize) return null
                ByteArray(entry.size.toInt()).also {
                    readFully(it, dataOffset)
                    if (!hasValidCrc(it, entry.crc32)) return null
                }
            }
            // DEFLATE 直接从 FileChannel 分块喂给 Inflater，避免同时驻留整份压缩数据与解压数据。
            8 -> inflateFromChannel(entry, dataOffset)
            else -> null
        }
    }

    private fun inflateFromChannel(entry: Entry, dataOffset: Long): ByteArray? {
        if (entry.size !in 0..MAX_UNCOMPRESSED_ENTRY_BYTES) return null
        if (entry.size == 0L) return ByteArray(0).takeIf { entry.crc32 == 0L }
        return runCatching {
            val inflater = Inflater(true)
            try {
                val output = ByteArray(entry.size.toInt())
                val input = ByteArray(32 * 1024)
                var fed = 0L
                var written = 0
                var stalled = 0
                while (!inflater.finished() && written < output.size) {
                    if (inflater.needsInput()) {
                        if (fed >= entry.compressedSize) break
                        val chunk = minOf(input.size.toLong(), entry.compressedSize - fed).toInt()
                        readFully(input, dataOffset + fed, chunk)
                        fed += chunk
                        inflater.setInput(input, 0, chunk)
                    }
                    val count = inflater.inflate(output, written, output.size - written)
                    if (count > 0) {
                        written += count
                        stalled = 0
                    } else if (inflater.finished() || inflater.needsDictionary() ||
                        (inflater.needsInput() && fed >= entry.compressedSize) || ++stalled > 4
                    ) {
                        break
                    }
                }
                // 不接受与中央目录声明长度不一致的条目，避免把截断/伪造内容交给解析器。
                if (written == output.size && inflater.finished() && hasValidCrc(output, entry.crc32)) output else null
            } finally {
                inflater.end()
            }
        }.getOrNull()
    }

    /** The compressed payload must remain wholly inside the source file. */
    private fun hasValidDataRange(entry: Entry, dataOffset: Long): Boolean {
        val fileSize = channel.size()
        return dataOffset >= 0L && entry.compressedSize >= 0L &&
            dataOffset <= fileSize && entry.compressedSize <= fileSize - dataOffset
    }

    private fun hasValidCrc(bytes: ByteArray, expected: Long): Boolean {
        val crc = CRC32()
        crc.update(bytes)
        return crc.value == expected
    }

    private fun readFully(dst: ByteArray, position: Long, length: Int = dst.size) {
        var offset = 0
        while (offset < length) {
            val n = channel.read(ByteBuffer.wrap(dst, offset, length - offset), position + offset)
            if (n <= 0) throw EOFException("ZIP 数据不完整")
            offset += n
        }
    }

    private fun u16(b: ByteArray, off: Int): Int = (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)
    private fun u32(b: ByteArray, off: Int): Long = (u16(b, off).toLong() and 0xFFFF) or ((u16(b, off + 2).toLong() and 0xFFFF) shl 16)

    override fun close() {
        if (closed) return
        closed = true
        runCatching { channel.close() }
    }
}
