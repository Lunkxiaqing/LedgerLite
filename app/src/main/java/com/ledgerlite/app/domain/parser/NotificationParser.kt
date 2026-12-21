package com.ledgerlite.app.domain.parser

/**
 * Pure, deterministic notification-amount parser.
 *
 * Priority:
 * 1. currency prefix: ¥35.50 / ￥1,234.56
 * 2. amount + 元: 消费35.5元 / 支付100元
 * 3. decimal number near a payment keyword: 实付 35.50
 * 4. no match -> LOW + null (never “last number in the notification”)
 *
 * Long integer strings without a decimal point are deliberately not considered by
 * rule 3, which keeps order numbers such as 2026122012345 from becoming money.
 */
object NotificationParser {
    val PAYMENT_KEYWORDS: List<String> = listOf(
        "交易提醒",
        "已支付",
        "实付",
        "支付",
        "付款",
        "消费",
        "扣款",
        "扣费",
        "支出",
    )

    private val keywordsLongestFirst = PAYMENT_KEYWORDS.sortedByDescending { it.length }

    /**
     * At most 6 integer digits (or comma-grouped thousands up to 6 digits),
     * with up to two decimals. The boundaries below prevent slicing a match out of
     * a longer digit run such as an order number.
     */
    private const val AMOUNT = """(?:\d{1,3}(?:,\d{3})?|\d{1,6})(?:\.\d{1,2})?"""
    private const val DECIMAL_AMOUNT = """(?:\d{1,3}(?:,\d{3})?|\d{1,6})\.\d{1,2}"""

    private val currencyPrefix = Regex("""[¥￥]\s*($AMOUNT)(?![\d.,])""")
    private val yuanSuffix = Regex("""(?<![\d.,])($AMOUNT)\s*元""")
    private val decimalNumber = Regex("""(?<![\d.,])($DECIMAL_AMOUNT)(?![\d.,])""")

    /** Words that commonly introduce a discount/red-packet amount rather than the paid amount. */
    private val nonPaymentContext = listOf("优惠", "立减", "满减", "红包", "折扣", "抵扣", "省")

    /** Visible notification text can contain NBSP / ideographic spaces; treat them as spaces. */
    fun normalizeWhitespace(text: String): String = text
        .replace('\u00A0', ' ')
        .replace('\u202F', ' ')
        .replace('\u2007', ' ')
        .replace('\u2009', ' ')
        .replace('\u3000', ' ')

    fun parse(rawText: String): ParsedAmount {
        val text = normalizeWhitespace(rawText).trim()
        if (text.isEmpty()) return ParsedAmount(null, ParseConfidence.LOW)

        bestAmount(text, currencyPrefix)?.let { match ->
            return ParsedAmount(match.cents, ParseConfidence.HIGH, ParseRule.CURRENCY_PREFIX)
        }
        bestAmount(text, yuanSuffix)?.let { match ->
            return ParsedAmount(match.cents, ParseConfidence.HIGH, ParseRule.YUAN_SUFFIX)
        }
        anchoredDecimal(text)?.let { match ->
            return ParsedAmount(match.cents, ParseConfidence.MEDIUM, ParseRule.KEYWORD_ANCHORED)
        }
        return ParsedAmount(null, ParseConfidence.LOW)
    }

    private data class MoneyMatch(
        val start: Int,
        val end: Int,
        val cents: Long,
    )

    private fun bestAmount(text: String, pattern: Regex): MoneyMatch? {
        val candidates = pattern.findAll(text).mapNotNull { match ->
            val rawAmount = match.groupValues[1]
            val cents = MoneyParser.parseYuanToCents(rawAmount)?.takeIf { it > 0 }
                ?: return@mapNotNull null
            MoneyMatch(
                start = match.range.first,
                end = match.range.last + 1,
                cents = cents,
            )
        }.toList()
        if (candidates.isEmpty()) return null

        // A discount mention right next to the amount is not a paid amount. If every
        // candidate is a discount amount, fall through to the next rule (or LOW) rather
        // than trusting a number that is likely wrong.
        val paymentCandidates = candidates.filterNot { isDiscountContext(text, it.start) }
        val pool = paymentCandidates
        if (pool.isEmpty()) return null
        if (pool.size == 1) return pool.first()

        // Prefer an amount in the same short sentence as a payment keyword.
        val keywordRanges = keywordRanges(text)
        if (keywordRanges.isEmpty()) return pool.first()
        return pool.maxByOrNull { candidate ->
            val nearest = keywordRanges.minOf { range ->
                when {
                    candidate.start >= range.second -> candidate.start - range.second
                    candidate.end <= range.first -> range.first - candidate.end
                    else -> 0
                }
            }
            -nearest
        } ?: pool.first()
    }

