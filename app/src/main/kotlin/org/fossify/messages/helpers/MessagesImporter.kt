package org.fossify.messages.helpers

import android.net.Uri
import kotlinx.serialization.SerializationException
import org.fossify.commons.extensions.showErrorToast
import org.fossify.commons.extensions.toast
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.commons.helpers.isUpsideDownCakePlus
import org.fossify.messages.activities.SimpleActivity
import org.fossify.messages.dialogs.ImportMessagesDialog
import org.fossify.messages.extensions.config
import org.fossify.messages.models.ImportResult
import org.fossify.messages.models.MessagesBackup
import java.io.InputStream


class MessagesImporter(private val activity: SimpleActivity) {

    private val messageWriter = MessagesWriter(activity)
    private val config = activity.config
    private val tally = ImportTally()

    fun importMessages(uri: Uri) {
        try {
            val fileType = activity.contentResolver.getType(uri).orEmpty()
            val isXml = isXmlBackup(fileType, uri.path) { getInputStreamFromUri(uri) }
            if (isXml) {
                activity.toast(org.fossify.commons.R.string.importing)
                getInputStreamFromUri(uri)!!.importXml()
            } else {
                importJson(uri)
            }
        } catch (e: Throwable) { // also catch OutOfMemoryError etc.
            activity.showErrorToast(e.toString())
        }
    }

    private fun importJson(uri: Uri) {
        try {
            val deserializedList =
                activity.contentResolver.openInputStream(uri)!!.buffered().use { inputStream ->
                    MessagesBackupJson.decode(inputStream)
                }

            if (deserializedList.isEmpty()) {
                activity.toast(org.fossify.commons.R.string.no_entries_for_importing)
                return
            }

            val messages = if (isUpsideDownCakePlus()) {
                // workaround for messages not being imported on Android 14 when the device
                // has a different subscriptionId (see #191)
                deserializedList.withoutSubscriptionIds()
            } else {
                deserializedList
            }

            ImportMessagesDialog(activity, messages)
        } catch (_: SerializationException) {
            activity.toast(org.fossify.commons.R.string.invalid_file_format)
        } catch (_: IllegalArgumentException) {
            activity.toast(org.fossify.commons.R.string.invalid_file_format)
        } catch (e: Exception) {
            activity.showErrorToast(e)
        }
    }

    fun restoreMessages(messagesBackup: List<MessagesBackup>, callback: (ImportResult) -> Unit) {
        ensureBackgroundThread {
            try {
                restoreBackups(
                    messages = messagesBackup,
                    importSms = config.importSms,
                    importMms = config.importMms,
                    tally = tally,
                    writeSms = messageWriter::writeSmsMessage,
                    writeMms = messageWriter::writeMmsMessage,
                    onFailure = { activity.showErrorToast(it) }
                )

                messageWriter.fixConversationDates()
                refreshConversations()
            } catch (e: Exception) {
                activity.showErrorToast(e)
            }

            callback.invoke(tally.toImportResult())
        }
    }

    private fun InputStream.importXml() {
        try {
            bufferedReader().use { reader ->
                parseSmsBackupXml(
                    reader = reader,
                    importSms = config.importSms,
                    onSms = { message ->
                        messageWriter.writeSmsMessage(message)
                        tally.recordImported()
                    },
                    onFailure = { e ->
                        activity.showErrorToast(e)
                        tally.recordFailed()
                    }
                )
                refreshConversations()
            }
            when {
                tally.failed > 0 && tally.imported > 0 -> {
                    activity.toast(org.fossify.commons.R.string.importing_some_entries_failed)
                }

                tally.failed > 0 -> activity.toast(org.fossify.commons.R.string.importing_failed)
                else -> activity.toast(org.fossify.commons.R.string.importing_successful)
            }
        } catch (_: Exception) {
            activity.toast(org.fossify.commons.R.string.invalid_file_format)
        }
    }

    private fun getInputStreamFromUri(uri: Uri): InputStream? {
        return try {
            activity.contentResolver.openInputStream(uri)
        } catch (_: Exception) {
            null
        }
    }
}
