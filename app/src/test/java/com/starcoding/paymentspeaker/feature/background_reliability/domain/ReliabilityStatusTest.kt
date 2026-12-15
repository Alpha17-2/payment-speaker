package com.starcoding.paymentspeaker.feature.background_reliability.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReliabilityStatusTest {
    @Test fun reliableWhenAccessEnabledAndBatteryExempt() {
        val status = ReliabilityStatus(notificationAccessEnabled = true, batteryOptimisationIgnored = true)
        assertTrue(status.isReliable)
        assertTrue(status.issues.isEmpty())
    }

    @Test fun batteryOptimisationAloneIsReported() {
        val status = ReliabilityStatus(notificationAccessEnabled = true, batteryOptimisationIgnored = false)
        assertFalse(status.isReliable)
        assertEquals(listOf(ReliabilityIssue.BATTERY_OPTIMISATION_ACTIVE), status.issues)
    }

    @Test fun missingNotificationAccessIsListedFirst() {
        val status = ReliabilityStatus(notificationAccessEnabled = false, batteryOptimisationIgnored = false)
        assertFalse(status.isReliable)
        assertEquals(
            listOf(ReliabilityIssue.NOTIFICATION_ACCESS_DISABLED, ReliabilityIssue.BATTERY_OPTIMISATION_ACTIVE),
            status.issues
        )
    }
}
