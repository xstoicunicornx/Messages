package org.fossify.messages.messaging

import android.app.Activity
import android.content.Context
import android.telephony.SmsManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SendingErrorsTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `successful sms has no error`() {
        assertNull(context.getSmsSendingError(Activity.RESULT_OK))
        assertNull(context.getSmsSendingError(Activity.RESULT_OK, errorCode = 5, noDefault = true))
    }

    @Test
    fun `sms error includes the result code`() {
        assertEquals(
            "Message not sent. Check airplane mode (S${SmsManager.RESULT_ERROR_RADIO_OFF})",
            context.getSmsSendingError(SmsManager.RESULT_ERROR_RADIO_OFF)
        )
    }

    @Test
    fun `sms error includes the radio error code when there is one`() {
        assertEquals(
            "Message not sent. Check airplane mode (S${SmsManager.RESULT_ERROR_RADIO_OFF}/17)",
            context.getSmsSendingError(SmsManager.RESULT_ERROR_RADIO_OFF, errorCode = 17)
        )
    }

    @Test
    fun `missing default sim overrides the result code message`() {
        val code = SmsManager.RESULT_ERROR_GENERIC_FAILURE
        assertEquals(
            "Message not sent: choose a SIM for messages (S$code)",
            context.getSmsSendingError(code, noDefault = true)
        )
    }

    @Test
    fun `unknown sms result codes fall back to a generic message`() {
        assertEquals("Message not sent (S12345)", context.getSmsSendingError(12345))
        val generic = SmsManager.RESULT_ERROR_GENERIC_FAILURE
        assertEquals("Message not sent (S$generic)", context.getSmsSendingError(generic))
    }

    @Test
    fun `successful mms has no error`() {
        assertNull(context.getMmsSendingError(Activity.RESULT_OK, httpStatus = 500))
    }

    @Test
    fun `mms error includes the result code and http status when there is one`() {
        val code = SmsManager.MMS_ERROR_DATA_DISABLED
        assertEquals(
            "Message not sent. Check mobile data settings (M$code)",
            context.getMmsSendingError(code)
        )
        assertEquals(
            "Message not sent. Check mobile data settings (M$code/404)",
            context.getMmsSendingError(code, httpStatus = 404)
        )
    }

    @Test
    fun `unknown mms result codes fall back to a generic message`() {
        assertEquals("Message not sent (M999)", context.getMmsSendingError(999))
    }
}
