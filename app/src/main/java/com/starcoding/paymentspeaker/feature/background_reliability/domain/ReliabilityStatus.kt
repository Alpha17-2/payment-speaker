package com.starcoding.paymentspeaker.feature.background_reliability.domain

enum class ReliabilityIssue {
    NOTIFICATION_ACCESS_DISABLED,
    BATTERY_OPTIMISATION_ACTIVE
}

/** Whether the phone is currently set up so payment announcements will not be missed. */
data class ReliabilityStatus(
    val notificationAccessEnabled: Boolean,
    val batteryOptimisationIgnored: Boolean
) {
    val isReliable: Boolean get() = notificationAccessEnabled && batteryOptimisationIgnored

    /** Ordered by importance: without notification access nothing can be announced at all. */
    val issues: List<ReliabilityIssue>
        get() = buildList {
            if (!notificationAccessEnabled) add(ReliabilityIssue.NOTIFICATION_ACCESS_DISABLED)
            if (!batteryOptimisationIgnored) add(ReliabilityIssue.BATTERY_OPTIMISATION_ACTIVE)
        }
}
