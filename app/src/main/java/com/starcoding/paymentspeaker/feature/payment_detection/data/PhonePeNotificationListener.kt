package com.starcoding.paymentspeaker.feature.payment_detection.data

import android.app.Notification
import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.speech.tts.TextToSpeech
import com.starcoding.paymentspeaker.feature.payment_detection.domain.PhonePePaymentParser
import java.security.MessageDigest
import java.util.Locale

class PhonePeNotificationListener : NotificationListenerService(), TextToSpeech.OnInitListener {
    private val parser = PhonePePaymentParser()
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(applicationContext, this)
    }

    /** If the system drops the connection (battery saver, OEM cleanup), ask it to bind again. */
    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        requestRebind(ComponentName(this, PhonePeNotificationListener::class.java))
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

        // Android does not let an app spoof another app's package name. Only accept
        // our own notifications when they carry the explicit test tag, preventing loops.
        val isPhonePeNotification = sbn.packageName == PHONEPE_PACKAGE
        val isMarkedTestNotification =
            sbn.packageName == packageName && sbn.tag == NotificationTestPublisher.TEST_TAG
        if (!isPhonePeNotification && !isMarkedTestNotification) return

        val preferences = getSharedPreferences(PREFERENCES, MODE_PRIVATE)
        if (!preferences.getBoolean(KEY_ANNOUNCEMENTS_ENABLED, true)) return

        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val body = listOfNotNull(
            extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        ).distinct().joinToString(" ")
        val payment = parser.parse(title, body) ?: return
        if (!ttsReady) return

        // A repost of the same notification event is suppressed across app restarts.
        // A distinct notification for another payment receives a distinct event key.
        val eventId = sha256(sbn.key + ":" + sbn.postTime + ":" + payment.fingerprint)
        val prefs = preferences
        if (prefs.getBoolean(eventId, false)) return

        val rupees = payment.amountPaise / 100
        val paise = payment.amountPaise % 100
        val spokenAmount = if (paise == 0L) rupees.toString() else "$rupees दशमलव $paise"
        val speechRate = prefs.getFloat(KEY_SPEECH_RATE, DEFAULT_SPEECH_RATE).coerceIn(0.5f, 1.5f)
        tts?.setSpeechRate(speechRate)
        val result = tts?.speak(
            "आपको $spokenAmount रुपये प्राप्त हुए हैं।",
            TextToSpeech.QUEUE_ADD,
            null,
            eventId
        )
        if (result == TextToSpeech.SUCCESS) {
            prefs.edit().putBoolean(eventId, true).apply()
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }

    private companion object {
        const val PHONEPE_PACKAGE = "com.phonepe.app"
        const val PREFERENCES = "spoken_payments"
        const val KEY_ANNOUNCEMENTS_ENABLED = "announcements_enabled"
        const val KEY_SPEECH_RATE = "speech_rate"
        const val DEFAULT_SPEECH_RATE = 0.92f
    }
}
