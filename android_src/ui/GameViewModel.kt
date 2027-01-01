// ─────────────────────────────────────────────────────────────────────────────
// ui/GameViewModel.kt
// Central state management — MVVM with StateFlow and Clean Architecture
// ─────────────────────────────────────────────────────────────────────────────
package com.reversebeat.ui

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
import java.io.IOException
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
            players = emptyList(),
            teams = emptyList(),
        )
    )
    val gameSession: StateFlow<GameSession> = _gameSession.asStateFlow()

    // ── Player Registration State ─────────────────────────────────────────────

    // ── Song Analysis State ───────────────────────────────────────────────────

    private val _songSelection = MutableStateFlow(SongSelectionState())
    val songSelection: StateFlow<SongSelectionState> = _songSelection.asStateFlow()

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
    private var previewJob: Job? = null
    private var roundPreparationJob: Job? = null

    init {
        seedDefaultPlayers()
    }

    private fun toPlaybackWindow(clip: ClipInfo): Pair<Float, Float> {
        return clip.startSec to clip.durationSec
    }

    // ─────────────────────────────────────────────────────────────────────────
    // PLAYER REGISTRATION
    // ─────────────────────────────────────────────────────────────────────────

    fun addPlayer(name: String): Boolean {
        val session = _gameSession.value
        if (!session.isSetupEditable) return false
        val updatedPlayers = PlayerRoster.add(session.players, name) ?: return false
        updateRoster(updatedPlayers)
        return true
    }

    fun removePlayer(playerId: String) {
        val session = _gameSession.value
        if (!session.isSetupEditable) return
        val updatedPlayers = PlayerRoster.remove(session.players, playerId)
        updateRoster(updatedPlayers)
    }

    fun renamePlayer(playerId: String, newName: String): Boolean {
        val session = _gameSession.value
        if (!session.isSetupEditable) return false
        val updatedPlayers = PlayerRoster.rename(session.players, playerId, newName) ?: return false
        _gameSession.value = session.copy(players = updatedPlayers)
        return true
    }

    fun setPlayerAvatar(playerId: String, avatar: PlayerAvatar) {
        val session = _gameSession.value
        if (!session.isSetupEditable) return
        _gameSession.value = session.copy(
            players = PlayerRoster.setAvatar(session.players, playerId, avatar),
        )
    }

    fun setPlayerColor(playerId: String, color: PlayerColor) {
        val session = _gameSession.value
        if (!session.isSetupEditable) return
        _gameSession.value = session.copy(
            players = PlayerRoster.setColor(session.players, playerId, color),
        )
    }

    fun setIndependentJudge(playerId: String) {
        val session = _gameSession.value
        if (!session.isSetupEditable || session.players.size % 2 == 0) return
        if (session.playerById(playerId) == null) return
        val teams = session.teams.map { team ->
            team.copy(
                playerIds = team.playerIds.filterNot {
                    it == playerId || it == session.judgePlayerId
                },
            )
        }
        _gameSession.value = session.copy(
            judgePlayerId = playerId,
            teams = teams,
            currentJudgePlayerId = null,
        )
    }

    fun setJudgeSelectionMode(mode: JudgeSelectionMode) {
        val session = _gameSession.value
        if (!session.isSetupEditable || session.players.size % 2 == 1) return
        _gameSession.value = session.copy(
            judgeSelectionMode = mode,
            currentJudgePlayerId = null,
        )
    }

    fun autoAssignTeams(): Boolean {
        val session = _gameSession.value
        if (!session.isSetupEditable || session.players.size < 4) return false
        val teams = GameSetupRules.randomAssignment(
            players = session.players,
            teams = session.teams,
            independentJudgeId = session.judgePlayerId,
        ) ?: return false
        _gameSession.value = session.copy(
            teams = teams,
            teamAssignmentMode = TeamAssignmentMode.Random,
        )
        return true
    }

    fun setManualAssignmentMode() {
        val session = _gameSession.value
        if (session.isSetupEditable) {
            _gameSession.value = session.copy(teamAssignmentMode = TeamAssignmentMode.Manual)
        }
    }

    fun returnToPlayerRegistration() {
        val session = _gameSession.value
        if (
            session.isSetupEditable &&
            (session.phase is GamePhase.Lobby || session.phase is GamePhase.SongSelection)
        ) {
            if (session.phase is GamePhase.SongSelection) {
                clearSongSelection()
            }
            advancePhase(GamePhase.PlayerRegistration)
        }
    }

    fun assignPlayerToTeam(playerId: String, teamId: Int?) {
        val session = _gameSession.value
        if (!session.isSetupEditable || session.teamAssignmentMode != TeamAssignmentMode.Manual) return
        if (session.playerById(playerId) == null || playerId == session.judgePlayerId) return
        val updatedTeams = GameSetupRules.manualAssignment(session.teams, playerId, teamId) ?: return
        _gameSession.value = session.copy(teams = updatedTeams)
    }

    fun renameTeam(teamId: Int, name: String) {
        val session = _gameSession.value
        val trimmed = name.trim()
        if (!session.isSetupEditable) return
        _gameSession.value = session.copy(
            teams = session.teams.map { if (it.id == teamId) it.copy(name = trimmed) else it },
        )
    }

    fun selectTurnJudge(playerId: String) {
        val session = _gameSession.value
        if (session.phase !is GamePhase.SongSelection ||
            session.players.size % 2 == 1 ||
            session.judgeSelectionMode != JudgeSelectionMode.MutualAgreement ||
            session.eligibleJudgesFor(session.currentTeam).none { it.id == playerId }
        ) return
        _gameSession.value = session.copy(currentJudgePlayerId = playerId)
    }

    fun selectRandomTurnJudge(): Boolean {
        val session = _gameSession.value
        if (session.phase !is GamePhase.SongSelection ||
            session.players.size % 2 == 1 ||
            session.judgeSelectionMode != JudgeSelectionMode.Random
        ) return false
        val selected = GameSetupRules.randomEligibleJudge(
            players = session.players,
            activeTeam = session.currentTeam,
        ) ?: return false
        _gameSession.value = session.copy(currentJudgePlayerId = selected.id)
        return true
    }

    fun beginPlayerRegistration() {
        if (_gameSession.value.phase is GamePhase.Setup) {
            advancePhase(GamePhase.PlayerRegistration)
        }
    }

    fun openLobby() {
        val session = _gameSession.value
        if (
            session.phase is GamePhase.PlayerRegistration &&
            session.isSetupEditable
        ) {
            advancePhase(GamePhase.Lobby)
        }
    }

    fun startGameFromLobby(): Boolean {
        val session = _gameSession.value
        if (session.phase !is GamePhase.Lobby || !session.isLobbyValid) return false
        _gameSession.value = session.copy(
            currentJudgePlayerId = null,
            phase = GamePhase.SongSelection,
        )
        return true
    }

    fun returnToLobby() {
        val session = _gameSession.value
        if (session.isSetupEditable && session.phase is GamePhase.SongSelection) {
            clearSongSelection()
            advancePhase(GamePhase.Lobby)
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
        val current = _songSelection.value
        if (_gameSession.value.phase !is GamePhase.SongSelection || current.isManualOverride) return
        if (current.selectedSong?.uri == song.uri &&
            current.analysisState is UiState.Success
        ) {
            _songSelection.value = current.copy(
                selectedSong = song.copy(durationMs = current.selectedSong.durationMs),
                step = if (current.isClipConfirmed) {
                    SongSelectionStep.Ready
                } else {
                    SongSelectionStep.ChooseClip
                },
            )
            return
        }
        analysisJob?.cancel()
        stopPreview()
        _songSelection.value = SongSelectionState(selectedSong = song)
    }

    fun showSongChooser() {
        if (_gameSession.value.phase !is GamePhase.SongSelection ||
            _songSelection.value.isManualOverride
        ) return
        stopPreview()
        val state = _songSelection.value
        _songSelection.value = state.copy(step = SongSelectionStep.ChooseSong)
    }

    fun resumeClipSelection() {
        if (_gameSession.value.phase !is GamePhase.SongSelection) return
        val current = _songSelection.value
        if (current.analysisState !is UiState.Success) return
        _songSelection.value = current.copy(
            step = if (current.isClipConfirmed) {
                SongSelectionStep.Ready
            } else {
                SongSelectionStep.ChooseClip
            },
        )
    }

    fun showClipChooser() {
        if (_gameSession.value.phase !is GamePhase.SongSelection) return
        val current = _songSelection.value
        _songSelection.value = current.copy(
            step = SongSelectionStep.ChooseClip,
            isClipConfirmed = false,
        )
    }

    fun analyzeSelectedSong() {
        val session = _gameSession.value
        val current = _songSelection.value
        val song = current.selectedSong ?: return
        if (session.phase !is GamePhase.SongSelection ||
            current.isManualOverride ||
            current.analysisState is UiState.Loading ||
            analysisJob?.isActive == true
        ) return

        stopPreview()
        _songSelection.value = current.copy(
            analysisState = UiState.Loading,
            selectedClip = null,
            selectionSource = null,
            step = SongSelectionStep.ChooseSong,
            isClipConfirmed = false,
            previewedClip = null,
            previewState = UiState.Idle,
        )
        analysisJob = viewModelScope.launch {
            try {
                val result = analyzeSongUseCase(song.uri)
                val latest = _songSelection.value
                if (latest.selectedSong?.uri != song.uri) return@launch
                val recommendation = result.bestClip
                    ?.takeIf { ClipSelectionRules.isValid(it, result.songDuration) }
                val firstAlternative = result.alternatives.firstNotNullOfOrNull { candidate ->
                    candidate.takeIf { ClipSelectionRules.isValid(it, result.songDuration) }
                }
                val initialClip = recommendation ?: firstAlternative
                val source = when {
                    recommendation != null -> ClipSelectionSource.Recommended
                    firstAlternative != null -> ClipSelectionSource.Alternative
                    else -> null
                }
                _songSelection.value = latest.copy(
                    selectedSong = song.copy(
                        durationMs = (result.songDuration * 1_000f).toLong().coerceAtLeast(0L),
                    ),
                    analysisState = UiState.Success(result),
                    selectedClip = initialClip,
                    selectionSource = source,
                    step = SongSelectionStep.ChooseClip,
                    isClipConfirmed = false,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val latest = _songSelection.value
                if (latest.selectedSong?.uri == song.uri) {
                    _songSelection.value = latest.copy(
                        analysisState = UiState.Error(analysisErrorMessage(e)),
                        selectedClip = null,
                        selectionSource = null,
                        step = SongSelectionStep.ChooseSong,
                        isClipConfirmed = false,
                    )
                }
            }
        }
    }

    fun retryAnalysis() {
        val current = _songSelection.value
        val hasNoValidCandidates = (current.analysisState as? UiState.Success)
            ?.data
            ?.let { result ->
                result.candidates.none { ClipSelectionRules.isValid(it, result.songDuration) }
            } == true
        if (current.analysisState is UiState.Error || hasNoValidCandidates) {
            analyzeSelectedSong()
        }
    }

    fun selectAlternativeClip(clip: ClipInfo) {
        val current = _songSelection.value
        val session = _gameSession.value
        val result = (current.analysisState as? UiState.Success)?.data ?: return
        if (!canEditSongClip(session, current) ||
            clip !in result.candidates ||
            !ClipSelectionRules.isValid(clip, result.songDuration)
        ) return
        val source = if (clip == result.bestClip) {
            ClipSelectionSource.Recommended
        } else {
            ClipSelectionSource.Alternative
        }
        _songSelection.value = current.copy(
            selectedClip = clip,
            selectionSource = source,
            step = SongSelectionStep.ChooseClip,
            isClipConfirmed = false,
        )
    }

    fun adjustSelectedClip(startSec: Float) {
        val current = _songSelection.value
        val session = _gameSession.value
        val song = current.selectedSong ?: return
        val clip = current.selectedClip ?: return
        val result = (current.analysisState as? UiState.Success)?.data ?: return
        if (!canEditSongClip(session, current)) return
        val movedClip = ClipSelectionRules.reposition(
            clip = clip,
            startSec = startSec,
            songDurationSec = result.songDuration,
        ) ?: return
        _songSelection.value = current.copy(
            selectedClip = movedClip,
            selectionSource = ClipSelectionSource.Manual,
            step = SongSelectionStep.ChooseClip,
            isClipConfirmed = false,
        )
    }

    fun confirmClipSelection(): Boolean {
        stopPreview()
        val current = _songSelection.value
        val session = _gameSession.value
        val clip = current.selectedClip ?: return false
        val result = (current.analysisState as? UiState.Success)?.data ?: return false
        if (!canEditSongClip(session, current) ||
            current.selectedSong == null ||
            !ClipSelectionRules.isValid(clip, result.songDuration)
        ) return false
        _songSelection.value = current.copy(
            step = SongSelectionStep.Ready,
            isClipConfirmed = true,
        )
        return true
    }

    fun previewClip(clip: ClipInfo) {
        val current = _songSelection.value
        val song = current.selectedSong ?: return
        val result = (current.analysisState as? UiState.Success)?.data ?: return
        if (!ClipSelectionRules.isValid(clip, result.songDuration)) return
        if (previewJob?.isActive == true && current.previewedClip == clip) return
        previewJob?.cancel()
        audioPlayerManager.stop()
        _songSelection.value = current.copy(
            previewedClip = clip,
            previewState = UiState.Loading,
        )
        previewJob = viewModelScope.launch {
            try {
                val (startSec, durationSec) = toPlaybackWindow(clip)
                val previewPath = previewClipUseCase(
                    songUri = song.uri,
                    startSec = startSec,
                    durationSec = durationSec,
                )
                audioPlayerManager.play(previewPath)
                val latest = _songSelection.value
                if (latest.selectedSong?.uri == song.uri && latest.previewedClip == clip) {
                    _songSelection.value = latest.copy(previewState = UiState.Success(Unit))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                val latest = _songSelection.value
                if (latest.selectedSong?.uri == song.uri && latest.previewedClip == clip) {
                    _songSelection.value = latest.copy(
                        previewState = UiState.Error("پیش‌نمایش این بخش پخش نشد. دوباره تلاش کنید."),
                    )
                }
            }
        }
    }

    fun stopPreview() {
        previewJob?.cancel()
        previewJob = null
        audioPlayerManager.stop()
        _songSelection.value = _songSelection.value.copy(previewState = UiState.Idle)
    }

    private fun clearSongSelection() {
        analysisJob?.cancel()
        analysisJob = null
        stopPreview()
        _songSelection.value = SongSelectionState()
    }

    private fun canEditSongClip(session: GameSession, state: SongSelectionState): Boolean =
        session.phase is GamePhase.SongSelection &&
            (session.isSetupEditable || state.isManualOverride)

    private fun analysisErrorMessage(error: Exception): String = when (error) {
        is SecurityException -> "دسترسی به فایل آهنگ ممکن نیست. آهنگ را دوباره انتخاب کنید."
        is IOException -> "فایل آهنگ خوانده نشد. بررسی کنید فایل در دسترس باشد و دوباره تلاش کنید."
        is IllegalArgumentException -> "این آهنگ قابل تحلیل نیست یا کوتاه‌تر از زمان لازم برای کلیپ است."
        else -> "تحلیل آهنگ انجام نشد. می‌توانید دوباره تلاش کنید یا فایل دیگری انتخاب کنید."
    }

    // ─────────────────────────────────────────────────────────────────────────
    // ROUND MANAGEMENT
    // ─────────────────────────────────────────────────────────────────────────

    fun startRound() {
        val session = _gameSession.value
        val selection = _songSelection.value
        val song = selection.selectedSong ?: return
        val clip = selection.selectedClip ?: return
        val analysis = (selection.analysisState as? UiState.Success)?.data ?: return
        if (
            session.phase !is GamePhase.SongSelection ||
            session.teams.isEmpty() ||
            !session.isLobbyValid ||
            !session.isValidJudgeForCurrentTurn(session.judgePlayerId ?: session.currentJudgePlayerId) ||
            !selection.isClipConfirmed ||
            !ClipSelectionRules.isValid(clip, analysis.songDuration) ||
            _processingState.value is UiState.Loading
        ) return
        stopPlayback()
        stopPreview()
        val team = session.currentTeam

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
                    judgePlayerId = session.judgePlayerId ?: session.currentJudgePlayerId,
                )
                updateCurrentRound(round)
                _processingState.value = UiState.Success(reversedPath)
                _songSelection.value = _songSelection.value.copy(isManualOverride = false)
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
        val song = round.songFile ?: _songSelection.value.selectedSong ?: return
        val clip = round.selectedClip ?: _songSelection.value.selectedClip ?: return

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
        val song = round?.songFile ?: _songSelection.value.selectedSong ?: return
        val clip = round?.selectedClip ?: _songSelection.value.selectedClip ?: return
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
        val session = _gameSession.value
        if (session.phase !is GamePhase.PlayForPlayer1) return
        val round = session.currentRound ?: return
        stopPreview()
        _songSelection.value = _songSelection.value.copy(
            selectedSong = round.songFile ?: _songSelection.value.selectedSong,
            selectedClip = round.selectedClip,
            selectionSource = ClipSelectionSource.Manual,
            step = SongSelectionStep.ChooseClip,
            isClipConfirmed = false,
            isManualOverride = true,
        )
        advancePhase(GamePhase.SongSelection)
    }

    fun cancelManualClipSelection() {
        val session = _gameSession.value
        val round = session.currentRound ?: return
        if (session.phase !is GamePhase.SongSelection || !_songSelection.value.isManualOverride) return
        stopPreview()
        val state = _songSelection.value
        _songSelection.value = state.copy(
            selectedSong = round.songFile ?: state.selectedSong,
            selectedClip = round.selectedClip,
            selectionSource = ClipSelectionSource.Manual,
            step = SongSelectionStep.Ready,
            isClipConfirmed = round.selectedClip != null,
            isManualOverride = false,
            previewState = UiState.Idle,
        )
        advancePhase(GamePhase.PlayForPlayer1(round.team, round.roundNumber))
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
            currentJudgePlayerId = null,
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
        _gameSession.value = GameSession(
            id = UUID.randomUUID().toString(),
            players = PlayerRoster.defaults(),
            teams = emptyList(),
        )
        updateRoster(_gameSession.value.players)
    }

    private fun seedDefaultPlayers() {
        val players = PlayerRoster.defaults()
        val session = _gameSession.value
        _gameSession.value = session.copy(players = emptyList(), teams = emptyList())
        updateRoster(players)
    }

    private fun updateRoster(players: List<Player>) {
        val session = _gameSession.value
        val judgeId = session.judgePlayerId
            ?.takeIf { players.size % 2 == 1 && players.any { player -> player.id == it } }
        val eligibleIds = players.map { it.id }.toSet() - (judgeId?.let(::setOf) ?: emptySet())
        val teamCount = players.size / 2
        val teams = session.teams
            .take(teamCount)
            .map { team ->
                team.copy(playerIds = team.playerIds.filter { it in eligibleIds })
            }
            .toMutableList()
        while (teams.size < teamCount) {
            val id = (teams.maxOfOrNull { it.id } ?: 0) + 1
            val index = teams.size
            teams += Team(
                id = id,
                name = ('A' + index).toString(),
                playerIds = emptyList(),
                color = TeamColor.values()[index % TeamColor.values().size],
            )
        }
        _gameSession.value = session.copy(
            players = players,
            teams = teams,
            judgePlayerId = judgeId,
            currentJudgePlayerId = null,
        )
    }

    private fun resetRoundUiState() {
        analysisJob?.cancel()
        analysisJob = null
        roundPreparationJob?.cancel()
        countdownJob?.cancel()
        guessTimerJob?.cancel()
        _countdown.value = 0
        _guessTimer.value = 30
        stopPlayback()
        clearSongSelection()
        audioRecorderManager.reset()
        _processingState.value = UiState.Idle
    }

    override fun onCleared() {
        super.onCleared()
        audioPlayerManager.release()
        audioRecorderManager.release()
    }
}
