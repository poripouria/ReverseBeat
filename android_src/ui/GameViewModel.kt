// ─────────────────────────────────────────────────────────────────────────────
// ui/GameViewModel.kt
// Central state management — MVVM with StateFlow and Clean Architecture
// ─────────────────────────────────────────────────────────────────────────────
package com.reversebeat.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.reversebeat.data.audio.AudioPlayerManager
import com.reversebeat.data.audio.AudioRecorderManager
import com.reversebeat.domain.model.*
import com.reversebeat.domain.usecase.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class GameViewModel @Inject constructor(
    private val analyzeSongUseCase: AnalyzeSongUseCase,
    private val clipAndReverseUseCase: ClipAndReverseUseCase,
    private val clipAndReverseRawUseCase: ClipAndReverseRawUseCase,
    private val previewClipUseCase: PreviewClipUseCase,
    private val reverseRecordingUseCase: ReverseRecordingUseCase,
    private val audioPlayerManager: AudioPlayerManager,
    private val audioRecorderManager: AudioRecorderManager,
) : ViewModel() {


    // ── Game Session State ────────────────────────────────────────────────────

    private val _gameSession = MutableStateFlow(
        GameSession(
            id = UUID.randomUUID().toString(),
            teams = emptyList(),
            judgePlayerId = "",
        )
    )
    val gameSession: StateFlow<GameSession> = _gameSession.asStateFlow()

    // ── Player Registration State ─────────────────────────────────────────────

    private val _players = MutableStateFlow<List<Player>>(emptyList())
    val players: StateFlow<List<Player>> = _players.asStateFlow()

    private val _judgeId = MutableStateFlow<String?>(null)
    val judgeId: StateFlow<String?> = _judgeId.asStateFlow()

    // ── Song Analysis State ───────────────────────────────────────────────────

    private val _selectedSong = MutableStateFlow<SongFile?>(null)
    val selectedSong: StateFlow<SongFile?> = _selectedSong.asStateFlow()

    private val _analysisState = MutableStateFlow<UiState<AnalysisResult>>(UiState.Idle)
    val analysisState: StateFlow<UiState<AnalysisResult>> = _analysisState.asStateFlow()

    private val _selectedClip = MutableStateFlow<ClipInfo?>(null)
    val selectedClip: StateFlow<ClipInfo?> = _selectedClip.asStateFlow()

    private val _manualSelection = MutableStateFlow(false)
    val manualSelection: StateFlow<Boolean> = _manualSelection.asStateFlow()

    // ── Audio Playback State ──────────────────────────────────────────────────

    val playerState: StateFlow<AudioPlayerState> = audioPlayerManager.state

    // ── Recording State ───────────────────────────────────────────────────────

    val recordingState: StateFlow<RecordingState> = audioRecorderManager.state

    // ── Processing State (reversal) ───────────────────────────────────────────

    private val _processingState = MutableStateFlow<UiState<String>>(UiState.Idle)
    val processingState: StateFlow<UiState<String>> = _processingState.asStateFlow()

    // ── Countdown Timer ───────────────────────────────────────────────────────

    private val _countdown = MutableStateFlow(0)
    val countdown: StateFlow<Int> = _countdown.asStateFlow()

    private val _guessTimer = MutableStateFlow(30)
    val guessTimer: StateFlow<Int> = _guessTimer.asStateFlow()

    private var countdownJob: Job? = null
    private var guessTimerJob: Job? = null
    private var analysisJob: Job? = null
    private var roundPreparationJob: Job? = null

    private val autoConfidenceThreshold = 0.95f
    init {
        seedDefaultPlayers()
    }

    private fun toPlaybackWindow(clip: ClipInfo): Pair<Float, Float> {
        return clip.startSec to clip.durationSec
    }

    // ─────────────────────────────────────────────────────────────────────────
    // PLAYER REGISTRATION
    // ─────────────────────────────────────────────────────────────────────────

    fun addPlayer(name: String) {
        if (!_gameSession.value.isSetupEditable) return
        val trimmed = name.trim()
        val finalName = if (trimmed.isNotEmpty()) trimmed else "Player${nextDefaultPlayerNumber()}"
        val newPlayer = Player(
            id = UUID.randomUUID().toString(),
            name = finalName,
            teamId = -1, // unassigned
        )
        _players.value = _players.value + newPlayer
    }

    fun removePlayer(playerId: String) {
        if (!_gameSession.value.isSetupEditable) return
        _players.value = _players.value.filter { it.id != playerId }
    }

    fun renamePlayer(playerId: String, newName: String) {
        if (!_gameSession.value.isSetupEditable) return
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        _players.value = _players.value.map { player ->
            if (player.id == playerId) player.copy(name = trimmed) else player
        }
    }

    fun setJudge(playerId: String) {
        if (!_gameSession.value.isSetupEditable) return
        _judgeId.value = playerId
    }

    fun autoAssignTeams(): Boolean {
        if (!_gameSession.value.isSetupEditable) return false
        val allPlayers = _players.value
        val judge = _judgeId.value

        // Remove judge from player pool
        val gamePlayers = allPlayers.filter { it.id != judge }
        if (gamePlayers.size < 4 || gamePlayers.size % 2 != 0) return false

        // Shuffle and split into pairs
        val shuffled = gamePlayers.shuffled()
        val teamSize = 2
        val teams = shuffled.chunked(teamSize).mapIndexed { index, chunk ->
            val color = TeamColor.values()[index % TeamColor.values().size]
            val teamName = ('A' + index).toString()
            Team(
                id = index + 1,
                name = teamName,
                players = chunk.mapIndexed { i, player ->
                    player.copy(teamId = index + 1)
                },
                color = color,
            )
        }

        _gameSession.value = _gameSession.value.copy(
            teams = teams,
            judgePlayerId = judge ?: "",
        )
        return true
    }

    fun beginPlayerRegistration() {
        if (_gameSession.value.phase is GamePhase.Setup) {
            advancePhase(GamePhase.PlayerRegistration)
        }
    }

    fun openSongSelection() {
        val session = _gameSession.value
        if (
            session.phase is GamePhase.PlayerRegistration &&
            session.isSetupEditable &&
            session.teams.isNotEmpty()
        ) {
            advancePhase(GamePhase.SongSelection)
        }
    }

    fun returnToPlayerRegistration() {
        val session = _gameSession.value
        if (session.isSetupEditable && session.phase is GamePhase.SongSelection) {
            analysisJob?.cancel()
            _selectedSong.value = null
            _selectedClip.value = null
            _analysisState.value = UiState.Idle
            _manualSelection.value = false
            advancePhase(GamePhase.PlayerRegistration)
        }
    }

    fun returnToSetup() {
        val session = _gameSession.value
        if (session.isSetupEditable && session.phase is GamePhase.PlayerRegistration) {
            advancePhase(GamePhase.Setup)
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // SONG SELECTION & ANALYSIS
    // ─────────────────────────────────────────────────────────────────────────

    fun onSongSelected(song: SongFile) {
        if (_gameSession.value.phase !is GamePhase.SongSelection) return
        _selectedSong.value = song
        _selectedClip.value = null
        _analysisState.value = UiState.Idle
        _manualSelection.value = false
        analyzeSong(song)
    }

    private fun analyzeSong(song: SongFile) {
        analysisJob?.cancel()
        analysisJob = viewModelScope.launch {
            _analysisState.value = UiState.Loading
            try {
                val result = analyzeSongUseCase(song.uri)
                _analysisState.value = UiState.Success(result)
                _selectedClip.value = result.bestClip.takeIf { result.analysisSuccessful }
                if (
                    result.analysisSuccessful &&
                    result.bestClip.confidence >= autoConfidenceThreshold &&
                    !_manualSelection.value
                ) {
                    startRound()
                } else {
                    _manualSelection.value = true
                }
            } catch (e: Exception) {
                _analysisState.value = UiState.Error(e.message ?: "Analysis failed")
                _manualSelection.value = true
            }
        }
    }

    fun retryAnalysis() {
        _selectedSong.value?.let { analyzeSong(it) }
    }

    fun selectAlternativeClip(clip: ClipInfo) {
        _selectedClip.value = clip
    }

    fun previewClip(clip: ClipInfo) {
        val song = _selectedSong.value ?: return
        viewModelScope.launch {
            try {
                val (startSec, durationSec) = toPlaybackWindow(clip)
                val previewPath = previewClipUseCase(
                    songUri = song.uri,
                    startSec = startSec,
                    durationSec = durationSec,
                )
                audioPlayerManager.play(previewPath)
            } catch (_: Exception) {
                // Ignore preview failures; the judge can still choose the clip.
            }
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // ROUND MANAGEMENT
    // ─────────────────────────────────────────────────────────────────────────

    fun startRound() {
        val session = _gameSession.value
        if (
            session.phase !is GamePhase.SongSelection ||
            session.teams.isEmpty() ||
            _processingState.value is UiState.Loading
        ) return
        stopPlayback()
        val song = _selectedSong.value ?: return
        val clip = _selectedClip.value ?: return
        val team = session.currentTeam
        _manualSelection.value = false

        _processingState.value = UiState.Loading
        advancePhase(GamePhase.Processing)
        roundPreparationJob = viewModelScope.launch {
            try {
                val (startSec, durationSec) = toPlaybackWindow(clip)
                val reversedPath = clipAndReverseUseCase(
                    songUri = song.uri,
                    startSec = startSec,
                    durationSec = durationSec,
                )
                // Create new round
                val round = Round(
                    roundNumber = session.currentRoundIndex + 1,
                    team = team,
                    songFile = song,
                    selectedClip = clip,
                    reversedClipPath = reversedPath,
                )
                updateCurrentRound(round)
                _processingState.value = UiState.Success(reversedPath)
                advancePhase(GamePhase.PlayForPlayer1(team, round.roundNumber))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _processingState.value = UiState.Error(e.message ?: "Processing failed")
                advancePhase(GamePhase.SongSelection)
            }
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // AUDIO PLAYBACK
    // ─────────────────────────────────────────────────────────────────────────

    fun playReversedClip() {
        val path = _gameSession.value.currentRound?.reversedClipPath ?: return
        audioPlayerManager.play(path)
    }

    fun playUnfilteredReversedClip() {
        val round = _gameSession.value.currentRound ?: return
        val song = round.songFile ?: _selectedSong.value ?: return
        val clip = round.selectedClip ?: _selectedClip.value ?: return

        val existing = round.rawReversedClipPath
        if (existing != null) {
            audioPlayerManager.play(existing)
            return
        }

        viewModelScope.launch {
            try {
                val (startSec, durationSec) = toPlaybackWindow(clip)
                val rawPath = clipAndReverseRawUseCase(
                    songUri = song.uri,
                    startSec = startSec,
                    durationSec = durationSec,
                )
                updateCurrentRound(round.copy(rawReversedClipPath = rawPath))
                audioPlayerManager.play(rawPath)
            } catch (_: Exception) {
                // Optional fallback; ignore errors.
            }
        }
    }

    fun playDoubleReversed() {
        val path = _gameSession.value.currentRound?.doubleReversedPath ?: return
        audioPlayerManager.play(path)
    }

    fun playOriginalClip() {
        val round = _gameSession.value.currentRound
        val song = round?.songFile ?: _selectedSong.value ?: return
        val clip = round?.selectedClip ?: _selectedClip.value ?: return
        viewModelScope.launch {
            try {
                val (startSec, durationSec) = toPlaybackWindow(clip)
                val previewPath = previewClipUseCase(
                    songUri = song.uri,
                    startSec = startSec,
                    durationSec = durationSec,
                )
                audioPlayerManager.play(previewPath)
            } catch (_: Exception) {
                // Ignore playback failures for optional reveal.
            }
        }
    }

    fun stopPlayback() = audioPlayerManager.stop()

    fun enterRecordingPhase() {
        val session = _gameSession.value
        val round = session.currentRound ?: return
        if (session.phase !is GamePhase.PlayForPlayer1) return
        advancePhase(GamePhase.RecordPlayer1(round.team, round.roundNumber))
    }

    fun enterGuessPhase() {
        val session = _gameSession.value
        val round = session.currentRound ?: return
        if (
            session.phase !is GamePhase.RecordPlayer1 ||
            !audioRecorderManager.state.value.isComplete ||
            _processingState.value !is UiState.Success
        ) return
        advancePhase(GamePhase.Player2Guess(round.team, round.roundNumber))
        startGuessTimer()
    }

    // ─────────────────────────────────────────────────────────────────────────
    // RECORDING
    // ─────────────────────────────────────────────────────────────────────────

    fun startCountdownThenRecord() {
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            stopPlayback()
            for (i in 3 downTo 1) {
                _countdown.value = i
                delay(900)
            }
            _countdown.value = 0
            audioRecorderManager.startRecording()
        }
    }

    fun stopRecording() {
        viewModelScope.launch {
            _processingState.value = UiState.Loading
            val recordingPath = try {
                audioRecorderManager.stopRecording()
            } catch (e: Exception) {
                _processingState.value = UiState.Error(e.message ?: "Recording failed")
                return@launch
            } ?: run {
                _processingState.value = UiState.Error("Recording path not ready")
                return@launch
            }

            // Auto-process: reverse the player's recording
            _processingState.value = UiState.Loading
            try {
                val doubleReversedPath = reverseRecordingUseCase(recordingPath)
                val updated = _gameSession.value.currentRound?.copy(
                    playerRecordingPath = recordingPath,
                    doubleReversedPath = doubleReversedPath,
                ) ?: return@launch
                updateCurrentRound(updated)
                _processingState.value = UiState.Success(doubleReversedPath)
            } catch (e: Exception) {
                _processingState.value = UiState.Error(e.message ?: "Reverse failed")
            }
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // GUESS PHASE
    // ─────────────────────────────────────────────────────────────────────────

    private fun startGuessTimer() {
        guessTimerJob?.cancel()
        _guessTimer.value = 30
        guessTimerJob = viewModelScope.launch {
            while (_guessTimer.value > 0) {
                delay(1000)
                _guessTimer.value--
            }
        }
    }

    fun submitGuess(songName: String, artistName: String) {
        if (_gameSession.value.phase !is GamePhase.Player2Guess) return
        guessTimerJob?.cancel()
        val updated = _gameSession.value.currentRound?.copy(
            player2Answer = songName,
            player2Artist = artistName,
        ) ?: return
        updateCurrentRound(updated)
        val session = _gameSession.value
        advancePhase(
            GamePhase.Scoring(session.currentTeam, updated.roundNumber)
        )
    }

    // ─────────────────────────────────────────────────────────────────────────
    // SCORING
    // ─────────────────────────────────────────────────────────────────────────

    fun awardScore(teamId: Int, delta: Int) {
        val session = _gameSession.value
        if (session.phase !is GamePhase.Scoring) return
        val round = session.currentRound ?: return
        if (round.team.id != teamId) return

        val newScore = (round.scoreAwarded + delta).coerceIn(0, 3)
        updateCurrentRound(round.copy(scoreAwarded = newScore))
    }

    fun confirmRoundScore() {
        val session = _gameSession.value
        if (session.phase !is GamePhase.Scoring) return
        val round = session.currentRound ?: return
        if (round.completed) return
        val updated = round.copy(completed = true)
        updateCurrentRound(updated)
        advanceToNextTeam()
    }

    fun endGame() {
        val session = _gameSession.value
        if (!session.hasStartedGameplay || session.phase is GamePhase.GameOver) return
        if (session.phase is GamePhase.Scoring) {
            session.currentRound?.takeUnless { it.completed }?.let {
                updateCurrentRound(it.copy(completed = true))
            }
        }
        resetRoundUiState()
        advancePhase(GamePhase.GameOver)
    }

    fun requestManualSelection() {
        if (_gameSession.value.phase !is GamePhase.PlayForPlayer1) return
        _manualSelection.value = true
        advancePhase(GamePhase.SongSelection)
    }

    fun continueAfterTeamTransition() {
        if (_gameSession.value.phase is GamePhase.BetweenRounds) {
            advancePhase(GamePhase.SongSelection)
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // NAVIGATION
    // ─────────────────────────────────────────────────────────────────────────

    private fun advanceToNextTeam() {
        val session = _gameSession.value
        if (session.teams.isEmpty()) return
        val nextTeamIndex = (session.currentTeamIndex + 1) % session.teams.size

        if (session.isGameOver) {
            advancePhase(GamePhase.GameOver)
            return
        }

        val nextTeam = session.teams[nextTeamIndex]
        _gameSession.value = session.copy(
            currentTeamIndex = nextTeamIndex,
            currentRoundIndex = session.currentRoundIndex + 1,
            phase = GamePhase.BetweenRounds(nextTeam),
        )
        resetRoundUiState()
    }

    private fun advancePhase(phase: GamePhase) {
        _gameSession.value = _gameSession.value.copy(phase = phase)
    }

    private fun updateCurrentRound(round: Round) {
        val session = _gameSession.value
        val rounds = session.rounds.toMutableList()
        val idx = rounds.indexOfFirst { it.roundNumber == round.roundNumber && it.team.id == round.team.id }
        if (idx >= 0) rounds[idx] = round else rounds.add(round)
        _gameSession.value = session.copy(rounds = rounds)
    }

    fun resetGame() {
        resetRoundUiState()
        seedDefaultPlayers()
        _judgeId.value = null
        _gameSession.value = GameSession(
            id = UUID.randomUUID().toString(),
            teams = emptyList(),
            judgePlayerId = "",
        )
    }

    private fun seedDefaultPlayers() {
        _players.value = (1..4).map { idx ->
            Player(
                id = UUID.randomUUID().toString(),
                name = "Player$idx",
                teamId = -1,
            )
        }
    }

    private fun nextDefaultPlayerNumber(): Int {
        val regex = Regex("^Player(\\d+)$")
        val max = _players.value.mapNotNull { player ->
            regex.matchEntire(player.name)?.groupValues?.getOrNull(1)?.toIntOrNull()
        }.maxOrNull() ?: _players.value.size
        return max + 1
    }

    private fun resetRoundUiState() {
        analysisJob?.cancel()
        roundPreparationJob?.cancel()
        countdownJob?.cancel()
        guessTimerJob?.cancel()
        _countdown.value = 0
        _guessTimer.value = 30
        stopPlayback()
        audioRecorderManager.reset()
        _selectedSong.value = null
        _analysisState.value = UiState.Idle
        _selectedClip.value = null
        _processingState.value = UiState.Idle
        _manualSelection.value = false
    }

    override fun onCleared() {
        super.onCleared()
        audioPlayerManager.release()
        audioRecorderManager.release()
    }
}
