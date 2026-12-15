package com.starcoding.paymentspeaker.feature.payment_detection.domain

import java.math.BigDecimal
import java.security.MessageDigest
import java.util.Locale

data class IncomingPayment(val amountPaise: Long, val fingerprint: String)

/** Conservative parser: ambiguous notification wording is ignored. */
class PhonePePaymentParser {
    fun parse(title: String?, body: String?): IncomingPayment? {
        val message = listOfNotNull(title, body).map(String::trim)
            .filter(String::isNotEmpty).joinToString(" ")
            .replace(WHITESPACE, " ")
        if (message.isBlank()) return null

        val normalized = message.lowercase(Locale.ROOT)
        if (REJECTED_WORDING.any(normalized::contains)) return null
        if (INCOMING_WORDING.none(normalized::contains)) return null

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

    private companion object {
        val WHITESPACE = Regex("\\s+")
        val REJECTED_WORDING = listOf(
            "failed", "failure", "unsuccessful", "pending", "processing",
            "initiated", "you paid", "you sent", "payment to", "debited", "sent payment"
        )
        val INCOMING_WORDING = listOf("received", "credited", "sent you", "paid you")
        val AMOUNT = Regex(
            """(?:₹|INR\\s*|Rs\\.?\\s*)([0-9][0-9,]*(?:\\.[0-9]{1,2})?)""",
            RegexOption.IGNORE_CASE
        )
    }
}