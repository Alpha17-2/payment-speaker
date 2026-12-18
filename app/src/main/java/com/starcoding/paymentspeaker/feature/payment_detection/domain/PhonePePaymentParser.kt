package com.starcoding.paymentspeaker.feature.payment_detection.domain

import java.math.BigDecimal
import java.security.MessageDigest
import java.util.Locale

data class IncomingPayment(val amountPaise: Long, val fingerprint: String)

/** Conservative parser: ambiguous notification wording is ignored. */
class PhonePePaymentParser {
    fun parseNotificationText(rawText: String): IncomingPayment? =
        parse(null, rawText)

    /** Tries the joined text and each segment (PhonePe often splits title vs message). */
    fun parseCandidates(fullText: String, parts: List<String>): IncomingPayment? {
        val ordered = buildList {
            add(fullText)
            addAll(parts)
            parts.forEach { part ->
                if (!fullText.contains(part)) add(part)
            }
        }.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        return ordered.firstNotNullOfOrNull { parseNotificationText(it) }
    }

    fun parse(title: String?, body: String?): IncomingPayment? {
        val message = listOfNotNull(title, body).map(String::trim)
            .filter(String::isNotEmpty).joinToString(" ")
            .replace(WHITESPACE, " ")
            .trim()
        if (message.isBlank()) return null

        val normalized = message.lowercase(Locale.ROOT)
        if (REJECTED_WORDING.any(normalized::contains)) return null
        if (!looksIncoming(normalized, message)) return null

        val amountText = AMOUNT.find(message)?.groupValues?.get(1) ?: return null
        val amountPaise = runCatching {
            BigDecimal(amountText.replace(",", "")).movePointRight(2).longValueExact()
        }.getOrNull() ?: return null
        if (amountPaise <= 0L) return null

        val fingerprint = MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
        return IncomingPayment(amountPaise, fingerprint)
    }

    private fun looksIncoming(normalized: String, message: String): Boolean {
        if (INCOMING_WORDING.any(normalized::contains)) return true
        return INCOMING_PATTERNS.any { pattern -> pattern.containsMatchIn(message) }
    }

    private companion object {
        val WHITESPACE = Regex("\\s+")
        val REJECTED_WORDING = listOf(
            "failed", "failure", "unsuccessful", "pending", "processing",
            "initiated", "you paid", "you sent", "payment to", "debited", "sent payment",
            " sent to ", "money debited", "paid ₹", "paid rs"
        )
        val INCOMING_WORDING = listOf(
            "received", "credited", "sent you", "paid you", "money received",
            "प्राप्त", "जमा"
        )
        /** Android PhonePe chat alerts: "sent ₹1 to you." (amount between sent and to you). */
        val INCOMING_PATTERNS = listOf(
            Regex("""sent\s+[\s\S]{0,64}?\bto\s+you\b""", RegexOption.IGNORE_CASE)
        )
        // Rs.1 / Rs 1 / ₹1 — PhonePe uses all of these on incoming alerts.
        val AMOUNT = Regex(
            """(?:₹|INR\s*|Rs\.?\s*)([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
            RegexOption.IGNORE_CASE
        )
    }
}