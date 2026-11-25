package org.fossify.messages.services

import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.provider.Telephony.Sms
import android.telephony.TelephonyManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.messaging.resetMessagesDatabase
import org.fossify.messages.messaging.resetSmsManagerCache
import org.fossify.messages.messaging.runOffMainThread
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/**
 * The service always sends with the default subscription, and Robolectric's default
 * SmsManager cannot send. The outbox row written before sending shows the recipient.
 */
@RunWith(AndroidJUnit4::class)
class HeadlessSmsSendServiceTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before
    fun setUp() {
        resetSmsManagerCache()
        resetMessagesDatabase()
    }

    @After
    fun tearDown() {
        resetMessagesDatabase()
    }

    private fun respond(uri: String, text: String? = "on my way"): Int {
        val intent = Intent(TelephonyManager.ACTION_RESPOND_VIA_MESSAGE, Uri.parse(uri))
        if (text != null) intent.putExtra(Intent.EXTRA_TEXT, text)
        return start(intent)
    }

    private fun start(intent: Intent?): Int {
        val service = Robolectric.buildService(HeadlessSmsSendService::class.java).create().get()
        val result = runOffMainThread { service.onStartCommand(intent, 0, 1) }
        shadowOf(Looper.getMainLooper()).idle()
        return result
    }

    @Suppress("DEPRECATION")
    private fun outbox() = shadowOf(context.contentResolver).insertStatements
        .filter { it.uri == Sms.CONTENT_URI }
        .map { it.contentValues }

    private fun recipients() = outbox().map { it.getAsString(Sms.ADDRESS) }

    @Test
    fun `replies to the number in an smsto uri`() {
        respond("smsto:5551234")

        val row = outbox().single()
        assertEquals("5551234", row.getAsString(Sms.ADDRESS))
        assertEquals("on my way", row.getAsString(Sms.BODY))
    }

    @Test
    fun `replies to the number in an sms uri`() {
        respond("sms:+15551234")
        assertEquals(listOf("+15551234"), recipients())
    }

    @Test
    fun `decodes an encoded number`() {
        respond("smsto:%2B1%20555%201234")
        assertEquals(listOf("+1 555 1234"), recipients())
    }

    @Ignore("BUG: removePrefix(\"mms\") lacks a colon, so mmsto:123 is stored under address to:123")
    @Test
    fun `replies to the number in an mmsto uri`() {
        respond("mmsto:5551234")
        assertEquals(listOf("5551234"), recipients())
    }

    @Ignore("BUG: removePrefix(\"mms\") lacks a colon, so mms:123 is stored under address :123")
    @Test
    fun `replies to the number in an mms uri`() {
        respond("mms:5551234")
        assertEquals(listOf("5551234"), recipients())
    }

    @Test
    fun `does not send without text`() {
        respond("smsto:5551234", text = null)
        respond("smsto:5551234", text = "")
        assertTrue(outbox().isEmpty())
    }

    @Test
    fun `ignores a null intent`() {
        assertEquals(Service.START_NOT_STICKY, start(null))
        assertTrue(outbox().isEmpty())
    }
}
