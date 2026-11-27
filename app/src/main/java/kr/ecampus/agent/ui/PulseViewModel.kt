package kr.ecampus.agent.ui

import android.app.Application
import android.speech.tts.TextToSpeech
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kr.ecampus.agent.data.ai.*
import kr.ecampus.agent.data.db.DemoSemesterSeeder
import kr.ecampus.agent.data.db.PulseDatabase
import kr.ecampus.agent.data.model.*
import kr.ecampus.agent.data.prefs.SecurePrefs
import kr.ecampus.agent.data.sync.SyncRepository
import kr.ecampus.agent.data.sync.SyncWorker
import kr.ecampus.agent.ui.components.PulseTab
import kr.ecampus.agent.widget.PulseWidget
import java.util.Locale
import java.util.UUID

data class FocusSprintState(
    val linkedAssignmentId: String? = null,
    val taskTitle: String = "10m Frictionless Spark",
    val courseName: String = "Sejong Pulse",
    val totalSeconds: Int = 600,
    val remainingSeconds: Int = 600,
    val isRunning: Boolean = false,
    val completedJustNow: Boolean = false,
    val soundscape: SoundscapeMode = SoundscapeMode.SILENT
)

class PulseViewModel(app: Application) : AndroidViewModel(app) {

    private val ctx = app.applicationContext
    private val db = PulseDatabase.get(ctx)
    private val dao = db.dao()
    val prefs = SecurePrefs(ctx)
    private val gemini = GeminiEngine(prefs)
    private val syncRepo = SyncRepository(ctx)
    private val soundscapeEngine = SoundscapeEngine()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    val courses: StateFlow<List<CourseEntity>> = dao.observeCourses()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val assignments: StateFlow<List<AssignmentEntity>> = dao.observeAssignments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val vods: StateFlow<List<VodLectureEntity>> = dao.observeVods()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notices: StateFlow<List<NoticeEntity>> = dao.observeNotices()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val studyBlocks: StateFlow<List<StudyBlockEntity>> = dao.observeStudyBlocks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val flashcards: StateFlow<List<FlashcardEntity>> = dao.observeFlashcards()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val brainDumps: StateFlow<List<BrainDumpEntity>> = dao.observeBrainDumps()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _currentTab = MutableStateFlow(PulseTab.PULSE)
    val currentTab: StateFlow<PulseTab> = _currentTab

    private val _energyLevel = MutableStateFlow(prefs.energyLevel)
    val energyLevel: StateFlow<EnergyLevel> = _energyLevel

    private val _zenMode = MutableStateFlow(prefs.zenReducedMotion)
    val zenMode: StateFlow<Boolean> = _zenMode

    private val _momentum = MutableStateFlow(prefs.momentumStats())
    val momentum: StateFlow<MomentumStats> = _momentum

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing

    private val _syncStatus = MutableStateFlow(prefs.lastSyncStatus)
    val syncStatus: StateFlow<String> = _syncStatus

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage

    private val _focusState = MutableStateFlow(FocusSprintState())
    val focusState: StateFlow<FocusSprintState> = _focusState

    private val _tutorMessages = MutableStateFlow(
        listOf(
            TutorMessage(
                id = "welcome",
                isUser = false,
                text = "Hi! I'm Sejong Pulse. Ask me to explain a tough concept step-by-step, translate a Korean Coursemos notice, or break a scary assignment into tiny 2-minute sparks."
            )
        )
    )
    val tutorMessages: StateFlow<List<TutorMessage>> = _tutorMessages

    private val _tutorLoading = MutableStateFlow(false)
    val tutorLoading: StateFlow<Boolean> = _tutorLoading

    private val _audioOverviewScript = MutableStateFlow<String?>(null)
    val audioOverviewScript: StateFlow<String?> = _audioOverviewScript

    private val _isSpeakingAudio = MutableStateFlow(false)
    val isSpeakingAudio: StateFlow<Boolean> = _isSpeakingAudio

