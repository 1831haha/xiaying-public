package com.movieshell.data.download

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class CoverSaverTest {
    @Test
    fun fileNameFromUrlKeepsImageNameAndAddsTimestamp() {
        val name = CoverSaver.fileNameFromUrl("https://example.com/poster/abc.jpg?size=large")
        assertTrue(name.startsWith("abc_"))
        assertTrue(name.endsWith(".jpg"))
    }

    @Test
    fun fileNameFromUrlFallsBackForBlankOrBadName() {
        val name = CoverSaver.fileNameFromUrl("https://example.com/")
        assertTrue(name.startsWith("cover_"))
        assertTrue(name.endsWith(".jpg"))
    }

    @Test
    fun fileNameFromUrlStripsTraversalAndUnknownExt() {
        val name = CoverSaver.fileNameFromUrl("https://example.com/../evil.png")
        assertTrue(!name.contains(".."))
        assertTrue(name.endsWith(".png"))
        val noExt = CoverSaver.fileNameFromUrl("https://example.com/pic")
        assertTrue(noExt.endsWith(".jpg"))
    }

    @Test
    fun mimeFromFileNameMapsKnownTypes() {
        assertEquals("image/png", CoverSaver.mimeFromFileName("a.png"))
        assertEquals("image/webp", CoverSaver.mimeFromFileName("a.webp"))
        assertEquals("image/gif", CoverSaver.mimeFromFileName("a.gif"))
        assertEquals("image/jpeg", CoverSaver.mimeFromFileName("a.bmp"))
    }

    @Test
    fun refererForReturnsOrigin() {
        // v1.5.11 fix1：Referer 用封面 URL 自身的 origin（防盗链）。
        assertEquals("https://example.com/", CoverSaver.refererFor("https://example.com/poster/abc.jpg?x=1"))
        assertEquals("http://example.com:8080/", CoverSaver.refererFor("http://example.com:8080/a.png"))
        assertEquals("https://example.com/", CoverSaver.refererFor("HTTPS://EXAMPLE.COM/a.jpg"))
    }

    @Test
    fun refererForRejectsNonHttp() {
        assertNull(CoverSaver.refererFor("file:///sdcard/a.jpg"))
        assertNull(CoverSaver.refererFor("content://media/a.jpg"))
        assertNull(CoverSaver.refererFor("not a url"))
        assertNull(CoverSaver.refererFor(""))
    }

    @Test
    fun readCappedBytesReadsWithinLimit() {
        // v1.5.11 fix1（TA P2-4）：限量流式读，限内完整读出。
        val data = "hello".toByteArray()
        assertArrayEquals(data, CoverSaver.readCappedBytes(ByteArrayInputStream(data), 10))
    }

    @Test
    fun readCappedBytesAllowsExactlyMax() {
        val data = ByteArray(10) { 1 }
        assertEquals(10, CoverSaver.readCappedBytes(ByteArrayInputStream(data), 10).size)
    }

    @Test(expected = IllegalStateException::class)
    fun readCappedBytesRejectsOverLimit() {
        val data = ByteArray(11) { 1 }
        CoverSaver.readCappedBytes(ByteArrayInputStream(data), 10)
    }

    @Test(expected = IllegalStateException::class)
    fun readCappedBytesRejectsOverLimitAcrossChunks() {
        // 分两次读才超限：已读部分不回吐，直接抛（调用方整段作废）。
        val data = ByteArray(11) { 1 }
        val slow = object : ByteArrayInputStream(data) {
            private var first = true
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (first) {
                    first = false
                    return super.read(b, off, 5)
                }
                return super.read(b, off, len)
            }
        }
        CoverSaver.readCappedBytes(slow, 10)
    }
}
