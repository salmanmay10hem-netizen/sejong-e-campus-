package kr.ecampus.agent.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.ecampus.agent.ui.PulseViewModel
import kr.ecampus.agent.ui.components.BentoGlassCard
import kr.ecampus.agent.ui.components.EnergyStateSelectorBar
import kr.ecampus.agent.ui.components.PulseTab
import kr.ecampus.agent.ui.theme.PulseColors

@Composable
fun PulseHomeScreen(vm: PulseViewModel) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val briefing by vm.briefing.collectAsState()
    val energy by vm.energyLevel.collectAsState()
    val zenMode by vm.zenMode.collectAsState()
    val momentum by vm.momentum.collectAsState()
    val isSyncing by vm.isSyncing.collectAsState()
    val syncStatus by vm.syncStatus.collectAsState()
    val assignments by vm.assignments.collectAsState()
    val vods by vm.vods.collectAsState()
    val notices by vm.notices.collectAsState()
    val brainDumps by vm.brainDumps.collectAsState()

    var showUpNext by remember { mutableStateOf(false) }

    val next = briefing.nextOneThing
    val urgencyColor = PulseColors.forUrgency(next.urgencyTier)
    val energyColor = PulseColors.forEnergy(energy)
    val linkedAssignment = assignments.firstOrNull { it.id == next.taskId }
    val openAssignments = assignments.filter { it.submissionStatus == "NOT_SUBMITTED" || it.submissionStatus == "LATE" }
    val upNextList = openAssignments.filter { it.id != next.taskId }.take(3)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 48.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Status Bar: Sync Status Pill + Zen Toggle + Settings
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(PulseColors.SurfaceBento.copy(alpha = 0.85f))
                        .border(1.dp, PulseColors.GlassStroke, RoundedCornerShape(999.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            vm.syncNow()
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 2.dp,
                            color = PulseColors.AccentCalmCyan
                        )
                    } else {
                        Box(
                            Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(PulseColors.SuccessMint)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isSyncing) "Syncing Sejong…" else syncStatus,
                        color = PulseColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    // Zen Reduced Motion Safeguard toggle
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (zenMode) PulseColors.SuccessMint.copy(alpha = 0.2f) else PulseColors.SurfaceBento)
                            .border(
                                1.dp,
                                if (zenMode) PulseColors.SuccessMint else PulseColors.GlassStroke,
                                RoundedCornerShape(999.dp)
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.toggleZenMode()
                            }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = if (zenMode) "Calm ON" else "Calm",
                            color = if (zenMode) PulseColors.SuccessMint else PulseColors.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    IconButton(
                        onClick = { vm.setShowSettings(true) },
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(PulseColors.SurfaceBento)
                            .border(1.dp, PulseColors.GlassStroke, CircleShape)
                    ) {
                        Icon(
                            Icons.Rounded.Settings,
                            contentDescription = "Settings",
                            tint = PulseColors.TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Greeting + Energy State Router
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Sejong Pulse",
                    style = MaterialTheme.typography.headlineLarge
                )
                Text(
                    text = briefing.headline,
                    color = PulseColors.TextSecondary,
                    fontSize = 13.sp
                )
                EnergyStateSelectorBar(
                    selected = energy,
                    onSelect = { vm.setEnergyLevel(it) }
                )
                Text(
                    text = "${energy.label}: ${energy.subtitle}",
                    color = energyColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Onboarding quick banner if empty
        if (assignments.isEmpty() && vods.isEmpty()) {
            item {
                BentoGlassCard(accentGlow = PulseColors.AccentCalmCyan) {
                    Text(
                        text = "READY TO CONNECT SEJONG eCAMPUS",
                        color = PulseColors.AccentCalmCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Sign in once with our in-app Sejong WebView Cookie Bridge, or load a sample semester to test every ADHD focus tool right now.",
                        color = PulseColors.TextSecondary,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { vm.setShowWebViewLogin(true) },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = PulseColors.AccentFocusIndigo)
                        ) {
                            Text("Sejong WebView Login", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { vm.loadDemoSemester() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Try Demo", fontSize = 12.sp, color = PulseColors.AccentCalmCyan)
                        }
                    }
                }
            }
        }

        // HERO BENTO CARD: "The 'Next 1 Thing' Anchor"
        item {
            BentoGlassCard(
                cornerRadius = 30.dp,
                accentGlow = urgencyColor,
                padding = 20.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = urgencyColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "NEXT 1 THING",
                            color = urgencyColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.4.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(urgencyColor.copy(alpha = 0.16f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = next.dueInHuman,
                            color = urgencyColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    text = next.titleEn,
                    color = PulseColors.TextPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = 27.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${next.course} · ~${next.estimatedMinutes}m total",
                    color = PulseColors.TextSecondary,
                    fontSize = 12.sp
                )

                Spacer(Modifier.height(14.dp))
                // 2-Minute Micro-Starter Box
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(PulseColors.CanvasOled.copy(alpha = 0.55f))
                        .border(1.dp, PulseColors.GlassStroke, RoundedCornerShape(16.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = "2-MINUTE MICRO-STARTER",
                        color = PulseColors.AccentCalmCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = next.twoMinuteStarter,
                        color = PulseColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        vm.launchFocusSpark(
                            assignmentId = next.taskId.takeIf { it.isNotBlank() },
                            title = next.titleEn,
                            course = next.course,
                            durationMinutes = 10
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = urgencyColor)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = PulseColors.CanvasOled)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Start 10m Spark",
                        color = PulseColors.CanvasOled,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp
                    )
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (linkedAssignment != null) {
                        TextButton(
                            onClick = { vm.decomposeAssignment(linkedAssignment, ultraTiny = true) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Make Step 1 Smaller", color = PulseColors.AccentCalmCyan, fontSize = 12.sp)
                        }
                    }
                    TextButton(
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, vm.buildGeminiShareText())
                                putExtra(Intent.EXTRA_TITLE, "Sejong Pulse Briefing")
                            }
                            ctx.startActivity(Intent.createChooser(send, "Share to Gemini"))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Ask Gemini App", color = PulseColors.TextSecondary, fontSize = 12.sp)
                    }
                }
            }
        }

        // HORIZONTAL COMPACT GLANCE STRIP (3 Glass Pills)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BentoGlassCard(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { vm.selectTab(PulseTab.COURSES) },
                    cornerRadius = 20.dp,
                    padding = 12.dp
                ) {
                    Text("VOD LEFT", color = PulseColors.AccentCalmCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${briefing.vodWatchPlan.totalMinutesRemaining}m",
                        color = PulseColors.TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "${briefing.vodWatchPlan.unwatchedCount} videos",
                        color = PulseColors.TextSecondary,
                        fontSize = 11.sp
                    )
                }

                BentoGlassCard(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { vm.selectTab(PulseTab.PLAN) },
                    cornerRadius = 20.dp,
                    padding = 12.dp
                ) {
                    Text("OPEN TASKS", color = PulseColors.UrgencyAmber, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${openAssignments.size}",
                        color = PulseColors.TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text("tucked away", color = PulseColors.TextSecondary, fontSize = 11.sp)
                }

                BentoGlassCard(
                    modifier = Modifier.weight(1f),
                    cornerRadius = 20.dp,
                    padding = 12.dp
                ) {
                    Text("MOMENTUM", color = PulseColors.SuccessMint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${momentum.xp} XP",
                        color = PulseColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                    Text(
                        text = "🛡 ${momentum.restShieldsRemaining} shields",
                        color = PulseColors.TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // Urgent Notice Alert (only if an urgent notice like 휴강 / Exam exists)
        notices.firstOrNull { it.isUrgent }?.let { urgent ->
            item {
                BentoGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { vm.selectTab(PulseTab.COURSES) },
                    cornerRadius = 20.dp,
                    accentGlow = PulseColors.UrgencyAmber,
                    padding = 14.dp
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = PulseColors.UrgencyAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "${urgent.courseName} · ${urgent.category.replace('_', ' ')}",
                                color = PulseColors.UrgencyAmber,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = urgent.summaryEn,
                                color = PulseColors.TextPrimary,
                                fontSize = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // COLLAPSIBLE "UP NEXT" DRAWER (Hidden by default to prevent choice paralysis)
        if (upNextList.isNotEmpty()) {
            item {
                BentoGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showUpNext = !showUpNext },
                    cornerRadius = 20.dp,
                    padding = 14.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Up Next (${upNextList.size}) · Safely tucked away",
                            color = PulseColors.TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Icon(
                            imageVector = if (showUpNext) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Toggle Up Next",
                            tint = PulseColors.TextSecondary
                        )
                    }
                    AnimatedVisibility(
                        visible = showUpNext,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(
                            modifier = Modifier.padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            upNextList.forEach { a ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(PulseColors.CanvasOled.copy(alpha = 0.5f))
                                        .clickable {
                                            vm.launchFocusSpark(a.id, a.titleEn, a.courseName, 10)
                                        }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = a.titleEn,
                                            color = PulseColors.TextPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${a.courseName} · ${a.dueText}",
                                            color = PulseColors.TextSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                    Icon(
                                        Icons.Rounded.PlayCircle,
                                        contentDescription = "Start",
                                        tint = PulseColors.AccentCalmCyan
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick Action Row: Brain Dump Parking Lot + Encouragement Note
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BentoGlassCard(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { vm.setShowBrainDump(true) },
                    cornerRadius = 20.dp,
                    accentGlow = PulseColors.AccentHyperViolet,
                    padding = 14.dp
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Psychology,
                            contentDescription = null,
                            tint = PulseColors.AccentHyperViolet,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Brain Dump", color = PulseColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                "${brainDumps.size} parked thoughts",
                                color = PulseColors.TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                BentoGlassCard(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { vm.selectTab(PulseTab.GEMINI) },
                    cornerRadius = 20.dp,
                    padding = 14.dp
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = PulseColors.AccentCalmCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Audio Brief", color = PulseColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("Listen on walk", color = PulseColors.TextSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "“${briefing.encouragementNote}”",
                color = PulseColors.TextMuted,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }
    }
}
