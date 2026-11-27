package kr.ecampus.agent.data.sync

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kr.ecampus.agent.data.model.*
import kr.ecampus.agent.data.prefs.SecurePrefs
import okhttp3.*
import org.jsoup.Jsoup
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class SyncException(val code: String, message: String) : Exception(message)

data class DeepSyncResult(
    val courses: List<CourseEntity>,
    val assignments: List<AssignmentEntity>,
    val vods: List<VodLectureEntity>,
    val notices: List<NoticeEntity>,
    val overallSha256: String,
    val changedSinceLastSync: Boolean,
    val urgentDeltaSummary: String?
)

/**
 * Upgraded Dual-Mode Sejong Coursemos Deep Parser:
 * 1) Uses encrypted WebView Cookie Bridge (MoodleSession) when available.
 * 2) Falls back to encrypted ID/PW form login when cookies expire.
 * 3) Performs deep extraction on /mod/assign/view.php, /mod/vod/, and ubboard notices.
 * 4) Applies polite 400-850ms jitter and granular SHA-256 diffing.
 */
class EcampusDeepClient(private val prefs: SecurePrefs) {
    private val base = "https://ecampus.sejong.ac.kr"
    private val json = Json { ignoreUnknownKeys = true }

    private val cookieStore = mutableListOf<Cookie>()

