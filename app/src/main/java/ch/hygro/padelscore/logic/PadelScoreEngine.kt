package ch.hygro.padelscore.logic

import ch.hygro.padelscore.model.GamePoint
import ch.hygro.padelscore.model.MatchFormat
import ch.hygro.padelscore.model.MatchPhase
import ch.hygro.padelscore.model.MatchState
import ch.hygro.padelscore.model.PlayerSlot
import ch.hygro.padelscore.model.PointStake
import ch.hygro.padelscore.model.ScoringMode
import ch.hygro.padelscore.model.SetResult
import ch.hygro.padelscore.model.Team

/**
 * Pure state machine for padel match scoring.
 *
 * Advances a [MatchState] by one point via [awardPoint], handling regular games
 * ([ScoringMode.CLASSIC_ADVANTAGE], [ScoringMode.GOLDEN_POINT], and [ScoringMode.STAR_POINT]),
 * set tie-breaks, match tie-breaks, server rotation, and point-by-point history recording.
 */
object PadelScoreEngine {

    fun awardPoint(state: MatchState, team: Team): MatchState {
        if (isMatchFinished(state) || !state.setOpeningServersConfirmed) return state
        if (
            (state.isGoldenPointActive || state.isStarPointActive) &&
            state.selectedDecidingPointCourt == null
        ) return state
        val next = awardPointInternal(state, team)
        val setNumber = state.completedSets.size + 1
        val gameNumber = state.totalGamesPlayed + 1
        val last = state.pointHistory.lastOrNull()?.takeIf {
            it.setNumber == setNumber && it.gameNumber == gameNumber
        }
        val gameEnded = next.totalGamesPlayed > state.totalGamesPlayed ||
            next.completedSets.size > state.completedSets.size ||
            (!isMatchFinished(state) && isMatchFinished(next))
        val numeric = state.isTieBreak || state.phase == MatchPhase.MATCH_TIE_BREAK
        fun score(forTeam: Team): String {
            if (state.phase == MatchPhase.MATCH_TIE_BREAK) {
                val before = if (forTeam == Team.US) state.ourMatchTieBreakPoints
                    else state.opponentMatchTieBreakPoints
                return (before + if (team == forTeam) 1 else 0).toString()
            }
            if (state.isTieBreak) {
                val before = if (forTeam == Team.US) state.ourTieBreakPoints
                    else state.opponentTieBreakPoints
                return (before + if (team == forTeam) 1 else 0).toString()
            }
            if (gameEnded) return if (team == forTeam) "GAME" else "-"
            if (next.advantageTeam == forTeam) return "AD"
            return when (if (forTeam == Team.US) next.ourPoints else next.opponentPoints) {
                0 -> "0"
                1 -> "15"
                2 -> "30"
                else -> "40"
            }
        }
        val point = GamePoint(
            number = next.totalPointsPlayed,
            setNumber = setNumber,
            gameNumber = gameNumber,
            scoringTeam = team,
            ourScore = score(Team.US),
            opponentScore = score(Team.OPPONENT),
            ourRallies = (last?.ourRallies ?: 0) + if (team == Team.US) 1 else 0,
            opponentRallies = (last?.opponentRallies ?: 0) + if (team == Team.OPPONENT) 1 else 0,
            numeric = numeric,
            matchTieBreak = state.phase == MatchPhase.MATCH_TIE_BREAK,
            gameEnded = gameEnded
        )
        return next.copy(pointHistory = state.pointHistory + point)
    }

    private fun awardPointInternal(state: MatchState, team: Team): MatchState {
        if (isMatchFinished(state)) return state

        if (state.phase == MatchPhase.MATCH_TIE_BREAK) {
            return awardMatchTieBreakPoint(state, team)
        }

        if (state.isTieBreak) {
            return awardTieBreakPoint(state, team)
        }

        return when (state.configuration.scoringMode) {
            ScoringMode.CLASSIC_ADVANTAGE -> awardClassicAdvantagePoint(state, team)
            ScoringMode.GOLDEN_POINT -> awardGoldenPoint(state, team)
            ScoringMode.STAR_POINT -> awardStarPoint(state, team)
        }
    }

    fun selectDecidingPointCourt(
        state: MatchState,
        court: ch.hygro.padelscore.model.ServiceCourt
    ): MatchState {
        require(court != ch.hygro.padelscore.model.ServiceCourt.RECEIVER_CHOICE)
        if (!state.isGoldenPointActive && !state.isStarPointActive) return state
        return state.copy(selectedDecidingPointCourt = court)
    }

