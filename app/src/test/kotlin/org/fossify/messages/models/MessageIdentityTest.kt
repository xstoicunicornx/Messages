package org.fossify.messages.models

import android.provider.Telephony
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.PresentationTestFixtures.contact
import org.fossify.messages.PresentationTestFixtures.message
import org.fossify.messages.helpers.THREAD_KEY_MASK
import org.fossify.messages.helpers.THREAD_SENT_MESSAGE_ERROR
import org.fossify.messages.helpers.THREAD_SENT_MESSAGE_SENT
import org.fossify.messages.helpers.THREAD_TYPE_SHIFT
import org.fossify.messages.helpers.generateStableId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MessageIdentityTest {
    private val alice = contact("Alice", "+15550100001", id = 1)
    private val bob = contact("Bob", "+15550100002", id = 2)

    @Test
    fun `sender is matched by phone number regardless of formatting`() {
        val message = message(
            1,
            date = 0,
            participants = arrayListOf(alice, bob),
            senderPhoneNumber = "+1 (555) 010-0002"
        )
        assertEquals("Bob", message.getSender()?.name)
    }

    @Test
    fun `sender falls back to the sender name when the number is unknown`() {
        val message = message(1, date = 0, participants = arrayListOf(alice, bob), senderName = "Bob")
        assertEquals("Bob", message.getSender()?.name)
    }

    @Test
    fun `sender falls back to the first participant`() {
        val message = message(
            1,
            date = 0,
            participants = arrayListOf(alice, bob),
            senderPhoneNumber = "+15550109999",
            senderName = "Carol"
        )
        assertEquals("Alice", message.getSender()?.name)
        assertNull(message(2, date = 0, participants = arrayListOf()).getSender())
    }

    @Test
    fun `SMS and MMS with the same provider id get different stable ids`() {
        assertNotEquals(
            message(42, date = 0, isMMS = false).getStableId(),
            message(42, date = 0, isMMS = true).getStableId()
        )
    }

    @Test
    fun `stable id does not change when a message is edited`() {
        val original = message(42, date = 0, body = "draft")
        assertEquals(original.getStableId(), original.copy(body = "final", date = 100).getStableId())
    }

    @Test
    fun `stable ids of status rows do not collide with each other`() {
        assertNotEquals(
            generateStableId(THREAD_SENT_MESSAGE_SENT, 42),
            generateStableId(THREAD_SENT_MESSAGE_ERROR, 42)
        )
        assertNotEquals(
            message(42, date = 0, type = Telephony.Sms.MESSAGE_TYPE_SENT).getStableId(),
            generateStableId(THREAD_SENT_MESSAGE_SENT, 42)
        )
    }

    @Test
    fun `stable id keeps the key bits and drops overflowing ones`() {
        val id = generateStableId(THREAD_SENT_MESSAGE_SENT, -1L)
        assertEquals(THREAD_KEY_MASK, id and THREAD_KEY_MASK)
        assertEquals(THREAD_SENT_MESSAGE_SENT.toLong(), id ushr THREAD_TYPE_SHIFT)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `stable id rejects view types that do not fit in the type bits`() {
        generateStableId(8, 1)
    }

    @Test
    fun `selection keys differ for ids that only differ in the upper bits`() {
        val low = message(1, date = 0).getSelectionKey()
        val high = message(1L + (1L shl 40), date = 0).getSelectionKey()
        assertNotEquals(low, high)
    }

    @Test
    fun `an sms and an mms with the same id are different items`() {
        val sms = message(5, date = 0)
        val mms = message(5, date = 0, isMMS = true)
        assertNotEquals(sms.getSelectionKey(), mms.getSelectionKey())
        assertFalse(Message.areItemsTheSame(sms, mms))
        assertTrue(Message.areItemsTheSame(sms, message(5, date = 1)))
    }
}
