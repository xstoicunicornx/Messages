package org.fossify.messages.helpers

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import android.provider.Telephony.Threads
import org.robolectric.Robolectric
import org.robolectric.shadows.ShadowContentResolver
import java.io.File
import java.io.FileNotFoundException

/**
 * A minimal stand-in for the Telephony provider, backed by an in-memory SQLite database so that
 * the selections used by the app are evaluated for real. Only the URIs used by backup import and
 * export are supported.
 */
class FakeTelephonyProvider : ContentProvider() {

    lateinit var db: SQLiteDatabase
        private set
    private lateinit var partsDir: File

    override fun onCreate(): Boolean {
        db = SQLiteDatabase.create(null)
        partsDir = File(context!!.cacheDir, "fake-telephony-parts").apply {
            deleteRecursively()
            mkdirs()
        }
        // Column types follow the real Telephony provider, since SQLite type affinity decides
        // whether string selection arguments match numeric columns.
        createTable(
            SMS_TABLE,
            "${Sms.THREAD_ID} INTEGER", "${Sms.SUBSCRIPTION_ID} INTEGER", "${Sms.ADDRESS} TEXT",
            "${Sms.BODY} TEXT", "${Sms.DATE} INTEGER", "${Sms.DATE_SENT} INTEGER", "${Sms.LOCKED} INTEGER",
            "${Sms.PROTOCOL} INTEGER", "${Sms.READ} INTEGER", "${Sms.STATUS} INTEGER", "${Sms.TYPE} INTEGER",
            "${Sms.SERVICE_CENTER} TEXT",
        )
        createTable(
            PDU_TABLE,
            "${Mms.THREAD_ID} INTEGER", "${Mms.CREATOR} TEXT", "${Mms.CONTENT_TYPE} TEXT",
            "${Mms.DELIVERY_REPORT} INTEGER", "${Mms.DATE} INTEGER", "${Mms.DATE_SENT} INTEGER",
            "${Mms.LOCKED} INTEGER", "${Mms.MESSAGE_TYPE} INTEGER", "${Mms.MESSAGE_BOX} INTEGER",
            "${Mms.READ} INTEGER", "${Mms.READ_REPORT} INTEGER", "${Mms.SEEN} INTEGER", "${Mms.TEXT_ONLY} INTEGER",
            "${Mms.STATUS} INTEGER", "${Mms.SUBJECT} TEXT", "${Mms.SUBJECT_CHARSET} INTEGER",
            "${Mms.SUBSCRIPTION_ID} INTEGER", "${Mms.TRANSACTION_ID} TEXT",
        )
        createTable(
            PART_TABLE,
            "${Mms.Part.MSG_ID} INTEGER", "${Mms.Part.CONTENT_DISPOSITION} TEXT", "${Mms.Part.CHARSET} INTEGER",
            "${Mms.Part.CONTENT_ID} TEXT", "${Mms.Part.CONTENT_LOCATION} TEXT", "${Mms.Part.CONTENT_TYPE} TEXT",
            "${Mms.Part.CT_START} INTEGER", "${Mms.Part.CT_TYPE} TEXT", "${Mms.Part.FILENAME} TEXT",
            "${Mms.Part.NAME} TEXT", "${Mms.Part.SEQ} INTEGER", "${Mms.Part.TEXT} TEXT",
        )
        createTable(
            ADDR_TABLE,
            "${Mms.Addr.MSG_ID} INTEGER", "${Mms.Addr.ADDRESS} TEXT", "${Mms.Addr.TYPE} INTEGER",
            "${Mms.Addr.CHARSET} INTEGER",
        )
        createTable(THREADS_TABLE, "$RECIPIENTS TEXT", "${Threads.DATE} INTEGER")
        return true
    }

    private fun createTable(name: String, vararg columns: String) {
        db.execSQL("CREATE TABLE $name (_id INTEGER PRIMARY KEY AUTOINCREMENT, ${columns.joinToString()})")
    }

