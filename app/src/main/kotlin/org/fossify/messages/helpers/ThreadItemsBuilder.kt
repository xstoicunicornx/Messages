package org.fossify.messages.helpers

import android.provider.Telephony
import org.fossify.messages.models.Message
import org.fossify.messages.models.ThreadItem
import org.fossify.messages.models.ThreadItem.ThreadDateTime
import org.fossify.messages.models.ThreadItem.ThreadError
import org.fossify.messages.models.ThreadItem.ThreadSending
import org.fossify.messages.models.ThreadItem.ThreadSent

internal const val MIN_DATE_TIME_DIFF_SECS = 300
private const val NO_PREVIOUS_SIM_ID = -2

/**
 * Builds the thread list items for [sortedMessages], which must already be sorted by date.
 * [subscriptionIdToSimId] maps subscription ids to the SIM label shown in date separators.
 */
fun buildThreadItems(
    sortedMessages: List<Message>,
    subscriptionIdToSimId: Map<Int, String>,
): List<ThreadItem> {
    val items = ArrayList<ThreadItem>()
    var prevDateTime = 0
    var prevSIMId = NO_PREVIOUS_SIM_ID
    sortedMessages.forEachIndexed { i, message ->
        // do not show the date/time above every message, only if the difference between the 2 messages
        // is at least MIN_DATE_TIME_DIFF_SECS, or if the message is sent from a different SIM
        if (shouldShowThreadDateTime(message, prevDateTime, prevSIMId)) {
            val simCardID = subscriptionIdToSimId[message.subscriptionId] ?: "?"
            items.add(ThreadDateTime(message.date, simCardID))
            prevDateTime = message.date
        }
        items.add(message)

        if (message.type == Telephony.Sms.MESSAGE_TYPE_FAILED) {
            items.add(ThreadError(message.id, message.body, message.isMMS))
        }

        if (message.type == Telephony.Sms.MESSAGE_TYPE_OUTBOX) {
            items.add(ThreadSending(message.id, message.isMMS))
        }

        if (i == sortedMessages.lastIndex && message.type == Telephony.Sms.MESSAGE_TYPE_SENT) {
            items.add(
                ThreadSent(
                    messageId = message.id,
                    delivered = message.status == Telephony.Sms.STATUS_COMPLETE,
                    isMMS = message.isMMS,
                )
            )
        }
        prevSIMId = message.subscriptionId
    }

    return items
}

private fun shouldShowThreadDateTime(
    message: Message,
    prevDateTime: Int,
    prevSIMId: Int,
): Boolean {
    val isSentFromDifferentKnownSIM =
        prevSIMId != -1 && message.subscriptionId != -1 && prevSIMId != message.subscriptionId
    return message.date - prevDateTime > MIN_DATE_TIME_DIFF_SECS || isSentFromDifferentKnownSIM
}
