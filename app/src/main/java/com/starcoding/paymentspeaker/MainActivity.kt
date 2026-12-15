package com.starcoding.paymentspeaker

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.starcoding.paymentspeaker.feature.background_reliability.data.ReliabilityChecker
import com.starcoding.paymentspeaker.feature.background_reliability.domain.ReliabilityIssue
import com.starcoding.paymentspeaker.feature.background_reliability.domain.ReliabilityStatus
import com.starcoding.paymentspeaker.ui.theme.PaymentSpeakerTheme
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var hindiVoiceReady = false
    private val reliabilityChecker by lazy { ReliabilityChecker(this) }
    private var reliabilityStatus by mutableStateOf(ReliabilityStatus(false, false))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(applicationContext, this)
        reliabilityStatus = reliabilityChecker.currentStatus()
        setContent {
            PaymentSpeakerTheme {
                HomeScreen(
                    status = reliabilityStatus,
                    onEnableNotifications = {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                    onAllowBackground = ::requestBatteryExemption,
                    onTestHindi = {
                        if (hindiVoiceReady) {
                            tts?.speak(
                                "पेमेंट स्पीकर तैयार है।",
                                TextToSpeech.QUEUE_FLUSH,
                                null,
                                "hindi-voice-test"
                            )
                        } else {
                            startActivity(Intent("com.android.settings.TTS_SETTINGS"))
                        }
                    }
                )
            }
        }
    }

    /** The user may have changed settings and come back, so refresh every time we return. */
    override fun onResume() {
        super.onResume()
        reliabilityStatus = reliabilityChecker.currentStatus()
    }

    private fun requestBatteryExemption() {
        try {
            startActivity(reliabilityChecker.requestExemptionIntent())
        } catch (e: ActivityNotFoundException) {
            // Some phones reject the direct prompt; fall back to the general battery settings list.
            try {
                startActivity(reliabilityChecker.batterySettingsIntent())
            } catch (e: ActivityNotFoundException) {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return
        val result = tts?.setLanguage(Locale("hi", "IN"))
        hindiVoiceReady = result != null &&
            result != TextToSpeech.LANG_MISSING_DATA &&
            result != TextToSpeech.LANG_NOT_SUPPORTED
        tts?.setSpeechRate(0.92f)
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }
}

@Composable
private fun HomeScreen(
    status: ReliabilityStatus,
    onEnableNotifications: () -> Unit,
    onAllowBackground: () -> Unit,
    onTestHindi: () -> Unit
) {
    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Text("Payment Speaker", style = MaterialTheme.typography.headlineMedium)
            Text("PhonePe के incoming payment alerts अब हिंदी में सुनें।")
            ReliabilityCard(status)
            if (ReliabilityIssue.NOTIFICATION_ACCESS_DISABLED in status.issues) {
                Button(onClick = onEnableNotifications) {
                    Text("Enable notification access")
                }
            }
            if (ReliabilityIssue.BATTERY_OPTIMISATION_ACTIVE in status.issues) {
                Button(onClick = onAllowBackground) {
                    Text("बैकग्राउंड में चलने दें")
                }
            }
            Button(onClick = onTestHindi) {
                Text("हिंदी आवाज़ जाँचें")
            }
            Text(
                "यह app notifications को फोन पर ही process करता है। कोई internet permission या backend नहीं।",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun ReliabilityCard(status: ReliabilityStatus) {
    val colors = if (status.isReliable) {
        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    } else {
        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    }
    Card(modifier = Modifier.fillMaxWidth(), colors = colors) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (status.isReliable) {
                Text("सब ठीक है", style = MaterialTheme.typography.titleMedium)
                Text("पेमेंट की आवाज़ बैकग्राउंड में भी आनी चाहिए।")
            } else {
                Text("आवाज़ छूट सकती है", style = MaterialTheme.typography.titleMedium)
                status.issues.forEach { issue ->
                    Text(
                        when (issue) {
                            ReliabilityIssue.NOTIFICATION_ACCESS_DISABLED ->
                                "• Notification access बंद है, इसके बिना कोई पेमेंट नहीं सुनाई देगा।"
                            ReliabilityIssue.BATTERY_OPTIMISATION_ACTIVE ->
                                "• Battery saver इस app को बंद कर सकता है। इसे बैकग्राउंड में चलने दें।"
                        }
                    )
                }
                Text(
                    "कुछ फोन (Xiaomi, Oppo, Vivo, Realme) में Settings > Apps में Autostart भी चालू करें।",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
