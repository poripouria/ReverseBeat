// ─────────────────────────────────────────────────────────────────────────────
// ui/screens/ExtraScreens.kt
// Screens that were previously inlined in MainActivity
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.reversebeat.ui.components.PrimaryButton
import com.reversebeat.ui.components.PlayerIdentityLabel
import com.reversebeat.ui.components.ScreenHeader
import com.reversebeat.ui.components.TeamBadge
import com.reversebeat.ui.theme.RbAccentPurple
import com.reversebeat.ui.theme.RbBackground
import com.reversebeat.ui.theme.RbBorder
import com.reversebeat.ui.theme.RbGold
import com.reversebeat.ui.theme.RbRed
import com.reversebeat.ui.theme.RbTextMuted
import com.reversebeat.ui.theme.RbTextPrimary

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
        Spacer(Modifier.height(10.dp))
        ScreenHeader(
            title = "🎧 چالش تقلید",
            subtitle = "این مرحله فقط برای ${imitator.name} است",
        )

        Spacer(Modifier.height(20.dp))

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("بازیکن فعال · تقلیدکننده", color = RbAccentPurple, fontSize = 12.sp)
            PlayerIdentityLabel(imitator)
            Spacer(Modifier.height(8.dp))
            Text(
                "صدای معکوس‌شده را گوش کن و همان ملودی را با صدای خودت تقلید کن. " +
                    "نام آهنگ و خواننده در این مرحله نمایش داده نمی‌شود.",
                color = RbTextPrimary,
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text("بعد از شنیدن کامل، ضبط صدایت آغاز می‌شود.", color = RbTextMuted, fontSize = 12.sp)
        }

        Spacer(Modifier.height(12.dp))

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("صدای چالش", color = RbTextMuted, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))

            LinearProgressIndicator(
                progress = { playerState.progressFraction.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp)),
            )

            Spacer(Modifier.height(14.dp))

            Text(
                text = when {
                    playerState.isLoading -> "در حال آماده‌سازی صدای چالش…"
                    playerState.errorMessage != null -> playerState.errorMessage
                    playerState.isPlaying -> "در حال پخش؛ برای مکث، دکمه را بزن."
                    playerState.isPaused -> "پخش مکث شده است؛ می‌توانی ادامه بدهی یا از ابتدا پخش کنی."
                    playerState.isCompleted -> "صدای چالش کامل پخش شد."
                    else -> "برای شنیدن چالش، پخش را شروع کن."
                },
                color = if (playerState.errorMessage != null) RbRed else RbTextMuted,
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton(
                    text = when {
                        playerState.isPlaying -> "⏸ مکث"
                        playerState.isPaused -> "▶ ادامه پخش"
                        playerState.isCompleted -> "↩ پخش دوباره"
                        else -> "▶ پخش چالش"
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
                    enabled = !playerState.isPlaying &&
                        !playerState.isLoading &&
                        processingState !is UiState.Loading,
                    modifier = Modifier.weight(1f),
                )
            }
            if (processingState is UiState.Loading) {
                Spacer(Modifier.height(8.dp))
                CircularProgressIndicator(color = RbAccentPurple, modifier = Modifier.height(20.dp))
                Text("در حال آماده‌سازی نسخهٔ جایگزین…", color = RbTextMuted, fontSize = 12.sp)
            } else if (processingState is UiState.Error) {
                Spacer(Modifier.height(8.dp))
                Text(processingState.message, color = RbRed, fontSize = 12.sp)
            }
        }

        Spacer(Modifier.height(12.dp))
        GhostButton(
            "🔧 تغییر کلیپ",
            onClick = onManualSelection,
            enabled = processingState !is UiState.Loading,
        )
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = "صدای چالش تمام شد · رفتن به ضبط →",
            onClick = onNext,
            enabled = playerState.isCompleted &&
                !playerState.isLoading &&
                processingState !is UiState.Loading,
        )

        Spacer(Modifier.height(24.dp))
    }
}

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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RbBackground)
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        TeamBadge(team = team, roundNumber = roundNumber, totalTurns = totalTurns)
        Spacer(Modifier.height(14.dp))
        ScreenHeader(title = "📱 گوشی را به ${player.name} بدهید", subtitle = role)
        Spacer(Modifier.height(18.dp))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            PlayerIdentityLabel(player)
            Spacer(Modifier.height(12.dp))
            Text(instruction, color = RbTextPrimary, fontSize = 15.sp)
        }
        Spacer(Modifier.height(20.dp))
        PrimaryButton(
            text = continueLabel,
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RbBackground)
            .padding(horizontal = 20.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.height(24.dp))
        TeamBadge(team = team, roundNumber = roundNumber, totalTurns = totalTurns)
        Spacer(Modifier.height(10.dp))

        ScreenHeader(
            title = "🤔 نوبت حدس",
            subtitle = "بازیکن فعال: ${guesser.name}",
        )

        Spacer(Modifier.height(18.dp))

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("تقلیدکننده", color = RbTextMuted, fontSize = 11.sp)
            PlayerIdentityLabel(imitator)
            Spacer(Modifier.height(8.dp))
            Text("حدس‌زن", color = RbAccentPurple, fontSize = 11.sp)
            PlayerIdentityLabel(guesser)
            Spacer(Modifier.height(8.dp))
            Text(
                "نام آهنگ و نام خواننده/هنرمند را وارد کن. پاسخ اصلی تا ثبت حدس پنهان می‌ماند.",
                color = RbTextPrimary,
                fontSize = 13.sp,
            )
        }

        Spacer(Modifier.height(12.dp))

        GlassCard {
            Text("شنیدن تقلید ${imitator.name}", color = RbTextMuted, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))

            LinearProgressIndicator(
                progress = { playerState.progressFraction.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp)),
            )

            Spacer(Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton(
                    text = when {
                        playerState.isPlaying -> "⏸ مکث"
                        playerState.isPaused -> "▶ ادامه پخش"
                        playerState.isCompleted -> "↩ پخش دوباره"
                        else -> "▶ پخش تقلید"
                    },
                    onClick = when {
                        playerState.isPlaying -> onPausePlayback
                        playerState.isPaused -> onResumePlayback
                        else -> onPlayResult
                    },
                    enabled = !playerState.isLoading,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = when {
                    playerState.isLoading -> "در حال آماده‌سازی صدا…"
                    playerState.errorMessage != null -> playerState.errorMessage
                    playerState.isPlaying -> "در حال پخش صدای تقلید."
                    playerState.isPaused -> "پخش مکث شده است؛ می‌توانی ادامه بدهی."
                    playerState.isCompleted -> "پخش تمام شد؛ می‌توانی دوباره گوش بدهی."
                    else -> "برای شنیدن ضبط، پخش را بزن."
                },
                color = if (playerState.errorMessage != null) RbRed else RbTextMuted,
                fontSize = 12.sp,
            )
        }

        Spacer(Modifier.height(12.dp))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("زمان حدس", color = RbTextPrimary, fontWeight = FontWeight.Medium)
            Text(
                "محدودیت زمانی توسط داور مدیریت می‌شود؛ پس از آماده‌شدن، حدس را ثبت کنید.",
                color = RbTextMuted,
                fontSize = 12.sp,
            )
        }

        Spacer(Modifier.height(14.dp))

        GlassCard {
            Text("ثبت حدس", color = RbTextMuted, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = songAnswer,
                onValueChange = onSongAnswerChange,
                label = { Text("نام آهنگ (اختیاری)") },
                placeholder = { Text("حدس نام آهنگ", color = RbTextMuted) },
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = RbAccentPurple,
                    unfocusedBorderColor = RbBorder,
                    cursorColor = RbAccentPurple,
                    focusedTextColor = RbTextPrimary,
                    unfocusedTextColor = RbTextPrimary,
                ),
                shape = RoundedCornerShape(10.dp),
                singleLine = true,
            )

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = artistAnswer,
                onValueChange = onArtistAnswerChange,
                label = { Text("نام خواننده/هنرمند (اختیاری)") },
                placeholder = { Text("حدس نام هنرمند", color = RbTextMuted) },
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = RbAccentPurple,
                    unfocusedBorderColor = RbBorder,
                    cursorColor = RbAccentPurple,
                    focusedTextColor = RbTextPrimary,
                    unfocusedTextColor = RbTextPrimary,
                ),
                shape = RoundedCornerShape(10.dp),
                singleLine = true,
            )
        }

        Spacer(Modifier.height(18.dp))

        PrimaryButton(
            text = "ثبت حدس و تحویل گوشی به داور →",
            onClick = onSubmit,
            enabled = !playerState.isLoading,
        )

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun TeamTurnTransitionScreen(
    session: GameSession,
    onContinue: () -> Unit,
) {
    val team = session.currentTeam
    val imitator = checkNotNull(session.currentImitator)
    val guesser = checkNotNull(session.currentGuesser)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RbBackground)
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        TeamBadge(
            team = team,
            roundNumber = session.currentTeamRoundNumber,
            totalTurns = session.totalRoundsPerTeam,
        )
        Spacer(Modifier.height(12.dp))
        ScreenHeader(
            title = "نوبت تیم ${team.name}",
            subtitle = "دستگاه را به بازیکنان این تیم بدهید",
        )
        Spacer(Modifier.height(20.dp))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            PlayerIdentityLabel(imitator)
            Spacer(Modifier.height(8.dp))
            PlayerIdentityLabel(guesser)
        }
        Spacer(Modifier.height(20.dp))
        PrimaryButton(
            text = "شروع نوبت تیم ${team.name} ←",
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun TutorialScreen(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RbBackground)
            .padding(horizontal = 20.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.height(24.dp))
        ScreenHeader(title = "📖 آموزش بازی", subtitle = "Reverse Beat چطور بازی می‌شه؟")

        Spacer(Modifier.height(16.dp))

        GlassCard {
            Text("1) بازیکنان را اضافه کنید و یک داور انتخاب کنید.", color = RbTextPrimary, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                "2) تیم‌ها را بسازید، ۲، ۴ یا ۶ دور انتخاب کنید و برای هر تیم یک آهنگ بردارید؛ " +
                    "هر دور پس از بازی همهٔ تیم‌ها کامل می‌شود.",
                color = RbTextPrimary,
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text("3) در هر نوبت، نسخهٔ ریورس‌شده برای بازیکنِ مسئول تقلید پخش می‌شود.", color = RbTextPrimary, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            Text("4) بازیکنِ مسئول تقلید صدا را ضبط می‌کند؛ سیستم دوباره آن را ریورس می‌کند.", color = RbTextPrimary, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                "5) هم‌تیمی او عنوان و هنرمند را حدس می‌زند؛ زمان حدس با داور است. " +
                    "داور برای عنوان ۱، هنرمند ۱ و اجرای درست بخش ۲ امتیاز ثبت می‌کند.",
                color = RbTextPrimary,
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text("6) در نوبت بعدی همان تیم، دو بازیکن نقش‌هایشان را جابه‌جا می‌کنند.", color = RbTextPrimary, fontSize = 14.sp)
        }

        Spacer(Modifier.height(18.dp))

        PrimaryButton(text = "بازگشت", onClick = onBack)

        Spacer(Modifier.height(24.dp))
    }
}
