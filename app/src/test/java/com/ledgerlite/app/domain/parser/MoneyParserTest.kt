package com.ledgerlite.app.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyParserTest {
    @Test
    fun requiredYuanConversions() {
        assertEquals(0L, MoneyParser.parseYuanToCents("0"))
        assertEquals(50L, MoneyParser.parseYuanToCents("0.5"))
        assertEquals(3550L, MoneyParser.parseYuanToCents("35.5"))
        assertEquals(3550L, MoneyParser.parseYuanToCents("35.50"))
        assertEquals(100_000L, MoneyParser.parseYuanToCents("1000"))
        assertEquals(123_456L, MoneyParser.parseYuanToCents("1,234.56"))
        assertNull(MoneyParser.parseYuanToCents(""))
        assertNull(MoneyParser.parseYuanToCents("abc"))
    }

    @Test
    fun handlesNoDecimalOneDecimalTwoDecimalsAndCommaGrouping() {
        assertEquals(5L, MoneyParser.parseYuanToCents("0.05"))
        assertEquals(10L, MoneyParser.parseYuanToCents("0.1"))
        assertEquals(10L, MoneyParser.parseYuanToCents("0.10"))
        assertEquals(3_550L, MoneyParser.parseYuanToCents("  35.50  "))
        assertEquals(12_345_678L, MoneyParser.parseYuanToCents("123,456.78"))
        assertEquals(123_456_789L, MoneyParser.parseYuanToCents("1,234,567.89"))
        assertEquals(99_999_999L, MoneyParser.parseYuanToCents("999,999.99"))
        assertEquals(100L, MoneyParser.parseYuanToCents("001.00"))
    }

    @Test
    fun rejectsMalformedAmountsInsteadOfGuessing() {
        assertNull(MoneyParser.parseYuanToCents("35.555"))
        assertNull(MoneyParser.parseYuanToCents("35."))
        assertNull(MoneyParser.parseYuanToCents(".5"))
        assertNull(MoneyParser.parseYuanToCents("1,23.45"))
        assertNull(MoneyParser.parseYuanToCents("12,34"))
        assertNull(MoneyParser.parseYuanToCents("-35.50"))
        assertNull(MoneyParser.parseYuanToCents("+35.50"))
        assertNull(MoneyParser.parseYuanToCents("35.5.0"))
        assertNull(MoneyParser.parseYuanToCents("35 元"))
        assertNull(MoneyParser.parseYuanToCents("１２３"))
        assertNull(MoneyParser.parseYuanToCents("99999999999999999999999999999"))
    }

    @Test
    fun formatsSignedCentsForDisplayOnly() {
        assertEquals("¥1,234.56", MoneyParser.formatCents(123_456))
        assertEquals("−¥12.50", MoneyParser.formatCents(-1_250))
        assertEquals("¥0.00", MoneyParser.formatCents(0))
        assertEquals("35.50", MoneyParser.formatMagnitude(3_550))
        assertEquals("1,234.56", MoneyParser.formatMagnitude(123_456))
    }

    @Test
    fun keypadRoundTripsOntoTheSameCentsValue() {
        assertEquals("35.5", MoneyParser.centsToInput(3_550))
        assertEquals("35.05", MoneyParser.centsToInput(3_505))
        assertEquals("35", MoneyParser.centsToInput(3_500))
        assertEquals("0.05", MoneyParser.centsToInput(5))
        assertEquals(3_550L, MoneyParser.parseYuanToCents(MoneyParser.centsToInput(3_550)))
        assertEquals(3_505L, MoneyParser.parseYuanToCents(MoneyParser.centsToInput(3_505)))
    }

    @Test
    fun floatBoundaryUsesDecimalConversion() {
        assertEquals(1234.56f, MoneyParser.centsToChartFloat(123_456), 0.0001f)
        assertEquals(0.01f, MoneyParser.centsToChartFloat(1), 0.00001f)
    }
}
