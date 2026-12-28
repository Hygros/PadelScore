package ch.hygro.padelscore.presentation

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import ch.hygro.padelscore.R
import ch.hygro.padelscore.logic.PadelScoreEngine
import ch.hygro.padelscore.model.MatchPhase
import ch.hygro.padelscore.model.MatchState
import ch.hygro.padelscore.model.PlayerNames
import ch.hygro.padelscore.model.PlayerSlot
import ch.hygro.padelscore.model.PointStake
import ch.hygro.padelscore.model.ScoringMode
import ch.hygro.padelscore.model.Team
import ch.hygro.padelscore.presentation.theme.ColorCourtChange
import ch.hygro.padelscore.presentation.theme.ColorGamePoint
import ch.hygro.padelscore.presentation.theme.ColorGoldenPoint
import ch.hygro.padelscore.presentation.theme.ColorMatchLost
import ch.hygro.padelscore.presentation.theme.ColorMatchWon
import ch.hygro.padelscore.presentation.theme.ColorStarPoint

/**
 * Stakes (Game / Set / Match Point) replace the generic centre label unless a more
 * specific scoring state such as Golden Point, Star Point or Advantage is already shown.
 * Set and Match Point always win because they are more urgent than the mode label.
 */
private fun visibleStake(state: MatchState): PointStake {
    val stake = PadelScoreEngine.pointStake(state)
    if (stake == PointStake.GAME_POINT &&
        (state.isGoldenPointActive || state.isStarPointActive || state.advantageTeam != null)
    ) {
        return PointStake.NONE
    }
    return stake
}

@Composable
fun playerDisplayName(playerNames: PlayerNames, slot: PlayerSlot): String {
    val custom = playerNames.nameFor(slot)
    if (custom.isNotBlank()) return custom
    return when (slot) {
        PlayerSlot.US_1 -> stringResource(R.string.player_me)
        PlayerSlot.US_2 -> stringResource(R.string.player_partner)
        PlayerSlot.OPPONENT_1 -> stringResource(R.string.player_opponent_1)
        PlayerSlot.OPPONENT_2 -> stringResource(R.string.player_opponent_2)
    }
}

@Composable
fun centerLabel(
    state: MatchState,
    showCourtChange: Boolean,
    serverName: String? = null
): String {
    val stake = visibleStake(state)
    if (showCourtChange && stake == PointStake.NONE) {
        return stringResource(R.string.change_sides_short)
    }
    return when {
        state.phase == MatchPhase.MATCH_FINISHED &&
                state.ourSets > state.opponentSets -> stringResource(R.string.match_won)
        state.phase == MatchPhase.MATCH_FINISHED &&
                state.opponentSets > state.ourSets -> stringResource(R.string.match_lost)
        stake == PointStake.MATCH_POINT -> stringResource(R.string.match_point_short)
        stake == PointStake.SET_POINT -> stringResource(R.string.set_point_short)
        state.phase == MatchPhase.MATCH_TIE_BREAK -> stringResource(R.string.match_tie_break)
        state.isTieBreak -> stringResource(R.string.tie_break)
        state.isStarPointActive -> stringResource(R.string.star_point_short)
        state.isGoldenPointActive -> stringResource(R.string.golden_point_short)
        state.advantageTeam == Team.OPPONENT -> stringResource(R.string.advantage_opponent_short)
        state.advantageTeam == Team.US -> stringResource(R.string.advantage_us)
        state.opponentPoints == 3 && state.ourPoints == 3 -> deuceLabel(state)
        stake == PointStake.GAME_POINT -> stringResource(R.string.game_point_short)
        else -> serverName ?: stringResource(R.string.games)
    }
}

@Composable
fun deuceLabel(state: MatchState): String {
    return when (state.configuration.scoringMode) {
        ScoringMode.STAR_POINT -> stringResource(R.string.deuce_with_count, state.deuceReturnCount + 1)
        ScoringMode.CLASSIC_ADVANTAGE,
        ScoringMode.GOLDEN_POINT -> stringResource(R.string.deuce)
    }
}

