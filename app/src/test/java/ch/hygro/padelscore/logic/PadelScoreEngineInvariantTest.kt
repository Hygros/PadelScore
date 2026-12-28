package ch.hygro.padelscore.logic

import ch.hygro.padelscore.model.MatchConfiguration
import ch.hygro.padelscore.model.MatchFormat
import ch.hygro.padelscore.model.MatchPhase
import ch.hygro.padelscore.model.MatchState
import ch.hygro.padelscore.model.ScoringMode
import ch.hygro.padelscore.model.ServiceCourt
import ch.hygro.padelscore.model.Team
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Seeded random matches exercising every scoring mode, match format and set length.
 *
 * These tests intentionally avoid replaying fixed point sequences: they verify structural
 * invariants (score bounds, history, server rotation, undo/purity) across thousands of
 * generated points, which complements the deterministic rule tests in [PadelScoreEngineTest].
 */
class PadelScoreEngineInvariantTest {

    @Test
    fun randomMatchesRespectScoringAndServeInvariants() {
        val formats = MatchFormat.values()
        val scoringModes = ScoringMode.values()
        var scenarioIndex = 0
        for (scoringMode in scoringModes) {
            for (format in formats) {
                for (shortSet in listOf(false, true)) {
                    for (firstServingTeam in Team.values()) {
                        val configuration = if (shortSet) {
                            MatchConfiguration.shortSet(
                                scoringMode = scoringMode,
                                matchFormat = format,
                                firstServingTeam = firstServingTeam
                            )
                        } else {
                            MatchConfiguration.normalSet(
                                scoringMode = scoringMode,
                                matchFormat = format,
                                firstServingTeam = firstServingTeam
                            )
                        }
                        for (seedOffset in 0 until SEEDS_PER_SCENARIO) {
                            val seed = scenarioIndex * 10_000 + seedOffset
                            simulateMatch(configuration, seed)
                        }
                        scenarioIndex++
                    }
                }
            }
        }
    }

    private fun simulateMatch(configuration: MatchConfiguration, seed: Int) {
        val random = Random(seed)
        var state = MatchState(
            configuration = configuration,
            startedAtEpochMillis = 1L
        )
        val acceptedPoints = mutableListOf<Triple<MatchState, Team, MatchState>>()
        var pointNumber = 0

        while (!PadelScoreEngine.isMatchFinished(state)) {
            assertTrue(
                "Match did not finish within $MAX_POINTS points for $configuration, seed=$seed",
                pointNumber < MAX_POINTS
            )

            if (
                (state.isGoldenPointActive || state.isStarPointActive) &&
                state.selectedDecidingPointCourt == null
            ) {
                state = PadelScoreEngine.selectDecidingPointCourt(
                    state = state,
                    court = if (random.nextBoolean()) {
                        ServiceCourt.DEUCE
                    } else {
                        ServiceCourt.ADVANTAGE
                    }
                )
            }

            val previous = state
            val previousSnapshot = previous.copy()
            val scoringTeam = if (random.nextBoolean()) Team.US else Team.OPPONENT
            val next = PadelScoreEngine.awardPoint(previous, scoringTeam)

            assertEquals(
                "awardPoint must not mutate its input (seed=$seed)",
                previousSnapshot,
                previous
            )
            assertEquals(
                "Accepted point must advance totalPointsPlayed (seed=$seed)",
                previous.totalPointsPlayed + 1,
                next.totalPointsPlayed
            )

            assertStepInvariants(previous, next, scoringTeam, seed)
            acceptedPoints += Triple(previous, scoringTeam, next)
            state = next
            pointNumber++
        }

        assertFinishedMatchInvariants(state, configuration, seed)
        assertEquals(pointNumber, state.totalPointsPlayed)
        assertEquals(pointNumber, state.pointHistory.size)
        assertEquals(
            (1..pointNumber).toList(),
            state.pointHistory.map { it.number }
        )

        // Pure, deterministic scoring: replay a sample of accepted points without the match
        // clock influencing anything (skip the final point because finishing timestamps differ).
        val replayable = acceptedPoints.filterNot {
            it.third.phase == MatchPhase.MATCH_FINISHED
        }
        repeat(minOf(REPLAY_SAMPLES, replayable.size)) {
            val (before, team, expectedAfter) = replayable[random.nextInt(replayable.size)]
            val replayed = PadelScoreEngine.awardPoint(before, team)
            assertEquals(
                "Scoring must be deterministic and pure (seed=$seed)",
                expectedAfter,
                replayed
            )
        }
    }

