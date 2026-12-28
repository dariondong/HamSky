package dev.dariondong.hamsky

import com.parodison.orbit.core.satellite.model.OrbitMeanElementsMessage
import com.parodison.orbit.core.satellite.model.toSatellite
import dev.dariondong.hamsky.data.ActivityLevel
import dev.dariondong.hamsky.data.SatInfo
import dev.dariondong.hamsky.orbit.PassEngine
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Instant

class PassEngineTest {
    private val iss = OrbitMeanElementsMessage(
        objectName = "ISS (ZARYA)",
        objectId = "1998-067A",
        epoch = Instant.parse("2026-12-27T13:44:07Z"),
        meanMotion = 15.50017779,
        eccentricity = 0.0006527,
        inclination = 51.6325,
        raOfAscNode = 62.9168,
        argOfPericenter = 173.3983,
        meanAnomaly = 186.7093,
        ephemerisType = 0,
        classificationType = "U",
        noradCatId = 25544,
        elementSetNo = 999,
        revAtEpoch = 60173,
        bstar = 9.499575e-05,
        meanMotionDot = 4.973e-05,
        meanMotionDdot = 0.0,
    )

    @Test
    fun predictsAPassWhenObserverIsUnderTheSatellite() {
        val satellite = iss.toSatellite()
        val subPoint = satellite.subPointAt(iss.epoch)
        val info = SatInfo(
            noradId = 25544,
            name = "ISS",
            fullName = "ISS (ZARYA)",
            objectId = "1998-067A",
            omm = iss,
            epochMs = iss.epoch.toEpochMilliseconds(),
            amsatNames = listOf("ISS [FM]"),
            website = null,
            reportCount = 0,
            latestReportMs = null,
            latestStatus = null,
            latestCallsign = null,
            latestGrid = null,
            transmitters = emptyList(),
            activity = ActivityLevel.UNKNOWN,
        )

        val passes = PassEngine.compute(
            satellites = listOf(info),
            observerLat = subPoint.latitudeDeg,
            observerLon = subPoint.longitudeDeg,
            observerAltKm = 0.0,
            fromMs = iss.epoch.toEpochMilliseconds(),
            windowHours = 2,
            minElevationDeg = 5,
            stepSeconds = 30,
        )

        assertTrue("expected at least one overhead pass", passes.isNotEmpty())
        val pass = passes.first()
        assertTrue(pass.losMs > pass.aosMs)
        assertTrue(pass.maxElevation >= 5.0)
        assertFalse(pass.satelliteName.isBlank())
        assertTrue(pass.tcaMs in pass.aosMs..pass.losMs)
    }
}
