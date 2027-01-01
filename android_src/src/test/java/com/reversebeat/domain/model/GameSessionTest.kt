package com.reversebeat.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameSessionTest {

    private val teamA = team(1, "A")
    private val teamB = team(2, "B")
    private val players = listOf(
        Player("a1", "A player 1"),
        Player("a2", "A player 2"),
        Player("b1", "B player 1"),
        Player("b2", "B player 2"),
    )

    @Test
    fun rolesAlternateByThatTeamsCompletedTurns() {
        val firstTurn = sessionWithRounds()
        assertEquals("a1", firstTurn.imitatorFor(teamA)?.id)
        assertEquals("a2", firstTurn.guesserFor(teamA)?.id)

        val secondTurn = sessionWithRounds(completedTurns = mapOf(1 to 1))
        assertEquals("a2", secondTurn.imitatorFor(teamA)?.id)
        assertEquals("a1", secondTurn.guesserFor(teamA)?.id)

        val thirdTurn = sessionWithRounds(completedTurns = mapOf(1 to 2))
        assertEquals("a1", thirdTurn.imitatorFor(teamA)?.id)
        assertEquals("a2", thirdTurn.guesserFor(teamA)?.id)
    }

    @Test
    fun anotherTeamsTurnsDoNotChangeThisTeamsRoles() {
        val session = sessionWithRounds(completedTurns = mapOf(2 to 3))

        assertEquals("a1", session.imitatorFor(teamA)?.id)
        assertEquals("a2", session.guesserFor(teamA)?.id)
        assertEquals("b2", session.imitatorFor(teamB)?.id)
        assertEquals("b1", session.guesserFor(teamB)?.id)
    }

    @Test
    fun incompleteTurnsDoNotAdvanceRoleRotation() {
        val session = sessionWithRounds(
            completedTurns = mapOf(1 to 1),
            incompleteTurns = mapOf(1 to 1),
        )

        assertEquals("a2", session.imitatorFor(teamA)?.id)
        assertEquals("a1", session.guesserFor(teamA)?.id)
    }

    @Test
    fun completedRoundHistoryUsesThePlayersWhoHeldEachRole() {
        val first = round(teamA, 1, completed = true)
        val second = round(teamA, 2, completed = true)
        val session = sessionWithRounds(completedTurns = mapOf(1 to 2))

        assertEquals("a1", session.imitatorFor(first)?.id)
        assertEquals("a2", session.guesserFor(first)?.id)
        assertEquals("a2", session.imitatorFor(second)?.id)
        assertEquals("a1", session.guesserFor(second)?.id)
    }

    @Test
    fun equalTopScoresAreReportedAsTiedLeaders() {
        val session = GameSession(
            id = "tie",
            players = players,
            teams = listOf(teamA, teamB),
            rounds = listOf(
                round(teamA, 1, completed = true).copy(
                    scoreBreakdown = RoundScoreBreakdown(titleCorrect = true, artistCorrect = true),
                ),
                round(teamB, 2, completed = true).copy(
                    scoreBreakdown = RoundScoreBreakdown(titleCorrect = true, artistCorrect = true),
                ),
            ),
        )

        assertEquals(listOf(teamA.id, teamB.id), session.leadingTeams().map { it.first.id })
    }

    @Test
    fun finalStandingsIgnoreIncompleteScoresAndUseCompetitionRanksForTies() {
        val teamC = team(3, "C")
        val session = GameSession(
            id = "standings",
            players = players,
            teams = listOf(teamA, teamB, teamC),
            totalRoundsPerTeam = 2,
            rounds = listOf(
                round(teamA, 1, completed = true).copy(
                    scoreBreakdown = RoundScoreBreakdown(
                        titleCorrect = true,
                        excerptPerformanceCorrect = true,
                    ),
                ),
                round(teamB, 2, completed = true).copy(
                    scoreBreakdown = RoundScoreBreakdown(
                        titleCorrect = true,
                        excerptPerformanceCorrect = true,
                    ),
                ),
                round(teamC, 3, completed = true).copy(
                    scoreBreakdown = RoundScoreBreakdown(artistCorrect = true),
                ),
                round(teamA, 4, completed = true),
                round(teamA, 5, completed = false).copy(
                    scoreBreakdown = RoundScoreBreakdown(
                        artistCorrect = true,
                        titleCorrect = true,
                        excerptPerformanceCorrect = true,
                    ),
                ),
            ),
            isEarlyTermination = true,
        )

        val standings = session.teamStandings()

        assertEquals(listOf(1, 1, 3), standings.map { it.rank })
        assertEquals(listOf(3, 3, 1), standings.map { it.score })
        assertEquals(listOf(2, 1, 1), standings.map { it.completedTurns })
        assertEquals(listOf(1, 1, 0), standings.map { it.titlePoints })
        assertEquals(listOf(0, 0, 1), standings.map { it.artistPoints })
        assertEquals(listOf(2, 2, 0), standings.map { it.excerptPerformancePoints })
        assertEquals(1.5, standings[0].averagePointsPerCompletedTurn!!, 0.0)
        assertEquals(3.0, standings[1].averagePointsPerCompletedTurn!!, 0.0)
        assertEquals(listOf(teamA.id, teamB.id), session.leadingTeams().map { it.first.id })
        assertTrue(session.isEarlyTermination)
        assertFalse(session.isGameOver)
        assertEquals(4, session.resultStatistics.completedTurns)
        assertEquals(6, session.resultStatistics.plannedTurns)
        assertEquals(1, session.resultStatistics.incompleteTurns)
        assertEquals(1, session.resultStatistics.completedCycles)
        assertEquals(2, session.resultStatistics.plannedCycles)
        assertEquals(2, session.resultStatistics.titlePoints)
        assertEquals(1, session.resultStatistics.artistPoints)
        assertEquals(4, session.resultStatistics.excerptPerformancePoints)
        assertEquals(7, session.resultStatistics.totalPoints)
        assertEquals(standings.sumOf { it.score }, session.resultStatistics.totalPoints)
        assertEquals(
            standings.first().score,
            standings.first().titlePoints +
                standings.first().artistPoints +
                standings.first().excerptPerformancePoints,
        )
    }

    @Test
    fun playerRoleStatisticsOnlyIncludeCompletedTurns() {
        val session = GameSession(
            id = "player-role-statistics",
            players = players,
            teams = listOf(teamA, teamB),
            rounds = listOf(
                round(teamA, 1, completed = true).copy(judgePlayerId = "b1"),
                round(teamB, 2, completed = true).copy(judgePlayerId = "a1"),
                round(teamA, 3, completed = false).copy(judgePlayerId = "b2"),
            ),
        )

        val roleCounts = session.playerRoleStatistics().associateBy { it.player.id }

        assertEquals(PlayerRoleStatistics(players[0], 1, 0, 1), roleCounts["a1"])
        assertEquals(PlayerRoleStatistics(players[1], 0, 1, 0), roleCounts["a2"])
        assertEquals(PlayerRoleStatistics(players[2], 1, 0, 1), roleCounts["b1"])
        assertEquals(PlayerRoleStatistics(players[3], 0, 1, 0), roleCounts["b2"])
    }

    @Test
    fun noCompletedTurnsDoNotProduceAProvisionalLeader() {
        val session = GameSession(
            id = "no-completed-turns",
            players = players,
            teams = listOf(teamA, teamB),
            rounds = listOf(round(teamA, 1, completed = false)),
            isEarlyTermination = true,
        )

        assertTrue(session.teamStandings().all { it.score == 0 })
        assertTrue(session.teamStandings().all { it.averagePointsPerCompletedTurn == null })
        assertTrue(session.leadingTeams().isEmpty())
    }

    @Test
    fun freshGameSessionPreservesSetupAndClearsAllTurnResults() {
        val independentJudge = Player("judge", "Independent judge")
        val session = GameSession(
            id = "completed-game",
            players = players + independentJudge,
            teams = listOf(teamA.copy(score = 6), teamB.copy(score = 2)),
            judgePlayerId = independentJudge.id,
            currentJudgePlayerId = "b1",
            judgeSelectionMode = JudgeSelectionMode.Random,
            teamAssignmentMode = TeamAssignmentMode.Manual,
            rounds = listOf(round(teamA, 1, completed = true)),
            currentRoundIndex = 1,
            currentTeamIndex = 1,
            totalRoundsPerTeam = 4,
            phase = GamePhase.GameOver,
            isEarlyTermination = true,
        )

        val rematch = session.freshGameSession("rematch", GamePhase.Lobby)

        assertEquals("rematch", rematch.id)
        assertEquals(players + independentJudge, rematch.players)
        assertEquals(listOf(teamA.copy(score = 0), teamB.copy(score = 0)), rematch.teams)
        assertEquals(independentJudge.id, rematch.judgePlayerId)
        assertEquals(null, rematch.currentJudgePlayerId)
        assertEquals(JudgeSelectionMode.Random, rematch.judgeSelectionMode)
        assertEquals(TeamAssignmentMode.Manual, rematch.teamAssignmentMode)
        assertEquals(4, rematch.totalRoundsPerTeam)
        assertTrue(rematch.rounds.isEmpty())
        assertEquals(0, rematch.currentRoundIndex)
        assertEquals(0, rematch.currentTeamIndex)
        assertFalse(rematch.isEarlyTermination)
        assertTrue(rematch.phase is GamePhase.Lobby)
        assertTrue(rematch.isSetupEditable)
        assertEquals(1, session.rounds.size)
        assertEquals(6, session.teams.first().score)
        assertEquals("a1", rematch.imitatorFor(teamA)?.id)
        assertEquals("a2", rematch.guesserFor(teamA)?.id)

        val editableSetup = session.freshGameSession("new-setup", GamePhase.PlayerRegistration)
        assertTrue(editableSetup.phase is GamePhase.PlayerRegistration)
        assertTrue(editableSetup.rounds.isEmpty())
    }

    @Test
    fun earlyTerminationIsExplicitAndDoesNotChangeNormalCompletionState() {
        val normal = sessionWithRounds()
        val endedEarly = normal.copy(isEarlyTermination = true)

        assertFalse(normal.isEarlyTermination)
        assertTrue(endedEarly.isEarlyTermination)
    }

    @Test
    fun handoffAndRoundResultPhasesAreGameplayStates() {
        val gameplayPhases = listOf(
            GamePhase.ImitatorHandoff(teamA, 1),
            GamePhase.GuesserHandoff(teamA, 1),
            GamePhase.JudgeHandoff(teamA, 1),
            GamePhase.RoundResult(teamA, 1),
        )

        gameplayPhases.forEach { phase ->
            assertTrue(sessionWithRounds(phase = phase).hasStartedGameplay)
        }
    }

    @Test
    fun gameplayRoutesRequireResolvableTeamsAndTheActiveRound() {
        val setup = GameSession(
            id = "route-state",
            players = players,
            teams = listOf(teamA, teamB),
            phase = GamePhase.JudgeHandoff(teamA, 1),
        )

        assertTrue(setup.isCurrentTurnResolvable)
        assertFalse(setup.isGameplayRouteResolvable)
        assertFalse(setup.copy(currentTeamIndex = 4).isCurrentTurnResolvable)
    }

    @Test
    fun clipSelectionRemainsEditableForLaterTeamsAfterGameplayStarts() {
        val laterTeamTurn = GameSession(
            id = "later-team-clip-selection",
            players = players,
            teams = listOf(teamA, teamB),
            rounds = listOf(round(teamA, 1, completed = true)),
            currentRoundIndex = 1,
            currentTeamIndex = 1,
            phase = GamePhase.SongSelection,
        )

        assertFalse(laterTeamTurn.isSetupEditable)
        assertTrue(laterTeamTurn.canEditClipSelection)
        assertFalse(
            laterTeamTurn.copy(phase = GamePhase.ImitatorHandoff(teamB, 2))
                .canEditClipSelection,
        )
    }

    @Test
    fun finishingTheLastPendingTurnCompletesThePlannedGame() {
        val finalTurn = round(teamA, 3, completed = false)
        val rounds = listOf(
            round(teamA, 1, completed = true),
            round(teamA, 2, completed = true),
            finalTurn,
            round(teamB, 1, completed = true),
            round(teamB, 2, completed = true),
            round(teamB, 3, completed = true),
        )
        val session = GameSession(
            id = "last-turn",
            players = players,
            teams = listOf(teamA, teamB),
            rounds = rounds,
            currentRoundIndex = 2,
            totalRoundsPerTeam = 3,
        )

        assertFalse(session.isGameOver)
        assertTrue(session.willBeGameOverAfterCompleting(finalTurn))
        val otherTeamStillHasATurn = session.copy(rounds = rounds.dropLast(1))
        assertFalse(otherTeamStillHasATurn.willBeGameOverAfterCompleting(finalTurn))
    }

    @Test
    fun gameCycleAdvancesOnlyAfterEveryTeamCompletesItsTurn() {
        val teamACompleted = sessionWithRounds(completedTurns = mapOf(1 to 1))
        assertEquals(0, teamACompleted.completedGameRounds)
        assertEquals(1, teamACompleted.currentTeamRoundNumber)

        val wholeCycleCompleted = sessionWithRounds(completedTurns = mapOf(1 to 1, 2 to 1))
        assertEquals(1, wholeCycleCompleted.completedGameRounds)
        assertEquals(2, wholeCycleCompleted.currentTeamRoundNumber)
    }

    @Test
    fun everySupportedGameLengthCompletesOnlyAfterThatManyTurnsPerTeam() {
        for (roundsPerTeam in GameRules.roundsPerTeamOptions) {
            val turns = listOf(teamA, teamB).flatMap { team ->
                (1..roundsPerTeam).map { number -> round(team, number, completed = true) }
            }
            val complete = GameSession(
                id = "length-$roundsPerTeam",
                players = players,
                teams = listOf(teamA, teamB),
                rounds = turns,
                totalRoundsPerTeam = roundsPerTeam,
            )

            assertTrue(complete.isGameOver)
            assertFalse(complete.copy(rounds = turns.dropLast(1)).isGameOver)
        }
    }

    @Test
    fun lobbyRejectsUnsupportedCycleLengths() {
        val validLobby = GameSession(
            id = "valid-lobby",
            players = listOf(
                players[0].copy(color = PlayerColor.Purple),
                players[1].copy(color = PlayerColor.Cyan),
                players[2].copy(color = PlayerColor.Purple),
                players[3].copy(color = PlayerColor.Cyan),
            ),
            teams = listOf(teamA, teamB),
            phase = GamePhase.Lobby,
        )

        assertTrue(validLobby.isLobbyValid)
        assertFalse(validLobby.copy(totalRoundsPerTeam = 3).isLobbyValid)
    }

    @Test
    fun judgeCriteriaDeriveAllScoresFromZeroThroughFour() {
        for (mask in 0..7) {
            val breakdown = RoundScoreBreakdown(
                artistCorrect = (mask and 1) != 0,
                titleCorrect = (mask and 2) != 0,
                excerptPerformanceCorrect = (mask and 4) != 0,
            )
            val expected = (if ((mask and 1) != 0) 1 else 0) +
                (if ((mask and 2) != 0) 1 else 0) +
                (if ((mask and 4) != 0) 2 else 0)

            assertEquals(expected, round(teamA, 1, completed = false)
                .copy(scoreBreakdown = breakdown).scoreAwarded)
        }
    }

    @Test
    fun setupIsEditableUntilGameplayStartsAndNewSessionStartsFresh() {
        val setup = sessionWithRounds()
        val registration = setup.copy(phase = GamePhase.PlayerRegistration)
        val songSelection = setup.copy(phase = GamePhase.SongSelection)
        val processing = setup.copy(phase = GamePhase.Processing)
        val active = sessionWithRounds(
            completedTurns = emptyMap(),
            incompleteTurns = mapOf(1 to 1),
            phase = GamePhase.PlayForPlayer1(teamA, 1),
        )

        assertTrue(setup.isSetupEditable)
        assertTrue(registration.isSetupEditable)
        assertTrue(songSelection.isSetupEditable)
        assertFalse(processing.isSetupEditable)
        assertFalse(active.isSetupEditable)
        assertEquals("a1", setup.imitatorFor(teamA)?.id)
    }

    private fun sessionWithRounds(
        completedTurns: Map<Int, Int> = emptyMap(),
        incompleteTurns: Map<Int, Int> = emptyMap(),
        phase: GamePhase = GamePhase.Setup,
    ): GameSession {
        val rounds = listOf(teamA, teamB).flatMap { team ->
            val completed = completedTurns[team.id] ?: 0
            val incomplete = incompleteTurns[team.id] ?: 0
            (1..completed).map { number -> round(team, number, completed = true) } +
                (1..incomplete).map { number ->
                    round(team, completed + number, completed = false)
                }
        }
        return GameSession(
            id = "test",
            players = players,
            teams = listOf(teamA, teamB),
            rounds = rounds,
            phase = phase,
        )
    }

    private fun round(team: Team, number: Int, completed: Boolean) = Round(
        roundNumber = number,
        team = team,
        songFile = null,
        selectedClip = null,
        completed = completed,
    )

    private fun team(id: Int, name: String) = Team(
        id = id,
        name = name,
        playerIds = listOf("${name.lowercase()}1", "${name.lowercase()}2"),
        color = if (id == 1) TeamColor.Purple else TeamColor.Cyan,
    )
}
