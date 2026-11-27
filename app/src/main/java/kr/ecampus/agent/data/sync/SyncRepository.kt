package kr.ecampus.agent.data.sync

import android.content.Context
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kr.ecampus.agent.data.ai.GeminiEngine
import kr.ecampus.agent.data.db.PulseDatabase
import kr.ecampus.agent.data.model.DailyBriefing
import kr.ecampus.agent.data.model.SyncSnapshotEntity
import kr.ecampus.agent.data.prefs.SecurePrefs
import kr.ecampus.agent.widget.PulseWidget
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

data class SyncOutcome(
    val briefing: DailyBriefing,
    val changed: Boolean,
    val urgentSummary: String?,
    val courseCount: Int,
    val openAssignmentCount: Int,
    val openVodCount: Int
)

class SyncRepository(private val ctx: Context) {
    private val db = PulseDatabase.get(ctx)
    private val dao = db.dao()
    private val prefs = SecurePrefs(ctx)
    private val gemini = GeminiEngine(prefs)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val http = OkHttpClient()

    suspend fun runFullSync(notifyTelegramIfChanged: Boolean = true): SyncOutcome = withContext(Dispatchers.IO) {
        if (!prefs.canSync()) {
            throw SyncException(
                "NOT_CONFIGURED",
                "Sign in via Sejong WebView or enter your Student ID & password in Settings first."
            )
        }
        val existingMap = dao.getAssignmentsOnce().associateBy { it.id }
        val result = EcampusDeepClient(prefs).syncDeep(existingMap)

        // Replace synced portal tables cleanly
        dao.clearCourses()
        dao.clearAssignments()
        dao.clearVods()
        dao.clearNotices()

        dao.upsertCourses(result.courses)
        dao.upsertAssignments(result.assignments)
        dao.upsertVods(result.vods)
        dao.upsertNotices(result.notices)

        val briefing = gemini.buildDailyBriefing(
            assignments = result.assignments,
            vods = result.vods,
            notices = result.notices,
            energy = prefs.energyLevel
        )
        val briefingJson = json.encodeToString(briefing)

        prefs.lastSyncEpoch = System.currentTimeMillis()
        prefs.lastOverallHash = result.overallSha256
        prefs.lastBriefingJson = briefingJson
        prefs.lastSyncStatus = "Synced · ${result.courses.size} courses"

        dao.insertSnapshot(
            SyncSnapshotEntity(
                timestampEpochMs = System.currentTimeMillis(),
                overallSha256 = result.overallSha256,
                briefingJson = briefingJson
            )
        )

        if (notifyTelegramIfChanged && result.changedSinceLastSync && prefs.telegramEnabled) {
            sendTelegramMirror(briefing, result.urgentDeltaSummary)
        }

        runCatching { PulseWidget().updateAll(ctx.applicationContext) }

        SyncOutcome(
            briefing = briefing,
            changed = result.changedSinceLastSync,
            urgentSummary = result.urgentDeltaSummary,
            courseCount = result.courses.size,
            openAssignmentCount = result.assignments.count { it.submissionStatus == "NOT_SUBMITTED" },
            openVodCount = result.vods.count { it.attendanceStatus == "INCOMPLETE" }
        )
    }

    private fun sendTelegramMirror(briefing: DailyBriefing, delta: String?) {
        val token = prefs.telegramBotToken
        val chatId = prefs.telegramChatId
        if (token.isBlank() || chatId.isBlank()) return

        val msg = prefs.redactPii(buildString {
            appendLine("⚡ SEJONG PULSE UPDATE")
            appendLine(briefing.headline)
            appendLine()
            appendLine("Next 1 Thing: ${briefing.nextOneThing.titleEn}")
            appendLine("Starter (2m): ${briefing.nextOneThing.twoMinuteStarter}")
            appendLine("VODs: ${briefing.vodWatchPlan.suggestedSlot}")
            if (!delta.isNullOrBlank()) appendLine("\nDelta: $delta")
        }).take(900)

        val payload = JSONObject()
            .put("chat_id", chatId)
            .put("text", msg)
            .toString()

        val req = Request.Builder()
            .url("https://api.telegram.org/bot$token/sendMessage")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        runCatching { http.newCall(req).execute().close() }
    }
}
