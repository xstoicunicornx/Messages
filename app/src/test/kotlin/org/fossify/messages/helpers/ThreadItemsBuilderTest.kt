package org.fossify.messages.helpers

import android.provider.Telephony
import org.fossify.messages.PresentationTestFixtures.message
import org.fossify.messages.models.Message
import org.fossify.messages.models.ThreadItem.ThreadDateTime
import org.fossify.messages.models.ThreadItem.ThreadError
import org.fossify.messages.models.ThreadItem.ThreadSending
import org.fossify.messages.models.ThreadItem.ThreadSent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadItemsBuilderTest {
    private val sims = mapOf(-1 to "?", 1 to "1", 2 to "2")

    private fun build(vararg messages: Message) = buildThreadItems(messages.toList(), sims).map {
        when (it) {
            is ThreadDateTime -> "date:${it.date}:${it.simID}"
            is ThreadError -> "error:${it.messageId}:${it.messageText}:${it.isMMS}"
            is ThreadSending -> "sending:${it.messageId}:${it.isMMS}"
            is ThreadSent -> "sent:${it.messageId}:${it.delivered}:${it.isMMS}"
            is Message -> "msg:${it.id}"
        }
    }

    @Test
    fun `empty thread has no items`() {
        assertTrue(build().isEmpty())
    }

    @Test
    fun `first message is preceded by a date separator with its SIM label`() {
        assertEquals(
            listOf("date:1000:2", "msg:1"),
            build(message(1, date = 1000, subscriptionId = 2))
        )
    }

    @Test
    fun `messages up to five minutes after the last separator share it`() {
        assertEquals(
            listOf("date:1000:1", "msg:1", "msg:2", "date:1301:1", "msg:3"),
            build(
                message(1, date = 1000),
                message(2, date = 1300),
                message(3, date = 1301),
            )
        )
    }

    @Test
    fun `separator gap is measured from the last separator, not the previous message`() {
        assertEquals(
            listOf("date:1000:1", "msg:1", "msg:2", "date:1480:1", "msg:3", "msg:4"),
            build(
                message(1, date = 1000),
                message(2, date = 1240),
                message(3, date = 1480),
                message(4, date = 1720),
            )
        )
    }

    @Test
    fun `switching between known SIMs adds a separator even within five minutes`() {
        assertEquals(
            listOf("date:1000:1", "msg:1", "date:1010:2", "msg:2", "msg:3"),
            build(
                message(1, date = 1000, subscriptionId = 1),
                message(2, date = 1010, subscriptionId = 2),
                message(3, date = 1020, subscriptionId = 2),
            )
        )
    }

    @Test
    fun `switching to or from an unknown SIM does not add a separator`() {
        assertEquals(
            listOf("date:1000:1", "msg:1", "msg:2", "msg:3"),
            build(
                message(1, date = 1000, subscriptionId = 1),
                message(2, date = 1010, subscriptionId = -1),
                message(3, date = 1020, subscriptionId = 2),
            )
        )
    }

    @Test
    fun `subscriptions without a SIM label show a question mark`() {
        assertEquals("date:1000:?", build(message(1, date = 1000, subscriptionId = 99)).first())
    }

    @Test
    fun `failed and outgoing messages are followed by their status items`() {
        assertEquals(
            listOf("date:1000:1", "msg:1", "error:1:body 1:false", "msg:2", "sending:2:false", "msg:3"),
            build(
                message(1, date = 1000, type = Telephony.Sms.MESSAGE_TYPE_FAILED),
                message(2, date = 1001, type = Telephony.Sms.MESSAGE_TYPE_OUTBOX),
                message(3, date = 1002),
            )
        )
    }

    @Test
    fun `only the last sent message gets a sent indicator`() {
        val sent = Telephony.Sms.MESSAGE_TYPE_SENT
        assertEquals(
            listOf("date:1000:1", "msg:1", "msg:2", "sent:2:true:false"),
            build(
                message(1, date = 1000, type = sent),
                message(2, date = 1001, type = sent, status = Telephony.Sms.STATUS_COMPLETE),
            )
        )
    }

    @Test
    fun `sent indicator is not delivered until the status is complete`() {
        val items = build(
            message(1, date = 1000, type = Telephony.Sms.MESSAGE_TYPE_SENT, status = Telephony.Sms.STATUS_PENDING)
        )
        assertEquals("sent:1:false:false", items.last())
    }

    @Test
    fun `no sent indicator when the last message is received`() {
        assertEquals(
            listOf("date:1000:1", "msg:1", "msg:2"),
            build(
                message(1, date = 1000, type = Telephony.Sms.MESSAGE_TYPE_SENT),
                message(2, date = 1001),
            )
        )
    }
}
