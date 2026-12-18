package com.starcoding.paymentspeaker.feature.payment_detection.data

import android.app.Notification
import android.os.Bundle
import androidx.core.app.NotificationCompat

/**
 * Reads notification copy from standard extras, MessagingStyle, and any other CharSequence
 * fields PhonePe may use (OEM / style differences).
 */
object NotificationTextExtractor {
    data class Extraction(val fullText: String, val parts: List<String>)

    fun extract(notification: Notification): Extraction {
        val extras = notification.extras
        val parts = linkedSetOf<String>()

        fun add(value: CharSequence?) {
            val text = value?.toString()?.trim().orEmpty()
            if (text.isNotEmpty()) parts.add(text)
        }

        if (extras != null) {
            add(extras.getCharSequence(Notification.EXTRA_TITLE))
            add(extras.getCharSequence(Notification.EXTRA_TEXT))
            add(extras.getCharSequence(Notification.EXTRA_BIG_TEXT))
            add(extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
            add(extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT))
            add(extras.getCharSequence(Notification.EXTRA_TITLE_BIG))
            add(extras.getCharSequence(Notification.EXTRA_INFO_TEXT))
            add(extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE))
            extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { add(it) }
            collectUnknownCharSequences(extras, parts)
        }

        add(notification.tickerText)

        val messagingStyle =
            NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        messagingStyle?.conversationTitle?.let { add(it) }
        messagingStyle?.messages?.forEach { message ->
            add(message.text)
            message.person?.name?.let { add(it) }
        }

        extras?.getParcelableArray(Notification.EXTRA_MESSAGES)?.forEach { parcelable ->
            val messageBundle = parcelable as? Bundle ?: return@forEach
            add(messageBundle.getCharSequence("text"))
            add(messageBundle.getCharSequence("sender"))
        }

        val list = parts.toList()
        return Extraction(fullText = list.joinToString(" "), parts = list)
    }

    fun extractFullText(notification: Notification): String = extract(notification).fullText

    private fun collectUnknownCharSequences(extras: Bundle, parts: MutableSet<String>) {
        for (key in extras.keySet()) {
            when (val value = extras.get(key)) {
                is CharSequence -> {
                    val text = value.toString().trim()
                    if (text.length >= 2) parts.add(text)
                }
                is Array<*> -> value.forEach { entry ->
                    when (entry) {
                        is CharSequence -> {
                            val text = entry.toString().trim()
                            if (text.isNotEmpty()) parts.add(text)
                        }
                        is Bundle -> {
                            entry.getCharSequence("text")?.let { parts.add(it.toString().trim()) }
                            entry.getCharSequence("sender")?.let { parts.add(it.toString().trim()) }
                        }
                    }
                }
            }
        }
    }
}