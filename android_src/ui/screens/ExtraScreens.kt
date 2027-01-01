// ─────────────────────────────────────────────────────────────────────────────
// ui/screens/ExtraScreens.kt
// Role handoff screens, PlayForPlayer1, Player2Guess, TeamTurnTransition, and Tutorial
// ─────────────────────────────────────────────────────────────────────────────
package com.reversebeat.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reversebeat.domain.model.AudioPlayerState
import com.reversebeat.domain.model.GameSession
import com.reversebeat.domain.model.Player
import com.reversebeat.domain.model.Team
import com.reversebeat.domain.model.UiState
import com.reversebeat.ui.components.GhostButton
import com.reversebeat.ui.components.GlassCard
import com.reversebeat.ui.components.PersistentBottomBar
import com.reversebeat.ui.components.PlayerIdentityLabel
import com.reversebeat.ui.components.PrimaryButton
import com.reversebeat.ui.components.ScreenHeader
import com.reversebeat.ui.components.TeamBadge
import com.reversebeat.ui.theme.RbAccentPurple
import com.reversebeat.ui.theme.RbBackground
import com.reversebeat.ui.theme.RbBorder
import com.reversebeat.ui.theme.RbGold
import com.reversebeat.ui.theme.RbRadius
import com.reversebeat.ui.theme.RbRed
import com.reversebeat.ui.theme.RbTextMuted
import com.reversebeat.ui.theme.RbTextPrimary

// ── PlayForPlayer1Screen ──────────────────────────────────────────────────────
@Composable
fun PlayForPlayer1Screen(
    team: Team,
    roundNumber: Int,
    totalTurns: Int,
    imitator: Player,
    guesser: Player,
    playerState: AudioPlayerState,
    processingState: UiState<String>,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onManualSelection: () -> Unit,
    onPlayUnfiltered: () -> Unit,
    onNext: () -> Unit,
) {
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
            Spacer(Modifier.height(10.dp))
            ScreenHeader(
                title = "🎧 چالش تقلید",
                subtitle = "این مرحله فقط برای ${imitator.name} است",
            )

            Spacer(Modifier.height(18.dp))

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("بازیکن فعال · تقلیدکننده", color = RbAccentPurple, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                PlayerIdentityLabel(imitator)
                Spacer(Modifier.height(8.dp))
                Text(
                    "صدای معکوس‌شده را با دقت گوش کن و همان ملودی و ریتم را با صدای خودت تقلید کن. " +
                        "نام اصلی آهنگ تا مرحلهٔ حدس پنهان می‌ماند.",
                    color = RbTextPrimary,
                    fontSize = 14.sp,
                )
            }

            Spacer(Modifier.height(14.dp))

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("🔊 صدای چالش معکوس‌شده", color = RbTextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))

                LinearProgressIndicator(
                    progress = { playerState.progressFraction.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(RbRadius.sm)),
                )

                Spacer(Modifier.height(12.dp))

                Text(
                    text = when {
                        playerState.isLoading -> "در حال آماده‌سازی صدای چالش…"
                        playerState.errorMessage != null -> playerState.errorMessage
                        playerState.isPlaying -> "در حال پخش صدای معکوس…"
                        playerState.isPaused -> "پخش مکث شد."
                        playerState.isCompleted -> "✓ صدای چالش کامل پخش شد."
                        else -> "برای شنیدن چالش معکوس، دکمهٔ پخش را بزن."
                    },
                    color = if (playerState.errorMessage != null) RbRed else RbTextMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton(
                        text = when {
                            playerState.isPlaying -> "⏸ مکث"
                            playerState.isPaused -> "▶ ادامه پخش"
                            playerState.isCompleted -> "↩ پخش مجدد"
                            else -> "▶ پخش چالش معکوس"
                        },
                        onClick = when {
                            playerState.isPlaying -> onPause
                            playerState.isPaused -> onResume
                            else -> onPlay
                        },
                        enabled = !playerState.isLoading,
                        modifier = Modifier.weight(1f),
                    )
                    GhostButton(
                        text = "نسخهٔ بدون فیلتر",
                        onClick = onPlayUnfiltered,
                        enabled = !playerState.isPlaying && !playerState.isLoading && processingState !is UiState.Loading,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            GhostButton(
                text = "🔧 تغییر بخش انتخابی",
                onClick = onManualSelection,
                enabled = processingState !is UiState.Loading,
            )

            Spacer(Modifier.height(16.dp))
        }

        // ── Sticky Persistent Bottom Action Bar ─────────────────────────────────
        PersistentBottomBar(
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            PrimaryButton(
                text = "صدای چالش تمام شد · رفتن به ضبط →",
                onClick = onNext,
                enabled = playerState.isCompleted && !playerState.isLoading && processingState !is UiState.Loading,
            )
        }
    }
}

