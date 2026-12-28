package dev.dariondong.hamsky

import android.app.Application
import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dev.dariondong.hamsky.ai.AiClient
import dev.dariondong.hamsky.data.RssRepository
import dev.dariondong.hamsky.data.SatelliteRepository
import dev.dariondong.hamsky.data.SettingsStore
import dev.dariondong.hamsky.notify.NotificationChannels
import dev.dariondong.hamsky.notify.PassAlarmScheduler
import dev.dariondong.hamsky.notify.PassRefreshWorker
import dev.dariondong.hamsky.notify.RealtimeAlertWorker
import java.util.concurrent.TimeUnit

class HamSkyApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        NotificationChannels.create(this)
        schedulePeriodicRefresh()
    }

    private fun schedulePeriodicRefresh() {
        val request = PeriodicWorkRequestBuilder<PassRefreshWorker>(
            6,
            TimeUnit.HOURS,
            15,
            TimeUnit.MINUTES,
        ).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )

        // Near-real-time activity alerts: WorkManager's minimum periodic cadence.
        val realtimeRequest = PeriodicWorkRequestBuilder<RealtimeAlertWorker>(
            15,
            TimeUnit.MINUTES,
            5,
            TimeUnit.MINUTES,
        )
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            REALTIME_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            realtimeRequest,
        )
    }

    companion object {
        const val PERIODIC_WORK_NAME = "hamsky-pass-refresh"
        const val REALTIME_WORK_NAME = "hamsky-realtime-alerts"
    }
}

class AppGraph(context: Context) {
    val settingsStore = SettingsStore(context)
    val repository = SatelliteRepository(context, settingsStore)
    val rssRepository = RssRepository(context)
    val alarmScheduler = PassAlarmScheduler(context)
    val aiClient: AiClient by lazy { AiClient() }
}
