package org.fossify.messages.helpers

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import android.provider.Telephony.Threads
import android.util.Base64
import androidx.core.net.toUri
import com.google.android.mms.pdu_alt.PduHeaders
import com.klinker.android.send_message.Utils
import org.fossify.commons.extensions.getLongValue
import org.fossify.commons.extensions.queryCursor
import org.fossify.commons.helpers.isQPlus
import org.fossify.commons.helpers.isRPlus
import org.fossify.messages.extensions.updateLastConversationMessage
import org.fossify.messages.models.MmsAddress
import org.fossify.messages.models.MmsBackup
import org.fossify.messages.models.MmsPart
import org.fossify.messages.models.SmsBackup
import java.io.IOException

class MessagesWriter(private val context: Context) {
    private val INVALID_ID = -1L
    private val contentResolver = context.contentResolver
    private val modifiedThreadIds = mutableSetOf<Long>()

    fun writeSmsMessage(smsBackup: SmsBackup) {
        val contentValues = smsBackup.toContentValues()
        val threadId = Utils.getOrCreateThreadId(context, smsBackup.address)
        contentValues.put(Sms.THREAD_ID, threadId)
        if (!smsExist(smsBackup)) {
            modifiedThreadIds.add(threadId)
            contentResolver.insert(Sms.CONTENT_URI, contentValues)
        }
    }

    private fun smsExist(smsBackup: SmsBackup): Boolean {
        val uri = Sms.CONTENT_URI
        val projection = arrayOf(Sms._ID)
        val selection = "${Sms.DATE} = ? AND ${Sms.ADDRESS} = ? AND ${Sms.TYPE} = ?"
        val selectionArgs = arrayOf(
            smsBackup.date.toString(), smsBackup.address, smsBackup.type.toString()
        )

        var exists = false
        context.queryCursor(uri, projection, selection, selectionArgs) {
            exists = it.count > 0
        }
        return exists
    }

    fun writeMmsMessage(mmsBackup: MmsBackup) {
        // 1. write mms msg, get the msg_id, check if mms exists before writing
        // 2. write parts - parts depend on the msg id, check if part exist before writing, write data if it is a non-text part
        // 3. write the addresses, address depends on msg id too, check if address exist before writing
        val contentValues = mmsBackup.toContentValues()
        val threadId = getMmsThreadId(mmsBackup)
        if (threadId != INVALID_ID) {
            contentValues.put(Mms.THREAD_ID, threadId)
            if (!mmsExist(mmsBackup)) {
                modifiedThreadIds.add(threadId)
                contentResolver.insert(Mms.CONTENT_URI, contentValues)
            }
            val messageId = getMmsId(mmsBackup)
            if (messageId != INVALID_ID) {
                mmsBackup.parts.forEach { writeMmsPart(it, messageId) }
                mmsBackup.addresses.forEach { writeMmsAddress(it, messageId) }
            }
        }
    }

    private fun getMmsThreadId(mmsBackup: MmsBackup): Long {
        // Incoming messages also list our own number as a recipient, so only the sender is used.
        val addresses = when (mmsBackup.messageBox) {
            Mms.MESSAGE_BOX_INBOX -> mmsBackup.addresses.filter { it.type == PduHeaders.FROM }.take(1)
            else -> mmsBackup.addresses.filter { it.type == PduHeaders.TO }
        }.map { it.address }.filter { it.isNotEmpty() }.toSet()

        return if (addresses.isNotEmpty()) {
            Threads.getOrCreateThreadId(context, addresses)
        } else {
            INVALID_ID
        }
    }

    private fun getMmsId(mmsBackup: MmsBackup): Long {
        val threadId = getMmsThreadId(mmsBackup)
        val uri = Mms.CONTENT_URI
        val projection = arrayOf(Mms._ID)
        val selection = "${Mms.DATE} = ? AND ${Mms.DATE_SENT} = ? AND ${Mms.THREAD_ID} = ? AND ${Mms.MESSAGE_BOX} = ?"
        val selectionArgs = arrayOf(
            mmsBackup.date.toString(),
            mmsBackup.dateSent.toString(),
            threadId.toString(),
            mmsBackup.messageBox.toString()
        )
        var id = INVALID_ID
        context.queryCursor(uri, projection, selection, selectionArgs) {
            id = it.getLongValue(Mms._ID)
        }

        return id
    }

    private fun mmsExist(mmsBackup: MmsBackup): Boolean {
        return getMmsId(mmsBackup) != INVALID_ID
    }

    @SuppressLint("NewApi")
    private fun mmsAddressExist(mmsAddress: MmsAddress, messageId: Long): Boolean {
        val addressUri = if (isRPlus()) {
            Mms.Addr.getAddrUriForMessage(messageId.toString())
        } else {
            Uri.parse("content://mms/$messageId/addr")
        }

        val projection = arrayOf(Mms.Addr._ID)
        val selection = "${Mms.Addr.TYPE} = ? AND ${Mms.Addr.ADDRESS} = ? AND ${Mms.Addr.MSG_ID} = ?"
        val selectionArgs = arrayOf(
            mmsAddress.type.toString(),
            mmsAddress.address,
            messageId.toString()
        )
        var exists = false
        context.queryCursor(addressUri, projection, selection, selectionArgs) {
            exists = it.count > 0
        }
        return exists
    }

