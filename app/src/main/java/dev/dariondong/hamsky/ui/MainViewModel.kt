package dev.dariondong.hamsky.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.dariondong.hamsky.HamSkyApp
import dev.dariondong.hamsky.data.NotifyScope
import dev.dariondong.hamsky.data.PassWindow
import dev.dariondong.hamsky.data.RefreshResult
import dev.dariondong.hamsky.data.ReportInfo
import dev.dariondong.hamsky.data.RssItem
import dev.dariondong.hamsky.data.RssTranslation
import dev.dariondong.hamsky.data.SatInfo
import dev.dariondong.hamsky.data.SummaryInfo
import dev.dariondong.hamsky.data.UserSettings
import dev.dariondong.hamsky.orbit.PassEngine
import dev.dariondong.hamsky.notify.PassLiveCenter
import dev.dariondong.hamsky.util.maidenheadToLatLon
import dev.dariondong.hamsky.util.AiSatelliteLookup
import dev.dariondong.hamsky.util.decodeActivities
import dev.dariondong.hamsky.util.encodeActivities
import dev.dariondong.hamsky.util.mergeActivities
import dev.dariondong.hamsky.util.isExpired
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppTab(val label: String) {
    HOME("星空"),
    PASS("过境"),
    FEED("动态"),
    ME("我的"),
}

data class UiState(
    val ready: Boolean = false,
    val passesReady: Boolean = false,
    val refreshing: Boolean = false,
    val message: String? = null,
    val permissionTick: Int = 0,
    val settings: UserSettings = UserSettings(),
    val satellites: List<SatInfo> = emptyList(),
    val aiFlaggedNorads: Set<Int> = emptySet(),
    val reports: List<ReportInfo> = emptyList(),
    val summaries: List<SummaryInfo> = emptyList(),
    val passes: List<PassWindow> = emptyList(),
    val tab: AppTab = AppTab.HOME,
    val selectedNorad: Int? = null,
    val catalogOpen: Boolean = false,
    val mapOpen: Boolean = false,
    val aboutOpen: Boolean = false,
    val aiDialogRequested: Boolean = false,
    val aiLoading: Boolean = false,
    val aiError: String? = null,
    val aiActivityLoading: Boolean = false,
    val aiActivityError: String? = null,
    val aiActivityStartedAtMs: Long = 0L,
    val aiActivityTrace: List<String> = emptyList(),
    val orbitalEpochMs: Long = 0L,
    val gpFetchedAtMs: Long = 0L,
    val activityFetchedAtMs: Long = 0L,
    val txFetchedAtMs: Long = 0L,
    val lastSyncMs: Long = 0L,
    val fromBundledSeed: Boolean = true,
) {
    val selectedSatellite: SatInfo?
        get() = selectedNorad?.let { id -> satellites.firstOrNull { it.noradId == id } }
}

private data class StatusState(
    val ready: Boolean = false,
    val passesReady: Boolean = false,
    val refreshing: Boolean = false,
    val message: String? = null,
    val permissionTick: Int = 0,
)

private data class NavState(
    val tab: AppTab = AppTab.HOME,
    val selectedNorad: Int? = null,
    val catalogOpen: Boolean = false,
    val mapOpen: Boolean = false,
    val aboutOpen: Boolean = false,
    val aiDialogRequested: Boolean = false,
)

private data class AiUiState(
    val loading: Boolean = false,
    val error: String? = null,
    val activityLoading: Boolean = false,
    val activityError: String? = null,
    val activityStartedAtMs: Long = 0L,
    val activityTrace: List<String> = emptyList(),
)

data class NewsState(
    val items: List<RssItem> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val lastUpdatedMs: Long = 0L,
    val translations: Map<String, RssTranslation> = emptyMap(),
    val translatingIds: Set<String> = emptySet(),
    val translationErrors: Map<String, String> = emptyMap(),
)

private data class NewsUiState(
    val translatingIds: Set<String> = emptySet(),
    val translationErrors: Map<String, String> = emptyMap(),
)

