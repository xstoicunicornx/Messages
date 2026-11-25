package org.fossify.messages.helpers

import android.util.Xml
import org.fossify.messages.models.SmsBackup
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.io.Reader

/**
 * Reads an "SMS Backup & Restore" XML backup. [onSms] is called for each parsed SMS. Errors in a
 * single message (parsing it or handling it in [onSms]) are passed to [onFailure] and parsing
 * continues. Errors in the document structure are thrown.
 */
@Suppress("TooGenericExceptionCaught")
internal fun parseSmsBackupXml(
    reader: Reader,
    importSms: Boolean,
    onSms: (SmsBackup) -> Unit,
    onFailure: (Exception) -> Unit,
) {
    val xmlParser = Xml.newPullParser().apply {
        setInput(reader)
    }

    xmlParser.nextTag()
    xmlParser.require(XmlPullParser.START_TAG, null, "smses")

    var depth = 1
    while (depth != 0) {
        when (xmlParser.next()) {
            XmlPullParser.END_TAG -> depth--
            XmlPullParser.START_TAG -> depth++
        }

        if (xmlParser.eventType != XmlPullParser.START_TAG) {
            continue
        }

        try {
            xmlParser.readElement(importSms, onSms)
        } catch (e: Exception) {
            onFailure(e)
        }
    }
}

private fun XmlPullParser.readElement(importSms: Boolean, onSms: (SmsBackup) -> Unit) {
    if (name == "sms" && importSms) {
        onSms(readSms())
    } else {
        skip()
    }
}

internal fun isXmlBackup(mimeType: String, path: String?, openStream: () -> InputStream?): Boolean {
    return isXmlMimeType(mimeType) || (path?.endsWith("txt") == true && startsWithXmlDeclaration(openStream()))
}

private fun startsWithXmlDeclaration(inputStream: InputStream?): Boolean {
    return inputStream?.bufferedReader()?.use { reader ->
        reader.readLine()?.startsWith("<?xml") == true
    } == true
}

private fun isXmlMimeType(mimeType: String): Boolean {
    return mimeType.equals("application/xml", ignoreCase = true)
            || mimeType.equals(other = "text/xml", ignoreCase = true)
}

private fun XmlPullParser.readSms(): SmsBackup {
    require(XmlPullParser.START_TAG, null, "sms")

    return SmsBackup(
        subscriptionId = 0,
        address = getAttributeValue(null, "address"),
        body = getAttributeValue(null, "body"),
        date = getAttributeValue(null, "date").toLong(),
        dateSent = getAttributeValue(null, "date").toLong(),
        locked = getAttributeValue(null, "locked").toInt(),
        protocol = getAttributeValue(null, "protocol"),
        read = getAttributeValue(null, "read").toInt(),
        status = getAttributeValue(null, "status").toInt(),
        type = getAttributeValue(null, "type").toInt(),
        serviceCenter = getAttributeValue(null, "service_center")
    )
}

private fun XmlPullParser.skip() {
    check(eventType == XmlPullParser.START_TAG)
    var depth = 1
    while (depth != 0) {
        when (next()) {
            XmlPullParser.END_TAG -> depth--
            XmlPullParser.START_TAG -> depth++
        }
    }
}
