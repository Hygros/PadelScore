package ch.hygro.padelscore.logic

import ch.hygro.padelscore.model.GamePoint
import ch.hygro.padelscore.model.MatchState

data class RevertTarget(
    val historyIndex: Int,
    val stateBefore: MatchState,
    val point: GamePoint
)

/**
 * Maps the bounded undo-history states to the points they can revert.
 * Newest points come first so the watch list is useful without long scrolling.
 */
object MatchCorrection {

    fun revertTargets(state: MatchState, history: List<MatchState>): List<RevertTarget> {
        return buildList {
            history.forEachIndexed { index, stateBefore ->
                val point = state.pointHistory.getOrNull(stateBefore.totalPointsPlayed)
                if (point != null) {
                    add(RevertTarget(historyIndex = index, stateBefore = stateBefore, point = point))
                }
            }
        }.asReversed()
    }

    fun historyAfterRevert(history: List<MatchState>, target: RevertTarget): List<MatchState> {
        return history.subList(0, target.historyIndex.coerceIn(0, history.size)).toList()
    }

    fun restoredStateAfterRevert(state: MatchState, target: RevertTarget): MatchState {
        return target.stateBefore.copy(
            pausedAtEpochMillis = state.pausedAtEpochMillis,
            pausedDurationMillis = state.pausedDurationMillis
        )
    }
}
