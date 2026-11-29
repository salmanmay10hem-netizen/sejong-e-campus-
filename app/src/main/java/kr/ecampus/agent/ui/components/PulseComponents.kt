package kr.ecampus.agent.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.ecampus.agent.data.model.EnergyLevel
import kr.ecampus.agent.ui.theme.PulseColors

enum class PulseTab(val id: String, val label: String, val icon: ImageVector) {
    PULSE("pulse", "Pulse", Icons.Rounded.Bolt),
    PLAN("plan", "Plan", Icons.Rounded.CalendarMonth),
    FOCUS("focus", "Focus", Icons.Rounded.Timer),
    COURSES("courses", "Courses", Icons.Rounded.School),
    GEMINI("gemini", "Gemini", Icons.Rounded.AutoAwesome)
}

@Composable
fun BentoGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    accentGlow: Color? = null,
    padding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val borderBrush = if (accentGlow != null) {
        Brush.verticalGradient(
            listOf(accentGlow.copy(alpha = 0.65f), PulseColors.GlassStroke)
        )
    } else {
        Brush.verticalGradient(
            listOf(PulseColors.GlassSpecularTop, PulseColors.GlassStroke)
        )
    }
    Column(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        PulseColors.SurfaceGlass,
                        PulseColors.SurfaceBento.copy(alpha = 0.90f)
                    )
                )
            )
            .border(1.dp, borderBrush, shape)
            .padding(padding),
        content = content
    )
}

@Composable
fun EnergyStateSelectorBar(
    selected: EnergyLevel,
    onSelect: (EnergyLevel) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(999.dp))
            .background(PulseColors.SurfaceBento.copy(alpha = 0.85f))
            .border(1.dp, PulseColors.GlassStroke, RoundedCornerShape(999.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        EnergyLevel.entries.forEach { level ->
            val isSelected = level == selected
            val accent = PulseColors.forEnergy(level)
            val bg by animateColorAsState(
                targetValue = if (isSelected) accent.copy(alpha = 0.24f) else Color.Transparent,
                label = "energyBg"
            )
            val textCol by animateColorAsState(
                targetValue = if (isSelected) Color.White else PulseColors.TextSecondary,
                label = "energyText"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(999.dp))
                    .background(bg)
                    .border(
                        width = if (isSelected) 1.dp else 0.dp,
                        color = if (isSelected) accent.copy(alpha = 0.7f) else Color.Transparent,
                        shape = RoundedCornerShape(999.dp)
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(level)
                    }
                    .padding(vertical = 8.dp, horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Box(
                        Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = level.shortLabel,
                        color = textCol,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun CourseHealthRing(
    progress: Float,
    accent: Color,
    sizeDp: Dp = 46.dp
) {
    val anim by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
        label = "healthRing"
    )
    Box(Modifier.size(sizeDp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 4.5.dp.toPx()
            val pad = stroke
            val sz = Size(size.width - pad * 2, size.height - pad * 2)
            drawArc(
                color = Color.White.copy(alpha = 0.1f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(pad, pad),
                size = sz,
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = accent,
                startAngle = -90f,
                sweepAngle = 360f * anim,
                useCenter = false,
                topLeft = Offset(pad, pad),
                size = sz,
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
        }
        Text(
            text = "${(progress * 100).toInt()}%",
            color = PulseColors.TextPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun FloatingPulseDock(
    currentTab: PulseTab,
    accent: Color,
    onSelect: (PulseTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Color(0xE60E1320))
            .border(
                1.dp,
                Brush.verticalGradient(listOf(PulseColors.GlassSpecularTop, PulseColors.GlassStroke)),
                RoundedCornerShape(28.dp)
            )
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        PulseTab.entries.forEach { tab ->
            val selected = tab == currentTab
            val bg by animateColorAsState(
                targetValue = if (selected) accent.copy(alpha = 0.22f) else Color.Transparent,
                label = "dockBg"
            )
            val tint by animateColorAsState(
                targetValue = if (selected) Color.White else PulseColors.TextSecondary,
                label = "dockTint"
            )
            val hPad by animateDpAsState(
                targetValue = if (selected) 12.dp else 8.dp,
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
                label = "dockPad"
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(bg)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(tab)
                    }
                    .padding(horizontal = hPad, vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    tint = if (selected) accent else tint,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = tab.label,
                    color = tint,
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}
