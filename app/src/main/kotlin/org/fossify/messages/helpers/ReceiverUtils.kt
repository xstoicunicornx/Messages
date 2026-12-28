package org.fossify.messages.helpers

import android.content.Context
import org.fossify.messages.extensions.config

object ReceiverUtils {

    fun isMessageFilteredOut(context: Context, body: String): Boolean {
        for (blockedKeyword in context.config.blockedKeywords) {
            // a blank keyword would match every message, so it never filters anything
            val keyword = blockedKeyword.trim()
            if (keyword.isNotEmpty() && body.contains(keyword, ignoreCase = true)) {
                return true
            }
        }

        return false
    }
}
