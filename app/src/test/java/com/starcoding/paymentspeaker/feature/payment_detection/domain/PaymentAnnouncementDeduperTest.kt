package com.starcoding.paymentspeaker.feature.payment_detection.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentAnnouncementDeduperTest {
    private val deduper = PaymentAnnouncementDeduper(windowMs = 90_000L)

    @Test fun duplicateAmountWithinWindowIsSkipped() {
        val now = 1_000_000L
        val records = listOf(PaymentAnnouncementDeduper.RecentAnnouncement(100L, now - 2_000L))
        assertTrue(deduper.wasRecentlyAnnounced(100L, records, now))
    }

    @Test fun sameAmountAfterWindowCanSpeakAgain() {
        val now = 1_000_000L
        val records = listOf(PaymentAnnouncementDeduper.RecentAnnouncement(100L, now - 120_000L))
        assertFalse(deduper.wasRecentlyAnnounced(100L, records, now))
    }

    @Test fun differentAmountsAreIndependent() {
        val now = 1_000_000L
        val records = listOf(PaymentAnnouncementDeduper.RecentAnnouncement(100L, now - 1_000L))
        assertFalse(deduper.wasRecentlyAnnounced(200L, records, now))
    }

    @Test fun serializeRoundTrip() {
        val original = listOf(
            PaymentAnnouncementDeduper.RecentAnnouncement(100L, 10L),
            PaymentAnnouncementDeduper.RecentAnnouncement(50_000L, 20L)
        )
        val restored = deduper.parseStored(deduper.serialize(original))
        assertEquals(original, restored)
    }
}