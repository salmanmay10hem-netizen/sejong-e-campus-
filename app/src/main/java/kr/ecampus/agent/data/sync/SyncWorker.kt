package kr.ecampus.agent.data.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import kr.ecampus.agent.MainActivity
import kr.ecampus.agent.data.prefs.SecurePrefs
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Battery-optimized periodic WorkManager sync with strict SHA-256 diff gating,
 * Quiet Hours (23:30-08:00 KST), max 4 nudges/day, and actionable inline buttons.
 */
class SyncWorker(private val ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val prefs = SecurePrefs(ctx)
        if (!prefs.canSync()) return Result.success()

        return try {
            val outcome = SyncRepository(ctx).runFullSync(notifyTelegramIfChanged = true)
            if (outcome.changed) {
                postSmartNudge(ctx, prefs, outcome)
            }
            Result.success()
        } catch (e: SyncException) {
            if (e.code == "SSO_EXPIRED") {
                postSessionRefreshNudge(ctx)
                Result.success()
            } else if (runAttemptCount < 2) {
                Result.retry()
            } else {
                Result.failure()
            }
        } catch (_: Exception) {
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val CH_CRITICAL = "critical_deadlines"
        const val CH_VOD = "vod_attendance"
        const val CH_CLASS = "class_changes"
        const val CH_MORNING = "morning_launch"

        fun ensureChannels(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannels(
                listOf(
                    NotificationChannel(CH_CRITICAL, "Critical Deadlines", NotificationManager.IMPORTANCE_HIGH),
                    NotificationChannel(CH_VOD, "VOD Attendance", NotificationManager.IMPORTANCE_DEFAULT),
                    NotificationChannel(CH_CLASS, "Class Changes & Notices", NotificationManager.IMPORTANCE_HIGH),
                    NotificationChannel(CH_MORNING, "Morning Launch", NotificationManager.IMPORTANCE_LOW)
                )
            )
        }

        fun schedule(ctx: Context) {
            ensureChannels(ctx)
            val req = PeriodicWorkRequestBuilder<SyncWorker>(45, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
                "sejong-pulse-sync",
                ExistingPeriodicWorkPolicy.UPDATE,
                req
            )
        }

        private fun hasNotificationPermission(ctx: Context): Boolean =
            Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
                ctx,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

        private fun isQuietHoursKst(): Boolean {
            val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul"))
            val minutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            return minutes >= (23 * 60 + 30) || minutes < (8 * 60)
        }

        private fun canSendProactiveNudge(prefs: SecurePrefs, isCritical: Boolean): Boolean {
            if (isCritical) return true
            if (isQuietHoursKst()) return false
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(System.currentTimeMillis())
            if (prefs.nudgesDayStamp != today) {
                prefs.nudgesDayStamp = today
                prefs.nudgesSentToday = 0
            }
            if (prefs.nudgesSentToday >= 4) return false
            prefs.nudgesSentToday += 1
            return true
        }

        private fun postSmartNudge(ctx: Context, prefs: SecurePrefs, outcome: SyncOutcome) {
            if (!hasNotificationPermission(ctx)) return
            val next = outcome.briefing.nextOneThing
            val isCritical = next.urgencyTier == "critical"
            if (!canSendProactiveNudge(prefs, isCritical)) return

            ensureChannels(ctx)
            val channel = when {
                isCritical -> CH_CRITICAL
                outcome.briefing.translatedAlerts.any { it.actionRequired } -> CH_CLASS
                outcome.openVodCount > 0 -> CH_VOD
                else -> CH_MORNING
            }

            val sparkIntent = Intent(ctx, MainActivity::class.java).apply {
                putExtra("launch_tab", "focus")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val sparkPi = PendingIntent.getActivity(
                ctx, 1001, sparkIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(ctx, channel)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("⚡ ${next.titleEn}")
                .setContentText("${next.dueInHuman} · Step 1 takes 2 mins")
                .setStyle(
                    NotificationCompat.BigTextStyle().bigText(
                        "${next.course} (${next.dueInHuman})\n2-min starter: ${next.twoMinuteStarter}"
                    )
                )
                .setContentIntent(sparkPi)
                .addAction(0, "Start 10m Spark", sparkPi)
                .setAutoCancel(true)
                .build()

            NotificationManagerCompat.from(ctx).notify(2001, notification)
        }

        private fun postSessionRefreshNudge(ctx: Context) {
            if (!hasNotificationPermission(ctx) || isQuietHoursKst()) return
            ensureChannels(ctx)
            val refreshIntent = Intent(ctx, MainActivity::class.java).apply {
                putExtra("open_webview_login", true)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pi = PendingIntent.getActivity(
                ctx, 1002, refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val n = NotificationCompat.Builder(ctx, CH_MORNING)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Refresh Sejong eCampus session")
                .setContentText("Tap once to sign in quickly via the in-app WebView.")
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(ctx).notify(2002, n)
        }
    }
}