    fun correctServingPlayer(state: MatchState, player: PlayerSlot): MatchState {
        require(player.team == state.servingTeam)
        return when (player.team) {
            Team.US -> state.copy(
                servingPlayer = player,
                nextServerForUs = player.teammate()
            )
            Team.OPPONENT -> state.copy(
                servingPlayer = player,
                nextServerForOpponent = player.teammate()
            )
        }
    }

    fun configureSetOpeningServers(
        state: MatchState,
        firstServerForUs: PlayerSlot,
        firstServerForOpponent: PlayerSlot
    ): MatchState {
        require(firstServerForUs.team == Team.US)
        require(firstServerForOpponent.team == Team.OPPONENT)
        val servingPlayer = if (state.servingTeam == Team.US) {
            firstServerForUs
        } else {
            firstServerForOpponent
        }
        return state.copy(
            servingPlayer = servingPlayer,
            nextServerForUs = firstServerForUs,
            nextServerForOpponent = firstServerForOpponent,
            tieBreakFirstServingPlayer = if (
                state.phase == MatchPhase.MATCH_TIE_BREAK
            ) servingPlayer else null,
            setOpeningServersConfirmed = true
        )
    }

    fun isMatchFinished(state: MatchState): Boolean {
        return state.phase == MatchPhase.MATCH_FINISHED
    }

    /**
     * Returns the highest stake either team can win with the next point.
     *
     * Used for the in-match Game / Set / Match Point cue. Not affected by the chosen
     * deciding-point court: in Golden/Star Point a game point exists even before the
     * receiver has selected a side.
     */
    fun pointStake(state: MatchState): PointStake {
        if (isMatchFinished(state) || !state.setOpeningServersConfirmed) {
            return PointStake.NONE
        }
        return maxOf(stakeForTeam(state, Team.US), stakeForTeam(state, Team.OPPONENT))
    }

    private fun stakeForTeam(state: MatchState, team: Team): PointStake {
        if (state.phase == MatchPhase.MATCH_TIE_BREAK) {
            return if (nextPointWinsNumericTieBreak(
                    state.opponentMatchTieBreakPoints,
                    state.ourMatchTieBreakPoints,
                    state.configuration.matchTieBreakPointsToWin,
                    team
                )
            ) {
                PointStake.MATCH_POINT
            } else {
                PointStake.NONE
            }
        }

        if (state.isTieBreak) {
            if (!nextPointWinsNumericTieBreak(
                    state.opponentTieBreakPoints,
                    state.ourTieBreakPoints,
                    state.configuration.tieBreakPointsToWin,
                    team
                )
            ) {
                return PointStake.NONE
            }
            val nextOpponentSets = state.opponentSets + if (team == Team.OPPONENT) 1 else 0
            val nextOurSets = state.ourSets + if (team == Team.US) 1 else 0
            return if (
                phaseAfterSet(state.configuration.matchFormat, nextOpponentSets, nextOurSets) ==
                MatchPhase.MATCH_FINISHED
            ) {
                PointStake.MATCH_POINT
            } else {
                PointStake.SET_POINT
            }
        }

        if (!nextPointWinsGame(state, team)) {
            return PointStake.NONE
        }

        val configuration = state.configuration
        val nextOpponentGames = state.opponentGames + if (team == Team.OPPONENT) 1 else 0
        val nextOurGames = state.ourGames + if (team == Team.US) 1 else 0
        if (
            configuration.tieBreakEnabled &&
            nextOpponentGames == configuration.tieBreakAtGames &&
            nextOurGames == configuration.tieBreakAtGames
        ) {
            return PointStake.GAME_POINT
        }

        val winsSet = if (team == Team.US) {
            nextOurGames >= configuration.gamesRequiredToWinSet &&
                nextOurGames - nextOpponentGames >= 2
        } else {
            nextOpponentGames >= configuration.gamesRequiredToWinSet &&
                nextOpponentGames - nextOurGames >= 2
        }
        if (!winsSet) {
            return PointStake.GAME_POINT
        }

        val nextOpponentSets = state.opponentSets + if (team == Team.OPPONENT) 1 else 0
        val nextOurSets = state.ourSets + if (team == Team.US) 1 else 0
        return if (
            phaseAfterSet(configuration.matchFormat, nextOpponentSets, nextOurSets) ==
            MatchPhase.MATCH_FINISHED
        ) {
            PointStake.MATCH_POINT
        } else {
            PointStake.SET_POINT
        }
    }

