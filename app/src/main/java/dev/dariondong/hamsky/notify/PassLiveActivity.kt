package dev.dariondong.hamsky.notify

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.dariondong.hamsky.MainActivity
import dev.dariondong.hamsky.R
import dev.dariondong.hamsky.data.PassWindow
import dev.dariondong.hamsky.util.elevationText
import dev.dariondong.hamsky.util.remainingSecondsText

internal data class LivePassInfo(
    val noradId: Int,
    val name: String,
    val aosMs: Long,
    val losMs: Long,
    val maxElevation: Double,
    val frequencyLabel: String?,
    val mode: String?,
    val hasSstv: Boolean = false,
)

/**
 * One ongoing Live Update for the currently visible followed satellite.
 * A single fixed notification id keeps the rule "only one current pass" true
 * even when two favorable passes overlap.
 */
internal object PassLiveCenter {
    private const val PREFS = "hamsky_live_pass"
    private const val KEY_ACTIVE = "active"
    private const val KEY_NORAD = "norad"
    private const val KEY_NAME = "name"
    private const val KEY_AOS = "aos"
    private const val KEY_LOS = "los"
    private const val KEY_MAX_ELEVATION = "max_elevation"
    private const val KEY_FREQUENCY = "frequency"
    private const val KEY_MODE = "mode"
    private const val KEY_HAS_SSTV = "has_sstv"
    private const val NOTIFICATION_ID = 2_100_000_000
    private const val TICK_REQUEST = 2_100_000_001
    private const val TICK_MS = 1_000L

    fun startOrUpdate(context: Context, pass: PassWindow) {
        startOrUpdate(
            context,
            LivePassInfo(
                noradId = pass.noradId,
                name = pass.satelliteName,
                aosMs = pass.aosMs,
                losMs = pass.losMs,
                maxElevation = pass.maxElevation,
                frequencyLabel = pass.frequencyLabel,
                mode = pass.mode,
                hasSstv = pass.hasSstv,
            ),
        )
    }

    fun startOrUpdate(context: Context, info: LivePassInfo) {
        if (!canNotify(context)) return
        val now = System.currentTimeMillis()
        if (info.losMs <= now) return
        val active = readActive(context)
        if (active != null && active.losMs > now) {
            val samePass = active.noradId == info.noradId && active.aosMs == info.aosMs
            if (!samePass && info.maxElevation <= active.maxElevation) return
        }
        writeActive(context, info)
        show(context, info, now)
        scheduleTick(context, now + TICK_MS)
    }

    /** Show a short-lived sample so the user can verify the live notification UI. */
    fun preview(context: Context): Boolean {
        if (!canNotify(context)) return false
        val now = System.currentTimeMillis()
        val active = readActive(context)
        if (active != null && active.losMs > now) return false
        startOrUpdate(
            context,
            LivePassInfo(
                noradId = 0,
                name = "实时通知预览",
                aosMs = now,
                losMs = now + 90_000L,
                maxElevation = 45.0,
                frequencyLabel = "435.000 MHz",
                mode = "FM",
                hasSstv = false,
            ),
        )
        return true
    }

    fun tick(context: Context) {
        val active = readActive(context)
        val now = System.currentTimeMillis()
        if (active == null || active.losMs <= now || !canNotify(context)) {
            cancel(context)
            return
        }
        show(context, active, now)
        scheduleTick(context, minOf(now + TICK_MS, active.losMs))
    }

