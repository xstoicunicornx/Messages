package org.fossify.messages.messaging

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Looper
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import android.telephony.SmsManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.klinker.android.send_message.Settings
import org.fossify.messages.R
import org.fossify.messages.extensions.config
import org.fossify.messages.extensions.messagesDB
import org.fossify.messages.models.Attachment
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowToast

@RunWith(AndroidJUnit4::class)
class MessagingTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val subId = 1
    private val smsManager get() = shadowOf(SmsManager.getSmsManagerForSubscriptionId(subId))
    private val resolver get() = shadowOf(context.contentResolver)
    private val attachment = Attachment(null, 0, "content://media/1", "image/png", 0, 0, "a.png")

    @Before
    fun setUp() {
        resetSmsManagerCache()
        resetMessagesDatabase()
        smsManager.clearLastSentMultipartTextMessageParams()
        context.config.sendLongMessageMMS = false
        context.config.sendGroupMessageMMS = false
        context.config.enableDeliveryReports = false
    }

    @After
    fun tearDown() {
        resetMessagesDatabase()
    }

    private fun send(text: String, addresses: List<String>) {
        runOffMainThread { context.sendMessageCompat(text, addresses, subId, emptyList()) }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Suppress("DEPRECATION")
    private fun smsInserts() = resolver.insertStatements
        .filter { it.uri == Sms.CONTENT_URI }
        .map { it.contentValues }

    private fun outboxAddresses() = smsInserts()
        .filter { it.getAsInteger(Sms.TYPE) == Sms.MESSAGE_TYPE_OUTBOX }
        .map { it.getAsString(Sms.ADDRESS) }

    private fun settings(group: Boolean = false, longAsMms: Boolean = false): Settings {
        context.config.sendGroupMessageMMS = group
        context.config.sendLongMessageMMS = longAsMms
        return context.getSendMessageSettings()
    }

    @Test
    fun `single recipient text is sent as sms and persisted to the outbox`() {
        send("hello", listOf("5551234"))

        val row = smsInserts().single()
        assertEquals("5551234", row.getAsString(Sms.ADDRESS))
        assertEquals("hello", row.getAsString(Sms.BODY))
        assertEquals(Sms.MESSAGE_TYPE_OUTBOX, row.getAsInteger(Sms.TYPE))
        assertEquals(subId, row.getAsInteger(Sms.SUBSCRIPTION_ID))

        val sent = smsManager.lastSentMultipartTextMessageParams
        assertEquals("5551234", sent.destinationAddress)
        assertEquals(listOf("hello"), sent.parts)
        val sentIntent = shadowOf(sent.sentIntents.single()).savedIntent
        assertTrue(sentIntent.data.toString().startsWith("${Sms.CONTENT_URI}/"))
    }

    @Test
    fun `group message without group mms sends a separate sms to each recipient`() {
        send("hi all", listOf("111", "222"))

        assertEquals(listOf("111", "222"), outboxAddresses())
        assertEquals("222", smsManager.lastSentMultipartTextMessageParams.destinationAddress)

        val summary = smsInserts().single { it.getAsInteger(Sms.TYPE) == Sms.MESSAGE_TYPE_SENT }
        assertEquals("111|222", summary.getAsString(Sms.ADDRESS))
    }

    @Test
    fun `duplicate recipients receive the sms once`() {
        send("hello", listOf("111", "111"))

        assertEquals(listOf("111"), outboxAddresses())
        assertTrue(smsInserts().none { it.getAsInteger(Sms.TYPE) == Sms.MESSAGE_TYPE_SENT })
    }

    @Test
    fun `group message with group mms enabled is not sent as sms`() {
        context.config.sendGroupMessageMMS = true
        send("hi all", listOf("111", "222"))

        assertTrue(outboxAddresses().isEmpty())
        assertNull(smsManager.lastSentMultipartTextMessageParams)
    }

    @Test
    fun `single recipient is sent as sms even with group mms enabled`() {
        context.config.sendGroupMessageMMS = true
        send("hello", listOf("111"))

        assertEquals(listOf("111"), outboxAddresses())
    }

    @Test
    fun `long text is sent as multipart sms when long mms is disabled`() {
        send("a".repeat(200), listOf("111"))

        assertEquals(2, smsManager.lastSentMultipartTextMessageParams.parts.size)
    }

    @Test
    fun `delivery report setting requests a delivery report`() {
        context.config.enableDeliveryReports = true
        send("hello", listOf("111"))

        assertNotNull(smsManager.lastSentMultipartTextMessageParams.deliveryIntents.single())
    }

    @Test
    fun `empty destination shows an error and marks the message as failed`() {
        send("hello", listOf("--"))

        assertEquals(context.getString(R.string.empty_destination_address), ShadowToast.getTextOfLatestToast())
        @Suppress("DEPRECATION")
        val update = resolver.updateStatements.single()
        assertTrue(update.uri.toString().startsWith("${Sms.CONTENT_URI}/"))
        assertEquals(Sms.MESSAGE_TYPE_FAILED, update.contentValues.getAsInteger(Sms.TYPE))
        assertNull(smsManager.lastSentMultipartTextMessageParams)
    }

    @Test
    fun `failure to persist the message shows an error and does not send`() {
        Robolectric.setupContentProvider(RejectingSmsProvider::class.java, "sms")
        send("hello", listOf("111"))

        assertEquals(context.getString(R.string.unable_to_save_message), ShadowToast.getTextOfLatestToast())
        assertNull(smsManager.lastSentMultipartTextMessageParams)
    }

    private fun resend(messageId: Long, messageIsMms: Boolean) {
        runOffMainThread {
            context.sendMessageCompat("retry", listOf("5551234"), subId, emptyList(), messageId, messageIsMms)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `resending a failed sms as sms reuses its row`() {
        resend(messageId = 3L, messageIsMms = false)

        @Suppress("DEPRECATION")
        val update = resolver.updateStatements.single()
        assertEquals(Sms.CONTENT_URI, update.uri)
        assertEquals(listOf("3"), update.selectionArgs.toList())
        @Suppress("DEPRECATION")
        assertTrue(resolver.deleteStatements.isEmpty())
    }

    @Test
    fun `resending a failed mms as sms leaves the sms with that id alone and deletes the mms`() {
        resend(messageId = 3L, messageIsMms = true)

        @Suppress("DEPRECATION")
        assertTrue(resolver.updateStatements.isEmpty())
        assertEquals("retry", smsInserts().single().getAsString(Sms.BODY))
        @Suppress("DEPRECATION")
        val delete = resolver.deleteStatements.single()
        assertEquals(Mms.CONTENT_URI, delete.uri)
        assertEquals(listOf("3"), delete.selectionArgs.toList())
    }

    @Test
    fun `resending a failed mms as sms from the main thread removes the cached mms`() {
        val failedMms = scheduledMessage(id = 3L, millis = 0L, isScheduled = false).copy(isMMS = true)
        runOffMainThread { context.messagesDB.insertOrUpdate(failedMms) }

        // the send button calls this on the main thread
        context.sendMessageCompat("retry", listOf("5551234"), subId, emptyList(), 3L, true)

        val deadline = System.currentTimeMillis() + 5_000
        while (runOffMainThread { context.messagesDB.getAll() }.isNotEmpty() &&
            System.currentTimeMillis() < deadline
        ) {
            Thread.sleep(10)
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(runOffMainThread { context.messagesDB.getAll() }.isEmpty())
        assertNull(ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `plain text to one recipient is sent as sms`() {
        val settings = settings(group = true, longAsMms = true)
        assertFalse(context.shouldSendAsMms("hi", listOf("111"), emptyList(), settings))
    }

    @Test
    fun `any attachment forces mms`() {
        assertTrue(context.shouldSendAsMms("", listOf("111"), listOf(attachment), settings()))
    }

    @Test
    fun `group message is mms only when group mms is enabled`() {
        val group = listOf("111", "222")
        assertTrue(context.shouldSendAsMms("hi", group, emptyList(), settings(group = true)))
        assertFalse(context.shouldSendAsMms("hi", group, emptyList(), settings(group = false)))
    }

    @Test
    fun `long text is mms only when long mms is enabled`() {
        val text = "a".repeat(161)
        assertTrue(context.shouldSendAsMms(text, listOf("111"), emptyList(), settings(longAsMms = true)))
        assertFalse(context.shouldSendAsMms(text, listOf("111"), emptyList(), settings(longAsMms = false)))
    }

    @Test
    fun `duplicate recipients do not make a group mms`() {
        assertFalse(context.shouldSendAsMms("hi", listOf("111", "111"), emptyList(), settings(group = true)))
    }

    @Test
    fun `isLongMmsMessage counts sms pages and respects the setting`() {
        context.config.sendLongMessageMMS = true
        assertFalse(context.isLongMmsMessage("a".repeat(160)))
        assertTrue(context.isLongMmsMessage("a".repeat(161)))
        assertFalse(context.isLongMmsMessage("ж".repeat(70)))
        assertTrue(context.isLongMmsMessage("ж".repeat(71)))

        context.config.sendLongMessageMMS = false
        assertFalse(context.isLongMmsMessage("a".repeat(1000)))
    }

    @Test
    fun `short codes are addresses with letters but not emails`() {
        assertTrue(isShortCodeWithLetters("AMAZON"))
        assertFalse(isShortCodeWithLetters("12345"))
        assertFalse(isShortCodeWithLetters("+1 555 1234"))
        assertFalse(isShortCodeWithLetters("someone@example.com"))
    }

    class RejectingSmsProvider : ContentProvider() {
        override fun onCreate() = true
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun query(
            uri: Uri, projection: Array<out String>?, selection: String?,
            selectionArgs: Array<out String>?, sortOrder: String?
        ): Cursor? = null

        override fun getType(uri: Uri): String? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun update(
            uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?
        ) = 0
    }
}
