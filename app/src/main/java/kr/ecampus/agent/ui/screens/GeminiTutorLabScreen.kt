package kr.ecampus.agent.ui.screens

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.ecampus.agent.data.ai.GeminiAppBridge
import kr.ecampus.agent.ui.PulseViewModel
import kr.ecampus.agent.ui.components.BentoGlassCard
import kr.ecampus.agent.ui.components.NeuralWaveformCanvas
import kr.ecampus.agent.ui.components.SwipeableFlashcard
import kr.ecampus.agent.ui.theme.PulseColors
import java.io.ByteArrayOutputStream

private enum class LabMode(val label: String) {
    TUTOR("Tutor"),
    AUDIO("Audio"),
    CARDS("Flashcards"),
    EXAM("War Room")
}

@Composable
fun GeminiTutorLabScreen(vm: PulseViewModel) {
    val ctx = LocalContext.current

    val messages by vm.tutorMessages.collectAsState()
    val loading by vm.tutorLoading.collectAsState()
    val audioScript by vm.audioOverviewScript.collectAsState()
    val isSpeaking by vm.isSpeakingAudio.collectAsState()
    val audioSpeed by vm.audioSpeed.collectAsState()
    val flashcards by vm.flashcards.collectAsState()
    val examPlan by vm.examWarRoom.collectAsState()
    val zenMode by vm.zenMode.collectAsState()
    val geminiApiConnected by vm.geminiApiConnected.collectAsState()
    val geminiVerified by vm.geminiVerified.collectAsState()
    val geminiModel by vm.geminiModel.collectAsState()

    var mode by remember { mutableStateOf(LabMode.TUTOR) }
    var promptInput by remember { mutableStateOf("") }

    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                promptInput = spoken
                vm.askTutor(spoken)
            }
        }
    }

    // Camera quick-capture for Korean whiteboard / handout vision analysis
    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bmp: Bitmap? ->
        if (bmp != null) {
            val baos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 82, baos)
            vm.analyzeImageWithGemini(baos.toByteArray(), promptInput)
            promptInput = ""
        }
    }

    // Gallery screenshot picker (e.g., Coursemos notice screenshot -> Gemini Vision OR direct Gemini Pro app!)
    val imagePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            if (geminiApiConnected) {
                val bytes = runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
                if (bytes != null) {
                    vm.analyzeImageWithGemini(bytes, promptInput)
                    promptInput = ""
                }
            } else {
                val msg = GeminiAppBridge.launchGeminiWithPrompt(
                    ctx = ctx,
                    prompt = vm.buildGeminiShareText(promptInput.ifBlank { "Translate this Korean screenshot and extract exact deadlines & micro-steps." }),
                    imageUri = uri
                )
                vm.showBanner(msg)
            }
        }
    }

    val now = System.currentTimeMillis()
    val dueCards = flashcards.filter { it.nextReviewEpochMs <= now + 60_000L }
    val activeCard = dueCards.firstOrNull() ?: flashcards.firstOrNull()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 48.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Connect My Gemini pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Gemini Study Lab", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        text = when {
                            geminiVerified -> "Connected Live · $geminiModel"
                            geminiApiConnected -> "API Key Saved · Tap Connect to verify"
                            else -> "Direct Gemini App & Web Bridge Ready"
                        },
                        color = if (geminiVerified) PulseColors.SuccessMint else PulseColors.AccentCalmCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Button(
                    onClick = { vm.setShowGeminiConnect(true) },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PulseColors.AccentHyperViolet),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (geminiVerified) "✦ Live" else "✦ Connect",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        // Reactive Multi-Layer Neural Waveform + Direct Gemini Pro Shortcuts
        item {
            BentoGlassCard(
                accentGlow = if (loading || isSpeaking) PulseColors.AccentCalmCyan else PulseColors.AccentHyperViolet,
                padding = 12.dp
            ) {
                NeuralWaveformCanvas(
                    active = loading || isSpeaking,
                    zenReducedMotion = zenMode
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(PulseColors.AccentFocusIndigo.copy(alpha = 0.24f))
                            .border(1.dp, PulseColors.AccentFocusIndigo.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                            .clickable {
                                val msg = GeminiAppBridge.launchGeminiWithPrompt(
                                    ctx,
                                    vm.buildGeminiShareText(promptInput.takeIf { it.isNotBlank() })
                                )
                                vm.showBanner(msg)
                            }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Open Gemini App ↗", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(PulseColors.AccentCalmCyan.copy(alpha = 0.16f))
                            .border(1.dp, PulseColors.AccentCalmCyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            .clickable { vm.setShowGeminiWeb(true) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("In-App Gemini Web", color = PulseColors.AccentCalmCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier
                            .weight(0.95f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(PulseColors.SuccessMint.copy(alpha = 0.16f))
                            .border(1.dp, PulseColors.SuccessMint.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            .clickable {
                                vm.importGeminiReplySteps(GeminiAppBridge.readClipboard(ctx))
                            }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Import Reply", color = PulseColors.SuccessMint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Mode switcher
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LabMode.entries.forEach { m ->
                    val selected = m == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) PulseColors.AccentHyperViolet.copy(alpha = 0.28f) else PulseColors.SurfaceBento)
                            .border(
                                1.dp,
                                if (selected) PulseColors.AccentHyperViolet else PulseColors.GlassStroke,
                                RoundedCornerShape(14.dp)
                            )
                            .clickable { mode = m }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = m.label,
                            color = if (selected) Color.White else PulseColors.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        when (mode) {
            LabMode.TUTOR -> {
                item {
                    BentoGlassCard(accentGlow = PulseColors.AccentHyperViolet, padding = 14.dp) {
                        Text(
                            "MULTIMODAL SOCRATIC TUTOR · VOICE · VISION · TRANSLATOR",
                            color = PulseColors.AccentHyperViolet,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.9.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = promptInput,
                            onValueChange = { promptInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Paste Korean 공지사항, ask a question, or snap a slide…", fontSize = 13.sp) },
                            maxLines = 4
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = {
                                    if (promptInput.isNotBlank()) {
                                        vm.askTutor(promptInput)
                                        promptInput = ""
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                enabled = !loading,
                                colors = ButtonDefaults.buttonColors(containerColor = PulseColors.AccentHyperViolet)
                            ) {
                                Text(if (loading) "Thinking…" else "Ask Gemini", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to Sejong Pulse Gemini…")
                                    }
                                    runCatching { voiceLauncher.launch(intent) }
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp)
                            ) {
                                Icon(Icons.Rounded.Mic, contentDescription = "Voice", tint = PulseColors.AccentCalmCyan, modifier = Modifier.size(18.dp))
                            }
                            OutlinedButton(
                                onClick = { runCatching { cameraLauncher.launch(null) } },
                                contentPadding = PaddingValues(horizontal = 10.dp)
                            ) {
                                Icon(Icons.Rounded.CameraAlt, contentDescription = "Scan Whiteboard", tint = PulseColors.UrgencyAmber, modifier = Modifier.size(18.dp))
                            }
                            OutlinedButton(
                                onClick = { runCatching { imagePickerLauncher.launch("image/*") } },
                                contentPadding = PaddingValues(horizontal = 10.dp)
                            ) {
                                Icon(Icons.Rounded.Image, contentDescription = "Pick Screenshot", tint = PulseColors.SuccessMint, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                items(messages.reversed(), key = { it.id }) { msg ->
                    BentoGlassCard(
                        accentGlow = if (msg.isUser) PulseColors.AccentCalmCyan else null,
                        padding = 14.dp
                    ) {
                        Text(
                            text = if (msg.isUser) "YOU" else "SEJONG PULSE · GEMINI",
                            color = if (msg.isUser) PulseColors.AccentCalmCyan else PulseColors.AccentHyperViolet,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(msg.text, color = PulseColors.TextPrimary, fontSize = 13.sp, lineHeight = 19.sp)
                    }
                }
            }

            LabMode.AUDIO -> {
                item {
                    BentoGlassCard(accentGlow = PulseColors.AccentCalmCyan, padding = 18.dp) {
                        Text(
                            "AUDIO OVERVIEW PLAYER (NOTEBOOKLM-STYLE)",
                            color = PulseColors.AccentCalmCyan,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Listen to a calm conversational overview of your Sejong deadlines, VODs, and notices while commuting to campus.",
                            color = PulseColors.TextSecondary,
                            fontSize = 13.sp
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { vm.toggleAudioOverviewPlayback() },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = PulseColors.AccentCalmCyan)
                            ) {
                                Icon(
                                    if (isSpeaking) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = PulseColors.CanvasOled
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isSpeaking) "Stop Audio" else "Play Overview",
                                    color = PulseColors.CanvasOled,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            OutlinedButton(onClick = { vm.cycleAudioSpeed() }) {
                                Text("${audioSpeed}x", color = PulseColors.TextPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = { vm.generateAndPlayAudioOverview() }) {
                            Text("Regenerate Fresh Script", color = PulseColors.AccentCalmCyan, fontSize = 12.sp)
                        }
                        audioScript?.let { script ->
                            Spacer(Modifier.height(10.dp))
                            Text(script, color = PulseColors.TextPrimary, fontSize = 13.sp, lineHeight = 20.sp)
                        }
                    }
                }
            }

            LabMode.CARDS -> {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "FSRS Swipe Deck · ${dueCards.size} due (${flashcards.size} total)",
                            color = PulseColors.TextSecondary,
                            fontSize = 12.sp
                        )
                        TextButton(onClick = { vm.generateFlashcards() }) {
                            Text("+ Generate Cards", color = PulseColors.AccentCalmCyan, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (activeCard == null) {
                    item {
                        BentoGlassCard {
                            Text("No flashcards yet. Tap '+ Generate Cards' above!", color = PulseColors.TextSecondary)
                        }
                    }
                } else {
                    item {
                        SwipeableFlashcard(
                            card = activeCard,
                            onReview = { rating -> vm.reviewFlashcard(activeCard, rating) }
                        )
                    }
                }
            }

            LabMode.EXAM -> {
                item {
                    BentoGlassCard(accentGlow = PulseColors.UrgencyCoral, padding = 18.dp) {
                        Text(
                            "EXAM WAR ROOM (중간고사 / 기말고사)",
                            color = PulseColors.UrgencyCoral,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Generates an ADHD-safe multi-day countdown roadmap grouping your Sejong courses, VOD catch-up, and active-recall sprints.",
                            color = PulseColors.TextSecondary,
                            fontSize = 13.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = { vm.buildExamWarRoom() },
                            enabled = !loading,
                            colors = ButtonDefaults.buttonColors(containerColor = PulseColors.UrgencyCoral)
                        ) {
                            Text(if (loading) "Building Roadmap…" else "Build Exam War Room", color = PulseColors.CanvasOled, fontWeight = FontWeight.ExtraBold)
                        }
                        examPlan?.let { plan ->
                            Spacer(Modifier.height(14.dp))
                            Text(plan, color = PulseColors.TextPrimary, fontSize = 13.sp, lineHeight = 20.sp)
                        }
                    }
                }
            }
        }
    }
}