    private fun nextPointWinsGame(state: MatchState, team: Team): Boolean {
        if (state.isGoldenPointActive || state.isStarPointActive) {
            return true
        }
        if (state.advantageTeam != null) {
            return state.advantageTeam == team
        }
        return if (team == Team.US) {
            state.ourPoints == 3 && state.opponentPoints < 3
        } else {
            state.opponentPoints == 3 && state.ourPoints < 3
        }
    }

    private fun nextPointWinsNumericTieBreak(
        opponentPoints: Int,
        ourPoints: Int,
        target: Int,
        team: Team
    ): Boolean {
        val nextOpponentPoints = opponentPoints + if (team == Team.OPPONENT) 1 else 0
        val nextOurPoints = ourPoints + if (team == Team.US) 1 else 0
        return numericTieBreakWinner(nextOpponentPoints, nextOurPoints, target) == team
    }

    private fun awardClassicAdvantagePoint(state: MatchState, team: Team): MatchState {
        val countedState = state.copy(
            totalPointsPlayed = state.totalPointsPlayed + 1,
            pointsInCurrentGame = state.pointsInCurrentGame + 1
        )
        val isDeuce = state.opponentPoints == 3 && state.ourPoints == 3

        if (isDeuce) {
            return when (state.advantageTeam) {
                null -> countedState.copy(
                    advantageTeam = team,
                    isGoldenPointActive = false,
                    isStarPointActive = false
                )
                team -> awardGame(countedState, team)
                else -> countedState.copy(
                    advantageTeam = null,
                    isGoldenPointActive = false,
                    isStarPointActive = false
                )
            }
        }

        return awardRegularPointBeforeDeuce(countedState, state, team)
    }

    private fun awardGoldenPoint(state: MatchState, team: Team): MatchState {
        val countedState = state.copy(
            totalPointsPlayed = state.totalPointsPlayed + 1,
            pointsInCurrentGame = state.pointsInCurrentGame + 1
        )
        val isGoldenPoint = state.opponentPoints == 3 && state.ourPoints == 3

        if (isGoldenPoint) return awardGame(countedState, team)

        val newOpponentPoints = state.opponentPoints + if (team == Team.OPPONENT) 1 else 0
        val newOurPoints = state.ourPoints + if (team == Team.US) 1 else 0

        val winner = regularGameWinner(newOpponentPoints, newOurPoints)
        if (winner != null) return awardGame(countedState, winner)

        return countedState.copy(
            opponentPoints = newOpponentPoints,
            ourPoints = newOurPoints,
            advantageTeam = null,
            isGoldenPointActive = newOpponentPoints == 3 && newOurPoints == 3,
            isStarPointActive = false
        )
    }

    /**
     * Star Point (FIP hybrid deuce rule): the first two deuces are played with advantage;
     * once a game returns to deuce a second time ([MatchState.deuceReturnCount] >= 2),
     * the next point is a Sudden Death "Star Point".
     */
    private fun awardStarPoint(state: MatchState, team: Team): MatchState {
        val countedState = state.copy(
            totalPointsPlayed = state.totalPointsPlayed + 1,
            pointsInCurrentGame = state.pointsInCurrentGame + 1
        )
        val isDeuce = state.opponentPoints == 3 && state.ourPoints == 3

        if (isDeuce) {
            if (state.isStarPointActive || state.deuceReturnCount >= 2) {
                return awardGame(countedState, team)
            }

            return when (state.advantageTeam) {
                null -> countedState.copy(
                    advantageTeam = team,
                    isGoldenPointActive = false,
                    isStarPointActive = false
                )
                team -> awardGame(countedState, team)
                else -> {
                    val returns = state.deuceReturnCount + 1
                    countedState.copy(
                        advantageTeam = null,
                        deuceReturnCount = returns,
                        isGoldenPointActive = false,
                        isStarPointActive = returns >= 2
                    )
                }
            }
        }

        return awardRegularPointBeforeDeuce(countedState, state, team)
    }

