package org.fossify.messages.interfaces

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.databases.MessagesDatabase
import org.fossify.messages.models.Message
import org.fossify.messages.models.RecycleBinMessage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Ignore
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
    fun `recycled messages are listed in the bin and hidden from non-recycled thread queries`() {
        dao.insertMessages(testMessage(1), testMessage(2), testMessage(3, threadId = 2))
        dao.insertRecycleBinEntry(RecycleBinMessage(2, deletedTS = 100))

        assertEquals(setOf(2L), dao.getAllRecycleBinMessages().ids())
        assertEquals(setOf(1L), dao.getNonRecycledThreadMessages(1).ids())
        assertEquals(setOf(2L), dao.getThreadMessagesFromRecycleBin(1).ids())
        assertTrue(dao.getThreadMessagesFromRecycleBin(2).isEmpty())
        assertEquals(setOf(1L, 2L), dao.getThreadMessages(1).ids())
    }

    @Test
    fun `restoring a message returns it to its thread`() {
        dao.insertMessages(testMessage(1), testMessage(2))
        dao.insertRecycleBinEntry(RecycleBinMessage(1, deletedTS = 100))
        dao.insertRecycleBinEntry(RecycleBinMessage(2, deletedTS = 100))

        dao.deleteFromRecycleBin(1)

        assertEquals(setOf(1L), dao.getNonRecycledThreadMessages(1).ids())
        assertEquals(setOf(2L), dao.getAllRecycleBinMessages().ids())
        assertEquals(2, dao.getAll().size)
    }

    @Test
    fun `restoring all messages of a thread leaves other threads in the bin`() {
        dao.insertMessages(testMessage(1, threadId = 1), testMessage(2, threadId = 2))
        dao.insertRecycleBinEntry(RecycleBinMessage(1, deletedTS = 100))
        dao.insertRecycleBinEntry(RecycleBinMessage(2, deletedTS = 100))

        dao.deleteThreadMessagesFromRecycleBin(1)

        assertEquals(setOf(1L), dao.getNonRecycledThreadMessages(1).ids())
        assertEquals(setOf(2L), dao.getAllRecycleBinMessages().ids())
    }

    @Test
    fun `old recycle bin messages are those deleted strictly before the cutoff`() {
        dao.insertMessages(testMessage(1), testMessage(2), testMessage(3), testMessage(4))
        dao.insertRecycleBinEntry(RecycleBinMessage(1, deletedTS = 999))
        dao.insertRecycleBinEntry(RecycleBinMessage(2, deletedTS = 1000))
        dao.insertRecycleBinEntry(RecycleBinMessage(3, deletedTS = 1001))

        assertEquals(setOf(1L), dao.getOldRecycleBinMessages(timestamp = 1000).ids())
    }

    @Test
    fun `re-caching a recycled message keeps it in the recycle bin`() {
        dao.insertMessages(testMessage(1, body = "old"))
        dao.insertRecycleBinEntry(RecycleBinMessage(1, deletedTS = 100))

        dao.insertMessages(testMessage(1, body = "new"))
        dao.insertOrUpdate(testMessage(1, body = "newer"))

        assertEquals("newer", dao.getAllRecycleBinMessages().single().body)
        assertTrue(dao.getNonRecycledThreadMessages(1).isEmpty())
    }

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
    fun `delete removes the message and its recycle bin entry`() {
        dao.insertMessages(testMessage(1), testMessage(2))
        dao.insertRecycleBinEntry(RecycleBinMessage(1, deletedTS = 100))
        dao.insertRecycleBinEntry(RecycleBinMessage(2, deletedTS = 100))

        dao.delete(1)

        assertEquals(setOf(2L), dao.getAll().ids())
        assertEquals(1, dao.getArchivedCount())
    }

    @Test
    fun `deleting thread messages clears their bin entries and leaves other threads alone`() {
        dao.insertMessages(
            testMessage(1, threadId = 1),
            testMessage(2, threadId = 1),
            testMessage(3, threadId = 2),
        )
        dao.insertRecycleBinEntry(RecycleBinMessage(1, deletedTS = 100))
        dao.insertRecycleBinEntry(RecycleBinMessage(3, deletedTS = 100))

        dao.deleteThreadMessages(1)

        assertEquals(setOf(3L), dao.getAll().ids())
        assertEquals(setOf(3L), dao.getAllRecycleBinMessages().ids())
        assertEquals(1, dao.getArchivedCount())
    }

    @Test
    fun `scheduled message queries exclude recycled and unscheduled messages`() {
        dao.insertMessages(
            testMessage(1, threadId = 1, isScheduled = true),
            testMessage(2, threadId = 1, isScheduled = true),
            testMessage(3, threadId = 1),
            testMessage(4, threadId = 2, isScheduled = true),
        )
        dao.insertRecycleBinEntry(RecycleBinMessage(2, deletedTS = 100))

        assertEquals(setOf(1L, 4L), dao.getAllScheduledMessages().ids())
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

        assertEquals(1, dao.updateType(1, type = 5))
        assertEquals(1, dao.updateStatus(1, status = 64))
        assertEquals(0, dao.updateType(99, type = 5))

        val message = dao.getAll().single()
        assertEquals(5, message.type)
        assertEquals(64, message.status)
    }

    @Ignore("BUG: getArchivedCount counts recycle bin entries whose message is no longer cached")
    @Test
    fun `recycle bin count matches the messages listed in the bin`() {
        dao.insertMessages(testMessage(1), testMessage(2))
        dao.insertRecycleBinEntry(RecycleBinMessage(1, deletedTS = 100))
        dao.insertRecycleBinEntry(RecycleBinMessage(2, deletedTS = 100))

        // clearAllMessagesIfNeeded() wipes the cache but not the bin.
        dao.deleteAll()

        assertEquals(dao.getAllRecycleBinMessages().size, dao.getArchivedCount())
    }

    @Ignore("BUG: messages are keyed by provider id only, so an SMS and an MMS with the same id overwrite each other")
    @Test
    fun `sms and mms sharing a provider id are cached separately`() {
        dao.insertMessages(
            testMessage(7, threadId = 1, body = "sms", isMMS = false),
            testMessage(7, threadId = 2, body = "mms", isMMS = true),
        )

        assertEquals(setOf("sms", "mms"), dao.getAll().map { it.body }.toSet())
    }
}
