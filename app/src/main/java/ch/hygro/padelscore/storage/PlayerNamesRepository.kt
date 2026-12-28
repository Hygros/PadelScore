package ch.hygro.padelscore.storage

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import ch.hygro.padelscore.model.PlayerNames
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Local cache of optional player names sent from the phone companion. */
class PlayerNamesRepository(context: Context) {
    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    private val _names = MutableStateFlow(load())
    val names: StateFlow<PlayerNames> = _names.asStateFlow()

    private val preferenceListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key in KEYS) {
                _names.value = load()
            }
        }

    init {
        prefs.registerOnSharedPreferenceChangeListener(preferenceListener)
    }

    fun setNames(names: PlayerNames) {
        val clean = PlayerNames.sanitized(
            names.us1, names.us2, names.opponent1, names.opponent2
        )
        if (clean == load()) return
        prefs.edit(commit = true) {
            putString(KEY_US_1, clean.us1)
            putString(KEY_US_2, clean.us2)
            putString(KEY_OPPONENT_1, clean.opponent1)
            putString(KEY_OPPONENT_2, clean.opponent2)
        }
        _names.value = clean
    }

    private fun load(): PlayerNames = PlayerNames.sanitized(
        us1 = prefs.getString(KEY_US_1, "") ?: "",
        us2 = prefs.getString(KEY_US_2, "") ?: "",
        opponent1 = prefs.getString(KEY_OPPONENT_1, "") ?: "",
        opponent2 = prefs.getString(KEY_OPPONENT_2, "") ?: ""
    )

    companion object {
        const val PREFERENCES_NAME = "player_names"
        const val PATH = "/padelscore/player-names"
        const val KEY_US_1 = "us1"
        const val KEY_US_2 = "us2"
        const val KEY_OPPONENT_1 = "opponent1"
        const val KEY_OPPONENT_2 = "opponent2"
        private val KEYS = setOf(KEY_US_1, KEY_US_2, KEY_OPPONENT_1, KEY_OPPONENT_2)
    }
}