// ── RoleHandoffScreen ─────────────────────────────────────────────────────────
@Composable
fun RoleHandoffScreen(
    team: Team,
    roundNumber: Int,
    totalTurns: Int,
    player: Player,
    role: String,
    instruction: String,
    continueLabel: String,
    onContinue: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RbBackground),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp)
                .padding(bottom = 80.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TeamBadge(team = team, roundNumber = roundNumber, totalTurns = totalTurns)
            Spacer(Modifier.height(16.dp))
            ScreenHeader(title = "📱 گوشی را به ${player.name} بدهید", subtitle = role)
            Spacer(Modifier.height(20.dp))

            GlassCard(modifier = Modifier.fillMaxWidth(), elevated = true) {
                PlayerIdentityLabel(player)
                Spacer(Modifier.height(12.dp))
                Text(
                    text = instruction,
                    color = RbTextPrimary,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                )
            }
        }

        PersistentBottomBar(
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            PrimaryButton(
                text = continueLabel,
                onClick = onContinue,
            )
        }
    }
}

// ── Player2GuessScreen ────────────────────────────────────────────────────────
@Composable
fun Player2GuessScreen(
    team: Team,
    roundNumber: Int,
    totalTurns: Int,
    imitator: Player,
    guesser: Player,
    playerState: AudioPlayerState,
    songAnswer: String,
    artistAnswer: String,
    onSongAnswerChange: (String) -> Unit,
    onArtistAnswerChange: (String) -> Unit,
    onPlayResult: () -> Unit,
    onPausePlayback: () -> Unit,
    onResumePlayback: () -> Unit,
    onSubmit: () -> Unit,
) {
    val focusManager = LocalFocusManager.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RbBackground)
            .pointerInput(Unit) {
                detectTapGestures(onTap = {
                    focusManager.clearFocus()
                })
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp)
                .padding(bottom = 80.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(24.dp))
            TeamBadge(team = team, roundNumber = roundNumber, totalTurns = totalTurns)
            Spacer(Modifier.height(10.dp))

            ScreenHeader(
                title = "🤔 نوبت حدس آهنگ",
                subtitle = "بازیکن فعال: ${guesser.name}",
            )

            Spacer(Modifier.height(16.dp))

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column {
                        Text("تقلیدکننده", color = RbTextMuted, fontSize = 11.sp)
                        PlayerIdentityLabel(imitator)
                    }
                    Column {
                        Text("حدس‌زن", color = RbAccentPurple, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        PlayerIdentityLabel(guesser)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "به نسخهٔ دوباره‌معکوس‌شدهٔ صدای هم‌تیمی‌ات گوش بده و نام آهنگ و خواننده را حدس بزن.",
                    color = RbTextMuted,
                    fontSize = 12.sp,
                )
            }

            Spacer(Modifier.height(12.dp))

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("🎧 شنیدن صدای تقلید شده (${imitator.name})", color = RbTextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))

                LinearProgressIndicator(
                    progress = { playerState.progressFraction.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(RbRadius.sm)),
                )

                Spacer(Modifier.height(12.dp))

                GhostButton(
                    text = when {
                        playerState.isPlaying -> "⏸ مکث"
                        playerState.isPaused -> "▶ ادامه پخش"
                        playerState.isCompleted -> "↩ پخش دوباره"
                        else -> "▶ پخش صدای تقلید"
                    },
                    onClick = when {
                        playerState.isPlaying -> onPausePlayback
                        playerState.isPaused -> onResumePlayback
                        else -> onPlayResult
                    },
                    enabled = !playerState.isLoading,
                )
            }

            Spacer(Modifier.height(12.dp))

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("📝 ثبت حدس‌های شما", color = RbTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = songAnswer,
                    onValueChange = onSongAnswerChange,
                    label = { Text("نام آهنگ (اختیاری)") },
                    placeholder = { Text("مثال: ای ایران", color = RbTextMuted) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = textFieldColors(),
                    shape = RoundedCornerShape(RbRadius.md),
                    singleLine = true,
                )

                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = artistAnswer,
                    onValueChange = onArtistAnswerChange,
                    label = { Text("نام خواننده/هنرمند (اختیاری)") },
                    placeholder = { Text("مثال: بنان", color = RbTextMuted) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = textFieldColors(),
                    shape = RoundedCornerShape(RbRadius.md),
                    singleLine = true,
                )
            }

            Spacer(Modifier.height(16.dp))
        }

        // ── Sticky Persistent Bottom Action Bar ─────────────────────────────────
        PersistentBottomBar(
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            PrimaryButton(
                text = "ثبت حدس و تحویل گوشی به داور →",
                onClick = onSubmit,
                enabled = !playerState.isLoading,
            )
        }
    }
}

