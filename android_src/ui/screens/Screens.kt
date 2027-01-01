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
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onConfirm: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RbBackground)
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        TeamBadge(team = team, roundNumber = roundNumber, totalTurns = totalTurns)
        Spacer(Modifier.height(8.dp))
        ScreenHeader(
            title = "🎙 ضبط صدای ${player.name}",
            subtitle = "تقلید کن؛ سپس ${guesser.name} حدس می‌زند",
        )

        Spacer(Modifier.height(12.dp))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            PlayerIdentityLabel(player)
            PlayerIdentityLabel(guesser)
        }
        Spacer(Modifier.height(20.dp))

        // ── Countdown / Recording display ──────────────────────
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            ) {
                AnimatedContent(
                    targetState = when {
                        countdown > 0 -> countdown.toString()
                        recordingState.isComplete -> "✅"
                        recordingState.isRecording -> "🎙"
                        else -> "آماده"
                    },
                    label = "countdown",
                ) { state ->
                    Text(
                        text = state,
                        fontSize = if (state.length == 1 && state[0].isDigit()) 64.sp else 48.sp,
                        color = RbAccentPurple,
                        fontWeight = FontWeight.Bold,
                    )
                }

                Spacer(Modifier.height(8.dp))

                Text(
                    text = when {
                        countdown > 0 -> "آماده شو..."
                        processingState is UiState.Loading -> "در حال ساخت نسخه معکوس..."
                        processingState is UiState.Error -> "❌ ${processingState.message}"
                        recordingState.isRecording -> "در حال ضبط... ${recordingState.durationMs / 1000}s"
                        recordingState.isComplete -> "✅ ضبط کامل شد"
                        else -> "دکمه ضبط را فشار بده"
                    },
                    color = RbTextMuted,
                    fontSize = 14.sp,
                )

                Spacer(Modifier.height(20.dp))

                // Waveform visualizer
                WaveformVisualizer(
                    waveformData = recordingState.waveformData,
                    isActive = recordingState.isRecording,
                    modifier = Modifier.fillMaxWidth().height(60.dp),
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // ── Controls ───────────────────────────────────────────
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!recordingState.isRecording && !recordingState.isComplete) {
                GhostButton(
                    text = "⏺ شروع ضبط",
                    onClick = onStartRecording,
                    enabled = countdown == 0,
                    modifier = Modifier.weight(1f),
                )
            } else if (recordingState.isRecording) {
                GhostButton(
                    text = "⏹ توقف",
                    onClick = onStopRecording,
                    modifier = Modifier.weight(1f),
                )
            }
            GhostButton(
                text = "↩ تکرار",
                onClick = onStartRecording,
                enabled = !recordingState.isRecording,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.weight(1f))

        PrimaryButton(
            text = "تایید و ادامه →",
            onClick = onConfirm,
            enabled = recordingState.isComplete && processingState is UiState.Success,
        )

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
    val winner = ranked.firstOrNull()

    Box(modifier = Modifier.fillMaxSize().background(RbBackground)) {
        ConfettiOverlay()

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
            Text("بازی تموم شد!", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = RbTextPrimary)
            Text("نتایج نهایی", fontSize = 14.sp, color = RbTextMuted)

            Spacer(Modifier.height(24.dp))

            // ── Winner card ────────────────────────────────────
            winner?.let { (team, score) ->
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = RbAccentPurple.copy(alpha = 0.4f),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    ) {
                        Text("🏆 برنده", color = RbGold, fontSize = 13.sp)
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
            }

            Spacer(Modifier.height(16.dp))

            // ── Leaderboard ────────────────────────────────────
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("LEADERBOARD", color = RbTextMuted, fontSize = 11.sp, letterSpacing = 1.sp)
                Spacer(Modifier.height(12.dp))

                ranked.forEachIndexed { index, (team, score) ->
                    LeaderboardRow(
                        rank = index + 1,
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
