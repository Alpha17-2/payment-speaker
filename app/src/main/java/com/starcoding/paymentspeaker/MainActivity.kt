package com.starcoding.paymentspeaker

import android.content.ActivityNotFoundException
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starcoding.paymentspeaker.feature.payment_detection.data.NotificationListenerDiagnostics
import com.starcoding.paymentspeaker.feature.payment_detection.data.NotificationTestPublisher
import com.starcoding.paymentspeaker.feature.background_reliability.data.ReliabilityChecker
import com.starcoding.paymentspeaker.feature.background_reliability.domain.ReliabilityIssue
import com.starcoding.paymentspeaker.feature.background_reliability.domain.ReliabilityStatus
import com.starcoding.paymentspeaker.ui.theme.PaymentSpeakerTheme
import java.util.Locale

private val Ink = Color(0xFF071426)
private val Panel = Color(0xFF10243B)
private val PanelRaised = Color(0xFF16304B)
private val Accent = Color(0xFF42D6C5)
private val AccentBlue = Color(0xFF6CA8FF)
private val Muted = Color(0xFF9DB0C5)
private val MainText = Color(0xFFF3F7FC)
private val Warning = Color(0xFFFFC66D)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var pendingTestNotification: Pair<String, String>? = null
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val pending = pendingTestNotification
            pendingTestNotification = null
            if (granted && pending != null) {
                NotificationTestPublisher.post(this, pending.first, pending.second)
            } else if (!granted) {
                android.widget.Toast.makeText(
                    this,
                    "Allow notifications to run the payment test.",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        }
    private var hindiVoiceReady = false
    private val reliabilityChecker by lazy { ReliabilityChecker(this) }
    private var reliabilityStatus by mutableStateOf(ReliabilityStatus(false, false))
    private var listenerDiagnostics by mutableStateOf(NotificationListenerDiagnostics.DiagSnapshot(0L, null, null, null, null))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(applicationContext, this)
        reliabilityStatus = reliabilityChecker.currentStatus()
        setContent {
            PaymentSpeakerTheme(dynamicColor = false) {
                PaymentSpeakerApp(
                    status = reliabilityStatus,
                    listenerDiagnostics = listenerDiagnostics,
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
                    },
                    onPostTestNotification = ::postTestNotification
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        reliabilityStatus = reliabilityChecker.currentStatus()
        listenerDiagnostics = NotificationListenerDiagnostics.read(this)
    }

    private fun postTestNotification(title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingTestNotification = title to body
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        NotificationTestPublisher.post(this, title, body)
    }

    private fun requestBatteryExemption() {
        try {
            startActivity(reliabilityChecker.requestExemptionIntent())
        } catch (e: ActivityNotFoundException) {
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
private fun PaymentSpeakerApp(
    status: ReliabilityStatus,
    listenerDiagnostics: NotificationListenerDiagnostics.DiagSnapshot,
    onEnableNotifications: () -> Unit,
    onAllowBackground: () -> Unit,
    onTestHindi: () -> Unit,
    onPostTestNotification: (String, String) -> Unit
) {
    Scaffold(containerColor = Ink) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Header()
            HeroCard()
            ReadinessCard(status)
            SetupSection(
                status = status,
                onEnableNotifications = onEnableNotifications,
                onAllowBackground = onAllowBackground,
                onTestHindi = onTestHindi
            )
            TestNotificationsSection(onPostTestNotification)
            ListenerDiagnosticsSection(listenerDiagnostics)
            PreferencesSection()
            HowItWorksCard()
            PrivacyCard()
            Footer()
        }
    }
}

@Composable
private fun Header() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Accent),
                contentAlignment = Alignment.Center
            ) {
                Text("PS", color = Ink, fontWeight = FontWeight.Black, fontSize = 17.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("PAYMENT SPEAKER", color = MainText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("PERSONAL PAYMENT ASSISTANT", color = Muted, fontSize = 9.sp, letterSpacing = 1.2.sp)
            }
        }
        Surface(
            color = Panel,
            shape = CircleShape,
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF28435F))
        ) {
            Text("ANDROID", color = AccentBlue, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp))
        }
    }
}

