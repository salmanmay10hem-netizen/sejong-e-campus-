package kr.ecampus.agent.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.serialization.json.Json
import kr.ecampus.agent.MainActivity
import kr.ecampus.agent.data.model.DailyBriefing
import kr.ecampus.agent.data.prefs.SecurePrefs

class PulseWidget : GlanceAppWidget() {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = SecurePrefs(context)
        val briefing = prefs.lastBriefingJson.takeIf { it.isNotBlank() }?.let {
            runCatching { json.decodeFromString<DailyBriefing>(it) }.getOrNull()
        } ?: DailyBriefing()

        provideContent {
            PulseWidgetContent(context, briefing)
        }
    }

    @Composable
    private fun PulseWidgetContent(ctx: Context, briefing: DailyBriefing) {
        val next = briefing.nextOneThing
        val launchSpark = Intent(ctx, MainActivity::class.java).apply {
            putExtra("launch_tab", "focus")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val accentColor = when (next.urgencyTier) {
            "critical" -> Color(0xFFFB7185)
            "urgent" -> Color(0xFFF59E0B)
            "soon" -> Color(0xFF22D3EE)
            else -> Color(0xFF6366F1)
        }

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(Color(0xFF0B0F1A))
                .cornerRadius(22.dp)
                .padding(14.dp)
                .clickable(actionStartActivity(launchSpark)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SEJONG PULSE · NEXT 1 THING",
                    style = TextStyle(
                        color = ColorProvider(accentColor),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(GlanceModifier.defaultWeight())
                Text(
                    text = next.dueInHuman,
                    style = TextStyle(
                        color = ColorProvider(Color(0xFF94A3B8)),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
            Spacer(GlanceModifier.height(6.dp))
            Text(
                text = next.titleEn,
                maxLines = 2,
                style = TextStyle(
                    color = ColorProvider(Color(0xFFF4F7FB)),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            Spacer(GlanceModifier.height(4.dp))
            Text(
                text = "2m start: ${next.twoMinuteStarter}",
                maxLines = 2,
                style = TextStyle(
                    color = ColorProvider(Color(0xFF94A3B8)),
                    fontSize = 11.sp
                )
            )
            Spacer(GlanceModifier.height(8.dp))
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "VOD: ${briefing.vodWatchPlan.totalMinutesRemaining}m left",
                    style = TextStyle(
                        color = ColorProvider(Color(0xFF22D3EE)),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
                Spacer(GlanceModifier.defaultWeight())
                Box(
                    modifier = GlanceModifier
                        .background(accentColor)
                        .cornerRadius(99.dp)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "⚡ 10m Spark",
                        style = TextStyle(
                            color = ColorProvider(Color(0xFF07090D)),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}

class PulseWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PulseWidget()
}
