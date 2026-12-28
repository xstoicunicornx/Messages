package org.fossify.messages.extensions

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import android.provider.Telephony.ThreadsColumns
import android.telephony.PhoneNumberUtils
import org.robolectric.Robolectric
import org.robolectric.shadows.ShadowContentResolver

/**
 * Serves the queries the unknown senders checks make: thread participants and canonical addresses from
 * mms-sms, sent SMS and MMS rows, and phone lookups in the system contacts. Messages live in an in-memory
 * SQLite database so the app's selections are evaluated for real.
 */
class FakeSenderProviders : ContentProvider() {
    private lateinit var db: SQLiteDatabase
    private val threads = HashMap<Long, List<String>>()
    private val addresses = ArrayList<String>()
    private val contacts = ArrayList<String>()

    override fun onCreate(): Boolean {
        db = SQLiteDatabase.create(null)
        db.execSQL("CREATE TABLE sms (_id INTEGER PRIMARY KEY, ${Sms.THREAD_ID} INTEGER, ${Sms.TYPE} INTEGER)")
        db.execSQL("CREATE TABLE pdu (_id INTEGER PRIMARY KEY, ${Mms.THREAD_ID} INTEGER, ${Mms.MESSAGE_BOX} INTEGER)")
        return true
    }

    fun addThread(threadId: Long, vararg numbers: String) {
        threads[threadId] = numbers.toList()
    }

    fun addSms(threadId: Long, type: Int) {
        db.insert("sms", null, ContentValues().apply {
            put(Sms.THREAD_ID, threadId)
            put(Sms.TYPE, type)
        })
    }

    fun addMms(threadId: Long, messageBox: Int) {
        db.insert("pdu", null, ContentValues().apply {
            put(Mms.THREAD_ID, threadId)
            put(Mms.MESSAGE_BOX, messageBox)
        })
    }

    fun addContact(number: String) {
        contacts.add(number)
    }

    private fun addressId(number: String): Int {
        val index = addresses.indexOf(number)
        if (index != -1) return index + 1
        addresses.add(number)
        return addresses.size
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        return when (uri.authority) {
            "sms" -> db.query("sms", projection, selection, selectionArgs, null, null, sortOrder)
            "mms" -> db.query("pdu", projection, selection, selectionArgs, null, null, sortOrder)
            "mms-sms" -> queryMmsSms(uri, selectionArgs)
            ContactsContract.AUTHORITY -> queryPhoneLookup(uri, projection)
            else -> null
        }
    }

    // Both queries select by "_id = ?".
    private fun queryMmsSms(uri: Uri, selectionArgs: Array<out String>?): Cursor? {
        val id = selectionArgs?.firstOrNull()?.toLong() ?: return null
        return when (uri.pathSegments.firstOrNull()) {
            "conversations" -> MatrixCursor(arrayOf(ThreadsColumns.RECIPIENT_IDS)).apply {
                threads[id]?.let { numbers -> addRow(arrayOf(numbers.joinToString(" ") { addressId(it).toString() })) }
            }

            "canonical-addresses" -> MatrixCursor(arrayOf(Mms.Addr.ADDRESS)).apply {
                addresses.getOrNull(id.toInt() - 1)?.let { addRow(arrayOf(it)) }
            }

            else -> null
        }
    }

    private fun queryPhoneLookup(uri: Uri, projection: Array<out String>?): Cursor? {
        if (uri.pathSegments.firstOrNull() != "phone_lookup") return null
        val number = uri.lastPathSegment ?: return null
        val columns = projection ?: arrayOf(ContactsContract.PhoneLookup._ID)
        return MatrixCursor(columns).apply {
            if (contacts.any { PhoneNumberUtils.compare(it, number) }) {
                addRow(Array<Any?>(columns.size) { "1" })
            }
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    override fun getType(uri: Uri): String? = null

    companion object {
        fun install(): FakeSenderProviders {
            val authorities = listOf("sms", "mms", "mms-sms", ContactsContract.AUTHORITY)
            val info = ProviderInfo().apply { authority = authorities.joinToString(";") }
            val provider = Robolectric.buildContentProvider(FakeSenderProviders::class.java).create(info).get()
            authorities.forEach { ShadowContentResolver.registerProviderInternal(it, provider) }
            return provider
        }
    }
}
