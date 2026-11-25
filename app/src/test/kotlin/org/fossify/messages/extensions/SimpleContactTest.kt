package org.fossify.messages.extensions

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.commons.models.SimpleContact
import org.fossify.messages.PresentationTestFixtures.contact
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SimpleContactTest {
    @Test
    fun `thread title joins participant names in order`() {
        val participants = arrayListOf(contact("Zoë", "1"), contact("Alice", "2"), contact("王小明", "3"))
        assertEquals("Zoë, Alice, 王小明", participants.getThreadTitle())
    }

    @Test
    fun `thread title of a single participant is just the name`() {
        assertEquals("+15550100001", arrayListOf(contact("+15550100001", "+15550100001")).getThreadTitle())
    }

    @Test
    fun `thread title of no participants is empty`() {
        assertEquals("", arrayListOf<SimpleContact>().getThreadTitle())
    }

    @Test
    fun `addresses include every number of every participant`() {
        val participants = arrayListOf(
            contact("Alice", "+15550100001", "+15550100002"),
            contact("Bob", "+15550100003"),
        )
        assertEquals(listOf("+15550100001", "+15550100002", "+15550100003"), participants.getAddresses())
    }
}
