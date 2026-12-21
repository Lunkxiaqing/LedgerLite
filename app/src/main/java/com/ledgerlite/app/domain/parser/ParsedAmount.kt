package com.ledgerlite.app.domain.parser

/** Exactly one of the deterministic parser templates produced this result. */
enum class ParseRule {
    CURRENCY_PREFIX,
    YUAN_SUFFIX,
    KEYWORD_ANCHORED,
    NONE,
}

enum class ParseConfidence {
    /** Explicit currency prefix or “元” suffix. */
    HIGH,

    /** Decimal number near a payment keyword; the user should still eyeball it. */
    MEDIUM,

    /** No trustworthy amount was found. UI must ask the user to fill it in. */
    LOW,
}

/**
 * @property amountCents absolute amount in cents, or null when confidence is LOW.
 * The parser never guesses by taking “the last number in the text”.
 */
data class ParsedAmount(
    val amountCents: Long?,
    val confidence: ParseConfidence,
    val rule: ParseRule = ParseRule.NONE,
)