    fun cancel(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        val tick = Intent(context, PassAlarmReceiver::class.java).apply {
            action = NotificationContract.ACTION_PASS_ALARM
            putExtra(NotificationContract.EXTRA_ALERT_TYPE, NotificationContract.ALERT_LIVE_TICK)
        }
        context.getSystemService(AlarmManager::class.java)?.let { manager ->
            PendingIntent.getBroadcast(
                context,
                TICK_REQUEST,
                tick,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )?.let(manager::cancel)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    private fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun show(context: Context, info: LivePassInfo, now: Long) {
        NotificationChannels.create(context)
        val duration = (info.losMs - info.aosMs).coerceAtLeast(1L)
        val progress = ((now - info.aosMs) * 100L / duration).coerceIn(0L, 100L).toInt()
        val radio = listOfNotNull(info.frequencyLabel, info.mode?.takeIf { it.isNotBlank() })
            .joinToString(" ")
            .ifBlank { "频率未知" }
        val remaining = remainingSecondsText(now, info.losMs)
        val short = liveShortText(now, info.losMs)
        val contentIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(NotificationContract.EXTRA_OPEN_NORAD, info.noradId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            info.noradId,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, NotificationContract.CHANNEL_LIVE)
            .setSmallIcon(R.drawable.ic_stat_satellite)
            .setColor(ContextCompat.getColor(context, R.color.qq_blue))
            .setContentTitle("正在过境 · ${info.name}")
            .setContentText("最高 ${elevationText(info.maxElevation)} · $radio · 还剩 $remaining${if (info.hasSstv) " · SSTV" else ""}")
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
            .setSilent(true)
            .setShowWhen(true)
            .setWhen(info.losMs)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setRequestPromotedOngoing(true)
            .setShortCriticalText(short)
            .setProgress(100, progress, false)

        if (Build.VERSION.SDK_INT >= 36) {
            builder.setStyle(
                NotificationCompat.ProgressStyle()
                    .setProgress(progress)
                    .addProgressSegment(
                        NotificationCompat.ProgressStyle.Segment(100)
                            .setColor(ContextCompat.getColor(context, R.color.qq_blue)),
                    )
                    .setStyledByProgress(true)
                    .setProgressIndeterminate(false),
            )
        } else {
            builder.setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("最高 ${elevationText(info.maxElevation)} · $radio · 还剩 $remaining${if (info.hasSstv) " · SSTV" else ""}"),
            )
        }
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
    }

    private fun liveShortText(nowMs: Long, endMs: Long): String {
        val total = ((endMs - nowMs).coerceAtLeast(0L) + 999L) / 1000L
        if (total <= 0L) return "即将结束"
        val h = total / 3600L
        val m = (total % 3600L) / 60L
        val s = total % 60L
        return if (h > 0L) {
            "剩 $h:${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}"
        } else {
            "剩 $m:${s.toString().padStart(2, '0')}"
        }
    }

    private fun scheduleTick(context: Context, atMs: Long) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, PassAlarmReceiver::class.java).apply {
            action = NotificationContract.ACTION_PASS_ALARM
            putExtra(NotificationContract.EXTRA_ALERT_TYPE, NotificationContract.ALERT_LIVE_TICK)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            TICK_REQUEST,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        try {
            val exact = Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()
            if (exact) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pendingIntent)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pendingIntent)
            }
        } catch (_: Throwable) {
        }
    }

    private fun writeActive(context: Context, info: LivePassInfo) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ACTIVE, true)
            .putInt(KEY_NORAD, info.noradId)
            .putString(KEY_NAME, info.name)
            .putLong(KEY_AOS, info.aosMs)
            .putLong(KEY_LOS, info.losMs)
            .putLong(KEY_MAX_ELEVATION, info.maxElevation.toRawBits())
            .putString(KEY_FREQUENCY, info.frequencyLabel)
            .putString(KEY_MODE, info.mode)
            .putBoolean(KEY_HAS_SSTV, info.hasSstv)
            .apply()
    }

    private fun readActive(context: Context): LivePassInfo? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_ACTIVE, false)) return null
        val los = prefs.getLong(KEY_LOS, 0L)
        val aos = prefs.getLong(KEY_AOS, 0L)
        if (aos <= 0L || los <= aos) return null
        return LivePassInfo(
            noradId = prefs.getInt(KEY_NORAD, -1),
            name = prefs.getString(KEY_NAME, "").orEmpty(),
            aosMs = aos,
            losMs = los,
            maxElevation = Double.fromBits(prefs.getLong(KEY_MAX_ELEVATION, 0L)),
            frequencyLabel = prefs.getString(KEY_FREQUENCY, null),
            mode = prefs.getString(KEY_MODE, null),
            hasSstv = prefs.getBoolean(KEY_HAS_SSTV, false),
        )
    }
}
