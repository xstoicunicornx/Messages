package org.fossify.messages.helpers

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.models.SmsBackup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.Reader

@RunWith(AndroidJUnit4::class)
class SmsBackupXmlTest {
    private companion object {
        const val TIMEOUT_MS = 5000L
    }

    private class ParseResult(val messages: List<SmsBackup>, val failures: List<Exception>)

    private fun parse(reader: Reader, importSms: Boolean = true): ParseResult {
        val messages = mutableListOf<SmsBackup>()
        val failures = mutableListOf<Exception>()
        parseSmsBackupXml(reader, importSms, onSms = { messages += it }, onFailure = { failures += it })
        return ParseResult(messages, failures)
    }

    private fun parse(xml: String, importSms: Boolean = true) = parse(xml.reader(), importSms)

    private fun parseFixture(name: String = "sms-backup-restore.xml"): ParseResult {
        val stream = javaClass.classLoader!!.getResourceAsStream("backups/$name")
        return stream.bufferedReader().use { parse(it) }
    }

    private fun sms(
        address: String = "123",
        date: String = "1000",
    ) = """<sms protocol="0" address="$address" date="$date" type="1" body="hi" service_center="null" """ +
            """read="1" status="-1" locked="0" date_sent="900"/>"""

    @Test
    fun `parses all fields of an SMS Backup and Restore file`() {
        val result = parseFixture()

        assertEquals(emptyList<Exception>(), result.failures)
        assertEquals(2, result.messages.size)
        val received = result.messages[0]
        assertEquals("+15551234567", received.address)
        assertEquals("Hello & welcome 👋\nLine two <3", received.body)
        assertEquals(1704100000000L, received.date)
        assertEquals(0, received.locked)
        assertEquals("0", received.protocol)
        assertEquals(1, received.read)
        assertEquals(-1, received.status)
        assertEquals(1, received.type)
        assertEquals("+15550000000", received.serviceCenter)

        val sent = result.messages[1]
        assertEquals("+15557654321", sent.address)
        assertEquals("", sent.body)
        assertEquals(2, sent.type)
        assertEquals(1, sent.locked)
    }

    @Test
    fun `ignores the backup's subscription id`() {
        val messages = parseFixture().messages
        assertTrue(messages.all { it.subscriptionId == 0L })
    }

    @Test
    fun `reads date sent from the date_sent attribute`() {
        val messages = parseFixture().messages
        assertEquals(1704099990000L, messages[0].dateSent)
        assertEquals(0L, messages[1].dateSent)
    }

    @Test
    fun `stores the literal null written for missing values as null`() {
        val xml = """<smses><sms protocol="null" address="1" date="5" type="1" body="null" service_center="null" """ +
                """read="1" status="-1" locked="0" date_sent="null"/></smses>"""
        val message = parse(xml).messages.single()
        assertEquals(null, message.serviceCenter)
        assertEquals(null, message.protocol)
        // A body of "null" may be the text of the message, so it is kept.
        assertEquals("null", message.body)
        assertEquals(5L, message.dateSent)
    }

    @Test
    fun `falls back to date when date_sent is missing`() {
        val xml = """<smses><sms protocol="0" address="1" date="5" type="1" body="hi" """ +
                """read="1" status="-1" locked="0"/></smses>"""
        assertEquals(5L, parse(xml).messages.single().dateSent)
    }

    @Test(timeout = TIMEOUT_MS)
    fun `skips mms elements and their children without failing`() {
        val result = parseFixture("sms-backup-restore-mms.xml")
        assertEquals(emptyList<Exception>(), result.failures)
        assertEquals(listOf("+15551234567", "+15557654321"), result.messages.map { it.address })
    }

    @Test(timeout = TIMEOUT_MS)
    fun `skips unknown elements with children between messages`() {
        val xml = "<smses>${sms("1")}<other><nested><deeper/></nested></other>${sms("2")}</smses>"
        val result = parse(xml)
        assertEquals(listOf("1", "2"), result.messages.map { it.address })
        assertEquals(emptyList<Exception>(), result.failures)
    }

    @Test(timeout = TIMEOUT_MS)
    fun `does not report sms when sms import is disabled`() {
        val result = parse("<smses>${sms("1")}${sms("2")}</smses>", importSms = false)
        assertEquals(emptyList<SmsBackup>(), result.messages)
        assertEquals(emptyList<Exception>(), result.failures)
    }

    @Test
    fun `reports a message with an invalid attribute as failed and keeps parsing`() {
        val xml = "<smses>${sms("1")}${sms("2", date = "not-a-number")}${sms("3")}</smses>"
        val result = parse(xml)
        assertEquals(listOf("1", "3"), result.messages.map { it.address })
        assertEquals(1, result.failures.size)
    }

    @Test
    fun `reports a message missing a required attribute as failed`() {
        val xml = """<smses><sms address="1" date="5" type="1"/>${sms("2")}</smses>"""
        val result = parse(xml)
        assertEquals(listOf("2"), result.messages.map { it.address })
        assertEquals(1, result.failures.size)
    }

    @Test
    fun `reports a failure thrown by the message handler and keeps parsing`() {
        val failures = mutableListOf<Exception>()
        val handled = mutableListOf<String>()
        parseSmsBackupXml(
            reader = "<smses>${sms("1")}${sms("2")}</smses>".reader(),
            importSms = true,
            onSms = {
                if (it.address == "1") error("write failed")
                handled += it.address
            },
            onFailure = { failures += it }
        )
        assertEquals(listOf("2"), handled)
        assertEquals("write failed", failures.single().message)
    }

    @Test
    fun `accepts a backup with no messages`() {
        assertEquals(0, parse("<?xml version='1.0' encoding='UTF-8' ?><smses count=\"0\"/>").messages.size)
    }

    @Test
    fun `rejects a document whose root is not smses`() {
        assertThrows(Exception::class.java) { parse("<calls><call number=\"1\"/></calls>") }
    }

    @Test
    fun `rejects a json document`() {
        assertThrows(Exception::class.java) { parse("""[{"backupType":"sms"}]""") }
    }

    @Test
    fun `rejects a truncated document`() {
        assertThrows(Exception::class.java) { parse("<smses>${sms("1")}<sms address=") }
    }

    @Test
    fun `xml mime types are detected without reading the file`() {
        assertTrue(isXmlBackup("application/xml", "/backup.xml") { fail("should not open"); null })
        assertTrue(isXmlBackup("TEXT/XML", "/backup") { fail("should not open"); null })
    }

    @Test
    fun `json files are not treated as xml`() {
        assertFalse(isXmlBackup("application/json", "/backup.json") { fail("should not open"); null })
        assertFalse(isXmlBackup("", null) { fail("should not open"); null })
    }

    @Test
    fun `txt files are treated as xml only when they start with an xml declaration`() {
        val xml = "<?xml version='1.0' encoding='UTF-8' standalone='yes' ?>\n<smses/>"
        assertTrue(isXmlBackup("text/plain", "/document/backup.txt") { xml.byteInputStream() })
        assertFalse(isXmlBackup("text/plain", "/document/backup.txt") { "[]".byteInputStream() })
        assertFalse(isXmlBackup("text/plain", "/document/backup.txt") { "".byteInputStream() })
        assertFalse(isXmlBackup("text/plain", "/document/backup.txt") { null })
    }
}
