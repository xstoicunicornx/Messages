package org.fossify.messages.extensions

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioTest {
    @Test
    fun `common MMS audio formats are playable`() {
        listOf(
            "audio/amr", "audio/amr-wb", "audio/3gpp", "audio/mp4",
            "audio/mpeg", "audio/aac", "audio/ogg", "audio/x-wav",
        ).forEach { assertTrue(it, it.isPlayableAudioMimeType()) }
    }

    @Test
    fun `playable audio check rejects non audio and partial matches`() {
        assertFalse("video/mp4".isPlayableAudioMimeType())
        assertFalse("audio/mpeg3x".isPlayableAudioMimeType())
        assertFalse("audio".isPlayableAudioMimeType())
    }
}
