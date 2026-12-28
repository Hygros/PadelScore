package ch.hygro.padelscore.storage

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import ch.hygro.padelscore.model.MatchPhase
import ch.hygro.padelscore.model.MatchState
import ch.hygro.padelscore.model.PlayerSlot
import ch.hygro.padelscore.model.ServiceCourt
import ch.hygro.padelscore.model.Team
import org.json.JSONArray
import org.json.JSONObject
import java.util.ArrayDeque
import java.util.IdentityHashMap

/**
 * Persists the active match state and bounded undo history in local `SharedPreferences`.
 *
 * If no JSON snapshot exists yet, [loadSnapshot] falls back once to the legacy flat-key format
 * and immediately migrates it into the current JSON snapshot key.
 */
class MatchRepository internal constructor(
    private val preferences: SharedPreferences
) {
    private val encodedStateCache = IdentityHashMap<MatchState, JSONObject>()
    private val encodedStateOrder = ArrayDeque<MatchState>()

    constructor(context: Context) : this(
        preferences = context.getSharedPreferences(
            PREFERENCES_NAME,
            Context.MODE_PRIVATE
        )
    )

    fun loadSnapshot(): MatchSnapshot {
        val snapshotJson = preferences.getString(KEY_SNAPSHOT_JSON, null)

        if (snapshotJson != null) {
            runCatching {
                return decodeSnapshot(JSONObject(snapshotJson))
            }
            // Existing snapshot could not be decoded. Preserve the raw JSON under a backup key
            // and do not overwrite KEY_SNAPSHOT_JSON with legacy/default state on load.
            preferences.edit {
                putString(KEY_CORRUPT_SNAPSHOT_BACKUP, snapshotJson)
            }
            return MatchSnapshot(
                currentState = MatchState(),
                undoHistory = emptyList(),
                corruptSnapshotDetected = true
            )
        }

        val legacyState = loadLegacyState()
        val snapshot = MatchSnapshot(
            currentState = legacyState,
            undoHistory = emptyList()
        )

        saveSnapshot(snapshot.currentState, snapshot.undoHistory)
        return snapshot
    }

    fun saveSnapshot(
        currentState: MatchState,
        undoHistory: List<MatchState>
    ) {
        val limitedHistory = undoHistory.takeLast(MAX_PERSISTED_HISTORY)
        val snapshot = JSONObject()
            .put(KEY_SCHEMA_VERSION, SCHEMA_VERSION)
            .put(KEY_CURRENT_STATE, cachedEncodedState(currentState))
            .put(
                KEY_UNDO_HISTORY,
                JSONArray().apply {
                    limitedHistory.forEach { put(cachedEncodedState(it)) }
                }
            )

        preferences.edit {
            putString(KEY_SNAPSHOT_JSON, snapshot.toString())
        }
    }

    private fun cachedEncodedState(state: MatchState): JSONObject {
        encodedStateCache[state]?.let { return it }

        val encoded = encodeState(state)
        encodedStateCache[state] = encoded
        encodedStateOrder.addLast(state)

        while (encodedStateOrder.size > MAX_ENCODED_STATE_CACHE) {
            encodedStateCache.remove(encodedStateOrder.removeFirst())
        }
        return encoded
    }

    private fun decodeSnapshot(json: JSONObject): MatchSnapshot {
        val schemaVersion = json.optInt(KEY_SCHEMA_VERSION, SCHEMA_VERSION)
        require(schemaVersion == SCHEMA_VERSION) {
            "Unsupported match snapshot schema version: $schemaVersion"
        }
        val currentState = decodeState(json.getJSONObject(KEY_CURRENT_STATE))
        val historyJson = json.optJSONArray(KEY_UNDO_HISTORY) ?: JSONArray()
        val history = buildList {
            for (index in 0 until historyJson.length()) {
                runCatching {
                    add(decodeState(historyJson.getJSONObject(index)))
                }
            }
        }

        return MatchSnapshot(
            currentState = currentState,
            undoHistory = history.takeLast(MAX_PERSISTED_HISTORY)
        )
    }

    internal fun encodeState(state: MatchState): JSONObject {
        return JSONObject()
            .put("opponentPoints", state.opponentPoints)
            .put("ourPoints", state.ourPoints)
            .put("opponentGames", state.opponentGames)
            .put("ourGames", state.ourGames)
            .put("opponentSets", state.opponentSets)
            .put("ourSets", state.ourSets)
            .put("isTieBreak", state.isTieBreak)
            .put("opponentTieBreakPoints", state.opponentTieBreakPoints)
            .put("ourTieBreakPoints", state.ourTieBreakPoints)
            .put(
                "opponentMatchTieBreakPoints",
                state.opponentMatchTieBreakPoints
            )
            .put("ourMatchTieBreakPoints", state.ourMatchTieBreakPoints)
            .put("configuration", MatchJsonCodec.encodeConfiguration(state.configuration))
            .put("phase", state.phase.name)
            .put("advantageTeam", state.advantageTeam?.name)
            .put("deuceReturnCount", state.deuceReturnCount)
            .put("isGoldenPointActive", state.isGoldenPointActive)
            .put("isStarPointActive", state.isStarPointActive)
            .put("servingTeam", state.servingTeam.name)
            .put("servingPlayer", state.servingPlayer.name)
            .put("nextServerForUs", state.nextServerForUs.name)
            .put("nextServerForOpponent", state.nextServerForOpponent.name)
            .put(
                "tieBreakFirstServingTeam",
                state.tieBreakFirstServingTeam?.name
            )
            .put(
                "tieBreakFirstServingPlayer",
                state.tieBreakFirstServingPlayer?.name
            )
            .put("setOpeningServersConfirmed", state.setOpeningServersConfirmed)
            .put(
                "selectedDecidingPointCourt",
                state.selectedDecidingPointCourt?.name
            )
            .put(
                "completedSets",
                JSONArray().apply {
                    state.completedSets.forEach { put(MatchJsonCodec.encodeSetResult(it)) }
                }
            )
            .put("pointsInCurrentGame", state.pointsInCurrentGame)
            .put("totalPointsPlayed", state.totalPointsPlayed)
            .put("totalGamesPlayed", state.totalGamesPlayed)
            .put("startedAtEpochMillis", state.startedAtEpochMillis)
            .put("finishedAtEpochMillis", state.finishedAtEpochMillis)
            .put("pausedAtEpochMillis", state.pausedAtEpochMillis)
            .put("pausedDurationMillis", state.pausedDurationMillis)
            .put("averageHeartRate", state.averageHeartRate)
            .put("pointHistory", PointHistoryCodec.encode(state.pointHistory))
    }

    internal fun decodeState(json: JSONObject): MatchState {
        val configuration = MatchJsonCodec.decodeConfiguration(
            json.optJSONObject("configuration") ?: JSONObject()
        )
        val completedSetsJson = json.optJSONArray("completedSets") ?: JSONArray()
        val completedSets = buildList {
            for (index in 0 until completedSetsJson.length()) {
                runCatching {
                    add(MatchJsonCodec.decodeSetResult(completedSetsJson.getJSONObject(index)))
                }
            }
        }
        val servingTeam = MatchJsonCodec.enumValueOrDefault(
            json.optString("servingTeam"),
            configuration.firstServingTeam
        )
        val defaultServingPlayer = configuration.firstServerFor(servingTeam)

        return MatchState(
            opponentPoints = json.optInt("opponentPoints", 0),
            ourPoints = json.optInt("ourPoints", 0),
            opponentGames = json.optInt("opponentGames", 0),
            ourGames = json.optInt("ourGames", 0),
            opponentSets = json.optInt("opponentSets", 0),
            ourSets = json.optInt("ourSets", 0),
            isTieBreak = json.optBoolean("isTieBreak", false),
            opponentTieBreakPoints = json.optInt("opponentTieBreakPoints", 0),
            ourTieBreakPoints = json.optInt("ourTieBreakPoints", 0),
            opponentMatchTieBreakPoints = json.optInt(
                "opponentMatchTieBreakPoints",
                0
            ),
            ourMatchTieBreakPoints = json.optInt("ourMatchTieBreakPoints", 0),
            configuration = configuration,
            phase = MatchJsonCodec.enumValueOrDefault(
                json.optString("phase"),
                MatchPhase.NORMAL_GAME
            ),
            advantageTeam = nullableEnumValue<Team>(
                json.optString("advantageTeam")
            ),
            deuceReturnCount = json.optInt("deuceReturnCount", 0),
            isGoldenPointActive = json.optBoolean(
                "isGoldenPointActive",
                false
            ),
            isStarPointActive = json.optBoolean("isStarPointActive", false),
            servingTeam = servingTeam,
            servingPlayer = MatchJsonCodec.enumValueOrDefault(
                json.optString("servingPlayer"),
                defaultServingPlayer
            ).takeIf { it.team == servingTeam } ?: defaultServingPlayer,
            nextServerForUs = MatchJsonCodec.enumValueOrDefault(
                json.optString("nextServerForUs"),
                configuration.firstServerForUs
            ).takeIf { it.team == Team.US } ?: configuration.firstServerForUs,
            nextServerForOpponent = MatchJsonCodec.enumValueOrDefault(
                json.optString("nextServerForOpponent"),
                configuration.firstServerForOpponent
            ).takeIf { it.team == Team.OPPONENT }
                ?: configuration.firstServerForOpponent,
            tieBreakFirstServingTeam = nullableEnumValue<Team>(
                json.optString("tieBreakFirstServingTeam")
            ),
            tieBreakFirstServingPlayer = nullableEnumValue<PlayerSlot>(
                json.optString("tieBreakFirstServingPlayer")
            ),
            setOpeningServersConfirmed = json.optBoolean(
                "setOpeningServersConfirmed",
                true
            ),
            selectedDecidingPointCourt = nullableEnumValue<ServiceCourt>(
                json.optString("selectedDecidingPointCourt")
            )?.takeUnless { it == ServiceCourt.RECEIVER_CHOICE },
            completedSets = completedSets,
            pointsInCurrentGame = json.optInt("pointsInCurrentGame", 0),
            totalPointsPlayed = json.optInt("totalPointsPlayed", 0),
            totalGamesPlayed = json.optInt("totalGamesPlayed", 0),
            startedAtEpochMillis = json.optLong("startedAtEpochMillis", 0L),
            finishedAtEpochMillis = json.optLong("finishedAtEpochMillis", 0L)
                .takeIf { it != 0L },
            averageHeartRate = json.optInt("averageHeartRate", 0).takeIf { it > 0 },
            pointHistory = PointHistoryCodec.decode(json.optJSONArray("pointHistory")),
            pausedAtEpochMillis = json.optLong("pausedAtEpochMillis", 0L)
                .takeIf { it > 0L },
            pausedDurationMillis = json.optLong("pausedDurationMillis", 0L)
                .coerceAtLeast(0L)
        )
    }

    private fun loadLegacyState(): MatchState {
        val opponentSets = preferences.getInt("opponent_sets", 0)
        val ourSets = preferences.getInt("our_sets", 0)
        val tieBreak = preferences.getBoolean("is_tie_break", false)
        val phase = when {
            opponentSets >= 2 || ourSets >= 2 -> MatchPhase.MATCH_FINISHED
            tieBreak -> MatchPhase.TIE_BREAK
            else -> MatchPhase.NORMAL_GAME
        }

        return MatchState(
            opponentPoints = preferences.getInt("opponent_points", 0),
            ourPoints = preferences.getInt("our_points", 0),
            opponentGames = preferences.getInt("opponent_games", 0),
            ourGames = preferences.getInt("our_games", 0),
            opponentSets = opponentSets,
            ourSets = ourSets,
            isTieBreak = tieBreak,
            opponentTieBreakPoints = preferences.getInt(
                "opponent_tie_break_points",
                0
            ),
            ourTieBreakPoints = preferences.getInt("our_tie_break_points", 0),
            phase = phase
        )
    }

    private inline fun <reified T : Enum<T>> nullableEnumValue(
        value: String
    ): T? {
        if (value.isBlank() || value == "null") return null
        return runCatching { enumValueOf<T>(value) }.getOrNull()
    }

    companion object {
        internal const val PREFERENCES_NAME = "padel_score_match"
        internal const val KEY_SNAPSHOT_JSON = "match_snapshot_json"
        internal const val KEY_CORRUPT_SNAPSHOT_BACKUP = "match_snapshot_corrupt_backup_json"
        internal const val KEY_SCHEMA_VERSION = "schemaVersion"
        internal const val KEY_CURRENT_STATE = "currentState"
        internal const val KEY_UNDO_HISTORY = "undoHistory"
        private const val SCHEMA_VERSION = 1
        private const val MAX_PERSISTED_HISTORY = 100
        private const val MAX_ENCODED_STATE_CACHE = MAX_PERSISTED_HISTORY + 1
    }
}

data class MatchSnapshot(
    val currentState: MatchState,
    val undoHistory: List<MatchState>,
    val corruptSnapshotDetected: Boolean = false
)
