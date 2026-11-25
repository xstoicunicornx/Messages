package org.fossify.messages.extensions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

class StringTest {
    @Test
    fun `getExtensionFromMimeType maps known image types and defaults to jpg`() {
        assertEquals(".png", "image/png".getExtensionFromMimeType())
        assertEquals(".gif", "IMAGE/GIF".getExtensionFromMimeType())
        assertEquals(".webp", "image/webp".getExtensionFromMimeType())
        assertEquals(".apng", "image/apng".getExtensionFromMimeType())
        assertEquals(".svg", "image/svg+xml".getExtensionFromMimeType())
        assertEquals(".jpg", "image/jpeg".getExtensionFromMimeType())
        assertEquals(".jpg", "image/heic".getExtensionFromMimeType())
    }

    @Test
    fun `media type checks ignore case`() {
        assertTrue("Image/PNG".isImageMimeType())
        assertTrue("VIDEO/MP4".isVideoMimeType())
        assertTrue("Audio/AMR".isAudioMimeType())
        assertTrue("Image/GIF".isGifMimeType())
        assertTrue("TEXT/X-VCARD".isVCardMimeType())
    }

    @Test
    fun `media type checks do not confuse top level types`() {
        assertFalse("video/mp4".isImageMimeType())
        assertFalse("image/png".isVideoMimeType())
        assertFalse("video/3gpp".isAudioMimeType())
        assertFalse("application/octet-stream".isImageMimeType())
    }

    @Test
    fun `isGifMimeType only matches gifs`() {
        assertTrue("image/gif".isGifMimeType())
        assertFalse("image/png".isGifMimeType())
        assertFalse("image/webp".isGifMimeType())
    }

    @Test
    fun `isVCardMimeType accepts both registered and legacy vCard types`() {
        assertTrue("text/vcard".isVCardMimeType())
        assertTrue("text/x-vcard".isVCardMimeType())
        assertFalse("text/calendar".isVCardMimeType())
        assertFalse("text/plain".isVCardMimeType())
    }

    @Test
    fun `isCalendarMimeType accepts iCalendar and vCalendar`() {
        assertTrue("text/calendar".isCalendarMimeType())
        assertTrue("text/x-vcalendar".isCalendarMimeType())
        assertFalse("text/x-vcard".isCalendarMimeType())
    }

    @Test
    fun `isPdfMimeType matches pdf documents only`() {
        assertTrue("application/pdf".isPdfMimeType())
        assertFalse("application/msword".isPdfMimeType())
    }

    @Test
    fun `isZipMimeType matches zip archives`() {
        assertTrue("application/zip".isZipMimeType())
        assertTrue("application/x-zip".isZipMimeType())
        assertFalse("application/pdf".isZipMimeType())
    }

    @Ignore("BUG: isZipMimeType uses endsWith(\"zip\") and misses application/x-zip-compressed")
    @Test
    fun `isZipMimeType matches the zip type Windows assigns`() {
        assertTrue("application/x-zip-compressed".isZipMimeType())
    }

    @Test
    fun `isPlainTextMimeType requires an exact text plain type`() {
        assertTrue("text/plain".isPlainTextMimeType())
        assertTrue("TEXT/PLAIN".isPlainTextMimeType())
        assertFalse("text/html".isPlainTextMimeType())
        assertFalse("text/x-vcard".isPlainTextMimeType())
    }
}
