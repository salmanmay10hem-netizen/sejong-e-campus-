package kr.ecampus.agent.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kr.ecampus.agent.data.model.EnergyLevel

object PulseColors {
    val CanvasOled = Color(0xFF07090D)
    val SurfaceBento = Color(0xFF111622)
    val SurfaceGlass = Color(0xB8161D2C) // rgba(22, 29, 44, 0.72)
    val SurfaceElevated = Color(0xFF1A2234)
    val GlassStroke = Color(0x18FFFFFF)
    val GlassSpecularTop = Color(0x38FFFFFF)

    val TextPrimary = Color(0xFFF4F7FB)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)

    val AccentFocusIndigo = Color(0xFF6366F1)
    val AccentHyperViolet = Color(0xFFA855F7)
    val AccentCalmCyan = Color(0xFF22D3EE)
    val UrgencyAmber = Color(0xFFF59E0B)
    val UrgencyCoral = Color(0xFFFB7185)
    val SuccessMint = Color(0xFF34D399)

    fun forEnergy(energy: EnergyLevel): Color = when (energy) {
        EnergyLevel.LOW_BATTERY -> Color(0xFF64748B)
        EnergyLevel.STEADY -> Color(0xFF38BDF8)
        EnergyLevel.HYPERFOCUS -> AccentHyperViolet
    }

    fun forUrgency(tier: String): Color = when (tier.lowercase()) {
        "critical" -> UrgencyCoral
        "urgent" -> UrgencyAmber
        "soon" -> AccentCalmCyan
        else -> AccentFocusIndigo
    }

    fun parseHex(hex: String, fallback: Color = AccentFocusIndigo): Color =
        runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)
}

private val PulseDarkScheme = darkColorScheme(
    primary = PulseColors.AccentFocusIndigo,
    onPrimary = Color.White,
    secondary = PulseColors.AccentCalmCyan,
    onSecondary = PulseColors.CanvasOled,
    tertiary = PulseColors.AccentHyperViolet,
    background = PulseColors.CanvasOled,
    onBackground = PulseColors.TextPrimary,
    surface = PulseColors.SurfaceBento,
    onSurface = PulseColors.TextPrimary,
    surfaceVariant = PulseColors.SurfaceElevated,
    onSurfaceVariant = PulseColors.TextSecondary,
    error = PulseColors.UrgencyCoral
)

val MonoTimerStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontFeatureSettings = "tnum",
    fontWeight = FontWeight.Bold,
    color = PulseColors.TextPrimary
)

private val PulseTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        letterSpacing = (-0.5).sp,
        color = PulseColors.TextPrimary
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        letterSpacing = (-0.3).sp,
        color = PulseColors.TextPrimary
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        color = PulseColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        color = PulseColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = PulseColors.TextSecondary
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        letterSpacing = 0.8.sp,
        color = PulseColors.TextSecondary
    )
)

@Composable
fun SejongPulseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PulseDarkScheme,
        typography = PulseTypography,
        content = content
    )
}
