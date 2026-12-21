package com.ledgerlite.app.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationParserTest {
    private fun assertParsed(
        text: String,
        cents: Long?,
        confidence: ParseConfidence,
        rule: ParseRule = if (cents == null) ParseRule.NONE else ParseRule.KEYWORD_ANCHORED,
    ): ParsedAmount {
        val parsed = NotificationParser.parse(text)
        assertEquals(cents, parsed.amountCents)
        assertEquals(confidence, parsed.confidence)
        assertEquals(rule, parsed.rule)
        return parsed
    }

    @Test
    fun currencyPrefixTemplate() {
        assertParsed("已支付¥35.50", 3_550, ParseConfidence.HIGH, ParseRule.CURRENCY_PREFIX)
        assertParsed("已支付￥1,234.56", 123_456, ParseConfidence.HIGH, ParseRule.CURRENCY_PREFIX)
        assertParsed("微信支付：￥ 88.00", 8_800, ParseConfidence.HIGH, ParseRule.CURRENCY_PREFIX)
        assertParsed("已支付¥35.50 订单号 2026122012345", 3_550, ParseConfidence.HIGH, ParseRule.CURRENCY_PREFIX)
    }

    @Test
    fun yuanSuffixTemplate() {
        assertParsed("消费35.5元", 3_550, ParseConfidence.HIGH, ParseRule.YUAN_SUFFIX)
        assertParsed("支付100元", 10_000, ParseConfidence.HIGH, ParseRule.YUAN_SUFFIX)
        assertParsed("交易提醒：消费 1,234.56 元", 123_456, ParseConfidence.HIGH, ParseRule.YUAN_SUFFIX)
    }

    @Test
    fun realWeChatPayScanTextWithTitleAndNewlineIsRecognized() {
        // Visible format of a WeChat Pay scan-to-pay notification: title, newline, body.
        assertParsed(
            "微信支付\n已支付 4.00元",
            400,
            ParseConfidence.HIGH,
            ParseRule.YUAN_SUFFIX,
        )
        // Invisible/non-breaking spaces must not defeat the “元” template.
        assertParsed(
            "微信支付\n已支付\u00A04.00\u00A0元",
            400,
            ParseConfidence.HIGH,
            ParseRule.YUAN_SUFFIX,
        )
        assertParsed(
            "微信支付\n已支付\u30004.00元",
            400,
            ParseConfidence.HIGH,
            ParseRule.YUAN_SUFFIX,
        )
    }

    @Test
    fun orderNumbersAndIntegerRunsAreNeverGuessed() {
        assertParsed("订单号2026122012345", null, ParseConfidence.LOW)
        assertParsed("支付订单号2026122012345", null, ParseConfidence.LOW)
        assertParsed("支付成功，订单号 2026122012345", null, ParseConfidence.LOW)
        assertParsed("支付金额 35", null, ParseConfidence.LOW)
        assertParsed("¥1234567.89", null, ParseConfidence.LOW)
        assertParsed("支付¥1,234,567.89", null, ParseConfidence.LOW)
    }

    @Test
    fun emptyAndNoAmountTextsAreLowConfidenceWithNullAmount() {
        assertParsed("", null, ParseConfidence.LOW)
        assertParsed("   ", null, ParseConfidence.LOW)
        assertParsed("支付成功", null, ParseConfidence.LOW)
        assertParsed("您的验证码是123456", null, ParseConfidence.LOW)
        assertParsed("¥0.00", null, ParseConfidence.LOW)
        assertParsed("支付0元", null, ParseConfidence.LOW)
    }

    @Test
    fun keywordAnchoredDecimalNearPaymentKeywordIsMediumConfidence() {
        assertParsed("付款成功，实付 88.20", 8_820, ParseConfidence.MEDIUM)
        assertParsed("消费成功 实付35.50", 3_550, ParseConfidence.MEDIUM)
        assertParsed("支付订单号2026122012345，实付12.50", 1_250, ParseConfidence.MEDIUM)
        assertParsed("支付成功，订单号2026122012345，金额 66.80", 6_680, ParseConfidence.MEDIUM)
    }

    @Test
    fun discountMentionsDoNotStealThePaidAmount() {
        assertParsed(
            "优惠¥5.00，已支付¥35.50",
            3_550,
            ParseConfidence.HIGH,
            ParseRule.CURRENCY_PREFIX,
        )
        assertParsed(
            "已支付¥35.50，优惠¥5.00",
            3_550,
            ParseConfidence.HIGH,
            ParseRule.CURRENCY_PREFIX,
        )
        assertParsed("支付成功，优惠50元，实付35.50元", 3_550, ParseConfidence.HIGH, ParseRule.YUAN_SUFFIX)
        // All explicit amounts are discount amounts, so no paid amount is fabricated.
        assertParsed("支付立减¥5.00", null, ParseConfidence.LOW)
        assertParsed("支付成功，优惠¥5.00", null, ParseConfidence.LOW)
    }

    @Test
    fun windowIsBoundedAndDoesNotScanArbitraryText() {
        val tooFar = "支付" + "说".repeat(40) + "35.50"
        assertParsed(tooFar, null, ParseConfidence.LOW)
        val near = "支付成功，金额35.50"
        assertParsed(near, 3_550, ParseConfidence.MEDIUM)
    }
}
