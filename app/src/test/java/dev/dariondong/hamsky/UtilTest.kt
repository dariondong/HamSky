package dev.dariondong.hamsky

import dev.dariondong.hamsky.util.formatFrequency
import dev.dariondong.hamsky.util.formatFrequencyNarrow
import dev.dariondong.hamsky.util.latLonToMaidenhead
import dev.dariondong.hamsky.util.maidenheadToLatLon
import dev.dariondong.hamsky.util.parseIsoToMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UtilTest {
    @Test
    fun gaozhouFallsInOl51() {
        assertEquals("OL51", latLonToMaidenhead(21.918, 110.853))
        assertEquals("OL51", latLonToMaidenhead(21.5, 111.0))
    }

    @Test
    fun maidenheadCenterRoundTrips() {
        val center = maidenheadToLatLon("OL51")
        assertNotNull(center)
        assertEquals(21.5, center!!.first, 0.001)
        assertEquals(111.0, center.second, 0.001)
        assertEquals("OL51", latLonToMaidenhead(center.first, center.second))
    }

    @Test
    fun sixCharacterGridUsesSubsquareCenter() {
        val center = maidenheadToLatLon("OL51aa")
        assertNotNull(center)
        assertEquals(21.020833, center!!.first, 0.0001)
        assertEquals(110.041667, center.second, 0.0001)
        assertEquals("OL51AA", latLonToMaidenhead(center.first, center.second, 6))
    }

    @Test
    fun invalidLocatorsAreRejected() {
        assertNull(maidenheadToLatLon("ZZ99"))
        assertNull(maidenheadToLatLon("OL5"))
        assertNull(maidenheadToLatLon("hello"))
    }

    @Test
    fun frequencyFormattingIsCompact() {
        assertEquals("435.1 MHz", formatFrequency(435_100_000))
        assertEquals("145.96 MHz", formatFrequency(145_960_000))
        assertEquals("29.4 MHz", formatFrequency(29_400_000))
        assertEquals("—", formatFrequency(null))
        assertEquals("435.1M", formatFrequencyNarrow(435_100_000))
    }

    @Test
    fun isoTimeParsingUsesUtc() {
        assertEquals(1_795_268_800_000L, parseIsoToMs("2026-11-21T13:46:40Z"))
        assertNull(parseIsoToMs("not-a-date"))
        assertTrue(parseIsoToMs("2026-12-28T01:24:00Z")!! > 0L)
    }
}
