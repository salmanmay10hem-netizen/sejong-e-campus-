package kr.ecampus.agent.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.ecampus.agent.ui.theme.MonoTimerStyle
import kr.ecampus.agent.ui.theme.PulseColors
import kotlin.math.PI
import kotlin.math.sin

/**
 * Custom Compose Canvas OLED Liquid Timer Ring with animated wave interior,
 * bioluminescent glow, and tabular JetBrains-style monospace countdown.
 */
@Composable
fun LiquidTimerRing(
    remainingSeconds: Int,
    totalSeconds: Int,
    isRunning: Boolean,
    accentColor: Color,
    zenReducedMotion: Boolean,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    val progress = if (totalSeconds <= 0) 0f else (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
    val smoothProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "timerProgress"
    )

    val wavePhase by rememberInfiniteTransition(label = "liquidWave").animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(if (isRunning) 2600 else 5200, easing = LinearEasing)),
        label = "wavePhase"
    )

    val mins = remainingSeconds / 60
    val secs = remainingSeconds % 60
    val clockText = "%02d:%02d".format(mins, secs)

    Box(modifier.size(258.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val strokePx = 12.dp.toPx()
            val pad = 18.dp.toPx()
            val ringSize = Size(size.width - pad * 2, size.height - pad * 2)
            val innerRadius = (ringSize.minDimension / 2f) - strokePx * 0.9f
            val centerPt = Offset(size.width / 2f, size.height / 2f)

            // Subtle liquid fill inside the ring
            if (!zenReducedMotion) {
                val clipCircle = Path().apply {
                    addOval(
                        androidx.compose.ui.geometry.Rect(
                            centerPt.x - innerRadius,
                            centerPt.y - innerRadius,
                            centerPt.x + innerRadius,
                            centerPt.y + innerRadius
                        )
                    )
                }
                clipPath(clipCircle) {
                    val fillHeight = innerRadius * 2f * smoothProgress
                    val topY = (centerPt.y + innerRadius) - fillHeight
                    val waveAmp = if (isRunning) 7.dp.toPx() else 3.dp.toPx()
                    val wavePath = Path().apply {
                        moveTo(centerPt.x - innerRadius, centerPt.y + innerRadius)
                        lineTo(centerPt.x - innerRadius, topY)
                        val steps = 36
                        for (i in 0..steps) {
                            val frac = i / steps.toFloat()
                            val x = (centerPt.x - innerRadius) + frac * (innerRadius * 2f)
                            val y = topY + sin(frac * 2.0 * PI + wavePhase).toFloat() * waveAmp
                            lineTo(x, y)
                        }
                        lineTo(centerPt.x + innerRadius, centerPt.y + innerRadius)
                        close()
                    }
                    drawPath(
                        path = wavePath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.24f),
                                accentColor.copy(alpha = 0.06f)
                            ),
                            startY = topY,
                            endY = centerPt.y + innerRadius
                        )
                    )
                }
            }

            // Track ring
            drawArc(
                color = Color.White.copy(alpha = 0.08f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(pad, pad),
                size = ringSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Outer bioluminescent halo
            if (!zenReducedMotion) {
                drawArc(
                    color = accentColor.copy(alpha = 0.24f),
                    startAngle = -90f,
                    sweepAngle = 360f * smoothProgress,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = ringSize,
                    style = Stroke(width = strokePx * 1.9f, cap = StrokeCap.Round)
                )
            }

            // Main progress arc
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(accentColor, PulseColors.AccentCalmCyan, accentColor)
                ),
                startAngle = -90f,
                sweepAngle = 360f * smoothProgress,
                useCenter = false,
                topLeft = Offset(pad, pad),
                size = ringSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = clockText,
                style = MonoTimerStyle.copy(fontSize = 48.sp, letterSpacing = 1.sp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle.uppercase(),
                color = if (isRunning) accentColor else PulseColors.TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.6.sp
            )
        }
    }
}
