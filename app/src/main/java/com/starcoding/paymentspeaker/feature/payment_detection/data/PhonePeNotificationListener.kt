package com.starcoding.paymentspeaker.feature.payment_detection.data

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.speech.tts.TextToSpeech
import com.starcoding.paymentspeaker.feature.payment_detection.domain.PhonePePaymentParser
import java.util.Locale

class PhonePeNotificationListener : NotificationListenerService(), TextToSpeech.OnInitListener {
    private val parser = PhonePePaymentParser()
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(applicationContext, this)
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return
        val result = tts?.setLanguage(Locale("hi", "IN"))
        ttsReady = result != null && result != TextToSpeech.LANG_MISSING_DATA &&
            result != TextToSpeech.LANG_NOT_SUPPORTED
        tts?.setSpeechRate(0.92f)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName != PHONEPE_PACKAGE) return
        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val body = listOfNotNull(
            extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        ).distinct().joinToString(" ")
        val payment = parser.parse(title, body) ?: return

        val prefs = getSharedPreferences("spoken_payments", MODE_PRIVATE)
        if (prefs.getBoolean(payment.fingerprint, false) || !ttsReady) return
        val rupees = payment.amountPaise / 100
        val paise = payment.amountPaise % 100
        val spokenAmount = if (paise == 0L) rupees.toString() else "$rupees दशमलव $paise"
        val result = tts?.speak("आपको $spokenAmount रुपये प्राप्त हुए हैं।",
            TextToSpeech.QUEUE_ADD, null, payment.fingerprint)
        if (result == TextToSpeech.SUCCESS) {
            prefs.edit().putBoolean(payment.fingerprint, true).apply()
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    private companion object {
        const val PHONEPE_PACKAGE = "com.phonepe.app"
    }
}
