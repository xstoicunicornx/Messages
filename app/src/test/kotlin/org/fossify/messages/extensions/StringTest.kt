package org.fossify.messages.extensions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StringTest {
    @Test
    fun `getExtensionFromMimeType maps known image types and defaults to jpg`() {
        assertEquals(".png", "image/png".getExtensionFromMimeType())
        assertEquals(".gif", "IMAGE/GIF".getExtensionFromMimeType())
        assertEquals(".jpg", "image/heic".getExtensionFromMimeType())
    }

    @Test
    fun `isImageMimeType ignores case`() {
        assertTrue("Image/PNG".isImageMimeType())
        assertFalse("video/mp4".isImageMimeType())
    }
}
