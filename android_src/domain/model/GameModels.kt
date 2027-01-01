// ─────────────────────────────────────────────────────────────────────────────
// domain/model/GameModels.kt
// Core domain models for Reverse Beat
// ─────────────────────────────────────────────────────────────────────────────
package com.reversebeat.domain.model

import android.net.Uri

object GameRules {
    const val CHALLENGE_CLIP_DURATION_SEC = 8f
    val roundsPerTeamOptions = listOf(2, 4, 6)
    const val DEFAULT_ROUNDS_PER_TEAM = 2
}

// ── Player & Team ─────────────────────────────────────────────────────────────

data class Player(
    val id: String,
    val name: String,
    val avatar: PlayerAvatar = PlayerAvatar.Music,
    val color: PlayerColor = PlayerColor.Purple,
)

enum class PlayerAvatar(val glyph: String) {
    Music("\uD83C\uDFB5"),
    Microphone("\uD83C\uDFA4"),
    Headphones("\uD83C\uDFA7"),
    Star("\u2B50"),
    Lightning("\u26A1"),
    Disco("\uD83D\uDD7A"),
    Moon("\uD83C\uDF19"),
    Fire("\uD83D\uDD25"),
}

enum class PlayerColor {
    Purple, Cyan, Amber, Green, Pink, Blue, Red, Teal,
}

data class Team(
    val id: Int,
    val name: String,
    val playerIds: List<String>,
    val score: Int = 0,
    val color: TeamColor,
) {
    val displayName: String get() = "تیم $name"
}

enum class TeamColor { Purple, Cyan, Amber, Green, Pink, Blue, Red, Teal }

enum class TeamAssignmentMode { Random, Manual }

enum class JudgeSelectionMode { MutualAgreement, Random }

// ── Song & Audio ──────────────────────────────────────────────────────────────

data class SongFile(
    val uri: Uri,
    val displayName: String,
    val durationMs: Long,
)

data class AnalysisResult(
    val jobId: String,
    val songDuration: Float,
    val bestClip: ClipInfo?,
    val alternatives: List<ClipInfo> = emptyList(),
    val analysisSuccessful: Boolean = false,
    val suggestionsAvailable: Boolean = false,
    val analysisMessage: String? = null,
) {
    val candidates: List<ClipInfo>
        get() = listOfNotNull(bestClip) + alternatives
}

enum class SongSelectionStep { ChooseSong, ChooseClip, Ready }

enum class ClipSelectionSource { Recommended, Alternative, Manual }

data class SongSelectionState(
    val selectedSong: SongFile? = null,
    val analysisState: UiState<AnalysisResult> = UiState.Idle,
    val selectedClip: ClipInfo? = null,
    val selectionSource: ClipSelectionSource? = null,
    val step: SongSelectionStep = SongSelectionStep.ChooseSong,
    val isClipConfirmed: Boolean = false,
    val isManualOverride: Boolean = false,
    val previewedClip: ClipInfo? = null,
    val previewState: UiState<Unit> = UiState.Idle,
)

data class ClipInfo(
    val startSec: Float,
    val endSec: Float,
    val durationSec: Float = GameRules.CHALLENGE_CLIP_DURATION_SEC,
    val confidence: Float,
    val vocalEnergy: Float,
    val singingScore: Float? = null,
    val qualityScore: Float? = null,
    val qualityScoreKind: String? = null,
) {
    val timestampLabel: String
        get() {
            fun fmt(s: Float) = "${(s / 60).toInt()}:${(s % 60).toInt().toString().padStart(2, '0')}"
            return "${fmt(startSec)} – ${fmt(startSec + durationSec)}"
        }
    val confidencePercent: Int get() = (confidence * 100).toInt()
}

// ── Game State Machine ────────────────────────────────────────────────────────

sealed class GamePhase {
    object Setup : GamePhase()
    object PlayerRegistration : GamePhase()
    object Lobby : GamePhase()
    object SongSelection : GamePhase()
    object Processing : GamePhase()
    data class ImitatorHandoff(val team: Team, val round: Int) : GamePhase()
    data class PlayForPlayer1(val team: Team, val round: Int) : GamePhase()
    data class RecordPlayer1(val team: Team, val round: Int) : GamePhase()
    data class GuesserHandoff(val team: Team, val round: Int) : GamePhase()
    data class Processing2(val team: Team) : GamePhase()
    data class Player2Guess(val team: Team, val round: Int) : GamePhase()
    data class JudgeHandoff(val team: Team, val round: Int) : GamePhase()
    data class Scoring(val team: Team, val round: Int) : GamePhase()
    data class RoundResult(val team: Team, val round: Int) : GamePhase()
    data class BetweenRounds(val nextTeam: Team) : GamePhase()
    object GameOver : GamePhase()
}

