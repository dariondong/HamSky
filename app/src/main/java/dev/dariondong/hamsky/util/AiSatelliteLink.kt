package dev.dariondong.hamsky.util

import dev.dariondong.hamsky.data.SatInfo

/** Normalize an AI-provided satellite name for matching against the local catalog. */
fun normalizeAiSatelliteName(raw: String): String {
    return raw.uppercase()
        .replace(Regex("\\([^)]*\\)"), " ")
        .replace(Regex("\\[[^]]*\\]"), " ")
        .replace(Regex("[^A-Z0-9]"), "")
}

/**
 * Resolve a name from an AI activity to a satellite in the bundled catalog.
 * Exact normalized matches are required to avoid AO-7 being confused with AO-73.
 */
fun findSatelliteForAiName(name: String, satellites: List<SatInfo>): SatInfo? {
    val query = normalizeAiSatelliteName(name)
    if (query.isEmpty()) return null
    val alias = when (query) {
        "INTERNATIONALSPACESTATION", "SPACESTATIONISS" -> "ISS"
        "CHINESESPACESTATION", "TIANGONG" -> "CSS"
        else -> null
    }
    val target = alias ?: query
    return satellites.firstOrNull { sat ->
        val variants = buildList {
            add(sat.name)
            add(sat.fullName)
            addAll(sat.amsatNames)
        }
        variants.any { normalizeAiSatelliteName(it) == target }
    }
}

fun aiSatelliteNorads(names: List<String>, satellites: List<SatInfo>): Set<Int> {
    return names.asSequence()
        .mapNotNull { findSatelliteForAiName(it, satellites) }
        .map { it.noradId }
        .toSet()
}
