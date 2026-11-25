package org.fossify.messages.receivers

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.provider.Telephony.Sms
import android.telephony.SmsManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.R
import org.fossify.messages.extensions.messagesDB
import org.fossify.messages.messaging.resetMessagesDatabase
import org.fossify.messages.messaging.runOffMainThread
import org.fossify.messages.messaging.scheduledMessage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowToast

@RunWith(AndroidJUnit4::class)
class SmsStatusSentReceiverTest {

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

    private fun sentIntent() = Intent(SendStatusReceiver.SMS_SENT_ACTION, messageUri)

    private fun updateAndroidDatabase(intent: Intent, resultCode: Int) {
        runOffMainThread { SmsStatusSentReceiver().updateAndroidDatabase(context, intent, resultCode) }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Suppress("DEPRECATION")
    private fun lastUpdate() = shadowOf(context.contentResolver).updateStatements.last()

    @Test
    fun `success marks the telephony message as sent without an error`() {
        updateAndroidDatabase(sentIntent(), Activity.RESULT_OK)

        val update = lastUpdate()
        assertEquals(messageUri, update.uri)
        assertEquals(Sms.MESSAGE_TYPE_SENT, update.contentValues.getAsInteger(Sms.TYPE))
        assertNull(ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `failure marks the telephony message as failed and shows the error`() {
        val intent = sentIntent().putExtra(SendStatusReceiver.EXTRA_ERROR_CODE, 7)
        updateAndroidDatabase(intent, SmsManager.RESULT_ERROR_RADIO_OFF)

        assertEquals(Sms.MESSAGE_TYPE_FAILED, lastUpdate().contentValues.getAsInteger(Sms.TYPE))
        val expected = context.getString(
            R.string.sms_sending_error_radio_details,
            context.getString(R.string.error_radio_turned_off),
            SmsManager.RESULT_ERROR_RADIO_OFF,
            7
        )
        assertEquals(expected, ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `failure without a default sms subscription asks to choose a sim`() {
        val intent = sentIntent().putExtra(SendStatusReceiver.EXTRA_NO_DEFAULT, true)
        updateAndroidDatabase(intent, SmsManager.RESULT_ERROR_GENERIC_FAILURE)

        val expected = context.getString(
            R.string.sms_sending_error_details,
            context.getString(R.string.sms_error_no_sim_selected),
            SmsManager.RESULT_ERROR_GENERIC_FAILURE
        )
        assertEquals(expected, ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `success marks the app message as sent`() {
        runOffMainThread {
            context.messagesDB.insertOrUpdate(
                scheduledMessage(id = messageId, millis = 0, isScheduled = false)
                    .copy(type = Sms.MESSAGE_TYPE_OUTBOX)
            )
            SmsStatusSentReceiver().updateAppDatabase(context, sentIntent(), Activity.RESULT_OK)
            val stored = context.messagesDB.getAll().single { it.id == messageId }
            assertEquals(Sms.MESSAGE_TYPE_SENT, stored.type)
        }
    }

    @Test
    fun `failure marks the app message as failed`() {
        runOffMainThread {
            context.messagesDB.insertOrUpdate(
                scheduledMessage(id = messageId, millis = 0, isScheduled = false)
                    .copy(type = Sms.MESSAGE_TYPE_OUTBOX)
            )
            SmsStatusSentReceiver().updateAppDatabase(
                context, sentIntent(), SmsManager.RESULT_ERROR_GENERIC_FAILURE
            )
            val stored = context.messagesDB.getAll().single { it.id == messageId }
            assertEquals(Sms.MESSAGE_TYPE_FAILED, stored.type)
        }
    }
}
