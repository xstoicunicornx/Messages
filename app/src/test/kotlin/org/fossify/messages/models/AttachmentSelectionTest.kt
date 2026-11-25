package org.fossify.messages.models

import org.fossify.messages.helpers.ATTACHMENT_AUDIO
import org.fossify.messages.helpers.ATTACHMENT_DOCUMENT
import org.fossify.messages.helpers.ATTACHMENT_MEDIA
import org.fossify.messages.helpers.ATTACHMENT_VCARD
import org.fossify.messages.models.AttachmentSelection.Companion.getViewTypeForMimeType
import org.junit.Assert.assertEquals
import org.junit.Test

class AttachmentSelectionTest {
    @Test
    fun `images and videos use the media preview`() {
        assertEquals(ATTACHMENT_MEDIA, getViewTypeForMimeType("image/jpeg"))
        assertEquals(ATTACHMENT_MEDIA, getViewTypeForMimeType("image/gif"))
        assertEquals(ATTACHMENT_MEDIA, getViewTypeForMimeType("video/3gpp"))
    }

    @Test
    fun `playable audio uses the audio preview`() {
        assertEquals(ATTACHMENT_AUDIO, getViewTypeForMimeType("audio/amr"))
        assertEquals(ATTACHMENT_AUDIO, getViewTypeForMimeType("AUDIO/MPEG"))
    }

    @Test
    fun `audio the player cannot handle falls back to a document`() {
        assertEquals(ATTACHMENT_DOCUMENT, getViewTypeForMimeType("audio/x-ms-wma"))
    }

    @Test
    fun `contact cards use the vCard preview`() {
        assertEquals(ATTACHMENT_VCARD, getViewTypeForMimeType("text/x-vcard"))
        assertEquals(ATTACHMENT_VCARD, getViewTypeForMimeType("text/vcard"))
    }

    @Test
    fun `everything else is a document`() {
        assertEquals(ATTACHMENT_DOCUMENT, getViewTypeForMimeType("application/pdf"))
        assertEquals(ATTACHMENT_DOCUMENT, getViewTypeForMimeType("text/plain"))
        assertEquals(ATTACHMENT_DOCUMENT, getViewTypeForMimeType(""))
    }
}
