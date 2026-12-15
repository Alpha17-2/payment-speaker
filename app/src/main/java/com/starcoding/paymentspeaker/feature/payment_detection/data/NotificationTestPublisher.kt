package com.starcoding.paymentspeaker.feature.payment_detection.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import com.starcoding.paymentspeaker.R

/**
 * Posts clearly marked, app-owned notifications for emulator testing.
 * The notification listener consumes these through the same parsing path as PhonePe alerts.
 */
object NotificationTestPublisher {
    const val TEST_TAG = "payment-speaker-test"
    private const val CHANNEL_ID = "payment_test_notifications"

    fun post(context: Context, title: String, body: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Payment Speaker test notifications",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Dummy payment notifications used to test speech alerts"
                }
            )
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        manager.notify(TEST_TAG, System.currentTimeMillis().toInt(), notification)
    }
}
