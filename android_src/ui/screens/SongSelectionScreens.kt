package com.reversebeat.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reversebeat.domain.model.AnalysisResult
import com.reversebeat.domain.model.AudioPlayerState
import com.reversebeat.domain.model.ClipInfo
import com.reversebeat.domain.model.ClipSelectionRules
import com.reversebeat.domain.model.ClipSelectionSource
import com.reversebeat.domain.model.JudgeSelectionMode
import com.reversebeat.domain.model.Player
import com.reversebeat.domain.model.SongSelectionState
import com.reversebeat.domain.model.SongSelectionStep
import com.reversebeat.domain.model.Team
import com.reversebeat.domain.model.UiState
import com.reversebeat.ui.components.GhostButton
import com.reversebeat.ui.components.GlassCard
import com.reversebeat.ui.components.PlayerIdentityLabel
import com.reversebeat.ui.components.PrimaryButton
import com.reversebeat.ui.components.ScreenHeader
import com.reversebeat.ui.components.TeamBadge
import com.reversebeat.ui.theme.RbAccentPurple
import com.reversebeat.ui.theme.RbBackground
import com.reversebeat.ui.theme.RbBorder
import com.reversebeat.ui.theme.RbCard
import com.reversebeat.ui.theme.RbGold
import com.reversebeat.ui.theme.RbGreen
import com.reversebeat.ui.theme.RbRed
import com.reversebeat.ui.theme.RbTextMuted
import com.reversebeat.ui.theme.RbTextPrimary

