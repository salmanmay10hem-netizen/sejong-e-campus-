package kr.ecampus.agent.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

enum class EnergyLevel(
    val id: String,
    val label: String,
    val shortLabel: String,
    val colorHex: Long,
    val subtitle: String
) {
    LOW_BATTERY(
        id = "LOW",
        label = "Brain Fog / Low",
        shortLabel = "Low Fog",
        colorHex = 0xFF64748B,
        subtitle = "10m VODs · Audio Overviews · Quick skims"
    ),
    STEADY(
        id = "STEADY",
        label = "Steady Cruise",
        shortLabel = "Steady",
        colorHex = 0xFF38BDF8,
        subtitle = "20m sprints · Flashcards · Outlines"
    ),
    HYPERFOCUS(
        id = "HYPERFOCUS",
        label = "Hyperfocus Mode",
        shortLabel = "Hyperfocus",
        colorHex = 0xFFA855F7,
        subtitle = "45m deep work · Coding · Essays"
    );

    companion object {
        fun fromId(id: String?): EnergyLevel =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true) }
                ?: STEADY
    }
}

@Serializable
data class MicroStep(
    val id: String,
    val text: String,
    val minutes: Int = 2,
    val done: Boolean = false
)

@Entity(tableName = "courses")
data class CourseEntity(
    @PrimaryKey val id: String,
    val nameKr: String,
    val nameEn: String,
    val professor: String? = null,
    val ecampusUrl: String,
    val accentColorHex: String = "#6366F1",
    val vodCompletionRate: Float = 1f,
    val lastSyncedEpoch: Long = System.currentTimeMillis()
)

@Entity(tableName = "assignments")
data class AssignmentEntity(
    @PrimaryKey val id: String,
    val courseId: String,
    val courseName: String,
    val titleKr: String,
    val titleEn: String,
    val descriptionEn: String? = null,
    val dueEpochMs: Long? = null,
    val dueText: String = "Check eCampus",
    val submissionStatus: String = "NOT_SUBMITTED", // NOT_SUBMITTED | SUBMITTED | LATE | GRADED
    val estimatedMinutes: Int = 25,
    val energyLevel: String = "STEADY", // LOW | STEADY | HYPERFOCUS
    val microStepsJson: String = "[]",
    val contentHash: String = "",
    val ecampusUrl: String = ""
)

@Entity(tableName = "vod_lectures")
data class VodLectureEntity(
    @PrimaryKey val id: String,
    val courseId: String,
    val courseName: String,
    val weekNumber: Int = 1,
    val titleKr: String,
    val titleEn: String,
    val durationSeconds: Int = 1800,
    val watchedSeconds: Int = 0,
    val attendanceStatus: String = "INCOMPLETE", // COMPLETE | INCOMPLETE | EXPIRED
    val cutoffEpochMs: Long? = null,
    val cutoffText: String = "Check attendance window",
    val ecampusUrl: String = ""
)

@Entity(tableName = "notices")
data class NoticeEntity(
    @PrimaryKey val id: String,
    val courseId: String,
    val courseName: String,
    val titleKr: String,
    val summaryEn: String,
    val category: String = "GENERAL", // EXAM | CANCELLED_CLASS | ASSIGNMENT | GENERAL
    val isUrgent: Boolean = false,
    val postedEpochMs: Long = System.currentTimeMillis(),
    val isRead: Boolean = false,
    val ecampusUrl: String = ""
)

@Entity(tableName = "study_blocks")
data class StudyBlockEntity(
    @PrimaryKey val id: String,
    val linkedEntityId: String? = null,
    val linkedEntityType: String = "CUSTOM", // ASSIGNMENT | VOD | EXAM_PREP | CUSTOM
    val title: String,
    val courseName: String = "Sejong Study",
    val startEpochMs: Long,
    val endEpochMs: Long,
    val energyLevel: String = "STEADY",
    val status: String = "PLANNED", // PLANNED | IN_PROGRESS | COMPLETED | RESCHEDULED
    val microFirstStep: String = "Open materials and breathe for 10 seconds",
    val googleCalendarEventId: String? = null
)

@Entity(tableName = "flashcards")
data class FlashcardEntity(
    @PrimaryKey val id: String,
    val courseId: String,
    val courseName: String,
    val frontPrompt: String,
    val backAnswer: String,
    val eli5Hint: String,
    val fsrsStability: Double = 1.0,
    val fsrsDifficulty: Double = 5.0,
    val nextReviewEpochMs: Long = System.currentTimeMillis(),
    val reps: Int = 0
)

@Entity(tableName = "brain_dumps")
data class BrainDumpEntity(
    @PrimaryKey val id: String,
    val rawText: String,
    val capturedEpochMs: Long = System.currentTimeMillis(),
    val processedByGemini: Boolean = false,
    val convertedTaskId: String? = null
)

@Entity(tableName = "sync_snapshots")
data class SyncSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampEpochMs: Long = System.currentTimeMillis(),
    val overallSha256: String,
    val briefingJson: String
)

@Serializable
data class NextOneThing(
    val taskId: String = "",
    val titleEn: String = "Sync your Sejong eCampus courses",
    val course: String = "Sejong Pulse",
    val dueInHuman: String = "Ready now",
    val twoMinuteStarter: String = "Tap Sync or load Demo Semester to get your Next 1 Thing.",
    val estimatedMinutes: Int = 10,
    val urgencyTier: String = "calm" // calm | soon | urgent | critical
)

@Serializable
data class VodWatchPlan(
    val unwatchedCount: Int = 0,
    val totalMinutesRemaining: Int = 0,
    val closestCutoffIso: String = "",
    val suggestedSlot: String = "All VOD attendance caught up"
)

@Serializable
data class TranslatedAlert(
    val course: String = "",
    val originalKr: String = "",
    val clearEn: String = "",
    val actionRequired: Boolean = false
)

@Serializable
data class DailyBriefing(
    val headline: String = "One calm step at a time.",
    val nextOneThing: NextOneThing = NextOneThing(),
    val vodWatchPlan: VodWatchPlan = VodWatchPlan(),
    val translatedAlerts: List<TranslatedAlert> = emptyList(),
    val encouragementNote: String = "Starting tiny beats planning perfectly."
)

data class MomentumStats(
    val xp: Int = 0,
    val streakDays: Int = 1,
    val restShieldsRemaining: Int = 2,
    val completedSparksToday: Int = 0
)

data class TutorMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis()
)
