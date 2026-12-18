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
        assertNull(parser.parse("Payment failed", "₹500 failed"))
    }

    @Test fun rejectsAmbiguousMessagesAndAmountsWithoutCurrency() {
        assertNull(parser.parse("PhonePe", "Your account was updated"))
        assertNull(parser.parse("Payment received", "You received 500 from Rahul"))
    }

    @Test fun fingerprintIsStableForSameNotificationText() {
        val first = parser.parse("Payment received", "You received ₹500 from Rahul")
        val second = parser.parse("Payment received", "You received ₹500 from Rahul")
        assertEquals(first?.fingerprint, second?.fingerprint)
    }

    @Test fun parsesCommonPhonePeEnglishNotifications() {
        assertEquals(50000L, parser.parse("PhonePe", "You've received ₹500 from Suresh")?.amountPaise)
        assertEquals(65000L, parser.parse(null, "₹650 credited by Kiran to your account")?.amountPaise)
        assertEquals(
            50000L,
            parser.parse(
                "PhonePe",
                "You've received ₹500 from Akash. Your PhonePe balance is now ₹1,000"
            )?.amountPaise
        )
    }

    @Test fun rejectsOutgoingPhonePeNotifications() {
        assertNull(parser.parse("PhonePe", "₹200 sent to Swiggy. Your PhonePe balance is now ₹800.00"))
        assertNull(parser.parse("PhonePe", "Debited ₹1,250.00 from your bank account for PhonePe payment"))
    }

    @Test fun parsesHindiIncomingWordingWithRupeeSymbol() {
        assertEquals(50000L, parser.parse("PhonePe", "₹500 प्राप्त हुए")?.amountPaise)
    }

    @Test fun parsesPhonePeIphoneStyleNotifications() {
        assertEquals(
            100L,
            parser.parse("Money Received", "Aradhana Roy sent you Rs.1")?.amountPaise
        )
        assertEquals(
            100L,
            parser.parseNotificationText("Pagli sent you ₹1")?.amountPaise
        )
        assertEquals(
            100L,
            parser.parse(null, "sent you ₹1")?.amountPaise
        )
    }

    @Test fun parseCandidatesUsesMessagePartWhenFullTextFails() {
        val parts = listOf("Bhaisaab 😘", "sent ₹1 to you.")
        assertEquals(
            100L,
            parser.parseCandidates(parts.joinToString(" "), parts)?.amountPaise
        )
    }

    @Test fun parsesPhonePeAndroidStyleNotifications() {
        assertEquals(
            100L,
            parser.parseNotificationText("Bhaisaab 😘 sent ₹1 to you.")?.amountPaise
        )
        assertEquals(
            100L,
            parser.parse("Bhaisaab 😘", "sent ₹1 to you.")?.amountPaise
        )
    }

    @Test fun iphoneAndAndroidSameAmountProduceIndependentFingerprints() {
        val iphone = parser.parse("Money Received", "Aradhana Roy sent you Rs.1")
        val android = parser.parseNotificationText("Bhaisaab sent ₹1 to you.")
        assertEquals(100L, iphone?.amountPaise)
        assertEquals(100L, android?.amountPaise)
        // Dedupe by amount in the listener; fingerprints may differ per notification copy.
        assert(iphone?.fingerprint != android?.fingerprint)
    }
}