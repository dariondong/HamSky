package dev.dariondong.hamsky

import com.parodison.orbit.core.satellite.model.OrbitMeanElementsMessage
import dev.dariondong.hamsky.data.decodeJsonArrayEntries
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SatelliteLibraryDataTest {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private fun seed(name: String): String {
        val candidates = listOf(
            File("src/main/assets/seed/$name"),
            File("app/src/main/assets/seed/$name"),
        )
        val file = candidates.firstOrNull { it.isFile }
            ?: error("seed not found: $name in ${File(".").absolutePath}")
        return file.readText()
    }

    @Test
    fun invalidAmsatGpEntriesAreSkippedInsteadOfDroppingTheWholeFeed() {
        val entries = decodeJsonArrayEntries<OrbitMeanElementsMessage>(json, seed("gp_amsat.json"))
        assertEquals(89, entries.size)
        assertTrue(entries.all { it.noradCatId > 0 })
        assertTrue(entries.any { it.objectName.contains("DELFI", ignoreCase = true) })
    }

    @Test
    fun mergedLibraryContainsAmsatOnlySatellites() {
        val celestrak = decodeJsonArrayEntries<OrbitMeanElementsMessage>(json, seed("gp.json"))
        val amsat = decodeJsonArrayEntries<OrbitMeanElementsMessage>(json, seed("gp_amsat.json"))
        val ids = (celestrak + amsat)
            .map { it.noradCatId }
            .filter { it > 0 }
            .toSet()
        assertEquals(139, ids.size)
        assertTrue(ids.contains(39428)) // DELFI-N3XT, present in AMSAT GP but not CelesTrak amateur
    }
}
