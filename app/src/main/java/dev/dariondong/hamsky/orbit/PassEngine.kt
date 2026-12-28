package dev.dariondong.hamsky.orbit

import com.parodison.orbit.core.satellite.ObserverCoordinates
import com.parodison.orbit.core.satellite.Satellite
import com.parodison.orbit.core.satellite.model.toSatellite
import dev.dariondong.hamsky.data.PassWindow
import dev.dariondong.hamsky.data.SatInfo
import dev.dariondong.hamsky.util.formatFrequency
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/**
 * Offline pass prediction powered by OrbitCore's SGP4/SDP4 port.
 *
 * The heavy loop is allowed to run on Dispatchers.Default; this object has no
 * Android dependencies, which keeps it directly unit-testable on the JVM.
 */
object PassEngine {
    /**
     * The pass list and background worker only ever compute satellites the
     * user explicitly followed in the library. The full global catalog is
     * never propagated in the background.
     */
    fun forFavorites(satellites: List<SatInfo>, favorites: Set<Int>): List<SatInfo> =
        satellites.filter { it.noradId in favorites }

    fun compute(
        satellites: List<SatInfo>,
        observerLat: Double,
        observerLon: Double,
        observerAltKm: Double,
        fromMs: Long,
        windowHours: Int,
        minElevationDeg: Int,
        stepSeconds: Int = 60,
    ): List<PassWindow> {
        if (satellites.isEmpty() || windowHours <= 0) return emptyList()
        val from = Instant.fromEpochMilliseconds(fromMs)
        val searchWindow = windowHours.hours
        val observer = ObserverCoordinates(
            latitudeDeg = observerLat,
            longitudeDeg = observerLon,
            altitudeKm = observerAltKm,
        )
        val result = ArrayList<PassWindow>()

        for (info in satellites) {
            val satellite: Satellite = try {
                info.omm.toSatellite()
            } catch (_: Throwable) {
                continue
            }
            val passes = try {
                satellite.nextPassesFrom(
                    observer = observer,
                    from = from,
                    searchWindow = searchWindow,
                    minElevationDeg = minElevationDeg.toDouble(),
                    stepSeconds = stepSeconds,
                )
            } catch (_: Throwable) {
                continue
            }
            val primary = info.primaryTransmitter
            for (pass in passes) {
                val aosMs = pass.aos.toEpochMilliseconds()
                val losMs = pass.los.toEpochMilliseconds()
                val tcaMs = pass.tca.toEpochMilliseconds()
                if (losMs <= aosMs) continue
                val aosAngles = runCatching { satellite.lookAnglesFrom(observer, pass.aos) }.getOrNull()
                val maxAngles = runCatching { satellite.lookAnglesFrom(observer, pass.tca) }.getOrNull()
                val losAngles = runCatching { satellite.lookAnglesFrom(observer, pass.los) }.getOrNull()
                result += PassWindow(
                    noradId = info.noradId,
                    satelliteName = info.name,
                    aosMs = aosMs,
                    losMs = losMs,
                    tcaMs = tcaMs,
                    maxElevation = pass.maxElevationDeg,
                    aosAzimuth = aosAngles?.azimuthDeg ?: 0.0,
                    maxAzimuth = maxAngles?.azimuthDeg ?: 0.0,
                    losAzimuth = losAngles?.azimuthDeg ?: 0.0,
                    aosRangeRateKmS = aosAngles?.rangeRateKmPerSec ?: 0.0,
                    maxRangeRateKmS = maxAngles?.rangeRateKmPerSec ?: 0.0,
                    losRangeRateKmS = losAngles?.rangeRateKmPerSec ?: 0.0,
                    activity = info.activity,
                    frequencyLabel = primary?.downlinkHz?.let { formatFrequency(it) },
                    mode = primary?.mode,
                    downlinkHz = primary?.downlinkHz,
                    hasSstv = info.isSstv,
                    isHighOrbit = info.omm.meanMotion < 11.25,
                    latestHeardMs = info.latestHeardMs,
                )
            }
        }
        return result.sortedBy { it.aosMs }
    }
}
