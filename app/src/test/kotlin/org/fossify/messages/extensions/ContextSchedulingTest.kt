package org.fossify.messages.extensions

import android.app.AlarmManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.helpers.SCHEDULED_MESSAGE_ID
import org.fossify.messages.messaging.resetMessagesDatabase
import org.fossify.messages.messaging.runOffMainThread
import org.fossify.messages.messaging.scheduledMessage
import org.fossify.messages.models.Conversation
import org.fossify.messages.models.Message
import org.fossify.messages.models.RecycleBinMessage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class ContextSchedulingTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val alarmManager = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val hour = 60 * 60 * 1000L
    private val now get() = System.currentTimeMillis()

    @Before
    fun setUp() {
        resetMessagesDatabase()
    }

    @After
    fun tearDown() {
        resetMessagesDatabase()
    }

    private fun store(vararg messages: Message) = runOffMainThread {
        messages.forEach { context.messagesDB.insertOrUpdate(it) }
    }

    private fun storeTemporaryThread(threadId: Long) = runOffMainThread {
        context.conversationsDB.insertOrUpdate(
            Conversation(
                threadId = threadId, snippet = "", date = 0, read = true, title = "",
                photoUri = "", isGroupConversation = false, phoneNumber = "", isScheduled = true
            )
        )
    }

    private fun scheduledAlarmIds() = alarmManager.scheduledAlarms.map {
        shadowOf(it.operation).savedIntent.getLongExtra(SCHEDULED_MESSAGE_ID, 0L)
    }.toSet()

    @Test
    fun `rescheduling sets an alarm for every scheduled message`() {
        val first = scheduledMessage(id = 1L, millis = now + hour)
        val second = scheduledMessage(id = 2L, threadId = 1L, millis = now + 2 * hour)
        store(first, second)

        runOffMainThread { context.rescheduleAllScheduledMessages() }

        assertEquals(setOf(1L, 2L), scheduledAlarmIds())
        val triggers = alarmManager.scheduledAlarms.map { it.triggerAtMs }.toSet()
        assertEquals(setOf(first.millis(), second.millis()), triggers)
    }

    @Test
    fun `rescheduling skips regular and recycled messages`() {
        store(
            scheduledMessage(id = 1L, millis = now + hour),
            scheduledMessage(id = 2L, millis = now + hour, isScheduled = false),
            scheduledMessage(id = 3L, millis = now + hour),
        )
        runOffMainThread {
            context.messagesDB.insertRecycleBinEntry(RecycleBinMessage(3L, isMMS = false, deletedTS = now))
        }

        runOffMainThread { context.rescheduleAllScheduledMessages() }

        assertEquals(setOf(1L), scheduledAlarmIds())
    }

    @Test
    fun `rescheduling after boot fires overdue messages right away`() {
        val overdue = scheduledMessage(id = 1L, millis = now - hour)
        store(overdue)

        runOffMainThread { context.rescheduleAllScheduledMessages() }

        assertEquals(overdue.millis(), alarmManager.scheduledAlarms.single().triggerAtMs)
    }

    @Test
    fun `rescheduling twice keeps a single alarm per message`() {
        store(scheduledMessage(id = 1L, millis = now + hour))

        runOffMainThread { context.rescheduleAllScheduledMessages() }
        runOffMainThread { context.rescheduleAllScheduledMessages() }

        assertEquals(1, alarmManager.scheduledAlarms.size)
    }

    @Test
    fun `overdue messages are sent right away instead of deleted`() {
        val threadId = 10L
        val overdue = scheduledMessage(id = 1L, threadId = threadId, millis = now - 2 * 60_000)
        store(
            overdue,
            scheduledMessage(id = 2L, threadId = threadId, millis = now - 10_000),
            scheduledMessage(id = 3L, threadId = threadId, millis = now + hour),
        )
        storeTemporaryThread(threadId)

        runOffMainThread { context.sendOverdueScheduledMessages(threadId) }

        val alarm = alarmManager.scheduledAlarms.single()
        assertEquals(1L, shadowOf(alarm.operation).savedIntent.getLongExtra(SCHEDULED_MESSAGE_ID, 0L))
        assertEquals(overdue.millis(), alarm.triggerAtMs)
        runOffMainThread {
            val remaining = context.messagesDB.getScheduledThreadMessages(threadId).map { it.id }
            assertEquals(setOf(1L, 2L, 3L), remaining.toSet())
            assertNotNull(context.conversationsDB.getConversationWithThreadId(threadId))
        }
    }

    @Test
    fun `overdue messages passed in are sent without reading the database`() {
        val threadId = 10L
        val overdue = scheduledMessage(id = 1L, threadId = threadId, millis = now - hour)

        runOffMainThread { context.sendOverdueScheduledMessages(threadId, listOf(overdue)) }

        assertEquals(setOf(1L), scheduledAlarmIds())
    }

    @Test
    fun `sending overdue messages ignores regular messages`() {
        val threadId = 10L
        store(scheduledMessage(id = 1L, threadId = threadId, millis = now - hour, isScheduled = false))

        runOffMainThread {
            context.sendOverdueScheduledMessages(threadId, context.messagesDB.getThreadMessages(threadId))
        }

        assertTrue(alarmManager.scheduledAlarms.isEmpty())
    }

    @Test
    fun `sending overdue messages twice keeps a single alarm per message`() {
        val threadId = 10L
        store(scheduledMessage(id = 1L, threadId = threadId, millis = now - hour))

        runOffMainThread { context.sendOverdueScheduledMessages(threadId) }
        runOffMainThread { context.sendOverdueScheduledMessages(threadId) }

        assertEquals(1, alarmManager.scheduledAlarms.size)
    }
}
