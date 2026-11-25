package org.fossify.messages.dialogs

internal fun List<String>.filterBySelectionKeys(selectedKeys: Set<Int>): List<String> {
    return filter { selectedKeys.contains(it.hashCode()) }
}
