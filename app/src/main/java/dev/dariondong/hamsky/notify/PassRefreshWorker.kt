package dev.dariondong.hamsky.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.dariondong.hamsky.HamSkyApp
import dev.dariondong.hamsky.orbit.PassEngine

/**
 * Every six hours (and after boot/package replacement):
 *  - refresh stale orbital/activity data when possible,
 *  - recalculate passes for the current location,
 *  - rebuild the rolling window of exact pass alarms.
 *
 * Missing network does not fail the work: the last cached data is used.
 */
class PassRefreshWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? HamSkyApp ?: return Result.failure()
        return try {
            val graph = app.graph
            graph.repository.initialize()
            runCatching { graph.repository.refreshIfStale(force = false) }
            val snapshot = graph.repository.snapshot.value
            if (snapshot.satellites.isEmpty()) {
                return if (runAttemptCount < 3) Result.retry() else Result.failure()
            }
            val settings = graph.settingsStore.settings.value
            if (settings.locationSource == "unset") {
                graph.alarmScheduler.reschedule(emptyList(), settings)
                return Result.success()
            }
            val now = System.currentTimeMillis()
            val passes = PassEngine.compute(
                satellites = PassEngine.forFavorites(snapshot.satellites, settings.favorites),
                observerLat = settings.observerLat,
                observerLon = settings.observerLon,
                observerAltKm = settings.observerAltM / 1000.0,
                fromMs = now - 30 * 60 * 1000L,
                windowHours = 48,
                minElevationDeg = settings.minElevation,
                stepSeconds = 60,
            )
            graph.alarmScheduler.reschedule(passes, settings)
            Result.success()
        } catch (_: Throwable) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
