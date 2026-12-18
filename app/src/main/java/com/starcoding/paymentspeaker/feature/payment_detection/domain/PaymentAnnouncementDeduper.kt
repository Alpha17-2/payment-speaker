package com.starcoding.paymentspeaker.feature.payment_detection.domain

/**
 * PhonePe often posts two notifications for one credit (e.g. "Money Received" and a chat-style
 * "sent you ₹…"). Dedupe by amount within a short window so we announce once per payment.
 */
class PaymentAnnouncementDeduper(
    private val windowMs: Long = DEFAULT_WINDOW_MS,
    private val maxRecords: Int = MAX_RECORDS
) {
    fun wasRecentlyAnnounced(
        amountPaise: Long,
        records: List<RecentAnnouncement>,
        nowMs: Long
    ): Boolean = records.any { record ->
        record.amountPaise == amountPaise && nowMs - record.spokenAtMs <= windowMs
    }

    fun pruneAndRecord(
        amountPaise: Long,
        records: List<RecentAnnouncement>,
        nowMs: Long
    ): List<RecentAnnouncement> {
        val kept = records.filter { nowMs - it.spokenAtMs <= windowMs }
        return (kept + RecentAnnouncement(amountPaise, nowMs)).takeLast(maxRecords)
    }

    fun parseStored(value: String?): List<RecentAnnouncement> {
        if (value.isNullOrBlank()) return emptyList()
        return value.split(RECORD_SEPARATOR).mapNotNull { entry ->
            val parts = entry.split(FIELD_SEPARATOR)
            if (parts.size != 2) return@mapNotNull null
            val amount = parts[0].toLongOrNull() ?: return@mapNotNull null
            val at = parts[1].toLongOrNull() ?: return@mapNotNull null
            RecentAnnouncement(amount, at)
        }
    }

    fun serialize(records: List<RecentAnnouncement>): String =
        records.joinToString(RECORD_SEPARATOR.toString()) { "${it.amountPaise}$FIELD_SEPARATOR${it.spokenAtMs}" }

    data class RecentAnnouncement(val amountPaise: Long, val spokenAtMs: Long)

    companion object {
        const val DEFAULT_WINDOW_MS = 90_000L
        private const val MAX_RECORDS = 32
        private const val RECORD_SEPARATOR = "|"
        private const val FIELD_SEPARATOR = ":"
    }
}