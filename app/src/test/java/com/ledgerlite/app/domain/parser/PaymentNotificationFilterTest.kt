package com.ledgerlite.app.domain.parser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentNotificationFilterTest {
    private val wechat = PaymentNotificationFilter.WECHAT_PACKAGE
    private val alipay = PaymentNotificationFilter.ALIPAY_PACKAGE

    @Test
    fun requiresBothSupportedPackageAndPaymentKeyword() {
        assertTrue(PaymentNotificationFilter.shouldProcess(wechat, "微信支付", "已支付¥35.50"))
        assertTrue(PaymentNotificationFilter.shouldProcess(wechat, "微信支付", "已支付 4.00元"))
        assertTrue(PaymentNotificationFilter.shouldProcess(alipay, "交易提醒", "消费35.5元"))
        assertFalse(PaymentNotificationFilter.shouldProcess(wechat, "张三", "晚上一起吃饭吗"))
        assertFalse(PaymentNotificationFilter.shouldProcess(alipay, "支付宝", "周末红包已到账"))
        assertFalse(PaymentNotificationFilter.shouldProcess(wechat, "微信", "新的好友请求"))
        assertFalse(PaymentNotificationFilter.shouldProcess("com.example.other", "支付", "已支付¥35.50"))
        assertFalse(PaymentNotificationFilter.shouldProcess(wechat, "", ""))
    }

    @Test
    fun keywordInTitleIsEnoughButPackageAloneIsNot() {
        // Requirement: the keyword may appear in the title OR the content. A title of
        // just “支付” with no body still enters the queue (with an empty amount).
        assertTrue(PaymentNotificationFilter.shouldProcess(wechat, "支付", ""))
        assertFalse(PaymentNotificationFilter.shouldProcess("com.tencent.mm.other", "微信支付", "已支付¥35.50"))
        assertTrue(PaymentNotificationFilter.shouldProcess(wechat, "支付", "已支付¥35.50"))
    }

    @Test
    fun sourceNamesAreStableForDisplay() {
        assertTrue(PaymentNotificationFilter.sourceName(wechat) == "微信")
        assertTrue(PaymentNotificationFilter.sourceName(alipay) == "支付宝")
        assertTrue(PaymentNotificationFilter.sourceName("com.example.other") == "未知来源")
    }
}
