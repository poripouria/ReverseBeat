// ─────────────────────────────────────────────────────────────────────────────
// domain/model/GameModels.kt
// Core domain models for Reverse Beat
// ─────────────────────────────────────────────────────────────────────────────
package com.reversebeat.domain.model

import android.net.Uri

// ── Player & Team ─────────────────────────────────────────────────────────────

data class Player(
    val id: String,
    val name: String,
    val teamId: Int,
)

data class Team(
    val id: Int,
    val name: String,
    val players: List<Player>,
    val score: Int = 0,
    val color: TeamColor,
) {
    val player1: Player? get() = players.getOrNull(0)
    val player2: Player? get() = players.getOrNull(1)
    val displayName: String get() = "تیم $name"
}

enum class TeamColor { Purple, Cyan, Amber, Green }

// ── Song & Audio ──────────────────────────────────────────────────────────────

data class SongFile(
    val uri: Uri,
    val displayName: String,
    val durationMs: Long,
)

data class AnalysisResult(
    val jobId: String,
    val songDuration: Float,
    val bestClip: ClipInfo,
    val alternatives: List<ClipInfo> = emptyList(),
    val analysisSuccessful: Boolean = false,
    val suggestionsAvailable: Boolean = false,
    val analysisMessage: String? = null,
)

data class ClipInfo(
    val startSec: Float,
    val endSec: Float,
    val durationSec: Float = 6f,
    val confidence: Float,
    val vocalEnergy: Float,
    val singingScore: Float? = null,
    val qualityScore: Float? = null,
    val qualityScoreKind: String? = null,
) {
    val timestampLabel: String
        get() {
            fun fmt(s: Float) = "${(s / 60).toInt()}:${(s % 60).toInt().toString().padStart(2, '0')}"
            return "${fmt(startSec)} – ${fmt(endSec)}"
        }
    val confidencePercent: Int get() = (confidence * 100).toInt()
}

// ── Game State Machine ────────────────────────────────────────────────────────

sealed class GamePhase {
    object Setup : GamePhase()
    object PlayerRegistration : GamePhase()
    object SongSelection : GamePhase()
    object Processing : GamePhase()
    data class PlayForPlayer1(val team: Team, val round: Int) : GamePhase()
    data class RecordPlayer1(val team: Team, val round: Int) : GamePhase()
    data class Processing2(val team: Team) : GamePhase()
    data class Player2Guess(val team: Team, val round: Int) : GamePhase()
    data class Scoring(val team: Team, val round: Int) : GamePhase()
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
    val scoreAwarded: Int = 0,
    val completed: Boolean = false,
)

data class GameSession(
    val id: String,
    val teams: List<Team>,
    val judgePlayerId: String,
    val rounds: List<Round> = emptyList(),
    val currentRoundIndex: Int = 0,
    val currentTeamIndex: Int = 0,
    val totalRoundsPerTeam: Int = 3,
    val phase: GamePhase = GamePhase.Setup,
) {
    val currentTeam: Team get() = teams[currentTeamIndex]
    val currentRound: Round? get() = rounds.getOrNull(currentRoundIndex)
    val hasStartedGameplay: Boolean
        get() = rounds.isNotEmpty() || phase is GamePhase.Processing ||
            phase is GamePhase.PlayForPlayer1 ||
            phase is GamePhase.RecordPlayer1 || phase is GamePhase.Processing2 ||
            phase is GamePhase.Player2Guess || phase is GamePhase.Scoring ||
            phase is GamePhase.BetweenRounds || phase is GamePhase.GameOver
    val isSetupEditable: Boolean
        get() = !hasStartedGameplay &&
            (phase is GamePhase.Setup || phase is GamePhase.PlayerRegistration ||
                phase is GamePhase.SongSelection)
    val currentImitator: Player?
        get() = teams.getOrNull(currentTeamIndex)?.let(::imitatorFor)
    val currentGuesser: Player?
        get() = teams.getOrNull(currentTeamIndex)?.let(::guesserFor)
    val isGameOver: Boolean
        get() = teams.all { team ->
            rounds.count { it.team.id == team.id && it.completed } >= totalRoundsPerTeam
        }

    fun imitatorFor(team: Team): Player? {
        if (team.players.size != 2) return null
        val completedTurns = rounds.count { it.team.id == team.id && it.completed }
        return team.players[completedTurns % 2]
    }

    fun guesserFor(team: Team): Player? {
        if (team.players.size != 2) return null
        val completedTurns = rounds.count { it.team.id == team.id && it.completed }
        return team.players[(completedTurns + 1) % 2]
    }

    fun rankedTeams(): List<Pair<Team, Int>> =
        teams.map { team ->
            team to rounds.filter { it.team.id == team.id }.sumOf { it.scoreAwarded }
        }.sortedByDescending { it.second }
}

// ── UI State ──────────────────────────────────────────────────────────────────

data class AudioPlayerState(
    val isPlaying: Boolean = false,
    val progressFraction: Float = 0f,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
)

data class RecordingState(
    val isRecording: Boolean = false,
    val durationMs: Long = 0L,
    val waveformData: List<Float> = emptyList(),
    val isComplete: Boolean = false,
    val savedPath: String? = null,
)

sealed class UiState<out T> {
    object Idle : UiState<Nothing>()
    object Loading : UiState<Nothing>()
    data class Success<T>(val data: T) : UiState<T>()
    data class Error(val message: String) : UiState<Nothing>()
}
