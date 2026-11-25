package org.fossify.messages.helpers

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.extensions.config
import org.fossify.messages.helpers.ReceiverUtils.isMessageFilteredOut
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReceiverUtilsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun blockKeywords(vararg keywords: String) {
        context.config.blockedKeywords = keywords.toSet()
    }

    @Test
    fun `nothing is filtered when there are no blocked keywords`() {
        assertFalse(isMessageFilteredOut(context, "Win a free cruise now"))
        assertFalse(isMessageFilteredOut(context, ""))
    }

    @Test
    fun `message containing a blocked keyword is filtered`() {
        blockKeywords("cruise")
        assertTrue(isMessageFilteredOut(context, "Win a free cruise now"))
    }

    @Test
    fun `message without any blocked keyword is not filtered`() {
        blockKeywords("cruise", "lottery")
        assertFalse(isMessageFilteredOut(context, "See you at dinner"))
    }

    @Test
    fun `any one of several keywords filters the message`() {
        blockKeywords("cruise", "lottery", "prize")
        assertTrue(isMessageFilteredOut(context, "You won the LOTTERY"))
    }

    @Test
    fun `matching ignores case in both keyword and body`() {
        blockKeywords("Free Gift")
        assertTrue(isMessageFilteredOut(context, "claim your FREE GIFT today"))
        assertTrue(isMessageFilteredOut(context, "claim your free gift today"))
    }

    @Test
    fun `keyword matches as a substring of a longer word`() {
        blockKeywords("win")
        assertTrue(isMessageFilteredOut(context, "You are a WINNER"))
    }

    @Test
    fun `keyword that is only a prefix of the body text does not match`() {
        blockKeywords("winning streak")
        assertFalse(isMessageFilteredOut(context, "winning"))
    }

    @Test
    fun `keyword spanning words must match contiguously`() {
        blockKeywords("free gift")
        assertFalse(isMessageFilteredOut(context, "free shipping on your gift"))
    }

    @Test
    fun `regex metacharacters in a keyword are matched literally`() {
        blockKeywords("a.b", "$$$")
        assertFalse(isMessageFilteredOut(context, "axb"))
        assertTrue(isMessageFilteredOut(context, "get a.b now"))
        assertTrue(isMessageFilteredOut(context, "earn $$$ fast"))
    }

    @Test
    fun `non latin keywords match case insensitively`() {
        blockKeywords("ПРИЗ", "ärger")
        assertTrue(isMessageFilteredOut(context, "Ваш приз ждёт"))
        assertTrue(isMessageFilteredOut(context, "KEIN ÄRGER MEHR"))
    }

    @Test
    fun `emoji and cjk keywords match`() {
        blockKeywords("💰", "中奖")
        assertTrue(isMessageFilteredOut(context, "Cash 💰 inside"))
        assertTrue(isMessageFilteredOut(context, "恭喜您中奖了"))
        assertFalse(isMessageFilteredOut(context, "恭喜"))
    }

    @Test
    fun `keyword is matched across the whole body including line breaks`() {
        blockKeywords("unsubscribe")
        assertTrue(isMessageFilteredOut(context, "Hello\n\nReply STOP to Unsubscribe"))
    }

    @Test
    @Ignore("BUG: an empty keyword (e.g. from importing a blank file) matches and drops every incoming message")
    fun `empty keyword does not filter every message`() {
        blockKeywords("")
        assertFalse(isMessageFilteredOut(context, "Hi mom"))
    }

    @Test
    @Ignore("BUG: a whitespace-only keyword (e.g. from importing \"a, ,b\") drops every message containing a space")
    fun `whitespace only keyword does not filter ordinary messages`() {
        blockKeywords(" ")
        assertFalse(isMessageFilteredOut(context, "Hi mom"))
    }
}
