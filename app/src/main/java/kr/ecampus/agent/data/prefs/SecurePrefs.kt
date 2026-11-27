package kr.ecampus.agent.data.prefs

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kr.ecampus.agent.data.model.EnergyLevel
import kr.ecampus.agent.data.model.MomentumStats

/**
 * Android Keystore-backed encrypted preferences.
 * Never logs credentials, never exposes Sejong credentials to Gemini prompts.
 */
class SecurePrefs(ctx: Context) {
    private val prefs: SharedPreferences = try {
        EncryptedSharedPreferences.create(
            ctx.applicationContext,
            "sejong_pulse_secure_v2",
            MasterKey.Builder(ctx.applicationContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (_: Exception) {
        // Fallback only if Keystore resets after OS restore
        ctx.applicationContext.getSharedPreferences("sejong_pulse_fallback", Context.MODE_PRIVATE)
    }

    var studentId: String
        get() = prefs.getString("student_id", "") ?: ""
        set(v) = prefs.edit().putString("student_id", v.trim()).apply()

    var studentPw: String
        get() = prefs.getString("student_pw", "") ?: ""
        set(v) = prefs.edit().putString("student_pw", v).apply()

    /** Raw Cookie header extracted from the in-app Sejong WebView Cookie Bridge. */
    var sessionCookieHeader: String
        get() = prefs.getString("session_cookie_header", "") ?: ""
        set(v) = prefs.edit().putString("session_cookie_header", v).apply()

    var geminiApiKey: String
        get() = prefs.getString("gemini_api_key", "") ?: ""
        set(v) {
            val clean = v.trim()
            val changed = clean != prefs.getString("gemini_api_key", "")
            prefs.edit().putString("gemini_api_key", clean).apply()
            if (changed) geminiVerified = false
        }

    var geminiPreferredModel: String
        get() = prefs.getString("gemini_preferred_model", "gemini-2.5-flash") ?: "gemini-2.5-flash"
        set(v) = prefs.edit().putString("gemini_preferred_model", v).apply()

    var geminiVerified: Boolean
        get() = prefs.getBoolean("gemini_verified", false)
        set(v) = prefs.edit().putBoolean("gemini_verified", v).apply()

    var telegramEnabled: Boolean
        get() = prefs.getBoolean("telegram_enabled", false)
        set(v) = prefs.edit().putBoolean("telegram_enabled", v).apply()

    var telegramBotToken: String
        get() = prefs.getString("telegram_bot_token", "") ?: ""
        set(v) = prefs.edit().putString("telegram_bot_token", v.trim()).apply()

    var telegramChatId: String
        get() = prefs.getString("telegram_chat_id", "") ?: ""
        set(v) = prefs.edit().putString("telegram_chat_id", v.trim()).apply()

    var zenReducedMotion: Boolean
        get() = prefs.getBoolean("zen_reduced_motion", false)
        set(v) = prefs.edit().putBoolean("zen_reduced_motion", v).apply()

    var energyLevel: EnergyLevel
        get() = EnergyLevel.fromId(prefs.getString("energy_level", EnergyLevel.STEADY.id))
        set(v) = prefs.edit().putString("energy_level", v.id).apply()

    var lastSyncEpoch: Long
        get() = prefs.getLong("last_sync_epoch", 0L)
        set(v) = prefs.edit().putLong("last_sync_epoch", v).apply()

    var lastSyncStatus: String
        get() = prefs.getString("last_sync_status", "Ready to sync") ?: "Ready to sync"
        set(v) = prefs.edit().putString("last_sync_status", v).apply()

    var lastOverallHash: String
        get() = prefs.getString("last_overall_hash", "") ?: ""
        set(v) = prefs.edit().putString("last_overall_hash", v).apply()

    var momentumXp: Int
        get() = prefs.getInt("momentum_xp", 120)
        set(v) = prefs.edit().putInt("momentum_xp", v).apply()

    var streakDays: Int
        get() = prefs.getInt("streak_days", 1)
        set(v) = prefs.edit().putInt("streak_days", v).apply()

    var restShieldsRemaining: Int
        get() = prefs.getInt("rest_shields", 2)
        set(v) = prefs.edit().putInt("rest_shields", v.coerceIn(0, 2)).apply()

    var completedSparksToday: Int
        get() = prefs.getInt("sparks_today", 0)
        set(v) = prefs.edit().putInt("sparks_today", v).apply()

    var nudgesSentToday: Int
        get() = prefs.getInt("nudges_today", 0)
        set(v) = prefs.edit().putInt("nudges_today", v).apply()

    var nudgesDayStamp: String
        get() = prefs.getString("nudges_day", "") ?: ""
        set(v) = prefs.edit().putString("nudges_day", v).apply()

    var lastBriefingJson: String
        get() = prefs.getString("last_briefing_json", "") ?: ""
        set(v) = prefs.edit().putString("last_briefing_json", v).apply()

    fun hasCredentials(): Boolean = studentId.isNotBlank() && studentPw.isNotBlank()
    fun hasWebViewSession(): Boolean = sessionCookieHeader.contains("MoodleSession", ignoreCase = true) || sessionCookieHeader.length > 20
    fun canSync(): Boolean = hasWebViewSession() || hasCredentials()
    fun hasGeminiKey(): Boolean = geminiApiKey.isNotBlank()

    fun momentumStats(): MomentumStats = MomentumStats(
        xp = momentumXp,
        streakDays = streakDays,
        restShieldsRemaining = restShieldsRemaining,
        completedSparksToday = completedSparksToday
    )

    fun awardMomentum(xpDelta: Int, incrementSpark: Boolean = false): MomentumStats {
        momentumXp += xpDelta
        if (incrementSpark) completedSparksToday += 1
        return momentumStats()
    }

    /** Strips student IDs (학번), Korean phone numbers, and emails before any AI prompt or share. */
    fun redactPii(raw: String): String {
        var cleaned = raw
        if (studentId.isNotBlank()) {
            cleaned = cleaned.replace(studentId, "[STUDENT_ID]")
        }
        // 8-digit Sejong student numbers
        cleaned = cleaned.replace(Regex("""\b\d{8}\b"""), "[STUDENT_ID]")
        // Korean phone numbers (010-xxxx-xxxx)
        cleaned = cleaned.replace(Regex("""01[016789]-?\d{3,4}-?\d{4}"""), "[PHONE]")
        // Emails
        cleaned = cleaned.replace(Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}"""), "[EMAIL]")
        return cleaned
    }
}
