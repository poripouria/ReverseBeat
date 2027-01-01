package com.reversebeat.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Divider
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import com.reversebeat.domain.model.AudioPlayerState
import com.reversebeat.domain.model.GameSession
import com.reversebeat.domain.model.Round
import com.reversebeat.domain.model.RoundScoreBreakdown
import com.reversebeat.ui.components.GhostButton
import com.reversebeat.ui.components.GlassCard
import com.reversebeat.ui.components.PlayerIdentityLabel
import com.reversebeat.ui.components.PrimaryButton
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
fun ScoringScreen(
    session: GameSession,
    playerState: AudioPlayerState,
    onUpdateScoreBreakdown: (Int, RoundScoreBreakdown) -> Unit,
    onPlayOriginal: () -> Unit,
    onPausePlayback: () -> Unit,
    onResumePlayback: () -> Unit,
    onConfirmScore: () -> Unit,
    onEndGame: () -> Unit,
) {
    val round = session.currentRound
    val team = round?.team ?: session.currentTeam
    val judge = round?.judgePlayerId?.let(session::playerById)
    val imitator = round?.let(session::imitatorFor)
    val guesser = round?.let(session::guesserFor)
    val score = round?.scoreAwarded ?: 0
    val teamScore = session.rankedTeams().firstOrNull { it.first.id == team.id }?.second ?: 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RbBackground)
            .padding(horizontal = 20.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.height(24.dp))
        TeamBadge(
            team = team,
            roundNumber = round?.let(session::roundNumberFor) ?: session.currentTeamRoundNumber,
            totalTurns = session.totalRoundsPerTeam,
        )
        Spacer(Modifier.height(10.dp))
        ScreenHeader(
            title = "⚖️ داوری نوبت",
            subtitle = judge?.let { "داور این نوبت: ${it.name}" } ?: "داور این نوبت",
        )

        Spacer(Modifier.height(14.dp))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("نقش‌های ثبت‌شده", color = RbTextMuted, fontSize = 11.sp)
            imitator?.let {
                Text("تقلیدکننده", color = RbTextMuted, fontSize = 11.sp)
                PlayerIdentityLabel(it)
            }
            guesser?.let {
                Text("حدس‌زن", color = RbTextMuted, fontSize = 11.sp)
                PlayerIdentityLabel(it)
            }
            judge?.let {
                Text("داور", color = RbGold, fontSize = 11.sp)
                PlayerIdentityLabel(it)
            }
        }

        Spacer(Modifier.height(12.dp))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("حدس ثبت‌شده", color = RbTextMuted, fontSize = 11.sp)
            Text("آهنگ: ${round?.player2Answer.displayOrMissing()}", color = RbTextPrimary, fontSize = 14.sp)
            Text("هنرمند: ${round?.player2Artist.displayOrMissing()}", color = RbTextPrimary, fontSize = 14.sp)
            Divider(color = RbBorder, modifier = Modifier.padding(vertical = 8.dp))
            Text("اطلاعات پاسخ اصلی", color = RbTextMuted, fontSize = 11.sp)
            Text(
                "عنوان/نام فایل آهنگ: ${round?.songFile?.displayName ?: "در دسترس نیست"}",
                color = RbTextPrimary,
                fontSize = 14.sp,
            )
            Text(
                "نام هنرمند در داده‌های فعلی بازی ذخیره نمی‌شود.",
                color = RbTextMuted,
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { playerState.progressFraction.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp)),
            )
            Text(
                when {
                    playerState.isLoading -> "در حال آماده‌سازی بخش اصلی آهنگ…"
                    playerState.errorMessage != null -> playerState.errorMessage
                    playerState.isPlaying -> "در حال پخش بخش اصلی آهنگ"
                    playerState.isPaused -> "پخش آهنگ اصلی مکث شده است."
                    playerState.isCompleted -> "پخش بخش اصلی تمام شد."
                    else -> "داور می‌تواند برای بررسی، بخش اصلی را پخش کند."
                },
                color = if (playerState.errorMessage != null) RbRed else RbTextMuted,
                fontSize = 12.sp,
            )
            GhostButton(
                text = when {
                    playerState.isPlaying -> "⏸ مکث پخش"
                    playerState.isPaused -> "▶ ادامه پخش"
                    playerState.isCompleted -> "↩ پخش دوبارهٔ بخش اصلی"
                    else -> "▶ پخش بخش اصلی"
                },
                onClick = when {
                    playerState.isPlaying -> onPausePlayback
                    playerState.isPaused -> onResumePlayback
                    else -> onPlayOriginal
                },
                enabled = !playerState.isLoading && round?.selectedClip != null,
            )
        }

        Spacer(Modifier.height(12.dp))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("امتیاز داور", color = RbTextMuted, fontSize = 11.sp)
            Text(
                "$score از ۴ امتیاز",
                color = RbTextPrimary,
                fontSize = 30.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "عنوان درست: ۱ امتیاز · هنرمند درست: ۱ امتیاز · اجرای درستِ بخش: ۲ امتیاز",
                color = RbTextMuted,
                fontSize = 12.sp,
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton(
                    text = "${if (round?.scoreBreakdown?.titleCorrect == true) "✓" else "○"} عنوان آهنگ درست · ۱ امتیاز",
                    onClick = {
                        round?.let {
                            onUpdateScoreBreakdown(
                                team.id,
                                it.scoreBreakdown.copy(titleCorrect = !it.scoreBreakdown.titleCorrect),
                            )
                        }
                    },
                    enabled = round != null && !round.completed &&
                        !playerState.isLoading && !playerState.isPlaying,
                    modifier = Modifier.fillMaxWidth(),
                )
                GhostButton(
                    text = "${if (round?.scoreBreakdown?.artistCorrect == true) "✓" else "○"} هنرمند درست · ۱ امتیاز",
                    onClick = {
                        round?.let {
                            onUpdateScoreBreakdown(
                                team.id,
                                it.scoreBreakdown.copy(artistCorrect = !it.scoreBreakdown.artistCorrect),
                            )
                        }
                    },
                    enabled = round != null && !round.completed &&
                        !playerState.isLoading && !playerState.isPlaying,
                    modifier = Modifier.fillMaxWidth(),
                )
                GhostButton(
                    text = "${if (round?.scoreBreakdown?.excerptPerformanceCorrect == true) "✓" else "○"} اجرای درستِ بخش آهنگ · ۲ امتیاز",
                    onClick = {
                        round?.let {
                            onUpdateScoreBreakdown(
                                team.id,
                                it.scoreBreakdown.copy(
                                    excerptPerformanceCorrect = !it.scoreBreakdown.excerptPerformanceCorrect,
                                ),
                            )
                        }
                    },
                    enabled = round != null && !round.completed &&
                        !playerState.isLoading && !playerState.isPlaying,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(
                "مجموع تیم پس از تأیید این امتیاز: $teamScore",
                color = RbGold,
                fontSize = 13.sp,
            )
        }

        if (round != null) {
            CompletedRoundHistory(session = session, excludeRound = round.roundNumber)
        }

        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = "تأیید امتیاز و نمایش نتیجه",
            onClick = onConfirmScore,
            enabled = round != null &&
                !round.completed &&
                !playerState.isLoading &&
                !playerState.isPlaying,
        )
        GhostButton(
            text = if (session.willBeGameOverAfterCompleting(round)) {
                "ثبت امتیاز و پایان بازی"
            } else {
                "پایان زودهنگام بازی"
            },
            onClick = onEndGame,
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun RoundResultScreen(
    session: GameSession,
    onContinue: () -> Unit,
) {
    val round = session.currentRound
    val team = round?.team ?: session.currentTeam
    val imitator = round?.let(session::imitatorFor)
    val guesser = round?.let(session::guesserFor)
    val judge = round?.judgePlayerId?.let(session::playerById)
    val teamScore = session.rankedTeams().firstOrNull { it.first.id == team.id }?.second ?: 0
    val nextTeam = if (session.isGameOver || session.teams.isEmpty()) {
        null
    } else {
        session.teams[(session.currentTeamIndex + 1) % session.teams.size]
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RbBackground)
            .padding(horizontal = 20.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.height(24.dp))
        TeamBadge(
            team = team,
            roundNumber = round?.let(session::roundNumberFor) ?: session.currentTeamRoundNumber,
            totalTurns = session.totalRoundsPerTeam,
        )
        Spacer(Modifier.height(10.dp))
        ScreenHeader(title = "نتیجهٔ نوبت", subtitle = team.displayName)

        Spacer(Modifier.height(14.dp))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("بازیکنان این نوبت", color = RbTextMuted, fontSize = 11.sp)
            imitator?.let {
                Text("تقلیدکننده", color = RbTextMuted, fontSize = 11.sp)
                PlayerIdentityLabel(it)
            }
            guesser?.let {
                Text("حدس‌زن", color = RbTextMuted, fontSize = 11.sp)
                PlayerIdentityLabel(it)
            }
            judge?.let {
                Text("داور", color = RbGold, fontSize = 11.sp)
                PlayerIdentityLabel(it)
            }
        }

        Spacer(Modifier.height(12.dp))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("پاسخ ثبت‌شده", color = RbTextMuted, fontSize = 11.sp)
            Text("آهنگ: ${round?.player2Answer.displayOrMissing()}", color = RbTextPrimary, fontSize = 14.sp)
            Text("هنرمند: ${round?.player2Artist.displayOrMissing()}", color = RbTextPrimary, fontSize = 14.sp)
            Divider(color = RbBorder, modifier = Modifier.padding(vertical = 8.dp))
            Text(
                "عنوان/نام فایل پاسخ اصلی: ${round?.songFile?.displayName ?: "در دسترس نیست"}",
                color = RbTextPrimary,
                fontSize = 14.sp,
            )
            Text(
                "نام هنرمند در مدل بازی ذخیره نشده است؛ نتیجه، امتیاز انتخاب‌شده توسط داور است.",
                color = RbTextMuted,
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "امتیاز داور: ${round?.scoreAwarded ?: 0} از ۴",
                color = RbAccentPurple,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            round?.scoreBreakdown?.let { breakdown ->
                Text(
                    "عنوان ${if (breakdown.titleCorrect) "درست" else "نادرست"} · " +
                        "هنرمند ${if (breakdown.artistCorrect) "درست" else "نادرست"} · " +
                        "اجرا ${if (breakdown.excerptPerformanceCorrect) "درست" else "نادرست"}",
                    color = RbTextMuted,
                    fontSize = 12.sp,
                )
            }
            Text("مجموع امتیاز ${team.displayName}: $teamScore", color = RbGold, fontSize = 15.sp)
        }

        CompletedRoundHistory(session = session)
        nextTeam?.let {
            Spacer(Modifier.height(12.dp))
            GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = RbAccentPurple.copy(alpha = 0.45f)) {
                Text("گوشی را به تیم بعدی بدهید", color = RbAccentPurple, fontWeight = FontWeight.SemiBold)
                Text(it.displayName, color = RbTextPrimary, fontSize = 15.sp)
                session.imitatorFor(it)?.let { player ->
                    Text("تقلیدکنندهٔ بعدی", color = RbTextMuted, fontSize = 11.sp)
                    PlayerIdentityLabel(player)
                }
                session.guesserFor(it)?.let { player ->
                    Text("حدس‌زن بعدی", color = RbTextMuted, fontSize = 11.sp)
                    PlayerIdentityLabel(player)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = if (session.isGameOver) "مشاهدهٔ نتیجهٔ نهایی →" else "تأیید نتیجه و تحویل گوشی →",
            onClick = onContinue,
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun CompletedRoundHistory(
    session: GameSession,
    excludeRound: Int? = null,
) {
    val rounds = session.rounds
        .filter { it.completed && it.roundNumber != excludeRound }
        .sortedBy { it.roundNumber }
    if (rounds.isEmpty()) return

    Spacer(Modifier.height(14.dp))
    Text("تاریخچهٔ نوبت‌های ثبت‌شده", color = RbTextMuted, fontSize = 12.sp)
    rounds.forEach { round ->
        Spacer(Modifier.height(8.dp))
        RoundHistoryCard(session, round)
    }
}

@Composable
internal fun RoundHistoryCard(
    session: GameSession,
    round: Round,
    expanded: Boolean = true,
    onToggleExpanded: (() -> Unit)? = null,
) {
    val imitator = session.imitatorFor(round)
    val guesser = session.guesserFor(round)
    val judge = round.judgePlayerId?.let(session::playerById)
    val teamScoreAtRound = session.rounds
        .filter {
            it.team.id == round.team.id &&
                it.completed &&
                it.roundNumber <= round.roundNumber
        }
        .sumOf { it.scoreAwarded }

    GlassCard(modifier = Modifier.fillMaxWidth(), onClick = onToggleExpanded) {
        Text(
            "چرخه ${session.roundNumberFor(round)} · نوبت بازی ${round.roundNumber} · ${round.team.displayName}",
            color = RbTextPrimary,
            fontWeight = FontWeight.Medium,
        )
        Text(
            "امتیاز داور: ${round.scoreAwarded} · مجموع تیم تا این نوبت: $teamScoreAtRound",
            color = RbGold,
            fontSize = 12.sp,
        )
        onToggleExpanded?.let {
            Text(
                if (expanded) "بستن جزئیات" else "نمایش جزئیات",
                color = RbAccentPurple,
                fontSize = 11.sp,
            )
        }
        if (expanded) {
            HorizontalDivider(color = RbBorder, modifier = Modifier.padding(vertical = 8.dp))
            Text("جزئیات ثبت‌شده توسط داور", color = RbTextMuted, fontSize = 11.sp)
            Text(
                "عنوان آهنگ: ${if (round.scoreBreakdown.titleCorrect) "درست · ۱ از ۱" else "نادرست · ۰ از ۱"}",
                color = RbTextMuted,
                fontSize = 11.sp,
            )
            Text(
                "هنرمند: ${if (round.scoreBreakdown.artistCorrect) "درست · ۱ از ۱" else "نادرست · ۰ از ۱"}",
                color = RbTextMuted,
                fontSize = 11.sp,
            )
            Text(
                "اجرای بخش آهنگ: ${
                    if (round.scoreBreakdown.excerptPerformanceCorrect) "درست · ۲ از ۲" else "نادرست · ۰ از ۲"
                }",
                color = RbTextMuted,
                fontSize = 11.sp,
            )
            imitator?.let {
                Text("تقلیدکننده", color = RbTextMuted, fontSize = 10.sp)
                PlayerIdentityLabel(it)
            }
            guesser?.let {
                Text("حدس‌زن", color = RbTextMuted, fontSize = 10.sp)
                PlayerIdentityLabel(it)
            }
            judge?.let {
                Text("داور: ${it.name}", color = RbTextMuted, fontSize = 11.sp)
            }
            Text(
                "عنوان حدس‌زده‌شده: ${round.player2Answer.displayOrMissing()}",
                color = RbTextPrimary,
                fontSize = 12.sp,
            )
            Text(
                "هنرمند حدس‌زده‌شده: ${round.player2Artist.displayOrMissing()}",
                color = RbTextPrimary,
                fontSize = 12.sp,
            )
            Text(
                "نام فایل صوتی: ${round.songFile?.displayName ?: "در دسترس نیست"}",
                color = RbTextMuted,
                fontSize = 12.sp,
            )
            Text(
                "نام هنرمند/عنوان تأییدشده در داده‌های بازی ذخیره نشده است.",
                color = RbTextMuted,
                fontSize = 11.sp,
            )
        }
    }
}

private fun String?.displayOrMissing(): String =
    this?.takeIf { it.isNotBlank() } ?: "ثبت نشده"