    private fun assertStepInvariants(
        previous: MatchState,
        next: MatchState,
        scoringTeam: Team,
        seed: Int
    ) {
        val context = "seed=$seed, point=${next.totalPointsPlayed}"
        val configuration = next.configuration

        // Serving identities always stay consistent with their teams.
        assertEquals(Team.US, next.nextServerForUs.team)
        assertEquals(Team.OPPONENT, next.nextServerForOpponent.team)
        assertEquals(next.servingTeam, next.servingPlayer.team)
        assertEquals(context, previous.nextServerForUs.team, Team.US)
        assertEquals(context, previous.nextServerForOpponent.team, Team.OPPONENT)
        assertTrue(context, next.setOpeningServersConfirmed)

        // Scores stay within the legal ranges.
        assertTrue(context, next.opponentPoints in 0..3)
        assertTrue(context, next.ourPoints in 0..3)
        assertTrue(context, next.opponentGames >= 0 && next.ourGames >= 0)
        assertTrue(context, next.opponentSets in 0..2 && next.ourSets in 0..2)
        assertTrue(context, next.totalGamesPlayed >= previous.totalGamesPlayed)
        val gamesDelta = next.totalGamesPlayed - previous.totalGamesPlayed
        assertTrue(context, gamesDelta in 0..1)

        // Point history is appended exactly once per accepted point.
        assertEquals(context, next.totalPointsPlayed, next.pointHistory.size)
        val lastPoint = next.pointHistory.last()
        assertEquals(context, next.totalPointsPlayed, lastPoint.number)
        assertEquals(context, scoringTeam, lastPoint.scoringTeam)

        // Game and set counters only move forward by at most one.
        val oppSetDelta = next.opponentSets - previous.opponentSets
        val ourSetDelta = next.ourSets - previous.ourSets
        assertTrue(context, oppSetDelta in 0..1 && ourSetDelta in 0..1)
        assertTrue(context, oppSetDelta + ourSetDelta <= 1)
        val completedSetsDelta = next.completedSets.size - previous.completedSets.size
        assertTrue(context, completedSetsDelta in 0..1)
        assertTrue(context, completedSetsDelta <= oppSetDelta + ourSetDelta)

        // Each recorded set has a decisive winner.
        next.completedSets.forEach { set ->
            assertTrue(
                "$context: set result must not be a draw ($set)",
                set.opponentGames != set.ourGames
            )
        }

        // Session counters and phase flags stay coherent.
        when (next.phase) {
            MatchPhase.NORMAL_GAME -> {
                assertFalse(context, next.isTieBreak)
                assertNull(context, next.tieBreakFirstServingTeam)
            }
            MatchPhase.TIE_BREAK -> {
                assertTrue(context, next.isTieBreak)
                assertFalse(context, next.isGoldenPointActive)
                assertFalse(context, next.isStarPointActive)
            }
            MatchPhase.MATCH_TIE_BREAK -> {
                assertFalse(context, next.isTieBreak)
                assertEquals(context, 1, next.opponentSets)
                assertEquals(context, 1, next.ourSets)
                assertFalse(context, next.isGoldenPointActive)
                assertFalse(context, next.isStarPointActive)
            }
            MatchPhase.MATCH_FINISHED -> {
                assertFalse(context, next.isTieBreak)
                assertFalse(context, next.isGoldenPointActive)
                assertFalse(context, next.isStarPointActive)
            }
        }

        // Deciding-point state is only active while at deuce in the matching scoring mode.
        if (next.isGoldenPointActive) {
            assertEquals(context, ScoringMode.GOLDEN_POINT, configuration.scoringMode)
            assertEquals(context, 3, next.opponentPoints)
            assertEquals(context, 3, next.ourPoints)
            assertEquals(context, MatchPhase.NORMAL_GAME, next.phase)
        }
        if (next.isStarPointActive) {
            assertEquals(context, ScoringMode.STAR_POINT, configuration.scoringMode)
            assertEquals(context, 3, next.opponentPoints)
            assertEquals(context, 3, next.ourPoints)
            assertEquals(context, MatchPhase.NORMAL_GAME, next.phase)
            assertTrue(context, next.deuceReturnCount >= 2)
        }
        if (next.advantageTeam != null) {
            assertEquals(context, 3, next.opponentPoints)
            assertEquals(context, 3, next.ourPoints)
            assertEquals(context, MatchPhase.NORMAL_GAME, next.phase)
        }

        // Deciding points clear advantage and game-loop state.
        if (gamesDelta == 1) {
            assertEquals(context, 0, next.opponentPoints)
            assertEquals(context, 0, next.ourPoints)
            assertNull(context, next.advantageTeam)
            assertEquals(context, 0, next.deuceReturnCount)
            assertFalse(context, next.isGoldenPointActive)
            assertFalse(context, next.isStarPointActive)
        }

        // pointsInCurrentGame counts points within the current game and resets on game end.
        if (next.phase != MatchPhase.MATCH_FINISHED) {
            if (gamesDelta == 1) {
                assertEquals(context, 0, next.pointsInCurrentGame)
            } else {
                assertEquals(
                    context,
                    previous.pointsInCurrentGame + 1,
                    next.pointsInCurrentGame
                )
            }
        }

        // Regular games keep the server until the game ends, then hand over to the other team.
        if (
            previous.phase == MatchPhase.NORMAL_GAME &&
            next.phase == MatchPhase.NORMAL_GAME
        ) {
            if (gamesDelta == 0) {
                assertEquals(context, previous.servingTeam, next.servingTeam)
            } else {
                assertEquals(context, previous.servingTeam.other(), next.servingTeam)
            }
        }

        // 1-2-2 tie-break service rotation follows the shared ServeCalculator.
        if (next.isTieBreak) {
            val points = next.opponentTieBreakPoints + next.ourTieBreakPoints
            val firstServingTeam = requireNotNull(next.tieBreakFirstServingTeam) {
                "$context: tie-break must remember its first serving team"
            }
            assertEquals(
                context,
                ServeCalculator.servingTeamForNextTieBreakPoint(firstServingTeam, points),
                next.servingTeam
            )
        }
        if (next.phase == MatchPhase.MATCH_TIE_BREAK) {
            val points = next.opponentMatchTieBreakPoints + next.ourMatchTieBreakPoints
            val firstServingTeam = requireNotNull(next.tieBreakFirstServingTeam) {
                "$context: match tie-break must remember its first serving team"
            }
            assertEquals(
                context,
                ServeCalculator.servingTeamForNextTieBreakPoint(firstServingTeam, points),
                next.servingTeam
            )
        }

        // A non-final set continues automatically with the next server in rotation.
        if (completedSetsDelta == 1 && next.phase != MatchPhase.MATCH_FINISHED) {
            assertTrue(context, next.setOpeningServersConfirmed)
            val expectedServer = if (next.servingTeam == Team.US) {
                next.nextServerForUs
            } else {
                next.nextServerForOpponent
            }
            assertEquals(context, expectedServer, next.servingPlayer)
            if (next.ourGames == 0 && next.opponentGames == 0 && next.phase == MatchPhase.NORMAL_GAME) {
                assertEquals(context, 0, next.opponentPoints)
                assertEquals(context, 0, next.ourPoints)
            }
        }
        if (previous.phase == MatchPhase.TIE_BREAK && completedSetsDelta == 1) {
            val firstServingTeam = requireNotNull(previous.tieBreakFirstServingTeam) {
                "$context: tie-break must remember its first serving team"
            }
            if (next.phase != MatchPhase.MATCH_FINISHED) {
                assertEquals(
                    context,
                    ServeCalculator.servingTeamForNextSetAfterTieBreak(firstServingTeam),
                    next.servingTeam
                )
            }
        }
        if (next.phase == MatchPhase.MATCH_FINISHED) {
            assertNotNull(context, next.finishedAtEpochMillis)
        } else {
            assertNull(context, next.finishedAtEpochMillis)
        }
    }

