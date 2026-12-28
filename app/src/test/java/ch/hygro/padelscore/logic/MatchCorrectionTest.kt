package ch.hygro.padelscore.logic

import ch.hygro.padelscore.model.MatchState
import ch.hygro.padelscore.model.Team
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MatchCorrectionTest {

    private fun sampleState(): Pair<MatchState, List<MatchState>> {
        var state = MatchState(startedAtEpochMillis = 1_000L)
        val history = mutableListOf<MatchState>()
        repeat(5) { index ->
            history += state
            state = PadelScoreEngine.awardPoint(
                state,
                if (index % 2 == 0) Team.US else Team.OPPONENT
            )
        }
        return state to history
    }

    @Test
    fun revertTargetsListNewestPointsFirstAndMapHistoryIndex() {
        val (state, history) = sampleState()

        val targets = MatchCorrection.revertTargets(state, history)

        assertEquals(listOf(5, 4, 3, 2, 1), targets.map { it.point.number })
        assertEquals(listOf(4, 3, 2, 1, 0), targets.map { it.historyIndex })
        assertEquals(4, targets[0].stateBefore.totalPointsPlayed)
    }

    @Test
    fun revertToThirdPointRestoresStateBeforeItAndTruncatesHistory() {
        val (state, history) = sampleState()
        val currentWithPause = state.copy(pausedDurationMillis = 5_000L, pausedAtEpochMillis = null)
        val target = MatchCorrection.revertTargets(currentWithPause, history)
            .first { it.point.number == 3 }

        val remaining = MatchCorrection.historyAfterRevert(history, target)
        val restored = MatchCorrection.restoredStateAfterRevert(currentWithPause, target)

        assertEquals(listOf(0, 1), remaining.map { it.totalPointsPlayed })
        assertEquals(2, restored.totalPointsPlayed)
        assertEquals(2, restored.pointHistory.size)
        assertEquals(5_000L, restored.pausedDurationMillis)
        assertNull(restored.pausedAtEpochMillis)
        assertEquals(target.stateBefore.copy(pausedDurationMillis = 5_000L), restored)
    }

    @Test
    fun trimmedHistoryMapsToRemainingPointsOnly() {
        val (state, history) = sampleState()
        val trimmed = history.drop(2)

        val targets = MatchCorrection.revertTargets(state, trimmed)

        assertEquals(listOf(5, 4, 3), targets.map { it.point.number })
        assertEquals(listOf(2, 1, 0), targets.map { it.historyIndex })
    }
}
