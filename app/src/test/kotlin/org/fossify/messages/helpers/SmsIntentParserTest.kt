package org.fossify.messages.helpers

import android.content.Intent
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SmsIntentParserTest {

    private fun intent(uri: String?, action: String = Intent.ACTION_SENDTO) = Intent(action).apply {
        if (uri != null) data = Uri.parse(uri)
    }

    private fun recipients(intent: Intent) = SmsIntentParser.parse(intent)!!.second

    private fun body(intent: Intent) = SmsIntentParser.parse(intent)!!.first

    @Test
    fun `parses a single recipient for every sms and mms scheme`() {
        for (scheme in listOf("sms", "smsto", "mms", "mmsto")) {
            assertEquals(scheme, "5551234", recipients(intent("$scheme:5551234")))
        }
    }

    @Test
    fun `accepts ACTION_VIEW as well as ACTION_SENDTO`() {
        assertEquals("5551234", recipients(intent("sms:5551234", Intent.ACTION_VIEW)))
    }

    @Test
    fun `returns null for unsupported actions`() {
        assertNull(SmsIntentParser.parse(intent("sms:5551234", Intent.ACTION_SEND)))
        assertNull(SmsIntentParser.parse(intent("sms:5551234", Intent.ACTION_DIAL)))
    }

    @Test
    fun `splits comma and semicolon separated recipients`() {
        assertEquals("111;222;333", recipients(intent("smsto:111,222;333")))
    }

    @Test
    fun `decodes percent encoded recipients`() {
        assertEquals("+1 555 1234", recipients(intent("smsto:%2B1%20555%201234")))
    }

    @Test
    fun `ignores the query part when reading recipients`() {
        assertEquals("5551234", recipients(intent("sms:5551234?body=hello")))
    }

    @Test
    fun `ignores recipients from non sms schemes`() {
        assertEquals("", recipients(intent("tel:5551234")))
        assertEquals("", recipients(intent("mailto:someone@example.com")))
    }

    @Test
    fun `drops recipients that are too long`() {
        val tooLong = "1".repeat(100)
        assertEquals("5551234", recipients(intent("smsto:$tooLong,5551234")))
    }

    @Test
    fun `address extra overrides recipients in the uri`() {
        val intent = intent("smsto:111").putExtra("address", "222")
        assertEquals("222", recipients(intent))
    }

    @Test
    fun `email extra is used when there is no address extra`() {
        val intent = intent("smsto:111").putExtra(Intent.EXTRA_EMAIL, "someone@example.com")
        assertEquals("someone@example.com", recipients(intent))
    }

    @Test
    fun `address extra is used without any uri`() {
        val intent = intent(null).putExtra("address", "5551234")
        assertEquals("5551234", recipients(intent))
    }

    @Test
    fun `reads body from sms_body extra`() {
        val intent = intent("smsto:111").putExtra("sms_body", "hello")
        assertEquals("hello", body(intent))
    }

    @Test
    fun `body is empty when nothing provides one`() {
        assertEquals("", body(intent("smsto:111")))
    }

    @Test
    fun `reads EXTRA_TEXT only for plain text intents`() {
        val plain = intent("smsto:111").apply {
            setDataAndType(data, "text/plain")
            putExtra(Intent.EXTRA_TEXT, "hello")
        }
        assertEquals("hello", body(plain))

        val untyped = intent("smsto:111").putExtra(Intent.EXTRA_TEXT, "hello")
        assertEquals("", body(untyped))
    }

    @Test
    fun `sms_body extra takes precedence over EXTRA_TEXT`() {
        val intent = intent("smsto:111").apply {
            setDataAndType(data, "text/plain")
            putExtra(Intent.EXTRA_TEXT, "text")
            putExtra("sms_body", "body")
        }
        assertEquals("body", body(intent))
    }

    @Test
    fun `reads body from the uri query`() {
        assertEquals("hello world", body(intent("sms:5551234?body=hello%20world")))
    }

    @Test
    fun `reads body from the uri query when it is not the first parameter`() {
        assertEquals("hi", body(intent("smsto:5551234?subject=x&body=hi")))
    }
}
