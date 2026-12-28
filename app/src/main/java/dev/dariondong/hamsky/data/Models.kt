package dev.dariondong.hamsky.data

import com.parodison.orbit.core.satellite.model.OrbitMeanElementsMessage
import dev.dariondong.hamsky.util.formatFrequency
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ---------------------------------------------------------------------------
// Public API payloads (only the fields HamSky actually uses are modeled).
// ---------------------------------------------------------------------------

@Serializable
data class AmsatCatalogResponse(
    val data: List<AmsatCatalogItem> = emptyList(),
)

@Serializable
data class AmsatCatalogItem(
    val id: Int = 0,
    @SerialName("name") val apiName: String = "",
    @SerialName("display_name") val displayName: String = "",
    val website: String? = null,
    @SerialName("norad_cat_id") val noradCatId: Int? = null,
    @SerialName("report_count") val reportCount: Int = 0,
    @SerialName("latest_observation_time") val latestObservationTime: String? = null,
    @SerialName("latest_reported_time") val latestReportedTime: String? = null,
)

@Serializable
data class AmsatGpName(
    @SerialName("AMSAT_NAME") val amsatName: String = "",
    @SerialName("NORAD_CAT_ID") val noradCatId: Int? = null,
)

@Serializable
data class SatnogsTleItem(
    @SerialName("tle0") val tle0: String = "",
    @SerialName("tle1") val tle1: String = "",
    @SerialName("tle2") val tle2: String = "",
    @SerialName("norad_cat_id") val noradCatId: Int? = null,
    @SerialName("updated") val updated: String? = null,
)

@Serializable
data class AmsatReportsResponse(
    val data: List<AmsatReportItem> = emptyList(),
)

@Serializable
data class AmsatReportItem(
    val id: Long = 0,
    @SerialName("name") val apiName: String = "",
    @SerialName("satellite_display_name") val satelliteDisplayName: String = "",
    @SerialName("norad_cat_id") val noradCatId: Int? = null,
    @SerialName("observation_time") val observationTime: String? = null,
    @SerialName("reported_time") val reportedTime: String? = null,
    val callsign: String = "",
    val report: String = "",
    @SerialName("grid_square") val gridSquare: String? = null,
)

@Serializable
data class AmsatSummaryResponse(
    val data: List<AmsatSummaryItem> = emptyList(),
)

@Serializable
data class AmsatSummaryItem(
    @SerialName("name") val apiName: String = "",
    @SerialName("satellite_display_name") val satelliteDisplayName: String = "",
    @SerialName("norad_cat_id") val noradCatId: Int? = null,
    val report: String = "",
    @SerialName("report_count") val reportCount: Int = 0,
    @SerialName("latest_observation_time") val latestObservationTime: String? = null,
    @SerialName("latest_reported_time") val latestReportedTime: String? = null,
)

@Serializable
data class SatnogsTransmitterItem(
    val uuid: String = "",
    val description: String = "",
    val alive: Boolean = false,
    @SerialName("uplink_low") val uplinkLow: Long? = null,
    @SerialName("downlink_low") val downlinkLow: Long? = null,
    val mode: String? = null,
    @SerialName("norad_cat_id") val noradCatId: Long? = null,
    val status: String? = null,
    val updated: String? = null,
)

// ---------------------------------------------------------------------------
// App domain models
// ---------------------------------------------------------------------------

enum class ActivityLevel {
    CREW, HEARD, TELEMETRY, QUIET, UNKNOWN
}

data class TransmitterInfo(
    val mode: String,
    val downlinkHz: Long?,
    val uplinkHz: Long?,
    val description: String,
    val alive: Boolean,
)

data class AmsatReportMode(
    val apiName: String,
    val displayName: String,
)

@Serializable
data class SatelliteActivity(
    val title: String = "",
    val summary: String = "",
    @SerialName("when") val whenText: String = "",
    val satellites: List<String> = emptyList(),
    val source: String = "",
    @SerialName("starts_at") val startsAt: String = "",
    @SerialName("ends_at") val endsAt: String = "",
    @SerialName("satellite_norads") val satelliteNorads: List<Int> = emptyList(),
)

@Serializable
data class SatelliteActivities(
    val activities: List<SatelliteActivity> = emptyList(),
)

data class SatInfo(
    val noradId: Int,
    val name: String,
    val fullName: String,
    val objectId: String,
    val omm: OrbitMeanElementsMessage,
    val epochMs: Long,
    val amsatNames: List<String>,
    val website: String?,
    val reportCount: Int,
    val latestReportMs: Long?,
    val latestStatus: String?,
    val latestCallsign: String?,
    val latestGrid: String?,
    val transmitters: List<TransmitterInfo>,
    val activity: ActivityLevel,
    val recentHeardCount: Int = 0,
    val reportModes: List<AmsatReportMode> = emptyList(),
    val latestHeardMs: Long? = null,
) {
    val isActive: Boolean get() = activity == ActivityLevel.HEARD || activity == ActivityLevel.CREW
    val isSstv: Boolean get() = transmitters.any { it.mode?.contains("SSTV", ignoreCase = true) == true }
    val primaryTransmitter: TransmitterInfo? get() = transmitters.firstOrNull { it.downlinkHz != null }

    /** Free-text index for the catalog search. */
    val searchText: String by lazy {
        buildString {
            append(name).append(' ').append(fullName).append(' ').append(noradId).append(' ')
            append(objectId).append(' ')
            amsatNames.forEach { append(it).append(' ') }
            transmitters.forEach { tx ->
                append(tx.mode).append(' ')
                tx.downlinkHz?.let { append(it).append(' ') }
                append(tx.description).append(' ')
            }
        }.lowercase()
    }
}

