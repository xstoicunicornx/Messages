package org.fossify.messages.extensions

import org.junit.Assert.assertEquals
import org.junit.Test

class MathTest {
    @Test
    fun `rounds to the nearest multiple`() {
        assertEquals(5, 7.roundToClosestMultipleOf(5))
        assertEquals(10, 8.roundToClosestMultipleOf(5))
        assertEquals(60, 62.roundToClosestMultipleOf(5))
        assertEquals(0, 2.roundToClosestMultipleOf(5))
    }

    @Test
    fun `halfway values round up`() {
        assertEquals(30, 25.roundToClosestMultipleOf(10))
        assertEquals(10, 5.roundToClosestMultipleOf(10))
    }

    @Test
    fun `default multiple leaves the number unchanged`() {
        assertEquals(37, 37.roundToClosestMultipleOf())
    }
}
