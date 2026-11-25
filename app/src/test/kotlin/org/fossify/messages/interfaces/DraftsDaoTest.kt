package org.fossify.messages.interfaces

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.databases.MessagesDatabase
import org.fossify.messages.models.Draft
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DraftsDaoTest {
    private lateinit var db: MessagesDatabase
    private lateinit var dao: DraftsDao

    @Before
    fun setUp() {
        db = inMemoryMessagesDatabase()
        dao = db.DraftsDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `saving a draft replaces the previous draft of the same thread`() {
        dao.insertOrUpdate(Draft(threadId = 1, body = "first", date = 1))
        dao.insertOrUpdate(Draft(threadId = 2, body = "other", date = 1))

        dao.insertOrUpdate(Draft(threadId = 1, body = "second", date = 2))

        assertEquals(Draft(threadId = 1, body = "second", date = 2), dao.getDraftById(1))
        assertEquals(2, dao.getAll().size)
    }

    @Test
    fun `deleting a draft removes only that thread's draft`() {
        dao.insertOrUpdate(Draft(threadId = 1, body = "first", date = 1))
        dao.insertOrUpdate(Draft(threadId = 2, body = "other", date = 1))

        assertEquals(1, dao.delete(1))
        assertEquals(0, dao.delete(1))

        assertNull(dao.getDraftById(1))
        assertEquals(listOf(2L), dao.getAll().map { it.threadId })
    }
}
