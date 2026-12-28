package ch.hygro.padelscore.storage

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import ch.hygro.padelscore.model.MatchConfiguration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

class SettingsRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE)

    private val _swipeGesturesEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_SWIPE_GESTURES, false)
    )
    val swipeGesturesEnabled: StateFlow<Boolean> = _swipeGesturesEnabled.asStateFlow()

    private val _wristGesturesEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_WRIST_GESTURES, false)
    )
    val wristGesturesEnabled: StateFlow<Boolean> = _wristGesturesEnabled.asStateFlow()

    private val _ambientModeEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_AMBIENT_MODE, true)
    )
    val ambientModeEnabled: StateFlow<Boolean> = _ambientModeEnabled.asStateFlow()

    private val _healthTrackingEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_HEALTH_TRACKING, false)
    )
    val healthTrackingEnabled: StateFlow<Boolean> = _healthTrackingEnabled.asStateFlow()

    private val _matchQuietModeEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_MATCH_QUIET_MODE, true)
    )
    val matchQuietModeEnabled: StateFlow<Boolean> = _matchQuietModeEnabled.asStateFlow()

    fun setMatchQuietModeEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_MATCH_QUIET_MODE, enabled) }
        _matchQuietModeEnabled.value = enabled
    }

    fun setSwipeGesturesEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SWIPE_GESTURES, enabled) }
        _swipeGesturesEnabled.value = enabled
    }

    fun setWristGesturesEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_WRIST_GESTURES, enabled) }
        _wristGesturesEnabled.value = enabled
    }

    fun setAmbientModeEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AMBIENT_MODE, enabled) }
        _ambientModeEnabled.value = enabled
    }

    private val _matchHistorySyncEnabled = MutableStateFlow(
 prefs.getBoolean("match_history_sync_enabled", false)
 )
 val matchHistorySyncEnabled = _matchHistorySyncEnabled.asStateFlow()

 fun setMatchHistorySyncEnabled(enabled: Boolean) {
 prefs.edit(commit = true) { putBoolean("match_history_sync_enabled", enabled) }
 _matchHistorySyncEnabled.value = enabled
 }

 private val _healthSyncEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_HEALTH_SYNC, false)
    )
    val healthSyncEnabled: StateFlow<Boolean> = _healthSyncEnabled.asStateFlow()

    fun setHealthSyncEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_HEALTH_SYNC, enabled) }
        _healthSyncEnabled.value = enabled
    }

    fun setHealthTrackingEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_HEALTH_TRACKING, enabled) }
        _healthTrackingEnabled.value = enabled
    }

    private val _aodPromptSuppressed = MutableStateFlow(
        prefs.getBoolean(KEY_AOD_PROMPT_SUPPRESSED, false)
    )
    val aodPromptSuppressed: StateFlow<Boolean> = _aodPromptSuppressed.asStateFlow()

    fun setAodPromptSuppressed(suppressed: Boolean) {
        prefs.edit { putBoolean(KEY_AOD_PROMPT_SUPPRESSED, suppressed) }
        _aodPromptSuppressed.value = suppressed
    }

    private val _lastMatchConfiguration = MutableStateFlow(loadLastMatchConfiguration())
    val lastMatchConfiguration: StateFlow<MatchConfiguration?> =
        _lastMatchConfiguration.asStateFlow()

    fun setLastMatchConfiguration(configuration: MatchConfiguration) {
        val encoded = MatchJsonCodec.encodeConfiguration(configuration).toString()
        prefs.edit(commit = true) { putString(KEY_LAST_MATCH_CONFIGURATION, encoded) }
        _lastMatchConfiguration.value = configuration
    }

    private fun loadLastMatchConfiguration(): MatchConfiguration? {
        val encoded = prefs.getString(KEY_LAST_MATCH_CONFIGURATION, null) ?: return null
        return runCatching {
            MatchJsonCodec.decodeConfiguration(JSONObject(encoded))
        }.getOrNull()
    }

    /**
     * Several screens create their own repository instance. Mirror external writes so a
     * change made by the Always-On prompt is visible in the match and settings screens.
     */
    private val preferenceListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                KEY_AMBIENT_MODE ->
                    _ambientModeEnabled.value = prefs.getBoolean(key, true)
                KEY_MATCH_QUIET_MODE ->
                    _matchQuietModeEnabled.value = prefs.getBoolean(key, true)
                KEY_AOD_PROMPT_SUPPRESSED ->
                    _aodPromptSuppressed.value = prefs.getBoolean(key, false)
            }
        }

    init {
        prefs.registerOnSharedPreferenceChangeListener(preferenceListener)
    }

    companion object {
        private const val KEY_SWIPE_GESTURES = "swipe_gestures_enabled"
        private const val KEY_WRIST_GESTURES = "wrist_gestures_enabled"
        private const val KEY_AMBIENT_MODE = "ambient_mode_enabled"
        private const val KEY_HEALTH_TRACKING = "health_tracking_enabled"
        private const val KEY_HEALTH_SYNC = "health_sync_enabled"
        private const val KEY_MATCH_QUIET_MODE = "match_quiet_mode_enabled"
        private const val KEY_AOD_PROMPT_SUPPRESSED = "aod_prompt_suppressed"
        private const val KEY_LAST_MATCH_CONFIGURATION = "last_match_configuration_json"
    }
}
