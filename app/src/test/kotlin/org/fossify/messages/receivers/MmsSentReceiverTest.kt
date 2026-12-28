package org.fossify.messages.receivers

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import android.telephony.SmsManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.R
import org.fossify.messages.messaging.resetMessagesDatabase
import org.fossify.messages.messaging.runOffMainThread
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowToast
import java.io.File

@RunWith(AndroidJUnit4::class)
class MmsSentReceiverTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val mmsUri = Uri.parse("${Mms.CONTENT_URI}/7")

    @Before
    fun setUp() {
        resetMessagesDatabase()
    }

    @After
    fun tearDown() {
        resetMessagesDatabase()
    }

    private fun sentIntent() = Intent().putExtra("content_uri", mmsUri.toString())

    private fun receive(intent: Intent, resultCode: Int) {
        runOffMainThread { MmsSentReceiver().updateAndroidDatabase(context, intent, resultCode) }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Suppress("DEPRECATION")
    private val resolver get() = shadowOf(context.contentResolver)

    @Test
    fun `success moves the mms to the sent box without an error`() {
        receive(sentIntent(), Activity.RESULT_OK)

        @Suppress("DEPRECATION")
        val update = resolver.updateStatements.single()
        assertEquals(mmsUri, update.uri)
        assertEquals(Mms.MESSAGE_BOX_SENT, update.contentValues.getAsInteger(Mms.MESSAGE_BOX))
        assertNull(ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `failure moves the mms to the failed box and shows the error`() {
        val intent = sentIntent().putExtra(SmsManager.EXTRA_MMS_HTTP_STATUS, 503)
        receive(intent, SmsManager.MMS_ERROR_HTTP_FAILURE)

        @Suppress("DEPRECATION")
        val update = resolver.updateStatements.single()
        assertEquals(Mms.MESSAGE_BOX_FAILED, update.contentValues.getAsInteger(Mms.MESSAGE_BOX))
        val expected = context.getString(
            R.string.mms_sending_error_http_details,
            context.getString(R.string.mms_error_http),
            SmsManager.MMS_ERROR_HTTP_FAILURE,
            503
        )
        assertEquals(expected, ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `resent message deletes the original failed mms`() {
        val intent = sentIntent().putExtra(MmsSentReceiver.EXTRA_ORIGINAL_RESENT_MESSAGE_ID, 3L)
        receive(intent, Activity.RESULT_OK)

        @Suppress("DEPRECATION")
        val delete = resolver.deleteStatements.single()
        assertEquals(Mms.CONTENT_URI, delete.uri)
        assertEquals(listOf("3"), delete.selectionArgs.toList())
    }

    @Test
    fun `failed sms resent as mms deletes the original sms`() {
        val intent = sentIntent()
            .putExtra(MmsSentReceiver.EXTRA_ORIGINAL_RESENT_MESSAGE_ID, 3L)
            .putExtra(MmsSentReceiver.EXTRA_ORIGINAL_RESENT_MESSAGE_IS_MMS, false)
        receive(intent, Activity.RESULT_OK)

        @Suppress("DEPRECATION")
        val delete = resolver.deleteStatements.single()
        assertEquals(Sms.CONTENT_URI, delete.uri)
        assertEquals(listOf("3"), delete.selectionArgs.toList())
    }

    @Test
    fun `new message deletes nothing`() {
        receive(sentIntent(), Activity.RESULT_OK)

        @Suppress("DEPRECATION")
        assertTrue(resolver.deleteStatements.isEmpty())
    }

    @Test
    fun `temporary pdu file is removed`() {
        val file = File.createTempFile("mms", ".pdu", context.cacheDir)
        receive(sentIntent().putExtra("file_path", file.absolutePath), Activity.RESULT_OK)

        assertFalse(file.exists())
    }
}
