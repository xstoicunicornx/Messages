package org.fossify.messages.helpers

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.xmlpull.v1.XmlPullParserException

@RunWith(AndroidJUnit4::class)
class AttachmentUtilsTest {
    @Test
    fun `parseAttachmentNames returns media sources in slide order and skips text parts`() {
        val smil = """
            <smil xmlns="http://www.w3.org/2001/SMIL20/Language">
              <head>
                <layout>
                  <root-layout width="320" height="480"/>
                  <region id="Image" top="0" left="0" height="80%" width="100%"/>
                  <region id="Text" top="80%" left="0" height="20%" width="100%"/>
                </layout>
              </head>
              <body>
                <par dur="5000ms">
                  <img src="IMG_0001.jpg" region="Image"/>
                  <text src="text_0.txt" region="Text"/>
                </par>
                <par dur="5000ms">
                  <video src="clip.3gp" region="Image"/>
                </par>
                <par dur="5000ms">
                  <audio src="voice.amr"/>
                  <vcard src="John Doe.vcf"/>
                  <ref src="notes.pdf"/>
                </par>
              </body>
            </smil>
        """.trimIndent()

        assertEquals(
            listOf("IMG_0001.jpg", "clip.3gp", "voice.amr", "John Doe.vcf", "notes.pdf"),
            AttachmentUtils.parseAttachmentNames(smil)
        )
    }

    @Test
    fun `parseAttachmentNames returns nothing when the body has no media`() {
        val smil = "<smil><head/><body><par dur=\"1s\"><text src=\"t.txt\"/></par></body></smil>"
        assertEquals(emptyList<String>(), AttachmentUtils.parseAttachmentNames(smil))
    }

    @Test
    fun `parseAttachmentNames returns nothing without a body`() {
        assertEquals(emptyList<String>(), AttachmentUtils.parseAttachmentNames("<smil><head/></smil>"))
    }

    @Test(expected = XmlPullParserException::class)
    fun `parseAttachmentNames rejects documents that are not SMIL`() {
        AttachmentUtils.parseAttachmentNames("<html><body/></html>")
    }

    @Test(expected = XmlPullParserException::class)
    fun `parseAttachmentNames rejects malformed XML`() {
        AttachmentUtils.parseAttachmentNames("<smil><body><par><img src=\"a.jpg\"></par>")
    }
}