    /** Returns the thread id for [recipients], creating the thread if needed. */
    fun threadIdFor(recipients: Collection<String>): Long {
        val key = recipients.sorted().joinToString(" ")
        db.query(THREADS_TABLE, arrayOf("_id"), "$RECIPIENTS = ?", arrayOf(key), null, null, null).use {
            if (it.moveToFirst()) return it.getLong(0)
        }
        return db.insert(THREADS_TABLE, null, ContentValues().apply { put(RECIPIENTS, key) })
    }

    fun rows(table: String, orderBy: String = "_id"): List<Map<String, Any?>> {
        return db.query(table, null, null, null, null, null, orderBy).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        (0 until cursor.columnCount).associate { i ->
                            cursor.getColumnName(i) to when (cursor.getType(i)) {
                                Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(i)
                                Cursor.FIELD_TYPE_NULL -> null
                                Cursor.FIELD_TYPE_BLOB -> cursor.getBlob(i)
                                else -> cursor.getString(i)
                            }
                        }
                    )
                }
            }
        }
    }

    fun partFile(partId: Long) = File(partsDir, "part_$partId")

    private fun tableFor(uri: Uri): String? {
        val segments = uri.pathSegments
        return when (uri.authority) {
            "sms" -> SMS_TABLE.takeIf { segments.isEmpty() }
            "mms" -> when {
                segments.isEmpty() -> PDU_TABLE
                segments == listOf("part") -> PART_TABLE
                segments.size == 2 && segments[1] == "part" -> PART_TABLE
                segments.size == 2 && segments[1] == "addr" -> ADDR_TABLE
                else -> null
            }

            else -> null
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        if (uri.authority == "mms-sms") {
            return when (uri.pathSegments.firstOrNull()) {
                "threadID" -> MatrixCursor(arrayOf("_id")).apply {
                    addRow(arrayOf(threadIdFor(uri.getQueryParameters("recipient"))))
                }

                "conversations" -> db.query(
                    CONVERSATIONS_VIEW, projection, selection, selectionArgs, null, null, sortOrder
                )

                else -> null
            }
        }

        val table = tableFor(uri) ?: return null
        return db.query(table, projection, selection, selectionArgs, null, null, sortOrder)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        val table = tableFor(uri) ?: return null
        val id = db.insertOrThrow(table, null, values)
        return when (table) {
            PART_TABLE -> ContentUris.withAppendedId(Mms.Part.CONTENT_URI, id)
            else -> ContentUris.withAppendedId(uri, id)
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val segments = uri.pathSegments
        if (uri.authority != "mms" || segments.size != 2 || segments[0] != "part") {
            throw FileNotFoundException(uri.toString())
        }
        val file = partFile(segments[1].toLong())
        if (!mode.contains('w') && !file.exists()) {
            throw FileNotFoundException(uri.toString())
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ) = 0

    override fun getType(uri: Uri): String? = null

    companion object {
        const val SMS_TABLE = "sms"
        const val PDU_TABLE = "pdu"
        const val PART_TABLE = "part"
        const val ADDR_TABLE = "addr"
        const val THREADS_TABLE = "threads"
        const val RECIPIENTS = "recipients"
        private val CONVERSATIONS_VIEW = """
            (SELECT _id, $RECIPIENTS, ${Threads.DATE},
                (SELECT count(*) FROM $SMS_TABLE WHERE thread_id = threads._id) +
                (SELECT count(*) FROM $PDU_TABLE WHERE thread_id = threads._id) AS ${Threads.MESSAGE_COUNT}
            FROM $THREADS_TABLE)
        """.trimIndent()

        fun install(): FakeTelephonyProvider {
            val authorities = listOf("sms", "mms", "mms-sms")
            val info = ProviderInfo().apply { authority = authorities.joinToString(";") }
            val provider = Robolectric.buildContentProvider(FakeTelephonyProvider::class.java).create(info).get()
            authorities.forEach { ShadowContentResolver.registerProviderInternal(it, provider) }
            return provider
        }
    }
}
