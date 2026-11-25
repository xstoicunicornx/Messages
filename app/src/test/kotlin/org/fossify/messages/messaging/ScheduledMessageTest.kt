package org.fossify.messages.messaging

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.helpers.SCHEDULED_MESSAGE_ID
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.receivers.ScheduledMessageReceiver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class ScheduledMessageTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val alarmManager = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val inOneHour = System.currentTimeMillis() + 60 * 60 * 1000L

    private fun existingPendingIntent(messageId: Long): PendingIntent? {
        val intent = Intent(context, ScheduledMessageReceiver::class.java)
        val flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, messageId.toInt(), intent, flags)
    }

    @Test
    fun `schedules an exact wakeup alarm at the message time`() {
        val message = scheduledMessage(id = 123456789L, threadId = 55L, millis = inOneHour)
        context.scheduleMessage(message)

        val alarm = alarmManager.scheduledAlarms.single()
        assertEquals(AlarmManager.RTC_WAKEUP, alarm.type)
        assertEquals(message.millis(), alarm.triggerAtMs)
        assertTrue(alarm.isAllowWhileIdle)
        assertEquals(0L, alarm.windowLengthMs)
    }

    @Test
    fun `alarm intent identifies the message and its thread`() {
        val message = scheduledMessage(id = 123456789L, threadId = 55L, millis = inOneHour)
        context.scheduleMessage(message)

        val intent = shadowOf(alarmManager.scheduledAlarms.single().operation).savedIntent
        assertEquals(ScheduledMessageReceiver::class.java.name, intent.component?.className)
        assertEquals(123456789L, intent.getLongExtra(SCHEDULED_MESSAGE_ID, 0L))
        assertEquals(55L, intent.getLongExtra(THREAD_ID, 0L))
    }

    @Test
    fun `each scheduled message gets its own alarm`() {
        context.scheduleMessage(scheduledMessage(id = 1L, millis = inOneHour))
        context.scheduleMessage(scheduledMessage(id = 2L, millis = inOneHour + 1000))

        val ids = alarmManager.scheduledAlarms.map {
            shadowOf(it.operation).savedIntent.getLongExtra(SCHEDULED_MESSAGE_ID, 0L)
        }
        assertEquals(setOf(1L, 2L), ids.toSet())
    }

    @Test
    fun `rescheduling an edited message replaces its alarm`() {
        context.scheduleMessage(scheduledMessage(id = 1L, millis = inOneHour, body = "old"))
        context.scheduleMessage(scheduledMessage(id = 1L, millis = inOneHour + 60_000, body = "new"))

        val alarm = alarmManager.scheduledAlarms.single()
        assertEquals((inOneHour + 60_000) / 1000 * 1000, alarm.triggerAtMs)
    }

    @Test
    fun `message time in the past still gets an alarm`() {
        val past = System.currentTimeMillis() - 60 * 60 * 1000L
        context.scheduleMessage(scheduledMessage(id = 1L, millis = past))

        assertEquals(past / 1000 * 1000, alarmManager.scheduledAlarms.single().triggerAtMs)
    }

    @Test
    fun `cancelling cancels the alarm of that message only`() {
        context.scheduleMessage(scheduledMessage(id = 1L, millis = inOneHour))
        context.scheduleMessage(scheduledMessage(id = 2L, millis = inOneHour))
        val alarms = alarmManager.scheduledAlarms.associateBy {
            shadowOf(it.operation).savedIntent.getLongExtra(SCHEDULED_MESSAGE_ID, 0L)
        }

        context.cancelScheduleSendPendingIntent(1L)

        assertTrue(shadowOf(alarms.getValue(1L).operation).isCanceled)
        assertFalse(shadowOf(alarms.getValue(2L).operation).isCanceled)
        assertNull(existingPendingIntent(1L))
    }
}
