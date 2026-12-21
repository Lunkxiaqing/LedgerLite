package com.ledgerlite.app.service

import com.ledgerlite.app.domain.parser.NotificationParser
import com.ledgerlite.app.domain.parser.ParseConfidence
import com.ledgerlite.app.domain.parser.ParseRule
import com.ledgerlite.app.domain.parser.PaymentNotificationFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationContentTest {
    @Test
    fun reportedWeChatPayTitleAndBodyStaySeparateAndParseAs400Cents() {
        val assembled = NotificationContent.assemble(
            titleParts = listOf(NotificationTextPart("EXTRA_TITLE", "微信支付")),
            contentParts = listOf(NotificationTextPart("EXTRA_TEXT", "已支付 4.00元")),
        )
        assertEquals("微信支付", assembled.title)
        assertEquals("已支付 4.00元", assembled.content)
        assertEquals(listOf("EXTRA_TITLE", "EXTRA_TEXT"), assembled.usedSources)

        val parsed = NotificationParser.parse("${assembled.title}\n${assembled.content}")
        assertEquals(400L, parsed.amountCents)
        assertEquals(ParseConfidence.HIGH, parsed.confidence)
        assertEquals(ParseRule.YUAN_SUFFIX, parsed.rule)
        assertTrue(
            PaymentNotificationFilter.shouldProcess(
                PaymentNotificationFilter.WECHAT_PACKAGE,
                assembled.title,
                assembled.content,
            ),
        )
    }

    @Test
    fun messagingStyleAndOtherPublicCarriersAreIncludedWhenExtraTextIsAbsent() {
        val messagingOnly = NotificationContent.assemble(
            titleParts = listOf(NotificationTextPart("EXTRA_TITLE", "微信支付")),
            contentParts = listOf(
                NotificationTextPart("EXTRA_MESSAGES[0].text", "已支付 4.00元"),
            ),
        )
        assertEquals("已支付 4.00元", messagingOnly.content)
        assertEquals(listOf("EXTRA_TITLE", "EXTRA_MESSAGES[0].text"), messagingOnly.usedSources)
        assertEquals(400L, NotificationParser.parse(messagingOnly.title + "\n" + messagingOnly.content).amountCents)

        val otherCarriers = NotificationContent.assemble(
            titleParts = listOf(
                NotificationTextPart("EXTRA_TITLE", "微信支付"),
                NotificationTextPart("EXTRA_CONVERSATION_TITLE", "微信支付服务号"),
            ),
            contentParts = listOf(
                NotificationTextPart("EXTRA_SUB_TEXT", "付款成功"),
                NotificationTextPart("EXTRA_SUMMARY_TEXT", "已支付 4.00元"),
                NotificationTextPart("EXTRA_TEXT_LINES[0]", "零钱支付"),
                NotificationTextPart("tickerText", "已支付 4.00元"),
            ),
        )
        assertTrue(otherCarriers.title.contains("微信支付"))
        assertTrue(otherCarriers.title.contains("微信支付服务号"))
        assertTrue(otherCarriers.content.contains("已支付 4.00元"))
        assertTrue(otherCarriers.content.contains("零钱支付"))
        assertEquals(400L, NotificationParser.parse(otherCarriers.title + "\n" + otherCarriers.content).amountCents)
    }

    @Test
    fun duplicateTextAndBlankPartsAreDroppedInStableOrder() {
        val assembled = NotificationContent.assemble(
            titleParts = listOf(
                NotificationTextPart("EXTRA_TITLE", " 微信支付 "),
                NotificationTextPart("EXTRA_TITLE_BIG", "微信支付"),
                NotificationTextPart("EXTRA_CONVERSATION_TITLE", "  "),
            ),
            contentParts = listOf(
                NotificationTextPart("EXTRA_TEXT", "已支付 4.00元"),
                NotificationTextPart("EXTRA_BIG_TEXT", "已支付 4.00元"),
                NotificationTextPart("EXTRA_SUMMARY_TEXT", "微信支付"),
            ),
        )
        assertEquals("微信支付", assembled.title)
        assertEquals("已支付 4.00元\n微信支付", assembled.content)
        assertEquals(
            listOf("EXTRA_TITLE", "EXTRA_TEXT", "EXTRA_SUMMARY_TEXT"),
            assembled.usedSources,
        )
        assertFalse(assembled.usedSources.contains("EXTRA_BIG_TEXT"))
    }
}
