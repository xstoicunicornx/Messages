package org.fossify.messages.helpers

import android.content.ContentValues
import android.content.Context
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.helpers.BackupFixtures.FROM
import org.fossify.messages.helpers.BackupFixtures.TO
import org.fossify.messages.helpers.BackupFixtures.imageBytes
import org.fossify.messages.helpers.FakeTelephonyProvider.Companion.ADDR_TABLE
import org.fossify.messages.helpers.FakeTelephonyProvider.Companion.PART_TABLE
import org.fossify.messages.helpers.FakeTelephonyProvider.Companion.PDU_TABLE
import org.fossify.messages.helpers.FakeTelephonyProvider.Companion.SMS_TABLE
import org.fossify.messages.models.MessagesBackup
import org.fossify.messages.models.MmsAddress
import org.fossify.messages.models.MmsBackup
import org.fossify.messages.models.MmsPart
import org.fossify.messages.models.SmsBackup
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MessagesReaderTest {
    private lateinit var provider: FakeTelephonyProvider

    @Before
    fun setUp() {
        provider = FakeTelephonyProvider.install()
    }

    private fun insert(table: String, vararg values: Pair<String, Any?>): Long {
        val contentValues = ContentValues()
        values.forEach { (key, value) ->
            when (value) {
                null -> contentValues.putNull(key)
                is Int -> contentValues.put(key, value)
                is Long -> contentValues.put(key, value)
                else -> contentValues.put(key, value.toString())
            }
        }
        return provider.db.insertOrThrow(table, null, contentValues)
    }

    private fun insertSms(threadId: Long, address: String, body: String?, date: Long) = insert(
        SMS_TABLE,
        Sms.THREAD_ID to threadId,
        Sms.SUBSCRIPTION_ID to 3,
        Sms.ADDRESS to address,
        Sms.BODY to body,
        Sms.DATE to date,
        Sms.DATE_SENT to date - 5,
        Sms.LOCKED to 1,
        Sms.PROTOCOL to null,
        Sms.READ to 0,
        Sms.STATUS to 32,
        Sms.TYPE to Sms.MESSAGE_TYPE_INBOX,
        Sms.SERVICE_CENTER to null,
    )

    private fun insertMms(threadId: Long, date: Long) = insert(
        PDU_TABLE,
        Mms.THREAD_ID to threadId,
        Mms.CREATOR to "com.example",
        Mms.CONTENT_TYPE to "application/vnd.wap.multipart.related",
        Mms.DELIVERY_REPORT to 128,
        Mms.DATE to date,
        Mms.DATE_SENT to date - 1,
        Mms.LOCKED to 1,
        Mms.MESSAGE_TYPE to 132,
        Mms.MESSAGE_BOX to Mms.MESSAGE_BOX_INBOX,
        Mms.READ to 1,
        Mms.READ_REPORT to 129,
        Mms.SEEN to 1,
        Mms.TEXT_ONLY to 0,
        Mms.STATUS to null,
        Mms.SUBJECT to "Subject ✓",
        Mms.SUBJECT_CHARSET to 106,
        Mms.SUBSCRIPTION_ID to 4,
        Mms.TRANSACTION_ID to "tr",
    )

    private fun insertPart(messageId: Long, contentType: String, seq: Int, text: String?) = insert(
        PART_TABLE,
        Mms.Part.MSG_ID to messageId,
        Mms.Part.CONTENT_DISPOSITION to null,
        Mms.Part.CHARSET to 106,
        Mms.Part.CONTENT_ID to "<$seq>",
        Mms.Part.CONTENT_LOCATION to "part$seq",
        Mms.Part.CONTENT_TYPE to contentType,
        Mms.Part.CT_START to null,
        Mms.Part.CT_TYPE to null,
        Mms.Part.FILENAME to "file$seq",
        Mms.Part.NAME to "name$seq",
        Mms.Part.SEQ to seq,
        Mms.Part.TEXT to text,
    )

    private fun insertAddress(messageId: Long, address: String, type: Int) = insert(
        ADDR_TABLE,
        Mms.Addr.MSG_ID to messageId,
        Mms.Addr.ADDRESS to address,
        Mms.Addr.TYPE to type,
        Mms.Addr.CHARSET to 106,
    )

    private fun read(getSms: Boolean = true, getMms: Boolean = true): List<MessagesBackup> {
        var result: List<MessagesBackup>? = null
        MessagesReader(ApplicationProvider.getApplicationContext<Context>())
            .getMessagesToExport(getSms, getMms) { result = it }
        return result!!
    }

    @Test
    fun `reads every sms field from every conversation`() {
        val alice = provider.threadIdFor(listOf("alice"))
        val bob = provider.threadIdFor(listOf("bob"))
        insertSms(alice, "alice", "Hi 👋", 1000)
        insertSms(bob, "bob", null, 2000)
        insertSms(alice, "alice", "", 3000)

        val messages = read().map { it as SmsBackup }.sortedBy { it.date }

        assertEquals(
            SmsBackup(
                subscriptionId = 3,
                address = "alice",
                body = "Hi 👋",
                date = 1000,
                dateSent = 995,
                locked = 1,
                protocol = null,
                read = 0,
                status = 32,
                type = Sms.MESSAGE_TYPE_INBOX,
                serviceCenter = null,
            ),
            messages[0]
        )
        assertEquals(listOf("Hi 👋", null, ""), messages.map { it.body })
        assertEquals(listOf("alice", "bob", "alice"), messages.map { it.address })
    }

    @Test
    fun `reads every mms field with its own parts and addresses`() {
        val thread = provider.threadIdFor(listOf("alice"))
        val mmsId = insertMms(thread, 1704100500)
        insertAddress(mmsId, "alice", FROM)
        insertAddress(mmsId, "me", TO)
        insertPart(mmsId, "application/smil", -1, "<smil/>")
        insertPart(mmsId, "text/plain", 0, "Hello")
        val imageId = insertPart(mmsId, "image/png", 1, null)
        provider.partFile(imageId).writeBytes(imageBytes)

        val otherMms = insertMms(thread, 1704200000)
        insertAddress(otherMms, "alice", FROM)
        insertPart(otherMms, "text/plain", 0, "Other")

        val mms = read().map { it as MmsBackup }.single { it.date == 1704100500L }

        assertEquals(
            MmsBackup(
                creator = "com.example",
                contentType = "application/vnd.wap.multipart.related",
                deliveryReport = 128,
                date = 1704100500,
                dateSent = 1704100499,
                locked = 1,
                messageType = 132,
                messageBox = Mms.MESSAGE_BOX_INBOX,
                read = 1,
                readReport = 129,
                seen = 1,
                textOnly = 0,
                status = null,
                subject = "Subject ✓",
                subjectCharSet = "106",
                subscriptionId = 4,
                transactionId = "tr",
                addresses = emptyList(),
                parts = emptyList(),
            ),
            mms.copy(addresses = emptyList(), parts = emptyList())
        )
        assertEquals(listOf(MmsAddress("alice", FROM, 106), MmsAddress("me", TO, 106)), mms.addresses)
        assertEquals(listOf("application/smil", "text/plain", "image/png"), mms.parts.map { it.contentType })
        assertEquals(
            MmsPart(
                contentDisposition = null,
                charset = "106",
                contentId = "<0>",
                contentLocation = "part0",
                contentType = "text/plain",
                ctStart = null,
                ctType = null,
                filename = "file0",
                name = "name0",
                sequenceOrder = 0,
                text = "Hello",
                data = "",
            ),
            mms.parts[1]
        )
        assertArrayEquals(imageBytes, Base64.decode(mms.parts[2].data, Base64.DEFAULT))
    }

    @Test
    fun `reads text parts stored as files as plain text`() {
        val mmsId = insertMms(provider.threadIdFor(listOf("alice")), 1)
        insertAddress(mmsId, "alice", FROM)
        val partId = insertPart(mmsId, "text/x-vCard", 0, null)
        val vCard = "BEGIN:VCARD\nVERSION:3.0\nFN:Zoë\nEND:VCARD\n"
        provider.partFile(partId).writeText(vCard)

        val part = (read().single() as MmsBackup).parts.single()
        assertEquals(vCard, part.data)
    }

    @Test
    fun `honors the sms and mms export options`() {
        val thread = provider.threadIdFor(listOf("alice"))
        insertSms(thread, "alice", "sms", 1)
        insertAddress(insertMms(thread, 2), "alice", FROM)

        assertEquals(listOf(SmsBackup::class), read(getMms = false).map { it::class })
        assertEquals(listOf(MmsBackup::class), read(getSms = false).map { it::class })
        assertEquals(2, read().size)
        assertEquals(0, read(getSms = false, getMms = false).size)
    }
}
