package dev.dariondong.hamsky.data

import android.content.Context
import android.content.SharedPreferences
import com.parodison.orbit.core.satellite.model.OrbitMeanElementsMessage
import dev.dariondong.hamsky.util.parseIsoToMs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Instant
import java.io.File
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/**
 * Fetches and merges the three public data sources:
 *
 *  - CelesTrak GP (OMM JSON) for orbital elements
 *  - AMSAT Satellite Status API for crowd-sourced reports/summary
 *  - SatNOGS DB for active transmitters
 *
 * Every source is cached in app-private files. A bundled snapshot makes the
 * first launch useful even if the network is unavailable.
 */
class SatelliteRepository(context: Context, private val settingsStore: SettingsStore) {
    private val appContext = context.applicationContext
    private val assets = appContext.assets
    private val cacheDir = File(appContext.filesDir, "hamsky-cache").apply { mkdirs() }
    private val dataPrefs: SharedPreferences =
        appContext.getSharedPreferences("hamsky_data", Context.MODE_PRIVATE)

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        coerceInputValues = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build()

    private val mutex = Mutex()
    private var initialized = false

    private val _snapshot = MutableStateFlow(DataSnapshot())
    val snapshot: StateFlow<DataSnapshot> = _snapshot.asStateFlow()

    suspend fun initialize() {
        if (initialized) return
        mutex.withLock {
            if (initialized) return@withLock
            _snapshot.value = buildSnapshot()
            initialized = true
        }
    }

