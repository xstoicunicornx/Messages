package org.fossify.messages.helpers

import org.fossify.commons.helpers.ExportResult
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream

class BlockedKeywordsExporterTest {
    private fun export(keywords: List<String>, outputStream: OutputStream?): ExportResult? {
        var result: ExportResult? = null
        BlockedKeywordsExporter.exportBlockedKeywords(ArrayList(keywords), outputStream) { result = it }
        return result
    }

    @Test
    fun `missing output stream reports failure`() {
        assertEquals(ExportResult.EXPORT_FAIL, export(listOf("spam"), null))
    }

    @Test
    fun `keywords are written comma separated in order`() {
        val out = ByteArrayOutputStream()
        assertEquals(ExportResult.EXPORT_OK, export(listOf("spam", "free gift", "lottery"), out))
        assertEquals("spam,free gift,lottery", out.toString(Charsets.UTF_8.name()))
    }

    @Test
    fun `output is utf8 encoded without a byte order mark`() {
        val out = ByteArrayOutputStream()
        export(listOf("приз", "中奖", "💰"), out)
        assertArrayEquals("приз,中奖,💰".toByteArray(Charsets.UTF_8), out.toByteArray())
    }

    @Test
    fun `stream is closed after export`() {
        var closed = false
        val out = object : ByteArrayOutputStream() {
            override fun close() {
                closed = true
                super.close()
            }
        }
        export(listOf("spam"), out)
        assertTrue(closed)
    }

    @Test
    fun `write failure reports failure instead of throwing`() {
        val failing = object : OutputStream() {
            override fun write(b: Int) = throw IOException("disk full")
            override fun write(b: ByteArray, off: Int, len: Int) = throw IOException("disk full")
        }
        assertEquals(ExportResult.EXPORT_FAIL, export(listOf("spam"), failing))
    }
}
