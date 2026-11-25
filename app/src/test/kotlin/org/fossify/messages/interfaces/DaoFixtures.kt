package org.fossify.messages.interfaces

import android.content.Context
import android.provider.Telephony
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import org.fossify.messages.databases.MessagesDatabase
import org.fossify.messages.models.Conversation
import org.fossify.messages.models.Message

internal fun inMemoryMessagesDatabase(): MessagesDatabase {
    val context = ApplicationProvider.getApplicationContext<Context>()
    return Room.inMemoryDatabaseBuilder(context, MessagesDatabase::class.java)
        .allowMainThreadQueries()
        .build()
}

internal fun testMessage(
    id: Long,
    threadId: Long = 1L,
    body: String = "message $id",
    date: Int = id.toInt(),
    read: Boolean = true,
    isMMS: Boolean = false,
    isScheduled: Boolean = false,
) = Message(
    id = id,
    body = body,
    type = Telephony.Sms.MESSAGE_TYPE_INBOX,
    status = Telephony.Sms.STATUS_NONE,
    participants = ArrayList(),
    date = date,
    read = read,
    threadId = threadId,
    isMMS = isMMS,
    attachment = null,
    senderPhoneNumber = "",
    senderName = "",
    senderPhotoUri = "",
    subscriptionId = 0,
    isScheduled = isScheduled,
)

internal fun testConversation(
    threadId: Long,
    snippet: String = "stored snippet $threadId",
    read: Boolean = true,
    isArchived: Boolean = false,
    unreadCount: Int = 0,
) = Conversation(
    threadId = threadId,
    snippet = snippet,
    date = 0,
    read = read,
    title = "title $threadId",
    photoUri = "",
    isGroupConversation = false,
    phoneNumber = "+1555000$threadId",
    isArchived = isArchived,
    unreadCount = unreadCount,
)
