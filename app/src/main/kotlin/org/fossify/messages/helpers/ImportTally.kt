package org.fossify.messages.helpers

import org.fossify.messages.models.BackupType
import org.fossify.messages.models.ImportResult
import org.fossify.messages.models.MessagesBackup
import org.fossify.messages.models.MmsBackup
import org.fossify.messages.models.SmsBackup

internal class ImportTally {
    var imported = 0
        private set
    var failed = 0
        private set

    fun recordImported() {
        imported++
    }

    fun recordFailed() {
        failed++
    }

    fun toImportResult(): ImportResult {
        return when {
            imported == 0 && failed == 0 -> ImportResult.IMPORT_NOTHING_NEW
            failed > 0 && imported > 0 -> ImportResult.IMPORT_PARTIAL
            failed > 0 -> ImportResult.IMPORT_FAIL
            else -> ImportResult.IMPORT_OK
        }
    }
}

@Suppress("TooGenericExceptionCaught")
internal fun restoreBackups(
    messages: List<MessagesBackup>,
    importSms: Boolean,
    importMms: Boolean,
    tally: ImportTally,
    writeSms: (SmsBackup) -> Unit,
    writeMms: (MmsBackup) -> Unit,
    onFailure: (Exception) -> Unit,
) {
    messages.forEach { message ->
        try {
            if (message.backupType == BackupType.SMS && importSms) {
                writeSms(message as SmsBackup)
                tally.recordImported()
            } else if (message.backupType == BackupType.MMS && importMms) {
                writeMms(message as MmsBackup)
                tally.recordImported()
            }
        } catch (e: Exception) {
            onFailure(e)
            tally.recordFailed()
        }
    }
}
