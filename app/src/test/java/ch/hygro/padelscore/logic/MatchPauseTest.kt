package ch.hygro.padelscore.logic

import ch.hygro.padelscore.model.MatchPhase
import ch.hygro.padelscore.model.MatchState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchPauseTest {

    @Test
    fun pauseAndResumeAccumulatePausedDuration() {
        val started = 1_000_000L
        val state = MatchState(startedAtEpochMillis = started)

        val paused = MatchPause.pause(state, 1_060_000L)
        assertTrue(MatchPause.isPaused(paused))
        assertEquals(1_060_000L, paused.pausedAtEpochMillis)
        assertEquals(0L, paused.pausedDurationMillis)

        val resumed = MatchPause.resume(paused, 1_360_000L)
        assertFalse(MatchPause.isPaused(resumed))
        assertNull(resumed.pausedAtEpochMillis)
        assertEquals(300_000L, resumed.pausedDurationMillis)

        val pausedAgain = MatchPause.pause(resumed, 1_400_000L)
        val resumedAgain = MatchPause.resume(pausedAgain, 1_420_000L)
        assertEquals(320_000L, resumedAgain.pausedDurationMillis)
    }

    @Test
    fun pauseIsIdempotentAndIgnoredAfterFinishOrBeforeStart() {
        val running = MatchState(startedAtEpochMillis = 1000L)
        val paused = MatchPause.pause(running, 2000L)
        assertEquals(paused, MatchPause.pause(paused, 3000L))

        val notStarted = MatchState()
        assertEquals(notStarted, MatchPause.pause(notStarted, 2000L))

        val finished = MatchState(
            startedAtEpochMillis = 1000L,
            finishedAtEpochMillis = 5000L,
            phase = MatchPhase.MATCH_FINISHED
        )
        assertEquals(finished, MatchPause.pause(finished, 6000L))
    }

    @Test
    fun elapsedMillisExcludesCompletedAndOpenPauses() {
        val started = 1_000_000L
        val state = MatchState(
            startedAtEpochMillis = started,
            pausedDurationMillis = 300_000L
        )
        assertEquals(700_000L, MatchPause.elapsedMillis(state, 2_000_000L))

        val paused = MatchPause.pause(state, 1_500_000L)
        assertEquals(200_000L, MatchPause.elapsedMillis(paused, 5_000_000L))

        val resumed = MatchPause.resume(paused, 2_000_000L)
        assertEquals(200_000L, MatchPause.elapsedMillis(resumed, 2_000_000L))
    }

    @Test
    fun finalizePauseFoldsCurrentPauseForEarlyStop() {
        val paused = MatchState(
            startedAtEpochMillis = 1_000_000L,
            pausedAtEpochMillis = 1_200_000L,
            pausedDurationMillis = 10_000L
        )

        val finalized = MatchPause.finalizePause(paused, 1_500_000L)

        assertNull(finalized.pausedAtEpochMillis)
        assertEquals(310_000L, finalized.pausedDurationMillis)
        assertEquals(190_000L, MatchPause.elapsedMillis(
            finalized.copy(finishedAtEpochMillis = 1_500_000L),
            2_000_000L
        ))
    }

    @Test
    fun effectiveDurationNeverNegative() {
        assertEquals(0L, MatchPause.effectiveDurationMillis(1000L, 2000L, 5000L))
        assertEquals(300L, MatchPause.effectiveDurationMillis(1000L, 2300L, 1000L))
    }
}
