package org.fossify.messages.helpers

import android.app.Activity
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.commons.helpers.ExportResult
import org.fossify.messages.extensions.config
import org.fossify.messages.helpers.BlockedKeywordsImporter.ImportResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import java.io.File

@RunWith(AndroidJUnit4::class)
class BlockedKeywordsImporterTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var activity: Activity

    @Before
    fun setUp() {
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    }

    private fun fileWith(content: String): File {
        return tempFolder.newFile().apply { writeText(content, Charsets.UTF_8) }
    }

    private fun import(file: File) = BlockedKeywordsImporter(activity).importBlockedKeywords(file.absolutePath)

    @Test
    fun `comma separated keywords are imported`() {
        assertEquals(ImportResult.IMPORT_OK, import(fileWith("spam,free gift,lottery")))
        assertEquals(setOf("spam", "free gift", "lottery"), activity.config.blockedKeywords)
    }

    @Test
    fun `import merges with existing keywords`() {
        activity.config.blockedKeywords = setOf("existing")
        import(fileWith("spam"))
        assertEquals(setOf("existing", "spam"), activity.config.blockedKeywords)
    }

    @Test
    fun `duplicates in the file and against existing keywords collapse`() {
        activity.config.blockedKeywords = setOf("spam")
        import(fileWith("spam,lottery,lottery"))
        assertEquals(setOf("spam", "lottery"), activity.config.blockedKeywords)
    }

    @Test
    fun `trailing newline from text editors is not part of the last keyword`() {
        import(fileWith("spam,lottery\r\n"))
        assertEquals(setOf("spam", "lottery"), activity.config.blockedKeywords)
    }

    @Test
    fun `utf8 keywords are imported intact`() {
        import(fileWith("приз,中奖,💰,ärger"))
        assertEquals(setOf("приз", "中奖", "💰", "ärger"), activity.config.blockedKeywords)
    }

    @Test
    fun `missing file fails without changing keywords`() {
        activity.config.blockedKeywords = setOf("spam")
        val missing = File(tempFolder.root, "does-not-exist.txt")
        assertEquals(ImportResult.IMPORT_FAIL, import(missing))
        assertEquals(setOf("spam"), activity.config.blockedKeywords)
    }

    @Test
    @Ignore("BUG: an empty file imports one empty keyword and reports success; that keyword then blocks every message")
    fun `empty file fails and adds nothing`() {
        assertEquals(ImportResult.IMPORT_FAIL, import(fileWith("")))
        assertTrue(activity.config.blockedKeywords.isEmpty())
    }

    @Test
    @Ignore("BUG: empty entries (\"spam,,lottery\" or a trailing comma) are imported as empty keywords")
    fun `blank entries are skipped`() {
        import(fileWith("spam,,lottery,"))
        assertEquals(setOf("spam", "lottery"), activity.config.blockedKeywords)
    }

    @Test
    @Ignore("BUG: imported keywords are not trimmed, unlike keywords typed in AddBlockedKeywordDialog")
    fun `whitespace around keywords is trimmed`() {
        import(fileWith("spam, lottery ,  free gift"))
        assertEquals(setOf("spam", "lottery", "free gift"), activity.config.blockedKeywords)
    }

    @Test
    fun `exported keywords round trip through import`() {
        val keywords = listOf("spam", "free gift", "приз", "💰", "a.b")
        val file = tempFolder.newFile()
        var result: ExportResult? = null
        BlockedKeywordsExporter.exportBlockedKeywords(ArrayList(keywords), file.outputStream()) { result = it }
        assertEquals(ExportResult.EXPORT_OK, result)

        assertEquals(ImportResult.IMPORT_OK, import(file))
        assertEquals(keywords.toSet(), activity.config.blockedKeywords)
    }

    @Test
    @Ignore("BUG: a keyword containing the ',' export delimiter is split into several keywords on re-import")
    fun `keyword containing a comma survives the round trip`() {
        val file = tempFolder.newFile()
        BlockedKeywordsExporter.exportBlockedKeywords(arrayListOf("hello, world", "spam"), file.outputStream()) {}
        import(file)
        assertEquals(setOf("hello, world", "spam"), activity.config.blockedKeywords)
    }
}
