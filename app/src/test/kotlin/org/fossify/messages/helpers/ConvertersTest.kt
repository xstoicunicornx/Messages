package org.fossify.messages.helpers

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.commons.models.PhoneNumber
import org.fossify.commons.models.SimpleContact
import org.fossify.messages.interfaces.inMemoryMessagesDatabase
import org.fossify.messages.interfaces.testMessage
import org.fossify.messages.models.Attachment
import org.fossify.messages.models.MessageAttachment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConvertersTest {
    private val converters = Converters()

    private val attachment = Attachment(
        id = 3,
        messageId = 10,
        uriString = "content://mms/part/3",
        mimetype = "image/png",
        width = 100,
        height = 200,
        filename = "a.png",
    )
    private val attachmentJson = """{"id":3,"messageId":10,"uriString":"content://mms/part/3",""" +
        """"mimetype":"image/png","width":100,"height":200,"filename":"a.png"}"""

    private val contact = SimpleContact(
        rawId = 1,
        contactId = 2,
        name = "Ann",
        photoUri = "content://photo",
        phoneNumbers = arrayListOf(PhoneNumber("+1 555", 2, "Mobile", "+1555", true)),
        birthdays = arrayListOf("2000-01-01"),
        anniversaries = arrayListOf(),
    )
    private val contactJson = """{"rawId":1,"contactId":2,"name":"Ann","photoUri":"content://photo",""" +
        """"phoneNumbers":[{"value":"+1 555","type":2,"label":"Mobile",""" +
        """"normalizedNumber":"+1555","isPrimary":true}],""" +
        """"birthdays":["2000-01-01"],"anniversaries":[]}"""

    @Test
    fun `attachment list is stored in the existing json format`() {
        assertEquals("[$attachmentJson]", converters.attachmentListToJson(arrayListOf(attachment)))
        assertEquals(listOf(attachment), converters.jsonToAttachmentList("[$attachmentJson]"))
    }

    @Test
    fun `attachment without an id omits it and reads back as null`() {
        val json = converters.attachmentListToJson(arrayListOf(attachment.copy(id = null)))

        assertTrue(json.startsWith("""[{"messageId":10,"""))
        assertNull(converters.jsonToAttachmentList(json)!!.single().id)
    }

    @Test
    fun `empty and null attachment lists round trip`() {
        assertEquals("[]", converters.attachmentListToJson(arrayListOf()))
        assertEquals(emptyList<Attachment>(), converters.jsonToAttachmentList("[]"))
        assertNull(converters.jsonToAttachmentList(null))
    }

    @Test
    fun `contact list is stored in the existing json format`() {
        assertEquals("[$contactJson]", converters.simpleContactListToJson(arrayListOf(contact)))

        val decoded = converters.jsonToSimpleContactList("[$contactJson]")!!.single()
        assertEquals(contact.rawId, decoded.rawId)
        assertEquals(contact.contactId, decoded.contactId)
        assertEquals(contact.name, decoded.name)
        assertEquals(contact.photoUri, decoded.photoUri)
        assertEquals(contact.phoneNumbers, decoded.phoneNumbers)
        assertEquals(contact.birthdays, decoded.birthdays)
        assertEquals(contact.anniversaries, decoded.anniversaries)
    }

    @Test
    fun `empty and null contact lists round trip`() {
        assertEquals("[]", converters.simpleContactListToJson(arrayListOf()))
        assertEquals(emptyList<SimpleContact>(), converters.jsonToSimpleContactList("[]"))
        assertNull(converters.jsonToSimpleContactList(null))
    }

    @Test
    fun `message attachment is stored in the existing json format`() {
        val messageAttachment = MessageAttachment(id = 10, text = "hi", attachments = arrayListOf(attachment))
        val json = """{"id":10,"text":"hi","attachments":[$attachmentJson]}"""

        assertEquals(json, converters.messageAttachmentToJson(messageAttachment))
        assertEquals(messageAttachment, converters.jsonToMessageAttachment(json))
    }

    @Test
    fun `missing message attachment is stored as the json literal null`() {
        assertEquals("null", converters.messageAttachmentToJson(null))
        assertNull(converters.jsonToMessageAttachment("null"))
    }

    @Test
    fun `messages table stores converted columns as json text`() {
        val db = inMemoryMessagesDatabase()
        try {
            val message = testMessage(1).copy(participants = arrayListOf(contact))
            db.MessagesDao().insertOrUpdate(message)

            db.openHelper.readableDatabase.query("SELECT participants, attachment FROM messages").use { cursor ->
                cursor.moveToFirst()
                assertEquals("[$contactJson]", cursor.getString(0))
                assertEquals("null", cursor.getString(1))
            }
            assertNull(db.MessagesDao().getAll().single().attachment)
        } finally {
            db.close()
        }
    }
}
