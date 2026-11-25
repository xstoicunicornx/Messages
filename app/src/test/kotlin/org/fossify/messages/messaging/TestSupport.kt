package org.fossify.messages.messaging

import android.provider.Telephony
import com.klinker.android.send_message.Settings
import org.fossify.commons.models.PhoneNumber
import org.fossify.commons.models.SimpleContact
import org.fossify.messages.databases.MessagesDatabase
import org.fossify.messages.models.Message
import org.fossify.messages.models.MessageAttachment

/**
 * getSmsManager() caches an SmsManager in a static field that outlives Robolectric's
 * per-test SmsManager instances. Asking for a different subscription forces the next
 * call to fetch a fresh instance.
 */
internal fun resetSmsManagerCache() {
    getSmsManager(Settings.DEFAULT_SUBSCRIPTION_ID)
}

/** MessagesDatabase is a static singleton bound to the first test's Application. */
internal fun resetMessagesDatabase() {
    val field = MessagesDatabase::class.java.getDeclaredField("db")
    field.isAccessible = true
    (field.get(null) as MessagesDatabase?)?.close()
    field.set(null, null)
}

internal fun scheduledMessage(
    id: Long,
    millis: Long,
    threadId: Long = id,
    addresses: List<String> = listOf("5551234"),
    body: String = "scheduled hello",
    subscriptionId: Int = 1,
    isScheduled: Boolean = true,
) = Message(
    id = id,
    body = body,
    type = Telephony.Sms.MESSAGE_TYPE_QUEUED,
    status = Telephony.Sms.STATUS_NONE,
    participants = addresses.mapIndexedTo(ArrayList()) { index, address ->
        SimpleContact(
            rawId = index,
            contactId = index,
            name = address,
            photoUri = "",
            phoneNumbers = arrayListOf(PhoneNumber(address, 0, "", address)),
            birthdays = ArrayList(),
            anniversaries = ArrayList()
        )
    },
    date = (millis / 1000).toInt(),
    read = false,
    threadId = threadId,
    isMMS = false,
    attachment = MessageAttachment(id, body, ArrayList()),
    senderPhoneNumber = "",
    senderName = "",
    senderPhotoUri = "",
    subscriptionId = subscriptionId,
    isScheduled = isScheduled
)

/** Room refuses main thread queries, and Robolectric runs tests on the main thread. */
internal fun <T> runOffMainThread(block: () -> T): T {
    var result: Result<T>? = null
    val thread = Thread { result = runCatching(block) }
    thread.start()
    thread.join()
    return result!!.getOrThrow()
}