    private fun anchoredDecimal(text: String): MoneyMatch? {
        val keywordRanges = keywordRanges(text)
        if (keywordRanges.isEmpty()) return null
        val candidates = decimalNumber.findAll(text).mapNotNull { match ->
            val cents = MoneyParser.parseYuanToCents(match.groupValues[1])?.takeIf { it > 0 }
                ?: return@mapNotNull null
            MoneyMatch(
                start = match.range.first,
                end = match.range.last + 1,
                cents = cents,
            )
        }.filterNot { isDiscountContext(text, it.start) }.toList()
        if (candidates.isEmpty()) return null

        // “附近” is bounded: 24 characters from the keyword (excluding the keyword itself).
        return candidates.mapNotNull { candidate ->
            val distance = keywordRanges.minOf { range ->
                when {
                    candidate.start >= range.second -> candidate.start - range.second
                    candidate.end <= range.first -> range.first - candidate.end
                    else -> 0
                }
            }
            if (distance <= 24) candidate to distance else null
        }.minByOrNull { it.second }?.first
    }

    private fun keywordRanges(text: String): List<Pair<Int, Int>> =
        keywordsLongestFirst.flatMap { keyword ->
            Regex(Regex.escape(keyword)).findAll(text).map {
                it.range.first to (it.range.last + 1)
            }.toList()
        }.sortedBy { it.first }

    private fun isDiscountContext(text: String, amountStart: Int): Boolean {
        val window = text.substring(maxOf(0, amountStart - 8), amountStart)
        // Only the immediate clause can label this amount as a discount. Stop at the
        // previous number or punctuation so “优惠50元，实付35.50元” does not mark 35.50
        // as a discount merely because the word 优惠 is nearby.
        val boundary = window.indexOfLast { it.isDigit() || it in "，,。；;：:" }
        val prefix = if (boundary >= 0) window.substring(boundary + 1) else window
        return nonPaymentContext.any { prefix.contains(it) }
    }
}

/** Pure gate used by the NotificationListenerService before persisting anything. */
object PaymentNotificationFilter {
    const val WECHAT_PACKAGE = "com.tencent.mm"
    const val ALIPAY_PACKAGE = "com.eg.android.AlipayGphone"

    val SOURCE_PACKAGES: Set<String> = setOf(WECHAT_PACKAGE, ALIPAY_PACKAGE)

    fun sourceName(packageName: String): String = when (packageName) {
        WECHAT_PACKAGE -> "微信"
        ALIPAY_PACKAGE -> "支付宝"
        else -> "未知来源"
    }

    /**
     * Both conditions are required. A WeChat chat message or an Alipay marketing
     * notification from the same package without a payment keyword is rejected.
     */
    fun shouldProcess(packageName: String, title: String, content: String): Boolean {
        if (packageName !in SOURCE_PACKAGES) return false
        val combined = buildString {
            append(title)
            append(' ')
            append(content)
        }
        val normalized = NotificationParser.normalizeWhitespace(combined)
        if (normalized.isBlank()) return false
        // “支付宝” and “微信支付” are brand labels that appear on marketing pushes too.
        // Strip brand tokens first; a notification whose only “支付” is part of the app
        // name must not pass. A real payment notification still has a keyword in its
        // title/body such as 已支付 / 付款 / 消费 / 扣款 / 交易提醒.
        val keywordText = normalized
            .replace("微信支付", " ")
            .replace("支付宝", " ")
            .replace("Alipay", " ", ignoreCase = true)
        return NotificationParser.PAYMENT_KEYWORDS.any { keywordText.contains(it) }
    }
}