@Composable
fun SongSelectionScreen(
    team: Team,
    players: List<Player>,
    imitator: Player,
    guesser: Player,
    judgePlayer: Player?,
    judgeSelectionMode: JudgeSelectionMode,
    selectedJudgeId: String?,
    roundNumber: Int,
    totalTurns: Int,
    selection: SongSelectionState,
    processingState: UiState<String>,
    playerState: AudioPlayerState,
    onPickSong: () -> Unit,
    onAnalyze: () -> Unit,
    onRetryAnalysis: () -> Unit,
    onReturnToSong: () -> Unit,
    onResumeClipSelection: () -> Unit,
    onShowClipEditor: () -> Unit,
    onCancelManualSelection: () -> Unit,
    onPreviewClip: (ClipInfo) -> Unit,
    onStopPreview: () -> Unit,
    onSelectClip: (ClipInfo) -> Unit,
    onAdjustClip: (Float) -> Unit,
    onConfirmClip: () -> Boolean,
    onSelectJudge: (String) -> Unit,
    onRandomJudge: () -> Boolean,
    onStartRound: () -> Unit,
) {
    var confirmationError by remember { mutableStateOf(false) }
    LaunchedEffect(selection.selectedClip, selection.step) {
        confirmationError = false
    }

    val analysis = (selection.analysisState as? UiState.Success)?.data
    val validCandidates = analysis?.candidates
        ?.filter { ClipSelectionRules.isValid(it, analysis.songDuration) }
        .orEmpty()
    val isAnalyzing = selection.analysisState is UiState.Loading

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RbBackground)
            .padding(horizontal = 20.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.height(24.dp))
        TeamBadge(team = team, roundNumber = roundNumber, totalTurns = totalTurns)
        Spacer(Modifier.height(8.dp))
        ScreenHeader(
            title = when (selection.step) {
                SongSelectionStep.ChooseSong -> "🎵 انتخاب آهنگ"
                SongSelectionStep.ChooseClip -> "✂️ انتخاب بخش چالش"
                SongSelectionStep.Ready -> "✅ آمادهٔ شروع"
            },
            subtitle = when (selection.step) {
                SongSelectionStep.ChooseSong -> "مرحلهٔ ۱ از ۳ · یک آهنگ انتخاب کنید"
                SongSelectionStep.ChooseClip -> "مرحلهٔ ۲ از ۳ · بخشی را برای چالش انتخاب کنید"
                SongSelectionStep.Ready -> "مرحلهٔ ۳ از ۳ · انتخاب نهایی را مرور کنید"
            },
        )
        Spacer(Modifier.height(14.dp))

        TurnRolesCard(
            team = team,
            players = players,
            imitator = imitator,
            guesser = guesser,
            judgePlayer = judgePlayer,
            judgeSelectionMode = judgeSelectionMode,
            selectedJudgeId = selectedJudgeId,
            onSelectJudge = onSelectJudge,
            onRandomJudge = onRandomJudge,
        )
        Spacer(Modifier.height(12.dp))

        if (processingState is UiState.Loading) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        color = RbAccentPurple,
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                    )
                    Text("در حال آماده‌سازی راند…", color = RbTextPrimary, fontSize = 14.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
        } else if (processingState is UiState.Error) {
            GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = RbRed.copy(alpha = 0.5f)) {
                Text(
                    "کلیپ آماده نشد. انتخاب شما حفظ شده است؛ دوباره شروع کنید.",
                    color = RbRed,
                    fontSize = 13.sp,
                )
            }
            Spacer(Modifier.height(12.dp))
        }

        when {
            isAnalyzing -> AnalysisLoadingCard()
            selection.analysisState is UiState.Error -> AnalysisErrorCard(
                message = selection.analysisState.message,
                onRetry = onRetryAnalysis,
                onPickSong = onPickSong,
            )
            selection.step == SongSelectionStep.ChooseSong -> ChooseSongStage(
                selection = selection,
                analysis = analysis,
                candidates = validCandidates,
                onPickSong = onPickSong,
                onAnalyze = onAnalyze,
                onRetryAnalysis = onRetryAnalysis,
                onResumeClipSelection = onResumeClipSelection,
            )
            selection.step == SongSelectionStep.ChooseClip -> ChooseClipStage(
                selection = selection,
                analysis = analysis,
                candidates = validCandidates,
                playerState = playerState,
                judgePlayer = judgePlayer,
                confirmationError = confirmationError,
                onPickSong = onPickSong,
                onReturnToSong = onReturnToSong,
                onCancelManualSelection = onCancelManualSelection,
                onPreviewClip = onPreviewClip,
                onStopPreview = onStopPreview,
                onSelectClip = onSelectClip,
                onAdjustClip = onAdjustClip,
                onConfirmClip = {
                    confirmationError = !onConfirmClip()
                },
                onRetryAnalysis = onRetryAnalysis,
            )
            else -> ReadyStage(
                selection = selection,
                analysis = analysis,
                judgePlayer = judgePlayer,
                processingState = processingState,
                onReturnToSong = onReturnToSong,
                onShowClipEditor = onShowClipEditor,
                onCancelManualSelection = onCancelManualSelection,
                onStartRound = onStartRound,
            )
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun TurnRolesCard(
    team: Team,
    players: List<Player>,
    imitator: Player,
    guesser: Player,
    judgePlayer: Player?,
    judgeSelectionMode: JudgeSelectionMode,
    selectedJudgeId: String?,
    onSelectJudge: (String) -> Unit,
    onRandomJudge: () -> Boolean,
) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Text("نقش‌های این نوبت", color = RbTextMuted, fontSize = 11.sp)
        PlayerIdentityLabel(imitator)
        PlayerIdentityLabel(guesser)
        if (players.size % 2 == 1) {
            Text("داور ثابت بازی", color = RbGold, fontSize = 12.sp)
            if (judgePlayer != null) PlayerIdentityLabel(judgePlayer)
        } else {
            Text("داور از تیم‌های دیگر انتخاب می‌شود.", color = RbTextMuted, fontSize = 12.sp)
            if (judgeSelectionMode == JudgeSelectionMode.MutualAgreement) {
                players.filterNot { it.id in team.playerIds }.forEach { candidate ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (candidate.id == selectedJudgeId) {
                                    RbAccentPurple.copy(alpha = 0.16f)
                                } else {
                                    RbCard
                                },
                            )
                            .clickable { onSelectJudge(candidate.id) }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlayerIdentityLabel(candidate, modifier = Modifier.weight(1f))
                        if (candidate.id == selectedJudgeId) {
                            Text("داور", color = RbGreen, fontSize = 12.sp)
                        }
                    }
                }
            } else {
                GhostButton(
                    text = if (judgePlayer == null) "🎲 انتخاب تصادفی داور" else "🎲 قرعه‌کشی دوباره",
                    onClick = { onRandomJudge() },
                )
                if (judgePlayer != null) {
                    Text("داور انتخاب‌شده", color = RbGreen, fontSize = 12.sp)
                    PlayerIdentityLabel(judgePlayer)
                }
            }
        }
        if (judgePlayer == null) {
            Text("برای ادامهٔ نوبت، ابتدا داور را انتخاب کنید.", color = RbRed, fontSize = 12.sp)
        }
    }
}

