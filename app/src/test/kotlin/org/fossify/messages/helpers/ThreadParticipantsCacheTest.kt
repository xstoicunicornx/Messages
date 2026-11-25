package org.fossify.messages.helpers

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.commons.models.PhoneNumber
import org.fossify.messages.PresentationTestFixtures.contact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThreadParticipantsCacheTest {
    private val cache = ThreadParticipantsCache(maxSize = 2)
    private val alice = contact("Alice", "+15550100001")

    @Test
    fun `returns participants cached for the same recipients`() {
        cache.put(1, listOf("+15550100001"), arrayListOf(alice))
        assertEquals(listOf("Alice"), cache.get(1, listOf("+15550100001"))?.map { it.name })
    }

    @Test
    fun `recipient numbers are compared ignoring surrounding whitespace`() {
        cache.put(1, listOf(" +15550100001"), arrayListOf(alice))
        assertNotNull(cache.get(1, listOf("+15550100001 ")))
    }

    @Test
    fun `a change in recipients invalidates the entry`() {
        cache.put(1, listOf("+15550100001"), arrayListOf(alice))
        assertNull(cache.get(1, listOf("+15550100001", "+15550100002")))
        assertNull(cache.get(1, listOf("+15550100001")))
    }

    @Test
    fun `empty participant lists are not cached`() {
        cache.put(1, listOf("+15550100001"), arrayListOf())
        assertNull(cache.get(1, listOf("+15550100001")))
    }

    @Test
    fun `callers cannot mutate the cached participants`() {
        val participants = arrayListOf(alice)
        cache.put(1, listOf("+15550100001"), participants)
        participants.first().phoneNumbers.add(PhoneNumber("1", 0, "", "1"))

        val first = cache.get(1, listOf("+15550100001"))!!
        first.first().phoneNumbers.clear()
        first.clear()

        val second = cache.get(1, listOf("+15550100001"))!!
        assertEquals(listOf("+15550100001"), second.single().phoneNumbers.map { it.normalizedNumber })
    }

    @Test
    fun `least recently used threads are evicted first`() {
        cache.put(1, listOf("a"), arrayListOf(alice))
        cache.put(2, listOf("b"), arrayListOf(alice))
        cache.get(1, listOf("a"))
        cache.put(3, listOf("c"), arrayListOf(alice))

        assertNotNull(cache.get(1, listOf("a")))
        assertNull(cache.get(2, listOf("b")))
        assertNotNull(cache.get(3, listOf("c")))
    }

    @Test
    fun `remove and evictAll drop entries`() {
        cache.put(1, listOf("a"), arrayListOf(alice))
        cache.put(2, listOf("b"), arrayListOf(alice))
        cache.remove(1)
        assertNull(cache.get(1, listOf("a")))
        cache.evictAll()
        assertNull(cache.get(2, listOf("b")))
    }
}