    @SuppressLint("NewApi")
    private fun writeMmsAddress(mmsAddress: MmsAddress, messageId: Long) {
        if (!mmsAddressExist(mmsAddress, messageId)) {
            val addressUri = if (isRPlus()) {
                Mms.Addr.getAddrUriForMessage(messageId.toString())
            } else {
                Uri.parse("content://mms/$messageId/addr")
            }

            val contentValues = mmsAddress.toContentValues()
            contentValues.put(Mms.Addr.MSG_ID, messageId)
            contentResolver.insert(addressUri, contentValues)
        }
    }

    @SuppressLint("NewApi")
    private fun writeMmsPart(mmsPart: MmsPart, messageId: Long) {
        val fileBytes = getPartFileBytes(mmsPart)
        val existingPartId = findMmsPart(mmsPart, fileBytes, messageId)
        if (existingPartId == INVALID_ID) {
            val uri = Uri.parse("content://mms/${messageId}/part")
            val contentValues = mmsPart.toContentValues()
            contentValues.put(Mms.Part.MSG_ID, messageId)
            val partUri = contentResolver.insert(uri, contentValues)
            if (partUri != null && fileBytes != null) {
                writePartFile(partUri, fileBytes)
            }
        } else if (fileBytes != null && readPartFile(existingPartId) == null) {
            // Earlier imports wrote the row but not the file of text parts stored as files.
            writePartFile(getPartUri(existingPartId), fileBytes)
        }
    }

    private fun getPartFileBytes(mmsPart: MmsPart): ByteArray? {
        return try {
            when {
                mmsPart.isNonText() -> Base64.decode(mmsPart.data, Base64.DEFAULT)
                mmsPart.isTextFile() -> mmsPart.data!!.toByteArray(Charsets.UTF_8)
                else -> null
            }
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun writePartFile(partUri: Uri, bytes: ByteArray) {
        try {
            contentResolver.openOutputStream(partUri).use {
                it!!.write(bytes)
            }
        } catch (e: Exception) {

        }
    }

    /** Returns the file contents of a part, or null if it has no file. */
    private fun readPartFile(partId: Long): ByteArray? {
        return try {
            contentResolver.openInputStream(getPartUri(partId))?.use { it.readBytes() }
        } catch (_: IOException) {
            null
        }
    }

    @SuppressLint("NewApi")
    private fun getPartUri(partId: Long): Uri {
        return if (isQPlus()) {
            Mms.Part.CONTENT_URI.buildUpon().appendPath(partId.toString()).build()
        } else {
            "content://mms/part/$partId".toUri()
        }
    }

    /**
     * Returns the id of an existing part with the same columns and file contents as [mmsPart], or
     * [INVALID_ID]. A matching part without a file is returned too, so its file can be restored.
     */
    @SuppressLint("NewApi")
    private fun findMmsPart(mmsPart: MmsPart, fileBytes: ByteArray?, messageId: Long): Long {
        val uri = "content://mms/${messageId}/part".toUri()
        val projection = arrayOf(Mms.Part._ID)
        val columns = mapOf(
            Mms.Part.MSG_ID to messageId.toString(),
            Mms.Part.CONTENT_TYPE to mmsPart.contentType,
            Mms.Part.SEQ to mmsPart.sequenceOrder.toString(),
            Mms.Part.CONTENT_LOCATION to mmsPart.contentLocation,
            Mms.Part.CONTENT_ID to mmsPart.contentId,
            Mms.Part.NAME to mmsPart.name,
            Mms.Part.FILENAME to mmsPart.filename,
            Mms.Part.TEXT to mmsPart.text,
        )
        // Selection arguments can't be null, so null values are matched with IS NULL.
        val selection = columns.entries.joinToString(" AND ") { (column, value) ->
            if (value == null) "$column IS NULL" else "$column = ?"
        }
        val selectionArgs = columns.values.filterNotNull().toTypedArray()

        var id = INVALID_ID
        context.queryCursor(uri, projection, selection, selectionArgs) {
            val partId = it.getLongValue(Mms.Part._ID)
            val existingBytes = if (fileBytes != null) readPartFile(partId) else null
            if (id == INVALID_ID && (existingBytes == null || existingBytes.contentEquals(fileBytes))) {
                id = partId
            }
        }
        return id
    }

    /** Fixes the timestamps of all conversations modified by previous writes. */
    fun fixConversationDates() {
        // This method should be called after messages are written, to set the correct conversation
        // timestamps.
        //
        // It is necessary because when we insert a message, Android's Telephony provider sets the
        // conversation date to the current time rather than the time of the message that was
        // inserted. Source code reference:
        // https://android.googlesource.com/platform/packages/providers/TelephonyProvider/+/android14-release/src/com/android/providers/telephony/MmsSmsDatabaseHelper.java#134
        context.updateLastConversationMessage(modifiedThreadIds)
    }
}
