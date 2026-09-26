package com.example.parcelfinder.domain.pickup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PickupCodeRulesTest {
    @Test
    fun `accepts a plain numeric code`() {
        val result = PickupCodeRules.validate("2432")

        assertEquals("2432", result.normalizedCode)
        assertNull(result.error)
    }

    @Test
    fun `trims surrounding whitespace from a numeric code`() {
        val result = PickupCodeRules.validate("  2432  ")

        assertEquals("2432", result.normalizedCode)
        assertNull(result.error)
    }

    @Test
    fun `accepts a code containing hyphens`() {
        val result = PickupCodeRules.validate("8-5-2432")

        assertEquals("8-5-2432", result.normalizedCode)
        assertNull(result.error)
    }

    @Test
    fun `normalizes whitespace around hyphens`() {
        val result = PickupCodeRules.validate("  8 -  5 - 2432  ")

        assertEquals("8-5-2432", result.normalizedCode)
        assertNull(result.error)
    }

    @Test
    fun `rejects an empty code`() {
        val result = PickupCodeRules.validate("   ")

        assertEquals(PickupCodeError.EMPTY, result.error)
    }

    @Test
    fun `rejects unsupported characters without throwing`() {
        val result = PickupCodeRules.validate("24A2_!@#")

        assertEquals(PickupCodeError.UNSUPPORTED_CHARACTERS, result.error)
    }

    @Test
    fun `text keyboard input still rejects non code characters`() {
        val result = PickupCodeRules.validate("取件码2432")

        assertEquals(PickupCodeError.UNSUPPORTED_CHARACTERS, result.error)
    }
}
