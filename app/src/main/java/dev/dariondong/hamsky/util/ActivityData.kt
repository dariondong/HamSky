package dev.dariondong.hamsky.util

import dev.dariondong.hamsky.data.SatelliteActivities
import dev.dariondong.hamsky.data.SatelliteActivity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

private val activityJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

private fun JsonObject.firstString(vararg keys: String): String {
    for (key in keys) {
        val element = this[key] ?: continue
        if (element is JsonPrimitive) return element.content.trim()
    }
    return ""
}

private fun JsonObject.intList(vararg keys: String): List<Int> {
    for (key in keys) {
        val element = this[key] ?: continue
        return when (element) {
            is JsonArray -> element.mapNotNull { (it as? JsonPrimitive)?.content?.toIntOrNull() }
            is JsonPrimitive -> element.content.split('、', ',', '，', '/')
                .mapNotNull { it.trim().toIntOrNull() }
            else -> emptyList()
        }
    }
    return emptyList()
}

private fun JsonObject.stringList(vararg keys: String): List<String> {
    for (key in keys) {
        val element = this[key] ?: continue
        return when (element) {
            is JsonArray -> element.mapNotNull { (it as? JsonPrimitive)?.content?.trim() }
                .filter { it.isNotBlank() }
            is JsonPrimitive -> element.content.split('、', ',', '，', '/')
                .map { it.trim() }
                .filter { it.isNotBlank() }
            else -> emptyList()
        }
    }
    return emptyList()
}

/**
 * Tolerant reader for AI activity JSON. Accepts both the canonical
 * {"activities": [...]} form and common variations returned by web models.
 */
fun decodeActivities(text: String): SatelliteActivities {
    if (text.isBlank()) return SatelliteActivities()
    val root = runCatching { activityJson.parseToJsonElement(text) }.getOrNull() ?: return SatelliteActivities()
    val array = when (root) {
        is JsonArray -> root
        is JsonObject -> root["activities"] as? JsonArray ?: return SatelliteActivities()
        else -> return SatelliteActivities()
    }
    val list = array.mapNotNull { element ->
        val obj = element as? JsonObject ?: return@mapNotNull null
        val title = obj.firstString("title", "name")
        val summary = obj.firstString("summary", "detail", "description")
        if (title.isBlank() && summary.isBlank()) return@mapNotNull null
        SatelliteActivity(
            title = title,
            summary = summary,
            whenText = obj.firstString("when", "time", "date"),
            satellites = obj.stringList("satellites", "satellite"),
            source = obj.firstString("source", "url", "link"),
            startsAt = obj.firstString("starts_at", "startsAt", "start"),
            endsAt = obj.firstString("ends_at", "endsAt", "end"),
            satelliteNorads = obj.intList("satellite_norads", "satelliteNorads", "norad_ids"),
        )
    }
    return SatelliteActivities(list)
}

fun encodeActivities(activities: SatelliteActivities): String = activityJson.encodeToString(activities)

fun parseActivityTime(raw: String, endOfDay: Boolean = false): Long? {
    val text = raw.trim()
    if (text.isEmpty()) return null
    val zone = ZoneId.systemDefault()
    return runCatching { Instant.parse(text).toEpochMilli() }.getOrNull()
        ?: runCatching { OffsetDateTime.parse(text).toInstant().toEpochMilli() }.getOrNull()
        ?: runCatching { ZonedDateTime.parse(text).toInstant().toEpochMilli() }.getOrNull()
        ?: runCatching {
            LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()
        }.getOrNull()
        ?: runCatching {
            val date = LocalDate.parse(text)
            val at = if (endOfDay) {
                date.atTime(23, 59, 59).atZone(zone)
            } else {
                date.atStartOfDay(zone)
            }
            at.toInstant().toEpochMilli()
        }.getOrNull()
}

fun SatelliteActivity.startMs(): Long? = parseActivityTime(startsAt)
fun SatelliteActivity.endMs(): Long? = parseActivityTime(endsAt, endOfDay = true)

fun SatelliteActivity.isExpired(nowMs: Long): Boolean {
    val end = endMs() ?: return false
    return end < nowMs
}

/**
 * Human readable local-time window for an activity. Prefers the structured
 * starts_at/ends_at fields so UTC text from the model is not shown as local time.
 */
fun SatelliteActivity.localTimeText(nowMs: Long): String {
    val start = startMs()
    val end = endMs()
    if (start == null && end == null) return whenText
    val startText = start?.let { "${it.dayLabel(nowMs)} ${it.clockText()}" }
    val endText = end?.let {
        val day = it.dayLabel(nowMs)
        if (start != null && day == start.dayLabel(nowMs)) it.clockText() else "$day ${it.clockText()}"
    }
    return when {
        startText != null && endText != null -> "$startText–$endText"
        startText != null -> "开始 $startText"
        else -> "截止 $endText"
    }
}

/**
 * Keep existing cards when a later web search only returns a partial update,
 * merge same events by title/start, remove expired events and sort by start time.
 */
fun mergeActivities(
    existing: SatelliteActivities,
    incoming: SatelliteActivities,
    nowMs: Long,
    limit: Int = 16,
): SatelliteActivities {
    val merged = LinkedHashMap<String, SatelliteActivity>()
    fun titleKey(activity: SatelliteActivity): String = activity.title.trim().lowercase()
    fun keyOf(activity: SatelliteActivity): String {
        val start = activity.startsAt.trim().lowercase()
        val title = titleKey(activity)
        return if (start.isNotEmpty()) "$title|$start" else "$title|${activity.whenText.trim().lowercase()}"
    }
    existing.activities.filterNot { it.isExpired(nowMs) }.forEach { merged[keyOf(it)] = it }
    incoming.activities.filterNot { it.isExpired(nowMs) }.forEach { fresh ->
        var key = keyOf(fresh)
        if (key !in merged && fresh.startsAt.isNotBlank()) {
            // Older stored cards had no starts_at. Upgrade the same event by
            // title instead of showing a duplicate after the schema change.
            val oldKey = merged.entries.firstOrNull { (_, old) ->
                titleKey(old) == titleKey(fresh) && old.startsAt.isBlank()
            }?.key
            if (oldKey != null) key = oldKey
        }
        val old = merged[key]
        merged[key] = if (old == null) {
            fresh
        } else {
            old.copy(
                title = fresh.title.ifBlank { old.title },
                summary = fresh.summary.ifBlank { old.summary },
                whenText = fresh.whenText.ifBlank { old.whenText },
                satellites = (old.satellites + fresh.satellites).distinct(),
                source = fresh.source.ifBlank { old.source },
                startsAt = fresh.startsAt.ifBlank { old.startsAt },
                endsAt = fresh.endsAt.ifBlank { old.endsAt },
                satelliteNorads = (old.satelliteNorads + fresh.satelliteNorads).distinct(),
            )
        }
    }
    val sorted = merged.values.sortedWith(
        compareBy<SatelliteActivity> { it.startMs() ?: Long.MAX_VALUE }
            .thenBy { it.endMs() ?: Long.MAX_VALUE },
    )
    return SatelliteActivities(sorted.take(limit))
}
