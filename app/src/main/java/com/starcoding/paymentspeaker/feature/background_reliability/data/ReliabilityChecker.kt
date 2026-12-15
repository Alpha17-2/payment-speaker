package com.starcoding.paymentspeaker.feature.background_reliability.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.starcoding.paymentspeaker.feature.background_reliability.domain.ReliabilityStatus

class ReliabilityChecker(private val context: Context) {

    fun currentStatus(): ReliabilityStatus = ReliabilityStatus(
        notificationAccessEnabled = context.packageName in
            NotificationManagerCompat.getEnabledListenerPackages(context),
        batteryOptimisationIgnored = context.getSystemService(PowerManager::class.java)
            ?.isIgnoringBatteryOptimizations(context.packageName) == true
    )

    /** Direct system prompt asking to exempt this app from battery optimisation. */
    fun requestExemptionIntent(): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            .setData(Uri.parse("package:${context.packageName}"))

    /** Fallback: the system list of battery-optimisation settings, for phones that reject the prompt. */
    fun batterySettingsIntent(): Intent =
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
}
