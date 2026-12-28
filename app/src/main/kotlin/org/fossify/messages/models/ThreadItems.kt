package org.fossify.messages.models

/**
 * Thread item representations for the main thread recyclerview. [Message] is also a [ThreadItem]
 */
sealed class ThreadItem {
    data class ThreadDateTime(val date: Int, val simID: String) : ThreadItem()
    data class ThreadError(val messageId: Long, val messageText: String, val isMMS: Boolean) : ThreadItem()
    data class ThreadSent(val messageId: Long, val delivered: Boolean, val isMMS: Boolean) : ThreadItem()
    data class ThreadSending(val messageId: Long, val isMMS: Boolean) : ThreadItem()
}
