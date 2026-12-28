package org.fossify.messages.models

import android.content.Context
import ezvcard.VCard
import ezvcard.property.*
import ezvcard.util.PartialDate
import org.fossify.commons.extensions.normalizePhoneNumber
import org.fossify.messages.extensions.config
import org.fossify.messages.extensions.format
import org.fossify.messages.helpers.parseNameFromVCard
import java.time.MonthDay
import java.time.format.DateTimeFormatter
import java.time.temporal.Temporal
import java.util.Locale

private val displayedPropertyClasses = arrayOf(
    Telephone::class.java, Email::class.java, Organization::class.java, Birthday::class.java, Anniversary::class.java, Note::class.java
)

data class VCardWrapper(val vCard: VCard, val fullName: String?, val properties: List<VCardPropertyWrapper>, var expanded: Boolean = false) {

    companion object {

        fun from(context: Context, vCard: VCard): VCardWrapper {
            val properties = vCard.properties
                .filter { displayedPropertyClasses.contains(it::class.java) }
                .map { VCardPropertyWrapper.from(context, it) }
                .distinctBy { it.value }
            val fullName = vCard.parseNameFromVCard()

            return VCardWrapper(vCard, fullName, properties)
        }
    }
}

data class VCardPropertyWrapper(val value: String, val type: String, val property: VCardProperty) {

    companion object {
        private const val CELL = "CELL"
        private const val HOME = "HOME"
        private const val WORK = "WORK"
        private val YEAR_FIELD = Regex("[^a-zA-Z]*y+[^a-zA-Z]*")

        private fun VCardProperty.getPropertyTypeString(context: Context): String {
            return when (parameters.type?.uppercase()) {
                CELL -> context.getString(org.fossify.commons.R.string.mobile)
                HOME -> context.getString(org.fossify.commons.R.string.home)
                WORK -> context.getString(org.fossify.commons.R.string.work)
                else -> ""
            }
        }

        /**
         * Formats a birthday or anniversary. Only one of [date], [partialDate] and [text] is set, and a
         * partial date such as a birthday without a year has no [date].
         */
        private fun formatDate(context: Context, date: Temporal?, partialDate: PartialDate?, text: String?): String {
            val dateFormat = context.config.dateFormat
            val month = partialDate?.month
            val dayOfMonth = partialDate?.date
            return when {
                date != null -> date.format(dateFormat)
                month != null && dayOfMonth != null -> MonthDay.of(month, dayOfMonth)
                    .format(DateTimeFormatter.ofPattern(dateFormat.withoutYear(), Locale.getDefault()))
                else -> text.orEmpty()
            }
        }

        private fun String.withoutYear() = replace(YEAR_FIELD, "")

        fun from(context: Context, property: VCardProperty): VCardPropertyWrapper {
            return property.run {
                when (this) {
                    is Telephone -> VCardPropertyWrapper(text.normalizePhoneNumber(), getPropertyTypeString(context), property)
                    is Email -> VCardPropertyWrapper(value, getPropertyTypeString(context), property)
                    is Organization -> VCardPropertyWrapper(
                        value = values.joinToString(),
                        type = context.getString(org.fossify.commons.R.string.work),
                        property = property
                    )

                    is Birthday -> VCardPropertyWrapper(
                        value = formatDate(context, date, partialDate, text),
                        type = context.getString(org.fossify.commons.R.string.birthday),
                        property = property
                    )

                    is Anniversary -> VCardPropertyWrapper(
                        value = formatDate(context, date, partialDate, text),
                        type = context.getString(org.fossify.commons.R.string.anniversary),
                        property = property
                    )

                    is Note -> VCardPropertyWrapper(value, context.getString(org.fossify.commons.R.string.notes), property)
                    else -> VCardPropertyWrapper("", "", property)
                }
            }
        }
    }
}
