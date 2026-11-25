package org.fossify.messages.helpers

import org.fossify.messages.models.ImportResult
import org.fossify.messages.models.MessagesBackup
import org.fossify.messages.models.MmsBackup
import org.fossify.messages.models.SmsBackup
import org.junit.Assert.assertEquals
import org.junit.Test

class RestoreBackupsTest {

    private fun sms(address: String) = SmsBackup(
        subscriptionId = 1,
        address = address,
        body = "body",
        date = 1,
        dateSent = 1,
        locked = 0,
        protocol = null,
        read = 1,
        status = -1,
        type = 1,
        serviceCenter = null,
    )

    private fun mms(subject: String) = MmsBackup(
        creator = null,
        contentType = null,
        deliveryReport = 0,
        date = 1,
        dateSent = 1,
        locked = 0,
        messageType = 132,
        messageBox = 1,
        read = 1,
        readReport = 0,
        seen = 1,
        textOnly = 1,
        status = null,
        subject = subject,
        subjectCharSet = null,
        subscriptionId = 1,
        transactionId = null,
        addresses = emptyList(),
        parts = emptyList(),
    )

    private class Run(
        val result: ImportResult,
        val tally: ImportTally,
        val written: List<MessagesBackup>,
        val failures: List<Exception>,
    )

    private fun restore(
        messages: List<MessagesBackup>,
        importSms: Boolean = true,
        importMms: Boolean = true,
        shouldFail: (MessagesBackup) -> Boolean = { false },
    ): Run {
        val tally = ImportTally()
        val written = mutableListOf<MessagesBackup>()
        val failures = mutableListOf<Exception>()
        val write = { message: MessagesBackup ->
            if (shouldFail(message)) error("insert failed")
            written += message
        }
        restoreBackups(
            messages = messages,
            importSms = importSms,
            importMms = importMms,
            tally = tally,
            writeSms = write,
            writeMms = write,
            onFailure = { failures += it },
        )
        return Run(tally.toImportResult(), tally, written, failures)
    }

    @Test
    fun `writes every message in order and reports success`() {
        val messages = listOf(sms("1"), mms("a"), sms("2"))
        val run = restore(messages)
        assertEquals(messages, run.written)
        assertEquals(3, run.tally.imported)
        assertEquals(0, run.tally.failed)
        assertEquals(ImportResult.IMPORT_OK, run.result)
    }

    @Test
    fun `a failing message does not stop the rest and reports partial import`() {
        val run = restore(listOf(sms("1"), sms("bad"), mms("a"))) { it is SmsBackup && it.address == "bad" }
        assertEquals(listOf(sms("1"), mms("a")), run.written)
        assertEquals(2, run.tally.imported)
        assertEquals(1, run.tally.failed)
        assertEquals("insert failed", run.failures.single().message)
        assertEquals(ImportResult.IMPORT_PARTIAL, run.result)
    }

    @Test
    fun `all messages failing reports failure`() {
        val run = restore(listOf(sms("1"), mms("a"))) { true }
        assertEquals(2, run.tally.failed)
        assertEquals(ImportResult.IMPORT_FAIL, run.result)
    }

    @Test
    fun `empty backup reports nothing new`() {
        assertEquals(ImportResult.IMPORT_NOTHING_NEW, restore(emptyList()).result)
    }

    @Test
    fun `sms are skipped and not counted when sms import is disabled`() {
        val run = restore(listOf(sms("1"), mms("a"), sms("2")), importSms = false)
        assertEquals(listOf(mms("a")), run.written)
        assertEquals(1, run.tally.imported)
        assertEquals(ImportResult.IMPORT_OK, run.result)
    }

    @Test
    fun `mms are skipped and not counted when mms import is disabled`() {
        val run = restore(listOf(sms("1"), mms("a")), importMms = false)
        assertEquals(listOf(sms("1")), run.written)
        assertEquals(1, run.tally.imported)
    }

    @Test
    fun `backup with only disabled message types reports nothing new`() {
        val run = restore(listOf(mms("a"), mms("b")), importMms = false)
        assertEquals(emptyList<MessagesBackup>(), run.written)
        assertEquals(ImportResult.IMPORT_NOTHING_NEW, run.result)
    }
}
