package org.fossify.messages.helpers

import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import android.util.Base64
import org.fossify.messages.models.MmsAddress
import org.fossify.messages.models.MmsBackup
import org.fossify.messages.models.MmsPart
import org.fossify.messages.models.SmsBackup

internal object BackupFixtures {
    const val FROM = 137
    const val TO = 151

    val imageBytes = ByteArray(300) { (it * 7).toByte() }

    fun sms(
        address: String = "+15551234567",
        date: Long = 1704100000000,
        type: Int = Sms.MESSAGE_TYPE_INBOX,
        body: String? = "Grüße 👋",
    ) = SmsBackup(
        subscriptionId = 2,
        address = address,
        body = body,
        date = date,
        dateSent = date - 10,
        locked = 1,
        protocol = "0",
        read = 1,
        status = -1,
        type = type,
        serviceCenter = "+15550000000",
    )

    fun textPart(text: String = "Look 📷", contentLocation: String? = "text_0.txt", contentId: String? = "<text_0>") =
        MmsPart(
            contentDisposition = null,
            charset = "106",
            contentId = contentId,
            contentLocation = contentLocation,
            contentType = "text/plain",
            ctStart = null,
            ctType = null,
            filename = null,
            name = null,
            sequenceOrder = 0,
            text = text,
            data = "",
        )

    fun imagePart(bytes: ByteArray = imageBytes) = MmsPart(
        contentDisposition = "attachment",
        charset = null,
        contentId = "<image_0>",
        contentLocation = "image_0.png",
        contentType = "image/png",
        ctStart = null,
        ctType = null,
        filename = "image_0.png",
        name = "image_0.png",
        sequenceOrder = 1,
        text = null,
        data = Base64.encodeToString(bytes, Base64.DEFAULT),
    )

    fun vCardPart(vCard: String) = MmsPart(
        contentDisposition = null,
        charset = "106",
        contentId = "<contact.vcf>",
        contentLocation = "contact.vcf",
        contentType = "text/x-vCard",
        ctStart = null,
        ctType = null,
        filename = "contact.vcf",
        name = "contact.vcf",
        sequenceOrder = 2,
        text = null,
        data = vCard,
    )

    fun mms(
        messageBox: Int = Mms.MESSAGE_BOX_INBOX,
        date: Long = 1704100500,
        addresses: List<MmsAddress> = listOf(
            MmsAddress("+15551234567", FROM, 106),
            MmsAddress("insert-address-token", TO, 106),
        ),
        parts: List<MmsPart> = listOf(textPart(), imagePart()),
    ) = MmsBackup(
        creator = null,
        contentType = "application/vnd.wap.multipart.related",
        deliveryReport = 129,
        date = date,
        dateSent = date - 10,
        locked = 0,
        messageType = 132,
        messageBox = messageBox,
        read = 1,
        readReport = 129,
        seen = 1,
        textOnly = 0,
        status = "128",
        subject = "Тема",
        subjectCharSet = "106",
        subscriptionId = 1,
        transactionId = "T18c9a",
        addresses = addresses,
        parts = parts,
    )
}