    /**
     * Fetch what is stale. Network failures keep the last good cache. Manual
     * refreshes bypass normal TTLs but still respect AMSAT's 5-minute polling
     * guideline and the other sources' minimum intervals.
     */
    suspend fun refreshIfStale(force: Boolean = false): RefreshResult {
        initialize()
        return mutex.withLock {
            val now = System.currentTimeMillis()
            val lastGp = dataPrefs.getLong(KEY_LAST_GP, 0L)
            val lastAmsat = dataPrefs.getLong(KEY_LAST_AMSAT, 0L)
            val lastTx = dataPrefs.getLong(KEY_LAST_TX, 0L)
            val lastTle = dataPrefs.getLong(KEY_LAST_TLE, 0L)

            val gpDue = if (force) now - lastGp >= GP_MIN_INTERVAL_MS else now - lastGp >= GP_TTL_MS
            val amsatDue = if (force) now - lastAmsat >= AMSAT_MIN_INTERVAL_MS else now - lastAmsat >= AMSAT_TTL_MS
            val txDue = if (force) now - lastTx >= TX_MIN_INTERVAL_MS else now - lastTx >= TX_TTL_MS
            val tleDue = if (force) now - lastTle >= TLE_MIN_INTERVAL_MS else now - lastTle >= TLE_TTL_MS
            val settings = settingsStore.settings.value
            val spaceTrackUser = settings.spaceTrackUser.trim()
            val spaceTrackPassword = settings.spaceTrackPassword
            val lastSpaceTrack = dataPrefs.getLong(KEY_LAST_SPACE_TRACK, 0L)
            val spaceTrackDue = spaceTrackUser.isNotBlank() && spaceTrackPassword.isNotBlank() &&
                (force || now - lastSpaceTrack >= SPACE_TRACK_TTL_MS)
            val customUrl = settings.customTleUrl.trim()
            val lastCustomTle = dataPrefs.getLong(KEY_LAST_CUSTOM_TLE, 0L)
            val customTleDue = customUrl.isNotBlank() &&
                (force || now - lastCustomTle >= CUSTOM_TLE_TTL_MS)

            if (!gpDue && !amsatDue && !txDue && !tleDue && !spaceTrackDue && !customTleDue) {
                return@withLock RefreshResult(throttled = force)
            }

            val requests = buildList {
                if (gpDue) {
                    add(FetchTarget("gp.json", CELESTRAK_URL, "轨道"))
                    add(FetchTarget("gp_amsat.json", AMSAT_GP_URL, "轨道"))
                    add(FetchTarget("gp_weather.json", CELESTRAK_WEATHER_URL, "轨道"))
                    add(FetchTarget("gp_stations.json", CELESTRAK_STATIONS_URL, "轨道"))
                    add(FetchTarget("gp_cubesat.json", CELESTRAK_CUBESAT_URL, "轨道"))
                    add(FetchTarget("gp_active.json", CELESTRAK_ACTIVE_URL, "轨道"))
                }
                if (amsatDue) {
                    add(FetchTarget("catalog.json", AMSAT_CATALOG_URL, "活动"))
                    add(FetchTarget("reports.json", AMSAT_REPORTS_URL, "活动"))
                    add(FetchTarget("summary.json", AMSAT_SUMMARY_URL, "活动"))
                }
                if (txDue) add(FetchTarget("transmitters.json", SATNOGS_TX_URL, "发射机"))
                if (tleDue) add(FetchTarget("tles.json", SATNOGS_TLE_URL, "轨道"))
                if (customTleDue) {
                    add(FetchTarget("custom_tle.txt", customUrl, "自定义 TLE", "*/*"))
                }
            }

            val outcomes = coroutineScope {
                requests.map { target ->
                    async(Dispatchers.IO) { fetchOne(target) }
                }.awaitAll()
            }

            val errors = mutableListOf<String>()
            val updatedSources = linkedSetOf<String>()
            var gpOk = false
            var reportsOk = false
            var amsatAnyOk = false
            var txOk = false
            var tleOk = false
            var customOk = false

            for (outcome in outcomes) {
                val body = outcome.body
                if (body != null) {
                    try {
                        writeCache(outcome.name, body)
                        when (outcome.name) {
                            "gp.json", "gp_amsat.json", "gp_weather.json", "gp_stations.json", "gp_cubesat.json", "gp_active.json" -> {
                                gpOk = true
                                updatedSources += "轨道"
                            }
                            "tles.json" -> {
                                tleOk = true
                                updatedSources += "轨道"
                            }
                            "custom_tle.txt" -> {
                                customOk = true
                                updatedSources += "轨道"
                            }
                            "reports.json" -> { reportsOk = true; amsatAnyOk = true; updatedSources += "活动" }
                            "catalog.json", "summary.json" -> { amsatAnyOk = true; if ("活动" !in updatedSources) updatedSources += "活动" }
                            "transmitters.json" -> { txOk = true; updatedSources += "发射机" }
                        }
                    } catch (t: Throwable) {
                        errors += "${outcome.label}缓存写入失败"
                    }
                } else {
                    errors += "${outcome.label}：${outcome.error ?: "网络错误"}"
                }
            }

            val editor = dataPrefs.edit()
            var spaceTrackOk = false
            if (spaceTrackDue) {
                val outcome = fetchSpaceTrack(spaceTrackUser, spaceTrackPassword)
                if (outcome.body != null) {
                    try {
                        writeCache(outcome.name, outcome.body)
                        spaceTrackOk = true
                        updatedSources += "轨道"
                    } catch (_: Throwable) {
                        errors += "${outcome.label}缓存写入失败"
                    }
                } else {
                    errors += "${outcome.label}：${outcome.error ?: "网络错误"}"
                }
            }

            if (gpOk) editor.putLong(KEY_LAST_GP, now)
            if (amsatAnyOk) editor.putLong(KEY_LAST_AMSAT, now)
            if (reportsOk) editor.putLong(KEY_LAST_REPORTS, now)
            if (txOk) editor.putLong(KEY_LAST_TX, now)
            if (tleOk) editor.putLong(KEY_LAST_TLE, now)
            if (spaceTrackOk) editor.putLong(KEY_LAST_SPACE_TRACK, now)
            if (customOk) editor.putLong(KEY_LAST_CUSTOM_TLE, now)
            editor.apply()
            _snapshot.value = buildSnapshot()
            RefreshResult(
                updatedSources = updatedSources.toList(),
                errors = errors.distinct(),
                throttled = false,
            )
        }
    }

    // -----------------------------------------------------------------------
    // Network
    // -----------------------------------------------------------------------

    private data class FetchTarget(
        val name: String,
        val url: String,
        val label: String,
        val accept: String = "application/json",
    )
    private data class FetchOutcome(
        val name: String,
        val label: String,
        val body: String?,
        val error: String? = null,
    )