@Composable
private fun ChooseSongStage(
    selection: SongSelectionState,
    analysis: AnalysisResult?,
    candidates: List<ClipInfo>,
    onPickSong: () -> Unit,
    onAnalyze: () -> Unit,
    onRetryAnalysis: () -> Unit,
    onResumeClipSelection: () -> Unit,
) {
    ScreenHeader(title = "🎧 انتخاب آهنگ", subtitle = "فایل صوتی‌ای را انتخاب کنید که گروه می‌شناسد.")
    Spacer(Modifier.height(10.dp))

    val song = selection.selectedSong
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (song != null) RbAccentPurple.copy(alpha = 0.5f) else RbBorder,
    ) {
        Text(if (song == null) "هنوز آهنگی انتخاب نشده" else "آهنگ انتخاب‌شده", color = RbTextMuted, fontSize = 12.sp)
        Text(song?.displayName ?: "MP3، WAV یا AAC", color = RbTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        if (song != null && song.durationMs > 0L) {
            Text("مدت: ${formatTime(song.durationMs / 1_000f)}", color = RbTextMuted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(8.dp))
        GhostButton(
            text = if (song == null) "انتخاب فایل آهنگ" else "انتخاب آهنگ دیگر",
            onClick = onPickSong,
        )
    }

    Spacer(Modifier.height(10.dp))
    Text(
        "بعد از انتخاب، آهنگ بررسی می‌شود تا بخش‌های مناسب برای چالش پیشنهاد شوند.",
        color = RbTextMuted,
        fontSize = 13.sp,
    )

    if (analysis != null && candidates.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = RbGreen.copy(alpha = 0.4f)) {
            Text("پیشنهادها آماده‌اند", color = RbGreen, fontWeight = FontWeight.SemiBold)
            Text("${candidates.size} بخش قابل انتخاب · مدت آهنگ ${formatTime(analysis.songDuration)}", color = RbTextMuted, fontSize = 12.sp)
        }
        PrimaryButton("رفتن به انتخاب بخش ←", onClick = onResumeClipSelection)
    } else if (analysis != null) {
        Spacer(Modifier.height(10.dp))
        EmptyCandidatesCard()
        PrimaryButton("تلاش دوباره", onClick = onRetryAnalysis)
    } else {
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = "تحلیل آهنگ و یافتن بخش‌ها ←",
            onClick = onAnalyze,
            enabled = song != null,
        )
    }
}

