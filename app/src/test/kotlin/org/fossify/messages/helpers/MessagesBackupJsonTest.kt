package org.fossify.messages.helpers

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.fossify.messages.models.BackupType
import org.fossify.messages.models.MessagesBackup
import org.fossify.messages.models.MmsAddress
import org.fossify.messages.models.MmsBackup
import org.fossify.messages.models.MmsPart
import org.fossify.messages.models.SmsBackup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Base64

class MessagesBackupJsonTest {

    private fun encode(messages: List<MessagesBackup>): String {
        val output = ByteArrayOutputStream()
        MessagesBackupJson.encode(messages, output)
        return output.toString(Charsets.UTF_8.name())
    }

    private fun decode(json: String) = MessagesBackupJson.decode(json.byteInputStream())

    private fun roundTrip(messages: List<MessagesBackup>) = decode(encode(messages))

    private val binaryData = ByteArray(256) { it.toByte() }

    private val sms = SmsBackup(
        subscriptionId = 2,
        address = "+15551234567",
        body = "Grüße 👋 \"quoted\" \\ backslash\nsecond line\t\u0000",
        date = Long.MAX_VALUE,
        dateSent = 1704099990000,
        locked = 1,
        protocol = "0",
        read = 1,
        status = -1,
        type = 1,
        serviceCenter = "+15550000000",
    )

    private val mms = MmsBackup(
        creator = "org.fossify.messages",
        contentType = "application/vnd.wap.multipart.related",
        deliveryReport = 129,
        date = 1704100500,
        dateSent = 1704100490,
        locked = 0,
        messageType = 132,
        messageBox = 1,
        read = 1,
        readReport = 129,
        seen = 1,
        textOnly = 0,
        status = "128",
        subject = "Тема",
        subjectCharSet = "106",
        subscriptionId = 1,
        transactionId = "T18c9a",
        addresses = listOf(
            MmsAddress(address = "+15551234567", type = 137, charset = 106),
            MmsAddress(address = "+15557654321", type = 151, charset = 106),
        ),
        parts = listOf(
            MmsPart(
                contentDisposition = null,
                charset = "106",
                contentId = "<text_0>",
                contentLocation = "text_0.txt",
                contentType = "text/plain",
                ctStart = null,
                ctType = null,
                filename = null,
                name = null,
                sequenceOrder = 0,
                text = "日本語のテキスト",
                data = "",
            ),
            MmsPart(
                contentDisposition = "attachment",
                charset = null,
                contentId = "<image_0>",
                contentLocation = "image_0.png",
                contentType = "image/png",
                ctStart = "<smil>",
                ctType = "application/smil",
                filename = "image_0.png",
                name = "image_0.png",
                sequenceOrder = 1,
                text = null,
                data = Base64.getMimeEncoder().encodeToString(binaryData),
            ),
        ),
    )

    @Test
    fun `sms and mms survive a round trip in order`() {
        val messages = listOf(sms, mms, sms.copy(address = "other"))
        assertEquals(messages, roundTrip(messages))
    }

    @Test
    fun `null and empty fields survive a round trip`() {
        val messages = listOf(
            sms.copy(body = null, protocol = null, serviceCenter = null),
            sms.copy(body = ""),
            mms.copy(
                creator = null,
                contentType = null,
                status = null,
                subject = null,
                subjectCharSet = null,
                transactionId = null,
                addresses = emptyList(),
                parts = emptyList(),
            ),
        )
        assertEquals(messages, roundTrip(messages))
    }

    @Test
    fun `binary part data is preserved byte for byte`() {
        val part = (roundTrip(listOf(mms)).single() as MmsBackup).parts[1]
        assertEquals(binaryData.toList(), Base64.getMimeDecoder().decode(part.data).toList())
    }

    @Test
    fun `empty backup round trips`() {
        assertEquals(emptyList<MessagesBackup>(), roundTrip(emptyList()))
    }

    @Test
    fun `every exported message carries its backup type`() {
        val array = Json.parseToJsonElement(encode(listOf(sms, mms))).jsonArray
        assertEquals(
            listOf("sms", "mms"),
            array.map { it.jsonObject["backupType"]!!.jsonPrimitive.content }
        )
    }

    @Test
    fun `existing backup files still parse`() {
        val messages = javaClass.classLoader!!.getResourceAsStream("backups/messages-backup.json").use {
            MessagesBackupJson.decode(it)
        }

        assertEquals(listOf(BackupType.SMS, BackupType.SMS, BackupType.MMS), messages.map { it.backupType })
        val first = messages[0] as SmsBackup
        assertEquals(
            SmsBackup(
                subscriptionId = 3,
                address = "+15551234567",
                body = "Grüße ✓ \"quoted\"\nnew line",
                date = 1704100000000,
                dateSent = 1704099990000,
                locked = 1,
                protocol = "0",
                read = 1,
                status = -1,
                type = 1,
                serviceCenter = "+15550000000",
            ),
            first
        )
        val second = messages[1] as SmsBackup
        assertEquals(null, second.body)
        assertEquals(null, second.serviceCenter)

        val mms = messages[2] as MmsBackup
        assertEquals("Photos", mms.subject)
        assertEquals(2, mms.messageBox)
        assertEquals(listOf(137, 151), mms.addresses.map { it.type })
        assertEquals("+15557654321", mms.addresses[1].address)
        assertEquals(listOf("text/plain", "image/png"), mms.parts.map { it.contentType })
        assertEquals("Look 📷", mms.parts[0].text)
        assertEquals("<image_0>", mms.parts[1].contentId)
        assertEquals(1, mms.parts[1].sequenceOrder)
        assertEquals("iVBORw0KGgo=\n", mms.parts[1].data)
    }

    @Test
    fun `entries without a known backup type are rejected`() {
        assertThrows(SerializationException::class.java) {
            decode("""[{"address":"1","body":"hi"}]""")
        }
        assertThrows(SerializationException::class.java) {
            decode("""[{"backupType":"rcs"}]""")
        }
    }

    @Test
    fun `malformed json is rejected with a serialization error`() {
        assertThrows(SerializationException::class.java) { decode("""[{"backupType":"sms",""") }
        assertThrows(SerializationException::class.java) { decode("""{"sms":[],"mms":[]}""") }
        assertThrows(SerializationException::class.java) { decode("<?xml version='1.0'?><smses/>") }
    }

    @Test
    fun `withoutSubscriptionIds only resets the subscription id`() {
        val result = listOf(sms, mms).withoutSubscriptionIds()
        assertEquals(listOf(sms.copy(subscriptionId = -1), mms.copy(subscriptionId = -1)), result)
    }
}
