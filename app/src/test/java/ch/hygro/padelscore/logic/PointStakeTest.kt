package ch.hygro.padelscore.logic

import ch.hygro.padelscore.model.MatchConfiguration
import ch.hygro.padelscore.model.MatchFormat
import ch.hygro.padelscore.model.MatchPhase
import ch.hygro.padelscore.model.MatchState
import ch.hygro.padelscore.model.PlayerSlot
import ch.hygro.padelscore.model.PointStake
import ch.hygro.padelscore.model.ScoringMode
import ch.hygro.padelscore.model.Team
import org.junit.Assert.assertEquals
import org.junit.Test

class PointStakeTest {

    @Test
    fun regularGamePoint_atFortyThirty() {
        val state = MatchState(ourPoints = 3, opponentPoints = 2)

        assertEquals(PointStake.GAME_POINT, PadelScoreEngine.pointStake(state))
    }

    @Test
    fun regularGamePoint_forOpponentAtThirtyForty() {
        val state = MatchState(ourPoints = 2, opponentPoints = 3)

        assertEquals(PointStake.GAME_POINT, PadelScoreEngine.pointStake(state))
    }

    @Test
    fun noGamePoint_atThirtyAll() {
        val state = MatchState(ourPoints = 2, opponentPoints = 2)

        assertEquals(PointStake.NONE, PadelScoreEngine.pointStake(state))
    }

    @Test
    fun classicDeuce_isNoGamePoint_untilAdvantage() {
        val deuce = MatchState(
            ourPoints = 3,
            opponentPoints = 3,
            configuration = MatchConfiguration(scoringMode = ScoringMode.CLASSIC_ADVANTAGE)
        )
        assertEquals(PointStake.NONE, PadelScoreEngine.pointStake(deuce))

        assertEquals(
            PointStake.GAME_POINT,
            PadelScoreEngine.pointStake(deuce.copy(advantageTeam = Team.US))
        )
        assertEquals(
            PointStake.GAME_POINT,
            PadelScoreEngine.pointStake(deuce.copy(advantageTeam = Team.OPPONENT))
        )
    }

    @Test
    fun goldenPointAtDeuce_isGamePointBeforeCourtSelection() {
        val state = MatchState(
            ourPoints = 3,
            opponentPoints = 3,
            configuration = MatchConfiguration(scoringMode = ScoringMode.GOLDEN_POINT),
            isGoldenPointActive = true
        )

        assertEquals(PointStake.GAME_POINT, PadelScoreEngine.pointStake(state))
    }

    @Test
    fun starPointAtDeuce_isGamePointBeforeCourtSelection() {
        val state = MatchState(
            ourPoints = 3,
            opponentPoints = 3,
            configuration = MatchConfiguration(scoringMode = ScoringMode.STAR_POINT),
            deuceReturnCount = 2,
            isStarPointActive = true
        )

        assertEquals(PointStake.GAME_POINT, PadelScoreEngine.pointStake(state))
    }

    @Test
    fun gamePointThatWinsSet_isSetPoint() {
        val state = MatchState(
            ourPoints = 3,
            opponentPoints = 2,
            ourGames = 5,
            opponentGames = 4,
            configuration = MatchConfiguration(matchFormat = MatchFormat.BEST_OF_THREE)
        )

        assertEquals(PointStake.SET_POINT, PadelScoreEngine.pointStake(state))
    }

    @Test
    fun gamePointThatWinsDecider_isMatchPoint() {
        val state = MatchState(
            ourPoints = 3,
            opponentPoints = 2,
            ourGames = 5,
            opponentGames = 4,
            ourSets = 1,
            configuration = MatchConfiguration(matchFormat = MatchFormat.BEST_OF_THREE)
        )

        assertEquals(PointStake.MATCH_POINT, PadelScoreEngine.pointStake(state))
    }

    @Test
    fun gameAtFiveAll_isOnlyGamePoint() {
        val state = MatchState(
            ourPoints = 3,
            opponentPoints = 2,
            ourGames = 5,
            opponentGames = 5
        )

        assertEquals(PointStake.GAME_POINT, PadelScoreEngine.pointStake(state))
    }

    @Test
    fun shortSet_gamePointAtThreeTwo_isSetPoint() {
        val state = MatchState(
            ourPoints = 3,
            opponentPoints = 2,
            ourGames = 3,
            opponentGames = 2,
            configuration = MatchConfiguration.shortSet()
        )

        assertEquals(PointStake.SET_POINT, PadelScoreEngine.pointStake(state))
    }

    @Test
    fun tieBreak_setPointAtSixFive() {
        val state = MatchState(
            ourGames = 6,
            opponentGames = 6,
            ourTieBreakPoints = 6,
            opponentTieBreakPoints = 5,
            isTieBreak = true,
            phase = MatchPhase.TIE_BREAK
        )

        assertEquals(PointStake.SET_POINT, PadelScoreEngine.pointStake(state))
    }

    @Test
    fun tieBreakAtSixAll_hasNoSetPoint() {
        val state = MatchState(
            ourGames = 6,
            opponentGames = 6,
            ourTieBreakPoints = 6,
            opponentTieBreakPoints = 6,
            isTieBreak = true,
            phase = MatchPhase.TIE_BREAK
        )

        assertEquals(PointStake.NONE, PadelScoreEngine.pointStake(state))
    }