data class Round(
    val roundNumber: Int,
    val team: Team,
    val songFile: SongFile?,
    val selectedClip: ClipInfo?,
    val reversedClipPath: String? = null,
    val rawReversedClipPath: String? = null,
    val playerRecordingPath: String? = null,
    val doubleReversedPath: String? = null,
    val player2Answer: String? = null,
    val player2Artist: String? = null,
    val scoreBreakdown: RoundScoreBreakdown = RoundScoreBreakdown(),
    val completed: Boolean = false,
    val judgePlayerId: String? = null,
) {
    val scoreAwarded: Int get() = scoreBreakdown.total
}

data class RoundScoreBreakdown(
    val artistCorrect: Boolean = false,
    val titleCorrect: Boolean = false,
    val excerptPerformanceCorrect: Boolean = false,
) {
    val total: Int
        get() = (if (artistCorrect) 1 else 0) +
            (if (titleCorrect) 1 else 0) +
            (if (excerptPerformanceCorrect) 2 else 0)
}

data class TeamStanding(
    val team: Team,
    val rank: Int,
    val score: Int,
    val completedTurns: Int,
    val titlePoints: Int,
    val artistPoints: Int,
    val excerptPerformancePoints: Int,
) {
    val averagePointsPerCompletedTurn: Double?
        get() = if (completedTurns == 0) null else score.toDouble() / completedTurns
}

data class PlayerRoleStatistics(
    val player: Player,
    val imitatorTurns: Int,
    val guesserTurns: Int,
    val judgeTurns: Int,
)

data class GameResultStatistics(
    val completedTurns: Int,
    val plannedTurns: Int,
    val incompleteTurns: Int,
    val completedCycles: Int,
    val plannedCycles: Int,
    val titlePoints: Int,
    val artistPoints: Int,
    val excerptPerformancePoints: Int,
) {
    val totalPoints: Int
        get() = titlePoints + artistPoints + excerptPerformancePoints
}

