// ─────────────────────────────────────────────────────────────────────────────
// ui/screens/Screens.kt
// HomeScreen, RecordingScreen, and LeaderboardScreen
// ─────────────────────────────────────────────────────────────────────────────
package com.reversebeat.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reversebeat.BuildConfig
import com.reversebeat.domain.model.AudioPlayerState
import com.reversebeat.domain.model.GameSession
import com.reversebeat.domain.model.Player
import com.reversebeat.domain.model.RecordingState
import com.reversebeat.domain.model.Team
import com.reversebeat.domain.model.TeamStanding
import com.reversebeat.domain.model.UiState
import com.reversebeat.ui.components.ConfettiOverlay
import com.reversebeat.ui.components.GhostButton
import com.reversebeat.ui.components.GlassCard
import com.reversebeat.ui.components.LeaderboardRow
import com.reversebeat.ui.components.PersistentBottomBar
import com.reversebeat.ui.components.PlayerIdentityLabel
import com.reversebeat.ui.components.PrimaryButton
import com.reversebeat.ui.components.ScreenHeader
import com.reversebeat.ui.components.TeamBadge
import com.reversebeat.ui.components.WaveformVisualizer
import com.reversebeat.ui.theme.RbAccentCyan
import com.reversebeat.ui.theme.RbAccentPurple
import com.reversebeat.ui.theme.RbBackground
import com.reversebeat.ui.theme.RbBorder
import com.reversebeat.ui.theme.RbGold
import com.reversebeat.ui.theme.RbGreen
import com.reversebeat.ui.theme.RbRadius
import com.reversebeat.ui.theme.RbRed
import com.reversebeat.ui.theme.RbTextMuted
import com.reversebeat.ui.theme.RbTextPrimary

// ── HomeScreen ────────────────────────────────────────────────────────────────
@Composable
fun HomeScreen(
    onStartGame: () -> Unit,
    onHowToPlay: () -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RbBackground),
    ) {
        DecorativeOrbs()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(600)) + slideInVertically(
                    tween(600), initialOffsetY = { -40 }
                ),
            ) {
                AppLogo()
            }

            Spacer(Modifier.height(32.dp))

            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(800, delayMillis = 200)) + slideInVertically(
                    tween(600, delayMillis = 200), initialOffsetY = { 40 }
                ),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Reverse Beat",
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Bold,
                        color = RbTextPrimary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "آهنگ رو برعکس بشنو · تقلید کن · حدس بزن!",
                        fontSize = 16.sp,
                        color = RbTextMuted,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Spacer(Modifier.height(48.dp))

            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(900, delayMillis = 400)),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    PrimaryButton(
                        text = "🎮 شروع بازی",
                        onClick = onStartGame,
                    )
                    GhostButton(
                        text = "📖 آموزش بازی",
                        onClick = onHowToPlay,
                    )
                }
            }
        }

        Text(
            text = "v${BuildConfig.VERSION_NAME} · بازی دورهمی · حداقل ۴ بازیکن",
            fontSize = 12.sp,
            color = RbTextMuted.copy(alpha = 0.6f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp),
        )
    }
}

@Composable
private fun AppLogo() {
    val infiniteTransition = rememberInfiniteTransition(label = "logo")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            tween(2000, easing = EaseInOut),
            RepeatMode.Reverse,
        ),
        label = "pulse",
    )

    Box(
        modifier = Modifier
            .size(100.dp)
            .scale(pulse)
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(RbAccentPurple, RbAccentCyan),
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = "🎵", fontSize = 48.sp)
    }
}

@Composable
private fun DecorativeOrbs() {
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .size(220.dp)
                .offset(x = (-70).dp, y = (-70).dp)
                .blur(90.dp)
                .clip(CircleShape)
                .background(RbAccentPurple.copy(alpha = 0.22f))
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(240.dp)
                .offset(x = 70.dp, y = 70.dp)
                .blur(90.dp)
                .clip(CircleShape)
                .background(RbAccentCyan.copy(alpha = 0.18f))
        )
    }
}

