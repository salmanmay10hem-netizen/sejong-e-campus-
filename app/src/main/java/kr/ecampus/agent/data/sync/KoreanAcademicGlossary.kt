package kr.ecampus.agent.data.sync

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Built-in Sejong University Coursemos Korean academic glossary,
 * offline contextual translator, and deadline/duration parser.
 */
object KoreanAcademicGlossary {

    val glossary: LinkedHashMap<String, String> = linkedMapOf(
        "제출완료" to "Submitted",
        "미제출" to "Not Submitted Yet",
        "조별과제" to "Group Project",
        "팀플" to "Group Project",
        "중간고사" to "Midterm Exam",
        "기말고사" to "Final Exam",
        "공지사항" to "Official Course Notice",
        "강의자료" to "Lecture Slides / Materials",
        "출석 인정 기간" to "Attendance Recognition Window",
        "마감 일시" to "Hard Deadline",
        "남은 시간" to "Time Remaining",
        "동영상" to "VOD Lecture",
        "과제" to "Assignment",
        "출석" to "Attendance",
        "지각" to "Late Attendance",
        "결석" to "Absent",
        "휴강" to "Class Cancelled",
        "보강" to "Make-up Class",
        "마감" to "Hard Deadline",
        "퀴즈" to "Online Quiz",
        "공지" to "Notice",
        "주차" to " Week",
        "완료" to "Complete",
        "미완료" to "Incomplete",
        "토론" to "Discussion",
        "시험" to "Exam"
    )

    fun translateAcademicText(raw: String): String {
        if (raw.isBlank()) return ""
        var out = raw.trim()
        // Convert "12주차" -> "Week 12"
        out = out.replace(Regex("""(\d+)\s*주차""")) { "Week ${it.groupValues[1]}" }
        // Convert "11과" -> "Unit 11"
        out = out.replace(Regex("""(\d+)\s*과\b""")) { "Unit ${it.groupValues[1]}" }
        // Apply glossary replacements (longest keys first)
        for ((kr, en) in glossary) {
            if (out.contains(kr)) {
                out = out.replace(kr, en)
            }
        }
        return out.replace(Regex("""\s{2,}"""), " ").trim()
    }

    fun classifyNoticeCategory(text: String): Pair<String, Boolean> {
        val lower = text.lowercase()
        return when {
            "휴강" in text || "보강" in text || "cancel" in lower -> "CANCELLED_CLASS" to true
            "중간고사" in text || "기말고사" in text || "시험" in text || "exam" in lower || "midterm" in lower || "final" in lower -> "EXAM" to true
            "과제" in text || "마감" in text || "제출" in text || "assignment" in lower || "deadline" in lower -> "ASSIGNMENT" to true
            else -> "GENERAL" to false
        }
    }

    fun parseKoreanDueEpoch(text: String): Long? {
        if (text.isBlank()) return null
        val tz = TimeZone.getTimeZone("Asia/Seoul")
        // Match yyyy-MM-dd HH:mm or yyyy.MM.dd HH:mm
        Regex("""(20\d{2})[-./](\d{1,2})[-./](\d{1,2})(?:\s+(\d{1,2}):(\d{2}))?""").find(text)?.let { m ->
            val y = m.groupValues[1].toInt()
            val mo = m.groupValues[2].toInt() - 1
            val d = m.groupValues[3].toInt()
            val h = m.groupValues[4].toIntOrNull() ?: 23
            val min = m.groupValues[5].toIntOrNull() ?: 59
            return Calendar.getInstance(tz).apply {
                set(y, mo, d, h, min, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
        // Match 2026년 11월 29일 23:59 or 11월 29일
        Regex("""(?:(20\d{2})\s*년\s*)?(\d{1,2})\s*월\s*(\d{1,2})\s*일(?:\s*(\d{1,2}):(\d{2}))?""").find(text)?.let { m ->
            val nowCal = Calendar.getInstance(tz)
            val y = m.groupValues[1].toIntOrNull() ?: nowCal.get(Calendar.YEAR)
            val mo = m.groupValues[2].toInt() - 1
            val d = m.groupValues[3].toInt()
            val h = m.groupValues[4].toIntOrNull() ?: 23
            val min = m.groupValues[5].toIntOrNull() ?: 59
            return Calendar.getInstance(tz).apply {
                set(y, mo, d, h, min, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
        return null
    }

    fun parseDurationSeconds(text: String): Int {
        // Match hh:mm:ss or mm:ss
        Regex("""(\d{1,2}):(\d{2}):(\d{2})""").find(text)?.let { m ->
            return m.groupValues[1].toInt() * 3600 + m.groupValues[2].toInt() * 60 + m.groupValues[3].toInt()
        }
        Regex("""(\d{1,2}):(\d{2})""").find(text)?.let { m ->
            return m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
        }
        Regex("""(\d+)\s*분""").find(text)?.let { m ->
            return m.groupValues[1].toInt() * 60
        }
        return 1500 // default 25m if duration not listed
    }

    fun formatDueInHuman(dueEpochMs: Long?, fallback: String = "Check eCampus"): String {
        if (dueEpochMs == null) return fallback
        val diff = dueEpochMs - System.currentTimeMillis()
        if (diff <= 0L) return "Past due — shift smoothly"
        val hours = TimeUnit.MILLISECONDS.toHours(diff)
        val mins = TimeUnit.MILLISECONDS.toMinutes(diff) % 60
        return when {
            hours < 1 -> "Due in ${mins}m"
            hours < 48 -> "Due in ${hours}h ${mins}m"
            else -> {
                val days = hours / 24
                val remHours = hours % 24
                if (remHours > 0) "Due in ${days}d ${remHours}h" else "Due in ${days}d"
            }
        }
    }

    fun urgencyTier(dueEpochMs: Long?): String {
        if (dueEpochMs == null) return "calm"
        val hours = TimeUnit.MILLISECONDS.toHours(dueEpochMs - System.currentTimeMillis())
        return when {
            hours <= 6 -> "critical"
            hours <= 24 -> "urgent"
            hours <= 72 -> "soon"
            else -> "calm"
        }
    }

    fun formatShortClock(epochMs: Long): String {
        val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
        return sdf.format(epochMs)
    }

    fun formatVodBudgetSubway(totalMinutes: Int): String {
        if (totalMinutes <= 0) return "All VODs watched — attendance locked!"
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        val durationStr = if (hours > 0) "${hours}h ${mins}m" else "${mins}m"
        val rides = ((totalMinutes + 29) / 30).coerceAtLeast(1)
        return "$durationStr total — fits in $rides subway ${if (rides == 1) "ride" else "rides"}"
    }
}
