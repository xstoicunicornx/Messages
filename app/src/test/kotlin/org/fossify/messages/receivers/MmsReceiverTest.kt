package org.fossify.messages.receivers

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.extensions.config
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MmsReceiverTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val receiver = MmsReceiver()

    @Test
    fun `mms content with a blocked keyword is blocked`() {
        context.config.blockedKeywords = setOf("lottery")
        assertTrue(receiver.isContentBlocked(context, "You won the Lottery!"))
    }

    @Test
    fun `mms content without blocked keywords is allowed`() {
        context.config.blockedKeywords = setOf("lottery")
        assertFalse(receiver.isContentBlocked(context, "Photo from the trip"))
    }
}