// ── TeamTurnTransitionScreen ──────────────────────────────────────────────────
@Composable
fun TeamTurnTransitionScreen(
    session: GameSession,
    onContinue: () -> Unit,
) {
    val team = session.currentTeam
    val imitator = checkNotNull(session.currentImitator)
    val guesser = checkNotNull(session.currentGuesser)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RbBackground),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp)
                .padding(bottom = 80.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TeamBadge(
                team = team,
                roundNumber = session.currentTeamRoundNumber,
                totalTurns = session.totalRoundsPerTeam,
            )
            Spacer(Modifier.height(16.dp))
            ScreenHeader(
                title = "نوبت ${team.displayName}",
                subtitle = "دستگاه را به اعضای این تیم تحویل دهید",
            )
            Spacer(Modifier.height(20.dp))
            GlassCard(modifier = Modifier.fillMaxWidth(), elevated = true) {
                Text("ترکیب نقش‌ها در این نوبت:", color = RbTextMuted, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                PlayerIdentityLabel(imitator)
                Spacer(Modifier.height(6.dp))
                PlayerIdentityLabel(guesser)
            }
        }

        PersistentBottomBar(
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            PrimaryButton(
                text = "شروع نوبت ${team.displayName} ←",
                onClick = onContinue,
            )
        }
    }
}

// ── TutorialScreen ────────────────────────────────────────────────────────────
@Composable
fun TutorialScreen(onBack: () -> Unit) {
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
        ) {
            Spacer(Modifier.height(24.dp))
            ScreenHeader(title = "📖 آموزش کامل Reverse Beat", subtitle = "قوانین و روال بازی چگونه است؟")

            Spacer(Modifier.height(16.dp))

            TutorialStepCard("1️⃣ تشکیل تیم‌ها و داوری", "حداقل ۴ بازیکن اضافه کنید و تیم‌های دو نفره بسازید. در تعداد فرد، یک داور مستقل ثابت انتخاب کنید و در تعداد زوج، داور هر نوبت از تیم‌های دیگر چرخش می‌کند.")

            Spacer(Modifier.height(10.dp))

            TutorialStepCard("2️⃣ انتخاب آهنگ و کلیپ", "برای هر نوبت، یک آهنگ صوتی بردارید. سیستم خودکار بهترین بخش ۸ ثانیه‌ای کلامی را برای چالش پیشنهاد می‌دهد.")

            Spacer(Modifier.height(10.dp))

            TutorialStepCard("3️⃣ چالش تقلید (بازیکن ۱)", "بازیکن اول تیم صدای معکوس‌شدهٔ آهنگ را می‌شنود و تلاش می‌کند عین همان ملودی معکوس را با صدای خودش تقلید کند.")

            Spacer(Modifier.height(10.dp))

            TutorialStepCard("4️⃣ حدس آهنگ (بازیکن ۲)", "سیستم صدای تقلیدشده را دوباره معکوس می‌کند. بازیکن دوم به آن گوش می‌دهد و نام آهنگ و خواننده را حدس می‌زند.")

            Spacer(Modifier.height(10.dp))

            TutorialStepCard("5️⃣ امتیازدهی داور", "داور پاسخ اصلی را چک می‌کند و بر اساس عنوان (+۱)، خواننده (+۱) و اجرای درست (+۲) حداکثر ۴ امتیاز ثبت می‌کند.")

            Spacer(Modifier.height(16.dp))
        }

        PersistentBottomBar(
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            PrimaryButton(text = "متوجه شدم · بازگشت", onClick = onBack)
        }
    }
}

@Composable
private fun TutorialStepCard(title: String, description: String) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Text(title, color = RbAccentPurple, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(description, color = RbTextPrimary, fontSize = 13.sp, lineHeight = 20.sp)
    }
}

@Composable
private fun textFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = RbAccentPurple,
    unfocusedBorderColor = RbBorder,
    cursorColor = RbAccentPurple,
    focusedTextColor = RbTextPrimary,
    unfocusedTextColor = RbTextPrimary,
)
