package org.fossify.messages.receivers

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.extensions.messagesDB
import org.fossify.messages.helpers.SCHEDULED_MESSAGE_ID
import org.fossify.messages.messaging.resetMessagesDatabase
import org.fossify.messages.messaging.runOffMainThread
import org.fossify.messages.messaging.scheduledMessage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class RescheduleAlarmsReceiverTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val alarmManager = shadowOf(context.getSystemService(AlarmManager::class.java))

    @Before
    fun setUp() {
        resetMessagesDatabase()
    }

    @After
    fun tearDown() {
        resetMessagesDatabase()
    }

    @Test
    fun `is registered for boot, app update and clock changes`() {
        val actions = listOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
        )
        for (action in actions) {
            val intent = Intent(action).setPackage(context.packageName)
            val receivers = context.packageManager.queryBroadcastReceivers(intent, 0)
                .map { it.activityInfo.name }
            assertTrue(action, RescheduleAlarmsReceiver::class.java.name in receivers)
        }
    }

    @Test
    fun `boot broadcast reschedules stored scheduled messages`() {
        val millis = System.currentTimeMillis() + 60 * 60 * 1000L
        runOffMainThread { context.messagesDB.insertOrUpdate(scheduledMessage(id = 11L, millis = millis)) }

        context.sendBroadcast(Intent(Intent.ACTION_BOOT_COMPLETED).setPackage(context.packageName))
        shadowOf(Looper.getMainLooper()).idle()

        val deadline = System.currentTimeMillis() + 5_000
        while (alarmManager.scheduledAlarms.isEmpty() && System.currentTimeMillis() < deadline) {
            Thread.sleep(10)
        }
        val alarm = alarmManager.scheduledAlarms.single()
        assertEquals(11L, shadowOf(alarm.operation).savedIntent.getLongExtra(SCHEDULED_MESSAGE_ID, 0L))
    }
}
