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
// ui/screens/PlayerRegistrationScreen.kt
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerRegistrationScreen(
    players: List<Player>,
    judgeId: String?,
    teams: List<Team>,
    onAddPlayer: (String) -> Unit,
    onRemovePlayer: (String) -> Unit,
    onRenamePlayer: (String, String) -> Unit,
    onSetJudge: (String) -> Unit,
    onAutoAssign: () -> Unit,
    onNext: () -> Unit,
) {
    var newPlayerName by remember { mutableStateOf("") }
    var editingPlayerId by remember { mutableStateOf<String?>(null) }
    var editingName by remember { mutableStateOf("") }
    val canProceed = players.size >= 4
    val gamePlayers = players.filter { it.id != judgeId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RbBackground)
            .padding(horizontal = 20.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.height(24.dp))

        ScreenHeader(
            title = "👥 ثبت بازیکنان",
            subtitle = "حداقل ۴ نفر · تعداد باید زوج باشد",
        )

        Spacer(Modifier.height(20.dp))

        // ── Add player ─────────────────────────────────────────
        GlassCard {
            Text("بازیکنان (${players.size})", color = RbTextMuted, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                players.forEach { player ->
                    val isJudge = player.id == judgeId
                    val isSelected = editingPlayerId == player.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isSelected) RbAccentPurple.copy(alpha = 0.12f) else RbCard
                            )
                            .border(
                                1.dp,
                                if (isSelected) RbAccentPurple.copy(alpha = 0.45f) else RbBorder,
                                RoundedCornerShape(12.dp),
                            )
                            .clickable {
                                editingPlayerId = player.id
                                editingName = player.name
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(player.name, color = RbTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            if (isJudge) {
                                Spacer(Modifier.height(2.dp))
                                Text("داور", color = RbGold, fontSize = 12.sp)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (!isJudge) {
                                OutlinedButton(
                                    onClick = { onSetJudge(player.id) },
                                    modifier = Modifier.height(32.dp),
                                ) {
                                    Text("داور", fontSize = 12.sp)
                                }
                            }
                            OutlinedButton(
                                onClick = { onRemovePlayer(player.id) },
                                modifier = Modifier.height(32.dp),
                            ) {
                                Text("حذف", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            if (editingPlayerId != null) {
                GlassCard {
                    Text("ویرایش نام بازیکن", color = RbTextMuted, fontSize = 11.sp)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editingName,
                        onValueChange = { editingName = it },
                        placeholder = { Text("نام جدید", color = RbTextMuted) },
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GhostButton(
                            text = "انصراف",
                            onClick = {
                                editingPlayerId = null
                                editingName = ""
                            },
                            modifier = Modifier.weight(1f),
                        )
                        PrimaryButton(
                            text = "ذخیره",
                            onClick = {
                                val id = editingPlayerId
                                if (id != null) {
                                    onRenamePlayer(id, editingName)
                                }
                                editingPlayerId = null
                                editingName = ""
                            },
                            enabled = editingName.isNotBlank(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newPlayerName,
                    onValueChange = { newPlayerName = it },
                    placeholder = { Text("نام بازیکن جدید", color = RbTextMuted) },
                    modifier = Modifier.weight(1f),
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
                IconButton(
                    onClick = {
                        onAddPlayer(newPlayerName)
                        newPlayerName = ""
                    },
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(RbAccentPurple.copy(alpha = 0.15f)),
                ) {
                    Text("+", fontSize = 24.sp, color = RbAccentPurple)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // ── Teams preview ──────────────────────────────────────
        if (teams.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                teams.forEach { team ->
                    TeamCard(team = team, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        if (gamePlayers.size >= 4 && gamePlayers.size % 2 == 0) {
            GhostButton(
                text = "🎲 تقسیم تیمی خودکار",
                onClick = onAutoAssign,
            )
            Spacer(Modifier.height(12.dp))
        }

        Spacer(Modifier.height(12.dp))

        PrimaryButton(
            text = "انتخاب آهنگ ←",
            onClick = onNext,
            enabled = canProceed && teams.isNotEmpty(),
        )

        Spacer(Modifier.height(24.dp))
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// ui/screens/SongSelectionScreen.kt
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun SongSelectionScreen(
    team: Team,
    imitator: Player,
    guesser: Player,
    roundNumber: Int,
    totalTurns: Int,
    selectedSong: SongFile?,
    analysisState: UiState<AnalysisResult>,
    processingState: UiState<String>,
    selectedClip: ClipInfo?,
    manualSelectionEnabled: Boolean,
    onPickSong: () -> Unit,
    onPreviewClip: (ClipInfo) -> Unit,
    onSelectClip: (ClipInfo) -> Unit,
    onRetry: () -> Unit,
    onStartRound: () -> Unit,
) {
    var manualStartText by remember { mutableStateOf("") }
    var manualStartSec by remember { mutableStateOf(0f) }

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
        ScreenHeader(title = "🎵 انتخاب آهنگ", subtitle = "داور فایل موسیقی را انتخاب می‌کند")
        Spacer(Modifier.height(20.dp))

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("نقش‌های این نوبت", color = RbTextMuted, fontSize = 11.sp)
            Spacer(Modifier.height(6.dp))
            Text("تقلید: ${imitator.name}  ·  حدس: ${guesser.name}", color = RbTextPrimary, fontSize = 14.sp)
        }

        Spacer(Modifier.height(12.dp))

        when (processingState) {
            UiState.Loading -> {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("در حال آماده‌سازی نوبت...", color = RbTextPrimary, fontSize = 14.sp)
                }
                Spacer(Modifier.height(12.dp))
            }
            is UiState.Error -> {
                ErrorCard(message = processingState.message, onRetry = onStartRound)
                Spacer(Modifier.height(12.dp))
            }
            else -> Unit
        }

        // ── File picker card ───────────────────────────────────
        GlassCard(
            onClick = onPickSong,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
            ) {
                Text(
                    text = if (selectedSong != null) "✅" else "📁",
                    fontSize = 40.sp,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = selectedSong?.displayName ?: "برای انتخاب فایل کلیک کنید",
                    color = if (selectedSong != null) RbTextPrimary else RbTextMuted,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                )
                if (selectedSong == null) {
                    Spacer(Modifier.height(4.dp))
                    Text("MP3 · WAV · AAC", color = RbTextMuted, fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // ── Analysis result ────────────────────────────────────
        when (val state = analysisState) {
            is UiState.Loading -> {
                GlassCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            color = RbAccentPurple,
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                        )
                        Column {
                            Text("در حال بررسی صدا...", color = RbTextPrimary, fontSize = 14.sp)
                            Text("رتبه‌بندی تقریبی بخش‌های آهنگ", color = RbTextMuted, fontSize = 12.sp)
                        }
                    }
                }
            }

            is UiState.Success -> {
                val result = state.data
                val clipDuration = result.bestClip.durationSec
                val windowDuration = clipDuration
                val maxStart = (result.songDuration - windowDuration).coerceAtLeast(0f)

                fun fmt(sec: Float): String {
                    val total = sec.toInt().coerceAtLeast(0)
                    val minutes = total / 60
                    val seconds = total % 60
                    return "${minutes}:${seconds.toString().padStart(2, '0')}"
                }

                LaunchedEffect(result.jobId) {
                    manualStartSec = (
                        if (result.analysisSuccessful || result.suggestionsAvailable) {
                            result.bestClip.startSec
                        } else {
                            0f
                        }
                    )
                        .coerceIn(0f, maxStart)
                    manualStartText = manualStartSec.toInt().toString()
                }

                fun buildManualClip(startSec: Float): ClipInfo {
                    val clampedStart = startSec.coerceIn(0f, maxStart)
                    return ClipInfo(
                        startSec = clampedStart,
                        endSec = clampedStart + clipDuration,
                        durationSec = clipDuration,
                        confidence = 0f,
                        vocalEnergy = 0f,
                    )
                }

                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            when {
                                result.analysisSuccessful -> "🤖 تحلیل صدا"
                                result.suggestionsAvailable -> "🔎 رتبه‌بندی تقریبی روی گوشی"
                                else -> "✂️ انتخاب دستی"
                            },
                            color = RbTextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        SuccessBadge(if (result.analysisSuccessful) "آماده" else "انتخاب دستی")
                    }
                    Spacer(Modifier.height(12.dp))

                    if (manualSelectionEnabled) {
                        if (!result.analysisSuccessful) {
                            Text(
                                result.analysisMessage?.takeIf { it.isNotBlank() }
                                    ?: if (result.suggestionsAvailable) {
                                        "پیشنهادهای آزمایشی کالیبره نشده‌اند؛ پیش از شروع دستی تأیید کنید."
                                    } else {
                                        "تشخیص قابل‌اعتماد وکال انجام نشد؛ یک بخش شش‌ثانیه‌ای را دستی انتخاب کنید."
                                    },
                                color = RbTextMuted,
                                fontSize = 12.sp,
                            )
                            Spacer(Modifier.height(8.dp))
                        }

                        if (result.analysisSuccessful || result.suggestionsAvailable) {
                            Text(
                                if (result.analysisSuccessful) {
                                    "بهترین بخش وکال:"
                                } else {
                                    "پیشنهادهای تقریبی:"
                                },
                                color = RbTextMuted,
                                fontSize = 12.sp,
                            )
                            Spacer(Modifier.height(6.dp))
                            AlternativeClipRow(
                                clip = result.bestClip,
                                isSelected = selectedClip == result.bestClip,
                                displayLabel = "${fmt(result.bestClip.startSec)} – ${fmt(result.bestClip.endSec)}",
                                onPreview = { onPreviewClip(result.bestClip) },
                                onSelect = { onSelectClip(result.bestClip) },
                            )

                            if (result.alternatives.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                Text("گزینه‌های دیگر:", color = RbTextMuted, fontSize = 12.sp)
                                Spacer(Modifier.height(6.dp))
                                result.alternatives.forEach { alt ->
                                    AlternativeClipRow(
                                        clip = alt,
                                        isSelected = alt == selectedClip,
                                        displayLabel = "${fmt(alt.startSec)} – ${fmt(alt.endSec)}",
                                        onPreview = { onPreviewClip(alt) },
                                        onSelect = { onSelectClip(alt) },
                                    )
                                    Spacer(Modifier.height(8.dp))
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Text("انتخاب دستی:", color = RbTextMuted, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))

                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(RbBorder.copy(alpha = 0.35f))
                        ) {
                            val total = if (result.songDuration > 0f) result.songDuration else (maxStart + windowDuration)
                            val startFraction = if (total > 0f) (manualStartSec / total).coerceIn(0f, 1f) else 0f
                            val windowFraction = if (total > 0f) (windowDuration / total).coerceIn(0f, 1f) else 0f
                            val startOffset = maxWidth * startFraction
                            val windowWidth = (maxWidth * windowFraction).coerceAtMost(maxWidth - startOffset)

                            Box(
                                modifier = Modifier
                                    .offset(x = startOffset)
                                    .width(windowWidth)
                                    .fillMaxHeight()
                                    .background(RbAccentPurple.copy(alpha = 0.25f))
                            )
                        }

                        Spacer(Modifier.height(8.dp))
                        Slider(
                            value = manualStartSec.coerceIn(0f, maxStart),
                            onValueChange = {
                                manualStartSec = it.coerceIn(0f, maxStart)
                                manualStartText = manualStartSec.toInt().toString()
                            },
                            valueRange = 0f..maxStart.coerceAtLeast(0.01f),
                        )

                        OutlinedTextField(
                            value = manualStartText,
                            onValueChange = {
                                manualStartText = it.replace(',', '.')
                                val parsed = manualStartText.toFloatOrNull()
                                if (parsed != null) {
                                    manualStartSec = parsed.coerceIn(0f, maxStart)
                                }
                            },
                            placeholder = { Text("شروع برش بر حسب ثانیه") },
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

                        Spacer(Modifier.height(8.dp))
                        val manualClip = buildManualClip(manualStartSec)
                        val manualLabel = manualStartSec.let {
                            val total = it.toInt().coerceAtLeast(0)
                            val minutes = total / 60
                            val seconds = total % 60
                            "${minutes}:${seconds.toString().padStart(2, '0')}"
                        }
                        Text(
                            text = "معادل: $manualLabel",
                            color = RbTextMuted,
                            fontSize = 12.sp,
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GhostButton(
                                text = "▶ پیش‌نمایش دستی",
                                onClick = { onPreviewClip(manualClip) },
                                enabled = true,
                                modifier = Modifier.weight(1f),
                            )
                            PrimaryButton(
                                text = "انتخاب دستی",
                                onClick = { onSelectClip(manualClip) },
                                enabled = true,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GhostButton(text = "🔄 تلاش مجدد", onClick = onRetry, modifier = Modifier.weight(1f))
                        }
                    } else if (!result.analysisSuccessful) {
                        Text(
                            "تشخیص قابل‌اعتماد وکال انجام نشد؛ یک بخش شش‌ثانیه‌ای را دستی انتخاب کنید.",
                            color = RbTextMuted,
                            fontSize = 12.sp,
                        )
                    } else {
                        Text(
                            text = "✅ بهترین بخش انتخاب شد. در حال آماده‌سازی راند...",
                            color = RbTextMuted,
                            fontSize = 12.sp,
                        )
                    }
                }
            }

            is UiState.Error -> {
                ErrorCard(message = state.message, onRetry = onRetry)
            }

            else -> {}
        }

        Spacer(Modifier.height(16.dp))

        if (manualSelectionEnabled) {
            PrimaryButton(
                text = "شروع راند ←",
                onClick = onStartRound,
                enabled = selectedClip != null && processingState !is UiState.Loading,
            )
        }

        Spacer(Modifier.height(24.dp))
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

        Spacer(Modifier.height(32.dp))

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
                            team.players.joinToString(" · ") { it.name },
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
