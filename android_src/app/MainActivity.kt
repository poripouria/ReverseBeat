// ─────────────────────────────────────────────────────────────────────────────
// app/MainActivity.kt
// Entry point + navigation wiring
// ─────────────────────────────────────────────────────────────────────────────
package com.reversebeat

import android.Manifest
import android.content.ContentResolver
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.reversebeat.domain.model.GamePhase
import com.reversebeat.domain.model.GameSession
import com.reversebeat.domain.model.SongFile
import com.reversebeat.ui.GameViewModel
import com.reversebeat.ui.screens.HomeScreen
import com.reversebeat.ui.screens.LeaderboardScreen
import com.reversebeat.ui.screens.LobbyScreen
import com.reversebeat.ui.screens.PlayerRegistrationScreen
import com.reversebeat.ui.screens.PlayForPlayer1Screen
import com.reversebeat.ui.screens.Player2GuessScreen
import com.reversebeat.ui.screens.RecordingScreen
import com.reversebeat.ui.screens.ScoringScreen
import com.reversebeat.ui.screens.SongSelectionScreen
import com.reversebeat.ui.screens.TeamTurnTransitionScreen
import com.reversebeat.ui.screens.TutorialScreen
import com.reversebeat.ui.theme.RbBackground
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* screens handle state */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val needed = arrayOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_EXTERNAL_STORAGE,
        ).filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }.toTypedArray()

        if (needed.isNotEmpty()) permissionLauncher.launch(needed)

        setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                ProvideTextStyle(TextStyle(textAlign = TextAlign.Start, textDirection = TextDirection.Rtl)) {
                    Surface(modifier = Modifier.fillMaxSize(), color = RbBackground) {
                        Box(modifier = Modifier.systemBarsPadding()) {
                            ReverseBeatRoot()
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReverseBeatRoot() {
    val navController = rememberNavController()
    val viewModel: GameViewModel = hiltViewModel()

    val session by viewModel.gameSession.collectAsState()
    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route
    var setupStackCleared by rememberSaveable(session.id) { mutableStateOf(false) }
    var showInterruptionDialog by rememberSaveable(session.id) { mutableStateOf(false) }
    var showEndGameConfirmation by rememberSaveable(session.id) { mutableStateOf(false) }
    val roundNumber = session.currentRound?.roundNumber ?: (session.currentRoundIndex + 1)
    val songSelection by viewModel.songSelection.collectAsState()
    val playerState by viewModel.playerState.collectAsState()
    val recordingState by viewModel.recordingState.collectAsState()
    val processingState by viewModel.processingState.collectAsState()
    val countdown by viewModel.countdown.collectAsState()
    val guessTimer by viewModel.guessTimer.collectAsState()

    LaunchedEffect(session.id, session.phase) {
        val route = when (session.phase) {
            is GamePhase.Setup -> Screen.Home.route
            is GamePhase.PlayerRegistration -> Screen.Players.route
            is GamePhase.Lobby -> Screen.Lobby.route
            is GamePhase.SongSelection -> Screen.SongSelect.route
            is GamePhase.PlayForPlayer1 -> Screen.PlayForP1.route
            is GamePhase.RecordPlayer1 -> Screen.Record.route
            is GamePhase.Player2Guess -> Screen.GuessP2.route
            is GamePhase.Scoring -> Screen.Scoring.route
            is GamePhase.BetweenRounds -> Screen.TurnTransition.route
            is GamePhase.GameOver -> Screen.Leaderboard.route
            else -> null
        }
        route?.let {
            if (currentRoute != it) {
                navController.navigate(it) {
                    launchSingleTop = true
                    when {
                        it == Screen.Home.route -> {
                            navController.currentDestination?.id?.let { destinationId ->
                                popUpTo(destinationId) { inclusive = true }
                            }
                        }
                        session.hasStartedGameplay && !setupStackCleared -> {
                            popUpTo(Screen.Home.route) { inclusive = true }
                            setupStackCleared = true
                        }
                        session.hasStartedGameplay -> {
                            navController.currentDestination?.id?.let { destinationId ->
                                popUpTo(destinationId) { inclusive = true }
                            }
                        }
                    }
                }
            }
        }
    }

    val activeGameplay = session.hasStartedGameplay && session.phase !is GamePhase.GameOver
    val editableSetupBack = session.isSetupEditable &&
        (currentRoute == Screen.Players.route || currentRoute == Screen.Lobby.route ||
            currentRoute == Screen.SongSelect.route)

    BackHandler(enabled = activeGameplay && !showInterruptionDialog && !showEndGameConfirmation) {
        showInterruptionDialog = true
    }
    BackHandler(enabled = editableSetupBack) {
        when (currentRoute) {
            Screen.SongSelect.route -> {
                viewModel.returnToLobby()
                navController.popBackStack()
            }
            Screen.Lobby.route -> {
                viewModel.returnToPlayerRegistration()
                navController.popBackStack()
            }
            Screen.Players.route -> {
                viewModel.returnToSetup()
                navController.popBackStack()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            modifier = Modifier.fillMaxSize(),
            enterTransition = { slideInHorizontally(tween(300)) { it / 4 } + fadeIn(tween(250)) },
            exitTransition = { slideOutHorizontally(tween(250)) { -it / 4 } + fadeOut(tween(200)) },
            popEnterTransition = { slideInHorizontally(tween(300)) { -it / 4 } + fadeIn(tween(250)) },
            popExitTransition = { slideOutHorizontally(tween(300)) { it / 4 } + fadeOut(tween(200)) },
        ) {
            composable(Screen.Home.route) {
                HomeScreen(
                    onStartGame = {
                        viewModel.resetGame()
                        viewModel.beginPlayerRegistration()
                    },
                    onHowToPlay = { navController.navigate(Screen.Tutorial.route) },
                )
            }

            composable(Screen.Players.route) {
                PlayerRegistrationScreen(
                    players = session.players,
                    judgeId = session.judgePlayerId,
                    teams = session.teams,
                    assignmentMode = session.teamAssignmentMode,
                    onAddPlayer = viewModel::addPlayer,
                    onRemovePlayer = viewModel::removePlayer,
                    onRenamePlayer = viewModel::renamePlayer,
                    onSetAvatar = viewModel::setPlayerAvatar,
                    onSetColor = viewModel::setPlayerColor,
                    onSetJudge = viewModel::setIndependentJudge,
                    onAutoAssign = { viewModel.autoAssignTeams() },
                    onManualAssignment = viewModel::setManualAssignmentMode,
                    onAssignPlayer = viewModel::assignPlayerToTeam,
                    onRenameTeam = viewModel::renameTeam,
                    onNext = viewModel::openLobby,
                )
            }

            composable(Screen.Lobby.route) {
                LobbyScreen(
                    session = session,
                    onBackToSetup = viewModel::returnToPlayerRegistration,
                    onSetJudgeMode = viewModel::setJudgeSelectionMode,
                    onStartGame = { viewModel.startGameFromLobby() },
                )
            }

            composable(Screen.SongSelect.route) {
                val context = LocalContext.current
                val songPickerLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.GetContent()
                ) { uri ->
                    uri?.let { viewModel.onSongSelected(buildSongFile(context.contentResolver, it)) }
                }

                SongSelectionScreen(
                    team = session.currentTeam,
                    players = session.players,
                    imitator = checkNotNull(session.currentImitator),
                    guesser = checkNotNull(session.currentGuesser),
                    judgePlayer = session.currentJudge,
                    judgeSelectionMode = session.judgeSelectionMode,
                    selectedJudgeId = session.currentJudgePlayerId,
                    roundNumber = roundNumber,
                    totalTurns = session.teams.size * session.totalRoundsPerTeam,
                    selection = songSelection,
                    processingState = processingState,
                    playerState = playerState,
                    onPickSong = { songPickerLauncher.launch("audio/*") },
                    onAnalyze = viewModel::analyzeSelectedSong,
                    onRetryAnalysis = viewModel::retryAnalysis,
                    onReturnToSong = viewModel::showSongChooser,
                    onResumeClipSelection = viewModel::resumeClipSelection,
                    onShowClipEditor = viewModel::showClipChooser,
                    onCancelManualSelection = viewModel::cancelManualClipSelection,
                    onPreviewClip = viewModel::previewClip,
                    onStopPreview = viewModel::stopPreview,
                    onSelectClip = viewModel::selectAlternativeClip,
                    onAdjustClip = viewModel::adjustSelectedClip,
                    onConfirmClip = viewModel::confirmClipSelection,
                    onSelectJudge = viewModel::selectTurnJudge,
                    onRandomJudge = viewModel::selectRandomTurnJudge,
                    onStartRound = viewModel::startRound,
                )
            }

            composable(Screen.PlayForP1.route) {
                val team = session.currentTeam
                PlayForPlayer1Screen(
                    team = team,
                    roundNumber = roundNumber,
                    totalTurns = session.teams.size * session.totalRoundsPerTeam,
                    imitator = checkNotNull(session.currentImitator),
                    guesser = checkNotNull(session.currentGuesser),
                    playerState = playerState,
                    onPlay = viewModel::playReversedClip,
                    onStop = viewModel::stopPlayback,
                    onManualSelection = viewModel::requestManualSelection,
                    onPlayUnfiltered = viewModel::playUnfilteredReversedClip,
                    onNext = {
                        viewModel.stopPlayback()
                        viewModel.enterRecordingPhase()
                    },
                )
            }

            composable(Screen.Record.route) {
                val team = session.currentTeam
                RecordingScreen(
                    team = team,
                    roundNumber = roundNumber,
                    totalTurns = session.teams.size * session.totalRoundsPerTeam,
                    player = checkNotNull(session.currentImitator),
                    guesser = checkNotNull(session.currentGuesser),
                    countdown = countdown,
                    recordingState = recordingState,
                    processingState = processingState,
                    onStartRecording = viewModel::startCountdownThenRecord,
                    onStopRecording = viewModel::stopRecording,
                    onConfirm = viewModel::enterGuessPhase,
                )
            }

            composable(Screen.GuessP2.route) {
                val team = session.currentTeam
                var songAnswer by rememberSaveable { mutableStateOf("") }
                var artistAnswer by rememberSaveable { mutableStateOf("") }

                Player2GuessScreen(
                    team = team,
                    roundNumber = roundNumber,
                    totalTurns = session.teams.size * session.totalRoundsPerTeam,
                    imitator = checkNotNull(session.currentImitator),
                    guesser = checkNotNull(session.currentGuesser),
                    guessTimer = guessTimer,
                    playerState = playerState,
                    songAnswer = songAnswer,
                    artistAnswer = artistAnswer,
                    onSongAnswerChange = { songAnswer = it },
                    onArtistAnswerChange = { artistAnswer = it },
                    onPlayResult = viewModel::playDoubleReversed,
                    onSubmit = { viewModel.submitGuess(songAnswer, artistAnswer) },
                )
            }

            composable(Screen.Scoring.route) {
                ScoringScreen(
                    session = session,
                    onAwardScore = viewModel::awardScore,
                    onPlayOriginal = viewModel::playOriginalClip,
                    onNextRound = viewModel::confirmRoundScore,
                    onEndGame = { showEndGameConfirmation = true },
                )
            }

            composable(Screen.TurnTransition.route) {
                TeamTurnTransitionScreen(
                    session = session,
                    onContinue = viewModel::continueAfterTeamTransition,
                )
            }

            composable(Screen.Leaderboard.route) {
                LeaderboardScreen(
                    session = session,
                    onPlayAgain = viewModel::resetGame,
                )
            }

            composable(Screen.Tutorial.route) {
                TutorialScreen(onBack = { navController.popBackStack() })
            }
        }

        if (activeGameplay) {
            TextButton(
                onClick = { showInterruptionDialog = true },
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
            ) {
                Text("⋯ گزینه‌های نوبت")
            }
        }

        if (showInterruptionDialog && activeGameplay) {
            AlertDialog(
                onDismissRequest = { showInterruptionDialog = false },
                title = { Text("گزینه‌های نوبت") },
                text = {
                    Text("صفحه و پیشرفت نوبت حفظ می‌شود. ادامه، شما را به همین نوبت برمی‌گرداند؛ پایان بازی جداگانه تأیید می‌شود.")
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showInterruptionDialog = false
                            showEndGameConfirmation = true
                        },
                    ) {
                        Text("پایان بازی")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showInterruptionDialog = false }) {
                        Text("ادامه بازی")
                    }
                },
            )
        }

        if (showEndGameConfirmation && activeGameplay) {
            val isScoring = session.phase is GamePhase.Scoring
            AlertDialog(
                onDismissRequest = { showEndGameConfirmation = false },
                title = { Text("پایان بازی؟") },
                text = {
                    Text(
                        if (isScoring) {
                            "نوبت امتیازدهی‌شده ثبت می‌شود و بازی پایان می‌یابد."
                        } else {
                            "بازی پایان می‌یابد؛ نوبت ناتمام فعلی در نتایج ثبت نمی‌شود."
                        }
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showEndGameConfirmation = false
                            viewModel.endGame()
                        },
                    ) {
                        Text("پایان بازی")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showEndGameConfirmation = false }) {
                        Text("ادامه بازی")
                    }
                },
            )
        }
    }
}

sealed class Screen(val route: String) {
    data object Home : Screen("home")
    data object Players : Screen("players")
    data object Lobby : Screen("lobby")
    data object SongSelect : Screen("song_select")
    data object PlayForP1 : Screen("play_p1")
    data object Record : Screen("record")
    data object GuessP2 : Screen("guess_p2")
    data object Scoring : Screen("scoring")
    data object TurnTransition : Screen("turn_transition")
    data object Leaderboard : Screen("leaderboard")
    data object Tutorial : Screen("tutorial")
}

private fun buildSongFile(contentResolver: ContentResolver, uri: android.net.Uri): SongFile {
    val displayName = contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME),
        null,
        null,
        null,
    )?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: "آهنگ انتخابی"

    return SongFile(
        uri = uri,
        displayName = displayName,
        durationMs = 0L,
    )
}