    private val jar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            cookieStore.removeAll { old -> cookies.any { it.name == old.name && it.domain == old.domain } }
            cookieStore.addAll(cookies)
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> =
            cookieStore.filter { it.matches(url) }
    }

    private val http = OkHttpClient.Builder()
        .cookieJar(jar)
        .followRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val courseAccents = listOf("#6366F1", "#22D3EE", "#A855F7", "#F59E0B", "#34D399", "#FB7185")

    private fun seedCookiesFromBridge() {
        val raw = prefs.sessionCookieHeader
        if (raw.isBlank()) return
        val pairs = raw.split(";").mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) null else part.substring(0, idx).trim() to part.substring(idx + 1).trim()
        }
        for ((k, v) in pairs) {
            val c = Cookie.Builder()
                .name(k)
                .value(v)
                .domain("ecampus.sejong.ac.kr")
                .path("/")
                .secure()
                .build()
            cookieStore.removeAll { it.name == c.name }
            cookieStore.add(c)
        }
    }

    private fun get(url: String): Pair<String, String> {
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Accept-Language", "ko-KR,ko;q=0.9,en-US;q=0.8")
        val req = reqBuilder.build()
        http.newCall(req).execute().use { resp ->
            if (resp.code >= 500) {
                throw SyncException("PORTAL_MAINTENANCE", "Sejong eCampus returned HTTP ${resp.code}. Portal may be under maintenance.")
            }
            return resp.request.url.toString() to (resp.body?.string() ?: "")
        }
    }

    private fun ensureAuthenticated(): Pair<String, String> {
        seedCookiesFromBridge()
        val (firstUrl, firstHtml) = get("$base/dashboard.php")
        val firstDoc = Jsoup.parse(firstHtml, firstUrl)
        val needsLogin = firstDoc.selectFirst("input[type=password]") != null || firstUrl.contains("login.php", true)
        if (!needsLogin) return firstUrl to firstHtml

        if (!prefs.hasCredentials()) {
            throw SyncException(
                "SSO_EXPIRED",
                "Sejong session expired. Tap 'Sign in via Sejong WebView' to refresh in 1 tap."
            )
        }

        // Fallback Mode B: form login with encrypted credentials
        val pwField = firstDoc.selectFirst("input[type=password]")
            ?: throw SyncException("SSO_EXPIRED", "Login form not found — please refresh via WebView login.")
        val form = pwField.closest("form")
            ?: throw SyncException("PARSER_DRIFT", "Coursemos login form structure changed.")

        val body = FormBody.Builder()
        for (inp in form.select("input[name]")) {
            val n = inp.attr("name")
            val v = when {
                inp === pwField -> prefs.studentPw
                n.equals("username", true) || n.contains("user", true) ||
                    (n.contains("id", true) && inp.attr("type").equals("text", true)) -> prefs.studentId
                else -> inp.attr("value")
            }
            body.add(n, v)
        }
        val action = form.absUrl("action").ifBlank { firstUrl }
        val postReq = Request.Builder().url(action).header("User-Agent", UA).post(body.build()).build()
        http.newCall(postReq).execute().close()

        val (afterUrl, afterHtml) = get("$base/dashboard.php")
        if (Jsoup.parse(afterHtml, afterUrl).selectFirst("input[type=password]") != null) {
            throw SyncException("SSO_EXPIRED", "Login failed — verify ID/password or sign in via Sejong WebView.")
        }
        // Persist freshly acquired MoodleSession cookies
        val mergedCookies = cookieStore.joinToString("; ") { "${it.name}=${it.value}" }
        if (mergedCookies.isNotBlank()) prefs.sessionCookieHeader = mergedCookies
        return afterUrl to afterHtml
    }

    fun syncDeep(existingAssignments: Map<String, AssignmentEntity>): DeepSyncResult {
        val (dashUrl, dashHtml) = ensureAuthenticated()
        val dash = Jsoup.parse(dashHtml, dashUrl)
        val now = System.currentTimeMillis()

        val courseLinks = LinkedHashMap<String, String>()
        val selectors = listOf(".course_box a.course_link", ".course-title a", "a[href*=course/view.php?id=]")
        for (sel in selectors) {
            for (a in dash.select(sel)) {
                val href = a.absUrl("href")
                val title = a.text().trim()
                if (href.contains("course/view.php?id=") && title.isNotBlank() && href !in courseLinks) {
                    courseLinks[href] = title
                }
            }
        }

        val courses = mutableListOf<CourseEntity>()
        val assignments = mutableListOf<AssignmentEntity>()
        val vods = mutableListOf<VodLectureEntity>()
        val notices = mutableListOf<NoticeEntity>()

        var courseIdx = 0
        for ((courseUrl, courseNameKr) in courseLinks) {
            // Polite jitter between course fetches (400-850ms)
            if (courseIdx > 0) Thread.sleep(Random.nextLong(400L, 850L))
            val courseId = Regex("""id=(\d+)""").find(courseUrl)?.groupValues?.get(1) ?: sha256(courseUrl).take(10)
            val courseNameEn = KoreanAcademicGlossary.translateAcademicText(courseNameKr)
            val accent = courseAccents[courseIdx % courseAccents.size]
            courseIdx++

            val (pageUrl, pageHtml) = runCatching { get(courseUrl) }.getOrNull() ?: continue
            val page = Jsoup.parse(pageHtml, pageUrl)
            val professor = page.selectFirst(".prof, .teacher, .course_prof")?.text()?.trim()

            var courseVodTotal = 0
            var courseVodComplete = 0
            var currentWeek = 1

            for (act in page.select("li.activity")) {
                // Infer week from parent section if present
                val secText = act.closest("li.section")?.selectFirst(".sectionname")?.text().orEmpty()
                Regex("""(\d+)""").find(secText)?.groupValues?.get(1)?.toIntOrNull()?.let { currentWeek = it }

                val rawTitle = act.selectFirst(".instancename")?.ownText()?.trim()
                    ?.ifBlank { act.selectFirst(".instancename")?.text()?.trim() }
                    ?: continue
                val cls = act.className().lowercase()
                val link = act.selectFirst("a")?.absUrl("href").orEmpty().ifBlank { courseUrl }
                val meta = act.selectFirst(".displayoptions, .text-ubstrap, .availabilityinfo, .text-info")?.text()?.trim().orEmpty()
                val fullHtmlText = act.text()

                when {
                    "modtype_assign" in cls || "과제" in rawTitle -> {
                        val assignId = "assign_${sha256("$courseId|$rawTitle|$link").take(14)}"
                        val deepInfo = if (link.contains("/mod/assign/view.php")) {
                            runCatching {
                                Thread.sleep(Random.nextLong(200L, 450L))
                                parseAssignmentDetail(link)
                            }.getOrNull()
                        } else null

                        val combinedDueText = deepInfo?.dueText?.ifBlank { meta } ?: meta.ifBlank { "Check eCampus" }
                        val dueEpoch = KoreanAcademicGlossary.parseKoreanDueEpoch(combinedDueText)
                        val status = deepInfo?.status ?: when {
                            "제출완료" in fullHtmlText || "submitted" in fullHtmlText.lowercase() -> "SUBMITTED"
                            else -> "NOT_SUBMITTED"
                        }
                        val titleEn = KoreanAcademicGlossary.translateAcademicText(rawTitle)
                        val existing = existingAssignments[assignId]
                        val defaultSteps = existing?.microStepsJson?.takeIf { it.length > 4 } ?: json.encodeToString(
                            listOf(
                                MicroStep("s1", "Open '$titleEn' and read requirements", 2, false),
                                MicroStep("s2", "Create blank file and paste prompt", 3, false),
                                MicroStep("s3", "Complete first draft chunk (10m spark)", 10, false),
                                MicroStep("s4", "Review and upload before deadline", 5, false)
                            )
                        )
                        val contentHash = sha256("$assignId|$status|$combinedDueText|$rawTitle")
                        assignments += AssignmentEntity(
                            id = assignId,
                            courseId = courseId,
                            courseName = courseNameEn,
                            titleKr = rawTitle,
                            titleEn = titleEn,
                            descriptionEn = deepInfo?.description?.let { KoreanAcademicGlossary.translateAcademicText(it) },
                            dueEpochMs = dueEpoch,
                            dueText = KoreanAcademicGlossary.formatDueInHuman(dueEpoch, combinedDueText),
                            submissionStatus = status,
                            estimatedMinutes = existing?.estimatedMinutes ?: 25,
                            energyLevel = existing?.energyLevel ?: "STEADY",
                            microStepsJson = defaultSteps,
                            contentHash = contentHash,
                            ecampusUrl = link
                        )
                    }

                    "modtype_vod" in cls || "modtype_ubion" in cls || "econtents" in cls || "동영상" in rawTitle -> {
                        courseVodTotal++
                        val vodId = "vod_${sha256("$courseId|$rawTitle|$link").take(14)}"
                        val isComplete = "completion-auto-y" in act.outerHtml() ||
                            "완료" in fullHtmlText ||
                            act.selectFirst("img[src*=completion-auto-y], .icon-complete") != null
                        if (isComplete) courseVodComplete++

                        val durationSec = KoreanAcademicGlossary.parseDurationSeconds("$rawTitle $meta $fullHtmlText")
                        val watchedSec = if (isComplete) durationSec else 0
                        val cutoffEpoch = KoreanAcademicGlossary.parseKoreanDueEpoch(meta)
                        vods += VodLectureEntity(
                            id = vodId,
                            courseId = courseId,
                            courseName = courseNameEn,
                            weekNumber = currentWeek,
                            titleKr = rawTitle,
                            titleEn = KoreanAcademicGlossary.translateAcademicText(rawTitle),
                            durationSeconds = durationSec,
                            watchedSeconds = watchedSec,
                            attendanceStatus = if (isComplete) "COMPLETE" else "INCOMPLETE",
                            cutoffEpochMs = cutoffEpoch,
                            cutoffText = if (isComplete) "Attendance Complete" else KoreanAcademicGlossary.formatDueInHuman(cutoffEpoch, meta.ifBlank { "Check cutoff" }),
                            ecampusUrl = link
                        )
                    }

                    "modtype_ubboard" in cls || "공지" in rawTitle || "modtype_quiz" in cls -> {
                        val noticeId = "notice_${sha256("$courseId|$rawTitle|$meta").take(14)}"
                        val (cat, urgent) = KoreanAcademicGlossary.classifyNoticeCategory("$rawTitle $meta")
                        notices += NoticeEntity(
                            id = noticeId,
                            courseId = courseId,
                            courseName = courseNameEn,
                            titleKr = rawTitle,
                            summaryEn = KoreanAcademicGlossary.translateAcademicText("$rawTitle ${if (meta.isNotBlank()) "· $meta" else ""}"),
                            category = cat,
                            isUrgent = urgent,
                            postedEpochMs = now,
                            isRead = false,
                            ecampusUrl = link
                        )
                    }
                }
            }

            val vodRate = if (courseVodTotal == 0) 1f else courseVodComplete.toFloat() / courseVodTotal.toFloat()
            courses += CourseEntity(
                id = courseId,
                nameKr = courseNameKr,
                nameEn = courseNameEn,
                professor = professor,
                ecampusUrl = courseUrl,
                accentColorHex = accent,
                vodCompletionRate = vodRate,
                lastSyncedEpoch = now
            )
        }

        val canonicalSignature = buildString {
            courses.sortedBy { it.id }.forEach { append(it.id).append('|') }
            assignments.sortedBy { it.id }.forEach { append(it.contentHash).append('|') }
            vods.sortedBy { it.id }.forEach { append(it.id).append(it.attendanceStatus).append('|') }
            notices.sortedBy { it.id }.forEach { append(it.id).append('|') }
        }
        val overallHash = sha256(canonicalSignature)
        val changed = overallHash != prefs.lastOverallHash

        val pendingAssigns = assignments.count { it.submissionStatus == "NOT_SUBMITTED" }
        val unwatchedVods = vods.count { it.attendanceStatus == "INCOMPLETE" }
        val urgentNotice = notices.firstOrNull { it.isUrgent }
        val deltaSummary = when {
            urgentNotice != null && urgentNotice.category == "CANCELLED_CLASS" ->
                "Class update (${urgentNotice.courseName}): ${urgentNotice.summaryEn}"
            pendingAssigns > 0 ->
                "$pendingAssigns unsubmitted assignments & $unwatchedVods VODs to watch."
            unwatchedVods > 0 ->
                "$unwatchedVods unwatched VOD lectures remain before cutoff."
            else -> null
        }

        return DeepSyncResult(
            courses = courses,
            assignments = assignments,
            vods = vods,
            notices = notices,
            overallSha256 = overallHash,
            changedSinceLastSync = changed,
            urgentDeltaSummary = deltaSummary
        )
    }

    private data class AssignmentDetail(val dueText: String, val status: String, val description: String?)

    private fun parseAssignmentDetail(url: String): AssignmentDetail {
        val (finalUrl, html) = get(url)
        val doc = Jsoup.parse(html, finalUrl)
        var dueText = ""
        var status = "NOT_SUBMITTED"
        for (tr in doc.select("table.generaltable tr")) {
            val label = tr.selectFirst("th, td.c0")?.text().orEmpty()
            val value = tr.selectFirst("td.c1, td:last-child")?.text().orEmpty()
            if ("마감" in label || "Due date" in label) {
                dueText = value.trim()
            }
            if ("제출" in label || "Submission status" in label) {
                status = when {
                    "제출완료" in value || "Submitted" in value -> "SUBMITTED"
                    "지각" in value || "Late" in value -> "LATE"
                    else -> "NOT_SUBMITTED"
                }
            }
        }
        val intro = doc.selectFirst("#intro, .box.generalbox")?.text()?.trim()?.take(360)
        return AssignmentDetail(dueText, status, intro)
    }

    private fun sha256(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray())
            .joinToString("") { "%02x".format(it) }

    companion object {
        const val UA = "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
