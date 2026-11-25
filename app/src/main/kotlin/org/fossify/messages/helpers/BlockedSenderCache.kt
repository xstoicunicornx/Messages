package org.fossify.messages.helpers

/**
 * Remembers the blocked status of each sender so the (comparatively expensive) lookup runs once per number.
 */
class BlockedSenderCache(private val lookup: (String) -> Boolean) {
    private val blockStatus = HashMap<String, Boolean>()

    fun isBlocked(number: String): Boolean = blockStatus.getOrPut(number) { lookup(number) }
}

/**
 * A conversation is hidden when it has no resolvable participants or when any participant is blocked.
 */
fun isConversationHidden(phoneNumbers: List<String>, isBlocked: (String) -> Boolean): Boolean {
    return phoneNumbers.isEmpty() || phoneNumbers.any(isBlocked)
}