    private fun assertFinishedMatchInvariants(
        state: MatchState,
        configuration: MatchConfiguration,
        seed: Int
    ) {
        val context = "seed=$seed, configuration=$configuration"
        assertEquals(context, MatchPhase.MATCH_FINISHED, state.phase)
        assertNotNull(context, state.finishedAtEpochMillis)
        assertTrue(context, state.setOpeningServersConfirmed)
        assertFalse(context, state.isTieBreak)
        assertTrue(context, state.opponentSets + state.ourSets >= 1)

        when (configuration.matchFormat) {
            MatchFormat.ONE_SET -> {
                assertEquals(context, 1, state.opponentSets + state.ourSets)
                assertEquals(context, 1, maxOf(state.opponentSets, state.ourSets))
            }
            MatchFormat.BEST_OF_THREE,
            MatchFormat.TWO_SETS_AND_MATCH_TIE_BREAK -> {
                assertEquals(context, 2, maxOf(state.opponentSets, state.ourSets))
            }
        }

        val decidedByMatchTieBreak =
            state.opponentMatchTieBreakPoints + state.ourMatchTieBreakPoints > 0
        if (!decidedByMatchTieBreak) {
            assertEquals(
                context,
                state.opponentSets,
                state.completedSets.count { it.opponentGames > it.ourGames }
            )
            assertEquals(
                context,
                state.ourSets,
                state.completedSets.count { it.ourGames > it.opponentGames }
            )
        }

        assertEquals(
            context,
            state,
            PadelScoreEngine.awardPoint(state, Team.US)
        )
        assertEquals(
            context,
            state,
            PadelScoreEngine.awardPoint(state, Team.OPPONENT)
        )
    }

    private companion object {
        private const val SEEDS_PER_SCENARIO = 12
        private const val MAX_POINTS = 10_000
        private const val REPLAY_SAMPLES = 8
    }
}
