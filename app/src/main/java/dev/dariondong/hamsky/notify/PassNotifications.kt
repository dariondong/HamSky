package dev.dariondong.hamsky.notify

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.dariondong.hamsky.MainActivity
import dev.dariondong.hamsky.R
import dev.dariondong.hamsky.data.ActivityLevel
import dev.dariondong.hamsky.data.PassWindow
import dev.dariondong.hamsky.data.UserSettings
import dev.dariondong.hamsky.util.clockText
import dev.dariondong.hamsky.util.countdownText
import dev.dariondong.hamsky.util.elevationText
import dev.dariondong.hamsky.util.remainingText

object NotificationContract {
    const val ACTION_PASS_ALARM = "dev.dariondong.hamsky.action.PASS_ALARM"
    const val CHANNEL_PASS = "pass_alerts"
    const val CHANNEL_ACTIVITY = "activity_alerts"
    const val CHANNEL_LIVE = "live_passes"

    const val ALERT_LEAD = "lead"
    const val ALERT_START = "start"
    const val ALERT_LIVE_START = "live_start"
    const val ALERT_LIVE_TICK = "live_tick"

    const val EXTRA_ALERT_TYPE = "alert_type"
    const val EXTRA_NOTIFICATION_ID = "notification_id"
    const val EXTRA_NORAD = "norad_id"
    const val EXTRA_SATELLITE_NAME = "satellite_name"
    const val EXTRA_AOS_MS = "aos_ms"
    const val EXTRA_LOS_MS = "los_ms"
    const val EXTRA_MAX_ELEVATION = "max_elevation"
    const val EXTRA_HAS_SSTV = "has_sstv"
    const val EXTRA_FREQUENCY_LABEL = "frequency_label"
    const val EXTRA_MODE = "mode"
    const val EXTRA_OPEN_NORAD = "open_norad_id"
    const val EXTRA_OPEN_TAB = "open_tab"
    const val TAB_FEED = "feed"
}

object NotificationChannels {
    fun create(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            NotificationContract.CHANNEL_PASS,
            context.getString(R.string.channel_pass_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.channel_pass_description)
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)

        val activityChannel = NotificationChannel(
            NotificationContract.CHANNEL_ACTIVITY,
            context.getString(R.string.channel_activity_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.channel_activity_description)
            enableVibration(false)
            setShowBadge(true)
        }
        manager.createNotificationChannel(activityChannel)

        val liveChannel = NotificationChannel(
            NotificationContract.CHANNEL_LIVE,
            context.getString(R.string.channel_live_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.channel_live_description)
            enableVibration(false)
            setSound(null, null)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(liveChannel)
    }
}

/**
 * Schedules concrete alarms only for a rolling window (up to 48 h). Alarms are
 * rebuilt by the periodic worker, after every pass recalculation and on boot.
 * Without the exact-alarm grant the OS may delay delivery; the app says so in
 * the settings screen and falls back to an inexact wakeup instead of crashing.
 */
class PassAlarmScheduler(context: Context) {
    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(AlarmManager::class.java)
    private val prefs = appContext.getSharedPreferences("hamsky_alarms", Context.MODE_PRIVATE)

