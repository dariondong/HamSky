package dev.dariondong.hamsky.data

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray

/**
 * Decode a JSON array one element at a time. AMSAT's GP feed sometimes
 * contains placeholder entries with no orbit elements; one broken entry must
 * not discard the other usable satellites.
 */
internal inline fun <reified T> decodeJsonArrayEntries(json: Json, raw: String): List<T> {
    if (raw.isBlank()) return emptyList()
    val elements = runCatching { json.parseToJsonElement(raw).jsonArray }.getOrNull().orEmpty()
    return elements.mapNotNull { element ->
        runCatching { json.decodeFromString<T>(element.toString()) }.getOrNull()
    }
}
