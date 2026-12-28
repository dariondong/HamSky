package dev.dariondong.hamsky.data

import com.parodison.orbit.core.satellite.model.OrbitMeanElementsMessage
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.pow
import kotlin.time.Instant

/**
 * SatNOGS returns conventional TLE lines while the rest of HamSky stores OMM.
 * Convert the fields we need so a fresh SatNOGS element set can participate in
 * the same "newest epoch wins" merge as CelesTrak and AMSAT.
 */
fun SatnogsTleItem.toOrbitMeanElements(): OrbitMeanElementsMessage? = runCatching {
    val line1 = tle1.trimEnd()
    val line2 = tle2.trimEnd()
    if (line1.length < 68 || line2.length < 63) {
        null
    } else {
    val year2 = line1.substring(18, 20).trim().toInt()
    val epochDay = line1.substring(20, 32).trim().toDouble()
    val year = if (year2 < 57) 2000 + year2 else 1900 + year2
    val yearStart = LocalDate.of(year, 1, 1)
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()
    val epochMs = yearStart + ((epochDay - 1.0) * 86_400_000.0).toLong()
    val norad = noradCatId?.toLong() ?: line1.substring(2, 7).trim().toLong()
    OrbitMeanElementsMessage(
        objectName = tle0.removePrefix("0 ").trim().ifBlank { "NORAD $norad" },
        objectId = line1.substring(9, 17).trim(),
        epoch = Instant.fromEpochMilliseconds(epochMs),
        meanMotion = line2.substring(52, 63).trim().toDouble(),
        eccentricity = line2.substring(26, 33).trim().toDouble() / 10_000_000.0,
        inclination = line2.substring(8, 16).trim().toDouble(),
        raOfAscNode = line2.substring(17, 25).trim().toDouble(),
        argOfPericenter = line2.substring(34, 42).trim().toDouble(),
        meanAnomaly = line2.substring(43, 51).trim().toDouble(),
        ephemerisType = line1.substring(62, 63).trim().toLongOrNull() ?: 0L,
        classificationType = line1[7].toString(),
        noradCatId = norad,
        elementSetNo = line1.substring(64, 68).trim().toLongOrNull() ?: 0L,
        revAtEpoch = line2.substring(63, 68).trim().toLongOrNull() ?: 0L,
        bstar = parseTleExponent(line1.substring(53, 61)),
        meanMotionDot = parseTleExponent(line1.substring(33, 43)),
        meanMotionDdot = parseTleExponent(line1.substring(44, 52)),
    )
    }
}.getOrNull()

private fun parseTleExponent(raw: String): Double {
    val text = raw.trim()
    if (text.isEmpty()) return 0.0
    if (text.contains('.')) return text.toDoubleOrNull() ?: 0.0
    val exponentIndex = text.indexOfLast { it == '+' || it == '-' }
    val mantissaPart = if (exponentIndex > 0) text.substring(0, exponentIndex) else text
    val exponent = if (exponentIndex > 0) text.substring(exponentIndex).toIntOrNull() ?: 0 else 0
    val sign = if (mantissaPart.startsWith("-")) -1.0 else 1.0
    val digits = mantissaPart.removePrefix("-").removePrefix("+")
    val mantissa = digits.toDoubleOrNull()?.div(10.0.pow(digits.length)) ?: 0.0
    return sign * mantissa * 10.0.pow(exponent)
}

/** Parse a Space-Track 2/3-line TLE text response into OMM elements. */
fun parseTleSet(text: String): List<OrbitMeanElementsMessage> {
    if (text.isBlank()) return emptyList()
    val lines = text.lines().map { it.trimEnd() }
    val result = mutableListOf<OrbitMeanElementsMessage>()
    var index = 0
    while (index + 1 < lines.size) {
        val line1 = lines[index]
        val line2 = lines[index + 1]
        if (line1.length >= 7 && line1.startsWith("1 ") && line2.startsWith("2 ")) {
            val name = lines.getOrNull(index - 1)
                ?.takeIf { !it.startsWith("1 ") && !it.startsWith("2 ") }
                .orEmpty()
            val norad = line1.substring(2, 7).trim().toIntOrNull()
            if (norad != null) {
                SatnogsTleItem(
                    tle0 = name,
                    tle1 = line1,
                    tle2 = line2,
                    noradCatId = norad,
                ).toOrbitMeanElements()?.let { result += it }
            }
            index += 2
        } else {
            index += 1
        }
    }
    return result
}
