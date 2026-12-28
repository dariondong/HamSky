package dev.dariondong.hamsky.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * All user preferences live in app-private SharedPreferences. The AI key is
 * deliberately never logged, exported, or backed up (allowBackup=false).
 */
class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("hamsky_settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        _settings.value = read()
    }

    init {
        migrateLegacyAiModel()
        _settings.value = read()
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    /**
     * DeepSeek's server-side web search requires deepseek-flash. If the old
     * default was saved, switch it once, but never override a later choice.
     */
    private fun migrateLegacyAiModel() {
        if (prefs.getBoolean(KEY_AI_MODEL_MIGRATED, false)) return
        val editor = prefs.edit().putBoolean(KEY_AI_MODEL_MIGRATED, true)
        val base = prefs.getString(KEY_AI_BASE_URL, DEFAULT_AI_BASE_URL).orEmpty()
        val model = prefs.getString(KEY_AI_MODEL, null)
        if (model == "deepseek-chat" && base.contains("deepseek", ignoreCase = true)) {
            editor.putString(KEY_AI_MODEL, DEFAULT_AI_MODEL)
                .putString(KEY_AI_BRIEFING, "")
                .putLong(KEY_AI_BRIEFING_AT, 0L)
                .putString(KEY_AI_ACTIVITIES, "")
                .putLong(KEY_AI_ACTIVITIES_AT, 0L)
                .putString(KEY_AI_ACTIVITY_TRACE, "")
        }
        editor.apply()
    }

    private fun read(): UserSettings = UserSettings(
        callsign = prefs.getString(KEY_CALLSIGN, DEFAULT_CALLSIGN) ?: DEFAULT_CALLSIGN,
        observerLat = prefs.getString(KEY_LAT, DEFAULT_LAT.toString())?.toDoubleOrNull() ?: DEFAULT_LAT,
        observerLon = prefs.getString(KEY_LON, DEFAULT_LON.toString())?.toDoubleOrNull() ?: DEFAULT_LON,
        observerAltM = prefs.getString(KEY_ALT, DEFAULT_ALT.toString())?.toDoubleOrNull() ?: DEFAULT_ALT,
        locationLabel = prefs.getString(KEY_LOCATION_LABEL, DEFAULT_LOCATION_LABEL) ?: DEFAULT_LOCATION_LABEL,
        locationSource = prefs.getString(KEY_LOCATION_SOURCE, "unset") ?: "unset",
        onboardingCompleted = prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false),
        favorites = prefs.getString(KEY_FAVORITES, "")
            ?.split(',')
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.toSet()
            ?: emptySet(),
        mutedPassKeys = prefs.getStringSet(KEY_MUTED_PASS_KEYS, emptySet())?.toSet() ?: emptySet(),
        leadMinutes = prefs.getInt(KEY_LEAD_MINUTES, 10),
        minElevation = prefs.getInt(KEY_MIN_ELEVATION, 10),
        notifyEnabled = prefs.getBoolean(KEY_NOTIFY_ENABLED, true),
        notifyAtStart = prefs.getBoolean(KEY_NOTIFY_AT_START, true),
        liveActivityEnabled = prefs.getBoolean(KEY_LIVE_ACTIVITY, true),
        notifyActivity = prefs.getBoolean(KEY_NOTIFY_ACTIVITY, true),
        notifyScope = runCatching {
            NotifyScope.valueOf(prefs.getString(KEY_NOTIFY_SCOPE, NotifyScope.FOLLOWED.name) ?: "FOLLOWED")
        }.getOrDefault(NotifyScope.FOLLOWED),
        avatarPath = prefs.getString(KEY_AVATAR_PATH, "") ?: "",
        aiBaseUrl = prefs.getString(KEY_AI_BASE_URL, DEFAULT_AI_BASE_URL) ?: DEFAULT_AI_BASE_URL,
        aiModel = prefs.getString(KEY_AI_MODEL, DEFAULT_AI_MODEL) ?: DEFAULT_AI_MODEL,
        aiApiKey = prefs.getString(KEY_AI_API_KEY, "") ?: "",
        aiBriefing = prefs.getString(KEY_AI_BRIEFING, "") ?: "",
        aiBriefingAtMs = prefs.getLong(KEY_AI_BRIEFING_AT, 0L),
        aiActivitiesJson = prefs.getString(KEY_AI_ACTIVITIES, "") ?: "",
        aiActivitiesAtMs = prefs.getLong(KEY_AI_ACTIVITIES_AT, 0L),
        aiActivityTrace = prefs.getString(KEY_AI_ACTIVITY_TRACE, "") ?: "",
        spaceTrackUser = prefs.getString(KEY_SPACE_TRACK_USER, "") ?: "",
        spaceTrackPassword = prefs.getString(KEY_SPACE_TRACK_PASSWORD, "") ?: "",
        customTleUrl = prefs.getString(KEY_CUSTOM_TLE_URL, "") ?: "",
    )

    fun setCallsign(value: String) {
        prefs.edit().putString(KEY_CALLSIGN, value.trim().uppercase()).apply()
    }

    fun setOnboardingCompleted(done: Boolean) {
        prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETED, done).apply()
    }

    fun setLocation(label: String, lat: Double, lon: Double, altM: Double, source: String) {
        prefs.edit()
            .putString(KEY_LOCATION_LABEL, label.trim().ifBlank { "自定义位置" })
            .putString(KEY_LAT, lat.toString())
            .putString(KEY_LON, lon.toString())
            .putString(KEY_ALT, altM.toString())
            .putString(KEY_LOCATION_SOURCE, source)
            .apply()
    }

    fun setFavorites(ids: Set<Int>) {
        prefs.edit().putString(KEY_FAVORITES, ids.sorted().joinToString(",")).apply()
    }

    fun setPassMuted(key: String, muted: Boolean) {
        val current = prefs.getStringSet(KEY_MUTED_PASS_KEYS, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (muted) current.add(key) else current.remove(key)
        prefs.edit().putStringSet(KEY_MUTED_PASS_KEYS, current).apply()
    }

    fun setLeadMinutes(minutes: Int) {
        prefs.edit().putInt(KEY_LEAD_MINUTES, minutes.coerceIn(0, 60)).apply()
    }

    fun setMinElevation(degrees: Int) {
        prefs.edit().putInt(KEY_MIN_ELEVATION, degrees.coerceIn(0, 60)).apply()
    }

    fun setNotifyEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_ENABLED, enabled).apply()
    }

    fun setNotifyAtStart(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_AT_START, enabled).apply()
    }

    fun setLiveActivityEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LIVE_ACTIVITY, enabled).apply()
    }

    fun setNotifyActivity(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_ACTIVITY, enabled).apply()
    }

    fun setAvatarPath(path: String) {
        prefs.edit().putString(KEY_AVATAR_PATH, path).apply()
    }

    fun setNotifyScope(scope: NotifyScope) {
        prefs.edit().putString(KEY_NOTIFY_SCOPE, scope.name).apply()
    }

    fun setAiConfig(baseUrl: String, model: String, apiKey: String) {
        val current = _settings.value
        val changed = current.aiBaseUrl != baseUrl || current.aiModel != model || current.aiApiKey != apiKey
        val editor = prefs.edit()
            .putString(KEY_AI_BASE_URL, baseUrl.trim().trimEnd('/'))
            .putString(KEY_AI_MODEL, model.trim())
            .putString(KEY_AI_API_KEY, apiKey.trim())
        if (changed) {
            editor.putString(KEY_AI_BRIEFING, "")
            editor.putLong(KEY_AI_BRIEFING_AT, 0L)
            editor.putString(KEY_AI_ACTIVITIES, "")
            editor.putLong(KEY_AI_ACTIVITIES_AT, 0L)
            editor.putString(KEY_AI_ACTIVITY_TRACE, "")
        }
        editor.apply()
    }

    fun setAiBriefing(text: String, atMs: Long) {
        prefs.edit()
            .putString(KEY_AI_BRIEFING, text)
            .putLong(KEY_AI_BRIEFING_AT, atMs)
            .apply()
    }

    fun clearAiBriefing() {
        prefs.edit()
            .putString(KEY_AI_BRIEFING, "")
            .putLong(KEY_AI_BRIEFING_AT, 0L)
            .apply()
    }

    fun setAiActivities(json: String, atMs: Long) {
        prefs.edit()
            .putString(KEY_AI_ACTIVITIES, json)
            .putLong(KEY_AI_ACTIVITIES_AT, atMs)
            .apply()
    }

    fun setAiActivityTrace(trace: String) {
        prefs.edit().putString(KEY_AI_ACTIVITY_TRACE, trace).apply()
    }

    fun setSpaceTrack(user: String, password: String) {
        prefs.edit()
            .putString(KEY_SPACE_TRACK_USER, user.trim())
            .putString(KEY_SPACE_TRACK_PASSWORD, password)
            .apply()
    }

    fun setCustomTleUrl(url: String) {
        prefs.edit().putString(KEY_CUSTOM_TLE_URL, url.trim()).apply()
    }

    companion object {
        const val DEFAULT_CALLSIGN = ""
        const val DEFAULT_LAT = 0.0
        const val DEFAULT_LON = 0.0
        const val DEFAULT_ALT = 0.0
        const val DEFAULT_LOCATION_LABEL = "未设置位置"
        const val DEFAULT_AI_BASE_URL = "https://api.deepseek.com"
        const val DEFAULT_AI_MODEL = "deepseek-flash"

        private const val KEY_CALLSIGN = "callsign"
        private const val KEY_LAT = "observer_lat"
        private const val KEY_LON = "observer_lon"
        private const val KEY_ALT = "observer_alt_m"
        private const val KEY_LOCATION_LABEL = "location_label"
        private const val KEY_LOCATION_SOURCE = "location_source"
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_MUTED_PASS_KEYS = "muted_pass_keys"
        private const val KEY_LEAD_MINUTES = "lead_minutes"
        private const val KEY_MIN_ELEVATION = "min_elevation"
        private const val KEY_NOTIFY_ENABLED = "notify_enabled"
        private const val KEY_NOTIFY_AT_START = "notify_at_start"
        private const val KEY_LIVE_ACTIVITY = "live_activity_enabled"
        private const val KEY_NOTIFY_ACTIVITY = "notify_activity"
        private const val KEY_NOTIFY_SCOPE = "notify_scope"
        private const val KEY_AVATAR_PATH = "avatar_path"
        private const val KEY_AI_BASE_URL = "ai_base_url"
        private const val KEY_AI_MODEL = "ai_model"
        private const val KEY_AI_API_KEY = "ai_api_key"
        private const val KEY_AI_BRIEFING = "ai_briefing"
        private const val KEY_AI_BRIEFING_AT = "ai_briefing_at"
        private const val KEY_AI_ACTIVITIES = "ai_activities"
        private const val KEY_AI_ACTIVITIES_AT = "ai_activities_at"
        private const val KEY_AI_ACTIVITY_TRACE = "ai_activity_trace"
        private const val KEY_SPACE_TRACK_USER = "space_track_user"
        private const val KEY_SPACE_TRACK_PASSWORD = "space_track_password"
        private const val KEY_CUSTOM_TLE_URL = "custom_tle_url"
        private const val KEY_AI_MODEL_MIGRATED = "ai_model_migrated_v4"
    }
}
