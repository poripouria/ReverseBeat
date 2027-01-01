// ─────────────────────────────────────────────────────────────────────────────
// ui/screens/RoundInteractionScreens.kt
// Scoring screen for judges and Round Result presentation screen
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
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
import com.reversebeat.domain.model.Round
import com.reversebeat.domain.model.RoundScoreBreakdown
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
import com.reversebeat.ui.theme.RbGreen
import com.reversebeat.ui.theme.RbRadius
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RbBackground),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp)
                .padding(bottom = 85.dp)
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
                Text("نقش‌های این نوبت", color = RbTextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    imitator?.let {
                        Column {
                            Text("تقلیدکننده", color = RbTextMuted, fontSize = 11.sp)
                            PlayerIdentityLabel(it)
                        }
                    }
                    guesser?.let {
                        Column {
                            Text("حدس‌زن", color = RbTextMuted, fontSize = 11.sp)
                            PlayerIdentityLabel(it)
                        }
                    }
                    judge?.let {
                        Column {
                            Text("داور", color = RbGold, fontSize = 11.sp)
                            PlayerIdentityLabel(it)
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // ── Submitted Guess & Original Clip Audio ─────────────────────────
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("حدس‌های ثبت‌شده توسط حدس‌زن", color = RbTextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text("نام آهنگ: ${round?.player2Answer.displayOrMissing()}", color = RbTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("نام هنرمند: ${round?.player2Artist.displayOrMissing()}", color = RbTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)

                HorizontalDivider(color = RbBorder, modifier = Modifier.padding(vertical = 10.dp))

                Text("آهنگ اصلی جهت مقایسهٔ داور", color = RbTextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(
                    "عنوان/فایل اصلی: ${round?.songFile?.displayName ?: "در دسترس نیست"}",
                    color = RbTextPrimary,
                    fontSize = 14.sp,
                )
                Spacer(Modifier.height(8.dp))

                LinearProgressIndicator(
                    progress = { playerState.progressFraction.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(RbRadius.sm)),
                )
                Spacer(Modifier.height(6.dp))

                Text(
                    when {
                        playerState.isLoading -> "در حال آماده‌سازی بخش اصلی آهنگ…"
                        playerState.errorMessage != null -> playerState.errorMessage
                        playerState.isPlaying -> "در حال پخش بخش اصلی آهنگ"
                        playerState.isPaused -> "پخش آهنگ مکث شده است."
                        playerState.isCompleted -> "پخش تمام شد."
                        else -> "داور می‌تواند برای بررسی، بخش اصلی آهنگ را گوش دهد."
                    },
                    color = if (playerState.errorMessage != null) RbRed else RbTextMuted,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(8.dp))

                GhostButton(
                    text = when {
                        playerState.isPlaying -> "⏸ مکث"
                        playerState.isPaused -> "▶ ادامه پخش"
                        playerState.isCompleted -> "↩ پخش مجدد بخش اصلی"
                        else -> "▶ پخش بخش اصلی آهنگ"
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

            // ── Judge Score Breakdown Controls ────────────────────────────────
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("امتیاز نهایی داور", color = RbTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("$score از ۴ امتیاز", color = RbGold, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    "عنوان: ۱ امتیاز · هنرمند: ۱ امتیاز · اجرای درست بخش: ۲ امتیاز",
                    color = RbTextMuted,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(12.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val titleOk = round?.scoreBreakdown?.titleCorrect == true
                    GhostButton(
                        text = "${if (titleOk) "✓" else "○"} عنوان آهنگ درست بود (۱+ امتیاز)",
                        onClick = {
                            round?.let {
                                onUpdateScoreBreakdown(
                                    team.id,
                                    it.scoreBreakdown.copy(titleCorrect = !it.scoreBreakdown.titleCorrect),
                                )
                            }
                        },
                        enabled = round != null && !round.completed && !playerState.isLoading,
                    )

                    val artistOk = round?.scoreBreakdown?.artistCorrect == true
                    GhostButton(
                        text = "${if (artistOk) "✓" else "○"} نام خواننده/هنرمند درست بود (۱+ امتیاز)",
                        onClick = {
                            round?.let {
                                onUpdateScoreBreakdown(
                                    team.id,
                                    it.scoreBreakdown.copy(artistCorrect = !it.scoreBreakdown.artistCorrect),
                                )
                            }
                        },
                        enabled = round != null && !round.completed && !playerState.isLoading,
                    )

                    val perfOk = round?.scoreBreakdown?.excerptPerformanceCorrect == true
                    GhostButton(
                        text = "${if (perfOk) "✓" else "○"} اجرای بخش آهنگ شبیه و درست بود (۲+ امتیاز)",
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
                        enabled = round != null && !round.completed && !playerState.isLoading,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "مجموع کل امتیازات ${team.displayName} تا این نوبت: $teamScore",
                    color = RbGold,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            Spacer(Modifier.height(16.dp))
        }

        // ── Sticky Persistent Bottom Action Bar ─────────────────────────────────
        PersistentBottomBar(
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            GhostButton(
                text = if (session.willBeGameOverAfterCompleting(round)) "پایان بازی" else "پایان زودهنگام",
                onClick = onEndGame,
                modifier = Modifier.weight(1f),
            )
            PrimaryButton(
                text = "تأیید امتیاز و ادامه →",
                onClick = onConfirmScore,
                enabled = round != null && !round.completed && !playerState.isLoading && !playerState.isPlaying,
                modifier = Modifier.weight(2f),
            )
        }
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
            TeamBadge(
                team = team,
                roundNumber = round?.let(session::roundNumberFor) ?: session.currentTeamRoundNumber,
                totalTurns = session.totalRoundsPerTeam,
            )
            Spacer(Modifier.height(10.dp))
            ScreenHeader(title = "🎯 نتیجهٔ این نوبت", subtitle = team.displayName)

            Spacer(Modifier.height(14.dp))
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("بازیکنان این نوبت", color = RbTextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    imitator?.let {
                        Column {
                            Text("تقلیدکننده", color = RbTextMuted, fontSize = 11.sp)
                            PlayerIdentityLabel(it)
                        }
                    }
                    guesser?.let {
                        Column {
                            Text("حدس‌زن", color = RbTextMuted, fontSize = 11.sp)
                            PlayerIdentityLabel(it)
                        }
                    }
                    judge?.let {
                        Column {
                            Text("داور", color = RbGold, fontSize = 11.sp)
                            PlayerIdentityLabel(it)
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("پاسخ حدس‌زده‌شده", color = RbTextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                Text("آهنگ: ${round?.player2Answer.displayOrMissing()}", color = RbTextPrimary, fontSize = 14.sp)
                Text("هنرمند: ${round?.player2Artist.displayOrMissing()}", color = RbTextPrimary, fontSize = 14.sp)
                HorizontalDivider(color = RbBorder, modifier = Modifier.padding(vertical = 8.dp))
                Text(
                    "عنوان فایل اصلی: ${round?.songFile?.displayName ?: "در دسترس نیست"}",
                    color = RbTextPrimary,
                    fontSize = 14.sp,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "امتیاز کسب‌شده در این نوبت: ${round?.scoreAwarded ?: 0} از ۴",
                    color = RbAccentPurple,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                round?.scoreBreakdown?.let { breakdown ->
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "عنوان: ${if (breakdown.titleCorrect) "✓" else "✕"} · " +
                            "هنرمند: ${if (breakdown.artistCorrect) "✓" else "✕"} · " +
                            "اجرا: ${if (breakdown.excerptPerformanceCorrect) "✓" else "✕"}",
                        color = RbTextMuted,
                        fontSize = 12.sp,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text("مجموع کل امتیازات ${team.displayName}: $teamScore", color = RbGold, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }

            nextTeam?.let {
                Spacer(Modifier.height(12.dp))
                GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = RbAccentPurple.copy(alpha = 0.5f)) {
                    Text("📱 گوشی را به تیم بعدی بدهید:", color = RbAccentPurple, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(it.displayName, color = RbTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(16.dp))
        }

        // ── Sticky Persistent Bottom Action Bar ─────────────────────────────────
        PersistentBottomBar(
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            PrimaryButton(
                text = if (session.isGameOver) "مشاهدهٔ نتیجهٔ نهایی →" else "تأیید نتیجه و تحویل گوشی →",
                onClick = onContinue,
            )
        }
    }
}

private fun String?.displayOrMissing(): String =
    this?.takeIf { it.isNotBlank() } ?: "ثبت نشده"