private data class PassInput(
    val lat: Double,
    val lon: Double,
    val altM: Double,
    val minElevation: Int,
    val favorites: Set<Int>,
    val hasLocation: Boolean,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val graph = (application as HamSkyApp).graph
    private val settingsStore = graph.settingsStore
    private val repository = graph.repository
    private val rssRepository = graph.rssRepository

    private val _passes = MutableStateFlow<List<PassWindow>>(emptyList())
    private val _status = MutableStateFlow(StatusState())
    private val _nav = MutableStateFlow(NavState())
    private val _ai = MutableStateFlow(AiUiState())
    private val _newsUi = MutableStateFlow(NewsUiState())
    private var refreshJob: Job? = null

    private val aiFlaggedNorads: StateFlow<Set<Int>> = combine(
        settingsStore.settings.map { it.aiActivitiesJson }.distinctUntilChanged(),
        repository.snapshot.map { it.satellites }.distinctUntilChanged(),
    ) { activitiesJson, satellites ->
        val activities = decodeActivities(activitiesJson)
        val now = System.currentTimeMillis()
        val active = activities.activities.filterNot { it.isExpired(now) }
        val lookup = AiSatelliteLookup(satellites)
        val ids = active.flatMap { it.satelliteNorads }.toMutableSet()
        active.forEach { activity ->
            activity.satellites.forEach { name ->
                lookup.findName(name)?.let { ids.add(it.noradId) }
            }
        }
        ids
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private val navAndAi = combine(_nav, _ai, aiFlaggedNorads) { nav, ai, flags ->
        Triple(nav, ai, flags)
    }

    val uiState: StateFlow<UiState> = combine(
        settingsStore.settings,
        repository.snapshot,
        _passes,
        _status,
        navAndAi,
    ) { settings, snapshot, passes, status, navAi ->
        val (nav, ai, aiFlags) = navAi
        UiState(
            ready = status.ready,
            passesReady = status.passesReady,
            refreshing = status.refreshing,
            message = status.message,
            permissionTick = status.permissionTick,
            settings = settings,
            satellites = snapshot.satellites,
            aiFlaggedNorads = aiFlags,
            reports = snapshot.reports,
            summaries = snapshot.summaries,
            passes = passes,
            tab = nav.tab,
            selectedNorad = nav.selectedNorad,
            catalogOpen = nav.catalogOpen,
            mapOpen = nav.mapOpen,
            aboutOpen = nav.aboutOpen,
            aiDialogRequested = nav.aiDialogRequested,
            aiLoading = ai.loading,
            aiError = ai.error,
            aiActivityLoading = ai.activityLoading,
            aiActivityError = ai.activityError,
            aiActivityStartedAtMs = ai.activityStartedAtMs,
            aiActivityTrace = if (ai.activityTrace.isNotEmpty()) {
                ai.activityTrace
            } else {
                settings.aiActivityTrace.lines().filter { it.isNotBlank() }
            },
            orbitalEpochMs = snapshot.orbitalEpochMs,
            gpFetchedAtMs = snapshot.gpFetchedAtMs,
            activityFetchedAtMs = snapshot.activityFetchedAtMs,
            txFetchedAtMs = snapshot.txFetchedAtMs,
            lastSyncMs = snapshot.lastSyncMs,
            fromBundledSeed = snapshot.fromBundledSeed,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, UiState())

    val newsState: StateFlow<NewsState> = combine(
        rssRepository.snapshot,
        rssRepository.translations,
        _newsUi,
    ) { snapshot, translations, ui ->
        NewsState(
            items = snapshot.items,
            loading = snapshot.loading,
            error = snapshot.error,
            lastUpdatedMs = snapshot.lastUpdatedMs,
            translations = translations,
            translatingIds = ui.translatingIds,
            translationErrors = ui.translationErrors,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, NewsState())

    init {
        viewModelScope.launch {
            runCatching { repository.initialize() }
                .onFailure { postMessage("载入数据失败：${it.message ?: "未知错误"}") }
            runCatching { rssRepository.initialize() }
            _status.update { it.copy(ready = true) }
            launchRefresh(force = false, announce = false)
        }
        watchPassInputs()
    }

    private fun watchPassInputs() {
        viewModelScope.launch {
            combine(
                repository.snapshot.map { it.satellites }.distinctUntilChanged(),
                settingsStore.settings.map {
                    PassInput(
                        it.observerLat,
                        it.observerLon,
                        it.observerAltM,
                        it.minElevation,
                        it.favorites,
                        it.locationSource != "unset",
                    )
                }.distinctUntilChanged(),
                _nav.map { it.selectedNorad }.distinctUntilChanged(),
            ) { satellites, input, selectedNorad -> Triple(satellites, input, selectedNorad) }
                .collect { (satellites, input, selectedNorad) ->
                    if (satellites.isEmpty()) {
                        _passes.value = emptyList()
                        _status.update { it.copy(passesReady = true) }
                        return@collect
                    }
                    _status.update { it.copy(passesReady = false) }
                    val now = System.currentTimeMillis()
                    // Only followed satellites are propagated for passes.
                    // The global catalog stays a searchable library and is
                    // never computed as a whole.
                    val passSatellites = if (!input.hasLocation) {
                        emptyList()
                    } else {
                        // The list/worker still compute only followed satellites.
                        // The currently opened detail page is allowed to compute
                        // its own single satellite on demand.
                        PassEngine.forFavorites(
                            satellites,
                            input.favorites + listOfNotNull(selectedNorad),
                        )
                    }
                    val passes = withContext(Dispatchers.Default) {
                        PassEngine.compute(
                            satellites = passSatellites,
                            observerLat = input.lat,
                            observerLon = input.lon,
                            observerAltKm = input.altM / 1000.0,
                            fromMs = now - 30 * 60 * 1000L,
                            windowHours = 48,
                            minElevationDeg = input.minElevation,
                            stepSeconds = 60,
                        )
                    }
                    _passes.value = passes
                    _status.update { it.copy(passesReady = true) }
                    withContext(Dispatchers.IO) {
                        val settings = settingsStore.settings.value
                        graph.alarmScheduler.reschedule(
                            passes.filter { it.noradId in settings.favorites },
                            settings,
                        )
                    }
                }
        }
    }

    // -----------------------------------------------------------------------
    // Lifecycle and refresh
    // -----------------------------------------------------------------------

    fun onForeground() {
        _status.update { it.copy(permissionTick = it.permissionTick + 1) }
        if (_status.value.ready) launchRefresh(force = false, announce = false)
    }

    fun bumpPermissionTick() {
        _status.update { it.copy(permissionTick = it.permissionTick + 1) }
    }

    fun refresh() {
        launchRefresh(force = true, announce = true)
    }

    private fun launchRefresh(force: Boolean, announce: Boolean) {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            _status.update { it.copy(refreshing = true) }
            val result = runCatching { repository.refreshIfStale(force) }
                .getOrElse { RefreshResult(errors = listOf(it.message ?: "网络错误")) }
            _status.update { state ->
                val show = announce || repository.snapshot.value.satellites.isEmpty()
                state.copy(
                    refreshing = false,
                    message = if (show) result.message else state.message,
                )
            }
        }
    }

    fun clearMessage() {
        _status.update { it.copy(message = null) }
    }

    private fun postMessage(message: String) {
        _status.update { it.copy(message = message) }
    }

    // -----------------------------------------------------------------------
    // Navigation
    // -----------------------------------------------------------------------

    fun selectTab(tab: AppTab) {
        _nav.update { it.copy(tab = tab) }
    }

    /** Open a tab from a system notification, dismissing any overlay. */
    fun openTab(tab: AppTab) {
        _nav.update { it.copy(tab = tab, selectedNorad = null, catalogOpen = false, mapOpen = false) }
    }

    fun openCatalog() {
        _nav.update { it.copy(catalogOpen = true) }
    }

    fun closeCatalog() {
        _nav.update { it.copy(catalogOpen = false) }
    }

    fun openSatellite(noradId: Int) {
        _nav.update { it.copy(selectedNorad = noradId, mapOpen = false) }
    }

    fun closeSatellite() {
        _nav.update { it.copy(selectedNorad = null, mapOpen = false) }
    }

    fun openMap() {
        _nav.update { it.copy(mapOpen = true) }
    }

    fun closeMap() {
        _nav.update { it.copy(mapOpen = false) }
    }

    fun openAbout() {
        _nav.update { it.copy(aboutOpen = true) }
    }

    fun closeAbout() {
        _nav.update { it.copy(aboutOpen = false) }
    }

    fun openAiSettings() {
        _nav.update { it.copy(tab = AppTab.ME, aiDialogRequested = true) }
    }

    fun consumeAiDialogRequest() {
        _nav.update { it.copy(aiDialogRequested = false) }
    }

    // -----------------------------------------------------------------------
    // Favorites and location
    // -----------------------------------------------------------------------

    fun togglePassMuted(pass: PassWindow) {
        val settings = settingsStore.settings.value
        val muted = pass.isMuted(settings.mutedPassKeys)
        val newMuted = if (muted) {
            settings.mutedPassKeys.filterNot { pass.isMuted(setOf(it)) }.toSet()
        } else {
            settings.mutedPassKeys + pass.key
        }
        settingsStore.setPassMuted(pass.key, !muted)
        // Cancel/reschedule immediately: muted passes must not fire alerts that
        // were already queued for their AOS/lead time.
        viewModelScope.launch(Dispatchers.IO) {
            graph.alarmScheduler.reschedule(
                _passes.value.filter { it.noradId in settings.favorites },
                settings.copy(mutedPassKeys = newMuted),
            )
        }
    }

    fun toggleFavorite(noradId: Int) {
        val current = settingsStore.settings.value.favorites
        val adding = noradId !in current
        val next = if (adding) current + noradId else current - noradId
        settingsStore.setFavorites(next)
        val name = repository.snapshot.value.satellites.firstOrNull { it.noradId == noradId }?.name
            ?: "卫星"
        postMessage(if (adding) "已关注 $name，过境前会提醒你" else "已取消关注 $name")
        rescheduleAlarms()
    }

    /** One-tap onboarding: follow the three most-reported active satellites. */
    fun followPopularActive() {
        val active = repository.snapshot.value.satellites
            .filter { it.isActive }
            .sortedByDescending { it.reportCount }
            .take(3)
            .map { it.noradId }
        if (active.isEmpty()) {
            postMessage("当前没有可关注的活跃卫星")
            return
        }
        val current = settingsStore.settings.value.favorites
        settingsStore.setFavorites(current + active)
        postMessage("已关注 ${active.size} 颗活跃卫星")
        rescheduleAlarms()
    }

    fun updateLocation(label: String, lat: Double, lon: Double, altM: Double, source: String) {
        settingsStore.setLocation(label, lat, lon, altM, source)
        postMessage("位置已更新，正在重算过境")
    }

    fun updateCallsign(value: String) {
        settingsStore.setCallsign(value)
    }

    fun setLeadMinutes(minutes: Int) {
        settingsStore.setLeadMinutes(minutes)
        rescheduleAlarms()
    }

    fun setMinElevation(degrees: Int) {
        settingsStore.setMinElevation(degrees)
    }

    fun setNotifyEnabled(enabled: Boolean) {
        settingsStore.setNotifyEnabled(enabled)
        rescheduleAlarms()
        postMessage(if (enabled) "过境提醒已开启" else "过境提醒已关闭")
    }

    fun setNotifyAtStart(enabled: Boolean) {
        settingsStore.setNotifyAtStart(enabled)
        rescheduleAlarms()
    }

    fun setNotifyActivity(enabled: Boolean) {
        settingsStore.setNotifyActivity(enabled)
        postMessage(if (enabled) "听况提醒已开启" else "听况提醒已关闭")
    }

    fun setLiveActivityEnabled(enabled: Boolean) {
        settingsStore.setLiveActivityEnabled(enabled)
        if (!enabled) PassLiveCenter.cancel(getApplication<Application>())
        rescheduleAlarms()
        postMessage(if (enabled) "实时通知已开启" else "实时通知已关闭")
    }

    fun setSpaceTrack(user: String, password: String) {
        settingsStore.setSpaceTrack(user, password)
        if (user.isBlank()) {
            repository.clearSpaceTrackCache()
            postMessage("Space-Track 已关闭")
        } else {
            postMessage("Space-Track 已配置，正在刷新轨道")
            refresh()
        }
    }

    fun setCustomTleUrl(url: String) {
        settingsStore.setCustomTleUrl(url)
        if (url.isBlank()) {
            repository.clearCustomTleCache()
            postMessage("自定义 TLE 源已关闭")
        } else {
            postMessage("自定义 TLE 源已配置，正在刷新")
            refresh()
        }
    }

    fun previewLiveNotification() {
        val shown = PassLiveCenter.preview(getApplication<Application>())
        postMessage(if (shown) "实时通知预览已发送" else "无法预览：请允许通知，或已有正在进行的实时通知")
    }

    fun updateAvatar(path: String) {
        settingsStore.setAvatarPath(path)
        postMessage("头像已更换")
    }

    fun clearAvatar() {
        val previous = settingsStore.settings.value.avatarPath
        settingsStore.setAvatarPath("")
        if (previous.isNotBlank()) runCatching { java.io.File(previous).delete() }
        postMessage("已恢复默认头像")
    }

    fun flash(message: String) {
        postMessage(message)
    }

    // -----------------------------------------------------------------------
    // RSS subscriptions and AI translation
    // -----------------------------------------------------------------------

    fun refreshNews(force: Boolean = false) {
        viewModelScope.launch {
            runCatching { rssRepository.refresh(force) }
                .onFailure { postMessage("资讯更新失败：${it.message ?: "网络错误"}") }
        }
    }

    fun translateNewsItem(item: RssItem) {
        if (item.id in _newsUi.value.translatingIds) return
        val settings = settingsStore.settings.value
        if (settings.aiApiKey.isBlank()) {
            _newsUi.update {
                it.copy(translationErrors = it.translationErrors + (item.id to "请先配置 AI 服务"))
            }
            return
        }
        viewModelScope.launch {
            _newsUi.update {
                it.copy(
                    translatingIds = it.translatingIds + item.id,
                    translationErrors = it.translationErrors - item.id,
                )
            }
            val result = runCatching {
                graph.aiClient.translateNews(settings, item.title, item.summary)
            }
            result.onSuccess { translation ->
                rssRepository.setTranslation(item.id, translation)
            }.onFailure { error ->
                _newsUi.update {
                    it.copy(translationErrors = it.translationErrors + (item.id to (error.message ?: "翻译失败")))
                }
            }
            _newsUi.update { it.copy(translatingIds = it.translatingIds - item.id) }
        }
    }

    fun setNotifyScope(scope: NotifyScope) {
        settingsStore.setNotifyScope(scope)
        rescheduleAlarms()
    }

    private fun rescheduleAlarms() {
        viewModelScope.launch(Dispatchers.IO) {
            val settings = settingsStore.settings.value
            graph.alarmScheduler.reschedule(
                _passes.value.filter { it.noradId in settings.favorites },
                settings,
            )
        }
    }

    // -----------------------------------------------------------------------
    // AI
    // -----------------------------------------------------------------------

    fun setAiConfig(baseUrl: String, model: String, apiKey: String) {
        settingsStore.setAiConfig(baseUrl, model, apiKey)
        _ai.update { it.copy(error = null) }
        postMessage("AI 配置已保存")
    }

    fun submitReport(
        apiName: String,
        report: String,
        callsign: String,
        grid: String,
        onResult: (Boolean, String?) -> Unit,
    ) {
        viewModelScope.launch {
            val result = runCatching {
                repository.submitAmsatReport(apiName, report, callsign, grid)
            }
            onResult(result.isSuccess, result.exceptionOrNull()?.message)
            if (result.isSuccess) {
                launchRefresh(force = true, announce = false)
            }
        }
    }

    fun clearAiBriefing() {
        settingsStore.clearAiBriefing()
        _ai.update { it.copy(error = null) }
        postMessage("已清除 AI 简报")
    }

    fun dismissAiError() {
        _ai.update { it.copy(error = null) }
    }

    fun askAi() {
        if (_ai.value.loading) return
        val settings = settingsStore.settings.value
        if (settings.aiApiKey.isBlank()) {
            _ai.update { it.copy(error = "先在「我的 → AI 服务」配置 API Key") }
            return
        }
        if (!_status.value.passesReady) {
            _ai.update { it.copy(error = "过境数据还在计算，请稍后再试") }
            return
        }
        viewModelScope.launch {
            _ai.update { it.copy(loading = true, error = null) }
            // Refresh the public sources first so the model reasons over live data.
            runCatching { repository.refreshIfStale(force = true) }
            val result = runCatching {
                graph.aiClient.analyze(
                    settings = settings,
                    snapshot = repository.snapshot.value,
                    passes = _passes.value,
                    nowMs = System.currentTimeMillis(),
                )
            }
            result.onSuccess { text ->
                settingsStore.setAiBriefing(text, System.currentTimeMillis())
            }.onFailure { error ->
                _ai.update { it.copy(error = error.message ?: "AI 研判失败") }
            }
            _ai.update { it.copy(loading = false) }
        }
    }

    fun askActivities() {
        if (_ai.value.activityLoading) return
        val settings = settingsStore.settings.value
        if (settings.aiApiKey.isBlank()) {
            _ai.update { it.copy(activityError = "先在「我的 → AI 服务」配置 API Key") }
            return
        }
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            _ai.update {
                it.copy(
                    activityLoading = true,
                    activityError = null,
                    activityStartedAtMs = startedAt,
                    activityTrace = emptyList(),
                )
            }
            val addTrace: (String) -> Unit = { line ->
                val clean = line.trim()
                if (clean.isNotEmpty()) {
                    _ai.update { it.copy(activityTrace = (it.activityTrace + clean).takeLast(40)) }
                }
            }
            val existing = decodeActivities(settings.aiActivitiesJson)
            val result = runCatching {
                graph.aiClient.researchActivities(
                    settings = settings,
                    nowMs = startedAt,
                    existing = existing,
                    satellites = repository.snapshot.value.satellites,
                    onTrace = addTrace,
                )
            }
            result.onSuccess { research ->
                val remaining = existing.activities.filterNot { old ->
                    research.removed.any { it.matches(old) }
                }
                val deleted = existing.activities.size - remaining.size
                val merged = mergeActivities(
                    existing = dev.dariondong.hamsky.data.SatelliteActivities(remaining),
                    incoming = research.activities,
                    nowMs = System.currentTimeMillis(),
                )
                settingsStore.setAiActivities(encodeActivities(merged), System.currentTimeMillis())
                if (deleted > 0) addTrace("删除 $deleted 条过期/重复/不再准确的旧活动")
                addTrace("处理完成，合并后共有 ${merged.activities.size} 条活动")
            }.onFailure { error ->
                addTrace("失败：${error.message ?: "AI 卫星活动抓取失败"}")
                _ai.update { it.copy(activityError = error.message ?: "AI 卫星活动抓取失败") }
            }
            val traceText = _ai.value.activityTrace.joinToString("\n")
            if (traceText.isNotBlank()) settingsStore.setAiActivityTrace(traceText)
            _ai.update { it.copy(activityLoading = false, activityStartedAtMs = 0L) }
        }
    }

    fun completeOnboarding(callsign: String, grid: String) {
        val cleanCallsign = callsign.trim()
        settingsStore.setCallsign(cleanCallsign)
        val cleanGrid = grid.trim().uppercase()
        if (cleanGrid.isNotEmpty()) {
            maidenheadToLatLon(cleanGrid)?.let { (lat, lon) ->
                settingsStore.setLocation("网格 $cleanGrid", lat, lon, 0.0, "grid")
            }
        } else {
            settingsStore.setLocation("未设置位置", 0.0, 0.0, 0.0, "unset")
        }
        settingsStore.setOnboardingCompleted(true)
        _status.update { it.copy(permissionTick = it.permissionTick + 1) }
    }
}
