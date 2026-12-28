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
    fun maidenheadCenterRoundTrips() {
        val center = maidenheadToLatLon("FN31")
        assertNotNull(center)
        assertEquals(
            "FN31",
            latLonToMaidenhead(center!!.first, center.second),
        )
    }

    @Test
    fun sixCharacterGridUsesSubsquareCenter() {
        val center = maidenheadToLatLon("FN31aa")
        assertNotNull(center)
        assertEquals(
            "FN31AA",
            latLonToMaidenhead(center!!.first, center.second, 6),
        )
    }

    @Test
    fun invalidLocatorsAreRejected() {
        assertNull(maidenheadToLatLon("ZZ99"))
        assertNull(maidenheadToLatLon("FN3"))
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
