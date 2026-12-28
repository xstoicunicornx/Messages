package org.fossify.messages.dialogs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class BlockedKeywordSelectionTest {
    private val selectionKeys = BlockedKeywordSelectionKeys()

    @Test
    fun `selected keys pick out the matching keywords in list order`() {
        val keywords = listOf("lottery", "prize", "spam")
        val selected = setOf(selectionKeys.keyOf("spam"), selectionKeys.keyOf("lottery"))
        assertEquals(listOf("lottery", "spam"), keywords.filterBySelectionKeys(selected, selectionKeys))
    }

    @Test
    fun `no selection picks nothing`() {
        assertEquals(emptyList<String>(), listOf("spam").filterBySelectionKeys(emptySet(), selectionKeys))
    }

    @Test
    fun `selecting one keyword does not select another with the same hash code`() {
        assertEquals("Aa".hashCode(), "BB".hashCode())
        val keywords = listOf("Aa", "BB")
        assertEquals(listOf("Aa"), keywords.filterBySelectionKeys(setOf(selectionKeys.keyOf("Aa")), selectionKeys))
    }

    @Test
    fun `a keyword keeps its key after other keywords are removed`() {
        val key = selectionKeys.keyOf("spam")
        selectionKeys.keyOf("lottery")
        assertEquals(listOf("spam"), listOf("spam").filterBySelectionKeys(setOf(key), selectionKeys))
        assertNotEquals(key, selectionKeys.keyOf("lottery"))
    }
}