    private fun awardRegularPointBeforeDeuce(
        countedState: MatchState,
        originalState: MatchState,
        team: Team
    ): MatchState {
        val newOpponentPoints = originalState.opponentPoints +
                if (team == Team.OPPONENT) 1 else 0
        val newOurPoints = originalState.ourPoints +
                if (team == Team.US) 1 else 0

        val winner = regularGameWinner(newOpponentPoints, newOurPoints)
        if (winner != null) return awardGame(countedState, winner)

        return countedState.copy(
            opponentPoints = newOpponentPoints.coerceAtMost(3),
            ourPoints = newOurPoints.coerceAtMost(3),
            advantageTeam = null,
            isGoldenPointActive = false,
            isStarPointActive = false
        )
    }

    private fun regularGameWinner(opponentPoints: Int, ourPoints: Int): Team? {
        return when {
            opponentPoints >= 4 && opponentPoints - ourPoints >= 2 -> Team.OPPONENT
            ourPoints >= 4 && ourPoints - opponentPoints >= 2 -> Team.US
            else -> null
        }
    }

    private fun nextServerForTeam(state: MatchState, team: Team): PlayerSlot {
        return when (team) {
            Team.US -> state.nextServerForUs
            Team.OPPONENT -> state.nextServerForOpponent
        }
    }

    private fun advanceServerForTeam(state: MatchState, team: Team): MatchState {
        return when (team) {
            Team.US -> state.copy(
                nextServerForUs = state.servingPlayer.teammate()
            )
            Team.OPPONENT -> state.copy(
                nextServerForOpponent = state.servingPlayer.teammate()
            )
        }
    }

    private fun awardGame(state: MatchState, winner: Team): MatchState {
        val opponentGames = state.opponentGames + if (winner == Team.OPPONENT) 1 else 0
        val ourGames = state.ourGames + if (winner == Team.US) 1 else 0
        val currentServingTeam = state.servingTeam
        val nextServer = currentServingTeam.other()
        val advancedState = advanceServerForTeam(state, currentServingTeam)
        val nextServingPlayer = nextServerForTeam(advancedState, nextServer)
        val totalGames = state.totalGamesPlayed + 1
        val configuration = state.configuration

        if (
            configuration.tieBreakEnabled &&
            opponentGames == configuration.tieBreakAtGames &&
            ourGames == configuration.tieBreakAtGames
        ) {
            return state.copy(
                opponentPoints = 0,
                ourPoints = 0,
                opponentGames = opponentGames,
                ourGames = ourGames,
                isTieBreak = true,
                opponentTieBreakPoints = 0,
                ourTieBreakPoints = 0,
                phase = MatchPhase.TIE_BREAK,
                advantageTeam = null,
                deuceReturnCount = 0,
                isGoldenPointActive = false,
                isStarPointActive = false,
                servingTeam = nextServer,
                servingPlayer = nextServingPlayer,
                nextServerForUs = advancedState.nextServerForUs,
                nextServerForOpponent = advancedState.nextServerForOpponent,
                tieBreakFirstServingTeam = nextServer,
                tieBreakFirstServingPlayer = nextServingPlayer,
                selectedDecidingPointCourt = null,
                totalGamesPlayed = totalGames,
                pointsInCurrentGame = 0
            )
        }

        val opponentWonSet =
            opponentGames >= configuration.gamesRequiredToWinSet &&
                    opponentGames - ourGames >= 2
        val weWonSet =
            ourGames >= configuration.gamesRequiredToWinSet &&
                    ourGames - opponentGames >= 2

        if (opponentWonSet || weWonSet) {
            return concludeSet(
                state = state,
                winner = if (opponentWonSet) Team.OPPONENT else Team.US,
                result = SetResult(opponentGames, ourGames),
                nextServingTeam = nextServer,
                nextServerForUs = advancedState.nextServerForUs,
                nextServerForOpponent = advancedState.nextServerForOpponent,
                totalGamesPlayed = totalGames
            )
        }

        return state.copy(
            opponentPoints = 0,
            ourPoints = 0,
            opponentGames = opponentGames,
            ourGames = ourGames,
            phase = MatchPhase.NORMAL_GAME,
            advantageTeam = null,
            deuceReturnCount = 0,
            isGoldenPointActive = false,
            isStarPointActive = false,
            servingTeam = nextServer,
            servingPlayer = nextServingPlayer,
            nextServerForUs = advancedState.nextServerForUs,
            nextServerForOpponent = advancedState.nextServerForOpponent,
            tieBreakFirstServingTeam = null,
            tieBreakFirstServingPlayer = null,
            selectedDecidingPointCourt = null,
            totalGamesPlayed = totalGames,
            pointsInCurrentGame = 0
        )
    }