data class ReportInfo(
    val id: Long,
    val noradId: Int?,
    val satelliteName: String,
    val status: String,
    val callsign: String,
    val grid: String,
    val timeMs: Long,
)

data class SummaryInfo(
    val noradId: Int?,
    val satelliteName: String,
    val status: String,
    val reportCount: Int,
    val latestReportMs: Long?,
)

data class DataSnapshot(
    val satellites: List<SatInfo> = emptyList(),
    val reports: List<ReportInfo> = emptyList(),
    val summaries: List<SummaryInfo> = emptyList(),
    val orbitalEpochMs: Long = 0L,
    val gpFetchedAtMs: Long = 0L,
    val activityFetchedAtMs: Long = 0L,
    val txFetchedAtMs: Long = 0L,
) {
    val lastSyncMs: Long get() = maxOf(gpFetchedAtMs, activityFetchedAtMs, txFetchedAtMs)
    val fromBundledSeed: Boolean get() = gpFetchedAtMs == 0L
}

data class PassWindow(
    val noradId: Int,
    val satelliteName: String,
    val aosMs: Long,
    val losMs: Long,
    val tcaMs: Long,
    val maxElevation: Double,
    val aosAzimuth: Double,
    val maxAzimuth: Double,
    val losAzimuth: Double,
    val aosRangeRateKmS: Double,
    val maxRangeRateKmS: Double,
    val losRangeRateKmS: Double,
    val activity: ActivityLevel,
    val frequencyLabel: String?,
    val mode: String?,
    val downlinkHz: Long?,
    val hasSstv: Boolean = false,
    val isHighOrbit: Boolean = false,
    val latestHeardMs: Long? = null,
) {
    val durationMs: Long get() = (losMs - aosMs).coerceAtLeast(0L)
    val key: String get() = "$noradId:$aosMs"

    /** A pass can be recomputed with a slightly different AOS; mute by NORAD + near start. */
    fun isMuted(mutedKeys: Set<String>): Boolean {
        if (key in mutedKeys) return true
        for (raw in mutedKeys) {
            val separator = raw.lastIndexOf(':')
            if (separator <= 0) continue
            val norad = raw.substring(0, separator).toIntOrNull() ?: continue
            val start = raw.substring(separator + 1).toLongOrNull() ?: continue
            if (norad != noradId) continue
            val distance = if (start > aosMs) start - aosMs else aosMs - start
            if (distance <= 300_000L) return true
        }
        return false
    }
}

enum class NotifyScope {
    FOLLOWED, ACTIVE
}

data class UserSettings(
    val callsign: String = "",
    val observerLat: Double = 0.0,
    val observerLon: Double = 0.0,
    val observerAltM: Double = 0.0,
    val locationLabel: String = "未设置位置",
    val locationSource: String = "unset",
    val onboardingCompleted: Boolean = false,
    val favorites: Set<Int> = emptySet(),
    val mutedPassKeys: Set<String> = emptySet(),
    val leadMinutes: Int = 10,
    val minElevation: Int = 10,
    val notifyEnabled: Boolean = true,
    val notifyAtStart: Boolean = true,
    val liveActivityEnabled: Boolean = true,
    val notifyActivity: Boolean = true,
    val notifyScope: NotifyScope = NotifyScope.FOLLOWED,
    val avatarPath: String = "",
    val aiBaseUrl: String = "https://api.deepseek.com",
    val aiModel: String = "deepseek-flash",
    val aiApiKey: String = "",
    val aiBriefing: String = "",
    val aiBriefingAtMs: Long = 0L,
    val aiActivitiesJson: String = "",
    val aiActivitiesAtMs: Long = 0L,
    val aiActivityTrace: String = "",
    val spaceTrackUser: String = "",
    val spaceTrackPassword: String = "",
    val customTleUrl: String = "",
)

@Serializable
data class RssItem(
    val id: String,
    val sourceId: String,
    val sourceName: String,
    val title: String,
    val link: String,
    val publishedMs: Long,
    val summary: String,
)

@Serializable
data class RssTranslation(
    val title: String,
    val summary: String,
)

data class RssSnapshot(
    val items: List<RssItem> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val lastUpdatedMs: Long = 0L,
)

data class RefreshResult(
    val updatedSources: List<String> = emptyList(),
    val errors: List<String> = emptyList(),
    val throttled: Boolean = false,
) {
    val message: String
        get() = when {
            errors.isNotEmpty() && updatedSources.isEmpty() -> "更新失败：${errors.first()}"
            errors.isNotEmpty() -> "已更新${updatedSources.joinToString("、")}，但${errors.first()}"
            updatedSources.isNotEmpty() -> "已更新${updatedSources.joinToString("、")}"
            throttled -> "数据刚刚更新过，稍后再试"
            else -> "数据已是最新"
        }
}
