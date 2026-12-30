package com.reversebeat.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameSessionTest {

    private val teamA = team(1, "A")
    private val teamB = team(2, "B")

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
            teams = listOf(teamA, teamB),
            judgePlayerId = "judge",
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
        players = listOf(
            Player("${name.lowercase()}1", "$name player 1", id),
            Player("${name.lowercase()}2", "$name player 2", id),
        ),
        color = if (id == 1) TeamColor.Purple else TeamColor.Cyan,
    )
}
