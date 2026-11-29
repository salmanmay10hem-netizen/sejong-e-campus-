package kr.ecampus.agent.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kr.ecampus.agent.data.ai.FsrsRating
import kr.ecampus.agent.data.model.FlashcardEntity
import kr.ecampus.agent.ui.theme.MonoTimerStyle
import kr.ecampus.agent.ui.theme.PulseColors
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Spring-smoothed accelerometer tilt (-1..1) for subtle 3D parallax on Hero Bento cards. */
@Composable
fun rememberDeviceTilt(enabled: Boolean): State<Offset> {
    val ctx = LocalContext.current
    val raw = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(enabled) {
        if (!enabled) {
            raw.value = Offset.Zero
            return@DisposableEffect onDispose {}
        }
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                raw.value = Offset(
                    x = (-e.values[0] / 9.8f).coerceIn(-1f, 1f),
                    y = (e.values[1] / 9.8f - 0.65f).coerceIn(-1f, 1f)
                )
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm?.unregisterListener(listener) }
    }
    val x by animateFloatAsState(raw.value.x, spring(stiffness = Spring.StiffnessLow), label = "tiltX")
    val y by animateFloatAsState(raw.value.y, spring(stiffness = Spring.StiffnessLow), label = "tiltY")
    return remember { derivedStateOf { Offset(x, y) } }
}

/**
 * Multi-layer reactive Gemini Neural Waveform visualizer.
 * Calms down at idle (0.28 energy) and surges fluidly (1.65 energy) when Gemini is thinking or speaking!
 */
@Composable
fun NeuralWaveformCanvas(
    active: Boolean,
    zenReducedMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val energy by animateFloatAsState(
        targetValue = if (active) 1.65f else 0.28f,
        animationSpec = tween(550, easing = FastOutSlowInEasing),
        label = "waveEnergy"
    )
    val t by rememberInfiniteTransition(label = "neuralWave").animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "waveTime"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
    ) {
        val midY = size.height / 2f
        val effectivePhase = if (zenReducedMotion) 0f else t
        val effectiveEnergy = if (zenReducedMotion) 0.15f else energy

        data class Layer(val amp: Float, val freq: Float, val speed: Float, val color: Color, val stroke: Float)
        val layers = listOf(
            Layer(18f, 0.018f, 1.0f, PulseColors.AccentCalmCyan.copy(alpha = 0.88f), 2.4.dp.toPx()),
            Layer(14f, 0.026f, -0.75f, PulseColors.UrgencyAmber.copy(alpha = 0.68f), 1.8.dp.toPx()),
            Layer(10f, 0.036f, 1.35f, PulseColors.AccentHyperViolet.copy(alpha = 0.62f), 1.4.dp.toPx())
        )

        layers.forEach { layer ->
            val path = Path()
            val steps = 64
            for (i in 0..steps) {
                val frac = i / steps.toFloat()
                val x = frac * size.width
                // Taper smoothly toward left/right edges
                val envelope = sin(frac * PI).toFloat()
                val y = midY + sin(x * layer.freq + effectivePhase * layer.speed) * layer.amp * effectiveEnergy * envelope
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = layer.color, style = Stroke(width = layer.stroke, cap = StrokeCap.Round))
        }
    }
}

/**
 * Real-time ticking tabular countdown pill to eliminate ADHD time blindness.
 */
