// ─────────────────────────────────────────────────────────────────────────────
// ui/screens/HomeScreen.kt
// Animated home screen with glassmorphism style
// ─────────────────────────────────────────────────────────────────────────────
package com.reversebeat.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.Alignment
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
import com.reversebeat.domain.model.*
import com.reversebeat.ui.components.*
import com.reversebeat.ui.theme.*

@Composable
fun HomeScreen(
    onStartGame: () -> Unit,
    onHowToPlay: () -> Unit,
) {
    // Entrance animation
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RbBackground),
    ) {
        // ── Decorative blurred orbs ──────────────────────────────
        DecorativeOrbs()

        // ── Content ──────────────────────────────────────────────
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
                        fontSize = 36.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = RbTextPrimary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "آهنگ رو برعکس بشنو · حدس بزن!",
                        fontSize = 16.sp,
                        color = RbTextMuted,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Spacer(Modifier.height(56.dp))

            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(900, delayMillis = 400)),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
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

        // Version tag
        Text(
            text = "v${BuildConfig.VERSION_NAME} · حداقل ۴ بازیکن",
            fontSize = 12.sp,
            color = RbTextMuted.copy(alpha = 0.5f),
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
        targetValue = 1.05f,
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
        Text(text = "🎵", fontSize = 44.sp)
    }
}

