package kr.ecampus.agent.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.ecampus.agent.data.ai.CalendarBridge
import kr.ecampus.agent.data.model.EnergyLevel
import kr.ecampus.agent.data.sync.KoreanAcademicGlossary
import kr.ecampus.agent.ui.PulseViewModel
import kr.ecampus.agent.ui.components.BentoGlassCard
import kr.ecampus.agent.ui.theme.MonoTimerStyle
import kr.ecampus.agent.ui.theme.PulseColors

@Composable
fun LiquidPlannerScreen(vm: PulseViewModel) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val blocks by vm.studyBlocks.collectAsState()
    val vods by vm.vods.collectAsState()
    val briefing by vm.briefing.collectAsState()

    val openVods = vods.filter { it.attendanceStatus == "INCOMPLETE" }
    val now = System.currentTimeMillis()
    val skippedCount = blocks.count { it.status != "COMPLETED" && it.endEpochMs < now }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 48.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Liquid Plan", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        "Zero-guilt schedule · Sleep & 10m buffers protected",
                        color = PulseColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        vm.reflowMyDay(includeVods = false)
                    },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PulseColors.AccentFocusIndigo),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reflow Day", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Zero-guilt shift banner when a block was skipped
        if (skippedCount > 0) {
            item {
                BentoGlassCard(accentGlow = PulseColors.AccentCalmCyan, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Waves, contentDescription = null, tint = PulseColors.AccentCalmCyan)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "$skippedCount block${if (skippedCount > 1) "s" else ""} passed — no guilt!",
                                color = PulseColors.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                "Shift smoothly into upcoming open daytime gaps?",
                                color = PulseColors.TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                        TextButton(onClick = { vm.reflowMyDay(includeVods = false) }) {
                            Text("Shift", color = PulseColors.AccentCalmCyan, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // VOD Auto-Slotter Banner (Time Blindness Visualizer)
        if (openVods.isNotEmpty()) {
            item {
                BentoGlassCard(accentGlow = PulseColors.UrgencyAmber, padding = 14.dp) {
                    Text(
                        text = "VOD TIME BUDGET · AUTO-SLOTTER",
                        color = PulseColors.UrgencyAmber,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = briefing.vodWatchPlan.suggestedSlot,
                        color = PulseColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { vm.reflowMyDay(includeVods = true) },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.SmartDisplay, contentDescription = null, tint = PulseColors.UrgencyAmber, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Fit ${openVods.size} unwatched VODs into free gaps",
                            color = PulseColors.TextPrimary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        // Current-time glowing laser line indicator
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(PulseColors.AccentCalmCyan)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "NOW · ${KoreanAcademicGlossary.formatShortClock(now)}",
                    style = MonoTimerStyle.copy(fontSize = 11.sp, color = PulseColors.AccentCalmCyan)
                )
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .weight(1f)
                        .height(1.5.dp)
                        .background(PulseColors.AccentCalmCyan.copy(alpha = 0.55f))
                )
            }
        }

        if (blocks.isEmpty()) {
            item {
                BentoGlassCard {
                    Text("No study blocks planned yet.", color = PulseColors.TextPrimary, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Tap 'Reflow Day' above to automatically generate ADHD-friendly 20–35m sprint blocks from your Sejong eCampus deadlines.",
                        color = PulseColors.TextSecondary,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            items(blocks, key = { it.id }) { block ->
                val eLevel = EnergyLevel.fromId(block.energyLevel)
                val accent = PulseColors.forEnergy(eLevel)
                val isDone = block.status == "COMPLETED"

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    // Time column
                    Column(
                        modifier = Modifier.width(50.dp).padding(top = 6.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = KoreanAcademicGlossary.formatShortClock(block.startEpochMs),
                            style = MonoTimerStyle.copy(fontSize = 12.sp, color = PulseColors.TextPrimary)
                        )
                        Text(
                            text = KoreanAcademicGlossary.formatShortClock(block.endEpochMs),
                            style = MonoTimerStyle.copy(fontSize = 10.sp, color = PulseColors.TextMuted)
                        )
                    }

                    // Timeline block card
                    BentoGlassCard(
                        modifier = Modifier.weight(1f),
                        cornerRadius = 20.dp,
                        accentGlow = if (isDone) PulseColors.SuccessMint else accent,
                        padding = 14.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    vm.toggleStudyBlockDone(block)
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = if (isDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = "Toggle complete",
                                    tint = if (isDone) PulseColors.SuccessMint else accent
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = block.title,
                                    color = if (isDone) PulseColors.TextMuted else PulseColors.TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None
                                )
                                Text(
                                    text = "${block.courseName} · ${eLevel.shortLabel}",
                                    color = accent,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Start: ${block.microFirstStep}",
                            color = PulseColors.TextSecondary,
                            fontSize = 12.sp
                        )

                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(accent.copy(alpha = 0.16f))
                                    .clickable {
                                        val mins = ((block.endEpochMs - block.startEpochMs) / 60_000L).toInt().coerceIn(10, 45)
                                        vm.launchFocusSpark(block.linkedEntityId, block.title, block.courseName, mins)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text("⚡ Launch Sprint", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(PulseColors.SurfaceElevated)
                                    .border(1.dp, PulseColors.GlassStroke, RoundedCornerShape(10.dp))
                                    .clickable { CalendarBridge.openInsertEvent(ctx, block) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text("📅 Google Cal", color = PulseColors.TextSecondary, fontSize = 11.sp)
                            }

                            Spacer(Modifier.weight(1f))
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove block",
                                tint = PulseColors.TextMuted,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable { vm.deleteStudyBlock(block.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}
