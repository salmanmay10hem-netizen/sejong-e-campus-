package kr.ecampus.agent.data.ai

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kr.ecampus.agent.data.model.*
import kr.ecampus.agent.data.prefs.SecurePrefs
import kr.ecampus.agent.data.sync.KoreanAcademicGlossary
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID
import java.util.concurrent.TimeUnit

data class GeminiApiResult(
    val text: String?,
    val error: String? = null,
    val latencyMs: Long = 0L,
    val modelUsed: String = ""
)

/**
 * Dual-Mode Gemini AI & ADHD Cognitive Engine v2.5:
 * - Direct Gemini 2.5 Flash & 2.5 Pro REST API (text + multimodal vision + multi-turn history + live connection test)
 * - Automatic PII redaction (strips student IDs, Korean phone numbers, emails)
 * - Seamless zero-key fallback + direct Gemini App / Gemini Web bridge + Clipboard Reply Importer
 */
class GeminiEngine(private val prefs: SecurePrefs) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(50, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mediaJson = "application/json; charset=utf-8".toMediaType()

    private fun extractCleanJson(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith("```")) {
            return trimmed
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
        }
        return trimmed
    }

    private suspend fun callGeminiDetailed(
        model: String,
        systemInstruction: String,
        userPrompt: String,
        history: List<TutorMessage> = emptyList(),
        imageJpegBytes: ByteArray? = null,
        expectJson: Boolean = false
    ): GeminiApiResult = withContext(Dispatchers.IO) {
        val apiKey = prefs.geminiApiKey
        if (apiKey.isBlank()) return@withContext GeminiApiResult(null, "No Gemini API key configured")

        val startMs = System.currentTimeMillis()
        val contentsArray = JSONArray()

        // Include recent multi-turn conversation history when present
        history.takeLast(8).forEach { msg ->
            contentsArray.put(
                JSONObject()
                    .put("role", if (msg.isUser) "user" else "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", prefs.redactPii(msg.text))))
            )
        }

        val currentParts = JSONArray().apply {
            put(JSONObject().put("text", prefs.redactPii(userPrompt)))
            if (imageJpegBytes != null && imageJpegBytes.isNotEmpty()) {
                val b64 = Base64.encodeToString(imageJpegBytes, Base64.NO_WRAP)
                put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject()
                            .put("mime_type", "image/jpeg")
                            .put("data", b64)
                    )
                )
            }
        }
        contentsArray.put(JSONObject().put("role", "user").put("parts", currentParts))

        val payload = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
            )
            put("contents", contentsArray)
            if (expectJson) {
                put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
            }
        }

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(mediaJson))
            .build()

        runCatching {
            http.newCall(req).execute().use { resp ->
                val latency = System.currentTimeMillis() - startMs
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val apiMsg = runCatching {
                        JSONObject(body).optJSONObject("error")?.optString("message")
                    }.getOrNull()
                    return@use GeminiApiResult(
                        text = null,
                        error = apiMsg?.ifBlank { "HTTP ${resp.code}" } ?: "HTTP ${resp.code}",
                        latencyMs = latency,
                        modelUsed = model
                    )
                }
                val root = JSONObject(body)
                val text = root.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text")
                    ?.trim()
                GeminiApiResult(text = text, error = null, latencyMs = latency, modelUsed = model)
            }
        }.getOrElse { err ->
            GeminiApiResult(
                text = null,
                error = err.message ?: "Network error reaching Gemini",
                latencyMs = System.currentTimeMillis() - startMs,
                modelUsed = model
            )
        }
    }

    /** Verifies the user's Gemini API key live and returns latency + model confirmation. */
    suspend fun testConnection(): GeminiApiResult {
        val model = prefs.geminiPreferredModel
        val res = callGeminiDetailed(
            model = model,
            systemInstruction = "Reply in 5 words or fewer confirming Sejong Pulse is connected.",
            userPrompt = "Ping from Sejong Pulse Android app."
        )
        prefs.geminiVerified = (res.text != null && res.error == null)
        return res
    }

    /** 1) Daily Executive Briefing ("Next 1 Thing" Anchor) */
    suspend fun buildDailyBriefing(
        assignments: List<AssignmentEntity>,
        vods: List<VodLectureEntity>,
        notices: List<NoticeEntity>,
        energy: EnergyLevel
    ): DailyBriefing {
        val fallback = buildLocalBriefing(assignments, vods, notices, energy)
        if (!prefs.hasGeminiKey()) return fallback

        val summaryContext = buildString {
            appendLine("Current Energy Mode: ${energy.label}")
            appendLine("Pending Assignments:")
            assignments.filter { it.submissionStatus == "NOT_SUBMITTED" }.take(6).forEach {
                appendLine("- id=${it.id} | ${it.courseName} | ${it.titleEn} (${it.titleKr}) | due=${it.dueText} | est=${it.estimatedMinutes}m")
            }
            appendLine("Incomplete VODs:")
            vods.filter { it.attendanceStatus == "INCOMPLETE" }.take(6).forEach {
                val rem = ((it.durationSeconds - it.watchedSeconds).coerceAtLeast(0)) / 60
                appendLine("- ${it.courseName} | ${it.titleEn} | remaining=${rem}m | cutoff=${it.cutoffText}")
            }
            appendLine("Recent Notices:")
            notices.take(5).forEach {
                appendLine("- ${it.courseName} | ${it.titleKr} | ${it.summaryEn}")
            }
        }

        val system = """
            You are Sejong Pulse, an ADHD-specialized Chief-of-Staff AI for a Sejong University student.
            Translate Coursemos Korean academic jargon into crystal-clear, punchy English.
            Never overwhelm the student with long walls of text.
            Pick ONE single 'Next 1 Thing' matched to their current energy state with a 2-minute frictionless starter step.
            Match tone: warm, sharp, zero-guilt, action-first.
            Output STRICT JSON with keys:
            headline, nextOneThing{taskId,titleEn,course,dueInHuman,twoMinuteStarter,estimatedMinutes,urgencyTier},
            vodWatchPlan{unwatchedCount,totalMinutesRemaining,closestCutoffIso,suggestedSlot},
            translatedAlerts[{course,originalKr,clearEn,actionRequired}], encouragementNote.
        """.trimIndent()

        val res = callGeminiDetailed(prefs.geminiPreferredModel, system, summaryContext, expectJson = true)
        val raw = res.text ?: return fallback
        return runCatching { json.decodeFromString<DailyBriefing>(extractCleanJson(raw)) }.getOrElse { fallback }
    }

    fun buildLocalBriefing(
        assignments: List<AssignmentEntity>,
        vods: List<VodLectureEntity>,
        notices: List<NoticeEntity>,
        energy: EnergyLevel
    ): DailyBriefing {
        val openAssignments = assignments.filter { it.submissionStatus == "NOT_SUBMITTED" || it.submissionStatus == "LATE" }
        val openVods = vods.filter { it.attendanceStatus == "INCOMPLETE" }
        val totalVodMins = openVods.sumOf { ((it.durationSeconds - it.watchedSeconds).coerceAtLeast(0) + 59) / 60 }

        val pickedAssignment = when (energy) {
            EnergyLevel.LOW_BATTERY -> openAssignments.firstOrNull { it.energyLevel == "LOW" }
                ?: openAssignments.minByOrNull { it.estimatedMinutes }
            EnergyLevel.STEADY -> openAssignments.firstOrNull { it.energyLevel == "STEADY" }
                ?: openAssignments.firstOrNull()
            EnergyLevel.HYPERFOCUS -> openAssignments.firstOrNull { it.energyLevel == "HYPERFOCUS" }
                ?: openAssignments.maxByOrNull { it.estimatedMinutes }
        }

        val nextOne = when {
            energy == EnergyLevel.LOW_BATTERY && openVods.isNotEmpty() && (pickedAssignment == null || pickedAssignment.estimatedMinutes > 20) -> {
                val v = openVods.first()
                val rem = ((v.durationSeconds - v.watchedSeconds).coerceAtLeast(0) + 59) / 60
                NextOneThing(
                    taskId = v.id,
                    titleEn = "Watch ${v.titleEn} (${rem}m left)",
                    course = v.courseName,
                    dueInHuman = v.cutoffText,
                    twoMinuteStarter = "Put on headphones and play the first 5 minutes at 1.25x.",
                    estimatedMinutes = rem.coerceAtMost(20),
                    urgencyTier = KoreanAcademicGlossary.urgencyTier(v.cutoffEpochMs)
                )
            }
            pickedAssignment != null -> {
                val steps = runCatching { json.decodeFromString<List<MicroStep>>(pickedAssignment.microStepsJson) }
                    .getOrDefault(emptyList())
                val firstStep = steps.firstOrNull { !it.done }?.text
                    ?: "Open the prompt and type just the title (2 mins)."
                NextOneThing(
                    taskId = pickedAssignment.id,
                    titleEn = pickedAssignment.titleEn,
                    course = pickedAssignment.courseName,
                    dueInHuman = KoreanAcademicGlossary.formatDueInHuman(pickedAssignment.dueEpochMs, pickedAssignment.dueText),
                    twoMinuteStarter = firstStep,
                    estimatedMinutes = pickedAssignment.estimatedMinutes,
                    urgencyTier = KoreanAcademicGlossary.urgencyTier(pickedAssignment.dueEpochMs)
                )
            }
            else -> NextOneThing(
                taskId = "",
                titleEn = "You're clear — take a guilt-free breather",
                course = "Sejong Pulse",
                dueInHuman = "No urgent deadlines",
                twoMinuteStarter = "Sync Sejong eCampus or load Demo Semester to preview your study flow.",
                estimatedMinutes = 5,
                urgencyTier = "calm"
            )
        }

        val alerts = notices.take(3).map {
            TranslatedAlert(
                course = it.courseName,
                originalKr = it.titleKr,
                clearEn = it.summaryEn,
                actionRequired = it.isUrgent
            )
        }

        val headline = when {
            openAssignments.isEmpty() && openVods.isEmpty() -> "Clear horizon — zero urgent eCampus items right now."
            openAssignments.isNotEmpty() && openVods.isNotEmpty() ->
                "${openAssignments.size} open assignments · ${totalVodMins}m of VOD left — focus on 1 thing."
            openAssignments.isNotEmpty() ->
                "${openAssignments.size} assignment${if (openAssignments.size > 1) "s" else ""} open — start tiny with Step 1."
            else ->
                "${openVods.size} VOD lecture${if (openVods.size > 1) "s" else ""} (${totalVodMins}m) left before cutoff."
        }

        return DailyBriefing(
            headline = headline,
            nextOneThing = nextOne,
            vodWatchPlan = VodWatchPlan(
                unwatchedCount = openVods.size,
                totalMinutesRemaining = totalVodMins,
                closestCutoffIso = openVods.firstOrNull()?.cutoffText ?: "",
                suggestedSlot = KoreanAcademicGlossary.formatVodBudgetSubway(totalVodMins)
            ),
            translatedAlerts = alerts,
            encouragementNote = when (energy) {
                EnergyLevel.LOW_BATTERY -> "Low-battery wins still count. Two minutes is a real victory."
                EnergyLevel.STEADY -> "Momentum comes after starting, never before."
                EnergyLevel.HYPERFOCUS -> "Lock in for one clean sprint — protect your focus bubble."
            }
        )
    }

    /** 2) 5-Minute Micro-Spark Assignment Decomposer (+ Make Step 1 Even Smaller!) */
    suspend fun decomposeAssignment(
        assignment: AssignmentEntity,
        ultraTiny: Boolean = false
    ): List<MicroStep> {
        val system = """
            Break this university assignment into 4 to 6 tiny, concrete steps for a student experiencing executive dysfunction.
            Step 1 MUST take under 2 minutes and require zero deep thinking (e.g., 'Open blank doc and type title').
            ${if (ultraTiny) "MAKE STEP 1 ULTRA-TINY (under 60 seconds, near-zero friction)." else ""}
            Keep every step under 12 words. Estimate realistic minutes per step.
            Output STRICT JSON array of objects: [{"id":"s1","text":"...","minutes":2,"done":false}]
        """.trimIndent()

        val prompt = "Course: ${assignment.courseName}\nTitle: ${assignment.titleEn}\nKorean: ${assignment.titleKr}\nDetails: ${assignment.descriptionEn.orEmpty()}"
        val res = callGeminiDetailed(prefs.geminiPreferredModel, system, prompt, expectJson = true)
        res.text?.let { raw ->
            runCatching { json.decodeFromString<List<MicroStep>>(extractCleanJson(raw)) }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }
                ?.let { return it }
        }

        return if (ultraTiny) {
            listOf(
                MicroStep("u1", "Just open a blank document and save it as '${assignment.courseName.take(16)}'", 1, false),
                MicroStep("u2", "Copy-paste the assignment title at the very top", 1, false),
                MicroStep("u3", "Write 3 messy bullet keywords — no full sentences yet", 3, false),
                MicroStep("u4", "Expand just bullet #1 into two short lines", 5, false),
                MicroStep("u5", "Check rubric & submit draft to Coursemos", 4, false)
            )
        } else {
            listOf(
                MicroStep("m1", "Open '${assignment.titleEn.take(28)}' and create blank file", 2, false),
                MicroStep("m2", "Skim Korean prompt & write 3 key deliverables", 4, false),
                MicroStep("m3", "Draft messy first section (10m Spark timer)", 10, false),
                MicroStep("m4", "Fill remaining bullets without perfectionism", 8, false),
                MicroStep("m5", "Export file and upload on Sejong eCampus", 3, false)
            )
        }
    }

    /** 3) Zero-Guilt Liquid Rescheduler */
    fun reflowLiquidSchedule(
        existingBlocks: List<StudyBlockEntity>,
        assignments: List<AssignmentEntity>,
        vods: List<VodLectureEntity>,
        includeVods: Boolean = false
    ): List<StudyBlockEntity> {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply {
            timeInMillis = now + TimeUnit.MINUTES.toMillis(15)
            val min = get(Calendar.MINUTE)
            val rounded = ((min + 14) / 15) * 15
            set(Calendar.MINUTE, rounded)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (get(Calendar.HOUR_OF_DAY) >= 23 || get(Calendar.HOUR_OF_DAY) < 8) {
                if (get(Calendar.HOUR_OF_DAY) >= 23) add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 9)
                set(Calendar.MINUTE, 0)
            }
        }

        val completed = existingBlocks.filter { it.status == "COMPLETED" }
        val toReflow = existingBlocks.filter { it.status != "COMPLETED" }.toMutableList()

        if (toReflow.isEmpty()) {
            assignments.filter { it.submissionStatus == "NOT_SUBMITTED" }.take(3).forEach { a ->
                toReflow += StudyBlockEntity(
                    id = "blk_${a.id}",
                    linkedEntityId = a.id,
                    linkedEntityType = "ASSIGNMENT",
                    title = "Spark: ${a.titleEn}",
                    courseName = a.courseName,
                    startEpochMs = now,
                    endEpochMs = now + TimeUnit.MINUTES.toMillis(a.estimatedMinutes.coerceIn(15, 45).toLong()),
                    energyLevel = a.energyLevel,
                    status = "PLANNED",
                    microFirstStep = "Start with Step 1 (2 mins)"
                )
            }
        }

        if (includeVods) {
            val linkedIds = toReflow.mapNotNull { it.linkedEntityId }.toSet()
            vods.filter { it.attendanceStatus == "INCOMPLETE" && it.id !in linkedIds }.forEach { v ->
                val remMin = ((v.durationSeconds - v.watchedSeconds).coerceAtLeast(600) + 59) / 60
                toReflow += StudyBlockEntity(
                    id = "blk_${v.id}",
                    linkedEntityId = v.id,
                    linkedEntityType = "VOD",
                    title = "Watch VOD: ${v.titleEn}",
                    courseName = v.courseName,
                    startEpochMs = now,
                    endEpochMs = now + TimeUnit.MINUTES.toMillis(remMin.coerceIn(15, 45).toLong()),
                    energyLevel = "LOW",
                    status = "PLANNED",
                    microFirstStep = "Play at 1.25x with headphones"
                )
            }
        }

        val result = completed.toMutableList()
        var cursorMs = cal.timeInMillis
        for (blk in toReflow) {
            val durMs = (blk.endEpochMs - blk.startEpochMs).coerceIn(
                TimeUnit.MINUTES.toMillis(15),
                TimeUnit.MINUTES.toMillis(50)
            )
            val checkCal = Calendar.getInstance().apply { timeInMillis = cursorMs }
            if (checkCal.get(Calendar.HOUR_OF_DAY) >= 23) {
                checkCal.add(Calendar.DAY_OF_YEAR, 1)
                checkCal.set(Calendar.HOUR_OF_DAY, 9)
                checkCal.set(Calendar.MINUTE, 0)
                cursorMs = checkCal.timeInMillis
            }
            val newEnd = cursorMs + durMs
            result += blk.copy(
                startEpochMs = cursorMs,
                endEpochMs = newEnd,
                status = if (blk.startEpochMs < now) "RESCHEDULED" else "PLANNED"
            )
            cursorMs = newEnd + TimeUnit.MINUTES.toMillis(10)
        }
        return result.sortedBy { it.startEpochMs }
    }

    /** 4) Audio Overview Script Generator (NotebookLM-style conversational script for TTS) */
    suspend fun generateAudioOverviewScript(
        courses: List<CourseEntity>,
        assignments: List<AssignmentEntity>,
        vods: List<VodLectureEntity>,
        notices: List<NoticeEntity>
    ): String {
        val context = buildString {
            appendLine("Courses: ${courses.joinToString { it.nameEn }}")
            assignments.filter { it.submissionStatus == "NOT_SUBMITTED" }.take(4).forEach {
                appendLine("Assignment: ${it.courseName} - ${it.titleEn} (${it.dueText})")
            }
            vods.filter { it.attendanceStatus == "INCOMPLETE" }.take(4).forEach {
                appendLine("Unwatched VOD: ${it.courseName} - ${it.titleEn} (${it.cutoffText})")
            }
            notices.take(3).forEach {
                appendLine("Notice: ${it.courseName} - ${it.summaryEn}")
            }
        }

        val system = """
            Create an engaging, warm, spoken 2-to-4 minute Audio Overview podcast script for an ADHD Sejong University student listening while walking to campus.
            No markdown bullets, no emojis, just natural spoken sentences with clear signposting:
            1) Quick reassuring intro
            2) The single most important task today and its tiny 2-minute first step
            3) Unwatched VOD attendance check
            4) Key Korean notice highlights in plain English
            5) Calm encouraging sign-off.
        """.trimIndent()

        callGeminiDetailed(prefs.geminiPreferredModel, system, context).text?.let { return it }

        val topAssign = assignments.firstOrNull { it.submissionStatus == "NOT_SUBMITTED" }
        val openVods = vods.filter { it.attendanceStatus == "INCOMPLETE" }
        val vodMins = openVods.sumOf { ((it.durationSeconds - it.watchedSeconds).coerceAtLeast(0) + 59) / 60 }
        return buildString {
            append("Hey! Welcome to your Sejong Pulse Audio Overview. Take one slow breath — you do not have to tackle everything at once today. ")
            if (topAssign != null) {
                append("Your single highest-impact task right now is ${topAssign.titleEn} for ${topAssign.courseName}, which is ${topAssign.dueText}. ")
                append("Forget finishing the whole thing right now. Your only job for the first two minutes is to open a blank file and type the title. ")
            } else {
                append("Good news: you have no urgent unsubmitted assignments right now. ")
            }
            if (openVods.isNotEmpty()) {
                append("For video attendance, you have ${openVods.size} unwatched lectures totaling about $vodMins minutes. ")
                append("Try knocking out ${openVods.first().titleEn} during your next subway ride at 1.25x speed. ")
            }
            notices.firstOrNull { it.isUrgent }?.let { n ->
                append("Quick heads up from ${n.courseName}: ${n.summaryEn}. ")
            }
            append("Remember, tiny starts build real momentum. Whenever you are ready, tap Start 10-minute Spark and let's knock out step one together.")
        }
    }

    /** 5) FSRS Flashcard Generator */
    suspend fun generateFlashcardsFromCourses(
        courses: List<CourseEntity>,
        assignments: List<AssignmentEntity>
    ): List<FlashcardEntity> {
        val now = System.currentTimeMillis()
        val ctx = buildString {
            courses.forEach { appendLine("Course: ${it.nameEn} (${it.nameKr})") }
            assignments.take(5).forEach { appendLine("Topic: ${it.titleEn} - ${it.descriptionEn.orEmpty()}") }
        }
        val system = """
            Generate 4 concise active-recall flashcards for a Sejong University student based on these courses and topics.
            Output STRICT JSON array: [{"courseName":"...","frontPrompt":"...","backAnswer":"...","eli5Hint":"..."}]
        """.trimIndent()
        val res = callGeminiDetailed(prefs.geminiPreferredModel, system, ctx, expectJson = true)
        res.text?.let { raw ->
            runCatching {
                val arr = JSONArray(extractCleanJson(raw))
                List(arr.length()) { i ->
                    val o = arr.getJSONObject(i)
                    FlashcardEntity(
                        id = "fc_${UUID.randomUUID().toString().take(8)}",
                        courseId = courses.firstOrNull()?.id ?: "gen",
                        courseName = o.optString("courseName", "Sejong Study"),
                        frontPrompt = o.optString("frontPrompt"),
                        backAnswer = o.optString("backAnswer"),
                        eli5Hint = o.optString("eli5Hint", "Think of it like an everyday real-world example."),
                        nextReviewEpochMs = now
                    )
                }
            }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return it }
        }

        val cName = courses.firstOrNull()?.nameEn ?: "Sejong Core Study"
        return listOf(
            FlashcardEntity(
                id = "fc_${UUID.randomUUID().toString().take(8)}",
                courseId = courses.firstOrNull()?.id ?: "gen",
                courseName = cName,
                frontPrompt = "What Korean Coursemos tag means a hard deadline with no grace period?",
                backAnswer = "마감 (마감 일시) — Hard Submission Deadline. Always verify whether 지각 (late submission) is permitted.",
                eli5Hint = "When you see 마감 on Coursemos, treat it like a closing subway door — submit 30 minutes early!",
                nextReviewEpochMs = now
            ),
            FlashcardEntity(
                id = "fc_${UUID.randomUUID().toString().take(8)}",
                courseId = courses.firstOrNull()?.id ?: "gen",
                courseName = cName,
                frontPrompt = "What is the difference between 휴강 and 보강 in Sejong notices?",
                backAnswer = "휴강 = Class Cancelled (freed time!). 보강 = Make-up Class (rescheduled session or replacement VOD).",
                eli5Hint = "휴강 = 'whew, free block!'; 보강 = 'bonus/make-up class later'.",
                nextReviewEpochMs = now
            )
        )
    }

    /** 6) Multi-turn Socratic Guided Tutor + Korean Translator */
    suspend fun askSocraticTutor(
        question: String,
        history: List<TutorMessage>,
        courses: List<CourseEntity>,
        assignments: List<AssignmentEntity>,
        notices: List<NoticeEntity>
    ): GeminiApiResult {
        val ctx = buildString {
            appendLine("[Sejong Student Context]")
            appendLine("Courses: ${courses.joinToString { it.nameEn }}")
            appendLine("Open Assignments: ${assignments.filter { it.submissionStatus == "NOT_SUBMITTED" }.joinToString { "${it.titleEn} (${it.dueText})" }}")
            appendLine("Notices: ${notices.take(3).joinToString { it.summaryEn }}")
            appendLine("\n[Student Message]\n$question")
        }
        val system = """
            You are Sejong Pulse, a warm LearnLM-style Socratic tutor for an ADHD university student at Sejong University.
            Avoid walls of text. Use short punchy bullets, vivid analogies, and end with ONE gentle guiding question or tiny 2-minute next step.
            If the student pasted Korean Coursemos text, translate it cleanly into natural English and extract exact deadlines & action items.
        """.trimIndent()

        if (prefs.hasGeminiKey()) {
            val res = callGeminiDetailed(
                model = prefs.geminiPreferredModel,
                systemInstruction = system,
                userPrompt = ctx,
                history = history
            )
            if (res.text != null) {
                prefs.geminiVerified = true
                return res
            }
            if (res.error != null) {
                return GeminiApiResult(
                    text = "⚠️ Gemini API returned an error: ${res.error}\n\nTip: Tap 'Connect Gemini' above to verify your API key, or tap 'Send to Gemini App' to use your Google AI Pro subscription directly.",
                    error = res.error
                )
            }
        }

        val translated = KoreanAcademicGlossary.translateAcademicText(question)
        val hasKorean = question.any { it in '\uAC00'..'\uD7A3' }
        val local = buildString {
            if (hasKorean) {
                appendLine("🇰🇷 → 🇬🇧 Glossary Translation")
                appendLine(translated)
                appendLine()
            }
            appendLine("⚡ ADHD Socratic Starter")
            appendLine("1. Anchor: Pick just one small piece of this question to solve in 5 minutes.")
            appendLine("2. Open Tasks: ${assignments.count { it.submissionStatus == "NOT_SUBMITTED" }} open assignments synced.")
            appendLine("3. Connect Your Gemini: Tap 'Connect Gemini' above (free AI Studio API key OR 1-tap direct Gemini Pro App launch) for full AI tutoring!")
        }
        return GeminiApiResult(text = local)
    }

    /** 7) Multimodal Vision Analyzer (Snap whiteboard, handout, or Korean Coursemos screenshot) */
    suspend fun analyzeImageWithGemini(
        jpegBytes: ByteArray,
        note: String = "Translate any Korean academic text, explain key concepts clearly for an ADHD student, and list any deadlines or 2-minute next steps."
    ): GeminiApiResult {
        if (!prefs.hasGeminiKey()) {
            return GeminiApiResult(
                text = "📸 Image captured! Add a free Gemini API key in 'Connect Gemini' for instant in-app Vision analysis, OR tap 'Send to Gemini App' to analyze it in your Gemini Pro app.",
                error = "NO_API_KEY"
            )
        }
        val system = """
            You are Sejong Pulse Vision, an ADHD-friendly academic tutor for a Sejong University student.
            Analyze the photo/screenshot (Korean whiteboard, lecture slide, Coursemos notice, or math/coding problem).
            Output crisp scannable sections:
            1) Clear English Translation / Summary
            2) Key Takeaway in 1 sentence
            3) Action Items & Deadlines (if any)
            4) Tiny 2-minute next step.
        """.trimIndent()
        return callGeminiDetailed(
            model = "gemini-2.5-flash",
            systemInstruction = system,
            userPrompt = note,
            imageJpegBytes = jpegBytes
        )
    }

    /** 8) Exam War Room Roadmap Generator */
    suspend fun generateExamWarRoom(
        courses: List<CourseEntity>,
        assignments: List<AssignmentEntity>,
        vods: List<VodLectureEntity>
    ): String {
        val ctx = buildString {
            appendLine("Courses: ${courses.joinToString { "${it.nameEn} (VOD ${(it.vodCompletionRate * 100).toInt()}%)" }}")
            appendLine("Assignments: ${assignments.joinToString { it.titleEn }}")
            appendLine("VODs: ${vods.joinToString { it.titleEn }}")
        }
        val system = """
            Build a calm, 7-day ADHD-friendly Exam War Room roadmap (중간고사/기말고사) grouped by high-impact chapters,
            with 25-minute sprint blocks, active-recall checkpoints, and zero-guilt buffer days. Keep it crisp and scannable.
        """.trimIndent()

        callGeminiDetailed(prefs.geminiPreferredModel, system, ctx).text?.let { return it }

        return buildString {
            appendLine("🛡️ 7-Day Exam War Room (ADHD-Safe)")
            appendLine()
            appendLine("• Days 1–2 (Low Friction): Finish all ${vods.count { it.attendanceStatus == "INCOMPLETE" }} unwatched VODs at 1.25x & tag confusing slides.")
            appendLine("• Days 3–4 (Active Recall): Run 15-min FSRS flashcard decks per course — focus on weak topics first.")
            appendLine("• Days 5–6 (Mock Sprints): 2 × 25-min timed practice problem sprints per subject with 10-min breaks.")
            appendLine("• Day 7 (Calm Buffer): Light Audio Overview listen + early sleep before exam.")
        }
    }

    /** 9) Parses bulleted/numbered replies copied back from the user's Gemini Pro app into MicroSteps */
    fun parseImportedGeminiSteps(pastedText: String): List<MicroStep> {
        val lines = pastedText.lines()
            .map { it.trim() }
            .filter { it.length >= 6 }
            .map { it.replace(Regex("""^(\d+[.)]\s*|[-*•⚡✅]+\s*)"""), "").trim() }
            .filter { it.isNotBlank() && !it.startsWith("http") }
            .take(6)

        if (lines.isEmpty()) return emptyList()
        return lines.mapIndexed { idx, line ->
            val mins = Regex("""(\d+)\s*(?:m|min|mins|분)""").find(line)?.groupValues?.get(1)?.toIntOrNull()
                ?: if (idx == 0) 2 else 5
            MicroStep(
                id = "imp_${idx + 1}_${UUID.randomUUID().toString().take(4)}",
                text = line.take(88),
                minutes = mins.coerceIn(1, 30),
                done = false
            )
        }
    }

    /** Builds a zero-PII prompt for 1-tap direct launch into the user's Gemini app or Gemini Web. */
    fun buildGeminiAppSharePrompt(
        briefing: DailyBriefing,
        assignments: List<AssignmentEntity>,
        vods: List<VodLectureEntity>,
        notices: List<NoticeEntity>,
        extraQuestion: String? = null
    ): String = prefs.redactPii(buildString {
        appendLine("You are Sejong Pulse, my ADHD-specialized Chief-of-Staff & Socratic tutor at Sejong University.")
        appendLine("Translate any Korean Coursemos jargon clearly, avoid walls of text, and give me tiny 2-to-10 minute numbered micro-steps.")
        appendLine()
        appendLine("HEADLINE: ${briefing.headline}")
        appendLine("NEXT 1 THING: ${briefing.nextOneThing.titleEn} (${briefing.nextOneThing.course}) — ${briefing.nextOneThing.dueInHuman}")
        appendLine("VOD BUDGET: ${briefing.vodWatchPlan.suggestedSlot}")
        if (assignments.isNotEmpty()) {
            appendLine("\nASSIGNMENTS:")
            assignments.take(8).forEach {
                appendLine("- [${it.submissionStatus}] ${it.courseName}: ${it.titleEn} (KR: ${it.titleKr}) | ${it.dueText}")
            }
        }
        if (vods.isNotEmpty()) {
            appendLine("\nVOD LECTURES:")
            vods.filter { it.attendanceStatus == "INCOMPLETE" }.take(8).forEach {
                val rem = ((it.durationSeconds - it.watchedSeconds).coerceAtLeast(0)) / 60
                appendLine("- [INCOMPLETE ${rem}m left] ${it.courseName}: ${it.titleEn} | ${it.cutoffText}")
            }
        }
        if (notices.isNotEmpty()) {
            appendLine("\nNOTICES:")
            notices.take(5).forEach {
                appendLine("- [${it.category}] ${it.courseName}: ${it.titleKr}")
            }
        }
        if (!extraQuestion.isNullOrBlank()) {
            appendLine("\nMY QUESTION:\n$extraQuestion")
        } else {
            appendLine("\nReply with a short numbered checklist (5 tiny steps, Step 1 under 2 mins) so I can copy & import it straight back into Sejong Pulse!")
        }
    })
}
