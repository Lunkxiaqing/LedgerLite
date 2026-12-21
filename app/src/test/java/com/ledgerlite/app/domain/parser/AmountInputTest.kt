package com.ledgerlite.app.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Test

class AmountInputTest {
    @Test
    fun digitsAppendAndLeadingZerosCollapse() {
        var text = ""
        "003550".forEach { text = AmountInput.append(text, it) }
        assertEquals("3550", text)
        assertEquals("0", AmountInput.append("", '0'))
        assertEquals("5", AmountInput.append("0", '5'))
        assertEquals("0", AmountInput.append("0", '0'))
    }

    @Test
    fun decimalPointAllowsAtMostTwoFractionDigits() {
        assertEquals("0.", AmountInput.append("", '.'))
        assertEquals("0.", AmountInput.append("0", '.'))
        assertEquals("0.", AmountInput.append("0.", '.'))
        var text = "0."
        "123".forEach { text = AmountInput.append(text, it) }
        assertEquals("0.12", text)
        text = AmountInput.append(text, '9')
        assertEquals("0.12", text)
        assertEquals("35.", AmountInput.append("35", '.'))
        assertEquals("3.5", AmountInput.append("3.", '5'))
    }

    @Test
    fun integerLengthIsBoundedToAvoidOverflow() {
        var text = "123456789"
        assertEquals(text, AmountInput.append(text, '9'))
        assertEquals("5", AmountInput.append("0", '5'))
        assertEquals("1", AmountInput.backspace("12"))
        assertEquals("1.", AmountInput.backspace("1.2"))
        assertEquals("", AmountInput.backspace("1"))
    }
}