@Composable
fun LiveCountdownPill(
    dueEpochMs: Long?,
    fallbackText: String,
    accent: Color
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(dueEpochMs) {
        if (dueEpochMs == null) return@LaunchedEffect
        while (true) {
            now = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val text = if (dueEpochMs == null) {
        fallbackText
    } else {
        val diff = dueEpochMs - now
        if (diff <= 0L) {
            "Past due"
        } else {
            val totalSec = TimeUnit.MILLISECONDS.toSeconds(diff)
            val days = totalSec / 86400
            val hrs = (totalSec % 86400) / 3600
            val mins = (totalSec % 3600) / 60
            val secs = totalSec % 60
            if (days > 0) "${days}d %02d:%02d:%02d".format(hrs, mins, secs)
            else "%02d:%02d:%02d".format(hrs, mins, secs)
        }
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(accent.copy(alpha = 0.16f))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MonoTimerStyle.copy(fontSize = 11.sp, color = accent)
        )
    }
}

/**
 * Tactile swipeable FSRS Flashcard:
 * - Drag Right -> Got It (FSRS GOOD + XP)
 * - Drag Left -> Review Soon (FSRS AGAIN)
 * - Tap -> Reveal Answer
 * - ELI5 Chip -> Explain Like I'm 5 analogy
 */
@Composable
fun SwipeableFlashcard(
    card: FlashcardEntity,
    onReview: (FsrsRating) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var revealAnswer by remember(card.id) { mutableStateOf(false) }
    var showEli5 by remember(card.id) { mutableStateOf(false) }
    var offsetX by remember(card.id) { mutableFloatStateOf(0f) }

    val smoothOffset by animateFloatAsState(
        targetValue = offsetX,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "cardSwipeX"
    )

    val swipeGlow = when {
        smoothOffset > 40f -> PulseColors.SuccessMint
        smoothOffset < -40f -> PulseColors.UrgencyCoral
        else -> PulseColors.AccentFocusIndigo
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationX = smoothOffset
                rotationZ = (smoothOffset / 28f).coerceIn(-14f, 14f)
            }
            .pointerInput(card.id) {
                detectDragGestures(
                    onDragEnd = {
                        when {
                            offsetX > 190f -> {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                offsetX = 0f
                                onReview(FsrsRating.GOOD)
                            }
                            offsetX < -190f -> {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                offsetX = 0f
                                onReview(FsrsRating.AGAIN)
                            }
                            else -> offsetX = 0f
                        }
                    },
                    onDragCancel = { offsetX = 0f },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        offsetX += dragAmount.x
                    }
                )
            }
    ) {
        BentoGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    revealAnswer = !revealAnswer
                },
            cornerRadius = 28.dp,
            accentGlow = swipeGlow,
            padding = 20.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = card.courseName.uppercase(),
                    color = PulseColors.AccentCalmCyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                val badge = when {
                    smoothOffset > 50f -> "GOT IT ✓" to PulseColors.SuccessMint
                    smoothOffset < -50f -> "REVIEW SOON" to PulseColors.UrgencyCoral
                    else -> "SWIPE ◀ ▶" to PulseColors.TextMuted
                }
                Text(
                    text = badge.first,
                    color = badge.second,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = card.frontPrompt,
                color = PulseColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 25.sp
            )

            Spacer(Modifier.height(14.dp))
            if (!revealAnswer) {
                Text(
                    text = "Tap card to flip · Drag Right = Got It · Drag Left = Review Soon",
                    color = PulseColors.TextMuted,
                    fontSize = 11.sp
                )
            } else {
                HorizontalDivider(color = PulseColors.GlassStroke)
                Spacer(Modifier.height(12.dp))
                Text(
                    text = card.backAnswer,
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
                        .background(PulseColors.CanvasOled.copy(alpha = 0.65f))
                        .padding(12.dp)
                ) {
                    Text("ELI5 ANALOGY", color = PulseColors.UrgencyAmber, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(card.eli5Hint, color = PulseColors.TextPrimary, fontSize = 13.sp)
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onReview(FsrsRating.AGAIN)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Review Soon", color = PulseColors.UrgencyCoral, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { showEli5 = !showEli5 },
                    modifier = Modifier.weight(0.75f)
                ) {
                    Text("ELI5", color = PulseColors.UrgencyAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onReview(FsrsRating.GOOD)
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

/**
 * Dopamine-safe bioluminescent XP ripple burst overlay triggered on micro-step / sprint wins.
 */
@Composable
fun MomentumBurstOverlay(
    burstEventId: Long,
    xpLabel: String,
    zenReducedMotion: Boolean,
    modifier: Modifier = Modifier
) {
    if (burstEventId == 0L || zenReducedMotion) return

    val progress = remember(burstEventId) { Animatable(0f) }
    LaunchedEffect(burstEventId) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(950, easing = FastOutSlowInEasing))
    }

    if (progress.value >= 0.99f) return

    val p = progress.value
    val alpha = (1f - p).coerceIn(0f, 1f)

    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val maxR = size.minDimension * 0.42f
            drawCircle(
                color = PulseColors.SuccessMint.copy(alpha = alpha * 0.45f),
                radius = maxR * p,
                center = c,
                style = Stroke(width = (10f * (1f - p)).coerceAtLeast(1.5f))
            )
            val count = 18
            for (i in 0 until count) {
                val angle = (2.0 * PI * i / count).toFloat()
                val dist = maxR * (0.25f + 0.85f * p)
                val px = c.x + cos(angle) * dist
                val py = c.y + sin(angle) * dist
                val color = when (i % 3) {
                    0 -> PulseColors.SuccessMint
                    1 -> PulseColors.AccentCalmCyan
                    else -> PulseColors.AccentHyperViolet
                }
                drawCircle(
                    color = color.copy(alpha = alpha),
                    radius = (6.dp.toPx() * (1f - p * 0.6f)).coerceAtLeast(2f),
                    center = Offset(px, py)
                )
            }
        }

        Box(
            modifier = Modifier
                .graphicsLayer {
                    translationY = -p * 90f
                    this.alpha = (1f - abs(p - 0.35f) * 1.4f).coerceIn(0f, 1f)
                }
                .clip(RoundedCornerShape(999.dp))
                .background(PulseColors.SuccessMint)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = xpLabel,
                color = PulseColors.CanvasOled,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp
            )
        }
    }
}
