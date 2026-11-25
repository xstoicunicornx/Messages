package org.fossify.messages.receivers

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony.Sms
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.extensions.messagesDB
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
class SmsStatusDeliveredReceiverTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val messageId = 42L
    private val messageUri = Uri.parse("${Sms.CONTENT_URI}/$messageId")

    @Before
    fun setUp() {
        resetMessagesDatabase()
    }

    @After
    fun tearDown() {
        resetMessagesDatabase()
    }

    /** GSM SMS-STATUS-REPORT for 5551234 with the given TP-Status. */
    private fun statusReportPdu(status: Int): ByteArray {
        val hex = "00" + "06" + "01" + "07" + "81" + "551532F4" +
            "21101121436500" + "21101121436500" + "%02X".format(status)
        return hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    }

    private fun deliveryIntent(status: Int) =
        Intent(SendStatusReceiver.SMS_DELIVERED_ACTION, messageUri)
            .putExtra("pdu", statusReportPdu(status))
            .putExtra("format", "3gpp")

    private fun receive(intent: Intent) {
        val receiver = SmsStatusDeliveredReceiver()
        runOffMainThread {
            receiver.updateAndroidDatabase(context, intent, Activity.RESULT_OK)
            receiver.updateAppDatabase(context, intent, Activity.RESULT_OK)
        }
    }

    @Suppress("DEPRECATION")
    private fun lastUpdate() = shadowOf(context.contentResolver).updateStatements.last()

    @Test
    fun `delivered report marks the message complete in the telephony database`() {
        receive(deliveryIntent(0x00))

        val update = lastUpdate()
        assertEquals(messageUri, update.uri)
        assertEquals(Sms.STATUS_COMPLETE, update.contentValues.getAsInteger(Sms.STATUS))
        assertTrue(update.contentValues.getAsLong(Sms.DATE_SENT) > 0)
    }

    @Test
    fun `failed report marks the message failed in the telephony database`() {
        receive(deliveryIntent(0x40))

        assertEquals(Sms.STATUS_FAILED, lastUpdate().contentValues.getAsInteger(Sms.STATUS))
    }

    private fun cdmaStatus(errorClass: Int, statusCode: Int) = (errorClass shl 24) or (statusCode shl 16)

    @Test
    fun `cdma delivered status maps to complete`() {
        val receiver = SmsStatusDeliveredReceiver()
        assertEquals(Sms.STATUS_COMPLETE, receiver.cdmaStatusToSmsStatus(cdmaStatus(0, 0x02)))
    }

    @Test
    fun `cdma statuses without a final outcome map to pending`() {
        val receiver = SmsStatusDeliveredReceiver()
        assertEquals(Sms.STATUS_PENDING, receiver.cdmaStatusToSmsStatus(cdmaStatus(0, 0x01)))
        assertEquals(Sms.STATUS_PENDING, receiver.cdmaStatusToSmsStatus(cdmaStatus(2, 0x02)))
        assertEquals(Sms.STATUS_PENDING, receiver.cdmaStatusToSmsStatus(cdmaStatus(1, 0x02)))
    }

    @Test
    fun `cdma permanent error maps to failed`() {
        val receiver = SmsStatusDeliveredReceiver()
        assertEquals(Sms.STATUS_FAILED, receiver.cdmaStatusToSmsStatus(cdmaStatus(3, 0x02)))
        assertEquals(Sms.STATUS_FAILED, receiver.cdmaStatusToSmsStatus(cdmaStatus(3, 0x00)))
    }

    @Test
    fun `report status is copied to the app database`() {
        runOffMainThread {
            context.messagesDB.insertOrUpdate(
                scheduledMessage(id = messageId, millis = 0, isScheduled = false)
            )
        }

        receive(deliveryIntent(0x00))

        runOffMainThread {
            val stored = context.messagesDB.getAll().single { it.id == messageId }
            assertEquals(Sms.STATUS_COMPLETE, stored.status)
        }
    }
}
