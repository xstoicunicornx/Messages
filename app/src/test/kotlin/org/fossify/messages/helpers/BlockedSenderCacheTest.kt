package org.fossify.messages.helpers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockedSenderCacheTest {
    private val blocked = setOf("+15550001111", "+15550002222")

    @Test
    fun `cache reports the lookup result for each sender`() {
        val cache = BlockedSenderCache { it in blocked }
        assertTrue(cache.isBlocked("+15550001111"))
        assertFalse(cache.isBlocked("+15559999999"))
    }

    @Test
    fun `cache looks up each sender only once, including unblocked ones`() {
        val lookups = mutableListOf<String>()
        val cache = BlockedSenderCache {
            lookups += it
            it in blocked
        }
        repeat(3) {
            cache.isBlocked("+15550001111")
            cache.isBlocked("+15559999999")
        }
        assertEquals(listOf("+15550001111", "+15559999999"), lookups)
    }

    @Test
    fun `cache keys on the exact sender string`() {
        val lookups = mutableListOf<String>()
        val cache = BlockedSenderCache {
            lookups += it
            it == "+15550001111"
        }
        assertTrue(cache.isBlocked("+15550001111"))
        assertFalse(cache.isBlocked("15550001111"))
        assertEquals(listOf("+15550001111", "15550001111"), lookups)
    }

    @Test
    fun `conversation with no participants is hidden`() {
        assertTrue(isConversationHidden(emptyList()) { false })
    }

    @Test
    fun `conversation with only unblocked participants is shown`() {
        assertFalse(isConversationHidden(listOf("+15559999999", "+15558888888")) { it in blocked })
    }

    @Test
    fun `group conversation is hidden when any one participant is blocked`() {
        assertTrue(isConversationHidden(listOf("+15559999999", "+15550002222")) { it in blocked })
    }
}
