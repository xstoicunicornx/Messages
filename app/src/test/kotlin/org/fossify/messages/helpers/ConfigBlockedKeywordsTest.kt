package org.fossify.messages.helpers

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConfigBlockedKeywordsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val config = Config.newInstance(context)

    @Test
    fun `blocked keywords are empty by default`() {
        assertTrue(config.blockedKeywords.isEmpty())
    }

    @Test
    fun `added keywords are visible to a fresh config instance`() {
        config.addBlockedKeyword("spam")
        config.addBlockedKeyword("lottery")
        assertEquals(setOf("spam", "lottery"), Config.newInstance(context).blockedKeywords)
    }

    @Test
    fun `adding an existing keyword keeps a single copy`() {
        config.addBlockedKeyword("spam")
        config.addBlockedKeyword("spam")
        assertEquals(setOf("spam"), config.blockedKeywords)
    }

    @Test
    fun `keywords are stored verbatim without trimming or case folding`() {
        config.addBlockedKeyword("Spam")
        config.addBlockedKeyword("spam")
        config.addBlockedKeyword(" ünïcödé ")
        assertEquals(setOf("Spam", "spam", " ünïcödé "), config.blockedKeywords)
    }

    @Test
    fun `removing a keyword leaves the others`() {
        config.blockedKeywords = setOf("spam", "lottery", "prize")
        config.removeBlockedKeyword("lottery")
        assertEquals(setOf("spam", "prize"), Config.newInstance(context).blockedKeywords)
    }

    @Test
    fun `removing is exact and case sensitive`() {
        config.blockedKeywords = setOf("Spam")
        config.removeBlockedKeyword("spam")
        config.removeBlockedKeyword("missing")
        assertEquals(setOf("Spam"), config.blockedKeywords)
    }

    @Test
    fun `a previously read keyword set is not changed by later additions`() {
        config.addBlockedKeyword("spam")
        val snapshot = config.blockedKeywords
        config.addBlockedKeyword("lottery")
        assertEquals(setOf("spam"), snapshot)
        assertEquals(setOf("spam", "lottery"), config.blockedKeywords)
    }

    @Test
    fun `last export path round trips`() {
        assertEquals("", config.lastBlockedKeywordExportPath)
        config.lastBlockedKeywordExportPath = "/storage/emulated/0/Download"
        assertEquals("/storage/emulated/0/Download", Config.newInstance(context).lastBlockedKeywordExportPath)
    }
}
