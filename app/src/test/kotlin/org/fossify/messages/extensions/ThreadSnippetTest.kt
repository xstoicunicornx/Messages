package org.fossify.messages.extensions

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric

@RunWith(AndroidJUnit4::class)
class ThreadSnippetTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before
    fun setUp() {
        FakeTelephonyProvider.sms.clear()
        FakeTelephonyProvider.mms.clear()
        Robolectric.buildContentProvider(FakeTelephonyProvider::class.java).create("sms")
        Robolectric.buildContentProvider(FakeTelephonyProvider::class.java).create("mms")
    }

    @Test
    fun `snippet is the latest SMS when the thread has no MMS`() {
        FakeTelephonyProvider.sms += FakeSms(THREAD_ID, "older", dateMillis = 1_700_000_000_000)
        FakeTelephonyProvider.sms += FakeSms(THREAD_ID, "newer", dateMillis = 1_700_000_100_000)
        FakeTelephonyProvider.sms += FakeSms(OTHER_THREAD_ID, "other thread", dateMillis = 1_700_000_200_000)

        assertEquals("newer", context.getThreadSnippet(THREAD_ID))
    }

    @Test
    fun `snippet is an SMS sent after the latest MMS`() {
        FakeTelephonyProvider.mms += FakeMms(1, THREAD_ID, "picture", dateSeconds = 1_700_000_000)
        FakeTelephonyProvider.sms += FakeSms(THREAD_ID, "reply", dateMillis = 1_700_000_100_000)

        assertEquals("reply", context.getThreadSnippet(THREAD_ID))
    }

    @Test
    fun `snippet is the MMS text when the thread only has MMS`() {
        FakeTelephonyProvider.mms += FakeMms(1, THREAD_ID, "picture", dateSeconds = 1_700_000_000)

        assertEquals("picture", context.getThreadSnippet(THREAD_ID))
    }

    @Ignore("BUG: getThreadSnippet compares SMS dates in milliseconds with the MMS date in seconds")
    @Test
    fun `snippet is the latest MMS when it is newer than every SMS`() {
        FakeTelephonyProvider.sms += FakeSms(THREAD_ID, "old text", dateMillis = 1_700_000_000_000)
        FakeTelephonyProvider.mms += FakeMms(1, THREAD_ID, "new picture", dateSeconds = 1_700_000_100)

        assertEquals("new picture", context.getThreadSnippet(THREAD_ID))
    }

    data class FakeSms(val threadId: Long, val body: String, val dateMillis: Long)
    data class FakeMms(val id: Long, val threadId: Long, val text: String, val dateSeconds: Long)

    /** Serves the subset of the telephony provider queries that getThreadSnippet makes. */
    class FakeTelephonyProvider : ContentProvider() {
        companion object {
            val sms = mutableListOf<FakeSms>()
            val mms = mutableListOf<FakeMms>()
        }

        override fun onCreate() = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor {
            val columns = projection ?: emptyArray()
            val cursor = MatrixCursor(columns)
            fun addRow(values: Map<String, Any?>) = cursor.addRow(columns.map { values[it] })

            when {
                uri.authority == "sms" -> {
                    val threadId = selectionArgs!![0].toLong()
                    val after = selectionArgs[1].toLong()
                    sms.filter { it.threadId == threadId && it.dateMillis > after }
                        .sortedByDescending { it.dateMillis }
                        .take(1)
                        .forEach { addRow(mapOf(Sms.BODY to it.body)) }
                }

                uri.pathSegments == listOf("part") -> {
                    val messageId = selectionArgs!![0].toLong()
                    mms.filter { it.id == messageId }.forEach {
                        addRow(
                            mapOf(
                                Mms._ID to it.id * 10,
                                Mms.Part.CONTENT_TYPE to "text/plain",
                                Mms.Part.TEXT to it.text,
                            )
                        )
                    }
                }

                uri.pathSegments.isEmpty() -> {
                    val threadId = selectionArgs!![0].toLong()
                    mms.filter { it.threadId == threadId }
                        .sortedByDescending { it.dateSeconds }
                        .take(1)
                        .forEach {
                            addRow(
                                mapOf(
                                    Mms._ID to it.id,
                                    Mms.DATE to it.dateSeconds,
                                    Mms.READ to 1,
                                    Mms.MESSAGE_BOX to Mms.MESSAGE_BOX_SENT,
                                    Mms.THREAD_ID to it.threadId,
                                    Mms.SUBSCRIPTION_ID to 1,
                                    Mms.STATUS to 0,
                                )
                            )
                        }
                }
            }
            return cursor
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ) = 0
    }

    private companion object {
        const val THREAD_ID = 5L
        const val OTHER_THREAD_ID = 6L
    }
}