@Composable
private fun AnalysisLoadingCard() {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(
                color = RbAccentPurple,
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.dp,
            )
            Column {
                Text("در حال بررسی آهنگ…", color = RbTextPrimary, fontSize = 14.sp)
                Text("پیدا کردن بخش‌های مناسب ممکن است کمی طول بکشد.", color = RbTextMuted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun AnalysisErrorCard(
    message: String,
    onRetry: () -> Unit,
    onPickSong: () -> Unit,
) {
    GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = RbRed.copy(alpha = 0.5f)) {
        Text("تحلیل کامل نشد", color = RbRed, fontWeight = FontWeight.SemiBold)
        Text(message, color = RbTextMuted, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        PrimaryButton("تلاش دوباره", onClick = onRetry)
        GhostButton("انتخاب آهنگ دیگر", onClick = onPickSong)
    }
}

@Composable
private fun EmptyCandidatesCard() {
    GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = RbGold.copy(alpha = 0.45f)) {
        Text("بخشی برای پیشنهاد پیدا نشد", color = RbGold, fontWeight = FontWeight.SemiBold)
        Text(
            "می‌توانید تحلیل را دوباره اجرا کنید یا آهنگ دیگری انتخاب کنید.",
            color = RbTextMuted,
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun ChooseClipStage(
    selection: SongSelectionState,
    analysis: AnalysisResult?,
    candidates: List<ClipInfo>,
    playerState: AudioPlayerState,
    judgePlayer: Player?,
    confirmationError: Boolean,
    onPickSong: () -> Unit,
    onReturnToSong: () -> Unit,
    onCancelManualSelection: () -> Unit,
    onPreviewClip: (ClipInfo) -> Unit,
    onStopPreview: () -> Unit,
    onSelectClip: (ClipInfo) -> Unit,
    onAdjustClip: (Float) -> Unit,
    onConfirmClip: () -> Unit,
    onRetryAnalysis: () -> Unit,
) {
    val song = selection.selectedSong
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Text("آهنگ چالش", color = RbTextMuted, fontSize = 11.sp)
        Text(song?.displayName ?: "آهنگ انتخاب نشده", color = RbTextPrimary, fontSize = 14.sp)
        if (analysis != null) {
            Text("مدت آهنگ: ${formatTime(analysis.songDuration)}", color = RbTextMuted, fontSize = 12.sp)
        }
        if (!selection.isManualOverride) {
            GhostButton("← بازگشت به انتخاب آهنگ", onClick = onReturnToSong)
        }
    }

    val result = analysis
    if (result == null || candidates.isEmpty()) {
        Spacer(Modifier.height(12.dp))
        EmptyCandidatesCard()
        PrimaryButton("تلاش دوباره", onClick = onRetryAnalysis)
        if (!selection.isManualOverride) {
            GhostButton("انتخاب آهنگ دیگر", onClick = onPickSong)
        } else {
            GhostButton("بازگشت به نوبت", onClick = onCancelManualSelection)
        }
        return
    }

    Spacer(Modifier.height(12.dp))
    Text(
        if (result.analysisSuccessful) {
            "پیشنهاد خودکار آماده است؛ پیش‌نمایش کنید و در صورت تمایل گزینهٔ دیگری بردارید."
        } else {
            "این پیشنهادها تقریبی‌اند؛ برای شنیدن، پیش‌نمایش هر بخش را پخش کنید."
        },
        color = RbTextMuted,
        fontSize = 13.sp,
    )
    Spacer(Modifier.height(8.dp))

    result.bestClip?.takeIf { it in candidates }?.let { recommended ->
        ClipOptionCard(
            clip = recommended,
            label = "پیشنهاد خودکار",
            isSelected = selection.selectedClip == recommended,
            isPlaying = playerState.isPlaying && selection.previewedClip == recommended,
            previewLoading = selection.previewState is UiState.Loading,
            onSelect = { onSelectClip(recommended) },
            onPreview = { onPreviewClip(recommended) },
            onStopPreview = onStopPreview,
        )
        Spacer(Modifier.height(8.dp))
    }

    val alternatives = result.alternatives.filter { it in candidates }
    if (alternatives.isNotEmpty()) {
        Text("گزینه‌های دیگر", color = RbTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        alternatives.forEachIndexed { index, clip ->
            ClipOptionCard(
                clip = clip,
                label = "جایگزین ${index + 1}",
                isSelected = selection.selectedClip == clip,
                isPlaying = playerState.isPlaying && selection.previewedClip == clip,
                previewLoading = selection.previewState is UiState.Loading,
                onSelect = { onSelectClip(clip) },
                onPreview = { onPreviewClip(clip) },
                onStopPreview = onStopPreview,
            )
            Spacer(Modifier.height(8.dp))
        }
    }

    selection.previewedClip?.let { previewed ->
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = RbAccentPurple.copy(alpha = 0.4f),
        ) {
            Text("پیش‌نمایش: ${clipRange(previewed)}", color = RbAccentPurple, fontSize = 12.sp)
            when (selection.previewState) {
                UiState.Loading -> Text("در حال آماده‌سازی پیش‌نمایش…", color = RbTextMuted, fontSize = 12.sp)
                is UiState.Error -> Text(selection.previewState.message, color = RbRed, fontSize = 12.sp)
                is UiState.Success -> Text(
                    if (playerState.isPlaying) "در حال پخش بخش اصلی آهنگ"
                    else "پیش‌نمایش پایان یافت.",
                    color = RbTextMuted,
                    fontSize = 12.sp,
                )
                else -> Unit
            }
            if (selection.previewState is UiState.Loading || playerState.isPlaying) {
                GhostButton("⏹ توقف پیش‌نمایش", onClick = onStopPreview)
            }
        }
    }

    val selected = selection.selectedClip
    if (selected != null) {
        Spacer(Modifier.height(8.dp))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                when (selection.selectionSource) {
                    ClipSelectionSource.Recommended -> "بخش انتخابی · پیشنهاد خودکار"
                    ClipSelectionSource.Alternative -> "بخش انتخابی · جایگزین"
                    ClipSelectionSource.Manual -> "بخش انتخابی · تنظیم‌شده توسط شما"
                    null -> "بخش انتخابی"
                },
                color = RbTextPrimary,
                fontWeight = FontWeight.Medium,
            )
            Text(clipRange(selected), color = RbAccentPurple, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text("مدت کلیپ: ${formatTime(selected.durationSec)}", color = RbTextMuted, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            Text("برای جابه‌جایی، نوار را بکشید. طول کلیپ ثابت می‌ماند.", color = RbTextMuted, fontSize = 12.sp)
            ClipTimeline(
                clip = selected,
                songDurationSec = result.songDuration,
                onPositionChange = onAdjustClip,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("شروع ${formatTime(selected.startSec)}", color = RbTextMuted, fontSize = 11.sp)
                Text(
                    "پایان ${formatTime(selected.startSec + selected.durationSec)}",
                    color = RbTextMuted,
                    fontSize = 11.sp,
                )
            }
            val selectedPreviewActive = selection.previewedClip == selected &&
                (selection.previewState is UiState.Loading || playerState.isPlaying)
            GhostButton(
                text = if (selectedPreviewActive) {
                    "⏹ توقف پیش‌نمایش"
                } else {
                    "▶ پیش‌نمایش بخش انتخابی · صدای اصلی"
                },
                onClick = {
                    if (selectedPreviewActive) onStopPreview() else onPreviewClip(selected)
                },
            )
        }
        if (confirmationError) {
            Text("این بخش از محدودهٔ آهنگ خارج است؛ بخش دیگری انتخاب کنید.", color = RbRed, fontSize = 12.sp)
        }
        PrimaryButton("تأیید این بخش ←", onClick = onConfirmClip)
    } else {
        Text("برای دیدن بازه و تنظیم دستی، ابتدا یک پیشنهاد را انتخاب کنید.", color = RbTextMuted, fontSize = 12.sp)
    }

    if (selection.isManualOverride) {
        GhostButton("بازگشت به نوبت", onClick = onCancelManualSelection)
    } else {
        GhostButton("انتخاب آهنگ دیگر", onClick = onPickSong)
    }
    if (judgePlayer == null) {
        Text("پیش از شروع راند، داور این نوبت را هم انتخاب کنید.", color = RbRed, fontSize = 12.sp)
    }
}

@Composable
private fun ClipOptionCard(
    clip: ClipInfo,
    label: String,
    isSelected: Boolean,
    isPlaying: Boolean,
    previewLoading: Boolean,
    onSelect: () -> Unit,
    onPreview: () -> Unit,
    onStopPreview: () -> Unit,
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (isSelected) RbAccentPurple else RbBorder,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, color = if (isSelected) RbAccentPurple else RbTextPrimary, fontWeight = FontWeight.Medium)
            if (isSelected) Text("منتخب", color = RbGreen, fontSize = 12.sp)
        }
        Text("${clipRange(clip)} · ${formatTime(clip.durationSec)}", color = RbTextMuted, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onSelect,
                modifier = Modifier.weight(1f),
            ) {
                Text(if (isSelected) "انتخاب‌شده" else "انتخاب این بخش")
            }
            OutlinedButton(
                onClick = if (isPlaying) onStopPreview else onPreview,
                enabled = !previewLoading || isPlaying,
                modifier = Modifier.weight(1f),
            ) {
                Text(if (isPlaying) "⏹ توقف" else "▶ پیش‌نمایش")
            }
        }
    }
}