@Composable
private fun HeroCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = androidx.compose.ui.graphics.Brush.linearGradient(
                        listOf(Color(0xFF173C59), Color(0xFF10243B), Color(0xFF122B43))
                    )
                )
                .padding(22.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
                Surface(color = Color(0x3342D6C5), shape = CircleShape) {
                    Text("  LIVE PAYMENT VOICE ALERTS  ", color = Accent, fontSize = 9.sp,
                        fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 7.dp))
                }
                Text(
                    "Never miss a\npayment received.",
                    color = MainText,
                    fontSize = 29.sp,
                    lineHeight = 35.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    "Payment Speaker announces incoming PhonePe payments aloud in Hindi, right on your device.",
                    color = Muted,
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(Accent))
                    Spacer(Modifier.width(7.dp))
                    Text("ON-DEVICE PROCESSING", color = Accent, fontSize = 9.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                }
            }
        }
    }
}

@Composable
private fun ReadinessCard(status: ReliabilityStatus) {
    val ready = status.isReliable
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = PanelRaised)
    ) {
        Row(
            modifier = Modifier.padding(17.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(42.dp).clip(CircleShape)
                    .background(if (ready) Color(0x263ED6A5) else Color(0x33FFC66D)),
                contentAlignment = Alignment.Center
            ) {
                Text(if (ready) "✓" else "!", color = if (ready) Accent else Warning,
                    fontSize = 21.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(13.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(if (ready) "You're all set" else "Setup needs attention",
                    color = MainText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    if (ready) "Payment alerts are ready to run in the background."
                    else "Complete the steps below for reliable voice alerts.",
                    color = Muted, fontSize = 11.sp, lineHeight = 16.sp
                )
            }
            Surface(
                color = if (ready) Color(0x263ED6A5) else Color(0x33FFC66D),
                shape = CircleShape
            ) {
                Text(if (ready) "READY" else "SETUP",
                    color = if (ready) Accent else Warning, fontSize = 9.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
            }
        }
    }
}

@Composable
private fun SetupSection(
    status: ReliabilityStatus,
    onEnableNotifications: () -> Unit,
    onAllowBackground: () -> Unit,
    onTestHindi: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
        SectionHeading("SETUP & PREFERENCES", "Configure your device")
        SetupActionCard(
            number = "01",
            title = "Notification access",
            description = "Allow Payment Speaker to detect incoming PhonePe payment notifications.",
            state = if (ReliabilityIssue.NOTIFICATION_ACCESS_DISABLED in status.issues) "ACTION REQUIRED" else "ENABLED",
            complete = ReliabilityIssue.NOTIFICATION_ACCESS_DISABLED !in status.issues,
            buttonText = if (ReliabilityIssue.NOTIFICATION_ACCESS_DISABLED in status.issues) "Enable access" else "Manage access",
            onClick = onEnableNotifications
        )
        SetupActionCard(
            number = "02",
            title = "Background activity",
            description = "Exclude the app from battery optimization so alerts can work when the screen is off.",
            state = if (ReliabilityIssue.BATTERY_OPTIMISATION_ACTIVE in status.issues) "ACTION REQUIRED" else "OPTIMIZED",
            complete = ReliabilityIssue.BATTERY_OPTIMISATION_ACTIVE !in status.issues,
            buttonText = "Battery settings",
            onClick = onAllowBackground
        )
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Panel)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Hindi voice engine", color = MainText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text("Check that Hindi speech output is available on your phone.",
                        color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
                }
                OutlinedButton(
                    onClick = onTestHindi,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Accent),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Accent)
                ) {
                    Text("Test voice", fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun SetupActionCard(
    number: String,
    title: String,
    description: String,
    state: String,
    complete: Boolean,
    buttonText: String,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(number, color = AccentBlue, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                Spacer(Modifier.width(9.dp))
                Text(title, color = MainText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(Modifier.weight(1f))
                Text(if (complete) "✓ " + state else "• " + state,
                    color = if (complete) Accent else Warning, fontSize = 8.sp,
                    fontWeight = FontWeight.Bold)
            }
            Text(description, color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
            OutlinedButton(
                onClick = onClick,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentBlue),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF365777))
            ) {
                Text(buttonText, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun HowItWorksCard() {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
            SectionHeading("THE EXPERIENCE", "How it works")
            FlowStep("01", "Payment received", "PhonePe posts a payment notification.")
            FlowStep("02", "Securely detected", "The app checks the notification on your device.")
            FlowStep("03", "Spoken in Hindi", "Android text-to-speech announces the received amount.")
            Surface(color = Color(0x1A42D6C5), shape = RoundedCornerShape(12.dp)) {
                Text("Example  ·  “You have received 500 rupees.”",
                    color = Accent, fontSize = 11.sp, lineHeight = 17.sp,
                    modifier = Modifier.fillMaxWidth().padding(12.dp))
            }
        }
    }
}

@Composable
private fun FlowStep(number: String, title: String, description: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier.size(29.dp).clip(CircleShape)
                .background(Color(0x263F83B8)),
            contentAlignment = Alignment.Center
        ) {
            Text(number, color = AccentBlue, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(11.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = MainText, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            Text(description, color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
        }
    }
}

@Composable
private fun PrivacyCard() {
    Surface(
        color = Color(0xFF0D302F),
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF20504C))
    ) {
        Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("YOUR PRIVACY, BUILT IN", color = Accent, fontSize = 10.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text("Processed on your device. No account, server or internet connection is required for payment detection.",
                color = MainText, fontSize = 12.sp, lineHeight = 18.sp)
            Text("The app reads notification content only to identify payment alerts.",
                color = Color(0xFF9CC5BE), fontSize = 10.sp, lineHeight = 15.sp)
        }
    }
}

@Composable
private fun SectionHeading(eyebrow: String, title: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(eyebrow, color = AccentBlue, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
        Text(title, color = MainText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PreferencesSection() {
    val context = LocalContext.current
    val preferences = remember {
        context.getSharedPreferences("spoken_payments", android.content.Context.MODE_PRIVATE)
    }
    var announcementsEnabled by remember {
        mutableStateOf(preferences.getBoolean("announcements_enabled", true))
    }
    var speechRate by remember {
        mutableStateOf(preferences.getFloat("speech_rate", 0.92f).coerceIn(0.5f, 1.5f))
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SectionHeading("PERSONALIZE", "Alert preferences")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Voice announcements", color = MainText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text("Speak detected incoming PhonePe payments", color = Muted, fontSize = 10.sp)
                }
                Switch(
                    checked = announcementsEnabled,
                    onCheckedChange = { enabled ->
                        announcementsEnabled = enabled
                        preferences.edit().putBoolean("announcements_enabled", enabled).apply()
                    }
                )
            }
            androidx.compose.material3.HorizontalDivider(color = Color(0xFF29425B))
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Speech speed", color = MainText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Spacer(Modifier.weight(1f))
                    Text(String.format(Locale.US, "%.2fx", speechRate), color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = speechRate,
                    onValueChange = { rate ->
                        speechRate = rate
                        preferences.edit().putFloat("speech_rate", rate).apply()
                    },
                    valueRange = 0.5f..1.5f
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Slower", color = Muted, fontSize = 9.sp)
                    Text("Faster", color = Muted, fontSize = 9.sp)
                }
            }
            Text(
                "Changes are saved on this device and used by the payment notification listener.",
                color = Muted, fontSize = 10.sp, lineHeight = 15.sp
            )
        }
    }
}


