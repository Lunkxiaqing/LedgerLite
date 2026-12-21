package com.ledgerlite.app.domain.parser

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * All money conversion uses decimal text or Long cents. Double/Float never take part
 * in money arithmetic; the only Float conversion is at the MPAndroidChart rendering edge.
 */
object MoneyParser {
    /** Accepts plain or correctly comma-grouped yuan, with zero, one or two decimals. */
    private val yuanPattern = Regex("""^(?:\d{1,3}(?:,\d{3})+|\d+)(?:\.\d{1,2})?$""")
    private const val MAX_INTEGER_DIGITS = 9

    /**
     * Converts a yuan string to Long cents.
     *
     * Returns null for blank, alphabetic, malformed grouping, more than two decimals,
     * a leading sign, or overflow. Examples:
     * "0" -> 0, "0.5" -> 50, "35.5" -> 3550, "35.50" -> 3550,
     * "1000" -> 100000, "1,234.56" -> 123456, "" -> null, "abc" -> null.
     */
    fun parseYuanToCents(input: String): Long? {
        val text = input.trim()
        if (text.isEmpty() || !yuanPattern.matches(text)) return null
        val plain = text.replace(",", "")
        val integerDigits = plain.substringBefore('.').trimStart('0').length
        if (integerDigits > 15) return null
        return try {
            BigDecimal(plain).movePointRight(2).longValueExact()
        } catch (_: ArithmeticException) {
            null
        } catch (_: NumberFormatException) {
            null
        }
    }

    /** Formats cents as an unsigned yuan string with two decimals and grouping. */
    fun formatMagnitude(cents: Long): String {
        val value = BigDecimal.valueOf(cents).movePointLeft(2).setScale(2, RoundingMode.UNNECESSARY)
        val formatter = DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US))
        return formatter.format(value)
    }

    /**
     * Formats a signed amount for the UI. Positive/negative are semantically
     * “expense / refund-or-income offset”; zero is rendered without a sign.
     */
    fun formatCents(cents: Long): String {
        val value = BigDecimal.valueOf(cents).movePointLeft(2).setScale(2, RoundingMode.UNNECESSARY)
        val magnitude = value.abs()
        val formatted = DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US)).format(magnitude)
        return when {
            cents < 0 -> "−¥$formatted"
            else -> "¥$formatted"
        }
    }

    /** UI keypad text (unsigned, no commas) for a cents value. */
    fun centsToInput(cents: Long): String {
        val magnitude = Math.abs(cents)
        val yuan = magnitude / 100
        val fraction = magnitude % 100
        return when {
            fraction == 0L -> yuan.toString()
            fraction % 10 == 0L -> "$yuan.${fraction / 10}"
            else -> "$yuan.${fraction.toString().padStart(2, '0')}"
        }
    }

    fun centsToChartFloat(cents: Long): Float =
        BigDecimal.valueOf(cents).movePointLeft(2).toFloat()

    fun maxManualIntegerDigits(): Int = MAX_INTEGER_DIGITS
}
