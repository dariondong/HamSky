package dev.dariondong.hamsky

import dev.dariondong.hamsky.data.SatnogsTleItem
import dev.dariondong.hamsky.data.toOrbitMeanElements
import dev.dariondong.hamsky.data.parseTleSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.ZoneOffset

class TleParserTest {
    @Test
    fun satnogsTleBecomesUsableOmm() {
        val omm = SatnogsTleItem(
            tle0 = "0 LAPAN-A2",
            tle1 = "1 40931U          26310.02679193  .00000000  00000-0  10000-5 0    05",
            tle2 = "2 40931   6.0006 233.5524 0012733 338.8432 318.4368 14.79344801    06",
            noradCatId = 40931,
        ).toOrbitMeanElements()
        assertNotNull(omm)
        omm!!
        assertEquals(40931L, omm.noradCatId)
        assertEquals("LAPAN-A2", omm.objectName)
        assertEquals(14.79344801, omm.meanMotion, 1e-8)
        assertEquals(6.0006, omm.inclination, 1e-4)
        assertEquals(0.0012733, omm.eccentricity, 1e-9)
        assertEquals(1e-6, omm.bstar, 1e-10)
        val epoch = java.time.Instant.ofEpochMilli(omm.epoch.toEpochMilliseconds())
            .atZone(ZoneOffset.UTC)
        assertEquals(2026, epoch.year)
        assertEquals(11, epoch.monthValue)
        assertEquals(6, epoch.dayOfMonth)
    }

    @Test
    fun spaceTrackTleTextIsParsed() {
        val text = """
            LAPAN-A2
            1 40931U          26310.02679193  .00000000  00000-0  10000-5 0    05
            2 40931   6.0006 233.5524 0012733 338.8432 318.4368 14.79344801    06
        """.trimIndent()
        val list = parseTleSet(text)
        assertEquals(1, list.size)
        assertEquals("LAPAN-A2", list[0].objectName)
        assertEquals(40931L, list[0].noradCatId)
    }
}
