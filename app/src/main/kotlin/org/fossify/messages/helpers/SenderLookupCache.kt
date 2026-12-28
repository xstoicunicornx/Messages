package org.fossify.messages.helpers

import org.fossify.commons.helpers.ContactLookupResult
import java.util.concurrent.ConcurrentHashMap

/**
 * Contact lookups for sender numbers, kept for as long as the app process runs. Refreshed from the unknown
 * senders screen menu, and per number by notifications and by saving a number to contacts from that screen.
 */
object SenderLookupCache {
    private val results = ConcurrentHashMap<String, ContactLookupResult>()
    private val sendersToRecheck = ConcurrentHashMap.newKeySet<String>()

    operator fun get(number: String): ContactLookupResult? = results[number]

    operator fun set(number: String, result: ContactLookupResult) {
        results[number] = result
    }

    fun clear() = results.clear()

    // For numbers that may be saved to contacts outside the app; call recheck() once back.
    fun markForRecheck(number: String) {
        sendersToRecheck.add(number)
    }

    fun recheck() {
        sendersToRecheck.toList().forEach {
            results.remove(it)
            sendersToRecheck.remove(it)
        }
    }
}
