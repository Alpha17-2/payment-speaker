package com.starcoding.paymentspeaker.feature.payment_detection.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhonePePaymentParserTest {
    private val parser = PhonePePaymentParser()
    @Test fun parsesIncomingRupeePayment() {
        assertEquals(125050L, parser.parse("Payment received", "You received ₹1,250.50 from Rahul")?.amountPaise)
    }
    @Test fun rejectsOutgoingAndUnsuccessfulPayments() {
        assertNull(parser.parse("Payment sent", "You paid ₹500"))
        assertNull(parser.parse("Payment pending", "₹500 is processing"))
    }
    @Test fun rejectsAmbiguousMessagesAndAmountsWithoutCurrency() {
        assertNull(parser.parse("PhonePe", "Your account was updated"))
        assertNull(parser.parse("Payment received", "You received 500 from Rahul"))
    }
}
