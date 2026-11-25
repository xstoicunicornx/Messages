package org.fossify.messages

import android.provider.Telephony
import org.fossify.commons.models.PhoneNumber
import org.fossify.commons.models.SimpleContact
import org.fossify.messages.models.Message

internal object PresentationTestFixtures {
    fun contact(
        name: String,
        vararg numbers: String,
        id: Int = name.hashCode(),
    ): SimpleContact {
        val phoneNumbers = numbers.map { PhoneNumber(it, 0, "", it) }
        return SimpleContact(
            rawId = id,
            contactId = id,
            name = name,
            photoUri = "",
            phoneNumbers = ArrayList(phoneNumbers),
            birthdays = ArrayList(),
            anniversaries = ArrayList()
        )
    }

    fun message(
        id: Long,
        date: Int,
        type: Int = Telephony.Sms.MESSAGE_TYPE_INBOX,
        status: Int = Telephony.Sms.STATUS_NONE,
        subscriptionId: Int = 1,
        isMMS: Boolean = false,
        body: String = "body $id",
        participants: ArrayList<SimpleContact> = arrayListOf(contact("Alice", "123")),
        senderPhoneNumber: String = "",
        senderName: String = "",
    ) = Message(
        id = id,
        body = body,
        type = type,
        status = status,
        participants = participants,
        date = date,
        read = true,
        threadId = 1L,
        isMMS = isMMS,
        attachment = null,
        senderPhoneNumber = senderPhoneNumber,
        senderName = senderName,
        senderPhotoUri = "",
        subscriptionId = subscriptionId
    )
}
