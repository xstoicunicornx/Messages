package org.fossify.messages.helpers

import android.content.Context
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.helpers.BackupFixtures.FROM
import org.fossify.messages.helpers.BackupFixtures.TO
import org.fossify.messages.helpers.BackupFixtures.imageBytes
import org.fossify.messages.helpers.BackupFixtures.imagePart
import org.fossify.messages.helpers.BackupFixtures.mms
import org.fossify.messages.helpers.BackupFixtures.sms
import org.fossify.messages.helpers.BackupFixtures.textPart
import org.fossify.messages.helpers.FakeTelephonyProvider.Companion.ADDR_TABLE
import org.fossify.messages.helpers.FakeTelephonyProvider.Companion.PART_TABLE
import org.fossify.messages.helpers.FakeTelephonyProvider.Companion.PDU_TABLE
import org.fossify.messages.helpers.FakeTelephonyProvider.Companion.SMS_TABLE
import org.fossify.messages.models.MmsAddress
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MessagesWriterTest {
    private lateinit var provider: FakeTelephonyProvider
    private lateinit var writer: MessagesWriter

    @Before
    fun setUp() {
        provider = FakeTelephonyProvider.install()
        writer = MessagesWriter(ApplicationProvider.getApplicationContext<Context>())
    }

    @Test
    fun `writes every sms field into the thread of its address`() {
        val backup = sms()
        writer.writeSmsMessage(backup)

        val row = provider.rows(SMS_TABLE).single()
        assertEquals(provider.threadIdFor(listOf(backup.address)), row[Sms.THREAD_ID])
        assertEquals(
            mapOf(
                Sms.SUBSCRIPTION_ID to 2L,
                Sms.ADDRESS to "+15551234567",
                Sms.BODY to "Grüße 👋",
                Sms.DATE to 1704100000000L,
                Sms.DATE_SENT to 1704099999990L,
                Sms.LOCKED to 1L,
                Sms.PROTOCOL to 0L,
                Sms.READ to 1L,
                Sms.STATUS to -1L,
                Sms.TYPE to 1L,
                Sms.SERVICE_CENTER to "+15550000000",
            ),
            row - "_id" - Sms.THREAD_ID
        )
    }

    @Test
    fun `keeps null sms body as null`() {
        writer.writeSmsMessage(sms(body = null))
        assertEquals(null, provider.rows(SMS_TABLE).single()[Sms.BODY])
    }

    @Test
    fun `does not duplicate an sms that already exists`() {
        writer.writeSmsMessage(sms())
        writer.writeSmsMessage(sms())
        assertEquals(1, provider.rows(SMS_TABLE).size)
    }

    @Test
    fun `sms differing in date, address or type are all written`() {
        writer.writeSmsMessage(sms())
        writer.writeSmsMessage(sms(date = 1))
        writer.writeSmsMessage(sms(address = "+15557654321"))
        writer.writeSmsMessage(sms(type = Sms.MESSAGE_TYPE_SENT))
        assertEquals(4, provider.rows(SMS_TABLE).size)
    }

    @Test
    fun `writes every mms field, part and address`() {
        writer.writeMmsMessage(mms())

        val pdu = provider.rows(PDU_TABLE).single()
        assertEquals(provider.threadIdFor(listOf("+15551234567")), pdu[Mms.THREAD_ID])
        assertEquals(
            mapOf(
                Mms.CREATOR to null,
                Mms.CONTENT_TYPE to "application/vnd.wap.multipart.related",
                Mms.DELIVERY_REPORT to 129L,
                Mms.DATE to 1704100500L,
                Mms.DATE_SENT to 1704100490L,
                Mms.LOCKED to 0L,
                Mms.MESSAGE_TYPE to 132L,
                Mms.MESSAGE_BOX to 1L,
                Mms.READ to 1L,
                Mms.READ_REPORT to 129L,
                Mms.SEEN to 1L,
                Mms.TEXT_ONLY to 0L,
                Mms.STATUS to 128L,
                Mms.SUBJECT to "Тема",
                Mms.SUBJECT_CHARSET to 106L,
                Mms.SUBSCRIPTION_ID to 1L,
                Mms.TRANSACTION_ID to "T18c9a",
            ),
            pdu - "_id" - Mms.THREAD_ID
        )

        val messageId = pdu["_id"]
        val parts = provider.rows(PART_TABLE)
        assertEquals(listOf(messageId, messageId), parts.map { it[Mms.Part.MSG_ID] })
        assertEquals(listOf("text/plain", "image/png"), parts.map { it[Mms.Part.CONTENT_TYPE] })
        assertEquals(listOf("Look 📷", null), parts.map { it[Mms.Part.TEXT] })
        assertEquals(listOf(0L, 1L), parts.map { it[Mms.Part.SEQ] })
        val image = parts[1]
        assertEquals("attachment", image[Mms.Part.CONTENT_DISPOSITION])
        assertEquals("<image_0>", image[Mms.Part.CONTENT_ID])
        assertEquals("image_0.png", image[Mms.Part.CONTENT_LOCATION])
        assertEquals("image_0.png", image[Mms.Part.FILENAME])
        assertEquals("image_0.png", image[Mms.Part.NAME])

        val addresses = provider.rows(ADDR_TABLE)
        assertEquals(listOf(messageId, messageId), addresses.map { it[Mms.Addr.MSG_ID] })
        assertEquals(listOf("+15551234567", "insert-address-token"), addresses.map { it[Mms.Addr.ADDRESS] })
        assertEquals(listOf(FROM.toLong(), TO.toLong()), addresses.map { it[Mms.Addr.TYPE] })
        assertEquals(listOf(106L, 106L), addresses.map { it[Mms.Addr.CHARSET] })
    }

    @Test
    fun `stores decoded attachment bytes and no file for text parts`() {
        writer.writeMmsMessage(mms())

        val (text, image) = provider.rows(PART_TABLE).map { it["_id"] as Long }
        assertArrayEquals(imageBytes, provider.partFile(image).readBytes())
        assertFalse(provider.partFile(text).exists())
    }

    @Test
    fun `sent mms goes into the thread of its recipient`() {
        writer.writeMmsMessage(
            mms(
                messageBox = Mms.MESSAGE_BOX_SENT,
                addresses = listOf(
                    MmsAddress("insert-address-token", FROM, 106),
                    MmsAddress("+15557654321", TO, 106),
                ),
            )
        )
        assertEquals(provider.threadIdFor(listOf("+15557654321")), provider.rows(PDU_TABLE).single()[Mms.THREAD_ID])
    }

    @Test
    fun `sent group mms goes into the thread of all its recipients`() {
        writer.writeMmsMessage(
            mms(
                messageBox = Mms.MESSAGE_BOX_SENT,
                addresses = listOf(
                    MmsAddress("insert-address-token", FROM, 106),
                    MmsAddress("+15557654321", TO, 106),
                    MmsAddress("+15559999999", TO, 106),
                ),
            )
        )
        assertEquals(
            provider.threadIdFor(listOf("+15557654321", "+15559999999")),
            provider.rows(PDU_TABLE).single()[Mms.THREAD_ID]
        )
    }

    @Test
    fun `mms without an address for its thread is not written`() {
        writer.writeMmsMessage(mms(addresses = listOf(MmsAddress("+15551234567", TO, 106))))
        assertEquals(0, provider.rows(PDU_TABLE).size)
        assertEquals(0, provider.rows(PART_TABLE).size)
    }

    @Test
    fun `writing the same mms twice does not duplicate it, its parts or its addresses`() {
        writer.writeMmsMessage(mms())
        writer.writeMmsMessage(mms())
        assertEquals(1, provider.rows(PDU_TABLE).size)
        assertEquals(2, provider.rows(PART_TABLE).size)
        assertEquals(2, provider.rows(ADDR_TABLE).size)
    }

    @Test
    fun `writing the same mms twice does not duplicate parts without content location or id`() {
        val backup = mms(parts = listOf(textPart(contentLocation = null, contentId = null), imagePart()))
        writer.writeMmsMessage(backup)
        writer.writeMmsMessage(backup)
        assertEquals(2, provider.rows(PART_TABLE).size)
    }

    @Test
    fun `parts that differ only in their file contents are all written`() {
        fun bare(bytes: ByteArray) =
            imagePart(bytes).copy(contentId = null, contentLocation = null, filename = null, name = null)
        val first = ByteArray(10) { 1 }
        val second = ByteArray(10) { 2 }
        val backup = mms(parts = listOf(bare(first), bare(second)))
        writer.writeMmsMessage(backup)
        writer.writeMmsMessage(backup)

        val partIds = provider.rows(PART_TABLE).map { it["_id"] as Long }
        assertEquals(2, partIds.size)
        assertArrayEquals(first, provider.partFile(partIds[0]).readBytes())
        assertArrayEquals(second, provider.partFile(partIds[1]).readBytes())
    }

}