data class GameSession(
    val id: String,
    val players: List<Player> = emptyList(),
    val teams: List<Team>,
    val judgePlayerId: String? = null,
    val currentJudgePlayerId: String? = null,
    val judgeSelectionMode: JudgeSelectionMode = JudgeSelectionMode.MutualAgreement,
    val teamAssignmentMode: TeamAssignmentMode = TeamAssignmentMode.Random,
    val rounds: List<Round> = emptyList(),
    val currentRoundIndex: Int = 0,
    val currentTeamIndex: Int = 0,
    val totalRoundsPerTeam: Int = GameRules.DEFAULT_ROUNDS_PER_TEAM,
    val phase: GamePhase = GamePhase.Setup,
    val isEarlyTermination: Boolean = false,
) {
    val currentTeam: Team get() = teams[currentTeamIndex]
    val currentTeamOrNull: Team? get() = teams.getOrNull(currentTeamIndex)
    val completedRounds: List<Round>
        get() = rounds.filter { it.completed }.sortedBy { it.roundNumber }
    val incompleteRounds: List<Round>
        get() = rounds.filterNot { it.completed }.sortedBy { it.roundNumber }
    val resultStatistics: GameResultStatistics
        get() {
            val completed = completedRounds
            return GameResultStatistics(
                completedTurns = completed.size,
                plannedTurns = teams.size * totalRoundsPerTeam,
                incompleteTurns = incompleteRounds.size,
                completedCycles = completedGameRounds,
                plannedCycles = totalRoundsPerTeam,
                titlePoints = completed.count { it.scoreBreakdown.titleCorrect },
                artistPoints = completed.count { it.scoreBreakdown.artistCorrect },
                excerptPerformancePoints = completed.count {
                    it.scoreBreakdown.excerptPerformanceCorrect
                } * 2,
            )
        }
    val isCurrentTurnResolvable: Boolean
        get() = currentTeamOrNull?.let { team ->
            team.playerIds.size == 2 &&
                playersFor(team).size == 2 &&
                imitatorFor(team) != null &&
                guesserFor(team) != null
        } == true
    val isGameplayRouteResolvable: Boolean
        get() {
            if (!isCurrentTurnResolvable) return false
            val team = currentTeamOrNull ?: return false
            val roundRequired = phase is GamePhase.ImitatorHandoff ||
                phase is GamePhase.PlayForPlayer1 ||
                phase is GamePhase.RecordPlayer1 ||
                phase is GamePhase.GuesserHandoff ||
                phase is GamePhase.Processing2 ||
                phase is GamePhase.Player2Guess ||
                phase is GamePhase.JudgeHandoff ||
                phase is GamePhase.Scoring ||
                phase is GamePhase.RoundResult
            if (roundRequired && currentRound?.team?.id != team.id) return false
            if (phase is GamePhase.JudgeHandoff) {
                return currentRound?.judgePlayerId?.let(::playerById) != null
            }
            return true
        }
    val completedGameRounds: Int
        get() = teams.minOfOrNull { team ->
            rounds.count { it.team.id == team.id && it.completed }
        } ?: 0
    val currentTeamRoundNumber: Int get() = completedGameRounds + 1
    val currentRound: Round? get() = rounds.getOrNull(currentRoundIndex)
    val hasStartedGameplay: Boolean
        get() = rounds.isNotEmpty() || phase is GamePhase.Processing ||
            phase is GamePhase.PlayForPlayer1 ||
            phase is GamePhase.ImitatorHandoff || phase is GamePhase.RecordPlayer1 ||
            phase is GamePhase.GuesserHandoff || phase is GamePhase.Processing2 ||
            phase is GamePhase.Player2Guess || phase is GamePhase.JudgeHandoff ||
            phase is GamePhase.Scoring || phase is GamePhase.RoundResult ||
            phase is GamePhase.BetweenRounds || phase is GamePhase.GameOver
    val isSetupEditable: Boolean
        get() = !hasStartedGameplay &&
            (phase is GamePhase.Setup || phase is GamePhase.PlayerRegistration ||
                phase is GamePhase.Lobby || phase is GamePhase.SongSelection)
    val canEditClipSelection: Boolean get() = phase is GamePhase.SongSelection
    val lobbyValidationErrors: List<String>
        get() = GameSetupRules.validateLobby(players, teams, judgePlayerId) +
            if (totalRoundsPerTeam in GameRules.roundsPerTeamOptions) {
                emptyList()
            } else {
                listOf("تعداد دورهای هر تیم باید ۲، ۴ یا ۶ باشد.")
            }
    val isLobbyValid: Boolean get() = lobbyValidationErrors.isEmpty()
    val currentImitator: Player?
        get() = teams.getOrNull(currentTeamIndex)?.let(::imitatorFor)
    val currentGuesser: Player?
        get() = teams.getOrNull(currentTeamIndex)?.let(::guesserFor)
    val currentJudge: Player?
        get() = (judgePlayerId ?: currentJudgePlayerId)?.let(::playerById)
    val isGameOver: Boolean
        get() = teams.all { team ->
            rounds.count { it.team.id == team.id && it.completed } >= totalRoundsPerTeam
        }

    fun willBeGameOverAfterCompleting(round: Round?): Boolean {
        if (round == null || round.completed) return isGameOver
        return teams.isNotEmpty() && teams.all { team ->
            val completedTurns = rounds.count { it.team.id == team.id && it.completed }
            val completingThisTurn = if (team.id == round.team.id) 1 else 0
            completedTurns + completingThisTurn >= totalRoundsPerTeam
        }
    }

    fun roundNumberFor(round: Round): Int =
        rounds.count {
            it.team.id == round.team.id && it.completed && it.roundNumber < round.roundNumber
        } + 1

    fun imitatorFor(team: Team): Player? {
        if (team.playerIds.size != 2) return null
        val completedTurns = rounds.count { it.team.id == team.id && it.completed }
        return playerById(team.playerIds[completedTurns % 2])
    }

    fun guesserFor(team: Team): Player? {
        if (team.playerIds.size != 2) return null
        val completedTurns = rounds.count { it.team.id == team.id && it.completed }
        return playerById(team.playerIds[(completedTurns + 1) % 2])
    }

    fun imitatorFor(round: Round): Player? {
        if (round.team.playerIds.size != 2) return null
        val completedTurnsBefore = rounds.count {
            it.team.id == round.team.id && it.completed && it.roundNumber < round.roundNumber
        }
        return playerById(round.team.playerIds[completedTurnsBefore % 2])
    }

    fun guesserFor(round: Round): Player? {
        if (round.team.playerIds.size != 2) return null
        val completedTurnsBefore = rounds.count {
            it.team.id == round.team.id && it.completed && it.roundNumber < round.roundNumber
        }
        return playerById(round.team.playerIds[(completedTurnsBefore + 1) % 2])
    }

    fun playerById(playerId: String): Player? = players.firstOrNull { it.id == playerId }

    fun playersFor(team: Team): List<Player> =
        team.playerIds.mapNotNull(::playerById)

    fun eligibleJudgesFor(team: Team): List<Player> =
        players.filterNot { it.id in team.playerIds }

    fun teamStandings(): List<TeamStanding> {
        val completed = completedRounds
        val roundsByTeamId = completed.groupBy { it.team.id }
        val scoreByTeamId = roundsByTeamId.mapValues { (_, turns) ->
            turns.sumOf { it.scoreAwarded }
        }
        val sortedTeams = teams.withIndex().sortedWith(
            compareByDescending<IndexedValue<Team>> { scoreByTeamId[it.value.id] ?: 0 }
                .thenBy { it.index },
        )
        var previousScore: Int? = null
        var currentRank = 0
        return sortedTeams.mapIndexed { index, indexedTeam ->
            val team = indexedTeam.value
            val score = scoreByTeamId[team.id] ?: 0
            val turns = roundsByTeamId[team.id].orEmpty()
            if (score != previousScore) currentRank = index + 1
            previousScore = score
            TeamStanding(
                team = team,
                rank = currentRank,
                score = score,
                completedTurns = turns.size,
                titlePoints = turns.count { it.scoreBreakdown.titleCorrect },
                artistPoints = turns.count { it.scoreBreakdown.artistCorrect },
                excerptPerformancePoints = turns.count {
                    it.scoreBreakdown.excerptPerformanceCorrect
                } * 2,
            )
        }
    }

    fun playerRoleStatistics(): List<PlayerRoleStatistics> {
        val completed = completedRounds
        val roles = completed.map { round ->
            round to Triple(
                imitatorFor(round)?.id,
                guesserFor(round)?.id,
                round.judgePlayerId,
            )
        }
        return players.map { player ->
            PlayerRoleStatistics(
                player = player,
                imitatorTurns = roles.count { it.second.first == player.id },
                guesserTurns = roles.count { it.second.second == player.id },
                judgeTurns = roles.count { it.second.third == player.id },
            )
        }
    }

    fun isValidJudgeForCurrentTurn(playerId: String?): Boolean {
        val activeTeam = teams.getOrNull(currentTeamIndex) ?: return false
        if (players.size % 2 == 1) {
            return playerId == judgePlayerId &&
                playerId != null &&
                playerId !in activeTeam.playerIds &&
                playerById(playerId) != null
        }
        return playerId != null &&
            playerId in eligibleJudgesFor(activeTeam).map { it.id }
    }

    fun rankedTeams(): List<Pair<Team, Int>> =
        teams.map { team ->
            team to rounds.filter { it.team.id == team.id }.sumOf { it.scoreAwarded }
        }.sortedByDescending { it.second }

    fun leadingTeams(): List<Pair<Team, Int>> {
        if (completedRounds.isEmpty()) return emptyList()
        val leaders = teamStandings().takeWhile { it.rank == 1 }
        return leaders.map { it.team to it.score }
    }

    fun freshGameSession(newId: String, startingPhase: GamePhase): GameSession =
        copy(
            id = newId,
            teams = teams.map { it.copy(score = 0) },
            currentJudgePlayerId = null,
            rounds = emptyList(),
            currentRoundIndex = 0,
            currentTeamIndex = 0,
            phase = startingPhase,
            isEarlyTermination = false,
        )
}

// ── UI State ──────────────────────────────────────────────────────────────────

data class AudioPlayerState(
    val isPlaying: Boolean = false,
    val isPaused: Boolean = false,
    val progressFraction: Float = 0f,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val isLoading: Boolean = false,
    val isCompleted: Boolean = false,
    val errorMessage: String? = null,
)

data class RecordingState(
    val isRecording: Boolean = false,
    val durationMs: Long = 0L,
    val waveformData: List<Float> = emptyList(),
    val isComplete: Boolean = false,
    val savedPath: String? = null,
    val errorMessage: String? = null,
    val wasInterrupted: Boolean = false,
)

sealed class UiState<out T> {
    object Idle : UiState<Nothing>()
    object Loading : UiState<Nothing>()
    data class Success<T>(val data: T) : UiState<T>()
    data class Error(val message: String) : UiState<Nothing>()
}
