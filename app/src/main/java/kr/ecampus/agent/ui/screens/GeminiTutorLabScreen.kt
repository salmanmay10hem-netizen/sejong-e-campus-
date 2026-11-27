package kr.ecampus.agent.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.ecampus.agent.data.ai.FsrsRating
import kr.ecampus.agent.ui.PulseViewModel
import kr.ecampus.agent.ui.components.BentoGlassCard
import kr.ecampus.agent.ui.theme.PulseColors

private enum class LabMode(val label: String) {
    TUTOR("Tutor"),
    AUDIO("Audio"),
    CARDS("Flashcards"),
    EXAM("War Room")
}

@Composable
fun GeminiTutorLabScreen(vm: PulseViewModel) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val messages by vm.tutorMessages.collectAsState()
    val loading by vm.tutorLoading.collectAsState()
    val audioScript by vm.audioOverviewScript.collectAsState()
    val isSpeaking by vm.isSpeakingAudio.collectAsState()
    val audioSpeed by vm.audioSpeed.collectAsState()
    val flashcards by vm.flashcards.collectAsState()
    val examPlan by vm.examWarRoom.collectAsState()

    var mode by remember { mutableStateOf(LabMode.TUTOR) }
    var promptInput by remember { mutableStateOf("") }
    var revealAnswer by remember { mutableStateOf(false) }
    var showEli5 by remember { mutableStateOf(false) }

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

    fun shareToGeminiApp(extra: String? = null) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, vm.buildGeminiShareText(extra))
            putExtra(Intent.EXTRA_TITLE, "Sejong Pulse → Gemini")
        }
        ctx.startActivity(Intent.createChooser(send, "Open in Gemini App"))
    }

    val now = System.currentTimeMillis()
    val dueCards = flashcards.filter { it.nextReviewEpochMs <= now + 60_000L }
    val activeCard = dueCards.firstOrNull() ?: flashcards.firstOrNull()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 48.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Gemini Study Lab", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        text = if (vm.prefs.hasGeminiKey()) "Gemini 2.5 Flash & Pro API Connected" else "Offline Engine + 1-Tap Gemini App Share",
                        color = PulseColors.AccentCalmCyan,
                        fontSize = 12.sp
                    )
                }
                OutlinedButton(
                    onClick = { shareToGeminiApp(promptInput.takeIf { it.isNotBlank() }) },
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("Gemini App ↗", color = PulseColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
                            "SOCRATIC TUTOR & KOREAN NOTICE TRANSLATOR",
                            color = PulseColors.AccentHyperViolet,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = promptInput,
                            onValueChange = { promptInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Paste Korean 공지사항 or ask a study question…", fontSize = 13.sp) },
                            maxLines = 4
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                Text(if (loading) "Thinking…" else "Ask Tutor", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask Sejong Pulse or dictate brain-dump…")
                                    }
                                    runCatching { voiceLauncher.launch(intent) }
                                }
                            ) {
                                Icon(Icons.Rounded.Mic, contentDescription = "Voice", tint = PulseColors.AccentCalmCyan, modifier = Modifier.size(18.dp))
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
                            text = if (msg.isUser) "YOU" else "SEJONG PULSE TUTOR",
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
                            text = "FSRS Deck · ${dueCards.size} due now (${flashcards.size} total)",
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
                        BentoGlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { revealAnswer = !revealAnswer },
                            cornerRadius = 28.dp,
                            accentGlow = PulseColors.AccentFocusIndigo,
                            padding = 20.dp
                        ) {
                            Text(
                                text = activeCard.courseName.uppercase(),
                                color = PulseColors.AccentCalmCyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = activeCard.frontPrompt,
                                color = PulseColors.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 24.sp
                            )
                            Spacer(Modifier.height(14.dp))
                            if (!revealAnswer) {
                                Text("Tap card to reveal answer", color = PulseColors.TextMuted, fontSize = 12.sp)
                            } else {
                                HorizontalDivider(color = PulseColors.GlassStroke)
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = activeCard.backAnswer,
                                    color = PulseColors.SuccessMint,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp
                                )
                            }

                            AnimatedVisibility(showEli5) {
                                Column(
                                    modifier = Modifier
                                        .padding(top = 12.dp)
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(PulseColors.CanvasOled.copy(alpha = 0.6f))
                                        .padding(12.dp)
                                ) {
                                    Text("ELI5 HINT", color = PulseColors.UrgencyAmber, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(4.dp))
                                    Text(activeCard.eli5Hint, color = PulseColors.TextPrimary, fontSize = 13.sp)
                                }
                            }

                            Spacer(Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        vm.reviewFlashcard(activeCard, FsrsRating.AGAIN)
                                        revealAnswer = false; showEli5 = false
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Review Soon", color = PulseColors.UrgencyCoral, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { showEli5 = !showEli5 },
                                    modifier = Modifier.weight(0.8f)
                                ) {
                                    Text("ELI5", color = PulseColors.UrgencyAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        vm.reviewFlashcard(activeCard, FsrsRating.GOOD)
                                        revealAnswer = false; showEli5 = false
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = PulseColors.SuccessMint)
                                ) {
                                    Text("Got It ✓", color = PulseColors.CanvasOled, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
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
