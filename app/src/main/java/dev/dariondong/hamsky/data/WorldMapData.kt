package dev.dariondong.hamsky.data

import android.content.Context
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

data class GeoPoint(val lon: Double, val lat: Double)

/** Natural Earth 1:110m land outlines, bundled for an offline native map. */
object WorldMapData {
    @Volatile
    private var cache: List<List<GeoPoint>>? = null

    fun load(context: Context): List<List<GeoPoint>> {
        cache?.let { return it }
        synchronized(this) {
            cache?.let { return it }
            val raw = context.applicationContext.assets
                .open("seed/world_land.json")
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            val decoded = runCatching {
                Json.decodeFromString<List<List<List<Double>>>>(raw)
            }.getOrDefault(emptyList())
            val rings = decoded.mapNotNull { ring ->
                ring.mapNotNull { point ->
                    if (point.size >= 2) GeoPoint(point[0], point[1]) else null
                }.takeIf { it.size >= 3 }
            }
            cache = rings
            return rings
        }
    }
}