    private val _audioSpeed = MutableStateFlow(1.15f)
    val audioSpeed: StateFlow<Float> = _audioSpeed

    private val _examWarRoom = MutableStateFlow<String?>(null)
    val examWarRoom: StateFlow<String?> = _examWarRoom

    private val _showSettings = MutableStateFlow(false)
    val showSettings: StateFlow<Boolean> = _showSettings

    private val _showWebViewLogin = MutableStateFlow(false)
    val showWebViewLogin: StateFlow<Boolean> = _showWebViewLogin

    private val _showBrainDump = MutableStateFlow(false)
    val showBrainDump: StateFlow<Boolean> = _showBrainDump

    private var timerJob: Job? = null

    /** Live reactive DailyBriefing automatically re-routed whenever energy or Room data changes! */
    val briefing: StateFlow<DailyBriefing> = combine(
        assignments,
        vods,
        notices,
        energyLevel
    ) { a, v, n, e ->
        gemini.buildLocalBriefing(a, v, n, e)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DailyBriefing())

    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private fun observeBriefingForWidget() {
        viewModelScope.launch {
            briefing.debounce(800).collect { b ->
                prefs.lastBriefingJson = json.encodeToString(b)
                runCatching { PulseWidget().updateAll(ctx) }
            }
        }
    }

