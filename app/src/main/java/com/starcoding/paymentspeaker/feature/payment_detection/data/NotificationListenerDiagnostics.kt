package com.starcoding.paymentspeaker.feature.payment_detection.data

import android.content.Context

/** Last PhonePe / test notification handled by the listener — visible in the app for troubleshooting. */
object NotificationListenerDiagnostics {
    const val PREFS = PhonePeNotificationListener.PREFERENCES

    const val KEY_AT_MS = "diag_at_ms"
    const val KEY_PACKAGE = "diag_package"
    const val KEY_RAW_TEXT = "diag_raw_text"
    const val KEY_OUTCOME = "diag_outcome"
    const val KEY_DETAIL = "diag_detail"

    fun record(
        context: Context,
        packageName: String,
        rawText: String,
        outcome: String,
        detail: String = ""
    ) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_AT_MS, System.currentTimeMillis())
            .putString(KEY_PACKAGE, packageName)
            .putString(KEY_RAW_TEXT, rawText.take(2_000))
            .putString(KEY_OUTCOME, outcome)
            .putString(KEY_DETAIL, detail.take(500))
            .apply()
    }

    fun read(context: Context): DiagSnapshot {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return DiagSnapshot(
            atMs = prefs.getLong(KEY_AT_MS, 0L),
            packageName = prefs.getString(KEY_PACKAGE, null),
            rawText = prefs.getString(KEY_RAW_TEXT, null),
            outcome = prefs.getString(KEY_OUTCOME, null),
            detail = prefs.getString(KEY_DETAIL, null)
        )
    }

    data class DiagSnapshot(
        val atMs: Long,
        val packageName: String?,
        val rawText: String?,
        val outcome: String?,
        val detail: String?
    )
}