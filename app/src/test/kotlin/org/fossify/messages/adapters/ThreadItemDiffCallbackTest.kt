package org.fossify.messages.adapters

import org.fossify.messages.helpers.providerKey
import org.fossify.messages.models.ThreadItem.ThreadError
import org.fossify.messages.models.ThreadItem.ThreadSending
import org.fossify.messages.models.ThreadItem.ThreadSent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadItemDiffCallbackTest {
    private val callback = ThreadItemDiffCallback()

    @Test
    fun `status rows of an sms and an mms sharing an id are different items`() {
        assertFalse(callback.areItemsTheSame(ThreadError(42, "hi", isMMS = false), ThreadError(42, "hi", isMMS = true)))
        assertFalse(callback.areItemsTheSame(ThreadSending(42, isMMS = false), ThreadSending(42, isMMS = true)))
        assertFalse(
            callback.areItemsTheSame(
                ThreadSent(42, delivered = true, isMMS = false),
                ThreadSent(42, delivered = true, isMMS = true)
            )
        )
    }

    @Test
    fun `status rows of the same message are the same item`() {
        assertTrue(callback.areItemsTheSame(ThreadError(42, "a", isMMS = true), ThreadError(42, "b", isMMS = true)))
        assertTrue(callback.areItemsTheSame(ThreadSending(42, isMMS = false), ThreadSending(42, isMMS = false)))
        assertTrue(
            callback.areItemsTheSame(
                ThreadSent(42, delivered = false, isMMS = false),
                ThreadSent(42, delivered = true, isMMS = false)
            )
        )
    }

    @Test
    fun `provider keys keep sms and mms ids apart`() {
        assertNotEquals(providerKey(42, isMMS = false), providerKey(42, isMMS = true))
        assertNotEquals(providerKey(42, isMMS = true), providerKey(43, isMMS = false))
    }
}