fun centerLabelColor(state: MatchState, showCourtChange: Boolean = false): Color {
    val stake = visibleStake(state)
    if (stake == PointStake.MATCH_POINT) return ColorMatchLost
    if (stake == PointStake.SET_POINT) return ColorGoldenPoint
    if (stake == PointStake.GAME_POINT) return ColorGamePoint
    if (showCourtChange) return ColorCourtChange
    return when {
        state.phase == MatchPhase.MATCH_FINISHED &&
                state.ourSets > state.opponentSets -> ColorMatchWon
        state.phase == MatchPhase.MATCH_FINISHED &&
                state.opponentSets > state.ourSets -> ColorMatchLost
        state.isStarPointActive -> ColorStarPoint
        state.isGoldenPointActive -> ColorGoldenPoint
        state.advantageTeam != null -> Color.White
        state.opponentPoints == 3 && state.ourPoints == 3 -> Color.LightGray
        else -> Color.LightGray
    }
}

fun centerLabelFontSize(state: MatchState) =
    if (PadelScoreEngine.isMatchFinished(state)) 8.sp else 9.sp

@Composable
fun pointText(state: MatchState, team: Team): String {
    if (state.phase == MatchPhase.MATCH_TIE_BREAK) {
        return when (team) {
            Team.OPPONENT -> state.opponentMatchTieBreakPoints.toString()
            Team.US -> state.ourMatchTieBreakPoints.toString()
        }
    }
    if (state.isTieBreak) {
        return when (team) {
            Team.OPPONENT -> state.opponentTieBreakPoints.toString()
            Team.US -> state.ourTieBreakPoints.toString()
        }
    }
    if (state.advantageTeam == team) {
        return stringResource(R.string.advantage_abbr)
    }
    val normalPoints = when (team) {
        Team.OPPONENT -> state.opponentPoints
        Team.US -> state.ourPoints
    }
    return when (normalPoints) {
        0 -> "0"
        1 -> "15"
        2 -> "30"
        else -> "40"
    }
}

@Composable
fun scoringModeLabel(scoringMode: ScoringMode): String {
    return when (scoringMode) {
        ScoringMode.CLASSIC_ADVANTAGE -> stringResource(R.string.advantage_abbr)
        ScoringMode.GOLDEN_POINT -> stringResource(R.string.golden_abbr)
        ScoringMode.STAR_POINT -> stringResource(R.string.star_abbr)
    }
}

@Composable
fun scoringModeFullName(mode: ScoringMode): String {
    return when (mode) {
        ScoringMode.CLASSIC_ADVANTAGE -> stringResource(R.string.advantage)
        ScoringMode.GOLDEN_POINT -> stringResource(R.string.golden_point)
        ScoringMode.STAR_POINT -> stringResource(R.string.star_point)
    }
}

fun hasRunningSavedMatch(state: MatchState): Boolean {
    return state.phase != MatchPhase.MATCH_FINISHED &&
            (state.startedAtEpochMillis > 0L || matchHasStarted(state))
}

fun matchHasStarted(state: MatchState): Boolean {
    return state.opponentPoints != 0 ||
            state.ourPoints != 0 ||
            state.opponentGames != 0 ||
            state.ourGames != 0 ||
            state.opponentSets != 0 ||
            state.ourSets != 0 ||
            state.isTieBreak ||
            state.opponentTieBreakPoints != 0 ||
            state.ourTieBreakPoints != 0 ||
            state.opponentMatchTieBreakPoints != 0 ||
            state.ourMatchTieBreakPoints != 0 ||
            state.phase == MatchPhase.MATCH_TIE_BREAK ||
            state.totalPointsPlayed != 0 ||
            state.totalGamesPlayed != 0 ||
            state.phase == MatchPhase.MATCH_FINISHED
}

fun formatElapsedMatchTime(elapsedMillis: Long): String {
    val totalSeconds = (elapsedMillis / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}

const val MAX_HISTORY_SIZE = 100
const val RESET_HOLD_DURATION_MILLIS = 1500L
const val POINT_INPUT_LOCK_MILLIS = 300L