    private fun awardTieBreakPoint(state: MatchState, team: Team): MatchState {
        val opponentPoints = state.opponentTieBreakPoints +
                if (team == Team.OPPONENT) 1 else 0
        val ourPoints = state.ourTieBreakPoints + if (team == Team.US) 1 else 0
        val target = state.configuration.tieBreakPointsToWin
        val winner = numericTieBreakWinner(opponentPoints, ourPoints, target)
        val totalPoints = state.totalPointsPlayed + 1

        if (winner == null) {
            val firstPlayer = state.tieBreakFirstServingPlayer ?: state.servingPlayer
            val pointsPlayed = opponentPoints + ourPoints
            val nextPlayer = ServeCalculator.servingPlayerForNextTieBreakPoint(
                firstServingPlayer = firstPlayer,
                firstServerForUs = if (firstPlayer.team == Team.US) {
                    firstPlayer
                } else {
                    state.nextServerForUs
                },
                firstServerForOpponent = if (firstPlayer.team == Team.OPPONENT) {
                    firstPlayer
                } else {
                    state.nextServerForOpponent
                },
                pointsPlayed = pointsPlayed
            )

            return state.copy(
                opponentTieBreakPoints = opponentPoints,
                ourTieBreakPoints = ourPoints,
                servingTeam = nextPlayer.team,
                servingPlayer = nextPlayer,
                tieBreakFirstServingTeam = firstPlayer.team,
                tieBreakFirstServingPlayer = firstPlayer,
                totalPointsPlayed = totalPoints,
                pointsInCurrentGame = state.pointsInCurrentGame + 1
            )
        }

        val result = SetResult(
            opponentGames = if (winner == Team.OPPONENT) {
                state.configuration.tieBreakAtGames + 1
            } else {
                state.configuration.tieBreakAtGames
            },
            ourGames = if (winner == Team.US) {
                state.configuration.tieBreakAtGames + 1
            } else {
                state.configuration.tieBreakAtGames
            },
            wasTieBreak = true,
            opponentTieBreakPoints = opponentPoints,
            ourTieBreakPoints = ourPoints
        )

        val firstServingTeam = state.tieBreakFirstServingTeam ?: state.servingTeam
        val firstServingPlayer = state.tieBreakFirstServingPlayer ?: state.servingPlayer
        // The pair that began serving the tie-break alternates its server for its next
        // service game, so advance only that pair. The other pair keeps the next server
        // it had before the tie-break; it starts the following set.
        val nextServerForUs = if (firstServingTeam == Team.US) {
            firstServingPlayer.teammate()
        } else {
            state.nextServerForUs
        }
        val nextServerForOpponent = if (firstServingTeam == Team.OPPONENT) {
            firstServingPlayer.teammate()
        } else {
            state.nextServerForOpponent
        }

        return concludeSet(
            state = state.copy(totalPointsPlayed = totalPoints),
            winner = winner,
            result = result,
            nextServingTeam = ServeCalculator.servingTeamForNextSetAfterTieBreak(firstServingTeam),
            nextServerForUs = nextServerForUs,
            nextServerForOpponent = nextServerForOpponent,
            totalGamesPlayed = state.totalGamesPlayed + 1
        )
    }

    private fun concludeSet(
        state: MatchState,
        winner: Team,
        result: SetResult,
        nextServingTeam: Team,
        nextServerForUs: PlayerSlot,
        nextServerForOpponent: PlayerSlot,
        totalGamesPlayed: Int
    ): MatchState {
        val opponentSets = state.opponentSets + if (winner == Team.OPPONENT) 1 else 0
        val ourSets = state.ourSets + if (winner == Team.US) 1 else 0
        val nextPhase = phaseAfterSet(state.configuration.matchFormat, opponentSets, ourSets)
        val finished = nextPhase == MatchPhase.MATCH_FINISHED
        val nextServingPlayer = if (nextServingTeam == Team.US) {
            nextServerForUs
        } else {
            nextServerForOpponent
        }

        // Continue the server rotation automatically. The long-press server correction
        // stays available if the teams choose a different first server for a new set.
        return state.copy(
            opponentPoints = 0,
            ourPoints = 0,
            opponentGames = 0,
            ourGames = 0,
            opponentSets = opponentSets,
            ourSets = ourSets,
            isTieBreak = false,
            opponentTieBreakPoints = 0,
            ourTieBreakPoints = 0,
            opponentMatchTieBreakPoints = 0,
            ourMatchTieBreakPoints = 0,
            phase = nextPhase,
            advantageTeam = null,
            deuceReturnCount = 0,
            isGoldenPointActive = false,
            isStarPointActive = false,
            servingTeam = nextServingTeam,
            servingPlayer = nextServingPlayer,
            nextServerForUs = nextServerForUs,
            nextServerForOpponent = nextServerForOpponent,
            tieBreakFirstServingTeam = if (nextPhase == MatchPhase.MATCH_TIE_BREAK) {
                nextServingTeam
            } else {
                null
            },
            tieBreakFirstServingPlayer = if (nextPhase == MatchPhase.MATCH_TIE_BREAK) {
                nextServingPlayer
            } else {
                null
            },
            setOpeningServersConfirmed = true,
            selectedDecidingPointCourt = null,
            completedSets = state.completedSets + result,
            totalGamesPlayed = totalGamesPlayed,
            pointsInCurrentGame = 0,
            finishedAtEpochMillis = if (finished) System.currentTimeMillis() else null
        )
    }