@Composable
private fun ListenerDiagnosticsSection(diag: NotificationListenerDiagnostics.DiagSnapshot) {
    val timeLabel = if (diag.atMs == 0L) {
        "—"
    } else {
        java.text.SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()).format(java.util.Date(diag.atMs))
    }
    val outcomeColor = when (diag.outcome) {
        "spoke", "listener_connected" -> Accent
        else -> Warning
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionHeading("LISTENER DEBUG", "Last PhonePe notification handled")
            Text(
                "After a real payment, reopen this screen. If nothing appears, notification access is off or PhonePe is not using com.phonepe.app on this device.",
                color = Muted, fontSize = 10.sp, lineHeight = 15.sp
            )
            Text("Time: $timeLabel", color = MainText, fontSize = 11.sp)
            Text(
                "Outcome: ${diag.outcome ?: "none"}",
                color = outcomeColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (!diag.packageName.isNullOrBlank()) {
                Text("Package: ${diag.packageName}", color = Muted, fontSize = 10.sp)
            }
            if (!diag.rawText.isNullOrBlank()) {
                Text("Text captured:", color = Muted, fontSize = 10.sp)
                Text(diag.rawText, color = MainText, fontSize = 11.sp, lineHeight = 16.sp)
            }
            if (!diag.detail.isNullOrBlank()) {
                Text(diag.detail, color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
            }
        }
    }
}

