package org.fossify.messages.extensions

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class TemporalTest {
    private val originalLocale = Locale.getDefault()

    @After
    fun restoreLocale() {
        Locale.setDefault(originalLocale)
    }

    @Test
    fun `month names follow the default locale`() {
        val date = LocalDate.of(1990, 3, 5)
        Locale.setDefault(Locale.GERMANY)
        assertEquals("5. März 1990", date.format("d. MMMM yyyy"))
        Locale.setDefault(Locale.US)
        assertEquals("March 5, 1990", date.format("MMMM d, yyyy"))
    }
}