    @Synchronized
    fun reschedule(passes: List<PassWindow>, settings: UserSettings) {
        if (!settings.notifyEnabled) {
            cancelAll()
            PassLiveCenter.cancel(appContext)
            return
        }
        cancelAll()
        if (!settings.liveActivityEnabled) PassLiveCenter.cancel(appContext)
        if (alarmManager == null) return
        if (settings.favorites.isEmpty()) PassLiveCenter.cancel(appContext)

        val now = System.currentTimeMillis()
        val selected = passes
            .asSequence()
            .filter { !it.isMuted(settings.mutedPassKeys) }
            .filter { it.aosMs > now + 5_000L && it.losMs > now + 60_000L }
            .filter { pass ->
                when (settings.notifyScope) {
                    dev.dariondong.hamsky.data.NotifyScope.FOLLOWED -> pass.noradId in settings.favorites
                    dev.dariondong.hamsky.data.NotifyScope.ACTIVE ->
                        pass.noradId in settings.favorites ||
                            pass.activity == ActivityLevel.HEARD ||
                            pass.activity == ActivityLevel.CREW
                }
            }
            .sortedBy { it.aosMs }
            .take(MAX_PASSES)
            .toList()

        var nextId = prefs.getInt(KEY_NEXT_ID, 1000)
        fun allocateId(): Int {
            val id = nextId
            nextId = if (nextId >= 2_000_000_000) 1000 else nextId + 1
            return id
        }

        val scheduledIds = mutableListOf<Int>()
        for (pass in selected) {
            val leadMs = settings.leadMinutes * 60_000L
            if (settings.leadMinutes > 0) {
                val trigger = pass.aosMs - leadMs
                if (trigger > now + 5_000L) {
                    val id = allocateId()
                    if (scheduleOne(id, pass, NotificationContract.ALERT_LEAD, trigger)) {
                        scheduledIds += id
                    }
                }
            }
            if (settings.notifyAtStart && pass.aosMs > now + 2_000L) {
                val id = allocateId()
                if (scheduleOne(id, pass, NotificationContract.ALERT_START, pass.aosMs)) {
                    scheduledIds += id
                }
            }
            if (settings.liveActivityEnabled && pass.noradId in settings.favorites && !pass.isHighOrbit) {
                val id = allocateId()
                if (scheduleOne(id, pass, NotificationContract.ALERT_LIVE_START, pass.aosMs)) {
                    scheduledIds += id
                }
            }
        }

        val notifiedCurrent = prefs.getString(KEY_CURRENT_NOTIFIED, "")
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toMutableSet()
            ?: mutableSetOf()
        if (settings.notifyAtStart) {
            val currentHighOrbit = passes.filter {
                !it.isMuted(settings.mutedPassKeys) &&
                    it.isHighOrbit &&
                    it.noradId in settings.favorites &&
                    now in it.aosMs..it.losMs
            }
            for (pass in currentHighOrbit) {
                val key = "${pass.noradId}:${pass.aosMs}"
                if (key in notifiedCurrent) continue
                val id = allocateId()
                if (scheduleOne(id, pass, NotificationContract.ALERT_START, now + 3_000L)) {
                    // Deliberately not in scheduledIds: a subsequent pass
                    // recalculation must not cancel this one-shot alert.
                    notifiedCurrent += key
                }
            }
        }

        prefs.edit()
            .putString(KEY_SCHEDULED_IDS, scheduledIds.joinToString(","))
            .putInt(KEY_NEXT_ID, nextId)
            .putString(KEY_CURRENT_NOTIFIED, notifiedCurrent.toList().takeLast(100).joinToString(","))
            .apply()

        // If the app is opened while a followed pass is already underway, start
        // the single live notification immediately instead of waiting for AOS.
        val current = passes
            .filter {
                !it.isMuted(settings.mutedPassKeys) &&
                    it.noradId in settings.favorites &&
                    !it.isHighOrbit &&
                    now in it.aosMs..it.losMs
            }
            .maxByOrNull { it.maxElevation }
        if (current != null && settings.liveActivityEnabled) {
            PassLiveCenter.startOrUpdate(appContext, current)
        } else {
            PassLiveCenter.cancel(appContext)
        }
    }

