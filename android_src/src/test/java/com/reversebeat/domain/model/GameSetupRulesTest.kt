package com.reversebeat.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GameSetupRulesTest {

    @Test
    fun rosterOperationsKeepStableIdsAndPermitDuplicateDisplayNames() {
        val initial = PlayerRoster.defaults()
        val duplicateName = PlayerRoster.add(initial, initial.first().name)!!
        val renamed = PlayerRoster.rename(duplicateName, initial.first().id, "  New name  ")!!
        val updatedAvatar = PlayerRoster.setAvatar(renamed, initial.first().id, PlayerAvatar.Fire)
        val removed = PlayerRoster.remove(updatedAvatar, initial[1].id)

        assertEquals(5, duplicateName.size)
        assertEquals(5, duplicateName.map { it.id }.distinct().size)
        assertEquals(5, duplicateName.map { it.color }.distinct().size)
        assertEquals(initial.first().name, duplicateName.last().name)
        assertNotEquals(initial.first().id, duplicateName.last().id)
        assertEquals(initial.first().id, updatedAvatar.first().id)
        assertEquals("New name", updatedAvatar.first().name)
        assertEquals(PlayerAvatar.Fire, updatedAvatar.first().avatar)
        assertEquals(PlayerAvatar.Fire, removed.first().avatar)
        val recolored = PlayerRoster.setColor(updatedAvatar, initial.first().id, PlayerColor.Teal)
        assertEquals(PlayerColor.Teal, recolored.first().color)
        assertNull(PlayerRoster.add(initial, "  "))
        assertNull(PlayerRoster.rename(initial, initial.first().id, " "))
    }

    @Test
    fun randomAssignmentUsesEachEligiblePlayerOnceAndExcludesOddJudge() {
        val roster = players(5)
        val teams = teams(2)
        val assigned = GameSetupRules.randomAssignment(
            players = roster,
            teams = teams,
            independentJudgeId = roster.last().id,
            random = Random(7),
        )!!
        val assignedIds = assigned.flatMap { it.playerIds }

        assertEquals(4, assignedIds.size)
        assertEquals(assignedIds.size, assignedIds.distinct().size)
        assertEquals(roster.dropLast(1).map { it.id }.toSet(), assignedIds.toSet())
        assertTrue(assigned.all { it.playerIds.size == 2 })
        assertNull(
            GameSetupRules.randomAssignment(
                players = roster,
                teams = teams,
                independentJudgeId = null,
            ),
        )
        val evenRoster = players(4)
        val evenTeams = GameSetupRules.randomAssignment(
            players = evenRoster,
            teams = teams(2),
            independentJudgeId = null,
            random = Random(11),
        )!!
        assertEquals(evenRoster.map { it.id }.toSet(), evenTeams.flatMap { it.playerIds }.toSet())
        assertNull(
            GameSetupRules.randomAssignment(
                players = evenRoster,
                teams = teams(2),
                independentJudgeId = evenRoster.first().id,
            ),
        )
        assertNull(
            GameSetupRules.randomAssignment(
                players = evenRoster + evenRoster.first(),
                teams = teams(2),
                independentJudgeId = null,
            ),
        )
    }

    @Test
    fun randomAssignmentPairsPlayersWithDistinctIdentityColors() {
        val roster = players(10)
        val assigned = GameSetupRules.randomAssignment(
            players = roster,
            teams = teams(5),
            independentJudgeId = null,
            random = Random(21),
        )!!

        assertEquals(roster.map { it.id }.toSet(), assigned.flatMap { it.playerIds }.toSet())
        assertTrue(
            assigned.all { team ->
                roster.first { it.id == team.playerIds[0] }.color !=
                    roster.first { it.id == team.playerIds[1] }.color
            },
        )
    }

    @Test
    fun manualAssignmentMovesPlayersWithoutDuplicatesAndRejectsFullTargets() {
        val roster = players(4)
        val initialTeams = teams(2, roster)
        val available = GameSetupRules.manualAssignment(initialTeams, roster[2].id, null)!!
        val moved = GameSetupRules.manualAssignment(available, roster.first().id, 2)!!
        assertEquals(listOf("p2"), moved[0].playerIds)
        assertEquals(listOf("p4", "p1"), moved[1].playerIds)
        assertEquals(3, moved.flatMap { it.playerIds }.distinct().size)

        val rejected = GameSetupRules.manualAssignment(initialTeams, roster.first().id, 2)
        assertNull(rejected)
        val unassigned = GameSetupRules.manualAssignment(initialTeams, roster.first().id, null)!!
        assertEquals(3, unassigned.sumOf { it.playerIds.size })
    }

    @Test
    fun lobbyValidationRequiresCompleteTeamsAndCorrectParityRules() {
        assertFalse(GameSetupRules.validateLobby(players(3), teams(1), null).isEmpty())
        val evenRoster = players(4)
        val completeEvenTeams = teams(2, evenRoster)
        assertTrue(GameSetupRules.validateLobby(evenRoster, completeEvenTeams, null).isEmpty())
        assertFalse(
            GameSetupRules.validateLobby(
                evenRoster.mapIndexed { index, player ->
                    if (index == 1) player.copy(color = evenRoster.first().color) else player
                },
                completeEvenTeams,
                null,
            ).isEmpty(),
        )
        assertFalse(GameSetupRules.validateLobby(evenRoster, completeEvenTeams.dropLast(1), null).isEmpty())
        assertFalse(
            GameSetupRules.validateLobby(
                evenRoster,
                completeEvenTeams.mapIndexed { index, team ->
                    if (index == 1) team.copy(playerIds = listOf(team.playerIds.first())) else team
                },
                null,
            ).isEmpty(),
        )

        val oddRoster = players(5)
        val oddTeams = teams(2, oddRoster.dropLast(1))
        assertTrue(
            GameSetupRules.validateLobby(oddRoster, oddTeams, oddRoster.last().id).isEmpty(),
        )
        assertFalse(
            GameSetupRules.validateLobby(oddRoster, oddTeams, null).isEmpty(),
        )
        assertFalse(
            GameSetupRules.validateLobby(oddRoster, oddTeams, oddRoster.first().id).isEmpty(),
        )
        assertFalse(
            GameSetupRules.validateLobby(
                oddRoster,
                oddTeams + oddTeams.first().copy(id = 3, playerIds = listOf(oddRoster.last().id, "unknown")),
                oddRoster.last().id,
            ).isEmpty(),
        )
    }

    @Test
    fun judgeEligibilityExcludesActiveTeamForMutualAndRandomChoices() {
        val roster = players(6)
        val activeTeam = teams(3, roster).first()
        val eligible = GameSetupRules.randomEligibleJudge(roster, activeTeam, Random(1))
        val session = GameSession(
            id = "even",
            players = roster,
            teams = teams(3, roster),
            phase = GamePhase.SongSelection,
        )

        assertNotNull(eligible)
        assertFalse(eligible!!.id in activeTeam.playerIds)
        assertEquals(4, roster.filterNot { it.id in activeTeam.playerIds }.size)
        assertTrue(session.isValidJudgeForCurrentTurn(roster[2].id))
        assertTrue(session.isValidJudgeForCurrentTurn(roster[4].id))
        assertFalse(session.isValidJudgeForCurrentTurn(roster[0].id))
        assertFalse(session.isValidJudgeForCurrentTurn(null))
    }

    @Test
    fun oddRosterRequiresTheIndependentJudgeAndRejectsTeamMembers() {
        val roster = players(5)
        val teams = teams(2, roster.dropLast(1))
        val session = GameSession(
            id = "odd",
            players = roster,
            teams = teams,
            judgePlayerId = roster.last().id,
            phase = GamePhase.SongSelection,
        )

        assertTrue(session.isValidJudgeForCurrentTurn(roster.last().id))
        assertFalse(session.isValidJudgeForCurrentTurn(roster.first().id))
        assertFalse(session.isValidJudgeForCurrentTurn(null))
    }

    private fun players(count: Int) = (1..count).map { index ->
        Player("p$index", "Player $index", color = PlayerColor.values()[(index - 1) % PlayerColor.values().size])
    }

    private fun teams(count: Int, roster: List<Player> = emptyList()) =
        (0 until count).map { index ->
            Team(
                id = index + 1,
                name = ('A' + index).toString(),
                playerIds = roster.drop(index * 2).take(2).map { it.id },
                color = TeamColor.values()[index % TeamColor.values().size],
            )
        }
}
