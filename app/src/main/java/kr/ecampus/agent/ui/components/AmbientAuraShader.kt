package kr.ecampus.agent.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import kr.ecampus.agent.data.model.EnergyLevel
import kr.ecampus.agent.ui.theme.PulseColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val AMBIENT_AGSL = """
    uniform float2 resolution;
    uniform float time;
    uniform float4 primaryColor;
    uniform float4 secondaryColor;

    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / max(resolution, float2(1.0));
        float2 p1 = float2(0.25 + 0.14 * sin(time * 0.55), 0.18 + 0.08 * cos(time * 0.45));
        float2 p2 = float2(0.82 + 0.10 * cos(time * 0.60), 0.52 + 0.12 * sin(time * 0.35));
        float2 p3 = float2(0.45 + 0.16 * sin(time * 0.40), 0.88 + 0.06 * cos(time * 0.50));

        float d1 = exp(-3.4 * distance(uv, p1));
        float d2 = exp(-3.8 * distance(uv, p2));
        float d3 = exp(-4.2 * distance(uv, p3));

        float3 base = float3(0.027, 0.035, 0.051);
        float3 col = base
            + primaryColor.rgb * (d1 * 0.34)
            + secondaryColor.rgb * (d2 * 0.28)
            + mix(primaryColor.rgb, secondaryColor.rgb, 0.5) * (d3 * 0.18);
        return half4(col, 1.0);
    }
"""

/**
 * Ambient Aura background:
 * - Android 13+ (API 33+): uses real AGSL RuntimeShader breathing mesh gradient.
 * - Android 8-12 (API 26-32): smooth Compose Canvas radial mesh fallback.
 * - Zen Reduced Motion mode: freezes all animation onto pure OLED canvas for zero sensory overload.
 */
@Composable
fun AmbientAuraBackground(
    energy: EnergyLevel,
    zenReducedMotion: Boolean,
    modifier: Modifier = Modifier
) {
    if (zenReducedMotion) {
        Box(modifier.fillMaxSize().background(PulseColors.CanvasOled))
        return
    }

    val primaryTarget = when (energy) {
        EnergyLevel.LOW_BATTERY -> Color(0xFF475569)
        EnergyLevel.STEADY -> PulseColors.AccentFocusIndigo
        EnergyLevel.HYPERFOCUS -> PulseColors.AccentHyperViolet
    }
    val secondaryTarget = when (energy) {
        EnergyLevel.LOW_BATTERY -> Color(0xFF1E3A5F)
        EnergyLevel.STEADY -> PulseColors.AccentCalmCyan
        EnergyLevel.HYPERFOCUS -> Color(0xFFEC4899)
    }

    val primary by animateColorAsState(primaryTarget, tween(900), label = "auraPrimary")
    val secondary by animateColorAsState(secondaryTarget, tween(900), label = "auraSecondary")

    val phase by rememberInfiniteTransition(label = "auraPhase").animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(22000, easing = LinearEasing)),
        label = "phase"
    )

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = remember { RuntimeShader(AMBIENT_AGSL) }
        Canvas(modifier.fillMaxSize()) {
            shader.setFloatUniform("resolution", size.width, size.height)
            shader.setFloatUniform("time", phase)
            shader.setFloatUniform("primaryColor", primary.red, primary.green, primary.blue, 1f)
            shader.setFloatUniform("secondaryColor", secondary.red, secondary.green, secondary.blue, 1f)
            drawRect(brush = ShaderBrush(shader))
        }
    } else {
        Canvas(modifier.fillMaxSize().background(PulseColors.CanvasOled)) {
            fun blob(c: Color, cx: Float, cy: Float, r: Float, alpha: Float) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(c.copy(alpha = alpha), Color.Transparent),
                        center = Offset(cx, cy),
                        radius = r
                    ),
                    radius = r,
                    center = Offset(cx, cy)
                )
            }
            blob(
                primary,
                size.width * (0.25f + 0.12f * sin(phase)),
                size.height * (0.18f + 0.06f * cos(phase)),
                size.width * 0.85f,
                0.34f
            )
            blob(
                secondary,
                size.width * (0.82f + 0.09f * cos(phase * 1.2f)),
                size.height * (0.54f + 0.09f * sin(phase * 0.8f)),
                size.width * 0.78f,
                0.26f
            )
            blob(
                primary,
                size.width * (0.45f + 0.14f * sin(phase * 0.7f)),
                size.height * 0.90f,
                size.width * 0.70f,
                0.18f
            )
        }
    }
}
