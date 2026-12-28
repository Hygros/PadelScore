package ch.hygro.padelscore.logic

import ch.hygro.padelscore.model.MatchPhase
import ch.hygro.padelscore.model.MatchState

/** Pure helpers for pausing an active match without counting break time as play time. */
object MatchPause {

    fun pause(state: MatchState, nowMillis: Long): MatchState {
        if (state.phase == MatchPhase.MATCH_FINISHED ||
            state.startedAtEpochMillis <= 0L ||
            state.pausedAtEpochMillis != null
        ) {
            return state
        }
        return state.copy(pausedAtEpochMillis = nowMillis)
    }

    fun resume(state: MatchState, nowMillis: Long): MatchState {
        val pausedAt = state.pausedAtEpochMillis ?: return state
        return state.copy(
            pausedAtEpochMillis = null,
            pausedDurationMillis = state.pausedDurationMillis +
                (nowMillis - pausedAt).coerceAtLeast(0L)
        )
    }

    /** Fold an open pause into the accumulated duration, e.g. before saving an early stop. */
    fun finalizePause(state: MatchState, nowMillis: Long): MatchState {
        val pausedAt = state.pausedAtEpochMillis ?: return state
        return state.copy(
            pausedAtEpochMillis = null,
            pausedDurationMillis = state.pausedDurationMillis +
                (nowMillis - pausedAt).coerceAtLeast(0L)
        )
    }

    fun isPaused(state: MatchState): Boolean = state.pausedAtEpochMillis != null

    /** Effective play time, excluding completed and currently open pauses. */
    fun elapsedMillis(state: MatchState, nowMillis: Long): Long {
        if (state.startedAtEpochMillis <= 0L) return 0L
        val end = state.finishedAtEpochMillis ?: state.pausedAtEpochMillis ?: nowMillis
        val openPause = if (state.finishedAtEpochMillis != null) {
            state.pausedAtEpochMillis?.let { (nowMillis - it).coerceAtLeast(0L) } ?: 0L
        } else {
            0L
        }
        val paused = state.pausedDurationMillis + openPause
        return (end - state.startedAtEpochMillis - paused).coerceAtLeast(0L)
    }

    fun effectiveDurationMillis(
        startedAtEpochMillis: Long,
        finishedAtEpochMillis: Long,
        pausedDurationMillis: Long
    ): Long {
        return (finishedAtEpochMillis - startedAtEpochMillis - pausedDurationMillis)
            .coerceAtLeast(0L)
    }
}