    private fun phaseAfterSet(
        format: MatchFormat,
        opponentSets: Int,
        ourSets: Int
    ): MatchPhase {
        return when (format) {
            MatchFormat.ONE_SET -> MatchPhase.MATCH_FINISHED
            MatchFormat.BEST_OF_THREE -> {
                if (opponentSets >= 2 || ourSets >= 2) {
                    MatchPhase.MATCH_FINISHED
                } else {
                    MatchPhase.NORMAL_GAME
                }
            }
            MatchFormat.TWO_SETS_AND_MATCH_TIE_BREAK -> when {
                opponentSets >= 2 || ourSets >= 2 -> MatchPhase.MATCH_FINISHED
                opponentSets == 1 && ourSets == 1 -> MatchPhase.MATCH_TIE_BREAK
                else -> MatchPhase.NORMAL_GAME
            }
        }
    }

    private fun awardMatchTieBreakPoint(state: MatchState, team: Team): MatchState {
        val opponentPoints = state.opponentMatchTieBreakPoints +
                if (team == Team.OPPONENT) 1 else 0
        val ourPoints = state.ourMatchTieBreakPoints + if (team == Team.US) 1 else 0
        val target = state.configuration.matchTieBreakPointsToWin
        val winner = numericTieBreakWinner(opponentPoints, ourPoints, target)
        val totalPoints = state.totalPointsPlayed + 1

        if (winner == null) {
            val firstPlayer = state.tieBreakFirstServingPlayer ?: state.servingPlayer
            val pointsPlayed = opponentPoints + ourPoints
            val nextPlayer = ServeCalculator.servingPlayerForNextTieBreakPoint(
                firstServingPlayer = firstPlayer,
                firstServerForUs = if (firstPlayer.team == Team.US) {
                    firstPlayer
                } else {
                    state.nextServerForUs
                },
                firstServerForOpponent = if (firstPlayer.team == Team.OPPONENT) {
                    firstPlayer
                } else {
                    state.nextServerForOpponent
                },
                pointsPlayed = pointsPlayed
            )

            return state.copy(
                opponentMatchTieBreakPoints = opponentPoints,
                ourMatchTieBreakPoints = ourPoints,
                servingTeam = nextPlayer.team,
                servingPlayer = nextPlayer,
                tieBreakFirstServingTeam = firstPlayer.team,
                tieBreakFirstServingPlayer = firstPlayer,
                totalPointsPlayed = totalPoints,
                pointsInCurrentGame = state.pointsInCurrentGame + 1
            )
        }

        return state.copy(
            opponentSets = state.opponentSets + if (winner == Team.OPPONENT) 1 else 0,
            ourSets = state.ourSets + if (winner == Team.US) 1 else 0,
            opponentMatchTieBreakPoints = opponentPoints,
            ourMatchTieBreakPoints = ourPoints,
            phase = MatchPhase.MATCH_FINISHED,
            totalPointsPlayed = totalPoints,
            pointsInCurrentGame = 0,
            finishedAtEpochMillis = System.currentTimeMillis()
        )
    }

    private fun numericTieBreakWinner(
        opponentPoints: Int,
        ourPoints: Int,
        target: Int
    ): Team? {
        return when {
            opponentPoints >= target && opponentPoints - ourPoints >= 2 -> Team.OPPONENT
            ourPoints >= target && ourPoints - opponentPoints >= 2 -> Team.US
            else -> null
        }
    }
}
