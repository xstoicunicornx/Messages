package org.fossify.messages.helpers

import org.fossify.messages.R
import org.junit.Assert.assertEquals
import org.junit.Test

class AttachmentPreviewsTest {
    @Test
    fun `document icons follow the attachment type`() {
        assertEquals(R.drawable.ic_vector_audio_file, getIconResourceForMimeType("audio/x-ms-wma"))
        assertEquals(R.drawable.ic_calendar_month_vector, getIconResourceForMimeType("text/calendar"))
        assertEquals(R.drawable.ic_vector_pdf, getIconResourceForMimeType("application/pdf"))
        assertEquals(R.drawable.ic_vector_folder_zip, getIconResourceForMimeType("application/zip"))
    }

    @Test
    fun `unknown attachment types get the generic document icon`() {
        assertEquals(R.drawable.ic_document_vector, getIconResourceForMimeType("application/msword"))
        assertEquals(R.drawable.ic_document_vector, getIconResourceForMimeType("text/plain"))
    }
}
