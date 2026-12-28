package org.fossify.messages.extensions

import android.Manifest
import android.app.Application
import android.content.Context
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.commons.extensions.baseConfig
import org.fossify.commons.models.SimpleContact
import org.fossify.messages.PresentationTestFixtures.contact
import org.fossify.messages.helpers.SenderLookupCache
import org.fossify.messages.messaging.resetMessagesDatabase
import org.fossify.messages.messaging.runOffMainThread
import org.fossify.messages.messaging.scheduledMessage
import org.fossify.messages.models.Conversation
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class UnknownSendersTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var providers: FakeSenderProviders

    private val stranger = "+15550100001"
    private val friend = "+15550100002"
    private val threadId = 10L
    private val noPrivateContacts = emptyList<SimpleContact>()

    @Before
    fun setUp() {
        providers = FakeSenderProviders.install()
        grantContactsPermission(true)
        SenderLookupCache.clear()
        SenderLookupCache.recheck()
        context.config.silenceUnknownSenders = false
        context.config.knownSenders = emptySet()
        context.baseConfig.blockUnknownNumbers = false
        resetMessagesDatabase()
    }

    @After
    fun tearDown() {
        SenderLookupCache.clear()
        resetMessagesDatabase()
    }

    private fun schedule(id: Long, threadId: Long, recipient: String) = runOffMainThread {
        context.messagesDB.insertOrUpdate(
            scheduledMessage(id = id, millis = System.currentTimeMillis() + 60_000, threadId = threadId)
                .copy(participants = arrayListOf(contact(recipient, recipient)))
        )
    }

    private fun grantContactsPermission(granted: Boolean) {
        val app = shadowOf(context as Application)
        if (granted) {
            app.grantPermissions(Manifest.permission.READ_CONTACTS)
        } else {
            app.denyPermissions(Manifest.permission.READ_CONTACTS)
        }
    }

    private fun isUnknown(
        vararg numbers: String,
        privateContacts: List<SimpleContact> = noPrivateContacts,
        useCache: Boolean = true,
    ) = runOffMainThread { context.isUnknownThread(threadId, numbers.toList(), privateContacts, useCache) }

    private fun conversation(threadId: Long, phoneNumber: String, isGroup: Boolean = false, read: Boolean = true) =
        Conversation(
            threadId = threadId, snippet = "", date = 0, read = read, title = phoneNumber, photoUri = "",
            isGroupConversation = isGroup, phoneNumber = phoneNumber
        )

    @Test
    fun `a number that is not a contact and was never texted is unknown`() {
        assertTrue(isUnknown(stranger))
    }

    @Test
    fun `a number in the system contacts is known`() {
        providers.addContact(friend)
        assertFalse(isUnknown(friend))
    }

    @Test
    fun `system contacts are matched regardless of number formatting`() {
        providers.addContact("(555) 010-0002")
        assertFalse(isUnknown(friend))
    }

    @Test
    fun `a number in the app's private contacts is known`() {
        assertFalse(isUnknown(stranger, privateContacts = listOf(contact("Private", stranger))))
    }

    @Test
    fun `a number moved to known senders is known in any format`() {
        context.config.knownSenders = setOf("555-010-0001")
        assertFalse(isUnknown(stranger))
    }

    @Test
    fun `a thread with no numbers is never unknown`() {
        assertFalse(isUnknown())
    }

    @Test
    fun `without the contacts permission nobody is unknown`() {
        grantContactsPermission(false)
        assertFalse(isUnknown(stranger))
    }

    @Test
    fun `any message we sent or tried to send makes the thread known`() {
        listOf(Sms.MESSAGE_TYPE_SENT, Sms.MESSAGE_TYPE_OUTBOX, Sms.MESSAGE_TYPE_FAILED, Sms.MESSAGE_TYPE_QUEUED)
            .forEachIndexed { index, type ->
                val thread = 100L + index
                providers.addSms(thread, type)
                val unknown = runOffMainThread { context.isUnknownThread(thread, listOf(stranger), noPrivateContacts) }
                assertFalse("sms type $type", unknown)
            }
        listOf(Mms.MESSAGE_BOX_SENT, Mms.MESSAGE_BOX_OUTBOX, Mms.MESSAGE_BOX_FAILED).forEachIndexed { index, box ->
            val thread = 200L + index
            providers.addMms(thread, box)
            val unknown = runOffMainThread { context.isUnknownThread(thread, listOf(stranger), noPrivateContacts) }
            assertFalse("mms box $box", unknown)
        }
    }

    @Test
    fun `received messages and messages in other threads do not make a thread known`() {
        providers.addSms(threadId, Sms.MESSAGE_TYPE_INBOX)
        providers.addMms(threadId, Mms.MESSAGE_BOX_INBOX)
        providers.addSms(threadId + 1, Sms.MESSAGE_TYPE_SENT)
        assertTrue(isUnknown(stranger))
    }

    @Test
    fun `a group is known when any participant is a contact`() {
        providers.addContact(friend)
        assertFalse(isUnknown(stranger, friend))
    }

    @Test
    fun `a group is unknown when no participant is known`() {
        assertTrue(isUnknown(stranger, "+15550100003"))
    }

    @Test
    fun `a group with an undetermined lookup is not unknown`() {
        // a blank address can't be looked up, so the group can't be proven unknown
        assertFalse(isUnknown(stranger, " "))
    }

    @Test
    fun `lookups are cached until the cache is cleared`() {
        assertTrue(isUnknown(stranger))
        providers.addContact(stranger)

        assertTrue(isUnknown(stranger))
        assertFalse(isUnknown(stranger, useCache = false))

        SenderLookupCache.clear()
        assertFalse(isUnknown(stranger))
    }

    @Test
    fun `a number marked for recheck is looked up again after recheck`() {
        assertTrue(isUnknown(stranger))
        providers.addContact(stranger)

        SenderLookupCache.markForRecheck(stranger)
        assertTrue(isUnknown(stranger))

        SenderLookupCache.recheck()
        assertFalse(isUnknown(stranger))
    }

    @Test
    fun `an undetermined lookup is not cached`() {
        grantContactsPermission(false)
        assertFalse(isUnknown(stranger))

        grantContactsPermission(true)
        assertTrue(isUnknown(stranger))
    }

    @Test
    fun `conversations are split into known and unknown in order`() {
        context.config.silenceUnknownSenders = true
        providers.addContact(friend)
        providers.addThread(3L, stranger, friend)
        val conversations = listOf(
            conversation(1L, stranger),
            conversation(2L, friend),
            conversation(3L, stranger, isGroup = true),
            conversation(4L, "+15550100004"),
        )

        val (known, unknown) = runOffMainThread { context.partitionUnknownConversations(conversations) }

        assertEquals(listOf(2L, 3L), known.map { it.threadId })
        assertEquals(listOf(1L, 4L), unknown.map { it.threadId })
    }

    @Test
    fun `group conversations are judged by all participants of the thread`() {
        providers.addThread(5L, stranger, friend)
        val group = conversation(5L, stranger, isGroup = true)

        assertEquals(listOf(stranger, friend), context.getConversationNumbers(group))
        assertEquals(listOf(stranger), context.getConversationNumbers(conversation(6L, stranger)))
        assertEquals(emptyList<String>(), context.getConversationNumbers(conversation(7L, "")))
    }

    @Test
    fun `senders are not silenced when the setting is off`() {
        assertFalse(runOffMainThread { context.shouldSilenceSender(stranger, threadId) })
    }

    @Test
    fun `unknown senders are silenced when the setting is on`() {
        context.config.silenceUnknownSenders = true
        assertTrue(runOffMainThread { context.shouldSilenceSender(stranger, threadId) })
    }

    @Test
    fun `contacts are not silenced`() {
        context.config.silenceUnknownSenders = true
        providers.addContact(friend)
        assertFalse(runOffMainThread { context.shouldSilenceSender(friend, threadId) })
    }

    @Test
    fun `blocking unknown numbers takes precedence over silencing`() {
        context.config.silenceUnknownSenders = true
        context.baseConfig.blockUnknownNumbers = true
        assertFalse(runOffMainThread { context.shouldSilenceSender(stranger, threadId) })
    }

    @Test
    fun `silencing checks every participant of the thread, not just the sender`() {
        context.config.silenceUnknownSenders = true
        providers.addContact(friend)
        providers.addThread(threadId, stranger, friend)
        assertFalse(runOffMainThread { context.shouldSilenceSender(stranger, threadId) })
    }

    @Test
    fun `silencing ignores cached lookups`() {
        context.config.silenceUnknownSenders = true
        assertTrue(isUnknown(stranger))
        providers.addContact(stranger)

        assertFalse(runOffMainThread { context.shouldSilenceSender(stranger, threadId) })
    }

    @Test
    fun `a chat is an unknown sender thread when its participants are unknown`() {
        context.config.silenceUnknownSenders = true
        providers.addThread(threadId, stranger)
        assertTrue(runOffMainThread { context.isUnknownSenderThread(threadId) })
    }

    @Test
    fun `a chat with a contact or no participants is not an unknown sender thread`() {
        context.config.silenceUnknownSenders = true
        providers.addContact(friend)
        providers.addThread(threadId, stranger, friend)
        assertFalse(runOffMainThread { context.isUnknownSenderThread(threadId) })
        assertFalse(runOffMainThread { context.isUnknownSenderThread(404L) })
    }

    @Test
    fun `moving a chat's numbers to known senders makes it known and keeps earlier ones`() {
        context.config.silenceUnknownSenders = true
        context.config.knownSenders = setOf(friend)
        providers.addThread(threadId, stranger, "+15550100003")
        assertTrue(runOffMainThread { context.isUnknownSenderThread(threadId) })

        context.moveToKnownSenders(context.getThreadNumbers(threadId))

        assertEquals(setOf(friend, stranger, "+15550100003"), context.config.knownSenders)
        assertFalse(runOffMainThread { context.isUnknownSenderThread(threadId) })
    }

    @Test
    fun `with the setting off no conversation is filtered out`() {
        val conversations = listOf(conversation(1L, stranger), conversation(2L, "+15550100004"))

        val (known, unknown) = runOffMainThread { context.partitionUnknownConversations(conversations) }

        assertEquals(listOf(1L, 2L), known.map { it.threadId })
        assertTrue(unknown.isEmpty())
    }

    @Test
    fun `with the setting off no chat is an unknown sender thread`() {
        providers.addThread(threadId, stranger)
        assertFalse(runOffMainThread { context.isUnknownSenderThread(threadId) })
    }

    @Test
    fun `a pending scheduled message to a number makes its chat known`() {
        context.config.silenceUnknownSenders = true
        // a new chat's scheduled message lives in a temporary thread named after the message id
        schedule(id = 900L, threadId = 900L, recipient = stranger)

        val conversations = listOf(conversation(900L, stranger))
        val (known, unknown) = runOffMainThread { context.partitionUnknownConversations(conversations) }

        assertEquals(listOf(900L), known.map { it.threadId })
        assertTrue(unknown.isEmpty())
    }

    @Test
    fun `replies are not silenced while a scheduled message to that number is pending`() {
        context.config.silenceUnknownSenders = true
        // the reply arrives in the real thread, not the temporary one the scheduled message is in
        schedule(id = 900L, threadId = 900L, recipient = "(555) 010-0001")
        assertFalse(runOffMainThread { context.shouldSilenceSender(stranger, threadId) })
    }

    @Test
    fun `a scheduled message to someone else does not make a number known`() {
        schedule(id = 900L, threadId = 900L, recipient = friend)
        assertTrue(isUnknown(stranger))
    }
}
