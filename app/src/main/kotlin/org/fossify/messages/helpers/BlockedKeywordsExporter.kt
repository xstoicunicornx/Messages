package org.fossify.messages.helpers

import org.fossify.commons.helpers.ExportResult
import java.io.OutputStream

object BlockedKeywordsExporter {

    fun exportBlockedKeywords(
        blockedKeywords: ArrayList<String>,
        outputStream: OutputStream?,
        callback: (result: ExportResult) -> Unit,
    ) {
        if (outputStream == null) {
            callback.invoke(ExportResult.EXPORT_FAIL)
            return
        }

        try {
            outputStream.bufferedWriter().use { out ->
                out.write(encodeBlockedKeywords(blockedKeywords))
            }
            callback.invoke(ExportResult.EXPORT_OK)
        } catch (e: Exception) {
            callback.invoke(ExportResult.EXPORT_FAIL)
        }
    }
}

private const val BLOCKED_KEYWORDS_ESCAPE = '\\'

/**
 * Joins [keywords] with [BLOCKED_KEYWORDS_EXPORT_DELIMITER], escaping delimiters and escape characters
 * inside a keyword with a backslash so [decodeBlockedKeywords] can split them back apart.
 */
internal fun encodeBlockedKeywords(keywords: List<String>): String {
    return keywords.joinToString(BLOCKED_KEYWORDS_EXPORT_DELIMITER) { keyword ->
        keyword
            .replace("$BLOCKED_KEYWORDS_ESCAPE", "$BLOCKED_KEYWORDS_ESCAPE$BLOCKED_KEYWORDS_ESCAPE")
            .replace(BLOCKED_KEYWORDS_EXPORT_DELIMITER, "$BLOCKED_KEYWORDS_ESCAPE$BLOCKED_KEYWORDS_EXPORT_DELIMITER")
    }
}

/**
 * Splits text written by [encodeBlockedKeywords] into trimmed, non-blank keywords.
 * Files exported before escaping was added contain no backslashes and decode the same way.
 */
internal fun decodeBlockedKeywords(text: String): List<String> {
    val delimiter = BLOCKED_KEYWORDS_EXPORT_DELIMITER.single()
    val keywords = ArrayList<String>()
    val current = StringBuilder()
    var escaped = false
    text.forEach { char ->
        when {
            escaped -> {
                current.append(char)
                escaped = false
            }

            char == BLOCKED_KEYWORDS_ESCAPE -> escaped = true
            char == delimiter -> {
                keywords.add(current.toString())
                current.clear()
            }

            else -> current.append(char)
        }
    }
    keywords.add(current.toString())
    return keywords.map { it.trim() }.filter { it.isNotEmpty() }
}
