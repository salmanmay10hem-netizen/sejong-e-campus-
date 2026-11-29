package kr.ecampus.agent.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kr.ecampus.agent.data.model.*
import java.util.Calendar
import java.util.concurrent.TimeUnit

@Database(
    entities = [
        CourseEntity::class,
        AssignmentEntity::class,
        VodLectureEntity::class,
        NoticeEntity::class,
        StudyBlockEntity::class,
        FlashcardEntity::class,
        BrainDumpEntity::class,
        SyncSnapshotEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class PulseDatabase : RoomDatabase() {
    abstract fun dao(): PulseDao

    companion object {
        @Volatile
        private var INSTANCE: PulseDatabase? = null

        fun get(context: Context): PulseDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PulseDatabase::class.java,
                    "sejong_pulse.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
    }
}

object DemoSemesterSeeder {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun seed(dao: PulseDao) {
        val now = System.currentTimeMillis()
        val hour = TimeUnit.HOURS.toMillis(1)
        val day = TimeUnit.DAYS.toMillis(1)

        val courses = listOf(
            CourseEntity(
                id = "c_101",
                nameKr = "호텔경영학원론",
                nameEn = "Principles of Hospitality Management",
                professor = "Prof. Kim",
                ecampusUrl = "https://ecampus.sejong.ac.kr/course/view.php?id=101",
                accentColorHex = "#6366F1",
                vodCompletionRate = 0.85f,
                lastSyncedEpoch = now
            ),
            CourseEntity(
                id = "c_102",
                nameKr = "여가와 사회학",
                nameEn = "Leisure & Sociology",
                professor = "Prof. Park",
                ecampusUrl = "https://ecampus.sejong.ac.kr/course/view.php?id=102",
                accentColorHex = "#22D3EE",
                vodCompletionRate = 0.62f,
                lastSyncedEpoch = now
            ),
            CourseEntity(
                id = "c_103",
                nameKr = "한국어표현 2",
                nameEn = "Korean Language Expression 2",
                professor = "Prof. Lee",
                ecampusUrl = "https://ecampus.sejong.ac.kr/course/view.php?id=103",
                accentColorHex = "#A855F7",
                vodCompletionRate = 1.0f,
                lastSyncedEpoch = now
            ),
            CourseEntity(
                id = "c_104",
                nameKr = "관광서비스운영론",
                nameEn = "Tourism & Service Operations",
                professor = "Prof. Choi",
                ecampusUrl = "https://ecampus.sejong.ac.kr/course/view.php?id=104",
                accentColorHex = "#F59E0B",
                vodCompletionRate = 0.78f,
                lastSyncedEpoch = now
            )
        )

        val assignments = listOf(
            AssignmentEntity(
                id = "a_1",
                courseId = "c_101",
                courseName = "Principles of Hospitality Management",
                titleKr = "[과제] 럭셔리 브랜드 인플루언서 마케팅 발표자료",
                titleEn = "[Assignment] Luxury Brand Influencer Strategy Deck",
                descriptionEn = "Prepare a 6-slide strategy deck covering brand positioning, creator tiers, and KPI metrics. Submit PDF on Coursemos.",
                dueEpochMs = now + 9 * hour + 20 * 60_000L,
                dueText = "Due in 9h 20m",
                submissionStatus = "NOT_SUBMITTED",
                estimatedMinutes = 35,
                energyLevel = "STEADY",
                microStepsJson = json.encodeToString(
                    listOf(
                        MicroStep("s1", "Create blank deck and type title slide", 2, false),
                        MicroStep("s2", "Pick 1 luxury hotel brand and paste 3 facts", 5, false),
                        MicroStep("s3", "Bullet 3 influencer tier ideas on Slide 3", 8, false),
                        MicroStep("s4", "Add 2 simple KPI metrics (reach & bookings)", 8, false),
                        MicroStep("s5", "Export PDF and upload to Coursemos", 4, false)
                    )
                ),
                contentHash = "demo_a1",
                ecampusUrl = "https://ecampus.sejong.ac.kr/mod/assign/view.php?id=501"
            ),
            AssignmentEntity(
                id = "a_2",
                courseId = "c_102",
                courseName = "Leisure & Sociology",
                titleKr = "[과제] 도시 이동성과 관광 교통 성찰 에세이",
                titleEn = "[Assignment] Urban Mobility & Tourist Transit Reflection",
                descriptionEn = "Write a 500-word reflection analyzing Seoul subway accessibility for international visitors.",
                dueEpochMs = now + 2 * day + 4 * hour,
                dueText = "Due in 2d 4h",
                submissionStatus = "NOT_SUBMITTED",
                estimatedMinutes = 40,
                energyLevel = "HYPERFOCUS",
                microStepsJson = json.encodeToString(
                    listOf(
                        MicroStep("s1", "Open doc and write 1-sentence thesis", 2, false),
                        MicroStep("s2", "List 2 Seoul transit observations from experience", 6, false),
                        MicroStep("s3", "Draft body paragraphs without editing yet", 15, false),
                        MicroStep("s4", "Quick grammar pass and submit on eCampus", 7, false)
                    )
                ),
                contentHash = "demo_a2",
                ecampusUrl = "https://ecampus.sejong.ac.kr/mod/assign/view.php?id=502"
            ),
            AssignmentEntity(
                id = "a_3",
                courseId = "c_103",
                courseName = "Korean Language Expression 2",
                titleKr = "[과제] 11과 쓰기 워크시트 제출",
                titleEn = "[Assignment] Unit 11 Writing Worksheet Submission",
                descriptionEn = "Complete sentences 1–8 using -는 편이다 grammar pattern and attach photo/PDF.",
                dueEpochMs = now + 4 * day,
                dueText = "Due in 4d",
                submissionStatus = "NOT_SUBMITTED",
                estimatedMinutes = 15,
                energyLevel = "LOW",
                microStepsJson = json.encodeToString(
                    listOf(
                        MicroStep("s1", "Download Unit 11 worksheet PDF", 2, false),
                        MicroStep("s2", "Fill in sentences 1 to 4 first", 6, false),
                        MicroStep("s3", "Finish sentences 5 to 8 and upload", 7, false)
                    )
                ),
                contentHash = "demo_a3",
                ecampusUrl = "https://ecampus.sejong.ac.kr/mod/assign/view.php?id=503"
            )
        )

        val vods = listOf(
            VodLectureEntity(
                id = "v_1",
                courseId = "c_102",
                courseName = "Leisure & Sociology",
                weekNumber = 12,
                titleKr = "12주차 동영상 — 대중교통과 도시 관광 패턴",
                titleEn = "Week 12 VOD — Public Transport & Urban Tourism Patterns",
                durationSeconds = 2100, // 35m
                watchedSeconds = 420,   // 7m watched -> 28m left
                attendanceStatus = "INCOMPLETE",
                cutoffEpochMs = now + 1 * day + 6 * hour,
                cutoffText = "Cutoff Sunday 23:59 KST",
                ecampusUrl = "https://ecampus.sejong.ac.kr/mod/vod/view.php?id=801"
            ),
            VodLectureEntity(
                id = "v_2",
                courseId = "c_104",
                courseName = "Tourism & Service Operations",
                weekNumber = 12,
                titleKr = "12주차 동영상 — 수익관리(Revenue Management) 기초",
                titleEn = "Week 12 VOD — Revenue Management Fundamentals",
                durationSeconds = 1680, // 28m
                watchedSeconds = 0,
                attendanceStatus = "INCOMPLETE",
                cutoffEpochMs = now + 3 * day,
                cutoffText = "Cutoff Tuesday 23:59 KST",
                ecampusUrl = "https://ecampus.sejong.ac.kr/mod/vod/view.php?id=802"
            ),
            VodLectureEntity(
                id = "v_3",
                courseId = "c_101",
                courseName = "Principles of Hospitality Management",
                weekNumber = 11,
                titleKr = "11주차 — 럭셔리 고객 경험 & 미스터리 오딧",
                titleEn = "Week 11 — Luxury Guest Experience & Mystery Audits",
                durationSeconds = 1800,
                watchedSeconds = 1800,
                attendanceStatus = "COMPLETE",
                cutoffEpochMs = now - day,
                cutoffText = "Attendance Complete",
                ecampusUrl = "https://ecampus.sejong.ac.kr/mod/vod/view.php?id=803"
            )
        )

        val notices = listOf(
            NoticeEntity(
                id = "n_1",
                courseId = "c_104",
                courseName = "Tourism & Service Operations",
                titleKr = "[공지] 목요일 오전 10시 강의 휴강 및 보강 안내",
                summaryEn = "Class Cancelled (휴강): Thursday 10 AM lecture is cancelled — freed 2 hours! Make-up video will be posted next week.",
                category = "CANCELLED_CLASS",
                isUrgent = true,
                postedEpochMs = now - 2 * hour,
                isRead = false,
                ecampusUrl = "https://ecampus.sejong.ac.kr/mod/ubboard/view.php?id=901"
            ),
            NoticeEntity(
                id = "n_2",
                courseId = "c_103",
                courseName = "Korean Language Expression 2",
                titleKr = "[공지] 기말고사 범위 및 11과 피드백 업로드",
                summaryEn = "Final Exam (기말고사) scope covers Units 8–12. Unit 11 feedback comments are now visible on eCampus.",
                category = "EXAM",
                isUrgent = true,
                postedEpochMs = now - 5 * hour,
                isRead = false,
                ecampusUrl = "https://ecampus.sejong.ac.kr/mod/ubboard/view.php?id=902"
            )
        )

        val cal = Calendar.getInstance().apply {
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val baseHour = cal.timeInMillis

        val blocks = listOf(
            StudyBlockEntity(
                id = "b_1",
                linkedEntityId = "a_1",
                linkedEntityType = "ASSIGNMENT",
                title = "10m Spark: Luxury Influencer Deck",
                courseName = "Principles of Hospitality Management",
                startEpochMs = baseHour + hour,
                endEpochMs = baseHour + hour + 25 * 60_000L,
                energyLevel = "STEADY",
                status = "PLANNED",
                microFirstStep = "Create blank deck and type title slide"
            ),
            StudyBlockEntity(
                id = "b_2",
                linkedEntityId = "v_1",
                linkedEntityType = "VOD",
                title = "Watch Week 12 VOD (28m left)",
                courseName = "Leisure & Sociology",
                startEpochMs = baseHour + 2 * hour,
                endEpochMs = baseHour + 2 * hour + 30 * 60_000L,
                energyLevel = "LOW",
                status = "PLANNED",
                microFirstStep = "Watch at 1.25x on subway or with tea"
            ),
            StudyBlockEntity(
                id = "b_3",
                linkedEntityId = "a_2",
                linkedEntityType = "ASSIGNMENT",
                title = "Urban Mobility Reflection Outline",
                courseName = "Leisure & Sociology",
                startEpochMs = baseHour + 4 * hour,
                endEpochMs = baseHour + 4 * hour + 35 * 60_000L,
                energyLevel = "HYPERFOCUS",
                status = "PLANNED",
                microFirstStep = "Write 1-sentence thesis in a fresh doc"
            )
        )

        val flashcards = listOf(
            FlashcardEntity(
                id = "f_1",
                courseId = "c_104",
                courseName = "Tourism & Service Operations",
                frontPrompt = "What is RevPAR in Hotel Revenue Management?",
                backAnswer = "Revenue Per Available Room = ADR (Average Daily Rate) × Occupancy Rate, or Total Room Revenue ÷ Total Available Rooms.",
                eli5Hint = "Imagine a 10-room hotel where 5 rooms sell for $100. Total money is $500 across 10 rooms, so each room earned $50 on average — that's RevPAR!",
                fsrsStability = 1.2,
                fsrsDifficulty = 4.5,
                nextReviewEpochMs = now - 60_000L
            ),
            FlashcardEntity(
                id = "f_2",
                courseId = "c_101",
                courseName = "Principles of Hospitality Management",
                frontPrompt = "Why do luxury hospitality brands prefer micro-influencers over mega-celebrities?",
                backAnswer = "Higher niche trust, stronger engagement rate per dollar, and tighter alignment with curated guest lifestyles.",
                eli5Hint = "A trusted foodie friend recommending a hidden boutique hotel feels way more believable than a billboard ad.",
                fsrsStability = 1.5,
                fsrsDifficulty = 4.0,
                nextReviewEpochMs = now - 30_000L
            ),
            FlashcardEntity(
                id = "f_3",
                courseId = "c_103",
                courseName = "Korean Language Expression 2",
                frontPrompt = "How is '-는 편이다' used in Korean?",
                backAnswer = "Softens a statement to mean 'tends to / is on the ... side' (e.g., 일찍 일어나는 편이에요 = I tend to wake up early).",
                eli5Hint = "Instead of saying 'I am 100% X', it's like saying 'I lean toward X' — super polite and natural in Korean.",
                fsrsStability = 1.0,
                fsrsDifficulty = 5.0,
                nextReviewEpochMs = now
            )
        )

        dao.clearCourses()
        dao.clearAssignments()
        dao.clearVods()
        dao.clearNotices()
        dao.clearStudyBlocks()
        dao.clearFlashcards()

        dao.upsertCourses(courses)
        dao.upsertAssignments(assignments)
        dao.upsertVods(vods)
        dao.upsertNotices(notices)
        dao.upsertStudyBlocks(blocks)
        dao.upsertFlashcards(flashcards)
    }
}