    @Synchronized
    fun cancelAll() {
        val ids = readIds()
        for (id in ids) {
            val pendingIntent = PendingIntent.getBroadcast(
                appContext,
                id,
                Intent(appContext, PassAlarmReceiver::class.java).setAction(NotificationContract.ACTION_PASS_ALARM),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            pendingIntent?.let { alarmManager?.cancel(it) }
        }
        prefs.edit().putString(KEY_SCHEDULED_IDS, "").apply()
    }

    private fun readIds(): List<Int> = prefs.getString(KEY_SCHEDULED_IDS, "")
        ?.split(',')
        ?.mapNotNull { it.trim().toIntOrNull() }
        ?: emptyList()

    private fun scheduleOne(
        id: Int,
        pass: PassWindow,
        alertType: String,
        triggerAtMs: Long,
    ): Boolean {
        val intent = Intent(appContext, PassAlarmReceiver::class.java).apply {
            action = NotificationContract.ACTION_PASS_ALARM
            putExtra(NotificationContract.EXTRA_ALERT_TYPE, alertType)
            putExtra(NotificationContract.EXTRA_NOTIFICATION_ID, id)
            putExtra(NotificationContract.EXTRA_NORAD, pass.noradId)
            putExtra(NotificationContract.EXTRA_SATELLITE_NAME, pass.satelliteName)
            putExtra(NotificationContract.EXTRA_AOS_MS, pass.aosMs)
            putExtra(NotificationContract.EXTRA_LOS_MS, pass.losMs)
            putExtra(NotificationContract.EXTRA_MAX_ELEVATION, pass.maxElevation)
            pass.frequencyLabel?.let { putExtra(NotificationContract.EXTRA_FREQUENCY_LABEL, it) }
            pass.mode?.let { putExtra(NotificationContract.EXTRA_MODE, it) }
            putExtra(NotificationContract.EXTRA_HAS_SSTV, pass.hasSstv)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return try {
            val exactAllowed = Build.VERSION.SDK_INT < 31 || alarmManager?.canScheduleExactAlarms() == true
            if (exactAllowed) {
                alarmManager?.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
            } else {
                alarmManager?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
            }
            true
        } catch (_: SecurityException) {
            try {
                alarmManager?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
                true
            } catch (_: Throwable) {
                false
            }
        } catch (_: Throwable) {
            false
        }
    }

    companion object {
        // A rolling 48 h window is plenty because the worker rebuilds it every 6 h.
        private const val MAX_PASSES = 48
        private const val KEY_NEXT_ID = "next_alarm_id"
        private const val KEY_SCHEDULED_IDS = "scheduled_ids"
        private const val KEY_CURRENT_NOTIFIED = "current_notified"
    }
}

class PassAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != NotificationContract.ACTION_PASS_ALARM) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        val type = intent.getStringExtra(NotificationContract.EXTRA_ALERT_TYPE) ?: return
        if (type == NotificationContract.ALERT_LIVE_TICK) {
            PassLiveCenter.tick(context)
            return
        }
        if (type == NotificationContract.ALERT_LIVE_START) {
            val name = intent.getStringExtra(NotificationContract.EXTRA_SATELLITE_NAME) ?: return
            val aosMs = intent.getLongExtra(NotificationContract.EXTRA_AOS_MS, 0L)
            val losMs = intent.getLongExtra(NotificationContract.EXTRA_LOS_MS, 0L)
            if (aosMs <= 0L || losMs <= aosMs) return
            PassLiveCenter.startOrUpdate(
                context,
                LivePassInfo(
                    noradId = intent.getIntExtra(NotificationContract.EXTRA_NORAD, -1),
                    name = name,
                    aosMs = aosMs,
                    losMs = losMs,
                    maxElevation = intent.getDoubleExtra(NotificationContract.EXTRA_MAX_ELEVATION, 0.0),
                    frequencyLabel = intent.getStringExtra(NotificationContract.EXTRA_FREQUENCY_LABEL),
                    mode = intent.getStringExtra(NotificationContract.EXTRA_MODE),
                    hasSstv = intent.getBooleanExtra(NotificationContract.EXTRA_HAS_SSTV, false),
                ),
            )
            return
        }
        val name = intent.getStringExtra(NotificationContract.EXTRA_SATELLITE_NAME) ?: return
        val now = System.currentTimeMillis()
        val aosMs = intent.getLongExtra(NotificationContract.EXTRA_AOS_MS, 0L)
        val losMs = intent.getLongExtra(NotificationContract.EXTRA_LOS_MS, 0L)
        val noradId = intent.getIntExtra(NotificationContract.EXTRA_NORAD, -1)
        val id = intent.getIntExtra(NotificationContract.EXTRA_NOTIFICATION_ID, 0)
            .let { if (it == 0) (name.hashCode() and 0x7FFFFFFF) else it }
        if (losMs > 0 && now > losMs + 5 * 60_000L) return

        val isStart = type == NotificationContract.ALERT_START
        val maxElevation = intent.getDoubleExtra(NotificationContract.EXTRA_MAX_ELEVATION, 0.0)
        val frequency = intent.getStringExtra(NotificationContract.EXTRA_FREQUENCY_LABEL)
        val mode = intent.getStringExtra(NotificationContract.EXTRA_MODE)
        val radio = listOfNotNull(frequency, mode?.takeIf { it.isNotBlank() }).joinToString(" ").ifBlank { "频率未知" }
        val sstvSuffix = if (intent.getBooleanExtra(NotificationContract.EXTRA_HAS_SSTV, false)) " · SSTV" else ""

        val title = if (isStart) "$name 正在过境" else "$name 即将过境"
        val text = buildString {
            if (isStart) {
                append("现在开始")
                if (losMs > now) append("，约 ${remainingText(now, losMs)}后结束")
                append(" · 最高仰角 ${elevationText(maxElevation)}")
            } else {
                if (aosMs > now) {
                    append("将在 ${countdownText(aosMs, now)}开始 · ")
                } else {
                    append("即将开始 · ")
                }
                append("最高仰角 ${elevationText(maxElevation)} · ")
                if (aosMs > 0) append("${aosMs.clockText()} 开始")
            }
            append(" · $radio")
            append(sstvSuffix)
        }

        val contentIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (noradId > 0) putExtra(NotificationContract.EXTRA_OPEN_NORAD, noradId)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            id,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, NotificationContract.CHANNEL_PASS)
            .setSmallIcon(R.drawable.ic_stat_satellite)
            .setColor(ContextCompat.getColor(context, R.color.qq_blue))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .setWhen(if (isStart) now else aosMs.takeIf { it > 0 } ?: now)
            .setShowWhen(true)
            .build()

        NotificationManagerCompat.from(context).notify(id, notification)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                val request = androidx.work.OneTimeWorkRequestBuilder<PassRefreshWorker>()
                    .setInitialDelay(5, java.util.concurrent.TimeUnit.SECONDS)
                    .build()
                androidx.work.WorkManager.getInstance(context)
                    .enqueueUniqueWork("hamsky-boot-refresh", androidx.work.ExistingWorkPolicy.REPLACE, request)
            }
        }
    }
}
