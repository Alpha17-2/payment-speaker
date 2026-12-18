package com.starcoding.paymentspeaker.feature.payment_detection.data

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.speech.tts.TextToSpeech
import android.util.Log
import com.starcoding.paymentspeaker.feature.payment_detection.domain.IncomingPayment
import com.starcoding.paymentspeaker.feature.payment_detection.domain.PaymentAnnouncementDeduper
import com.starcoding.paymentspeaker.feature.payment_detection.domain.PhonePePaymentParser
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class PhonePeNotificationListener : NotificationListenerService(), TextToSpeech.OnInitListener {
    private val parser = PhonePePaymentParser()
    private val deduper = PaymentAnnouncementDeduper()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingAnnouncement: PendingAnnouncement? = null

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(applicationContext, this)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.i(TAG, "Notification listener connected")
        NotificationListenerDiagnostics.record(
            applicationContext,
            packageName = "system",
            rawText = "",
            outcome = "listener_connected",
            detail = "Ready for PhonePe notifications"
        )
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        requestRebind(ComponentName(this, PhonePeNotificationListener::class.java))
    }

    override fun onInit(status: Int) {
        mainHandler.post {
            if (status != TextToSpeech.SUCCESS) {
                Log.e(TAG, "TTS init failed: $status")
                NotificationListenerDiagnostics.record(
                    applicationContext,
                    packageName = "tts",
                    rawText = "",
                    outcome = "tts_init_failed",
                    detail = "status=$status"
                )
                return@post
            }
            val result = tts?.setLanguage(Locale.forLanguageTag("hi-IN"))
            ttsReady = result != null && result != TextToSpeech.LANG_MISSING_DATA &&
                result != TextToSpeech.LANG_NOT_SUPPORTED
            tts?.setSpeechRate(0.92f)
            if (!ttsReady) {
                NotificationListenerDiagnostics.record(
                    applicationContext,
                    packageName = "tts",
                    rawText = "",
                    outcome = "tts_hindi_unavailable",
                    detail = "Install Hindi in system Text-to-speech settings"
                )
            }
            pendingAnnouncement?.let { announcement ->
                pendingAnnouncement = null
                speakPayment(announcement)
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val flags = sbn.notification.flags
        val pkg = sbn.packageName
        val tag = sbn.tag
        val key = sbn.key
        val postTime = sbn.postTime
        val extraction = NotificationTextExtractor.extract(sbn.notification)
        val appPackage = applicationContext.packageName
        mainHandler.post {
            handleNotificationPosted(
                pkg = pkg,
                tag = tag,
                key = key,
                postTime = postTime,
                flags = flags,
                extraction = extraction,
                appPackage = appPackage
            )
        }
    }

    private fun handleNotificationPosted(
        pkg: String,
        tag: String?,
        key: String,
        postTime: Long,
        flags: Int,
        extraction: NotificationTextExtractor.Extraction,
        appPackage: String
    ) {
        if (flags and Notification.FLAG_GROUP_SUMMARY != 0) {
            if (pkg == PHONEPE_PACKAGE) {
                NotificationListenerDiagnostics.record(
                    applicationContext, pkg, extraction.fullText,
                    outcome = "ignored_group_summary"
                )
            }
            return
        }

        val isPhonePeNotification = pkg == PHONEPE_PACKAGE
        val isMarkedTestNotification =
            pkg == appPackage && tag == NotificationTestPublisher.TEST_TAG
        if (!isPhonePeNotification && !isMarkedTestNotification) return

        val preferences = getSharedPreferences(PREFERENCES, MODE_PRIVATE)
        if (!preferences.getBoolean(KEY_ANNOUNCEMENTS_ENABLED, true)) {
            NotificationListenerDiagnostics.record(
                applicationContext, pkg, extraction.fullText,
                outcome = "announcements_disabled"
            )
            return
        }

        if (extraction.fullText.isBlank()) {
            NotificationListenerDiagnostics.record(
                applicationContext, pkg, "",
                outcome = "empty_notification_text",
                detail = "PhonePe posted a notification but no readable text was found in extras"
            )
            return
        }

        val payment = parser.parseCandidates(extraction.fullText, extraction.parts)
        if (payment == null) {
            Log.w(TAG, "Parse failed for $pkg: ${extraction.fullText}")
            NotificationListenerDiagnostics.record(
                applicationContext, pkg, extraction.fullText,
                outcome = "parse_failed",
                detail = "Could not find incoming payment wording and amount in notification text"
            )
            return
        }

        val eventId = sha256("$key:$postTime:${payment.fingerprint}")
        if (preferences.getBoolean(eventId, false)) {
            NotificationListenerDiagnostics.record(
                applicationContext, pkg, extraction.fullText,
                outcome = "duplicate_notification",
                detail = "Already announced this notification event"
            )
            return
        }

        val now = System.currentTimeMillis()
        if (!claimAmountForAnnouncement(preferences, payment.amountPaise, now)) {
            NotificationListenerDiagnostics.record(
                applicationContext, pkg, extraction.fullText,
                outcome = "duplicate_amount",
                detail = "Same amount announced recently (PhonePe double notification)"
            )
            return
        }

        val speechRate = preferences.getFloat(KEY_SPEECH_RATE, DEFAULT_SPEECH_RATE).coerceIn(0.5f, 1.5f)
        val announcement = PendingAnnouncement(eventId, payment, speechRate, pkg, extraction.fullText)

        if (!ttsReady) {
            pendingAnnouncement = announcement
            mainHandler.removeCallbacks(retryPendingSpeak)
            mainHandler.postDelayed(retryPendingSpeak, TTS_RETRY_DELAY_MS)
            NotificationListenerDiagnostics.record(
                applicationContext, pkg, extraction.fullText,
                outcome = "waiting_for_tts",
                detail = "Payment detected; speech queued until Hindi voice is ready"
            )
            return
        }
        speakPayment(announcement)
    }

    private val retryPendingSpeak = Runnable {
        pendingAnnouncement?.let { speakPayment(it) }
    }

    private fun speakPayment(announcement: PendingAnnouncement) {
        if (!ttsReady) return

        val prefs = getSharedPreferences(PREFERENCES, MODE_PRIVATE)
        if (prefs.getBoolean(announcement.eventId, false)) {
            releaseInFlight(announcement.payment.amountPaise)
            pendingAnnouncement = null
            return
        }

        val rupees = announcement.payment.amountPaise / 100
        val paise = announcement.payment.amountPaise % 100
        val spokenAmount = if (paise == 0L) rupees.toString() else "$rupees दशमलव $paise"
        val speech = "आपको $spokenAmount रुपये प्राप्त हुए हैं।"
        tts?.setSpeechRate(announcement.speechRate)

        val params = Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_NOTIFICATION)
        }
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        tts?.setAudioAttributes(audioAttributes)

        val result = tts?.speak(
            speech,
            TextToSpeech.QUEUE_ADD,
            params,
            announcement.eventId
        )
        if (result == TextToSpeech.SUCCESS) {
            val now = System.currentTimeMillis()
            val recent = deduper.parseStored(prefs.getString(KEY_RECENT_ANNOUNCEMENTS, null))
            val updated = deduper.pruneAndRecord(announcement.payment.amountPaise, recent, now)
            prefs.edit()
                .putBoolean(announcement.eventId, true)
                .putString(KEY_RECENT_ANNOUNCEMENTS, deduper.serialize(updated))
                .apply()
            pendingAnnouncement = null
            NotificationListenerDiagnostics.record(
                applicationContext,
                announcement.packageName,
                announcement.rawText,
                outcome = "spoke",
                detail = speech
            )
            Log.i(TAG, "Spoke payment: $speech")
        } else {
            releaseInFlight(announcement.payment.amountPaise)
            NotificationListenerDiagnostics.record(
                applicationContext,
                announcement.packageName,
                announcement.rawText,
                outcome = "tts_speak_failed",
                detail = "speak() returned $result"
            )
            Log.e(TAG, "TTS speak failed: $result")
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(retryPendingSpeak)
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    private fun claimAmountForAnnouncement(
        prefs: SharedPreferences,
        amountPaise: Long,
        nowMs: Long
    ): Boolean {
        synchronized(inFlightLock) {
            val recent = deduper.parseStored(prefs.getString(KEY_RECENT_ANNOUNCEMENTS, null))
            if (deduper.wasRecentlyAnnounced(amountPaise, recent, nowMs)) return false
            val until = inFlightAmountUntilMs[amountPaise]
            if (until != null && nowMs < until) return false
            inFlightAmountUntilMs[amountPaise] = nowMs + PaymentAnnouncementDeduper.DEFAULT_WINDOW_MS
            return true
        }
    }

    private fun releaseInFlight(amountPaise: Long) {
        synchronized(inFlightLock) {
            inFlightAmountUntilMs.remove(amountPaise)
        }
    }

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }

    private data class PendingAnnouncement(
        val eventId: String,
        val payment: IncomingPayment,
        val speechRate: Float,
        val packageName: String,
        val rawText: String
    )

    companion object {
        private const val TAG = "PaymentSpeaker"
        const val PHONEPE_PACKAGE = "com.phonepe.app"
        const val PREFERENCES = "spoken_payments"
        const val KEY_ANNOUNCEMENTS_ENABLED = "announcements_enabled"
        const val KEY_SPEECH_RATE = "speech_rate"
        const val KEY_RECENT_ANNOUNCEMENTS = "recent_announced_amounts"
        private const val DEFAULT_SPEECH_RATE = 0.92f
        private const val TTS_RETRY_DELAY_MS = 2_500L

        private val inFlightLock = Any()
        private val inFlightAmountUntilMs = ConcurrentHashMap<Long, Long>()
    }
}