package org.fossify.messages.interfaces

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.databases.MessagesDatabase
import org.fossify.messages.models.Message
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MessagesDaoTest {
    private lateinit var db: MessagesDatabase
    private lateinit var dao: MessagesDao

    @Before
    fun setUp() {
        db = inMemoryMessagesDatabase()
        dao = db.MessagesDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun List<Message>.ids() = map { it.id }.toSet()

    @Test
    fun `insertOrIgnore keeps the existing message and reports the conflict`() {
        dao.insertOrUpdate(testMessage(1, body = "original"))

        val rowId = dao.insertOrIgnore(testMessage(1, body = "duplicate"))

        assertEquals(-1L, rowId)
        assertEquals("original", dao.getAll().single().body)
        assertEquals(2L, dao.insertOrIgnore(testMessage(2)))
    }

    @Test
    fun `insertOrUpdate replaces the existing message`() {
        dao.insertOrUpdate(testMessage(1, body = "original", read = false))
        dao.insertOrUpdate(testMessage(1, body = "edited", read = true))

        val message = dao.getAll().single()
        assertEquals("edited", message.body)
        assertTrue(message.read)
    }

    @Test
    fun `delete removes only that message`() {
        dao.insertMessages(testMessage(1), testMessage(2))

        dao.delete(1, isMMS = false)

        assertEquals(setOf(2L), dao.getAll().ids())
    }

    @Test
    fun `deleting thread messages leaves other threads alone`() {
        dao.insertMessages(
            testMessage(1, threadId = 1),
            testMessage(2, threadId = 1),
            testMessage(3, threadId = 2),
        )

        dao.deleteThreadMessages(1)

        assertEquals(setOf(3L), dao.getAll().ids())
    }

    @Test
    fun `scheduled message queries exclude unscheduled messages`() {
        dao.insertMessages(
            testMessage(1, threadId = 1, isScheduled = true),
            testMessage(2, threadId = 1),
            testMessage(3, threadId = 2, isScheduled = true),
        )

        assertEquals(setOf(1L, 3L), dao.getAllScheduledMessages().ids())
        assertEquals(setOf(1L), dao.getScheduledThreadMessages(1).ids())
    }

    @Test
    fun `scheduled message lookup requires matching thread and scheduled flag`() {
        dao.insertMessages(testMessage(1, threadId = 1, isScheduled = true), testMessage(2, threadId = 1))

        assertEquals(1L, dao.getScheduledMessageWithId(threadId = 1, messageId = 1).id)
        // ScheduledMessageReceiver relies on this throwing instead of returning null.
        assertThrows(IllegalStateException::class.java) {
            dao.getScheduledMessageWithId(threadId = 2, messageId = 1)
        }
        assertThrows(IllegalStateException::class.java) {
            dao.getScheduledMessageWithId(threadId = 1, messageId = 2)
        }
    }

    @Test
    fun `marking a thread read leaves other threads unread`() {
        dao.insertMessages(
            testMessage(1, threadId = 1, read = false),
            testMessage(2, threadId = 1, read = false),
            testMessage(3, threadId = 2, read = false),
        )

        dao.markThreadRead(1)

        assertTrue(dao.getThreadMessages(1).all { it.read })
        assertFalse(dao.getThreadMessages(2).single().read)
    }

    @Test
    fun `type and status updates report whether the message exists`() {
        dao.insertOrUpdate(testMessage(1))

        assertEquals(1, dao.updateType(1, isMMS = false, type = 5))
        assertEquals(1, dao.updateStatus(1, isMMS = false, status = 64))
        assertEquals(0, dao.updateType(99, isMMS = false, type = 5))
        assertEquals(0, dao.updateType(1, isMMS = true, type = 5))

        val message = dao.getAll().single()
        assertEquals(5, message.type)
        assertEquals(64, message.status)
    }

    @Test
    fun `sms and mms sharing a provider id are cached separately`() {
        dao.insertMessages(
            testMessage(7, threadId = 1, body = "sms", isMMS = false),
            testMessage(7, threadId = 2, body = "mms", isMMS = true),
        )

        assertEquals(setOf("sms", "mms"), dao.getAll().map { it.body }.toSet())
    }

    @Test
    fun `deleting a message leaves the other provider's message with the same id alone`() {
        dao.insertMessages(testMessage(7, isMMS = false, body = "sms"), testMessage(7, isMMS = true, body = "mms"))

        dao.delete(7, isMMS = false)

        assertEquals("mms", dao.getAll().single().body)
    }

    @Test
    fun `marking a message read leaves the other provider's message with the same id unread`() {
        dao.insertMessages(testMessage(7, isMMS = false, read = false), testMessage(7, isMMS = true, read = false))

        dao.markRead(7, isMMS = true)

        assertEquals(mapOf(false to false, true to true), dao.getAll().associate { it.isMMS to it.read })
    }

    @Test
    fun `deleting a scheduled message matches its id whether it is sms or mms`() {
        dao.insertMessages(
            testMessage(7, isMMS = true, isScheduled = true),
            testMessage(7, threadId = 2, isMMS = false),
        )

        dao.deleteScheduledMessage(7)

        assertEquals(listOf(false), dao.getAll().map { it.isMMS })
    }
}
