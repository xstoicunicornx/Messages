package org.fossify.messages.helpers

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.extensions.config
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class NotificationHelperTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val notificationManager = context.getSystemService(NotificationManager::class.java)
    private val helper = NotificationHelper(context)
    private val threadId = 42L

    @Test
    fun `messages from silenced senders go to the unknown senders channel`() {
        assertEquals(UNKNOWN_SENDERS_NOTIFICATION_CHANNEL_ID, helper.getMessageChannelId(threadId, true))
    }

    @Test
    fun `the unknown senders channel starts with notifications off`() {
        helper.getMessageChannelId(threadId, true)

        val channel = notificationManager.getNotificationChannel(UNKNOWN_SENDERS_NOTIFICATION_CHANNEL_ID)
        assertEquals(NotificationManager.IMPORTANCE_NONE, channel.importance)
        assertNull(channel.sound)
    }

    @Test
    fun `other messages go to the regular channel`() {
        assertEquals(NOTIFICATION_CHANNEL_ID, helper.getMessageChannelId(threadId, false))
        val channel = notificationManager.getNotificationChannel(NOTIFICATION_CHANNEL_ID)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
        assertNull(notificationManager.getNotificationChannel(UNKNOWN_SENDERS_NOTIFICATION_CHANNEL_ID))
    }

    @Test
    fun `a conversation with custom notifications keeps its channel even when silenced`() {
        context.config.addCustomNotificationsByThreadId(threadId)
        assertEquals(threadId.toString(), helper.getMessageChannelId(threadId, true))
    }

    @Test
    fun `a silenced message is posted on the unknown senders channel`() {
        helper.showMessageNotification(
            messageId = 1L,
            isMms = false,
            address = "+15550100001",
            body = "hi",
            threadId = threadId,
            bitmap = null,
            sender = "+15550100001",
            fromSilencedSender = true,
        )

        // posted from a background thread when the conversation has no shortcut yet
        val deadline = System.currentTimeMillis() + 5_000
        while (shadowOf(notificationManager).allNotifications.isEmpty() && System.currentTimeMillis() < deadline) {
            Thread.sleep(10)
        }
        val posted = shadowOf(notificationManager).allNotifications.single()
        assertEquals(UNKNOWN_SENDERS_NOTIFICATION_CHANNEL_ID, posted.channelId)
    }
}
