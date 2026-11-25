package org.fossify.messages.helpers

import android.content.Context
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.helpers.BackupFixtures.FROM
import org.fossify.messages.helpers.BackupFixtures.TO
import org.fossify.messages.helpers.BackupFixtures.imagePart
import org.fossify.messages.helpers.BackupFixtures.mms
import org.fossify.messages.helpers.BackupFixtures.sms
import org.fossify.messages.helpers.BackupFixtures.textPart
import org.fossify.messages.helpers.BackupFixtures.vCardPart
import org.fossify.messages.helpers.FakeTelephonyProvider.Companion.ADDR_TABLE
import org.fossify.messages.helpers.FakeTelephonyProvider.Companion.PART_TABLE
import org.fossify.messages.helpers.FakeTelephonyProvider.Companion.PDU_TABLE
import org.fossify.messages.helpers.FakeTelephonyProvider.Companion.SMS_TABLE
import org.fossify.messages.models.MessagesBackup
import org.fossify.messages.models.MmsAddress
import org.fossify.messages.models.MmsBackup
import org.fossify.messages.models.SmsBackup
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

/** Export from one phone, import into another, and compare what ends up in the provider. */
@RunWith(AndroidJUnit4::class)
class BackupRoundTripTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun seed(messages: List<MessagesBackup>): FakeTelephonyProvider {
        val provider = FakeTelephonyProvider.install()
        restoreBackups(
            messages = messages,
            importSms = true,
            importMms = true,
            tally = ImportTally(),
            writeSms = MessagesWriter(context)::writeSmsMessage,
            writeMms = MessagesWriter(context)::writeMmsMessage,
            onFailure = { throw it },
        )
        return provider
    }

    private fun export(): ByteArray {
        var messages: List<MessagesBackup> = emptyList()
        MessagesReader(context).getMessagesToExport(getSms = true, getMms = true) { messages = it }
        return ByteArrayOutputStream().also { MessagesBackupJson.encode(messages, it) }.toByteArray()
    }

    private fun import(json: ByteArray): FakeTelephonyProvider {
        return seed(MessagesBackupJson.decode(json.inputStream()))
    }

    private fun FakeTelephonyProvider.contentRows(table: String, orderBy: String, vararg ignored: String) =
        rows(table, orderBy).map { it - "_id" - ignored.toSet() }

    private fun FakeTelephonyProvider.partContents(): List<List<Byte>?> {
        return rows(PART_TABLE, "${Mms.Part.SEQ}, ${Mms.Part.CONTENT_TYPE}").map { row ->
            partFile(row["_id"] as Long).takeIf { it.exists() }?.readBytes()?.toList()
        }
    }

    private val messages = listOf(
        sms(address = "+15551234567", date = 1000),
        sms(address = "+15551234567", date = 2000, type = Sms.MESSAGE_TYPE_SENT, body = ""),
        sms(address = "+15557654321", date = 3000, body = null),
        mms(date = 4000),
        mms(
            messageBox = Mms.MESSAGE_BOX_SENT,
            date = 5000,
            addresses = listOf(MmsAddress("insert-address-token", FROM, 106), MmsAddress("+15557654321", TO, 106)),
            parts = listOf(textPart("Sent ✓"), imagePart(ByteArray(10_000) { (it % 251).toByte() })),
        ),
    )

    @Test
    fun `sms survive export and import unchanged`() {
        val source = seed(messages)
        val target = import(export())

        val orderBy = "${Sms.DATE}, ${Sms.TYPE}"
        assertEquals(3, target.rows(SMS_TABLE).size)
        assertEquals(
            source.contentRows(SMS_TABLE, orderBy, Sms.THREAD_ID),
            target.contentRows(SMS_TABLE, orderBy, Sms.THREAD_ID)
        )
    }

    @Test
    fun `sms keep their conversation after export and import`() {
        seed(messages)
        val target = import(export())

        val threadsByAddress = target.rows(SMS_TABLE).groupBy({ it[Sms.ADDRESS] }, { it[Sms.THREAD_ID] })
        threadsByAddress.forEach { (address, threadIds) ->
            assertEquals(setOf(target.threadIdFor(listOf(address as String))), threadIds.toSet())
        }
    }

    @Test
    fun `mms, parts, addresses and attachments survive export and import`() {
        val source = seed(messages)
        val target = import(export())

        // The real provider sets creator to the inserting app, so it is not restored.
        val ignored = arrayOf(Mms.THREAD_ID, Mms.CREATOR)
        assertEquals(
            source.contentRows(PDU_TABLE, Mms.DATE, *ignored),
            target.contentRows(PDU_TABLE, Mms.DATE, *ignored)
        )
        assertEquals(2, target.rows(PDU_TABLE).size)

        val partOrder = "${Mms.Part.SEQ}, ${Mms.Part.CONTENT_TYPE}"
        assertEquals(
            source.contentRows(PART_TABLE, partOrder, Mms.Part.MSG_ID),
            target.contentRows(PART_TABLE, partOrder, Mms.Part.MSG_ID)
        )
        assertEquals(source.partContents(), target.partContents())

        val addrOrder = "${Mms.Addr.TYPE}, ${Mms.Addr.ADDRESS}"
        assertEquals(
            source.contentRows(ADDR_TABLE, addrOrder, Mms.Addr.MSG_ID),
            target.contentRows(ADDR_TABLE, addrOrder, Mms.Addr.MSG_ID)
        )
    }

    @Test
    fun `importing a backup twice does not duplicate anything`() {
        seed(messages)
        val backup = export()
        val target = import(backup)
        val writer = MessagesWriter(context)
        MessagesBackupJson.decode(backup.inputStream()).forEach {
            when (it) {
                is SmsBackup -> writer.writeSmsMessage(it)
                is MmsBackup -> writer.writeMmsMessage(it)
            }
        }

        assertEquals(3, target.rows(SMS_TABLE).size)
        assertEquals(2, target.rows(PDU_TABLE).size)
        assertEquals(4, target.rows(PART_TABLE).size)
        assertEquals(4, target.rows(ADDR_TABLE).size)
    }

    @Ignore("BUG: text attachments stored as files (e.g. text/x-vCard) are exported but never written on import")
    @Test
    fun `vcard attachments survive export and import`() {
        val vCard = "BEGIN:VCARD\nVERSION:3.0\nFN:Zoë\nTEL:+15551234567\nEND:VCARD\n"
        val source = seed(listOf(mms(parts = listOf(vCardPart(vCard)))))
        // The writer is what is under test, so put the attachment where the phone would have it.
        source.partFile(source.rows(PART_TABLE).single()["_id"] as Long).writeText(vCard)

        val target = import(export())

        val partId = target.rows(PART_TABLE).single()["_id"] as Long
        assertArrayEquals(vCard.toByteArray(), target.partFile(partId).takeIf { it.exists() }?.readBytes())
    }

}
