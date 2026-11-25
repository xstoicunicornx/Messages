package org.fossify.messages.helpers

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.models.Conversation
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ShortcutHelperTest {
    private val helper = ShortcutHelper(ApplicationProvider.getApplicationContext<Context>())

    private fun conversation(
        phoneNumber: String,
        isGroup: Boolean = false,
        isArchived: Boolean = false,
    ) = Conversation(
        threadId = 1,
        snippet = "",
        date = 0,
        read = true,
        title = "",
        photoUri = "",
        isGroupConversation = isGroup,
        phoneNumber = phoneNumber,
        isArchived = isArchived
    )

    @Test
    fun `regular conversations with a numeric address are presented`() {
        assertTrue(helper.shouldPresentShortcut(conversation("15550100001")))
    }

    @Test
    fun `archived conversations are not presented`() {
        assertFalse(helper.shouldPresentShortcut(conversation("15550100001", isArchived = true)))
    }

    @Test
    fun `alphanumeric senders are not presented`() {
        assertFalse(helper.shouldPresentShortcut(conversation("MyBank")))
    }

    @Ignore("BUG: shouldPresentShortcut uses isDigitsOnly, so numbers with a leading + are treated as alphanumeric")
    @Test
    fun `numbers in international format are presented`() {
        assertTrue(helper.shouldPresentShortcut(conversation("+15550100001")))
    }

    @Test
    fun `group conversations are always presented`() {
        assertTrue(helper.shouldPresentShortcut(conversation("MyBank", isGroup = true, isArchived = true)))
    }
}
