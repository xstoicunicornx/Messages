package org.fossify.messages.helpers

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import org.fossify.messages.models.MessagesBackup
import org.fossify.messages.models.MmsBackup
import org.fossify.messages.models.SmsBackup
import java.io.InputStream
import java.io.OutputStream

@OptIn(ExperimentalSerializationApi::class)
internal object MessagesBackupJson {
    private val exportJson = Json { encodeDefaults = true }

    fun encode(messages: List<MessagesBackup>, outputStream: OutputStream) {
        exportJson.encodeToStream(messages, outputStream)
    }

    fun decode(inputStream: InputStream): List<MessagesBackup> {
        return Json.decodeFromStream<List<MessagesBackup>>(inputStream)
    }
}

internal fun List<MessagesBackup>.withoutSubscriptionIds(): List<MessagesBackup> {
    return map { message ->
        when (message) {
            is SmsBackup -> message.copy(subscriptionId = -1)
            is MmsBackup -> message.copy(subscriptionId = -1)
        }
    }
}
