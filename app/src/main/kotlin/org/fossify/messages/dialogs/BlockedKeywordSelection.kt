package org.fossify.messages.dialogs

/**
 * Hands out a distinct selection key per keyword. Keys stay the same for the life of the adapter, so
 * removing keywords doesn't shift the selection, and unlike [String.hashCode] two keywords never share one.
 */
internal class BlockedKeywordSelectionKeys {
    private val keys = HashMap<String, Int>()

    fun keyOf(keyword: String): Int = keys.getOrPut(keyword) { keys.size }
}

internal fun List<String>.filterBySelectionKeys(
    selectedKeys: Set<Int>,
    selectionKeys: BlockedKeywordSelectionKeys,
): List<String> {
    return filter { selectedKeys.contains(selectionKeys.keyOf(it)) }
}
