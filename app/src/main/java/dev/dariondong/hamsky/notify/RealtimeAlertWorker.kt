package dev.dariondong.hamsky.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.dariondong.hamsky.HamSkyApp
import dev.dariondong.hamsky.util.readPermissions

/**
 * WorkManager minimum cadence (15 min) for new AMSAT "heard" reports on
 * favorited satellites. Exact pass alarms remain the real-time path; this is
 * the near-real-time activity layer.
 */
class RealtimeAlertWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? HamSkyApp ?: return Result.failure()
        val graph = app.graph
        return try {
            graph.repository.initialize()
            runCatching { graph.repository.refreshIfStale(force = false) }
            val snapshot = graph.repository.snapshot.value
            val reports = snapshot.reports
            val newestId = reports.maxOfOrNull { it.id } ?: 0L
            if (newestId <= 0L) return Result.success()

            val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val lastSeen = prefs.getLong(KEY_LAST_SEEN_ID, 0L)
            if (lastSeen == 0L) {
                // Do not alert on the existing backlog when this feature first runs.
                if (snapshot.activityFetchedAtMs > 0L) {
                    prefs.edit().putLong(KEY_LAST_SEEN_ID, newestId).apply()
                }
                return Result.success()
            }

            val settings = graph.settingsStore.settings.value
            val newReports = reports.filter { it.id > lastSeen }
            if (newestId > lastSeen) {
                prefs.edit().putLong(KEY_LAST_SEEN_ID, newestId).apply()
            }

            if (!settings.notifyEnabled || !settings.notifyActivity || settings.favorites.isEmpty()) {
                return Result.success()
            }
            if (!readPermissions(app).notificationsEnabled) return Result.success()

            val now = System.currentTimeMillis()
            val alerts = newReports
                .filter { it.noradId != null && it.noradId in settings.favorites }
                .filter { it.status == "Heard" || it.status == "Crew Active" }
                .groupBy { it.noradId!! }
                .mapNotNull { (norad, rows) ->
                    val latest = rows.maxByOrNull { it.timeMs } ?: return@mapNotNull null
                    val cooldownKey = KEY_LAST_ALERT_PREFIX + norad
                    val lastAlert = prefs.getLong(cooldownKey, 0L)
                    if (now - lastAlert < PER_SATELLITE_COOLDOWN_MS) return@mapNotNull null
                    val satelliteName = snapshot.satellites.firstOrNull { it.noradId == norad }?.name
                        ?: latest.satelliteName
                    ActivityAlertItem(
                        noradId = norad,
                        satelliteName = satelliteName,
                        status = latest.status,
                        timeMs = latest.timeMs,
                    )
                }
                .sortedByDescending { it.timeMs }

            if (alerts.isEmpty()) return Result.success()
            val posted = RealtimeNotifications.showActivityAlerts(app, alerts)
            if (posted) {
                val editor = prefs.edit()
                alerts.forEach { alert ->
                    editor.putLong(KEY_LAST_ALERT_PREFIX + alert.noradId, now)
                }
                editor.apply()
            }
            Result.success()
        } catch (_: Throwable) {
            if (runAttemptCount < 2) Result.retry() else Result.success()
        }
    }

    companion object {
        private const val PREFS_NAME = "hamsky_realtime_alerts"
        private const val KEY_LAST_SEEN_ID = "last_seen_report_id"
        private const val KEY_LAST_ALERT_PREFIX = "last_alert_"
        private const val PER_SATELLITE_COOLDOWN_MS = 2 * 60 * 60 * 1000L
    }
}
