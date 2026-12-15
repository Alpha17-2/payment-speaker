package com.starcoding.paymentspeaker.feature.payment_detection.domain

import java.math.BigDecimal
import java.util.Locale

data class IncomingPayment(val amountPaise: Long, val fingerprint: String)

/** Accepts only explicit incoming-credit wording; ambiguous notifications are ignored. */
class PhonePePaymentParser {
    fun parse(title: String?, body: String?): IncomingPayment? {
        val message = listOfNotNull(title, body).map(String::trim)
            .filter(String::isNotEmpty).joinToString(" ")
            .replace(Regex("\\s+"), " ")
        if (message.isBlank()) return null
        val normalized = message.lowercase(Locale.ROOT)
        val rejected = listOf("failed", "failure", "unsuccessful", "pending", "processing",
            "initiated", "you paid", "you sent", "payment to", "debited", "sent payment")
        if (rejected.any(normalized::contains)) return null
        if (listOf("received", "credited", "sent you", "paid you").none(normalized::contains)) return null
        val amountText = AMOUNT.find(message)?.groupValues?.get(1) ?: return null
        val paise = runCatching {
            BigDecimal(amountText.replace(",", "")).movePointRight(2).longValueExact()
        }.getOrNull() ?: return null
        if (paise <= 0L) return null
        return IncomingPayment(paise, message.lowercase(Locale.ROOT).hashCode().toString())
    }

    private companion object {
        val AMOUNT = Regex("""(?:₹|INR\s*|Rs\.?\s*)([0-9][0-9,]*(?:\.[0-9]{1,2})?)""", RegexOption.IGNORE_CASE)
    }
}
