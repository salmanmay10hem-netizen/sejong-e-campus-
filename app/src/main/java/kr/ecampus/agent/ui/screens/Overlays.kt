package kr.ecampus.agent.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kr.ecampus.agent.data.ai.GeminiAppBridge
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

    fun captureNow(): Boolean {
        val cookies = CookieManager.getInstance().getCookie("https://ecampus.sejong.ac.kr").orEmpty()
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
                                view?.evaluateJavascript(
                                    "document.querySelectorAll('.ui-dialog-titlebar-close, button.close, .modal_close').forEach(e => e.click());",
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

/**
 * Unified "Connect My Gemini" Hub:
 * 1) Live API connection (Gemini 2.5 Flash / 2.5 Pro) with 1-tap AI Studio key portal & Live Ping Tester
 * 2) Direct Google Gemini App (Google AI Pro) launcher + In-App Gemini Web + Clipboard Reply Importer
 */
@Composable
fun ConnectGeminiDialog(vm: PulseViewModel, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val testStatus by vm.geminiTestStatus.collectAsState()
    val testing by vm.geminiTesting.collectAsState()
    val verified by vm.geminiVerified.collectAsState()

    var apiKey by remember { mutableStateOf(vm.prefs.geminiApiKey) }
    var selectedModel by remember { mutableStateOf(vm.prefs.geminiPreferredModel) }
    val geminiInstalled = remember { GeminiAppBridge.isGeminiAppInstalled(ctx) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(PulseColors.CanvasOled.copy(alpha = 0.96f))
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
                    Column {
                        Text("Connect My Gemini", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            text = if (verified) "Live API Verified · $selectedModel" else "Choose Direct API, Gemini Pro App, or Gemini Web",
                            color = if (verified) PulseColors.SuccessMint else PulseColors.AccentCalmCyan,
                            fontSize = 12.sp
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = PulseColors.TextPrimary)
                    }
                }

                // Option 1: Direct In-App Gemini API (Real-time briefings, Vision camera, Multi-turn Tutor)
                BentoGlassCard(accentGlow = PulseColors.AccentHyperViolet) {
                    Text(
                        "OPTION 1 · LIVE IN-APP GEMINI API (BEST EXPERIENCE)",
                        color = PulseColors.AccentHyperViolet,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Powers live Daily Briefings, Whiteboard Vision Camera, 5-Min Micro-Sparks, Flashcard Generator, and Multi-Turn Tutor directly inside Sejong Pulse. Free tier available via Google AI Studio.",
                        color = PulseColors.TextSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = { GeminiAppBridge.openAiStudioKeyPage(ctx) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = null, tint = PulseColors.AccentCalmCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Get Free Gemini API Key (Google AI Studio) ↗", color = PulseColors.AccentCalmCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Paste Gemini API Key (AIza…)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )

                    Spacer(Modifier.height(10.dp))
                    Text("Preferred Model", color = PulseColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("gemini-2.5-flash" to "2.5 Flash (Fast)", "gemini-2.5-pro" to "2.5 Pro (Deep)").forEach { (id, label) ->
                            val active = selectedModel == id
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (active) PulseColors.AccentHyperViolet.copy(alpha = 0.28f) else PulseColors.CanvasOled)
                                    .border(1.dp, if (active) PulseColors.AccentHyperViolet else PulseColors.GlassStroke, RoundedCornerShape(12.dp))
                                    .clickable { selectedModel = id }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(label, color = if (active) Color.White else PulseColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { vm.saveAndTestGeminiConnection(apiKey, selectedModel) },
                        enabled = !testing,
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PulseColors.SuccessMint)
                    ) {
                        Text(
                            text = if (testing) "Testing Gemini Connection…" else "Save & Test Live Connection",
                            color = PulseColors.CanvasOled,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    testStatus?.let { st ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = st,
                            color = if (st.startsWith("✅")) PulseColors.SuccessMint else PulseColors.UrgencyAmber,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Option 2: Direct Google Gemini App (Google AI Pro subscription — ZERO API key!)
                BentoGlassCard(accentGlow = PulseColors.AccentCalmCyan) {
                    Text(
                        "OPTION 2 · YOUR GOOGLE GEMINI PRO APP / WEB (NO API KEY)",
                        color = PulseColors.AccentCalmCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (geminiInstalled) {
                            "Google Gemini app detected on your phone! Send your live Sejong eCampus briefing straight into Gemini in 1 tap, then copy Gemini's checklist back here."
                        } else {
                            "Use your Google AI Pro account inside our built-in Gemini Web workspace with 1-tap Sejong context copy & checklist import."
                        },
                        color = PulseColors.TextSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val msg = GeminiAppBridge.launchGeminiWithPrompt(ctx, vm.buildGeminiShareText())
                                vm.showBanner(msg)
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = PulseColors.AccentFocusIndigo)
                        ) {
                            Text(if (geminiInstalled) "Open Gemini App" else "Share to Gemini", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                vm.setShowGeminiWeb(true)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("In-App Gemini Web", fontSize = 12.sp, color = PulseColors.AccentCalmCyan)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            val clip = GeminiAppBridge.readClipboard(ctx)
                            vm.importGeminiReplySteps(clip)
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.ContentPasteGo, contentDescription = null, tint = PulseColors.SuccessMint, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import Copied Gemini Reply into Micro-Sparks", color = PulseColors.SuccessMint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * In-App Gemini Web Workspace (https://gemini.google.com/app) signed into the user's Google account,
 * with floating 1-tap "Copy Sejong Context" and "Import Reply" toolbar!
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GeminiWebWorkspaceDialog(vm: PulseViewModel, onDismiss: () -> Unit) {
    val ctx = LocalContext.current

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
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("My Gemini", color = PulseColors.TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = {
                        GeminiAppBridge.copyToClipboard(ctx, "Sejong Pulse Context", vm.buildGeminiShareText())
                        vm.showBanner("Sejong context copied — paste into Gemini below!")
                    }
                ) {
                    Text("📋 Copy Context", color = PulseColors.AccentCalmCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                TextButton(
                    onClick = {
                        val clip = GeminiAppBridge.readClipboard(ctx)
                        vm.importGeminiReplySteps(clip)
                        onDismiss()
                    }
                ) {
                    Text("✨ Import Reply", color = PulseColors.SuccessMint, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
                        settings.userAgentString = "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webViewClient = WebViewClient()
                        loadUrl("https://gemini.google.com/app")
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

                // Gemini Quick Hub Entry
                BentoGlassCard(accentGlow = PulseColors.AccentHyperViolet) {
                    Text("GEMINI CONNECTION HUB", color = PulseColors.AccentHyperViolet, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (vm.prefs.geminiVerified) "Connected & verified (${vm.prefs.geminiPreferredModel})" else "Configure live Gemini API, direct Gemini Pro App, or In-App Gemini Web.",
                        color = PulseColors.TextSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            onDismiss()
                            vm.setShowGeminiConnect(true)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = PulseColors.AccentHyperViolet)
                    ) {
                        Text("Open Connect My Gemini Hub", fontWeight = FontWeight.Bold)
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

    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                vm.addBrainDump(spoken)
            }
        }
    }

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
                "Drop intrusive thoughts via text or 1-tap voice so you stay locked in.",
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (input.isNotBlank()) {
                            vm.addBrainDump(input)
                            input = ""
                        }
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = PulseColors.AccentHyperViolet)
                ) {
                    Text("Park Thought", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your quick brain-dump thought…")
                        }
                        runCatching { voiceLauncher.launch(intent) }
                    }
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = "Voice Brain Dump", tint = PulseColors.AccentCalmCyan, modifier = Modifier.size(18.dp))
                }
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

@Composable
fun QuickAddTaskDialog(vm: PulseViewModel, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf("") }
    var course by remember { mutableStateOf("") }
    var hoursAhead by remember { mutableIntStateOf(24) }

    Dialog(onDismissRequest = onDismiss) {
        BentoGlassCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 26.dp,
            accentGlow = PulseColors.AccentCalmCyan,
            padding = 18.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Quick-Add Task / Exam", color = PulseColors.TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = PulseColors.TextSecondary)
                }
            }
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Task or Exam Title") },
                singleLine = true
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = course,
                onValueChange = { course = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Course (Optional)") },
                singleLine = true
            )
            Spacer(Modifier.height(10.dp))
            Text("Due In", color = PulseColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(6 to "6h", 24 to "1d", 72 to "3d", 168 to "1w").forEach { (h, label) ->
                    val sel = hoursAhead == h
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) PulseColors.AccentCalmCyan.copy(alpha = 0.25f) else PulseColors.CanvasOled)
                            .border(1.dp, if (sel) PulseColors.AccentCalmCyan else PulseColors.GlassStroke, RoundedCornerShape(10.dp))
                            .clickable { hoursAhead = h }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (sel) Color.White else PulseColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = { vm.quickAddTask(title, course, hoursAhead, 25) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = PulseColors.AccentCalmCyan)
            ) {
                Text("Add & Auto-Break into Micro-Sparks", color = PulseColors.CanvasOled, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}
