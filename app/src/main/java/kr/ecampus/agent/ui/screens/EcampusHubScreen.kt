package kr.ecampus.agent.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.ecampus.agent.ui.PulseViewModel
import kr.ecampus.agent.ui.components.BentoGlassCard
import kr.ecampus.agent.ui.components.CourseHealthRing
import kr.ecampus.agent.ui.theme.PulseColors

private enum class HubSection(val label: String) {
    COURSES("Courses"),
    ASSIGNMENTS("Assignments"),
    VODS("VODs"),
    NOTICES("Notices")
}

@Composable
fun EcampusHubScreen(vm: PulseViewModel) {
    val ctx = LocalContext.current
    val courses by vm.courses.collectAsState()
    val assignments by vm.assignments.collectAsState()
    val vods by vm.vods.collectAsState()
    val notices by vm.notices.collectAsState()

    var section by remember { mutableStateOf(HubSection.ASSIGNMENTS) }
    var onlyUnsubmitted by remember { mutableStateOf(true) }

    fun openUrl(url: String) {
        if (url.startsWith("http")) {
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        }
    }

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
                Column {
                    Text("eCampus Hub", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        "English-translated Sejong Coursemos command center",
                        color = PulseColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.setShowQuickAddTask(true) }) {
                        Icon(Icons.Rounded.AddCircleOutline, contentDescription = "Add Task", tint = PulseColors.SuccessMint)
                    }
                    IconButton(onClick = { vm.syncNow() }) {
                        Icon(Icons.Rounded.Sync, contentDescription = "Sync", tint = PulseColors.AccentCalmCyan)
                    }
                }
            }
        }

        // Segmented section pills
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HubSection.entries.forEach { sec ->
                    val selected = sec == section
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) PulseColors.AccentFocusIndigo.copy(alpha = 0.28f) else PulseColors.SurfaceBento)
                            .border(
                                1.dp,
                                if (selected) PulseColors.AccentFocusIndigo else PulseColors.GlassStroke,
                                RoundedCornerShape(14.dp)
                            )
                            .clickable { section = sec }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = sec.label,
                            color = if (selected) Color.White else PulseColors.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        when (section) {
            HubSection.COURSES -> {
                if (courses.isEmpty()) {
                    item { EmptyHubCard("No courses synced yet. Sync Sejong eCampus or load Demo Semester in Settings.") }
                } else {
                    items(courses, key = { it.id }) { c ->
                        val accent = PulseColors.parseHex(c.accentColorHex)
                        BentoGlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { openUrl(c.ecampusUrl) },
                            accentGlow = accent,
                            padding = 16.dp
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CourseHealthRing(progress = c.vodCompletionRate, accent = accent, sizeDp = 52.dp)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(c.nameEn, color = PulseColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text(c.nameKr, color = PulseColors.TextSecondary, fontSize = 12.sp)
                                    c.professor?.let {
                                        Text(it, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open Coursemos", tint = PulseColors.TextMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            HubSection.ASSIGNMENTS -> {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (onlyUnsubmitted) "Filter: Not Submitted (미제출)" else "Filter: All Assignments",
                            color = PulseColors.TextSecondary,
                            fontSize = 12.sp
                        )
                        Switch(
                            checked = onlyUnsubmitted,
                            onCheckedChange = { onlyUnsubmitted = it }
                        )
                    }
                }

                val filtered = if (onlyUnsubmitted) {
                    assignments.filter { it.submissionStatus == "NOT_SUBMITTED" || it.submissionStatus == "LATE" }
                } else assignments

                if (filtered.isEmpty()) {
                    item { EmptyHubCard("No unsubmitted assignments! You're caught up.") }
                } else {
                    items(filtered, key = { it.id }) { a ->
                        var expanded by remember { mutableStateOf(false) }
                        val steps = vm.parseMicroSteps(a.microStepsJson)
                        val isSubmitted = a.submissionStatus == "SUBMITTED"
                        val urgency = if (isSubmitted) PulseColors.SuccessMint else PulseColors.UrgencyAmber

                        BentoGlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expanded = !expanded },
                            accentGlow = urgency,
                            padding = 16.dp
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "${a.courseName} · ${a.dueText}",
                                        color = urgency,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = a.titleEn,
                                        color = PulseColors.TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        textDecoration = if (isSubmitted) TextDecoration.LineThrough else TextDecoration.None
                                    )
                                    if (a.titleKr != a.titleEn) {
                                        Text(a.titleKr, color = PulseColors.TextMuted, fontSize = 11.sp)
                                    }
                                }
                                IconButton(onClick = { vm.markAssignmentSubmitted(a) }) {
                                    Icon(
                                        if (isSubmitted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = "Toggle submitted",
                                        tint = if (isSubmitted) PulseColors.SuccessMint else PulseColors.TextSecondary
                                    )
                                }
                            }

                            AnimatedVisibility(expanded) {
                                Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    a.descriptionEn?.takeIf { it.isNotBlank() }?.let {
                                        Text(it, color = PulseColors.TextSecondary, fontSize = 12.sp)
                                    }
                                    if (steps.isNotEmpty()) {
                                        Text(
                                            "MICRO-SPARK STEPS",
                                            color = PulseColors.AccentCalmCyan,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.sp
                                        )
                                        steps.forEach { st ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(PulseColors.CanvasOled.copy(alpha = 0.5f))
                                                    .clickable { vm.toggleMicroStep(a, st.id) }
                                                    .padding(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    if (st.done) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                                    contentDescription = null,
                                                    tint = if (st.done) PulseColors.SuccessMint else PulseColors.TextSecondary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = "${st.text} (${st.minutes}m)",
                                                    color = if (st.done) PulseColors.TextMuted else PulseColors.TextPrimary,
                                                    fontSize = 12.sp,
                                                    textDecoration = if (st.done) TextDecoration.LineThrough else TextDecoration.None
                                                )
                                            }
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { vm.launchFocusSpark(a.id, a.titleEn, a.courseName, 10) },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(containerColor = PulseColors.AccentFocusIndigo)
                                        ) {
                                            Text("⚡ 10m Spark", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = { vm.decomposeAssignment(a, ultraTiny = false) },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("AI Breakdown", fontSize = 11.sp, color = PulseColors.AccentCalmCyan)
                                        }
                                    }
                                    if (a.ecampusUrl.startsWith("http")) {
                                        TextButton(onClick = { openUrl(a.ecampusUrl) }) {
                                            Text("Open on Sejong eCampus ↗", color = PulseColors.TextSecondary, fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HubSection.VODS -> {
                if (vods.isEmpty()) {
                    item { EmptyHubCard("No VOD lectures synced yet.") }
                } else {
                    items(vods, key = { it.id }) { v ->
                        val isComplete = v.attendanceStatus == "COMPLETE"
                        val progress = if (v.durationSeconds <= 0) 0f else (v.watchedSeconds.toFloat() / v.durationSeconds.toFloat()).coerceIn(0f, 1f)
                        val remMin = ((v.durationSeconds - v.watchedSeconds).coerceAtLeast(0) + 59) / 60
                        val accent = if (isComplete) PulseColors.SuccessMint else PulseColors.AccentCalmCyan

                        BentoGlassCard(accentGlow = accent, padding = 16.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "${v.courseName} · Week ${v.weekNumber}",
                                        color = accent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(v.titleEn, color = PulseColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(
                                        text = if (isComplete) "Attendance verified complete" else "$remMin min remaining · ${v.cutoffText}",
                                        color = PulseColors.TextSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                                IconButton(onClick = { vm.toggleVodComplete(v) }) {
                                    Icon(
                                        if (isComplete) Icons.Rounded.CheckCircle else Icons.Rounded.PlayCircleOutline,
                                        contentDescription = "Mark VOD complete",
                                        tint = accent
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = accent,
                                trackColor = Color.White.copy(alpha = 0.08f)
                            )
                            if (v.ecampusUrl.startsWith("http")) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Open Coursemos VOD Player ↗",
                                    color = PulseColors.AccentCalmCyan,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable { openUrl(v.ecampusUrl) }
                                )
                            }
                        }
                    }
                }
            }

            HubSection.NOTICES -> {
                if (notices.isEmpty()) {
                    item { EmptyHubCard("No course notices synced yet.") }
                } else {
                    items(notices, key = { it.id }) { n ->
                        var showKorean by remember { mutableStateOf(false) }
                        val badgeColor = when (n.category) {
                            "CANCELLED_CLASS" -> PulseColors.SuccessMint
                            "EXAM" -> PulseColors.UrgencyCoral
                            "ASSIGNMENT" -> PulseColors.UrgencyAmber
                            else -> PulseColors.AccentCalmCyan
                        }
                        BentoGlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showKorean = !showKorean },
                            accentGlow = if (n.isUrgent) badgeColor else null,
                            padding = 16.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(n.courseName, color = badgeColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(badgeColor.copy(alpha = 0.16f))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(n.category.replace('_', ' '), color = badgeColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(n.summaryEn, color = PulseColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = if (showKorean) "Hide Korean original ▲" else "View original Korean ▼",
                                color = PulseColors.TextMuted,
                                fontSize = 11.sp
                            )
                            AnimatedVisibility(showKorean) {
                                Text(
                                    text = n.titleKr,
                                    color = PulseColors.TextSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyHubCard(text: String) {
    BentoGlassCard {
        Text(text, color = PulseColors.TextSecondary, fontSize = 13.sp)
    }
}
