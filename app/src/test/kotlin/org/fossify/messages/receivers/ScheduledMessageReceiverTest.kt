package org.fossify.messages.receivers

import android.content.Context
import android.content.Intent
import android.os.Looper
import android.telephony.SmsManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.extensions.config
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.messagesDB
import org.fossify.messages.helpers.SCHEDULED_MESSAGE_ID
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.messaging.resetMessagesDatabase
import org.fossify.messages.messaging.resetSmsManagerCache
import org.fossify.messages.messaging.runOffMainThread
import org.fossify.messages.messaging.scheduledMessage
import org.fossify.messages.models.Conversation
import org.fossify.messages.models.Message
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class ScheduledMessageReceiverTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val subId = 2
    private val smsManager get() = shadowOf(SmsManager.getSmsManagerForSubscriptionId(subId))
    private val messageId = 123456789L

    @Before
    fun setUp() {
        resetSmsManagerCache()
        resetMessagesDatabase()
        smsManager.clearLastSentMultipartTextMessageParams()
        context.config.sendGroupMessageMMS = false
        context.config.sendLongMessageMMS = false
    }

    @After
    fun tearDown() {
        resetMessagesDatabase()
    }

    private fun store(message: Message, temporaryThread: Boolean = true) = runOffMainThread {
        context.messagesDB.insertOrUpdate(message)
        if (temporaryThread) {
            context.conversationsDB.insertOrUpdate(
                Conversation(
                    threadId = message.threadId, snippet = message.body, date = message.date,
                    read = true, title = "", photoUri = "", isGroupConversation = false,
                    phoneNumber = "", isScheduled = true
                )
            )
        }
    }

    private fun fire(threadId: Long = messageId, id: Long = messageId) {
        val intent = Intent(context, ScheduledMessageReceiver::class.java)
            .putExtra(THREAD_ID, threadId)
            .putExtra(SCHEDULED_MESSAGE_ID, id)
        runOffMainThread { ScheduledMessageReceiver().handleIntent(context, intent) }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun message(id: Long = messageId, addresses: List<String> = listOf("5551234")) = scheduledMessage(
        id = id,
        millis = System.currentTimeMillis(),
        addresses = addresses,
        body = "scheduled hello",
        subscriptionId = subId,
    )

    @Test
    fun `sends the scheduled message to its participant with its subscription`() {
        store(message())
        fire()

        val sent = smsManager.lastSentMultipartTextMessageParams
        assertEquals("5551234", sent.destinationAddress)
        assertEquals(listOf("scheduled hello"), sent.parts)
    }

    @Test
    fun `removes the scheduled message and its temporary thread after sending`() {
        store(message())
        fire()

        runOffMainThread {
            assertTrue(context.messagesDB.getAllScheduledMessages().isEmpty())
            assertNull(context.conversationsDB.getConversationWithThreadId(messageId))
        }
    }

    @Test
    fun `firing twice sends the message only once`() {
        store(message())
        fire()
        smsManager.clearLastSentMultipartTextMessageParams()

        fire()

        assertNull(smsManager.lastSentMultipartTextMessageParams)
    }

    @Test
    fun `does nothing when the scheduled message no longer exists`() {
        fire()

        assertNull(smsManager.lastSentMultipartTextMessageParams)
    }

    @Test
    fun `does not send a message stored in another thread`() {
        store(message())
        fire(threadId = 999L)

        assertNull(smsManager.lastSentMultipartTextMessageParams)
        runOffMainThread { assertEquals(1, context.messagesDB.getAllScheduledMessages().size) }
    }

    @Test
    fun `leaves other scheduled messages in place`() {
        val other = message(id = 987654321L)
        store(message())
        store(other)
        fire()

        runOffMainThread {
            assertEquals(listOf(other.id), context.messagesDB.getAllScheduledMessages().map { it.id })
            assertEquals(other.threadId, context.conversationsDB.getConversationWithThreadId(other.threadId)?.threadId)
        }
    }

    @Test
    fun `keeps the temporary thread while it holds another scheduled message`() {
        val later = scheduledMessage(id = 987654321L, millis = System.currentTimeMillis(), threadId = messageId)
        store(message())
        store(later, temporaryThread = false)
        fire()

        runOffMainThread { assertNotNull(context.conversationsDB.getConversationWithThreadId(messageId)) }

        fire(id = later.id)

        runOffMainThread { assertNull(context.conversationsDB.getConversationWithThreadId(messageId)) }
    }

    @Test
    fun `removes a temporary thread whose id differs from the message id`() {
        val threadId = 555L
        store(scheduledMessage(id = messageId, millis = System.currentTimeMillis(), threadId = threadId))
        fire(threadId = threadId)

        runOffMainThread { assertNull(context.conversationsDB.getConversationWithThreadId(threadId)) }
    }

    @Test
    fun `keeps a real conversation after sending`() {
        val threadId = 42L
        val message = scheduledMessage(id = messageId, millis = System.currentTimeMillis(), threadId = threadId)
        store(message, temporaryThread = false)
        runOffMainThread {
            context.conversationsDB.insertOrUpdate(
                Conversation(
                    threadId = threadId, snippet = "", date = 0, read = true, title = "", photoUri = "",
                    isGroupConversation = false, phoneNumber = "", isScheduled = false
                )
            )
        }
        fire(threadId = threadId)

        runOffMainThread { assertNotNull(context.conversationsDB.getConversationWithThreadId(threadId)) }
    }

    @Test
    fun `group message without group mms reaches every participant`() {
        store(message(addresses = listOf("111", "222")))
        fire()

        assertEquals("222", smsManager.lastSentMultipartTextMessageParams.destinationAddress)
        @Suppress("DEPRECATION")
        val outbox = shadowOf(context.contentResolver).insertStatements
            .map { it.contentValues }
            .filter { it.getAsInteger("type") == android.provider.Telephony.Sms.MESSAGE_TYPE_OUTBOX }
            .map { it.getAsString("address") }
        assertEquals(listOf("111", "222"), outbox)
    }
}
