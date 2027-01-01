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
import androidx.compose.material3.Divider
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
    onPlay: () -> Unit,
    onStop: () -> Unit,
    onManualSelection: () -> Unit,
    onPlayUnfiltered: () -> Unit,
    onNext: () -> Unit,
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
        Spacer(Modifier.height(10.dp))
        ScreenHeader(
            title = "🎧 نوبت تقلید: ${imitator.name}",
            subtitle = "فقط ${imitator.name} این صدا را می‌شنود",
        )

        Spacer(Modifier.height(20.dp))

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("نقش‌های این نوبت", color = RbTextMuted, fontSize = 11.sp)
            Spacer(Modifier.height(6.dp))
            PlayerIdentityLabel(imitator)
            PlayerIdentityLabel(guesser)
        }

        Spacer(Modifier.height(12.dp))

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("وضعیت پخش", color = RbTextMuted, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))

            LinearProgressIndicator(
                progress = { playerState.progressFraction.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp)),
            )

            Spacer(Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!playerState.isPlaying) {
                    GhostButton(text = "▶ پخش", onClick = onPlay, modifier = Modifier.weight(1f))
                } else {
                    GhostButton(text = "⏹ توقف", onClick = onStop, modifier = Modifier.weight(1f))
                }
                GhostButton(text = "↩ تکرار", onClick = onPlay, modifier = Modifier.weight(1f))
            }
        }

        Spacer(Modifier.weight(1f))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton(
                text = "🔧 تغییر کلیپ",
                onClick = onManualSelection,
                modifier = Modifier.weight(1f),
            )
            GhostButton(
                text = "بدون فیلتر",
                onClick = onPlayUnfiltered,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(12.dp))

        PrimaryButton(
            text = "ادامه →",
            onClick = onNext,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun Player2GuessScreen(
    team: Team,
    roundNumber: Int,
    totalTurns: Int,
    imitator: Player,
    guesser: Player,
    guessTimer: Int,
    playerState: AudioPlayerState,
    songAnswer: String,
    artistAnswer: String,
    onSongAnswerChange: (String) -> Unit,
    onArtistAnswerChange: (String) -> Unit,
    onPlayResult: () -> Unit,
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
            title = "🤔 نوبت حدس: ${guesser.name}",
            subtitle = "زمان باقی‌مانده: ${guessTimer}s",
        )

        Spacer(Modifier.height(18.dp))

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            PlayerIdentityLabel(imitator)
            PlayerIdentityLabel(guesser)
        }

        Spacer(Modifier.height(12.dp))

        GlassCard {
            Text("پخش نتیجه", color = RbTextMuted, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))

            LinearProgressIndicator(
                progress = { playerState.progressFraction.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp)),
            )

            Spacer(Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton(text = "▶ پخش", onClick = onPlayResult, modifier = Modifier.weight(1f))
                GhostButton(text = "⏹ توقف", onClick = { /* handled via ViewModel stop in host */ }, enabled = false, modifier = Modifier.weight(1f))
            }
        }

        Spacer(Modifier.height(14.dp))

        GlassCard {
            Text("حدس شما", color = RbTextMuted, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = songAnswer,
                onValueChange = onSongAnswerChange,
                placeholder = { Text("نام آهنگ", color = RbTextMuted) },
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
                placeholder = { Text("نام خواننده/آرتیست", color = RbTextMuted) },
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

        PrimaryButton(text = "ثبت حدس →", onClick = onSubmit)

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun ScoringScreen(
    session: GameSession,
    onAwardScore: (Int, Int) -> Unit,
    onPlayOriginal: () -> Unit,
    onNextRound: () -> Unit,
    onEndGame: () -> Unit,
) {
    val team = session.currentTeam
    val currentRound = session.currentRound
    val score = currentRound?.scoreAwarded ?: 0
    val roundNumber = currentRound?.roundNumber ?: (session.currentRoundIndex + 1)
    val history = session.rounds
        .filter { it.completed }
        .sortedBy { it.roundNumber }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RbBackground)
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        TeamBadge(
            team = team,
            roundNumber = roundNumber,
            totalTurns = session.teams.size * session.totalRoundsPerTeam,
        )
        Spacer(Modifier.height(10.dp))
        ScreenHeader(
            title = "✅ امتیازدهی",
            subtitle = "تقلید: ${session.currentImitator?.name}  ·  حدس: ${session.currentGuesser?.name}",
        )

        Spacer(Modifier.height(18.dp))

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            session.currentImitator?.let { PlayerIdentityLabel(it) }
            session.currentGuesser?.let { PlayerIdentityLabel(it) }
            val judge = currentRound?.judgePlayerId?.let(session::playerById)
            if (judge != null) {
                Spacer(Modifier.height(8.dp))
                Text("داور این نوبت", color = RbGold, fontSize = 12.sp)
                PlayerIdentityLabel(judge)
            }
        }
        Spacer(Modifier.height(12.dp))

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("امتیاز راند", color = RbTextMuted, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(RbAccentPurple.copy(alpha = 0.10f))
                    .padding(vertical = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "$score",
                    color = RbTextPrimary,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton(
                    text = "−1",
                    onClick = { onAwardScore(team.id, -1) },
                    enabled = score > 0,
                    modifier = Modifier.weight(1f),
                )
                GhostButton(
                    text = "+1",
                    onClick = { onAwardScore(team.id, 1) },
                    enabled = score < 3,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(8.dp))
            Divider(color = RbBorder, thickness = 0.5.dp)
            Spacer(Modifier.height(8.dp))

            GhostButton(
                text = "▶ اصل آهنگ",
                onClick = onPlayOriginal,
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = "توجه: امتیاز نهایی در لیدربورد بر اساس راندها محاسبه می‌شود.",
                color = RbTextMuted,
                fontSize = 12.sp,
            )
        }

        if (history.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("تاریخچه راندها", color = RbTextMuted, fontSize = 11.sp)
                Spacer(Modifier.height(10.dp))
                history.forEachIndexed { index, round ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "راند ${round.roundNumber} · ${round.team.displayName}",
                                color = RbTextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            val guess = round.player2Answer?.takeIf { it.isNotBlank() }
                            if (guess != null) {
                                Text("حدس: $guess", color = RbTextMuted, fontSize = 12.sp)
                            }
                        }
                        Text(
                            text = "${round.scoreAwarded}",
                            color = RbGold,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    if (index < history.size - 1) {
                        Spacer(Modifier.height(8.dp))
                        Divider(color = RbBorder, thickness = 0.5.dp)
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }

        Spacer(Modifier.weight(1f))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(
                text = "🎵 راند بعدی",
                onClick = onNextRound,
                modifier = Modifier.weight(1f),
            )
            GhostButton(
                text = "پایان بازی",
                onClick = onEndGame,
                modifier = Modifier.weight(1f),
            )
        }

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
            roundNumber = session.currentRoundIndex + 1,
            totalTurns = session.teams.size * session.totalRoundsPerTeam,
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
            Text("2) تیم‌ها را بسازید و برای هر تیم یک آهنگ انتخاب کنید.", color = RbTextPrimary, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            Text("3) در هر نوبت، نسخهٔ ریورس‌شده برای بازیکنِ مسئول تقلید پخش می‌شود.", color = RbTextPrimary, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            Text("4) بازیکنِ مسئول تقلید صدا را ضبط می‌کند؛ سیستم دوباره آن را ریورس می‌کند.", color = RbTextPrimary, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            Text("5) هم‌تیمی او آهنگ/آرتیست را حدس می‌زند و داور امتیاز می‌دهد.", color = RbTextPrimary, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            Text("6) در نوبت بعدی همان تیم، دو بازیکن نقش‌هایشان را جابه‌جا می‌کنند.", color = RbTextPrimary, fontSize = 14.sp)
        }

        Spacer(Modifier.height(18.dp))

        PrimaryButton(text = "بازگشت", onClick = onBack)

        Spacer(Modifier.height(24.dp))
    }
}
