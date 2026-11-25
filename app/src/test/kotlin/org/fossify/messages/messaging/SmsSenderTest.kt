package org.fossify.messages.messaging

import android.app.Application
import android.net.Uri
import android.provider.Telephony.Sms
import android.telephony.SmsManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.receivers.SendStatusReceiver
import org.fossify.messages.receivers.SmsStatusDeliveredReceiver
import org.fossify.messages.receivers.SmsStatusSentReceiver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSmsManager

@RunWith(AndroidJUnit4::class)
class SmsSenderTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val sender = SmsSender(app)
    private val messageUri = Uri.parse("content://sms/42")
    // SmsManager.getDefault() needs the ISms system service, which Robolectric lacks.
    private val defaultSubId = 1

    private val defaultSmsManager get() = shadowOf(SmsManager.getSmsManagerForSubscriptionId(defaultSubId))

    @Before
    fun setUp() {
        resetSmsManagerCache()
        defaultSmsManager.clearLastSentMultipartTextMessageParams()
    }

    private fun send(
        destination: String = "5551234",
        body: String = "hello",
        subId: Int = defaultSubId,
        deliveryReport: Boolean = false,
    ) = sender.sendMessage(subId, destination, body, null, deliveryReport, messageUri)

    private fun lastSent(manager: ShadowSmsManager = defaultSmsManager) =
        manager.lastSentMultipartTextMessageParams

    @Test
    fun `strips separators from the destination number`() {
        send(destination = "+1 (801) 555-1212")
        assertEquals("+18015551212", lastSent().destinationAddress)
    }

    @Test
    fun `rejects an empty body without sending`() {
        assertThrows(IllegalArgumentException::class.java) { send(body = "") }
        assertNull(lastSent())
    }

    @Test
    fun `rejects a destination made only of separators`() {
        val e = assertThrows(SmsException::class.java) { send(destination = " - ( ) ") }
        assertEquals(SmsException.EMPTY_DESTINATION_ADDRESS, e.errorCode)
        assertNull(lastSent())
    }

    @Test
    fun `short message is sent as a single part with a sent status intent`() {
        send(body = "hello")

        val params = lastSent()
        assertEquals(listOf("hello"), params.parts)
        assertEquals(1, params.sentIntents.size)
        assertEquals(listOf(null), params.deliveryIntents)

        val sentIntent = shadowOf(params.sentIntents.single()).savedIntent
        assertEquals(SendStatusReceiver.SMS_SENT_ACTION, sentIntent.action)
        assertEquals(messageUri, sentIntent.data)
        assertEquals(SmsStatusSentReceiver::class.java.name, sentIntent.component?.className)
    }

    @Test
    fun `requests a delivery report only when asked`() {
        send(deliveryReport = true)

        val deliveryIntent = shadowOf(lastSent().deliveryIntents.single()).savedIntent
        assertEquals(SendStatusReceiver.SMS_DELIVERED_ACTION, deliveryIntent.action)
        assertEquals(messageUri, deliveryIntent.data)
        assertEquals(SmsStatusDeliveredReceiver::class.java.name, deliveryIntent.component?.className)
    }

    @Test
    fun `long message is split into parts with a sent intent each and one delivery report`() {
        val body = "a".repeat(400)
        send(body = body, deliveryReport = true)

        val params = lastSent()
        assertEquals(3, params.parts.size)
        assertEquals(body, params.parts.joinToString(""))
        assertEquals(3, params.sentIntents.size)
        assertEquals(3, params.sentIntents.toSet().size)
        assertNull(params.deliveryIntents[0])
        assertNull(params.deliveryIntents[1])
        assertNotNull(params.deliveryIntents[2])
        params.sentIntents.forEach { assertEquals(messageUri, shadowOf(it).savedIntent.data) }
    }

    @Test
    fun `status intents carry the subscription id`() {
        val subId = 3
        send(subId = subId, deliveryReport = true)

        val params = lastSent(shadowOf(SmsManager.getSmsManagerForSubscriptionId(subId)))
        val sentIntent = shadowOf(params.sentIntents.single()).savedIntent
        val deliveryIntent = shadowOf(params.deliveryIntents.single()).savedIntent
        assertEquals(subId, sentIntent.getIntExtra(SendStatusReceiver.EXTRA_SUB_ID, 0))
        assertEquals(subId, deliveryIntent.getIntExtra(SendStatusReceiver.EXTRA_SUB_ID, 0))
    }

    @Test
    fun `sends through the sms manager of the chosen subscription`() {
        val subManager = shadowOf(SmsManager.getSmsManagerForSubscriptionId(7))
        subManager.clearLastSentMultipartTextMessageParams()

        send(subId = 7)

        assertEquals("5551234", lastSent(subManager).destinationAddress)
        assertNull(lastSent())
    }

    @Test
    fun `sent intents of different messages do not overwrite each other`() {
        val otherUri = Uri.parse("${Sms.CONTENT_URI}/43")
        send()
        val first = lastSent().sentIntents.single()
        sender.sendMessage(defaultSubId, "5551234", "hello", null, false, otherUri)
        val second = lastSent().sentIntents.single()

        assertEquals(messageUri, shadowOf(first).savedIntent.data)
        assertEquals(otherUri, shadowOf(second).savedIntent.data)
    }
}
