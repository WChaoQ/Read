package com.wchaoq.reader.format

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class ZipChannelTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun buildZip(entries: Map<String, ByteArray>, stored: Set<String> = emptySet()): File {
        val file = File(tmp.root, "test.zip")
        ZipOutputStream(FileOutputStream(file)).use { out ->
            for ((name, data) in entries) {
                val entry = ZipEntry(name).apply {
                    if (name in stored) {
                        method = ZipEntry.STORED
                        size = data.size.toLong()
                        crc = java.util.zip.CRC32().apply { update(data) }.value
                    }
                }
                out.putNextEntry(entry)
                out.write(data)
                out.closeEntry()
            }
        }
        return file
    }

    @Test
    fun `reads every entry identically to ZipFile`() {
        val entries = linkedMapOf(
            "mimetype" to "application/epub+zip".toByteArray(),
            "OEBPS/content.opf" to "<?xml version='1.0'?><package/>".toByteArray(),
            "OEBPS/text/ch1.xhtml" to ("<html><body>" + "第一章 内容".repeat(500) + "</body></html>").toByteArray(),
            "OEBPS/images/pic.png" to ByteArray(300_000) { (it % 251).toByte() },
            "OEBPS/中文 目录.xhtml" to "中文文件名内容".toByteArray(),
        )
        for (i in 0 until 40) entries["OEBPS/text/ch$i.xhtml"] = ("chapter $i ".repeat((i + 1) * 10)).toByteArray()
        val file = buildZip(entries, stored = setOf("mimetype"))

        ZipChannel(java.nio.channels.FileChannel.open(file.toPath(), java.nio.file.StandardOpenOption.READ)).use { zc ->
            ZipFile(file).use { zf ->
                var checked = 0
                for (e in zf.entries()) {
                    val expected = zf.getInputStream(e).readBytes()
                    assertArrayEquals("entry ${e.name}", expected, zc.read(e.name))
                    assertEquals(e.size, zc.entrySize(e.name))
                    assertEquals(e.compressedSize, zc.entryCompressedSize(e.name))
                    checked++
                }
                assertTrue(checked >= entries.size)
            }
        }
    }

    @Test
    fun `case insensitive lookup uses indexed entry names`() {
        val file = buildZip(linkedMapOf("OEBPS/Images/Cover.PNG" to byteArrayOf(1, 2, 3)))
        ZipChannel(java.nio.channels.FileChannel.open(file.toPath(), java.nio.file.StandardOpenOption.READ)).use { zc ->
            assertEquals("OEBPS/Images/Cover.PNG", zc.findNameIgnoreCase("oebps/images/cover.png"))
            assertNull(zc.findNameIgnoreCase("oebps/images/missing.png"))
        }
    }

    @Test
    fun `missing entry returns null`() {
        val file = buildZip(linkedMapOf("a.txt" to "hello".toByteArray()))
        ZipChannel(java.nio.channels.FileChannel.open(file.toPath(), java.nio.file.StandardOpenOption.READ)).use { zc ->
            assertEquals("hello", zc.read("a.txt")!!.decodeToString())
            assertNull(zc.read("nope.txt"))
        }
    }

    @Test
    fun `invalid zip throws`() {
        val file = File(tmp.root, "bad.zip")
        file.writeBytes(ByteArray(4096) { (it % 7).toByte() })
        try {
            ZipChannel(java.nio.channels.FileChannel.open(file.toPath(), java.nio.file.StandardOpenOption.READ))
            error("should throw")
        } catch (e: Exception) {
            assertTrue(e is IllegalArgumentException)
        }
    }

    @Test
    fun `large deflated entry round-trips without extra copy`() {
        // 构造一个跨多个输入块的大条目，验证流式解压的完整性与重复读取稳定性。
        val payload = ByteArray(512 * 1024) { (it % 251).toByte() }
        val file = buildZip(linkedMapOf("OEBPS/big.xhtml" to payload))
        ZipChannel(java.nio.channels.FileChannel.open(file.toPath(), java.nio.file.StandardOpenOption.READ)).use { zc ->
            assertArrayEquals(payload, zc.read("OEBPS/big.xhtml"))
            // 重复读取结果一致（缓存与解压路径都稳定）
            assertArrayEquals(payload, zc.read("OEBPS/big.xhtml"))
        }
    }

    @Test
    fun `stored entry of arbitrary size is exact`() {
        val payload = ByteArray(131_073) { (it % 97).toByte() }
        val file = buildZip(linkedMapOf("raw.bin" to payload), stored = setOf("raw.bin"))
        ZipChannel(java.nio.channels.FileChannel.open(file.toPath(), java.nio.file.StandardOpenOption.READ)).use { zc ->
            assertArrayEquals(payload, zc.read("raw.bin"))
        }
    }

    @Test
    fun `readPrefix returns only leading bytes of a large deflated entry`() {
        val payload = ByteArray(400_000) { (it % 251).toByte() }
        val file = buildZip(linkedMapOf("OEBPS/ch1.xhtml" to payload))
        ZipChannel(java.nio.channels.FileChannel.open(file.toPath(), java.nio.file.StandardOpenOption.READ)).use { zc ->
            val head = zc.readPrefix("OEBPS/ch1.xhtml", 1024)!!
            assertEquals(1024, head.size)
            assertArrayEquals(payload.copyOf(1024), head)
            // 前缀读取不污染后续全量读取
            assertArrayEquals(payload, zc.read("OEBPS/ch1.xhtml"))
        }
    }

    @Test
    fun `readPrefix handles stored entries short entries and misses`() {
        val payload = "hello world".toByteArray()
        val file = buildZip(linkedMapOf("raw.bin" to payload), stored = setOf("raw.bin"))
        ZipChannel(java.nio.channels.FileChannel.open(file.toPath(), java.nio.file.StandardOpenOption.READ)).use { zc ->
            assertArrayEquals("hello".toByteArray(), zc.readPrefix("raw.bin", 5))
            assertArrayEquals(payload, zc.readPrefix("raw.bin", 9999))
            assertEquals(0, zc.readPrefix("raw.bin", 0)!!.size)
            assertNull(zc.readPrefix("missing", 10))
        }
    }

    @Test
    fun `rejects oversized central directory before allocating it`() {
        val file = buildZip(linkedMapOf("a.txt" to "small".toByteArray()))
        val bytes = file.readBytes()
        val eocd = bytes.size - 22
        // EOCD central-directory size = 16 MiB + 1.
        bytes[eocd + 12] = 0x01
        bytes[eocd + 13] = 0x00
        bytes[eocd + 14] = 0x00
        bytes[eocd + 15] = 0x01
        file.writeBytes(bytes)

        try {
            ZipChannel(java.nio.channels.FileChannel.open(file.toPath(), java.nio.file.StandardOpenOption.READ))
            error("oversized central directory must be rejected")
        } catch (error: IllegalArgumentException) {
            assertTrue(error.message.orEmpty().contains("过大"))
        }
    }

    @Test
    fun `rejects entries whose declared size exceeds the memory budget`() {
        val file = buildZip(linkedMapOf("large.bin" to "small".toByteArray()))
        val bytes = file.readBytes()
        val eocd = bytes.size - 22
        val cdOffset = (bytes[eocd + 16].toInt() and 0xFF) or
            ((bytes[eocd + 17].toInt() and 0xFF) shl 8) or
            ((bytes[eocd + 18].toInt() and 0xFF) shl 16) or
            ((bytes[eocd + 19].toInt() and 0xFF) shl 24)
        // Central directory uncompressed-size field = 96 MiB + 1.
        val declared = 96 * 1024 * 1024 + 1
        for (i in 0 until 4) bytes[cdOffset + 24 + i] = (declared ushr (8 * i)).toByte()
        file.writeBytes(bytes)

        ZipChannel(java.nio.channels.FileChannel.open(file.toPath(), java.nio.file.StandardOpenOption.READ)).use { zc ->
            assertNull(zc.read("large.bin"))
        }
    }

    @Test
    fun `rejects stored entry with corrupted payload CRC`() {
        val payload = "integrity-check-payload".toByteArray()
        val file = buildZip(linkedMapOf("raw.bin" to payload), stored = setOf("raw.bin"))
        val bytes = file.readBytes()
        val nameLength = (bytes[26].toInt() and 0xFF) or ((bytes[27].toInt() and 0xFF) shl 8)
        val extraLength = (bytes[28].toInt() and 0xFF) or ((bytes[29].toInt() and 0xFF) shl 8)
        val dataOffset = 30 + nameLength + extraLength
        bytes[dataOffset] = (bytes[dataOffset].toInt() xor 0x01).toByte()
        file.writeBytes(bytes)

        ZipChannel(java.nio.channels.FileChannel.open(file.toPath(), java.nio.file.StandardOpenOption.READ)).use { zc ->
            assertNull("CRC mismatch must not expose corrupted bytes", zc.read("raw.bin"))
        }
    }

    @Test
    fun `closed channel rejects subsequent reads safely`() {
        val file = buildZip(linkedMapOf("a.txt" to "hello".toByteArray()))
        val channel = ZipChannel(
            java.nio.channels.FileChannel.open(file.toPath(), java.nio.file.StandardOpenOption.READ)
        )
        channel.close()
        channel.close()
        assertNull(channel.read("a.txt"))
        assertNull(channel.readPrefix("a.txt", 3))
        assertNull(channel.entrySize("a.txt"))
        assertNull(channel.entryCompressedSize("a.txt"))
    }

}
