package org.fossify.messages.interfaces

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.databases.MessagesDatabase
import org.fossify.messages.models.Conversation
import org.fossify.messages.models.Draft
import org.fossify.messages.models.RecycleBinMessage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConversationsDaoTest {
    private lateinit var db: MessagesDatabase
    private lateinit var dao: ConversationsDao
    private lateinit var messagesDao: MessagesDao

    @Before
    fun setUp() {
        db = inMemoryMessagesDatabase()
        dao = db.ConversationsDao()
        messagesDao = db.MessagesDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun List<Conversation>.threadIds() = map { it.threadId }.toSet()

    @Test
    fun `archived and non-archived lists are split by the archived flag`() {
        dao.insertOrUpdate(testConversation(1))
        dao.insertOrUpdate(testConversation(2, isArchived = true))

        assertEquals(setOf(1L), dao.getNonArchived().threadIds())
        assertEquals(setOf(2L), dao.getAllArchived().threadIds())
    }

    @Test
    fun `archiving and unarchiving change only the given thread`() {
        dao.insertOrUpdate(testConversation(1))
        dao.insertOrUpdate(testConversation(2))

        dao.moveToArchive(1)
        assertEquals(setOf(1L), dao.getAllArchived().threadIds())
        assertEquals(setOf(2L), dao.getNonArchived().threadIds())

        dao.unarchive(1)
        assertTrue(dao.getAllArchived().isEmpty())
        assertEquals(setOf(1L, 2L), dao.getNonArchived().threadIds())
    }

    @Test
    fun `read state changes keep archive state and unread count`() {
        dao.insertOrUpdate(testConversation(1, read = false, isArchived = true, unreadCount = 3))

        dao.markRead(1)
        val read = dao.getConversationWithThreadId(1)
        assertEquals(testConversation(1, read = true, isArchived = true, unreadCount = 3), read)
        assertTrue(dao.getUnreadConversations().isEmpty())

        dao.markUnread(1)
        val unread = dao.getConversationWithThreadId(1)
        assertEquals(testConversation(1, read = false, isArchived = true, unreadCount = 3), unread)
        assertEquals(setOf(1L), dao.getUnreadConversations().threadIds())
    }

    @Test
    fun `insertOrUpdate overwrites the whole row including archive state`() {
        dao.insertOrUpdate(testConversation(1, isArchived = true, unreadCount = 4))

        dao.insertOrUpdate(testConversation(1, snippet = "updated"))

        val stored = dao.getConversationWithThreadId(1)!!
        assertEquals("updated", stored.snippet)
        assertFalse(stored.isArchived)
        assertEquals(0, stored.unreadCount)
        assertEquals(1, dao.getNonArchived().size)
    }

    @Test
    fun `snippet comes from the latest cached message`() {
        dao.insertOrUpdate(testConversation(1))
        messagesDao.insertMessages(
            testMessage(1, threadId = 1, body = "older", date = 10),
            testMessage(2, threadId = 1, body = "latest", date = 30),
            testMessage(3, threadId = 1, body = "middle", date = 20),
            testMessage(4, threadId = 2, body = "other thread", date = 40),
        )

        assertEquals("latest", dao.getNonArchived().single().snippet)
    }

    @Test
    fun `snippet skips newer messages that are in the recycle bin`() {
        dao.insertOrUpdate(testConversation(1))
        dao.insertOrUpdate(testConversation(2, isArchived = true))
        messagesDao.insertMessages(
            testMessage(1, threadId = 1, body = "visible", date = 10),
            testMessage(2, threadId = 1, body = "recycled", date = 20),
            testMessage(3, threadId = 2, body = "archived visible", date = 10),
            testMessage(4, threadId = 2, body = "archived recycled", date = 20),
        )
        messagesDao.insertRecycleBinEntry(RecycleBinMessage(2, isMMS = false, deletedTS = 100))
        messagesDao.insertRecycleBinEntry(RecycleBinMessage(4, isMMS = false, deletedTS = 100))

        assertEquals("visible", dao.getNonArchived().single().snippet)
        assertEquals("archived visible", dao.getAllArchived().single().snippet)
    }

    @Test
    fun `snippet falls back to the stored one when no message is visible`() {
        dao.insertOrUpdate(testConversation(1, snippet = "stored"))
        dao.insertOrUpdate(testConversation(2, snippet = "stored too"))
        messagesDao.insertMessages(testMessage(1, threadId = 2))
        messagesDao.insertRecycleBinEntry(RecycleBinMessage(1, isMMS = false, deletedTS = 100))

        val snippets = dao.getNonArchived().associate { it.threadId to it.snippet }
        assertEquals(mapOf(1L to "stored", 2L to "stored too"), snippets)
    }

    @Test
    fun `recycle bin view lists only threads with recycled messages and shows the latest recycled one`() {
        dao.insertOrUpdate(testConversation(1))
        dao.insertOrUpdate(testConversation(2))
        dao.insertOrUpdate(testConversation(3, isArchived = true))
        messagesDao.insertMessages(
            testMessage(1, threadId = 1, body = "recycled old", date = 10),
            testMessage(2, threadId = 1, body = "recycled new", date = 20),
            testMessage(3, threadId = 1, body = "visible newest", date = 30),
            testMessage(4, threadId = 2, body = "not recycled", date = 10),
            testMessage(5, threadId = 3, body = "archived recycled", date = 10),
        )
        listOf(1L, 2L, 5L).forEach {
            messagesDao.insertRecycleBinEntry(RecycleBinMessage(it, isMMS = false, deletedTS = 100))
        }

        val snippets = dao.getAllWithMessagesInRecycleBin().associate { it.threadId to it.snippet }

        assertEquals(mapOf(1L to "recycled new", 3L to "archived recycled"), snippets)
    }

    @Test
    fun `deleting a conversation does not touch its messages, recycle bin entries or draft`() {
        dao.insertOrUpdate(testConversation(1))
        messagesDao.insertMessages(testMessage(1, threadId = 1))
        messagesDao.insertRecycleBinEntry(RecycleBinMessage(1, isMMS = false, deletedTS = 100))
        db.DraftsDao().insertOrUpdate(Draft(threadId = 1, body = "draft", date = 0))

        dao.deleteThreadId(1)

        assertNull(dao.getConversationWithThreadId(1))
        assertEquals(1, messagesDao.getThreadMessages(1).size)
        assertEquals(1, messagesDao.getArchivedCount())
        assertNotNull(db.DraftsDao().getDraftById(1))
    }
}
