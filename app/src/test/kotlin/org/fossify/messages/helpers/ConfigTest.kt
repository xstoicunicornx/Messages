package org.fossify.messages.helpers

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.R
import org.fossify.messages.extensions.config
import org.fossify.messages.extensions.removeDiacriticsIfNeeded
import org.fossify.messages.extensions.shouldUnarchive
import org.fossify.messages.models.Conversation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConfigTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val config get() = context.config

    private fun conversation(threadId: Long) = Conversation(
        threadId = threadId,
        snippet = "",
        date = 0,
        read = true,
        title = "",
        photoUri = "",
        isGroupConversation = false,
        phoneNumber = "123"
    )

    @Test
    fun `composer and sending settings are off by default`() {
        assertFalse(config.showCharacterCounter)
        assertFalse(config.useSimpleCharacters)
        assertFalse(config.sendOnEnter)
        assertFalse(config.enableDeliveryReports)
        assertFalse(config.sendLongMessageMMS)
        assertFalse(config.sendGroupMessageMMS)
    }

    @Test
    fun `MMS size limit and lock screen visibility have sensible defaults`() {
        assertEquals(FILE_SIZE_200_KB, config.mmsFileSizeLimit)
        assertEquals(LOCK_SCREEN_SENDER_MESSAGE, config.lockScreenVisibilitySetting)
    }

    @Test
    fun `backup, archive and recycle bin defaults`() {
        assertTrue(config.exportSms)
        assertTrue(config.exportMms)
        assertTrue(config.importSms)
        assertTrue(config.importMms)
        assertTrue(config.isArchiveAvailable)
        assertFalse(config.keepConversationsArchived)
        assertFalse(config.useRecycleBin)
        assertEquals(0L, config.lastRecycleBinCheck)
    }

    @Test
    fun `settings persist across config instances`() {
        config.sendOnEnter = true
        config.showCharacterCounter = true
        config.sendLongMessageMMS = true
        config.mmsFileSizeLimit = FILE_SIZE_NONE
        config.lockScreenVisibilitySetting = LOCK_SCREEN_NOTHING

        val reloaded = Config.newInstance(context)
        assertTrue(reloaded.sendOnEnter)
        assertTrue(reloaded.showCharacterCounter)
        assertTrue(reloaded.sendLongMessageMMS)
        assertEquals(FILE_SIZE_NONE, reloaded.mmsFileSizeLimit)
        assertEquals(LOCK_SCREEN_NOTHING, reloaded.lockScreenVisibilitySetting)
    }

    @Test
    fun `group MMS preference counts as resolved once set, even to false`() {
        assertFalse(config.isGroupMessageMmsPreferenceResolved)
        config.sendGroupMessageMMS = false
        assertTrue(config.isGroupMessageMmsPreferenceResolved)
        assertFalse(config.sendGroupMessageMMS)
    }

    @Test
    fun `keyboard height defaults to the default dimension`() {
        val expected = context.resources.getDimensionPixelSize(R.dimen.default_keyboard_height)
        assertEquals(expected, config.keyboardHeight)
        config.keyboardHeight = expected + 100
        assertEquals(expected + 100, config.keyboardHeight)
    }

    @Test
    fun `preferred SIM is stored per number`() {
        assertEquals(0, config.getUseSIMIdAtNumber("+15550100001"))
        config.saveUseSIMIdAtNumber("+15550100001", 2)
        assertEquals(2, config.getUseSIMIdAtNumber("+15550100001"))
        assertEquals(0, config.getUseSIMIdAtNumber("+15550100002"))
    }

    @Test
    fun `pinning and unpinning conversations by thread id`() {
        config.addPinnedConversationByThreadId(1)
        config.addPinnedConversations(listOf(conversation(2), conversation(3)))
        config.addPinnedConversationByThreadId(1)
        assertEquals(setOf("1", "2", "3"), config.pinnedConversations)

        config.removePinnedConversationByThreadId(2)
        config.removePinnedConversations(listOf(conversation(3)))
        assertEquals(setOf("1"), Config.newInstance(context).pinnedConversations)
    }

    @Test
    fun `custom notification threads can be added and removed`() {
        config.addCustomNotificationsByThreadId(10)
        config.addCustomNotificationsByThreadId(11)
        config.removeCustomNotificationsByThreadId(10)
        assertEquals(setOf("11"), Config.newInstance(context).customNotifications)
    }

    @Test
    fun `new messages unarchive conversations unless the user keeps them archived`() {
        assertTrue(context.shouldUnarchive())
        config.keepConversationsArchived = true
        assertFalse(context.shouldUnarchive())
        config.keepConversationsArchived = false
        config.isArchiveAvailable = false
        assertFalse(context.shouldUnarchive())
    }

    @Test
    fun `diacritics are only removed when simple characters are enabled`() {
        assertEquals("Crème brûlée à Zürich", context.removeDiacriticsIfNeeded("Crème brûlée à Zürich"))
        config.useSimpleCharacters = true
        assertEquals("Creme brulee a Zurich", context.removeDiacriticsIfNeeded("Crème brûlée à Zürich"))
    }

    @Test
    fun `unknown senders are not silenced and nobody is a known sender by default`() {
        assertFalse(config.silenceUnknownSenders)
        assertTrue(config.knownSenders.isEmpty())
    }

    @Test
    fun `unknown sender settings persist`() {
        config.silenceUnknownSenders = true
        config.knownSenders = setOf("+15550100001", "+15550100002")

        val reloaded = Config.newInstance(context)
        assertTrue(reloaded.silenceUnknownSenders)
        assertEquals(setOf("+15550100001", "+15550100002"), reloaded.knownSenders)
    }
}
