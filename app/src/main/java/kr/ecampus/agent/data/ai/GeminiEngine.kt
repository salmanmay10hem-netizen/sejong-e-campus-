package kr.ecampus.agent.data.ai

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

/**
 * Dual-Mode Gemini AI & ADHD Cognitive Engine:
 * - When an optional Gemini API key is saved in EncryptedSharedPreferences:
 *   calls Gemini 2.5 Flash / Gemini 2.5 Pro with strict JSON output & automatic PII redaction.
 * - When no API key is configured:
 *   runs a smart, zero-cost deterministic ADHD cognitive engine + prepares rich prompts for
 *   1-tap sharing to the user's installed Gemini app (Google AI Pro).
 */
class GeminiEngine(private val prefs: SecurePrefs) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mediaJson = "application/json; charset=utf-8".toMediaType()

    private suspend fun callGemini(
        model: String,
        systemInstruction: String,
        userPrompt: String,
        expectJson: Boolean = false
    ): String? = withContext(Dispatchers.IO) {
        val apiKey = prefs.geminiApiKey
        if (apiKey.isBlank()) return@withContext null

        val safePrompt = prefs.redactPii(userPrompt)
        val payload = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", safePrompt)))
                )
            )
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
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                val root = JSONObject(body)
                root.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text")
                    ?.trim()
            }
        }.getOrNull()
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

        val raw = callGemini("gemini-2.5-flash", system, summaryContext, expectJson = true)
            ?: return fallback
        return runCatching { json.decodeFromString<DailyBriefing>(raw) }.getOrElse { fallback }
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

        // Route best Next 1 Thing based on ADHD Energy State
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
        val raw = callGemini("gemini-2.5-flash", system, prompt, expectJson = true)
        if (raw != null) {
            runCatching { json.decodeFromString<List<MicroStep>>(raw) }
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

    /** 3) Zero-Guilt Liquid Rescheduler (reflows skipped/planned blocks into open daytime slots with 10m buffers) */
    fun reflowLiquidSchedule(
        existingBlocks: List<StudyBlockEntity>,
        assignments: List<AssignmentEntity>,
        vods: List<VodLectureEntity>,
        includeVods: Boolean = false
    ): List<StudyBlockEntity> {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply {
            timeInMillis = now + TimeUnit.MINUTES.toMillis(15)
            // Snap to next 15-minute mark
            val min = get(Calendar.MINUTE)
            val rounded = ((min + 14) / 15) * 15
            set(Calendar.MINUTE, rounded)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            // Protect sleep hours (23:30 - 08:00)
            if (get(Calendar.HOUR_OF_DAY) >= 23 || get(Calendar.HOUR_OF_DAY) < 8) {
                if (get(Calendar.HOUR_OF_DAY) >= 23) add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 9)
                set(Calendar.MINUTE, 0)
            }
        }

        val completed = existingBlocks.filter { it.status == "COMPLETED" }
        val toReflow = existingBlocks.filter { it.status != "COMPLETED" }.toMutableList()

        // If empty, auto-seed from open assignments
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
            // Keep outside sleep window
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
            // Insert 10-minute ADHD recovery buffer between sprints
            cursorMs = newEnd + TimeUnit.MINUTES.toMillis(10)
        }
        return result.sortedBy { it.startEpochMs }
    }

    /** 4) Audio Overview Script Generator (NotebookLM-style 4-minute conversational script for TTS) */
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

        callGemini("gemini-2.5-flash", system, context, expectJson = false)?.let { return it }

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

    /** 5) FSRS Flashcard Generator from Courses & Assignments */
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
        val raw = callGemini("gemini-2.5-flash", system, ctx, expectJson = true)
        if (raw != null) {
            runCatching {
                val arr = JSONArray(raw)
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

    /** 6) Socratic Guided Tutor + Korean Translator */
    suspend fun askSocraticTutor(
        question: String,
        courses: List<CourseEntity>,
        assignments: List<AssignmentEntity>,
        notices: List<NoticeEntity>
    ): String {
        val ctx = buildString {
            appendLine("Student's Courses: ${courses.joinToString { it.nameEn }}")
            appendLine("Open Assignments: ${assignments.filter { it.submissionStatus == "NOT_SUBMITTED" }.joinToString { "${it.titleEn} (${it.dueText})" }}")
            appendLine("Notices: ${notices.take(3).joinToString { it.summaryEn }}")
            appendLine("\nStudent Question: $question")
        }
        val system = """
            You are Sejong Pulse, a warm LearnLM-style Socratic tutor for an ADHD university student.
            Avoid walls of text. Use short punchy bullets, analogies, and end with ONE gentle guiding question or tiny 2-minute next step.
            If the student pasted Korean Coursemos text, translate it cleanly into English and extract exact action items.
        """.trimIndent()

        callGemini("gemini-2.5-pro", system, ctx, expectJson = false)?.let { return it }

        val translated = KoreanAcademicGlossary.translateAcademicText(question)
        val hasKorean = question.any { it in '\uAC00'..'\uD7A3' }
        return buildString {
            if (hasKorean) {
                appendLine("🇰🇷 → 🇬🇧 **Glossary Translation**")
                appendLine(translated)
                appendLine()
            }
            appendLine("⚡ **ADHD Socratic Breakdown**")
            appendLine("1. **Tiny Anchor**: Pick just one small piece of this question to solve in 5 minutes.")
            appendLine("2. **Check Your Context**: You currently have ${assignments.count { it.submissionStatus == "NOT_SUBMITTED" }} open assignments.")
            appendLine("3. **Next Step**: Add a Gemini API key in Settings for live Gemini 2.5 Pro tutoring, OR tap **Share to Gemini App** below to run this exact prompt in your Google AI Pro app!")
        }
    }

    /** 7) Exam War Room Roadmap Generator */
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

        callGemini("gemini-2.5-pro", system, ctx, expectJson = false)?.let { return it }

        return buildString {
            appendLine("🛡️ **7-Day Exam War Room (ADHD-Safe)**")
            appendLine()
            appendLine("• **Days 1–2 (Low Friction)**: Finish all ${vods.count { it.attendanceStatus == "INCOMPLETE" }} unwatched VODs at 1.25x & tag confusing slides.")
            appendLine("• **Days 3–4 (Active Recall)**: Run 15-min FSRS flashcard decks per course — focus on weak topics first.")
            appendLine("• **Days 5–6 (Mock Sprints)**: 2 × 25-min timed practice problem sprints per subject with 10-min breaks.")
            appendLine("• **Day 7 (Calm Buffer)**: Light Audio Overview listen + early sleep before exam.")
        }
    }

    /** Builds a zero-PII prompt for 1-tap sharing to the user's installed Gemini app (Google AI Pro). */
    fun buildGeminiAppSharePrompt(
        briefing: DailyBriefing,
        assignments: List<AssignmentEntity>,
        vods: List<VodLectureEntity>,
        notices: List<NoticeEntity>,
        extraQuestion: String? = null
    ): String = prefs.redactPii(buildString {
        appendLine("You are Sejong Pulse, my ADHD-specialized Chief-of-Staff & Socratic tutor at Sejong University.")
        appendLine("Translate any Korean Coursemos jargon clearly, avoid overwhelming walls of text, and give me tiny 2-to-10 minute action steps.")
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
            appendLine("\nPlease give me: (1) My exact Next 1 Thing with a 2-minute starter step, (2) Any urgent Korean notice translations, (3) A zero-guilt schedule for today.")
        }
    })
}
