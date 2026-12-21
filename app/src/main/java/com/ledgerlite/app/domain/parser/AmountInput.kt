package com.ledgerlite.app.domain.parser

/**
 * State transitions for the in-app accounting keypad. The amount is kept as an
 * unsigned text magnitude; the sign is a separate boolean in the form.
 */
object AmountInput {
    fun append(current: String, key: Char): String {
        require(key.isDigit() || key == '.') { "append only accepts digits or a decimal point" }
        if (key == '.') {
            return when {
                current.isEmpty() -> "0."
                current.contains('.') -> current
                integerDigits(current).length >= MoneyParser.maxManualIntegerDigits() -> current
                else -> "$current."
            }
        }
        if (current.contains('.')) {
            val fraction = current.substringAfter('.')
            if (fraction.length >= 2) return current
            return current + key
        }
        val integer = current.ifEmpty { "0" }
        if (integer == "0") return if (key == '0') "0" else key.toString()
        if (integer.length >= MoneyParser.maxManualIntegerDigits()) return current
        return integer + key
    }

    fun backspace(current: String): String = current.dropLast(1)

    private fun integerDigits(value: String): String = value.substringBefore('.')
}
