package org.fossify.messages.extensions

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.PresentationTestFixtures.message
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CollectionsTest {
    @Test
    fun `toSortedMessages orders messages oldest first`() {
        val messages = listOf(message(1, date = 300), message(2, date = 100), message(3, date = 200))
        assertEquals(listOf(2L, 3L, 1L), messages.toSortedMessages().map { it.id })
    }

    @Test
    fun `toSortedMessages keeps insertion order for messages with the same date`() {
        val messages = listOf(
            message(5, date = 100),
            message(1, date = 100, isMMS = true),
            message(3, date = 50),
            message(2, date = 100),
        )
        assertEquals(listOf(3L, 5L, 1L, 2L), messages.toSortedMessages().map { it.id })
    }

    @Test
    fun `toSortedMessages does not reorder the source collection`() {
        val messages = arrayListOf(message(1, date = 300), message(2, date = 100))
        messages.toSortedMessages()
        assertEquals(listOf(1L, 2L), messages.map { it.id })
    }

    @Test
    fun `filterNotInByKey drops items already present`() {
        val existing = listOf(message(1, date = 0), message(2, date = 0))
        val incoming = listOf(message(2, date = 0), message(3, date = 0))
        assertEquals(listOf(3L), incoming.filterNotInByKey(existing) { it.getStableId() }.map { it.id })
    }

    @Test
    fun `filterNotInByKey treats an SMS and an MMS with the same id as different messages`() {
        val existing = listOf(message(7, date = 0, isMMS = false))
        val incoming = listOf(message(7, date = 0, isMMS = true))
        assertEquals(1, incoming.filterNotInByKey(existing) { it.getStableId() }.size)
    }

    @Test
    fun `filterNotInByKey keeps everything when nothing exists yet`() {
        val incoming = listOf(message(1, date = 0), message(2, date = 0))
        assertEquals(listOf(1L, 2L), incoming.filterNotInByKey(emptyList()) { it.getStableId() }.map { it.id })
    }

    @Test
    fun `indexOfFirstOrNull returns null rather than -1 when nothing matches`() {
        val list = listOf(10, 20, 30)
        assertEquals(1, list.indexOfFirstOrNull { it == 20 })
        assertNull(list.indexOfFirstOrNull { it == 40 })
    }

    @Test
    fun `toContentValues keeps the type of each supported value`() {
        val values = mapOf<String, Any>(
            "string" to "text",
            "int" to 42,
            "long" to 1_700_000_000_000L,
            "boolean" to true,
            "double" to 1.5,
            "bytes" to byteArrayOf(1, 2, 3),
        ).toContentValues()

        assertEquals("text", values.getAsString("string"))
        assertEquals(42, values.get("int"))
        assertEquals(1_700_000_000_000L, values.get("long"))
        assertEquals(true, values.get("boolean"))
        assertEquals(1.5, values.get("double"))
        assertArrayEquals(byteArrayOf(1, 2, 3), values.getAsByteArray("bytes"))
    }

    @Test
    fun `toContentValues skips unsupported value types`() {
        val values = mapOf<String, Any>("list" to listOf(1), "name" to "a").toContentValues()
        assertFalse(values.containsKey("list"))
        assertEquals(1, values.size())
    }
}