@Composable
private fun DecorativeOrbs() {
    Box(modifier = Modifier.fillMaxSize()) {
        // Top-left orb
        Box(
            modifier = Modifier
                .size(200.dp)
                .offset(x = (-60).dp, y = (-60).dp)
                .blur(80.dp)
                .clip(CircleShape)
                .background(RbAccentPurple.copy(alpha = 0.25f))
        )
        // Bottom-right orb
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(220.dp)
                .offset(x = 60.dp, y = 60.dp)
                .blur(80.dp)
                .clip(CircleShape)
                .background(RbAccentCyan.copy(alpha = 0.20f))
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// ui/screens/RecordingScreen.kt
// ─────────────────────────────────────────────────────────────────────────────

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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RbBackground)
            .padding(horizontal = 20.dp)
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

        Spacer(Modifier.height(12.dp))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("تقلیدکننده", color = RbAccentPurple, fontSize = 11.sp)
            PlayerIdentityLabel(player)
            Spacer(Modifier.height(8.dp))
            Text("حدس‌زن بعدی", color = RbTextMuted, fontSize = 11.sp)
            PlayerIdentityLabel(guesser)
            Spacer(Modifier.height(10.dp))
            Text(
                "صدایت ضبط می‌شود و پس از تأیید، حدس‌زن به آن گوش می‌دهد. " +
                    "ضبط با زدن «توقف» تمام می‌شود؛ محدودیت زمانی خودکار وجود ندارد.",
                color = RbTextPrimary,
                fontSize = 13.sp,
            )
        }
        Spacer(Modifier.height(20.dp))

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            ) {
                AnimatedContent(
                    targetState = when {
                        countdown > 0 -> countdown.toString()
                        processingState is UiState.Loading -> "…"
                        recordingState.errorMessage != null -> "!"
                        recordingState.isComplete -> "✓"
                        recordingState.isRecording -> "🎙"
                        else -> "آماده"
                    },
                    label = "countdown",
                ) { state ->
                    Text(
                        text = state,
                        fontSize = if (state.length == 1 && state[0].isDigit()) 56.sp else 42.sp,
                        color = if (recordingState.isRecording) RbRed else RbAccentPurple,
                        fontWeight = FontWeight.Bold,
                    )
                }

                Spacer(Modifier.height(8.dp))

                Text(
                    text = when {
                        countdown > 0 -> "آماده شو؛ شمارش سه‌مرحله‌ای"
                        recordingState.isRecording ->
                            "● در حال ضبط · ${recordingState.durationMs / 1000}s · برای پایان توقف را بزن"
                        processingState is UiState.Loading -> "در حال ذخیره و آماده‌سازی ضبط…"
                        recordingState.errorMessage != null -> recordingState.errorMessage
                        processingState is UiState.Error -> processingState.message
                        recordingState.isComplete && recordingState.wasInterrupted ->
                            "ضبط هنگام خروج موقت برنامه متوقف شد؛ فایل برای بازبینی حفظ شده است."
                        recordingState.isComplete && processingState is UiState.Success ->
                            "ضبط ذخیره و برای بازبینی آماده است."
                        recordingState.isComplete -> "ضبط ذخیره شده است."
                        else -> "برای آغاز، ضبط را شروع کن."
                    },
                    color = when {
                        recordingState.isRecording || recordingState.errorMessage != null ||
                            processingState is UiState.Error -> RbRed
                        recordingState.isComplete && processingState is UiState.Success -> RbGreen
                        else -> RbTextMuted
                    },
                    fontSize = 13.sp,
                )

                Spacer(Modifier.height(20.dp))

                WaveformVisualizer(
                    waveformData = recordingState.waveformData,
                    isActive = recordingState.isRecording,
                    modifier = Modifier.fillMaxWidth().height(60.dp),
                )
                if (recordingState.isComplete && recordingState.durationMs > 0L) {
                    Text(
                        "مدت ضبط: ${recordingState.durationMs / 1000}s",
                        color = RbTextMuted,
                        fontSize = 12.sp,
                    )
                }
            }
        }

        if (!microphonePermissionGranted) {
            Spacer(Modifier.height(12.dp))
            GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = RbGold.copy(alpha = 0.5f)) {
                Text("برای ضبط، دسترسی میکروفون لازم است.", color = RbTextPrimary, fontSize = 13.sp)
                if (microphonePermissionDeniedPermanently) {
                    Text(
                        "دسترسی رد شده است؛ آن را از تنظیمات برنامه فعال کنید.",
                        color = RbTextMuted,
                        fontSize = 12.sp,
                    )
                    GhostButton("باز کردن تنظیمات برنامه", onClick = onOpenAppSettings)
                } else {
                    Text(
                        if (shouldShowMicrophoneRationale) {
                            "برای ضبط تقلید، اجازهٔ میکروفون را بدهید."
                        } else {
                            "درخواست مجوز فقط هنگام شروع ضبط نمایش داده می‌شود."
                        },
                        color = RbTextMuted,
                        fontSize = 12.sp,
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        when {
            countdown > 0 -> {
                Text("آماده‌سازی ضبط…", color = RbTextMuted, fontSize = 13.sp)
            }
            recordingState.isRecording -> {
                GhostButton(
                    text = "⏹ توقف و بازبینی",
                    onClick = onStopRecording,
                )
            }
            processingState is UiState.Loading -> {
                CircularProgressIndicator(color = RbAccentPurple, modifier = Modifier.height(24.dp))
                Text("ضبط در حال آماده‌سازی است؛ صفحه را ترک نکنید.", color = RbTextMuted, fontSize = 12.sp)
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
                            else -> "▶ بازبینی صدای ضبط‌شده"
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
                        text = "↻ ضبط دوباره",
                        onClick = { showRetakeConfirmation = true },
                        enabled = processingState !is UiState.Loading &&
                            !playerState.isPlaying &&
                            !playerState.isLoading,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (processingState is UiState.Error) {
                    GhostButton(
                        text = "تلاش دوباره برای آماده‌سازی",
                        onClick = onRetryProcessing,
                    )
                }
            }
            else -> {
                PrimaryButton(
                    text = when {
                        countdown > 0 -> "آماده‌سازی…"
                        !microphonePermissionGranted -> "🎙 مجوز میکروفون و شروع ضبط"
                        else -> "⏺ شروع ضبط"
                    },
                    onClick = onStartRecording,
                    enabled = countdown == 0 &&
                        !playerState.isLoading &&
                        !microphonePermissionDeniedPermanently,
                )
            }
        }

        if (playerState.errorMessage != null) {
            Spacer(Modifier.height(8.dp))
            Text(playerState.errorMessage, color = RbRed, fontSize = 12.sp)
        } else if (recordingState.isComplete && playerState.isCompleted) {
            Spacer(Modifier.height(8.dp))
            Text("بازبینی ضبط تمام شد.", color = RbGreen, fontSize = 12.sp)
        }

        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = "تأیید ضبط و تحویل گوشی به حدس‌زن →",
            onClick = onAcceptRecording,
            enabled = recordingState.isComplete &&
                processingState is UiState.Success &&
                !playerState.isPlaying &&
                !playerState.isLoading,
        )

        if (showRetakeConfirmation) {
            AlertDialog(
                onDismissRequest = { showRetakeConfirmation = false },
                title = { Text("ضبط دوباره؟") },
                text = { Text("ضبط فعلی جایگزین می‌شود. اگر هنوز می‌خواهی آن را بازبینی کنی، بازگرد.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showRetakeConfirmation = false
                            onRetake()
                        },
                    ) {
                        Text("جایگزینی با ضبط تازه")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showRetakeConfirmation = false }) {
                        Text("نگه‌داشتن ضبط فعلی")
                    }
                },
            )
        }

        Spacer(Modifier.height(24.dp))
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// ui/screens/LeaderboardScreen.kt
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun LeaderboardScreen(
    session: GameSession,
    onPlayAgain: () -> Unit,
) {
    val ranked = session.rankedTeams()
    val leaders = session.leadingTeams()
    val isTied = leaders.size > 1

    Box(modifier = Modifier.fillMaxSize().background(RbBackground)) {
        if (!session.isEarlyTermination && !isTied) ConfettiOverlay()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(40.dp))

            Text("🎉", fontSize = 56.sp)
            Spacer(Modifier.height(12.dp))
            Text(
                if (session.isEarlyTermination) "بازی زودتر از موعد پایان یافت"
                else "بازی کامل شد!",
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = RbTextPrimary,
            )
            Text(
                if (session.isEarlyTermination) "نتایج نوبت‌های ثبت‌شده"
                else "نتایج نهایی",
                fontSize = 14.sp,
                color = RbTextMuted,
            )

            Spacer(Modifier.height(24.dp))

            if (leaders.size == 1) {
                val (team, score) = leaders.single()
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = RbAccentPurple.copy(alpha = 0.4f),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    ) {
                        Text(
                            when {
                                session.isEarlyTermination -> "پیشتاز هنگام پایان زودهنگام"
                                else -> "🏆 برنده"
                            },
                            color = RbGold,
                            fontSize = 13.sp,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(team.displayName, color = RbTextPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            session.playersFor(team).joinToString(" · ") { it.name },
                            color = RbTextMuted,
                            fontSize = 13.sp,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("$score امتیاز", color = RbGold, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else if (isTied) {
                GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = RbGold.copy(alpha = 0.5f)) {
                    Text(
                        if (session.isEarlyTermination) "مساوی تا زمان پایان بازی"
                        else "بازی با تساوی پایان یافت",
                        color = RbGold,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    leaders.forEach { (team, score) ->
                        LeaderboardRow(
                            rank = 1,
                            team = team,
                            players = session.playersFor(team),
                            score = score,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // ── Leaderboard ────────────────────────────────────
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("LEADERBOARD", color = RbTextMuted, fontSize = 11.sp, letterSpacing = 1.sp)
                Spacer(Modifier.height(12.dp))

                var previousScore: Int? = null
                var visibleRank = 0
                ranked.forEachIndexed { index, (team, score) ->
                    if (score != previousScore) {
                        visibleRank = index + 1
                        previousScore = score
                    }
                    LeaderboardRow(
                        rank = visibleRank,
                        team = team,
                        players = session.playersFor(team),
                        score = score,
                    )
                    if (index < ranked.size - 1) {
                        Divider(color = RbBorder, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 8.dp))
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            PrimaryButton(text = "🔄 بازی مجدد", onClick = onPlayAgain)

            Spacer(Modifier.height(32.dp))
        }
    }
}
