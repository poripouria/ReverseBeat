// ─────────────────────────────────────────────────────────────────────────────
// app/MainActivity.kt
// Entry point + navigation wiring
// ─────────────────────────────────────────────────────────────────────────────
package com.reversebeat

import android.Manifest
import android.app.Activity
import android.content.ContentResolver
import android.content.pm.PackageManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import com.reversebeat.ui.screens.RoleHandoffScreen
import com.reversebeat.ui.screens.RoundResultScreen
import com.reversebeat.ui.screens.ScoringScreen
import com.reversebeat.ui.screens.SongSelectionScreen
import com.reversebeat.ui.screens.TeamTurnTransitionScreen
import com.reversebeat.ui.screens.TutorialScreen
import com.reversebeat.ui.components.GhostButton
import com.reversebeat.ui.components.PrimaryButton
import com.reversebeat.ui.theme.RbBackground
import com.reversebeat.ui.theme.RbTextPrimary
import com.reversebeat.ui.theme.RbTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            RbTheme {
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
    val roundNumber = session.currentTeamRoundNumber
    val songSelection by viewModel.songSelection.collectAsState()
    val playerState by viewModel.playerState.collectAsState()
    val recordingState by viewModel.recordingState.collectAsState()
    val processingState by viewModel.processingState.collectAsState()
    val countdown by viewModel.countdown.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsState()
    val hostActivity = LocalContext.current as? Activity

    DisposableEffect(lifecycleOwner, recordingState.isRecording) {
        val observer = LifecycleEventObserver { _, event ->
            if (
                event == Lifecycle.Event.ON_STOP &&
                recordingState.isRecording &&
                hostActivity?.isChangingConfigurations != true
            ) {
                viewModel.stopRecording(interrupted = true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(session.id, session.phase) {
        val route = when (session.phase) {
            is GamePhase.Setup -> Screen.Home.route
            is GamePhase.PlayerRegistration -> Screen.Players.route
            is GamePhase.Lobby -> Screen.Lobby.route
            is GamePhase.SongSelection -> Screen.SongSelect.route
            is GamePhase.ImitatorHandoff -> Screen.ImitatorHandoff.route
            is GamePhase.PlayForPlayer1 -> Screen.PlayForP1.route
            is GamePhase.RecordPlayer1 -> Screen.Record.route
            is GamePhase.GuesserHandoff -> Screen.GuesserHandoff.route
            is GamePhase.Player2Guess -> Screen.GuessP2.route
            is GamePhase.JudgeHandoff -> Screen.JudgeHandoff.route
            is GamePhase.Scoring -> Screen.Scoring.route
            is GamePhase.RoundResult -> Screen.RoundResult.route
            is GamePhase.BetweenRounds -> Screen.TurnTransition.route
            is GamePhase.GameOver -> Screen.Leaderboard.route
            else -> null
        }
        route?.let {
            if (currentRoute != it) {
                val leavingResultsForSetup = currentRoute == Screen.Leaderboard.route &&
                    (it == Screen.Players.route || it == Screen.Lobby.route)
                if (leavingResultsForSetup) setupStackCleared = false
                navController.navigate(it) {
                    launchSingleTop = true
                    when {
                        leavingResultsForSetup -> {
                            popUpTo(navController.graph.id) { inclusive = false }
                        }
                        it == Screen.Home.route -> {
                            navController.currentDestination?.id?.let { destinationId ->
                                popUpTo(destinationId) { inclusive = true }
                            }
                        }
                        session.hasStartedGameplay && !setupStackCleared -> {
                            popUpTo(navController.graph.id) { inclusive = false }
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
    val invalidActiveTurn = session.hasStartedGameplay && !session.isGameplayRouteResolvable
    val canRecoverConfirmedSelection = session.rounds.isEmpty() &&
        session.isCurrentTurnResolvable &&
        songSelection.selectedSong != null &&
        songSelection.selectedClip != null &&
        songSelection.isClipConfirmed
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
        if (invalidActiveTurn) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(RbBackground)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "وضعیت این نوبت معتبر نیست. انتخاب آهنگ و کلیپ تأییدشده حفظ شده است.",
                    color = RbTextPrimary,
                    textAlign = TextAlign.Center,
                )
                androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))
                if (canRecoverConfirmedSelection) {
                    PrimaryButton(
                        "بازگشت به آهنگ و کلیپ تأییدشده",
                        onClick = { viewModel.recoverToConfirmedSongSelection() },
                    )
                }
                GhostButton("بازنشانی بازی", onClick = viewModel::resetGame)
            }
        } else {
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
                    onSetRoundsPerTeam = viewModel::setRoundsPerTeam,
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
                    totalTurns = session.totalRoundsPerTeam,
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
                    totalTurns = session.totalRoundsPerTeam,
                    imitator = checkNotNull(session.currentImitator),
                    guesser = checkNotNull(session.currentGuesser),
                    playerState = playerState,
                    processingState = processingState,
                    onPlay = viewModel::playReversedClip,
                    onPause = viewModel::pausePlayback,
                    onResume = viewModel::resumePlayback,
                    onManualSelection = viewModel::requestManualSelection,
                    onPlayUnfiltered = viewModel::playUnfilteredReversedClip,
                    onNext = viewModel::enterRecordingPhase,
                )
            }

            composable(Screen.ImitatorHandoff.route) {
                val phase = session.phase as? GamePhase.ImitatorHandoff ?: return@composable
                RoleHandoffScreen(
                    team = phase.team,
                    roundNumber = roundNumber,
                    totalTurns = session.totalRoundsPerTeam,
                    player = checkNotNull(session.currentImitator),
                    role = "نقش تقلیدکننده",
                    instruction = "گوشی را فقط پس از آماده‌شدن به این بازیکن بدهید. " +
                        "او صدای چالش را می‌شنود و سپس آن را تقلید می‌کند؛ نام آهنگ پنهان می‌ماند.",
                    continueLabel = "من آماده‌ام · نمایش چالش",
                    onContinue = viewModel::beginImitationStage,
                )
            }

            composable(Screen.Record.route) {
                val team = session.currentTeam
                val context = LocalContext.current
                val activity = context as? Activity
                var microphonePermissionDeniedPermanently by
                    rememberSaveable(session.id) { mutableStateOf(false) }
                var microphonePermissionRequestCount by
                    rememberSaveable(session.id) { mutableStateOf(0) }
                val microphonePermissionGranted =
                    lifecycleState.isAtLeast(Lifecycle.State.RESUMED) &&
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO,
                        ) == PackageManager.PERMISSION_GRANTED
                LaunchedEffect(microphonePermissionGranted) {
                    if (microphonePermissionGranted) {
                        microphonePermissionDeniedPermanently = false
                        microphonePermissionRequestCount = 0
                    }
                }
                val shouldShowMicrophoneRationale = !microphonePermissionGranted &&
                    activity?.let {
                        ActivityCompat.shouldShowRequestPermissionRationale(
                            it,
                            Manifest.permission.RECORD_AUDIO,
                        )
                    } == true
                val microphonePermissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    if (granted) {
                        microphonePermissionDeniedPermanently = false
                        viewModel.startCountdownThenRecord()
                    } else {
                        microphonePermissionDeniedPermanently =
                            microphonePermissionRequestCount > 1 &&
                                activity?.let {
                                    !ActivityCompat.shouldShowRequestPermissionRationale(
                                        it,
                                        Manifest.permission.RECORD_AUDIO,
                                    )
                                } == true
                    }
                }
                RecordingScreen(
                    team = team,
                    roundNumber = roundNumber,
                    totalTurns = session.totalRoundsPerTeam,
                    player = checkNotNull(session.currentImitator),
                    guesser = checkNotNull(session.currentGuesser),
                    countdown = countdown,
                    recordingState = recordingState,
                    processingState = processingState,
                    playerState = playerState,
                    microphonePermissionGranted = microphonePermissionGranted,
                    microphonePermissionDeniedPermanently = microphonePermissionDeniedPermanently,
                    shouldShowMicrophoneRationale = shouldShowMicrophoneRationale,
                    onStartRecording = {
                        if (microphonePermissionGranted) {
                            viewModel.startCountdownThenRecord()
                        } else if (
                            microphonePermissionRequestCount > 0 &&
                            !shouldShowMicrophoneRationale
                        ) {
                            microphonePermissionDeniedPermanently = true
                        } else {
                            microphonePermissionRequestCount++
                            microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onStopRecording = { viewModel.stopRecording() },
                    onReviewRecording = viewModel::reviewRecording,
                    onPausePlayback = viewModel::pausePlayback,
                    onResumePlayback = viewModel::resumePlayback,
                    onRetake = viewModel::retakeRecording,
                    onRetryProcessing = viewModel::retryRecordingProcessing,
                    onOpenAppSettings = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                            },
                        )
                    },
                    onAcceptRecording = viewModel::acceptRecording,
                )
            }

            composable(Screen.GuesserHandoff.route) {
                val phase = session.phase as? GamePhase.GuesserHandoff ?: return@composable
                RoleHandoffScreen(
                    team = phase.team,
                    roundNumber = roundNumber,
                    totalTurns = session.totalRoundsPerTeam,
                    player = checkNotNull(session.currentGuesser),
                    role = "نقش حدس‌زن",
                    instruction = "گوشی را به حدس‌زن بدهید. نام آهنگ و هنرمند تا زمان ثبت حدس پنهان است.",
                    continueLabel = "من آماده‌ام · شروع حدس",
                    onContinue = viewModel::beginGuessPhase,
                )
            }

            composable(Screen.GuessP2.route) {
                val team = session.currentTeam
                var songAnswer by rememberSaveable { mutableStateOf("") }
                var artistAnswer by rememberSaveable { mutableStateOf("") }

                Player2GuessScreen(
                    team = team,
                    roundNumber = roundNumber,
                    totalTurns = session.totalRoundsPerTeam,
                    imitator = checkNotNull(session.currentImitator),
                    guesser = checkNotNull(session.currentGuesser),
                    playerState = playerState,
                    songAnswer = songAnswer,
                    artistAnswer = artistAnswer,
                    onSongAnswerChange = { songAnswer = it },
                    onArtistAnswerChange = { artistAnswer = it },
                    onPlayResult = viewModel::playDoubleReversed,
                    onPausePlayback = viewModel::pausePlayback,
                    onResumePlayback = viewModel::resumePlayback,
                    onSubmit = { viewModel.submitGuess(songAnswer, artistAnswer) },
                )
            }

            composable(Screen.JudgeHandoff.route) {
                val phase = session.phase as? GamePhase.JudgeHandoff ?: return@composable
                val judge = checkNotNull(
                    session.currentRound?.judgePlayerId?.let(session::playerById),
                )
                RoleHandoffScreen(
                    team = phase.team,
                    roundNumber = roundNumber,
                    totalTurns = session.totalRoundsPerTeam,
                    player = judge,
                    role = "نقش داور",
                    instruction = "حدس ثبت شده است. داور باید پاسخ را با آهنگ اصلی بررسی کند و امتیاز نوبت را انتخاب کند.",
                    continueLabel = "من داورم · بررسی پاسخ",
                    onContinue = viewModel::beginJudging,
                )
            }

            composable(Screen.Scoring.route) {
                ScoringScreen(
                    session = session,
                    playerState = playerState,
                    onUpdateScoreBreakdown = viewModel::updateScoreBreakdown,
                    onPlayOriginal = viewModel::playOriginalClip,
                    onPausePlayback = viewModel::pausePlayback,
                    onResumePlayback = viewModel::resumePlayback,
                    onConfirmScore = viewModel::confirmRoundScore,
                    onEndGame = { showEndGameConfirmation = true },
                )
            }

            composable(Screen.RoundResult.route) {
                RoundResultScreen(
                    session = session,
                    onContinue = viewModel::advanceAfterRoundResult,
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
                    onRematch = { viewModel.prepareRematch() },
                    onNewGameSetup = { viewModel.prepareNewGameSetup() },
                )
            }

            composable(Screen.Tutorial.route) {
                TutorialScreen(onBack = { navController.popBackStack() })
            }
        }
        }

        if (activeGameplay && !invalidActiveTurn) {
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
            val gameWillBeComplete = session.isGameOver ||
                (isScoring && session.willBeGameOverAfterCompleting(session.currentRound))
            AlertDialog(
                onDismissRequest = { showEndGameConfirmation = false },
                title = { Text("پایان بازی؟") },
                text = {
                    Text(
                        when {
                            gameWillBeComplete && isScoring ->
                                "با ثبت امتیاز فعلی، همهٔ نوبت‌های برنامه‌ریزی‌شده کامل می‌شوند و نتیجهٔ نهایی نمایش داده می‌شود."
                            gameWillBeComplete ->
                                "همهٔ نوبت‌های برنامه‌ریزی‌شده کامل شده‌اند؛ نتیجهٔ نهایی نمایش داده می‌شود."
                            isScoring ->
                                "امتیاز فعلی داور برای این نوبت ثبت می‌شود؛ بازی پیش از تکمیل همهٔ نوبت‌ها پایان می‌یابد."
                            session.phase is GamePhase.RoundResult ->
                                "نتیجهٔ تکمیل‌شده حفظ می‌شود؛ بازی پیش از تکمیل همهٔ نوبت‌ها پایان می‌یابد."
                            else ->
                                "بازی زودتر از موعد پایان می‌یابد؛ نوبت ناتمام فعلی در نتایج ثبت نمی‌شود."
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
                        Text(if (gameWillBeComplete) "نمایش نتیجهٔ نهایی" else "پایان زودهنگام")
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
    data object ImitatorHandoff : Screen("imitator_handoff")
    data object PlayForP1 : Screen("play_p1")
    data object Record : Screen("record")
    data object GuesserHandoff : Screen("guesser_handoff")
    data object GuessP2 : Screen("guess_p2")
    data object JudgeHandoff : Screen("judge_handoff")
    data object Scoring : Screen("scoring")
    data object RoundResult : Screen("round_result")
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