    private suspend fun fetchOne(target: FetchTarget): FetchOutcome {
        return try {
            val request = Request.Builder()
                .url(target.url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", target.accept)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    FetchOutcome(target.name, target.label, null, "HTTP ${response.code}")
                } else {
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) {
                        FetchOutcome(target.name, target.label, null, "响应为空")
                    } else {
                        FetchOutcome(target.name, target.label, body)
                    }
                }
            }
        } catch (t: Throwable) {
            FetchOutcome(target.name, target.label, null, shortError(t))
        }
    }

    private class MemoryCookieJar : CookieJar {
        private val values = mutableMapOf<String, String>()

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            cookies.forEach { values[it.name] = it.value }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> = values.map { (name, value) ->
            Cookie.Builder()
                .name(name)
                .value(value)
                .domain(url.host)
                .path("/")
                .build()
        }
    }

    /**
     * Optional Space-Track source. Look4Sat users commonly add a Space-Track
     * account for GP data newer than AMSAT/SatNOGS. We only query the AMSAT
     * radio-satellite set, then let the normal "newest epoch wins" merge decide.
     */
    private suspend fun fetchSpaceTrack(user: String, password: String): FetchOutcome =
        withContext(Dispatchers.IO) {
            val targetName = "space_track.tle"
            val label = "Space-Track"
            val cookieJar = MemoryCookieJar()
            val authClient = client.newBuilder().cookieJar(cookieJar).build()
            try {
                val loginRequest = Request.Builder()
                    .url(SPACE_TRACK_LOGIN_URL)
                    .header("User-Agent", USER_AGENT)
                    .post(
                        FormBody.Builder()
                            .add("identity", user)
                            .add("password", password)
                            .build(),
                    )
                    .build()
                val loginError = authClient.newCall(loginRequest).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    when {
                        !response.isSuccessful -> "HTTP ${response.code}"
                        body.contains("Failed", ignoreCase = true) ||
                            body.contains("Invalid", ignoreCase = true) -> "登录失败，请检查账号或密码"
                        else -> null
                    }
                }
                if (loginError != null) return@withContext FetchOutcome(targetName, label, null, loginError)
                if (cookieJar.loadForRequest(SPACE_TRACK_LOGIN_URL.toHttpUrl()).isEmpty()) {
                    return@withContext FetchOutcome(targetName, label, null, "登录失败，请检查账号或密码")
                }

                val ids = amsatCatalogNorads()
                if (ids.isEmpty()) {
                    return@withContext FetchOutcome(targetName, label, null, "没有可补充的 AMSAT 卫星")
                }
                val url = "$SPACE_TRACK_GP_URL/${ids.joinToString(",")}/format/tle"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "text/plain")
                    .build()
                authClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    when {
                        !response.isSuccessful -> FetchOutcome(targetName, label, null, "HTTP ${response.code}")
                        body.isBlank() || body.contains("No data", ignoreCase = true) ->
                            FetchOutcome(targetName, label, null, "Space-Track 没有返回 GP 数据")
                        parseTleSet(body).isEmpty() ->
                            FetchOutcome(targetName, label, null, "Space-Track TLE 解析失败")
                        else -> FetchOutcome(targetName, label, body)
                    }
                }
            } catch (t: Throwable) {
                FetchOutcome(targetName, label, null, shortError(t))
            }
        }

    fun clearSpaceTrackCache() {
        File(cacheDir, "space_track.tle").delete()
        dataPrefs.edit().putLong(KEY_LAST_SPACE_TRACK, 0L).apply()
        _snapshot.value = buildSnapshot()
    }

    fun clearCustomTleCache() {
        File(cacheDir, "custom_tle.txt").delete()
        dataPrefs.edit().putLong(KEY_LAST_CUSTOM_TLE, 0L).apply()
        _snapshot.value = buildSnapshot()
    }

    private fun amsatCatalogNorads(): List<Int> {
        val names = decodeJsonArrayEntries<AmsatGpName>(json, readSource("gp_amsat.json"))
        return names.mapNotNull { it.noradCatId }.distinct()
    }

    private fun shortError(t: Throwable): String = when (t) {
        is SocketTimeoutException -> "请求超时"
        is UnknownHostException -> "无法连接网络"
        is SSLException -> "TLS 连接失败"
        else -> t.message?.take(48)?.ifBlank { "网络错误" } ?: "网络错误"
    }

    // -----------------------------------------------------------------------
    // Cache + aggregation
    // -----------------------------------------------------------------------

    /**
     * Submit a public reception report to AMSAT's status API. No account or
     * token is required. The API returns 2xx on success.
     */
    suspend fun submitAmsatReport(
        apiName: String,
        report: String,
        callsign: String,
        gridSquare: String,
    ): String = withContext(Dispatchers.IO) {
        val normalizedCallsign = callsign.trim().uppercase()
        val normalizedGrid = gridSquare.trim().uppercase()
        if (normalizedCallsign.isBlank()) throw IllegalArgumentException("请先填写呼号")
        if (normalizedGrid.isBlank()) throw IllegalArgumentException("请先填写网格")
        val now = Instant.now().toString()
        val payload = buildJsonObject {
            put("name", apiName)
            put("report", report)
            put("callsign", normalizedCallsign)
            put("grid_square", normalizedGrid)
            put("observation_time", now)
        }
        val request = Request.Builder()
            .url(AMSAT_SUBMIT_REPORT_URL)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val message = runCatching {
                        val obj = json.parseToJsonElement(body).jsonObject
                        (obj["error"]?.toString() ?: obj["message"]?.toString())
                            ?.trim('"')
                            ?.takeIf { it.isNotBlank() }
                    }.getOrNull()
                    throw IllegalStateException(
                        message ?: when (response.code) {
                            400, 422 -> "报告内容不合法，请检查模式和呼号"
                            429 -> "提交过于频繁，请稍后再试"
                            else -> "AMSAT 返回 HTTP ${response.code}"
                        },
                    )
                }
                "收听报告已提交给 AMSAT"
            }
        } catch (e: IllegalStateException) {
            throw e
        } catch (t: Throwable) {
            throw IllegalStateException("无法提交报告：${t.message?.take(80) ?: "网络错误"}")
        }
    }

    private fun readSource(name: String): String {
        val cached = File(cacheDir, name)
        if (cached.isFile) {
            runCatching { cached.readText() }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?.let { return it }
        }
        return runCatching {
            assets.open("seed/$name").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrElse { "" }
    }

    private fun writeCache(name: String, content: String) {
        cacheDir.mkdirs()
        val file = File(cacheDir, name)
        val temp = File(cacheDir, "$name.tmp")
        temp.writeText(content, Charsets.UTF_8)
        if (!temp.renameTo(file)) {
            file.writeText(content, Charsets.UTF_8)
            temp.delete()
        }
    }

    private inline fun <reified T> decode(raw: String, fallback: T): T =
        if (raw.isBlank()) fallback else runCatching { json.decodeFromString<T>(raw) }.getOrElse { fallback }


    private fun buildSnapshot(): DataSnapshot {
        val now = System.currentTimeMillis()
        val celestrakGp = decodeJsonArrayEntries<OrbitMeanElementsMessage>(json, readSource("gp.json"))
        val amsatGp = decodeJsonArrayEntries<OrbitMeanElementsMessage>(json, readSource("gp_amsat.json"))
        val weatherGp = decodeJsonArrayEntries<OrbitMeanElementsMessage>(json, readSource("gp_weather.json"))
        val stationsGp = decodeJsonArrayEntries<OrbitMeanElementsMessage>(json, readSource("gp_stations.json"))
        val cubesatGp = decodeJsonArrayEntries<OrbitMeanElementsMessage>(json, readSource("gp_cubesat.json"))
        val activeGp = decodeJsonArrayEntries<OrbitMeanElementsMessage>(json, readSource("gp_active.json"))
        val satnogsTles = decode<List<SatnogsTleItem>>(readSource("tles.json"), emptyList())
            .mapNotNull { it.toOrbitMeanElements() }
        val spaceTrackTles = parseTleSet(readSource("space_track.tle"))
        val customText = readSource("custom_tle.txt")
        val customTles = parseTleSet(customText).ifEmpty {
            decode<List<SatnogsTleItem>>(customText, emptyList())
                .mapNotNull { it.toOrbitMeanElements() }
                .ifEmpty { decodeJsonArrayEntries<OrbitMeanElementsMessage>(json, customText) }
        }
        val amsatGpNames = decodeJsonArrayEntries<AmsatGpName>(json, readSource("gp_amsat.json"))
            .mapNotNull { item ->
                val id = item.noradCatId ?: return@mapNotNull null
                item.amsatName.takeIf { it.isNotBlank() }?.let { id to it }
            }
            .toMap()
        // The union of CelesTrak's amateur group and AMSAT's twice-daily GP
        // distribution. Duplicate NORAD ids keep whichever element set has the
        // newer epoch. This keeps the library usable for objects that are no
        // longer listed in CelesTrak's amateur group, including 6-digit ids.
        val gpByNorad = (customTles + celestrakGp + amsatGp + weatherGp + stationsGp + cubesatGp + activeGp + satnogsTles + spaceTrackTles)
            .filter { it.noradCatId > 0 }
            .groupBy { it.noradCatId.toInt() }
        val gp = gpByNorad.values.mapNotNull { candidates -> candidates.maxByOrNull { it.epoch } }
        val catalog = decode<AmsatCatalogResponse>(readSource("catalog.json"), AmsatCatalogResponse()).data
        val reportsPayload = decode<AmsatReportsResponse>(readSource("reports.json"), AmsatReportsResponse())
        val summaryPayload = decode<AmsatSummaryResponse>(readSource("summary.json"), AmsatSummaryResponse())
        val transmitters = decode<List<SatnogsTransmitterItem>>(readSource("transmitters.json"), emptyList())

        val catalogByNorad = catalog.filter { it.noradCatId != null }.groupBy { it.noradCatId!! }
        val catalogByApiName = catalog.filter { it.apiName.isNotBlank() }.associateBy { it.apiName }
        val catalogByDisplayName = catalog.filter { it.displayName.isNotBlank() }.associateBy { it.displayName }
        val reportsByNorad = reportsPayload.data.filter { it.noradCatId != null }.groupBy { it.noradCatId!! }
        val txByNorad: Map<Int, List<SatnogsTransmitterItem>> = transmitters
            .filter { it.alive && (it.status == null || it.status == "active") }
            .filter { it.noradCatId != null }
            .groupBy { it.noradCatId!!.toInt() }

        val reportInfos = reportsPayload.data.mapNotNull { item ->
            val time = parseIsoToMs(item.observationTime) ?: parseIsoToMs(item.reportedTime) ?: return@mapNotNull null
            ReportInfo(
                id = item.id,
                noradId = item.noradCatId,
                satelliteName = item.satelliteDisplayName.ifBlank { item.apiName },
                status = item.report.ifBlank { "Unknown" },
                callsign = item.callsign,
                grid = item.gridSquare.orEmpty(),
                timeMs = time,
            )
        }.sortedByDescending { it.timeMs }

        // The summary endpoint does not include norad_cat_id. The catalog
        // does, so join on the AMSAT API name (or display name) before using
        // the hourly report counts per satellite.
        val summaries = summaryPayload.data.map { item ->
            val resolvedNorad = item.noradCatId
                ?: catalogByApiName[item.apiName]?.noradCatId
                ?: catalogByDisplayName[item.satelliteDisplayName]?.noradCatId
            SummaryInfo(
                noradId = resolvedNorad,
                satelliteName = item.satelliteDisplayName.ifBlank { item.apiName },
                status = item.report,
                reportCount = item.reportCount,
                latestReportMs = parseIsoToMs(item.latestObservationTime) ?: parseIsoToMs(item.latestReportedTime),
            )
        }
        val summaryByNorad = summaries.filter { it.noradId != null }.groupBy { it.noradId!! }

        val satellites = gp.map { omm ->
            val norad = omm.noradCatId.toInt()
            val catalogRows = catalogByNorad[norad].orEmpty()
            val satReports = reportsByNorad[norad].orEmpty()
                .mapNotNull { report ->
                    val time = parseIsoToMs(report.observationTime)
                        ?: parseIsoToMs(report.reportedTime)
                        ?: return@mapNotNull null
                    report to time
                }
                .sortedByDescending { it.second }
            val latestReportWithTime = satReports.firstOrNull()
            val latestReport = latestReportWithTime?.first
            val latestTime = latestReportWithTime?.second
                ?: catalogRows.mapNotNull { parseIsoToMs(it.latestObservationTime) ?: parseIsoToMs(it.latestReportedTime) }
                    .maxOrNull()
            val recentReports = satReports.filter { now - it.second <= ACTIVITY_WINDOW_MS }
            val latestHeardMs = listOfNotNull(
                satReports.firstOrNull {
                    it.first.report == "Heard" || it.first.report == "Crew Active"
                }?.second,
                recentSummary
                    .filter { it.status == "Heard" || it.status == "Crew Active" }
                    .mapNotNull { it.latestReportMs }
                    .maxOrNull(),
            ).maxOrNull()
            val recentSummary = summaryByNorad[norad].orEmpty()
            val hasCrew = recentReports.any { it.first.report == "Crew Active" } ||
                recentSummary.any { it.status == "Crew Active" && it.reportCount > 0 }
            val hasHeard = recentReports.any { it.first.report == "Heard" } ||
                recentSummary.any { it.status == "Heard" && it.reportCount > 0 }
            val hasTelemetry = recentReports.any { it.first.report == "Telemetry Only" } ||
                recentSummary.any { it.status == "Telemetry Only" && it.reportCount > 0 }
            val hasNotHeard = recentReports.any { it.first.report == "Not Heard" } ||
                recentSummary.any { it.status == "Not Heard" && it.reportCount > 0 }
            val activity = when {
                hasCrew -> ActivityLevel.CREW
                hasHeard -> ActivityLevel.HEARD
                hasTelemetry -> ActivityLevel.TELEMETRY
                hasNotHeard -> ActivityLevel.QUIET
                else -> ActivityLevel.UNKNOWN
            }
            val recentHeardCount = recentSummary
                .filter { it.status == "Heard" || it.status == "Crew Active" }
                .sumOf { it.reportCount }
                .coerceAtLeast(0)

            val names = catalogRows
                .sortedByDescending { it.reportCount }
                .map { it.displayName }
                .filter { it.isNotBlank() }
                .distinct()
            val gpName = amsatGpNames[norad]?.takeIf { it.isNotBlank() }
            val title = names
                .groupingBy { it.substringBefore(" [").trim() }
                .eachCount()
                .maxByOrNull { it.value }
                ?.key
                ?.ifBlank { null }
                ?: gpName
                ?: omm.objectName.ifBlank { "#$norad" }
            val aliases = (names + listOfNotNull(gpName))
                .filter { it.isNotBlank() && it != title }
                .distinct()

            val tx = txByNorad[norad].orEmpty()
                .map { item ->
                    TransmitterInfo(
                        mode = item.mode?.ifBlank { "?" } ?: "?",
                        downlinkHz = item.downlinkLow,
                        uplinkHz = item.uplinkLow,
                        description = item.description.ifBlank { "—" },
                        alive = item.alive,
                    )
                }
                .sortedWith(
                    compareBy<TransmitterInfo> { bandPriority(it.downlinkHz) }
                        .thenBy { modePriority(it.mode) }
                        .thenBy { it.downlinkHz ?: Long.MAX_VALUE },
                )

            SatInfo(
                noradId = norad,
                name = title,
                fullName = omm.objectName.ifBlank { title },
                objectId = omm.objectId,
                omm = omm,
                epochMs = omm.epoch.toEpochMilliseconds(),
                amsatNames = aliases,
                website = catalogRows.firstNotNullOfOrNull { it.website?.takeIf(String::isNotBlank) },
                reportCount = catalogRows.sumOf { it.reportCount },
                latestReportMs = latestTime,
                latestStatus = latestReport?.report,
                latestCallsign = latestReport?.callsign?.takeIf { it.isNotBlank() },
                latestGrid = latestReport?.gridSquare?.takeIf { it.isNotBlank() },
                transmitters = tx,
                activity = activity,
                recentHeardCount = recentHeardCount,
                latestHeardMs = latestHeardMs,
                reportModes = catalogRows
                    .filter { it.apiName.isNotBlank() }
                    .map { AmsatReportMode(it.apiName, it.displayName.ifBlank { it.apiName }) }
                    .distinctBy { it.apiName },
            )
        }.sortedWith(
            compareBy<SatInfo> { activityPriority(it.activity) }
                .thenByDescending { it.reportCount }
                .thenBy { it.name },
        )

        return DataSnapshot(
            satellites = satellites,
            reports = reportInfos,
            summaries = summaries,
            orbitalEpochMs = gp.maxOfOrNull { it.epoch.toEpochMilliseconds() } ?: 0L,
            gpFetchedAtMs = dataPrefs.getLong(KEY_LAST_GP, 0L),
            activityFetchedAtMs = dataPrefs.getLong(KEY_LAST_REPORTS, 0L),
            txFetchedAtMs = dataPrefs.getLong(KEY_LAST_TX, 0L),
        )
    }

    private fun activityPriority(level: ActivityLevel): Int = when (level) {
        ActivityLevel.CREW -> 0
        ActivityLevel.HEARD -> 1
        ActivityLevel.TELEMETRY -> 2
        ActivityLevel.QUIET -> 3
        ActivityLevel.UNKNOWN -> 4
    }

    private fun bandPriority(hz: Long?): Int = when (hz) {
        null -> 99
        in 430_000_000..440_000_000 -> 0
        in 144_000_000..148_000_000 -> 1
        in 1_240_000_000..1_300_000_000 -> 2
        in 2_400_000_000..2_450_000_000 -> 3
        in 5_650_000_000..5_925_000_000 -> 4
        in 50_000_000..54_000_000 -> 5
        in 28_000_000..29_700_000 -> 6
        else -> 7
    }

    private fun modePriority(mode: String): Int = when (mode.uppercase()) {
        "FM", "FMN" -> 0
        "DSTAR" -> 1
        "USB", "LSB", "SSB" -> 2
        "CW" -> 3
        "AFSK", "BPSK", "GMSK", "FSK" -> 4
        else -> 5
    }

    companion object {
        private const val USER_AGENT = "HamSky/0.2 (+https://github.com/dariondong/HamSky)"

        private const val CELESTRAK_URL = "https://celestrak.org/NORAD/elements/gp.php?GROUP=amateur&FORMAT=json"
        private const val AMSAT_GP_URL = "https://orbdata.amsat.org/gpdata/AMSAT-GeneralPerturbations.json"
        private const val CELESTRAK_WEATHER_URL = "https://celestrak.org/NORAD/elements/gp.php?GROUP=weather&FORMAT=json"
        private const val CELESTRAK_STATIONS_URL = "https://celestrak.org/NORAD/elements/gp.php?GROUP=stations&FORMAT=json"
        private const val CELESTRAK_CUBESAT_URL = "https://celestrak.org/NORAD/elements/gp.php?GROUP=cubesat&FORMAT=json"
        private const val CELESTRAK_ACTIVE_URL = "https://celestrak.org/NORAD/elements/gp.php?GROUP=active&FORMAT=json"
        private const val AMSAT_CATALOG_URL = "https://www.amsat.org/status/api/v1/catalog.php?include_stats=true"
        private const val AMSAT_REPORTS_URL = "https://www.amsat.org/status/api/v1/reports.php?hours=24&limit=100"
        private const val AMSAT_SUMMARY_URL = "https://www.amsat.org/status/api/v1/summary.php?hours=24"
        private const val SATNOGS_TX_URL = "https://db.satnogs.org/api/transmitters/?alive=true"
        private const val SATNOGS_TLE_URL = "https://db.satnogs.org/api/tle/?format=json"
        private const val SPACE_TRACK_LOGIN_URL = "https://www.space-track.org/ajaxauth/login"
        private const val SPACE_TRACK_GP_URL = "https://www.space-track.org/basicspacedata/query/class/gp/decay_date/null-val/epoch/%3Enow-10/NORAD_CAT_ID"
        private const val AMSAT_SUBMIT_REPORT_URL = "https://status.amsat.org/api/v1/reports.php"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private const val GP_TTL_MS = 6 * 60 * 60 * 1000L
        private const val GP_MIN_INTERVAL_MS = 15 * 60 * 1000L
        private const val AMSAT_TTL_MS = 10 * 60 * 1000L
        private const val AMSAT_MIN_INTERVAL_MS = 5 * 60 * 1000L
        private const val TX_TTL_MS = 7 * 24 * 60 * 60 * 1000L
        private const val TX_MIN_INTERVAL_MS = 60 * 60 * 1000L
        private const val TLE_TTL_MS = 6 * 60 * 60 * 1000L
        private const val TLE_MIN_INTERVAL_MS = 15 * 60 * 1000L
        private const val SPACE_TRACK_TTL_MS = 60 * 60 * 1000L
        private const val CUSTOM_TLE_TTL_MS = 6 * 60 * 60 * 1000L
        private const val ACTIVITY_WINDOW_MS = 24 * 60 * 60 * 1000L

        private const val KEY_LAST_GP = "last_gp_fetch"
        private const val KEY_LAST_AMSAT = "last_amsat_fetch"
        private const val KEY_LAST_REPORTS = "last_reports_fetch"
        private const val KEY_LAST_TX = "last_tx_fetch"
        private const val KEY_LAST_TLE = "last_tle_fetch"
        private const val KEY_LAST_SPACE_TRACK = "last_space_track_fetch"
        private const val KEY_LAST_CUSTOM_TLE = "last_custom_tle_fetch"
    }
}
