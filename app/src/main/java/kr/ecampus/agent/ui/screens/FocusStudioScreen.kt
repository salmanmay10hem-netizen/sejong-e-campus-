package kr.ecampus.agent.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.ecampus.agent.data.ai.SoundscapeMode
import kr.ecampus.agent.ui.PulseViewModel
import kr.ecampus.agent.ui.components.BentoGlassCard
import kr.ecampus.agent.ui.components.LiquidTimerRing
import kr.ecampus.agent.ui.theme.PulseColors

@Composable
fun FocusStudioScreen(vm: PulseViewModel) {
    val haptic = LocalHapticFeedback.current
    val focus by vm.focusState.collectAsState()
    val energy by vm.energyLevel.collectAsState()
    val zenMode by vm.zenMode.collectAsState()
    val assignments by vm.assignments.collectAsState()

    val accent = PulseColors.forEnergy(energy)
    val linkedAssignment = assignments.firstOrNull { it.id == focus.linkedAssignmentId }
        ?: assignments.firstOrNull { it.submissionStatus == "NOT_SUBMITTED" }
    val steps = linkedAssignment?.let { vm.parseMicroSteps(it.microStepsJson) } ?: emptyList()
    val currentStep = steps.firstOrNull { !it.done }
    val completedStepsCount = steps.count { it.done }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 48.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header + Body-Double Kickoff + Distraction Parking Lot chip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Focus Studio", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        text = focus.courseName,
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // AI Body-Double spoken kickoff
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(PulseColors.SurfaceBento)
                            .border(1.dp, PulseColors.GlassStroke, RoundedCornerShape(999.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.speakBodyDoubleKickoff()
                            }
                            .padding(horizontal = 11.dp, vertical = 7.dp)
                    ) {
                        Text("🎙 Kickoff", color = PulseColors.AccentCalmCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    // Floating distraction parking lot trigger
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(PulseColors.AccentHyperViolet.copy(alpha = 0.2f))
                            .border(1.dp, PulseColors.AccentHyperViolet, RoundedCornerShape(999.dp))
                            .clickable { vm.setShowBrainDump(true) }
                            .padding(horizontal = 11.dp, vertical = 7.dp)
                    ) {
                        Text("💭 Park Thought", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Adaptive Sprint Presets: Micro (10m), Classic (25m), Flow (45m)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(10 to "Micro 10m", 25 to "Classic 25m", 45 to "Flow 45m").forEach { (mins, label) ->
                    val selected = focus.totalSeconds == mins * 60
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) accent.copy(alpha = 0.24f) else PulseColors.SurfaceBento)
                            .border(
                                1.dp,
                                if (selected) accent else PulseColors.GlassStroke,
                                RoundedCornerShape(14.dp)
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.setFocusPresetMinutes(mins)
                            }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (selected) Color.White else PulseColors.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Full-Screen OLED Liquid Timer Ring
        item {
            LiquidTimerRing(
                remainingSeconds = focus.remainingSeconds,
                totalSeconds = focus.totalSeconds,
                isRunning = focus.isRunning,
                accentColor = if (focus.completedJustNow) PulseColors.SuccessMint else accent,
                zenReducedMotion = zenMode,
                subtitle = when {
                    focus.completedJustNow -> "Sprint Complete · +50 XP"
                    focus.isRunning -> "In Flow · Tap below to pause"
                    else -> "Ready · Zero-guilt start"
                }
            )
        }

        // Primary Timer Controls OR End-of-Sprint Dopamine Check-in
        item {
            if (focus.completedJustNow) {
                BentoGlassCard(accentGlow = PulseColors.SuccessMint) {
                    Text(
                        "✨ SPRINT COMPLETE (+50 XP)",
                        color = PulseColors.SuccessMint,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "You built real momentum. Ride the wave or lock in a guilt-free break?",
                        color = PulseColors.TextPrimary,
                        fontSize = 14.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { vm.extendHyperfocusTenMinutes() },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = PulseColors.AccentHyperViolet)
                        ) {
                            Text("Keep Going +10m", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { vm.setFocusPresetMinutes(5) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("5m Break", fontSize = 12.sp, color = PulseColors.SuccessMint)
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            vm.toggleFocusTimer()
                        },
                        modifier = Modifier
                            .weight(1.4f)
                            .height(50.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accent)
                    ) {
                        Icon(
                            if (focus.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = PulseColors.CanvasOled
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (focus.isRunning) "Pause" else "Start Sprint",
                            color = PulseColors.CanvasOled,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                    }
                    OutlinedButton(
                        onClick = { vm.extendHyperfocusTenMinutes() },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text("+10m Flow", color = PulseColors.TextPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Pinned Single Micro-Step Card (shows ONLY the current step to avoid overwhelm!)
        item {
            BentoGlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentGlow = PulseColors.AccentCalmCyan
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "PINNED MICRO-STEP",
                        color = PulseColors.AccentCalmCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    )
                    if (steps.isNotEmpty()) {
                        Text(
                            text = "$completedStepsCount / ${steps.size} done",
                            color = PulseColors.TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = focus.taskTitle,
                    color = PulseColors.TextSecondary,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))

                if (linkedAssignment != null && currentStep != null) {
                    Text(
                        text = currentStep.text,
                        color = PulseColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Estimated ~${currentStep.minutes} min",
                        color = PulseColors.TextMuted,
                        fontSize = 11.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                vm.toggleMicroStep(linkedAssignment, currentStep.id)
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PulseColors.SuccessMint)
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = PulseColors.CanvasOled, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Done (+15 XP)", color = PulseColors.CanvasOled, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { vm.decomposeAssignment(linkedAssignment, ultraTiny = true) },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Smaller", color = PulseColors.AccentCalmCyan, fontSize = 12.sp)
                        }
                    }
                } else {
                    Text(
                        text = "All micro-steps cleared! Pick any assignment in Courses or enjoy your momentum.",
                        color = PulseColors.SuccessMint,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Native Procedural Soundscape Mixer Pill
        item {
            BentoGlassCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
                Text(
                    text = "FOCUS SOUNDSCAPE (ON-DEVICE)",
                    color = PulseColors.TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SoundscapeMode.entries.forEach { mode ->
                        val active = focus.soundscape == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) PulseColors.AccentFocusIndigo.copy(alpha = 0.28f) else PulseColors.CanvasOled.copy(alpha = 0.55f))
                                .border(
                                    1.dp,
                                    if (active) PulseColors.AccentFocusIndigo else PulseColors.GlassStroke,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    vm.setSoundscape(mode)
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                color = if (active) Color.White else PulseColors.TextSecondary,
                                fontSize = 10.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