// ── RecordingScreen ───────────────────────────────────────────────────────────
@Composable
fun RecordingScreen(
    team: Team,
    roundNumber: Int,
    totalTurns: Int,
    player: Player,
    guesser: Player,
    countdown: Int,
    recordingState: RecordingState,
    processingState: UiState<String>,
    playerState: AudioPlayerState,
    microphonePermissionGranted: Boolean,
    microphonePermissionDeniedPermanently: Boolean,
    shouldShowMicrophoneRationale: Boolean,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onReviewRecording: () -> Unit,
    onPausePlayback: () -> Unit,
    onResumePlayback: () -> Unit,
    onRetake: () -> Unit,
    onRetryProcessing: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onAcceptRecording: () -> Unit,
) {
    var showRetakeConfirmation by rememberSaveable { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RbBackground),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp)
                .padding(bottom = 80.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(24.dp))
            TeamBadge(team = team, roundNumber = roundNumber, totalTurns = totalTurns)
            Spacer(Modifier.height(8.dp))
            ScreenHeader(
                title = "🎙 ضبط تقلید",
                subtitle = "بازیکن فعال: ${player.name}",
            )

            Spacer(Modifier.height(14.dp))
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column {
                        Text("تقلیدکننده", color = RbAccentPurple, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        PlayerIdentityLabel(player)
                    }
                    Column {
                        Text("حدس‌زن بعدی", color = RbTextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        PlayerIdentityLabel(guesser)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "صدایت ضبط می‌شود و پس از تأیید، حدس‌زن به نسخهٔ معکوس‌شدهٔ آن گوش می‌دهد. " +
                        "برای پایان، دکمهٔ «توقف» را بزن.",
                    color = RbTextMuted,
                    fontSize = 12.sp,
                )
            }
            Spacer(Modifier.height(16.dp))

            // ── Studio Recording Card ─────────────────────────────────────────
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                ) {
                    AnimatedContent(
                        targetState = when {
                            countdown > 0 -> countdown.toString()
                            processingState is UiState.Loading -> "…"
                            recordingState.errorMessage != null -> "!"
                            recordingState.isComplete -> "✓"
                            recordingState.isRecording -> "🎙"
                            else -> "READY"
                        },
                        label = "countdown",
                    ) { state ->
                        Text(
                            text = state,
                            fontSize = if (state.length == 1 && state[0].isDigit()) 64.sp else 44.sp,
                            color = if (recordingState.isRecording) RbRed else RbAccentPurple,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    Text(
                        text = when {
                            countdown > 0 -> "آماده شو؛ شمارش معکوس…"
                            recordingState.isRecording ->
                                "● در حال ضبط · ${recordingState.durationMs / 1000}s · برای پایان، توقف را بزن"
                            processingState is UiState.Loading -> "در حال پردازش و آماده‌سازی ضبط…"
                            recordingState.errorMessage != null -> recordingState.errorMessage
                            processingState is UiState.Error -> processingState.message
                            recordingState.isComplete && processingState is UiState.Success ->
                                "✓ ضبط ذخیره شد و آمادهٔ بازبینی است."
                            recordingState.isComplete -> "ضبط ذخیره شده است."
                            else -> "برای شروع، دکمهٔ شروع ضبط را بزن."
                        },
                        color = when {
                            recordingState.isRecording || recordingState.errorMessage != null ||
                                processingState is UiState.Error -> RbRed
                            recordingState.isComplete && processingState is UiState.Success -> RbGreen
                            else -> RbTextMuted
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )

                    Spacer(Modifier.height(16.dp))

                    WaveformVisualizer(
                        waveformData = recordingState.waveformData,
                        isActive = recordingState.isRecording,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp),
                    )
                    if (recordingState.isComplete && recordingState.durationMs > 0L) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "مدت ضبط: ${recordingState.durationMs / 1000} ثانیه",
                            color = RbTextMuted,
                            fontSize = 12.sp,
                        )
                    }
                }
            }

            if (!microphonePermissionGranted) {
                Spacer(Modifier.height(12.dp))
                GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = RbGold.copy(alpha = 0.5f)) {
                    Text("⚠️ برای ضبط، دسترسی میکروفون لازم است.", color = RbTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    if (microphonePermissionDeniedPermanently) {
                        Spacer(Modifier.height(4.dp))
                        Text("دسترسی رد شده است؛ آن را از تنظیمات برنامه فعال کنید.", color = RbTextMuted, fontSize = 12.sp)
                        Spacer(Modifier.height(8.dp))
                        GhostButton("باز کردن تنظیمات برنامه", onClick = onOpenAppSettings)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            when {
                countdown > 0 -> {
                    Text("آماده‌سازی…", color = RbTextMuted, fontSize = 13.sp)
                }
                recordingState.isRecording -> {
                    GhostButton(
                        text = "⏹ توقف و بازبینی",
                        onClick = onStopRecording,
                    )
                }
                processingState is UiState.Loading -> {
                    CircularProgressIndicator(color = RbAccentPurple, modifier = Modifier.height(24.dp))
                    Text("در حال پردازش ضبط…", color = RbTextMuted, fontSize = 12.sp)
                }
                recordingState.isComplete -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GhostButton(
                            text = when {
                                playerState.isPlaying -> "⏸ مکث بازبینی"
                                playerState.isPaused -> "▶ ادامه بازبینی"
                                playerState.isCompleted -> "↩ بازبینی دوباره"
                                else -> "▶ بازبینی ضبط"
                            },
                            onClick = when {
                                playerState.isPlaying -> onPausePlayback
                                playerState.isPaused -> onResumePlayback
                                else -> onReviewRecording
                            },
                            enabled = !playerState.isLoading,
                            modifier = Modifier.weight(1f),
                        )
                        GhostButton(
                            text = "↻ ضبط مجدد",
                            onClick = { showRetakeConfirmation = true },
                            enabled = processingState !is UiState.Loading && !playerState.isPlaying,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                else -> {
                    PrimaryButton(
                        text = if (!microphonePermissionGranted) "🎙 اعطای مجوز میکروفون و شروع" else "⏺ شروع ضبط",
                        onClick = onStartRecording,
                        enabled = countdown == 0 && !playerState.isLoading,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
        }

        // ── Sticky Persistent Bottom Action Bar ─────────────────────────────────
        PersistentBottomBar(
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            PrimaryButton(
                text = "تأیید ضبط و تحویل گوشی به حدس‌زن →",
                onClick = onAcceptRecording,
                enabled = recordingState.isComplete &&
                    processingState is UiState.Success &&
                    !playerState.isPlaying &&
                    !playerState.isLoading,
            )
        }

        if (showRetakeConfirmation) {
            AlertDialog(
                onDismissRequest = { showRetakeConfirmation = false },
                title = { Text("ضبط مجدد؟", color = RbTextPrimary, fontWeight = FontWeight.Bold) },
                text = { Text("ضبط فعلی جایگزین می‌شود. آیا از ضبط دوباره مطمئن هستید؟", color = RbTextMuted) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showRetakeConfirmation = false
                            onRetake()
                        },
                    ) {
                        Text("ضبط تازه", color = RbRed, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showRetakeConfirmation = false }) {
                        Text("نگه‌داشتن ضبط", color = RbTextMuted)
                    }
                },
            )
        }
    }
}

// ── LeaderboardScreen ─────────────────────────────────────────────────────────
@Composable
fun LeaderboardScreen(
    session: GameSession,
    onRematch: () -> Unit,
    onNewGameSetup: () -> Unit,
) {
    val standings = session.teamStandings()
    val leaders = session.leadingTeams()
    val isTied = leaders.size > 1
    val statistics = session.resultStatistics
    var expandedRoundKey by rememberSaveable(session.id) { mutableStateOf<String?>(null) }
    var showPlayerStatistics by rememberSaveable(session.id) { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize().background(RbBackground)) {
        if (!session.isEarlyTermination && leaders.size == 1) ConfettiOverlay()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp)
                .padding(bottom = 90.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(32.dp))

            Text("🎉", fontSize = 56.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                when {
                    session.isEarlyTermination -> "پایان زودهنگام بازی"
                    else -> "بازی با موفقیت پایان یافت!"
                },
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = RbTextPrimary,
            )
            Text(
                if (session.isEarlyTermination) "نتایج موقت بر اساس نوبت‌های تکمیل‌شده" else "جدول نتایج نهایی",
                fontSize = 14.sp,
                color = RbTextMuted,
            )

            Spacer(Modifier.height(20.dp))

            // ── Winner / Leader Card ──────────────────────────────────────────
            if (leaders.isNotEmpty()) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = if (isTied) RbGold.copy(alpha = 0.6f) else RbAccentPurple.copy(alpha = 0.5f),
                    elevated = true,
                ) {
                    Text(
                        when {
                            session.isEarlyTermination && isTied -> "تساوی فعلی"
                            session.isEarlyTermination -> "پیشتاز فعلی"
                            isTied -> "🤝 تساوی در صدر جدول"
                            else -> "🏆 برندهٔ مسابقه"
                        },
                        color = RbGold,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))
                    leaders.forEach { (team, score) ->
                        val standing = standings.first { it.team.id == team.id }
                        LeaderboardRow(
                            rank = standing.rank,
                            team = team,
                            players = session.playersFor(team),
                            score = score,
                            supportingText = standing.resultDetails(session.totalRoundsPerTeam),
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // ── Full Leaderboard Table ─────────────────────────────────────────
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("جدول کل امتیازها", color = RbTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))

                standings.forEachIndexed { index, standing ->
                    LeaderboardRow(
                        rank = standing.rank,
                        team = standing.team,
                        players = session.playersFor(standing.team),
                        score = standing.score,
                        supportingText = standing.resultDetails(session.totalRoundsPerTeam),
                    )
                    if (index < standings.size - 1) {
                        HorizontalDivider(color = RbBorder, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 8.dp))
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // ── Game Statistics Card ──────────────────────────────────────────
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("📊 آمار کلی بازی", color = RbTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("نوبت‌های تکمیل‌شده:", color = RbTextMuted, fontSize = 13.sp)
                    Text("${statistics.completedTurns} از ${statistics.plannedTurns}", color = RbTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("چرخه‌های کامل:", color = RbTextMuted, fontSize = 13.sp)
                    Text("${statistics.completedCycles} از ${statistics.plannedCycles}", color = RbTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                HorizontalDivider(color = RbBorder, modifier = Modifier.padding(vertical = 8.dp))
                Text(
                    "امتیاز از عنوان: ${statistics.titlePoints} · " +
                        "از هنرمند: ${statistics.artistPoints} · " +
                        "از اجرای بخش: ${statistics.excerptPerformancePoints}",
                    color = RbTextMuted,
                    fontSize = 12.sp,
                )
            }

            Spacer(Modifier.height(16.dp))
        }

        // ── Sticky Persistent Bottom Action Bar ─────────────────────────────────
        PersistentBottomBar(
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            GhostButton(
                text = "🎮 بازی جدید",
                onClick = onNewGameSetup,
                modifier = Modifier.weight(1f),
            )
            PrimaryButton(
                text = "🔄 بازی مجدد با همین تیم‌ها",
                onClick = onRematch,
                modifier = Modifier.weight(2f),
            )
        }
    }
}

private fun TeamStanding.resultDetails(totalRoundsPerTeam: Int): String = buildString {
    append("نوبت‌ها: $completedTurns از $totalRoundsPerTeam")
    averagePointsPerCompletedTurn?.let {
        append(" · میانگین: ${String.format(java.util.Locale.ROOT, "%.1f", it)}")
    }
}
