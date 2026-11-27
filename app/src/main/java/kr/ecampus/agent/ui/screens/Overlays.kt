package kr.ecampus.agent.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kr.ecampus.agent.ui.PulseViewModel
import kr.ecampus.agent.ui.components.BentoGlassCard
import kr.ecampus.agent.ui.theme.PulseColors

/**
 * Mode A: In-App Sejong WebView Cookie Bridge.
 * Lets the student sign into https://ecampus.sejong.ac.kr/login.php naturally (SSO/2FA safe),
 * auto-dismisses Coursemos popups, extracts MoodleSession cookies cleanly, and stores them encrypted.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SejongWebViewLoginDialog(
    onCookiesCaptured: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var statusText by remember { mutableStateOf("Sign in to Sejong eCampus — cookies capture automatically on Dashboard.") }
    var currentUrl by remember { mutableStateOf("https://ecampus.sejong.ac.kr/login.php") }

    fun captureNow(): Boolean {
        val cm = CookieManager.getInstance()
        val cookies = cm.getCookie("https://ecampus.sejong.ac.kr").orEmpty()
        if (cookies.isNotBlank()) {
            onCookiesCaptured(cookies)
            return true
        }
        return false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(PulseColors.CanvasOled)
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PulseColors.SurfaceBento)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Sejong WebView Cookie Bridge", color = PulseColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(statusText, color = PulseColors.AccentCalmCyan, fontSize = 11.sp, maxLines = 2)
                }
                TextButton(onClick = { captureNow() }) {
                    Text("Done", color = PulseColors.SuccessMint, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = PulseColors.TextPrimary)
                }
            }

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    WebView(context).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false

                            override fun onPageFinished(view: WebView?, url: String?) {
                                val u = url.orEmpty()
                                currentUrl = u
                                // Dismiss Coursemos popup overlays cleanly
                                view?.evaluateJavascript(
                                    """
                                    document.querySelectorAll('.ui-dialog-titlebar-close, button.close, .modal_close').forEach(e => e.click());
                                    """.trimIndent(),
                                    null
                                )
                                val cookies = CookieManager.getInstance().getCookie("https://ecampus.sejong.ac.kr").orEmpty()
                                if (u.contains("ecampus.sejong.ac.kr") &&
                                    !u.contains("login.php", true) &&
                                    cookies.contains("MoodleSession", true)
                                ) {
                                    statusText = "Session captured! Closing…"
                                    onCookiesCaptured(cookies)
                                }
                            }
                        }
                        loadUrl("https://ecampus.sejong.ac.kr/login.php")
                    }
                }
            )
        }
    }
}

@Composable
fun SettingsSheetDialog(vm: PulseViewModel, onDismiss: () -> Unit) {
    var studentId by remember { mutableStateOf(vm.prefs.studentId) }
    var studentPw by remember { mutableStateOf(vm.prefs.studentPw) }
    var geminiKey by remember { mutableStateOf(vm.prefs.geminiApiKey) }
    var telegramEnabled by remember { mutableStateOf(vm.prefs.telegramEnabled) }
    var telegramToken by remember { mutableStateOf(vm.prefs.telegramBotToken) }
    var telegramChatId by remember { mutableStateOf(vm.prefs.telegramChatId) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(PulseColors.CanvasOled.copy(alpha = 0.94f))
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Sejong Pulse Settings", style = MaterialTheme.typography.headlineMedium)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = PulseColors.TextPrimary)
                    }
                }

                // Mode A: Cookie Bridge
                BentoGlassCard(accentGlow = PulseColors.AccentCalmCyan) {
                    Text("MODE A · IN-APP SEJONG WEBVIEW (RECOMMENDED)", color = PulseColors.AccentCalmCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (vm.prefs.hasWebViewSession()) "Encrypted MoodleSession cookie is active." else "Sign in once inside our secure WebView. Works even with Sejong SSO.",
                        color = PulseColors.TextSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            onDismiss()
                            vm.setShowWebViewLogin(true)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = PulseColors.AccentFocusIndigo)
                    ) {
                        Text("Open Sejong WebView Login", fontWeight = FontWeight.Bold)
                    }
                }

                // Mode B: Encrypted ID/PW Fallback
                BentoGlassCard {
                    Text("MODE B · ENCRYPTED CREDENTIALS (AUTO-RECOVERY)", color = PulseColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = studentId,
                        onValueChange = { studentId = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Sejong Student ID (학번)") },
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = studentPw,
                        onValueChange = { studentPw = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("eCampus Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("Stored exclusively in Android Keystore EncryptedSharedPreferences. Never sent to Gemini.", color = PulseColors.TextMuted, fontSize = 11.sp)
                }

                // Optional Gemini API Key
                BentoGlassCard {
                    Text("GEMINI AI ENGINE (OPTIONAL API KEY)", color = PulseColors.AccentHyperViolet, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Leave blank to use the free built-in ADHD engine + 1-Tap Share to your Gemini Pro app. Or add an API key for in-app Gemini 2.5 Flash & Pro.",
                        color = PulseColors.TextSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = geminiKey,
                        onValueChange = { geminiKey = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Gemini API Key (Optional)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                }

                // Optional Telegram Mirror
                BentoGlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("TELEGRAM ALERT MIRROR", color = PulseColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("Mirror SHA-256 diff alerts to Telegram", color = PulseColors.TextPrimary, fontSize = 13.sp)
                        }
                        Switch(checked = telegramEnabled, onCheckedChange = { telegramEnabled = it })
                    }
                    if (telegramEnabled) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = telegramToken,
                            onValueChange = { telegramToken = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Telegram Bot Token") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = telegramChatId,
                            onValueChange = { telegramChatId = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Telegram Chat ID") },
                            singleLine = true
                        )
                    }
                }

                Button(
                    onClick = {
                        vm.saveSettings(
                            studentId = studentId,
                            studentPw = studentPw,
                            geminiApiKey = geminiKey,
                            telegramEnabled = telegramEnabled,
                            telegramToken = telegramToken,
                            telegramChatId = telegramChatId
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PulseColors.SuccessMint)
                ) {
                    Text("Save & Enable 45m Background Sync", color = PulseColors.CanvasOled, fontWeight = FontWeight.ExtraBold)
                }

                OutlinedButton(
                    onClick = { vm.loadDemoSemester() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Load Demo Sejong Semester (Sample Data)", color = PulseColors.AccentCalmCyan)
                }
            }
        }
    }
}

@Composable
fun BrainDumpDialog(vm: PulseViewModel, onDismiss: () -> Unit) {
    val dumps by vm.brainDumps.collectAsState()
    var input by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        BentoGlassCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 26.dp,
            accentGlow = PulseColors.AccentHyperViolet,
            padding = 18.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Distraction Parking Lot", color = PulseColors.TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = PulseColors.TextSecondary)
                }
            }
            Text(
                "Drop random intrusive thoughts here in 3 words so you can stay locked in.",
                color = PulseColors.TextSecondary,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("e.g., Buy coffee beans / email prof…") },
                singleLine = true
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    if (input.isNotBlank()) {
                        vm.addBrainDump(input)
                        input = ""
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = PulseColors.AccentHyperViolet)
            ) {
                Text("Park Thought", fontWeight = FontWeight.Bold)
            }

            if (dumps.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                LazyColumn(
                    modifier = Modifier.heightIn(max = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(dumps, key = { it.id }) { d ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(PulseColors.CanvasOled.copy(alpha = 0.6f))
                                .border(1.dp, PulseColors.GlassStroke, RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = d.rawText,
                                color = PulseColors.TextPrimary,
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (!d.processedByGemini) {
                                TextButton(onClick = { vm.convertBrainDumpToTask(d) }) {
                                    Text("+Task", color = PulseColors.AccentCalmCyan, fontSize = 11.sp)
                                }
                            }
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Delete",
                                tint = PulseColors.TextMuted,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { vm.deleteBrainDump(d.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}