@Composable
private fun ClipTimeline(
    clip: ClipInfo,
    songDurationSec: Float,
    onPositionChange: (Float) -> Unit,
) {
    val timelineModifier = Modifier
        .fillMaxWidth()
        .height(58.dp)
        .clip(RoundedCornerShape(10.dp))
        .pointerInput(songDurationSec, clip.durationSec) {
            val inset = 10.dp.toPx()
            val usableWidth = (size.width - 2 * inset).coerceAtLeast(1f)
            fun positionAt(x: Float): Float =
                (((x - inset) / usableWidth).coerceIn(0f, 1f)) * songDurationSec

            detectDragGestures(
                onDragStart = { point ->
                    onPositionChange(positionAt(point.x))
                },
                onDrag = { change, _ ->
                    change.consume()
                    onPositionChange(positionAt(change.position.x))
                },
            )
        }

    Canvas(timelineModifier) {
        drawRoundRect(
            color = RbCard,
            cornerRadius = CornerRadius(10.dp.toPx()),
        )
        val inset = 10.dp.toPx()
        val trackWidth = (size.width - 2 * inset).coerceAtLeast(1f)
        val centerY = size.height / 2
        for (tick in 0..10) {
            val x = inset + trackWidth * tick / 10f
            val tickHeight = if (tick % 5 == 0) 12.dp.toPx() else 6.dp.toPx()
            drawLine(
                color = RbTextMuted.copy(alpha = 0.45f),
                start = Offset(x, centerY - tickHeight / 2),
                end = Offset(x, centerY + tickHeight / 2),
                strokeWidth = 1.dp.toPx(),
            )
        }
        if (songDurationSec > 0f) {
            val startFraction = (clip.startSec / songDurationSec).coerceIn(0f, 1f)
            val endFraction = ((clip.startSec + clip.durationSec) / songDurationSec).coerceIn(0f, 1f)
            val left = inset + trackWidth * startFraction
            val right = inset + trackWidth * endFraction
            drawRoundRect(
                color = RbAccentPurple.copy(alpha = 0.4f),
                topLeft = Offset(left, centerY - 15.dp.toPx()),
                size = Size((right - left).coerceAtLeast(3.dp.toPx()), 30.dp.toPx()),
                cornerRadius = CornerRadius(8.dp.toPx()),
            )
            drawLine(
                color = RbAccentPurple,
                start = Offset(left, centerY - 20.dp.toPx()),
                end = Offset(left, centerY + 20.dp.toPx()),
                strokeWidth = 3.dp.toPx(),
            )
            drawLine(
                color = RbAccentPurple,
                start = Offset(right, centerY - 20.dp.toPx()),
                end = Offset(right, centerY + 20.dp.toPx()),
                strokeWidth = 3.dp.toPx(),
            )
            drawRoundRect(
                color = RbBorder,
                cornerRadius = CornerRadius(10.dp.toPx()),
                style = Stroke(width = 1.dp.toPx()),
            )
        }
    }
}

