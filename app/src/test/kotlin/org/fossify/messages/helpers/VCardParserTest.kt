package org.fossify.messages.helpers

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ezvcard.Ezvcard
import ezvcard.VCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class VCardParserTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun parseUri(uri: Uri): List<VCard> {
        val latch = CountDownLatch(1)
        var result: List<VCard>? = null
        parseVCardFromUri(context, uri) {
            result = it
            latch.countDown()
        }
        assertTrue("parser did not call back", latch.await(10, TimeUnit.SECONDS))
        return result!!
    }

    private fun parseFixture(name: String): List<VCard> {
        val source = javaClass.classLoader!!.getResourceAsStream("vcards/$name")!!
        val file = File(context.cacheDir, name).apply { writeBytes(source.use { it.readBytes() }) }
        return parseUri(Uri.fromFile(file))
    }

    private fun card(text: String) = Ezvcard.parse(text.trimIndent()).first()

    @Test
    fun `parses every contact in a file with all of their numbers`() {
        val vCards = parseFixture("multiple_contacts.vcf")

        assertEquals(3, vCards.size)
        assertEquals(
            listOf("+1 (555) 010-0001", "+1 555 010 0002", "555-010-0003", "+15550100001"),
            vCards[0].telephoneNumbers.map { it.text }
        )
        assertEquals(listOf("+49 30 1234567"), vCards[1].telephoneNumbers.map { it.text })
    }

    @Test
    fun `parses vCard 2_1 with unicode names and an unknown photo type`() {
        val vCard = parseFixture("vcard21_unknown_photo_type.vcf").single()

        assertEquals("王小明", vCard.parseNameFromVCard())
        assertEquals(listOf("+86 138 0013 8000"), vCard.telephoneNumbers.map { it.text })
        assertEquals(1, vCard.photos.size)
    }

    @Test
    fun `keeps the readable contact from a truncated file`() {
        val vCards = parseFixture("malformed.vcf")

        assertEquals(listOf("Truncated Contact"), vCards.map { it.parseNameFromVCard() })
    }

    @Test
    fun `returns no contacts when the file cannot be opened`() {
        assertEquals(emptyList<VCard>(), parseUri(Uri.fromFile(File(context.cacheDir, "missing.vcf"))))
    }

    @Test
    fun `returns no contacts for a file without vCards`() {
        val file = File(context.cacheDir, "empty.vcf").apply { writeText("") }
        assertEquals(emptyList<VCard>(), parseUri(Uri.fromFile(file)))
    }

    @Test
    fun `name comes from the formatted name when present`() {
        val vCard = card(
            """
            BEGIN:VCARD
            VERSION:3.0
            FN:Johnny
            N:Smith;John;;;
            END:VCARD
            """
        )
        assertEquals("Johnny", vCard.parseNameFromVCard())
    }

    @Test
    fun `name is built from all structured name parts when there is no formatted name`() {
        val vCard = parseFixture("multiple_contacts.vcf")[1]
        assertEquals("Dr. Zoë Ånne Müller PhD", vCard.parseNameFromVCard())
    }

    @Test
    fun `empty formatted name falls back to the structured name and skips blank parts`() {
        val vCard = card(
            """
            BEGIN:VCARD
            VERSION:3.0
            FN:
            N:Smith;John;;;
            END:VCARD
            """
        )
        assertEquals("John Smith", vCard.parseNameFromVCard())
    }

    @Test
    fun `name is null for a contact without any name`() {
        assertNull(parseFixture("multiple_contacts.vcf")[2].parseNameFromVCard())
        assertNull((null as VCard?).parseNameFromVCard())
    }
}