    @Test
    fun decidingSetTieBreak_setPointIsMatchPoint() {
        val state = MatchState(
            ourGames = 6,
            opponentGames = 6,
            ourSets = 1,
            ourTieBreakPoints = 6,
            opponentTieBreakPoints = 5,
            isTieBreak = true,
            phase = MatchPhase.TIE_BREAK,
            configuration = MatchConfiguration(matchFormat = MatchFormat.BEST_OF_THREE)
        )

        assertEquals(PointStake.MATCH_POINT, PadelScoreEngine.pointStake(state))
    }

    @Test
    fun twoSetsAndMatchTieBreak_firstSetPointIsOnlySetPoint() {
        val state = MatchState(
            ourPoints = 3,
            opponentPoints = 2,
            ourGames = 5,
            opponentGames = 4,
            configuration = MatchConfiguration(
                matchFormat = MatchFormat.TWO_SETS_AND_MATCH_TIE_BREAK
            )
        )

        assertEquals(PointStake.SET_POINT, PadelScoreEngine.pointStake(state))
    }

    @Test
    fun matchTieBreak_nineEight_isMatchPoint() {
        val state = MatchState(
            ourSets = 1,
            opponentSets = 1,
            ourMatchTieBreakPoints = 9,
            opponentMatchTieBreakPoints = 8,
            phase = MatchPhase.MATCH_TIE_BREAK,
            configuration = MatchConfiguration(
                matchFormat = MatchFormat.TWO_SETS_AND_MATCH_TIE_BREAK
            )
        )

        assertEquals(PointStake.MATCH_POINT, PadelScoreEngine.pointStake(state))
    }

    @Test
    fun matchTieBreak_nineAll_hasNoMatchPoint() {
        val state = MatchState(
            ourSets = 1,
            opponentSets = 1,
            ourMatchTieBreakPoints = 9,
            opponentMatchTieBreakPoints = 9,
            phase = MatchPhase.MATCH_TIE_BREAK,
            configuration = MatchConfiguration(
                matchFormat = MatchFormat.TWO_SETS_AND_MATCH_TIE_BREAK
            )
        )

        assertEquals(PointStake.NONE, PadelScoreEngine.pointStake(state))
    }

    @Test
    fun finishedMatchAndLegacyPendingStateHaveNoStake() {
        val finished = MatchState(
            ourPoints = 3,
            ourGames = 5,
            ourSets = 1,
            configuration = MatchConfiguration(matchFormat = MatchFormat.ONE_SET)
        )
        val finishedState = PadelScoreEngine.awardPoint(finished, Team.US)
        assertEquals(MatchPhase.MATCH_FINISHED, finishedState.phase)
        assertEquals(PointStake.NONE, PadelScoreEngine.pointStake(finishedState))

        val pending = MatchState(ourPoints = 3).copy(setOpeningServersConfirmed = false)
        assertEquals(PointStake.NONE, PadelScoreEngine.pointStake(pending))
    }

    @Test
    fun normalSetEnd_continuesServerRotationWithoutConfirmation() {
        val state = MatchState(
            ourPoints = 3,
            opponentPoints = 2,
            ourGames = 5,
            opponentGames = 4,
            servingTeam = Team.US,
            servingPlayer = PlayerSlot.US_1,
            nextServerForUs = PlayerSlot.US_1,
            nextServerForOpponent = PlayerSlot.OPPONENT_1,
            configuration = MatchConfiguration(matchFormat = MatchFormat.BEST_OF_THREE)
        )

        val result = PadelScoreEngine.awardPoint(state, Team.US)

        assertEquals(1, result.ourSets)
        assertEquals(MatchPhase.NORMAL_GAME, result.phase)
        assertEquals(Team.OPPONENT, result.servingTeam)
        assertEquals(PlayerSlot.OPPONENT_1, result.servingPlayer)
        assertEquals(PlayerSlot.US_2, result.nextServerForUs)
        assertEquals(PlayerSlot.OPPONENT_1, result.nextServerForOpponent)
    }

    @Test
    fun matchTieBreakStart_setsRotationAndFirstTieBreakServer() {
        val state = MatchState(
            ourPoints = 3,
            opponentPoints = 2,
            ourGames = 5,
            opponentGames = 4,
            ourSets = 0,
            opponentSets = 1,
            servingTeam = Team.US,
            servingPlayer = PlayerSlot.US_2,
            nextServerForUs = PlayerSlot.US_2,
            nextServerForOpponent = PlayerSlot.OPPONENT_2,
            configuration = MatchConfiguration(
                matchFormat = MatchFormat.TWO_SETS_AND_MATCH_TIE_BREAK
            )
        )

        val result = PadelScoreEngine.awardPoint(state, Team.US)

        assertEquals(MatchPhase.MATCH_TIE_BREAK, result.phase)
        assertEquals(Team.OPPONENT, result.servingTeam)
        assertEquals(PlayerSlot.OPPONENT_2, result.servingPlayer)
        assertEquals(Team.OPPONENT, result.tieBreakFirstServingTeam)
        assertEquals(PlayerSlot.OPPONENT_2, result.tieBreakFirstServingPlayer)
        assertEquals(PlayerSlot.US_1, result.nextServerForUs)
    }
}