@Composable
private fun ReadyStage(
    selection: SongSelectionState,
    analysis: AnalysisResult?,
    judgePlayer: Player?,
    processingState: UiState<String>,
    onReturnToSong: () -> Unit,
    onShowClipEditor: () -> Unit,
    onCancelManualSelection: () -> Unit,
    onStartRound: () -> Unit,
) {
    val song = selection.selectedSong
    val clip = selection.selectedClip
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = RbGreen.copy(alpha = 0.5f),
    ) {
        Text("آمادهٔ شروع راند", color = RbGreen, fontWeight = FontWeight.SemiBold)
        Text(song?.displayName ?: "آهنگ انتخابی", color = RbTextPrimary, fontSize = 15.sp)
        if ((song?.durationMs ?: 0L) > 0L) {
            Text("مدت آهنگ: ${formatTime((song?.durationMs ?: 0L) / 1_000f)}", color = RbTextMuted, fontSize = 12.sp)
        }
        if (clip != null && analysis != null) {
            Text("کلیپ ${clipRange(clip)} · ${formatTime(clip.durationSec)}", color = RbAccentPurple, fontSize = 14.sp)
        }
        if (judgePlayer != null) {
            Text("داور: ${judgePlayer.name}", color = RbGold, fontSize = 12.sp)
        } else {
            Text("ابتدا داور این نوبت را انتخاب کنید.", color = RbRed, fontSize = 12.sp)
        }
    }
    Spacer(Modifier.height(10.dp))
    GhostButton("ویرایش بخش انتخابی", onClick = onShowClipEditor)
    if (!selection.isManualOverride) {
        GhostButton("← بازگشت به انتخاب آهنگ", onClick = onReturnToSong)
    }
    if (selection.isManualOverride) {
        GhostButton("لغو و بازگشت به نوبت", onClick = onCancelManualSelection)
    }
    PrimaryButton(
        text = if (processingState is UiState.Loading) "در حال آماده‌سازی…" else "شروع راند 🎵",
        onClick = onStartRound,
        enabled = selection.isClipConfirmed &&
            song != null &&
            clip != null &&
            analysis != null &&
            judgePlayer != null &&
            processingState !is UiState.Loading,
    )
}

private fun clipRange(clip: ClipInfo): String =
    "${formatTime(clip.startSec)} – ${formatTime(clip.startSec + clip.durationSec)}"

private fun formatTime(seconds: Float): String {
    val totalSeconds = seconds.toInt().coerceAtLeast(0)
    return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}