@Composable
private fun TestNotificationsSection(onPostTestNotification: (String, String) -> Unit) {
    val context = LocalContext.current
    var amount by remember { mutableStateOf("500") }
    var lastSent by remember { mutableStateOf<String?>(null) }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionHeading("EMULATOR TESTING", "Test payment notifications")
            Text(
                "Post a dummy payment notification from this app. The notification listener will parse it and use the existing Hindi speech flow.",
                color = Muted, fontSize = 11.sp, lineHeight = 17.sp
            )
            OutlinedButton(
                onClick = {
                    onPostTestNotification("Payment received", "₹500 received")
                    lastSent = "₹500"
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Accent),
                border = androidx.compose.foundation.BorderStroke(1.dp, Accent)
            ) {
                Text("Send sample · ₹500")
            }
            OutlinedButton(
                onClick = {
                    onPostTestNotification("Payment received", "₹1,200 received")
                    lastSent = "₹1,200"
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentBlue),
                border = androidx.compose.foundation.BorderStroke(1.dp, AccentBlue)
            ) {
                Text("Send sample · ₹1,200")
            }
            androidx.compose.material3.OutlinedTextField(
                value = amount,
                onValueChange = { amount = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Amount in rupees") },
                singleLine = true
            )
            Button(
                onClick = {
                    val cleanAmount = amount.replace(",", "").toBigDecimalOrNull()
                    if (cleanAmount != null && cleanAmount > java.math.BigDecimal.ZERO) {
                        val displayAmount = cleanAmount.stripTrailingZeros().toPlainString()
                        onPostTestNotification("Payment received", "₹$displayAmount received")
                        lastSent = "₹$displayAmount"
                    } else {
                        lastSent = "Enter a valid amount."
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent)
            ) {
                Text("Trigger custom notification", color = Ink, fontWeight = FontWeight.Bold)
            }
            if (lastSent != null) {
                Text("Last test: $lastSent", color = Accent, fontSize = 11.sp)
            }
            Text(
                "Tip: enable Payment Speaker under Android Settings → Notification access. Test notifications are marked internally and will not be mistaken for real PhonePe app notifications.",
                color = Muted, fontSize = 10.sp, lineHeight = 15.sp
            )
        }
    }
}

@Composable
private fun Footer() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text("PAYMENT SPEAKER", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Text("Simple alerts. Clear awareness. More confidence.", color = Muted, fontSize = 9.sp)
    }
}
