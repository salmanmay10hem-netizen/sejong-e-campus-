package kr.ecampus.agent.data.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import kr.ecampus.agent.data.model.*

@Dao
interface PulseDao {
    // Courses
    @Query("SELECT * FROM courses ORDER BY vodCompletionRate ASC, nameEn ASC")
    fun observeCourses(): Flow<List<CourseEntity>>

    @Query("SELECT * FROM courses")
    suspend fun getCoursesOnce(): List<CourseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCourses(items: List<CourseEntity>)

    @Query("DELETE FROM courses")
    suspend fun clearCourses()

    // Assignments
    @Query("SELECT * FROM assignments ORDER BY CASE WHEN submissionStatus = 'NOT_SUBMITTED' THEN 0 WHEN submissionStatus = 'LATE' THEN 1 ELSE 2 END, COALESCE(dueEpochMs, 9999999999999) ASC")
    fun observeAssignments(): Flow<List<AssignmentEntity>>

    @Query("SELECT * FROM assignments")
    suspend fun getAssignmentsOnce(): List<AssignmentEntity>

    @Query("SELECT * FROM assignments WHERE id = :id LIMIT 1")
    suspend fun getAssignmentById(id: String): AssignmentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAssignments(items: List<AssignmentEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAssignment(item: AssignmentEntity)

    @Query("UPDATE assignments SET microStepsJson = :microStepsJson WHERE id = :id")
    suspend fun updateAssignmentMicroSteps(id: String, microStepsJson: String)

    @Query("UPDATE assignments SET submissionStatus = :status WHERE id = :id")
    suspend fun updateAssignmentStatus(id: String, status: String)

    @Query("DELETE FROM assignments")
    suspend fun clearAssignments()

    // VOD Lectures
    @Query("SELECT * FROM vod_lectures ORDER BY CASE WHEN attendanceStatus = 'INCOMPLETE' THEN 0 ELSE 1 END, COALESCE(cutoffEpochMs, 9999999999999) ASC")
    fun observeVods(): Flow<List<VodLectureEntity>>

    @Query("SELECT * FROM vod_lectures")
    suspend fun getVodsOnce(): List<VodLectureEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVods(items: List<VodLectureEntity>)

    @Query("UPDATE vod_lectures SET watchedSeconds = :watched, attendanceStatus = :status WHERE id = :id")
    suspend fun updateVodProgress(id: String, watched: Int, status: String)

    @Query("DELETE FROM vod_lectures")
    suspend fun clearVods()

    // Notices
    @Query("SELECT * FROM notices ORDER BY isUrgent DESC, postedEpochMs DESC")
    fun observeNotices(): Flow<List<NoticeEntity>>

    @Query("SELECT * FROM notices")
    suspend fun getNoticesOnce(): List<NoticeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotices(items: List<NoticeEntity>)

    @Query("UPDATE notices SET isRead = 1 WHERE id = :id")
    suspend fun markNoticeRead(id: String)

    @Query("DELETE FROM notices")
    suspend fun clearNotices()

    // Study Blocks (Liquid Planner)
    @Query("SELECT * FROM study_blocks ORDER BY startEpochMs ASC")
    fun observeStudyBlocks(): Flow<List<StudyBlockEntity>>

    @Query("SELECT * FROM study_blocks ORDER BY startEpochMs ASC")
    suspend fun getStudyBlocksOnce(): List<StudyBlockEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStudyBlocks(items: List<StudyBlockEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStudyBlock(item: StudyBlockEntity)

    @Query("UPDATE study_blocks SET status = :status WHERE id = :id")
    suspend fun updateStudyBlockStatus(id: String, status: String)

    @Query("DELETE FROM study_blocks WHERE id = :id")
    suspend fun deleteStudyBlock(id: String)

    @Query("DELETE FROM study_blocks")
    suspend fun clearStudyBlocks()

    // Flashcards (FSRS)
    @Query("SELECT * FROM flashcards ORDER BY nextReviewEpochMs ASC")
    fun observeFlashcards(): Flow<List<FlashcardEntity>>

    @Query("SELECT * FROM flashcards ORDER BY nextReviewEpochMs ASC")
    suspend fun getFlashcardsOnce(): List<FlashcardEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFlashcards(items: List<FlashcardEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFlashcard(item: FlashcardEntity)

    @Query("DELETE FROM flashcards")
    suspend fun clearFlashcards()

    // Brain Dump Parking Lot
    @Query("SELECT * FROM brain_dumps ORDER BY capturedEpochMs DESC")
    fun observeBrainDumps(): Flow<List<BrainDumpEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBrainDump(item: BrainDumpEntity)

    @Query("DELETE FROM brain_dumps WHERE id = :id")
    suspend fun deleteBrainDump(id: String)

    @Query("UPDATE brain_dumps SET processedByGemini = 1, convertedTaskId = :taskId WHERE id = :id")
    suspend fun markBrainDumpConverted(id: String, taskId: String)

    // Sync Snapshots
    @Query("SELECT * FROM sync_snapshots ORDER BY timestampEpochMs DESC LIMIT 1")
    fun observeLatestSnapshot(): Flow<SyncSnapshotEntity?>

    @Query("SELECT * FROM sync_snapshots ORDER BY timestampEpochMs DESC LIMIT 1")
    suspend fun getLatestSnapshotOnce(): SyncSnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(snapshot: SyncSnapshotEntity)
}