    init {
        tts = TextToSpeech(ctx) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
                ttsReady = true
            }
        }
        observeBriefingForWidget()
    }

    fun selectTab(tab: PulseTab) {
        _currentTab.value = tab
    }

    fun setEnergyLevel(level: EnergyLevel) {
        prefs.energyLevel = level
        _energyLevel.value = level
    }

    fun toggleZenMode() {
        val next = !_zenMode.value
        prefs.zenReducedMotion = next
        _zenMode.value = next
    }

    fun setShowSettings(open: Boolean) { _showSettings.value = open }
    fun setShowWebViewLogin(open: Boolean) { _showWebViewLogin.value = open }
    fun setShowBrainDump(open: Boolean) { _showBrainDump.value = open }
    fun clearBanner() { _bannerMessage.value = null }

    fun saveSettings(
        studentId: String,
        studentPw: String,
        geminiApiKey: String,
        telegramEnabled: Boolean,
        telegramToken: String,
        telegramChatId: String
    ) {
        prefs.studentId = studentId
        prefs.studentPw = studentPw
        prefs.geminiApiKey = geminiApiKey
        prefs.telegramEnabled = telegramEnabled
        prefs.telegramBotToken = telegramToken
        prefs.telegramChatId = telegramChatId
        if (prefs.canSync()) SyncWorker.schedule(ctx)
        _showSettings.value = false
        _bannerMessage.value = "Settings encrypted & saved."
    }

    fun onWebViewCookiesCaptured(cookieHeader: String) {
        prefs.sessionCookieHeader = cookieHeader
        _showWebViewLogin.value = false
        SyncWorker.schedule(ctx)
        _bannerMessage.value = "Sejong session captured! Syncing courses now…"
        syncNow()
    }

    fun syncNow() {
        if (_isSyncing.value) return
        if (!prefs.canSync()) {
            _showSettings.value = true
            _bannerMessage.value = "Sign in via Sejong WebView or enter your credentials first."
            return
        }
        _isSyncing.value = true
        _bannerMessage.value = null
        viewModelScope.launch {
            runCatching { syncRepo.runFullSync(notifyTelegramIfChanged = true) }
                .onSuccess { out ->
                    _syncStatus.value = "Synced · ${out.courseCount} courses"
                    _bannerMessage.value = "Synced ${out.courseCount} courses · ${out.openAssignmentCount} open assignments · ${out.openVodCount} VODs"
                }
                .onFailure { err ->
                    _syncStatus.value = "Sync needs attention"
                    _bannerMessage.value = err.message ?: "Sync failed"
                }
            _isSyncing.value = false
        }
    }

    fun loadDemoSemester() {
        viewModelScope.launch {
            DemoSemesterSeeder.seed(dao)
            _syncStatus.value = "Demo Semester Active"
            _showSettings.value = false
            _bannerMessage.value = "Loaded realistic Sejong Demo Semester — explore every ADHD flow!"
        }
    }

    // --- Micro-Steps & Assignments ---
    fun parseMicroSteps(raw: String): List<MicroStep> =
        runCatching { json.decodeFromString<List<MicroStep>>(raw) }.getOrDefault(emptyList())

    fun decomposeAssignment(assignment: AssignmentEntity, ultraTiny: Boolean = false) {
        viewModelScope.launch {
            _bannerMessage.value = if (ultraTiny) "Shrinking Step 1 to under 60 seconds…" else "Breaking into 5-min Micro-Sparks…"
            val steps = gemini.decomposeAssignment(assignment, ultraTiny)
            dao.updateAssignmentMicroSteps(assignment.id, json.encodeToString(steps))
            _bannerMessage.value = "Micro-Sparks updated for ${assignment.titleEn}"
        }
    }

    fun toggleMicroStep(assignment: AssignmentEntity, stepId: String) {
        viewModelScope.launch {
            val steps = parseMicroSteps(assignment.microStepsJson).map {
                if (it.id == stepId) it.copy(done = !it.done) else it
            }
            dao.updateAssignmentMicroSteps(assignment.id, json.encodeToString(steps))
            if (steps.firstOrNull { it.id == stepId }?.done == true) {
                _momentum.value = prefs.awardMomentum(15)
            }
        }
    }

    fun markAssignmentSubmitted(assignment: AssignmentEntity) {
        viewModelScope.launch {
            val next = if (assignment.submissionStatus == "SUBMITTED") "NOT_SUBMITTED" else "SUBMITTED"
            dao.updateAssignmentStatus(assignment.id, next)
            if (next == "SUBMITTED") {
                _momentum.value = prefs.awardMomentum(60, incrementSpark = true)
                _bannerMessage.value = "Momentum +60 XP! Marked '${assignment.titleEn}' submitted."
            }
        }
    }

    fun toggleVodComplete(vod: VodLectureEntity) {
        viewModelScope.launch {
            val nextComplete = vod.attendanceStatus != "COMPLETE"
            dao.updateVodProgress(
                id = vod.id,
                watched = if (nextComplete) vod.durationSeconds else 0,
                status = if (nextComplete) "COMPLETE" else "INCOMPLETE"
            )
            if (nextComplete) {
                _momentum.value = prefs.awardMomentum(35)
                _bannerMessage.value = "VOD attendance logged (+35 XP)!"
            }
        }
    }

    // --- Liquid Planner ---
    fun reflowMyDay(includeVods: Boolean = false) {
        viewModelScope.launch {
            val updated = gemini.reflowLiquidSchedule(
                existingBlocks = studyBlocks.value,
                assignments = assignments.value,
                vods = vods.value,
                includeVods = includeVods
            )
            dao.clearStudyBlocks()
            dao.upsertStudyBlocks(updated)
            _bannerMessage.value = if (includeVods) {
                "Slotted unwatched VODs & reflowed your day smoothly with 10m buffers."
            } else {
                "Day reflowed cleanly — zero guilt, sleep hours protected."
            }
        }
    }

    fun toggleStudyBlockDone(block: StudyBlockEntity) {
        viewModelScope.launch {
            val next = if (block.status == "COMPLETED") "PLANNED" else "COMPLETED"
            dao.updateStudyBlockStatus(block.id, next)
            if (next == "COMPLETED") {
                _momentum.value = prefs.awardMomentum(40, incrementSpark = true)
            }
        }
    }

    fun deleteStudyBlock(blockId: String) {
        viewModelScope.launch { dao.deleteStudyBlock(blockId) }
    }

    // --- Focus Sprint Studio ---
    fun launchFocusSpark(
        assignmentId: String? = null,
        title: String? = null,
        course: String? = null,
        durationMinutes: Int = 10
    ) {
        val next = briefing.value.nextOneThing
        val targetId = assignmentId ?: next.taskId.takeIf { it.isNotBlank() }
        val targetTitle = title ?: next.titleEn
        val targetCourse = course ?: next.course
        timerJob?.cancel()
        val secs = durationMinutes * 60
        _focusState.value = _focusState.value.copy(
            linkedAssignmentId = targetId,
            taskTitle = targetTitle,
            courseName = targetCourse,
            totalSeconds = secs,
            remainingSeconds = secs,
            isRunning = true,
            completedJustNow = false
        )
        _currentTab.value = PulseTab.FOCUS
        startTimerLoop()
    }

    fun setFocusPresetMinutes(minutes: Int) {
        timerJob?.cancel()
        val secs = minutes * 60
        _focusState.value = _focusState.value.copy(
            totalSeconds = secs,
            remainingSeconds = secs,
            isRunning = false,
            completedJustNow = false
        )
    }

    fun toggleFocusTimer() {
        val cur = _focusState.value
        if (cur.isRunning) {
            timerJob?.cancel()
            _focusState.value = cur.copy(isRunning = false)
        } else {
            val resetRem = if (cur.remainingSeconds <= 0) cur.totalSeconds else cur.remainingSeconds
            _focusState.value = cur.copy(remainingSeconds = resetRem, isRunning = true, completedJustNow = false)
            startTimerLoop()
        }
    }

    fun extendHyperfocusTenMinutes() {
        val cur = _focusState.value
        _focusState.value = cur.copy(
            totalSeconds = cur.totalSeconds + 600,
            remainingSeconds = cur.remainingSeconds + 600,
            isRunning = true,
            completedJustNow = false
        )
        startTimerLoop()
    }

    fun setSoundscape(mode: SoundscapeMode) {
        soundscapeEngine.setMode(mode)
        _focusState.value = _focusState.value.copy(soundscape = mode)
    }

    fun speakBodyDoubleKickoff() {
        val cur = _focusState.value
        val line = "Hey, I'm right here with you. For the next ${cur.totalSeconds / 60} minutes, our only goal is ${cur.taskTitle}. Start tiny — let's go!"
        speakOut(line, 1.05f)
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (_focusState.value.isRunning && _focusState.value.remainingSeconds > 0) {
                delay(1000L)
                val nextRem = (_focusState.value.remainingSeconds - 1).coerceAtLeast(0)
                if (nextRem == 0) {
                    _focusState.value = _focusState.value.copy(
                        remainingSeconds = 0,
                        isRunning = false,
                        completedJustNow = true
                    )
                    _momentum.value = prefs.awardMomentum(50, incrementSpark = true)
                    break
                } else {
                    _focusState.value = _focusState.value.copy(remainingSeconds = nextRem)
                }
            }
        }
    }

    // --- Distraction Brain Dump Parking Lot ---
    fun addBrainDump(text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            dao.insertBrainDump(
                BrainDumpEntity(
                    id = "bd_${UUID.randomUUID().toString().take(8)}",
                    rawText = clean
                )
            )
            _bannerMessage.value = "Parked safely in Brain Dump — back to flow!"
        }
    }

    fun convertBrainDumpToTask(dump: BrainDumpEntity) {
        viewModelScope.launch {
            val taskId = "a_bd_${UUID.randomUUID().toString().take(6)}"
            val newAssign = AssignmentEntity(
                id = taskId,
                courseId = "personal",
                courseName = "Brain Dump Task",
                titleKr = dump.rawText,
                titleEn = dump.rawText,
                dueText = "Flexible",
                submissionStatus = "NOT_SUBMITTED",
                estimatedMinutes = 15,
                energyLevel = _energyLevel.value.id,
                microStepsJson = json.encodeToString(
                    listOf(
                        MicroStep("s1", "Do the first 2-minute piece of: ${dump.rawText.take(32)}", 2, false),
                        MicroStep("s2", "Finish and check off!", 10, false)
                    )
                )
            )
            dao.upsertAssignment(newAssign)
            dao.markBrainDumpConverted(dump.id, taskId)
            _bannerMessage.value = "Converted Brain Dump into an actionable task."
        }
    }

    fun deleteBrainDump(id: String) {
        viewModelScope.launch { dao.deleteBrainDump(id) }
    }

    // --- Gemini Tutor Lab, Audio Overview, FSRS Flashcards, Exam War Room ---
    fun askTutor(question: String) {
        val clean = question.trim()
        if (clean.isBlank() || _tutorLoading.value) return
        _tutorMessages.value = _tutorMessages.value + TutorMessage(UUID.randomUUID().toString(), true, clean)
        _tutorLoading.value = true
        viewModelScope.launch {
            val reply = gemini.askSocraticTutor(clean, courses.value, assignments.value, notices.value)
            _tutorMessages.value = _tutorMessages.value + TutorMessage(UUID.randomUUID().toString(), false, reply)
            _tutorLoading.value = false
        }
    }

    fun generateAndPlayAudioOverview() {
        viewModelScope.launch {
            _tutorLoading.value = true
            val script = gemini.generateAudioOverviewScript(courses.value, assignments.value, vods.value, notices.value)
            _audioOverviewScript.value = script
            _tutorLoading.value = false
            speakOut(script, _audioSpeed.value)
        }
    }

    fun toggleAudioOverviewPlayback() {
        if (_isSpeakingAudio.value) {
            tts?.stop()
            _isSpeakingAudio.value = false
        } else {
            val script = _audioOverviewScript.value
            if (script.isNullOrBlank()) generateAndPlayAudioOverview()
            else speakOut(script, _audioSpeed.value)
        }
    }

    fun cycleAudioSpeed() {
        val speeds = listOf(1.0f, 1.25f, 1.5f, 2.0f)
        val idx = speeds.indexOfFirst { kotlin.math.abs(it - _audioSpeed.value) < 0.05f }
        val next = speeds[(idx + 1) % speeds.size]
        _audioSpeed.value = next
        if (_isSpeakingAudio.value) {
            _audioOverviewScript.value?.let { speakOut(it, next) }
        }
    }

    private fun speakOut(text: String, rate: Float) {
        if (!ttsReady) return
        tts?.setSpeechRate(rate)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "sejong_pulse_audio")
        _isSpeakingAudio.value = true
    }

    fun reviewFlashcard(card: FlashcardEntity, rating: FsrsRating) {
        viewModelScope.launch {
            val updated = FsrsScheduler.review(card, rating)
            dao.upsertFlashcard(updated)
            if (rating == FsrsRating.GOOD) {
                _momentum.value = prefs.awardMomentum(10)
            }
        }
    }

    fun generateFlashcards() {
        viewModelScope.launch {
            _tutorLoading.value = true
            val cards = gemini.generateFlashcardsFromCourses(courses.value, assignments.value)
            dao.upsertFlashcards(cards)
            _tutorLoading.value = false
            _bannerMessage.value = "Generated ${cards.size} fresh FSRS active-recall flashcards!"
        }
    }

    fun buildExamWarRoom() {
        viewModelScope.launch {
            _tutorLoading.value = true
            _examWarRoom.value = gemini.generateExamWarRoom(courses.value, assignments.value, vods.value)
            _tutorLoading.value = false
        }
    }

    fun buildGeminiShareText(extraQuestion: String? = null): String =
        gemini.buildGeminiAppSharePrompt(
            briefing = briefing.value,
            assignments = assignments.value,
            vods = vods.value,
            notices = notices.value,
            extraQuestion = extraQuestion
        )

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        soundscapeEngine.stop()
        tts?.stop()
        tts?.shutdown()
    }
}
