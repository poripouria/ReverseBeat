// ─────────────────────────────────────────────────────────────────────────────
// app/MainActivity.kt
// Entry point + navigation wiring
// ─────────────────────────────────────────────────────────────────────────────
package com.reversebeat

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.reversebeat.domain.model.GamePhase
import com.reversebeat.domain.model.SongFile
import com.reversebeat.ui.GameViewModel
import com.reversebeat.ui.screens.HomeScreen
import com.reversebeat.ui.screens.LeaderboardScreen
import com.reversebeat.ui.screens.PlayerRegistrationScreen
import com.reversebeat.ui.screens.PlayForPlayer1Screen
import com.reversebeat.ui.screens.Player2GuessScreen
import com.reversebeat.ui.screens.RecordingScreen
import com.reversebeat.ui.screens.ScoringScreen
import com.reversebeat.ui.screens.SongSelectionScreen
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
    val players by viewModel.players.collectAsState()
    val judgeId by viewModel.judgeId.collectAsState()
        val roundNumber = session.currentRound?.roundNumber ?: (session.currentRoundIndex + 1)
    val selectedSong by viewModel.selectedSong.collectAsState()
    val analysisState by viewModel.analysisState.collectAsState()
    val selectedClip by viewModel.selectedClip.collectAsState()
    val manualSelection by viewModel.manualSelection.collectAsState()
    val playerState by viewModel.playerState.collectAsState()
    val recordingState by viewModel.recordingState.collectAsState()
    val processingState by viewModel.processingState.collectAsState()
    val countdown by viewModel.countdown.collectAsState()
    val guessTimer by viewModel.guessTimer.collectAsState()

    LaunchedEffect(session.phase) {
        val route = when (session.phase) {
            is GamePhase.Setup -> Screen.Home.route
            is GamePhase.PlayerRegistration -> Screen.Players.route
            is GamePhase.SongSelection -> Screen.SongSelect.route
            is GamePhase.PlayForPlayer1 -> Screen.PlayForP1.route
            is GamePhase.RecordPlayer1 -> Screen.Record.route
            is GamePhase.Player2Guess -> Screen.GuessP2.route
            is GamePhase.Scoring -> Screen.Scoring.route
            is GamePhase.GameOver -> Screen.Leaderboard.route
            else -> null
        }
        route?.let {
            if (navController.currentDestination?.route != it) {
                navController.navigate(it) { launchSingleTop = true }
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = Screen.Home.route,
        enterTransition = { slideInHorizontally(tween(300)) { it / 4 } + fadeIn(tween(250)) },
        exitTransition = { slideOutHorizontally(tween(250)) { -it / 4 } + fadeOut(tween(200)) },
        popEnterTransition = { slideInHorizontally(tween(300)) { -it / 4 } + fadeIn(tween(250)) },
        popExitTransition = { slideOutHorizontally(tween(250)) { it / 4 } + fadeOut(tween(200)) },
    ) {
        composable(Screen.Home.route) {
            HomeScreen(
                onStartGame = {
                    viewModel.resetGame()
                    navController.navigate(Screen.Players.route)
                },
                onHowToPlay = { navController.navigate(Screen.Tutorial.route) },
            )
        }

        composable(Screen.Players.route) {
            PlayerRegistrationScreen(
                players = players,
                judgeId = judgeId,
                teams = session.teams,
                onAddPlayer = viewModel::addPlayer,
                onRemovePlayer = viewModel::removePlayer,
                onRenamePlayer = viewModel::renamePlayer,
                onSetJudge = viewModel::setJudge,
                onAutoAssign = { viewModel.autoAssignTeams() },
                onNext = { navController.navigate(Screen.SongSelect.route) },
            )
        }

        composable(Screen.SongSelect.route) {
            val songPickerLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.GetContent()
            ) { uri ->
                uri?.let { viewModel.onSongSelected(buildSongFile(it)) }
            }

            SongSelectionScreen(
                team = session.currentTeam,
                    roundNumber = roundNumber,
                selectedSong = selectedSong,
                analysisState = analysisState,
                selectedClip = selectedClip,
                manualSelectionEnabled = manualSelection,
                onPickSong = { songPickerLauncher.launch("audio/*") },
                onPreviewClip = viewModel::previewClip,
                onSelectClip = viewModel::selectAlternativeClip,
                onRetry = viewModel::retryAnalysis,
                onStartRound = viewModel::startRound,
            )
        }

        composable(Screen.PlayForP1.route) {
            val team = session.currentTeam
            PlayForPlayer1Screen(
                team = team,
                    roundNumber = roundNumber,
                player1 = team.player1!!,
                playerState = playerState,
                onPlay = viewModel::playReversedClip,
                onStop = viewModel::stopPlayback,
                onManualSelection = viewModel::requestManualSelection,
                onPlayUnfiltered = viewModel::playUnfilteredReversedClip,
                onNext = {
                    viewModel.stopPlayback()
                    navController.navigate(Screen.Record.route)
                },
            )
        }

        composable(Screen.Record.route) {
            val team = session.currentTeam
            RecordingScreen(
                team = team,
                    roundNumber = roundNumber,
                player = team.player1!!,
                countdown = countdown,
                recordingState = recordingState,
                processingState = processingState,
                onStartRecording = viewModel::startCountdownThenRecord,
                onStopRecording = viewModel::stopRecording,
                onConfirm = { navController.navigate(Screen.GuessP2.route) },
            )
        }

        composable(Screen.GuessP2.route) {
            val team = session.currentTeam

            var songAnswer by remember { mutableStateOf("") }
            var artistAnswer by remember { mutableStateOf("") }

            LaunchedEffect(Unit) { viewModel.startGuessTimer() }

            Player2GuessScreen(
                team = team,
                    roundNumber = roundNumber,
                player2 = team.player2!!,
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
                onEndGame = viewModel::endGame,
            )
        }

        composable(Screen.Leaderboard.route) {
            LeaderboardScreen(
                session = session,
                onPlayAgain = {
                    viewModel.resetGame()
                    navController.navigate(Screen.Home.route) { popUpTo(0) }
                },
            )
        }

        composable(Screen.Tutorial.route) {
            TutorialScreen(onBack = { navController.popBackStack() })
        }
    }
}

sealed class Screen(val route: String) {
    data object Home : Screen("home")
    data object Players : Screen("players")
    data object SongSelect : Screen("song_select")
    data object PlayForP1 : Screen("play_p1")
    data object Record : Screen("record")
    data object GuessP2 : Screen("guess_p2")
    data object Scoring : Screen("scoring")
    data object Leaderboard : Screen("leaderboard")
    data object Tutorial : Screen("tutorial")
}

private fun buildSongFile(uri: android.net.Uri): SongFile =
    SongFile(
        uri = uri,
        displayName = uri.lastPathSegment ?: "آهنگ انتخابی",
        durationMs = 0L,
    )
