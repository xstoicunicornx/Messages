package org.fossify.messages.models

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ezvcard.Ezvcard
import org.fossify.commons.R
import org.fossify.messages.extensions.config
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VCardWrapperTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun wrap(text: String) = VCardWrapper.from(context, Ezvcard.parse(text.trimIndent()).first())

    private fun VCardWrapper.rows() = properties.map { it.value to it.type }

    @Test
    fun `shows numbers, email, organization and notes with their labels`() {
        val wrapper = wrap(
            """
            BEGIN:VCARD
            VERSION:3.0
            FN:Jane Doe
            TEL;TYPE=CELL:+1 555 010 0001
            TEL;TYPE=HOME:+1 555 010 0002
            TEL;TYPE=WORK:555-010-0003
            TEL:555 010 0004
            EMAIL;TYPE=WORK:jane@example.com
            ORG:Example Corp;Research
            NOTE:Met at the conference
            URL:https://example.com
            ADR;TYPE=HOME:;;1 Main St;Springfield;;12345;USA
            END:VCARD
            """
        )

        assertEquals("Jane Doe", wrapper.fullName)
        assertEquals(
            listOf(
                "+15550100001" to context.getString(R.string.mobile),
                "+15550100002" to context.getString(R.string.home),
                "5550100003" to context.getString(R.string.work),
                "5550100004" to "",
                "jane@example.com" to context.getString(R.string.work),
                "Example Corp, Research" to context.getString(R.string.work),
                "Met at the conference" to context.getString(R.string.notes),
            ),
            wrapper.rows()
        )
    }

    @Test
    fun `numbers that only differ in formatting are shown once`() {
        val wrapper = wrap(
            """
            BEGIN:VCARD
            VERSION:3.0
            FN:Jane Doe
            TEL;TYPE=CELL:+1 (555) 010-0001
            TEL;TYPE=HOME:+15550100001
            END:VCARD
            """
        )
        assertEquals(listOf("+15550100001"), wrapper.properties.map { it.value })
    }

    @Test
    fun `phone type labels are case insensitive`() {
        val wrapper = wrap(
            """
            BEGIN:VCARD
            VERSION:3.0
            FN:Jane Doe
            TEL;TYPE=cell:+1 555 010 0001
            END:VCARD
            """
        )
        assertEquals(context.getString(R.string.mobile), wrapper.properties.single().type)
    }

    @Test
    fun `birthday is formatted with the configured date format`() {
        context.config.dateFormat = "dd.MM.yyyy"
        val wrapper = wrap(
            """
            BEGIN:VCARD
            VERSION:4.0
            FN:Jane Doe
            BDAY:19900315
            END:VCARD
            """
        )
        assertEquals(listOf("15.03.1990" to context.getString(R.string.birthday)), wrapper.rows())
    }

    @Test
    fun `birthday without a year does not crash`() {
        val wrapper = wrap(
            """
            BEGIN:VCARD
            VERSION:4.0
            FN:Jane Doe
            BDAY:--0315
            END:VCARD
            """
        )
        assertEquals(context.getString(R.string.birthday), wrapper.properties.single().type)
    }

    @Test
    fun `birthday without a year is formatted without the year`() {
        context.config.dateFormat = "dd.MM.yyyy"
        val wrapper = wrap(
            """
            BEGIN:VCARD
            VERSION:4.0
            FN:Jane Doe
            BDAY:--0315
            END:VCARD
            """
        )
        assertEquals(listOf("15.03" to context.getString(R.string.birthday)), wrapper.rows())
    }

    @Test
    fun `birthday given as text is shown as written`() {
        val wrapper = wrap(
            """
            BEGIN:VCARD
            VERSION:4.0
            FN:Jane Doe
            BDAY;VALUE=text:circa 1800
            END:VCARD
            """
        )
        assertEquals(listOf("circa 1800" to context.getString(R.string.birthday)), wrapper.rows())
    }
}
