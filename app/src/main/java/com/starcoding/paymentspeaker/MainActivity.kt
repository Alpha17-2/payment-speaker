package com.starcoding.paymentspeaker

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.starcoding.paymentspeaker.ui.theme.PaymentSpeakerTheme
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var hindiVoiceReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(applicationContext, this)
        setContent {
            PaymentSpeakerTheme {
                HomeScreen(
                    onEnableNotifications = {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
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
    onEnableNotifications: () -> Unit,
    onTestHindi: () -> Unit
) {
    Scaffold { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Text("Payment Speaker", style = MaterialTheme.typography.headlineMedium)
            Text("PhonePe के incoming payment alerts अब हिंदी में सुनें।")
            Button(onClick = onEnableNotifications) {
                Text("Enable notification access")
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
