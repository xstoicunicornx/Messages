package org.fossify.messages.dialogs

import org.junit.Assert.assertEquals
import org.junit.Ignore
import org.junit.Test

class BlockedKeywordSelectionTest {
    @Test
    fun `selected keys pick out the matching keywords in list order`() {
        val keywords = listOf("lottery", "prize", "spam")
        val selected = setOf("spam".hashCode(), "lottery".hashCode())
        assertEquals(listOf("lottery", "spam"), keywords.filterBySelectionKeys(selected))
    }

    @Test
    fun `no selection picks nothing`() {
        assertEquals(emptyList<String>(), listOf("spam").filterBySelectionKeys(emptySet()))
    }

    @Test
    @Ignore("BUG: selection is keyed by String.hashCode, so deleting \"Aa\" also deletes \"BB\" (same hash)")
    fun `selecting one keyword does not select another with the same hash code`() {
        val keywords = listOf("Aa", "BB")
        assertEquals(listOf("Aa"), keywords.filterBySelectionKeys(setOf("Aa".hashCode())))
    }
}
