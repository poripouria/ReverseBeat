// ─────────────────────────────────────────────────────────────────────────────
// ui/screens/LobbyScreens.kt
// Player registration, avatar/color editing, team assignment, and Lobby screens
// ─────────────────────────────────────────────────────────────────────────────
package com.reversebeat.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reversebeat.domain.model.GameRules
import com.reversebeat.domain.model.GameSession
import com.reversebeat.domain.model.GameSetupRules
import com.reversebeat.domain.model.JudgeSelectionMode
import com.reversebeat.domain.model.Player
import com.reversebeat.domain.model.PlayerAvatar
import com.reversebeat.domain.model.PlayerColor
import com.reversebeat.domain.model.Team
import com.reversebeat.domain.model.TeamAssignmentMode
import com.reversebeat.ui.components.GhostButton
import com.reversebeat.ui.components.GlassCard
import com.reversebeat.ui.components.PersistentBottomBar
import com.reversebeat.ui.components.PlayerAvatar as PlayerAvatarView
import com.reversebeat.ui.components.PlayerIdentityLabel
import com.reversebeat.ui.components.PlayerRow
import com.reversebeat.ui.components.PrimaryButton
import com.reversebeat.ui.components.ScreenHeader
import com.reversebeat.ui.theme.PlayerColors
import com.reversebeat.ui.theme.RbAccentCyan
import com.reversebeat.ui.theme.RbAccentPurple
import com.reversebeat.ui.theme.RbBackground
import com.reversebeat.ui.theme.RbBorder
import com.reversebeat.ui.theme.RbCard
import com.reversebeat.ui.theme.RbGold
import com.reversebeat.ui.theme.RbGreen
import com.reversebeat.ui.theme.RbRadius
import com.reversebeat.ui.theme.RbRed
import com.reversebeat.ui.theme.RbSpacing
import com.reversebeat.ui.theme.RbTextMuted
import com.reversebeat.ui.theme.RbTextPrimary
import com.reversebeat.ui.theme.TeamColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerRegistrationScreen(
    players: List<Player>,
    judgeId: String?,
    teams: List<Team>,
    assignmentMode: TeamAssignmentMode,
    onAddPlayer: (String) -> Boolean,
    onRemovePlayer: (String) -> Unit,
    onRenamePlayer: (String, String) -> Boolean,
    onSetAvatar: (String, PlayerAvatar) -> Unit,
    onSetColor: (String, PlayerColor) -> Unit,
    onSetJudge: (String) -> Unit,
    onAutoAssign: () -> Boolean,
    onManualAssignment: () -> Unit,
    onAssignPlayer: (String, Int?) -> Unit,
    onRenameTeam: (Int, String) -> Unit,
    onNext: () -> Unit,
) {
    var newPlayerName by remember { mutableStateOf("") }
    var addError by remember { mutableStateOf(false) }
    var editingPlayer by remember { mutableStateOf<Player?>(null) }
    var editingName by remember { mutableStateOf("") }
    var editError by remember { mutableStateOf(false) }
    var assignmentError by remember { mutableStateOf(false) }
    val oddRoster = players.size % 2 == 1
    val focusManager = LocalFocusManager.current
    val isCompositionValid = remember(players, teams, judgeId) {
        GameSetupRules.validateLobby(players, teams, judgeId).isEmpty()
    }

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
            ScreenHeader(
                title = "👥 بازیکنان و تیم‌ها",
                subtitle = "${players.size} نفر · هویت بازیکن‌ها و ترکیب تیم را مشخص کنید",
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (players.size >= 4) "✓ حداقل ۴ بازیکن تأمین است."
                else "برای شروع بازی حداقل ۴ بازیکن لازم است؛ ${4 - players.size} نفر دیگر اضافه کنید.",
                color = if (players.size >= 4) RbGreen else RbGold,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(16.dp))

            // ── Players List Section ──────────────────────────────────────────
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("فهرست بازیکنان (${players.size})", color = RbTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("ویرایش با ⋮", color = RbTextMuted, fontSize = 11.sp)
                }
                Spacer(Modifier.height(10.dp))

                players.forEach { player ->
                    val isJudge = player.id == judgeId
                    PlayerRow(
                        player = player,
                        isJudge = isJudge,
                        onEdit = {
                            editingPlayer = player
                            editingName = player.name
                            editError = false
                        },
                        onRemove = { onRemovePlayer(player.id) },
                        onSetJudge = {
                            onSetJudge(player.id)
                            if (assignmentMode == TeamAssignmentMode.Random) {
                                assignmentError = !onAutoAssign()
                            }
                        },
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }

                Spacer(Modifier.height(12.dp))

                // ── Add New Player Row ─────────────────────────────────────────
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = newPlayerName,
                        onValueChange = { newPlayerName = it; addError = false },
                        label = { Text("نام بازیکن جدید") },
                        isError = addError,
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        colors = registrationFieldColors(),
                        shape = RoundedCornerShape(RbRadius.md),
                    )
                    OutlinedButton(
                        onClick = {
                            if (onAddPlayer(newPlayerName)) {
                                newPlayerName = ""
                                addError = false
                            } else {
                                addError = true
                            }
                        },
                        modifier = Modifier.size(54.dp),
                        shape = RoundedCornerShape(RbRadius.md),
                    ) {
                        Text("+", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (addError) {
                    Spacer(Modifier.height(4.dp))
                    Text("لطفاً یک نام وارد کنید.", color = RbRed, fontSize = 12.sp)
                }
            }

            Spacer(Modifier.height(16.dp))

            // ── Team Formation Section ────────────────────────────────────────
            ScreenHeader(title = "🤝 تشکیل تیم‌ها", subtitle = "هر تیم دقیقاً دو بازیکن دارد")
            Spacer(Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton(
                    text = "🎲 تقسیم تصادفی",
                    onClick = { assignmentError = !onAutoAssign() },
                    modifier = Modifier.weight(1f),
                )
                GhostButton(
                    text = "✋ انتخاب دستی",
                    onClick = { onManualAssignment(); assignmentError = false },
                    modifier = Modifier.weight(1f),
                )
            }
            if (assignmentError) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "تقسیم ممکن نیست: حداقل ۴ بازیکن لازم است؛ در تعداد فرد داور انتخاب کنید.",
                    color = RbRed,
                    fontSize = 12.sp,
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = if (assignmentMode == TeamAssignmentMode.Random) {
                    "روش فعلی: تصادفی · هر زمان می‌توانید دوباره قرعه‌کشی کنید."
                } else {
                    "روش فعلی: دستی · بازیکن را از منوی تیم کنار نامش انتخاب کنید."
                },
                color = RbTextMuted,
                fontSize = 12.sp,
            )

            if (oddRoster) {
                Spacer(Modifier.height(8.dp))
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = RbGold.copy(alpha = 0.5f),
                ) {
                    Text(
                        text = if (judgeId == null) {
                            "⚠️ تعداد نفرات فرد است؛ یک داور مستقل از منوی بازیکنان انتخاب کنید."
                        } else {
                            "👑 داور مستقل: ${players.firstOrNull { it.id == judgeId }?.name ?: "نامشخص"}"
                        },
                        color = RbGold,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            if (assignmentMode == TeamAssignmentMode.Manual) {
                Spacer(Modifier.height(10.dp))
                players.filterNot { it.id == judgeId }.forEach { player ->
                    PlayerTeamAssignment(
                        player = player,
                        teams = teams,
                        onAssign = { teamId -> onAssignPlayer(player.id, teamId) },
                        enabled = true,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // ── Team Cards ───────────────────────────────────────────────────
            teams.forEachIndexed { index, team ->
                val teamColor = TeamColors[team.color] ?: RbAccentPurple
                val members = team.playerIds.mapNotNull { id -> players.firstOrNull { it.id == id } }
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = teamColor.copy(alpha = 0.55f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "نوبت ${index + 1} · ${team.displayName}",
                            color = teamColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        if (members.size != 2) {
                            Text("${members.size} از ۲ عضو", color = RbRed, fontSize = 12.sp)
                        } else {
                            Text("✓ کامل", color = RbGreen, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = team.name,
                        onValueChange = { onRenameTeam(team.id, it) },
                        label = { Text("نام تیم") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        colors = registrationFieldColors(),
                        shape = RoundedCornerShape(RbRadius.md),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        members.forEach { PlayerIdentityLabel(it) }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            Spacer(Modifier.height(16.dp))
        }

        // ── Sticky Persistent Bottom Action Bar ─────────────────────────────────
        PersistentBottomBar(
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            PrimaryButton(
                text = "بررسی ترکیب در لابی ←",
                onClick = onNext,
                enabled = isCompositionValid,
            )
        }
    }

    // ── Player Edit Dialog ────────────────────────────────────────────────────
    editingPlayer?.let { player ->
        val activePlayer = players.firstOrNull { it.id == player.id } ?: player
        val dialogFocusManager = LocalFocusManager.current
        AlertDialog(
            onDismissRequest = { editingPlayer = null },
            title = { Text("ویرایش بازیکن ${activePlayer.name}", color = RbTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.pointerInput(Unit) {
                        detectTapGestures(onTap = { dialogFocusManager.clearFocus() })
                    },
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = editingName,
                        onValueChange = { editingName = it; editError = false },
                        label = { Text("نام نمایشی") },
                        isError = editError,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        colors = registrationFieldColors(),
                    )
                    if (editError) {
                        Text("نام نباید خالی باشد.", color = RbRed, fontSize = 12.sp)
                    }

                    Text("انتخاب آواتار", color = RbTextMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PlayerAvatar.values().forEach { avatar ->
                            val selected = activePlayer.avatar == avatar
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) RbAccentPurple.copy(alpha = 0.3f) else RbCard)
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) RbAccentPurple else RbBorder,
                                        shape = CircleShape,
                                    )
                                    .clickable { onSetAvatar(activePlayer.id, avatar) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(2.dp)
                                            .clip(CircleShape)
                                            .border(1.dp, RbAccentCyan, CircleShape)
                                    )
                                }
                                Text(avatar.glyph, fontSize = 22.sp)
                            }
                        }
                    }

                    Text("رنگ اختصاصی", color = RbTextMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PlayerColor.values().forEach { color ->
                            val selected = activePlayer.color == color
                            val swatch = PlayerColors[color] ?: RbAccentPurple
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) RbAccentCyan.copy(alpha = 0.2f) else Color.Transparent)
                                    .border(
                                        width = if (selected) 2.5.dp else 0.dp,
                                        color = if (selected) RbAccentCyan else Color.Transparent,
                                        shape = CircleShape,
                                    )
                                    .padding(4.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(1.dp, RbBorder, CircleShape)
                                    .clickable { onSetColor(activePlayer.id, color) },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (onRenamePlayer(activePlayer.id, editingName)) {
                            editingPlayer = null
                        } else {
                            editError = true
                        }
                    },
                    enabled = editingName.isNotBlank(),
                ) {
                    Text("ذخیره تغییرات", color = RbAccentPurple, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingPlayer = null }) {
                    Text("انصراف", color = RbTextMuted)
                }
            },
        )
    }
}

@Composable
private fun PlayerTeamAssignment(
    player: Player,
    teams: List<Team>,
    onAssign: (Int?) -> Unit,
    enabled: Boolean,
) {
    var expanded by remember(player.id) { mutableStateOf(false) }
    val currentTeam = teams.firstOrNull { player.id in it.playerIds }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PlayerAvatarView(player, size = 32.dp)
        Text(player.name, modifier = Modifier.weight(1f), color = RbTextPrimary, fontSize = 14.sp)
        Box {
            TextButton(
                onClick = { expanded = true },
                enabled = enabled,
            ) {
                Text(
                    text = currentTeam?.let { "تیم ${it.name}" } ?: "بدون تیم",
                    color = if (currentTeam != null) RbAccentPurple else RbTextMuted,
                    fontWeight = FontWeight.Bold,
                )
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(
                    text = { Text("بدون تیم") },
                    onClick = { onAssign(null); expanded = false },
                )
                teams.forEach { team ->
                    val memberCount = team.playerIds.size
                    DropdownMenuItem(
                        text = { Text("تیم ${team.name}") },
                        enabled = memberCount < 2 || team.id == currentTeam?.id,
                        onClick = { onAssign(team.id); expanded = false },
                    )
                }
            }
        }
    }
}

@Composable
fun LobbyScreen(
    session: GameSession,
    onBackToSetup: () -> Unit,
    onSetJudgeMode: (JudgeSelectionMode) -> Unit,
    onSetRoundsPerTeam: (Int) -> Unit,
    onStartGame: () -> Boolean,
) {
    val isOdd = session.players.size % 2 == 1
    val validationErrors = session.lobbyValidationErrors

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
            ScreenHeader(
                title = "🎉 لابی بازی",
                subtitle = "ترکیب، دورها و داوری را پیش از شروع مرور کنید",
            )
            Spacer(Modifier.height(14.dp))

            // ── Overview Card ─────────────────────────────────────────────────
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${session.players.size} بازیکن · ${session.teams.size} تیم",
                        color = RbTextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "${session.totalRoundsPerTeam} دور بازی",
                        color = RbAccentPurple,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    if (isOdd) "داور مستقل در تمام بازی ثابت می‌ماند."
                    else "در هر نوبت، یکی از بازیکنان تیم‌های دیگر داوری می‌کند.",
                    color = RbTextMuted,
                    fontSize = 13.sp,
                )
            }
            Spacer(Modifier.height(12.dp))

            // ── Teams List ────────────────────────────────────────────────────
            session.teams.forEachIndexed { index, team ->
                val members = session.playersFor(team)
                val color = TeamColors[team.color] ?: RbAccentPurple
                GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = color.copy(alpha = 0.55f)) {
                    Text(
                        "نوبت ${index + 1} · ${team.displayName}",
                        color = color,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        members.forEach { PlayerIdentityLabel(it) }
                    }
                    if (members.size != 2) {
                        Spacer(Modifier.height(4.dp))
                        Text("ترکیب ناقص · ${members.size} از ۲ بازیکن", color = RbRed, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            // ── Judge Configuration ───────────────────────────────────────────
            if (isOdd) {
                val judge = session.playerById(session.judgePlayerId ?: "")
                GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = RbGold.copy(alpha = 0.5f)) {
                    Text("👑 داور مستقل", color = RbGold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(Modifier.height(6.dp))
                    if (judge != null) {
                        PlayerIdentityLabel(judge)
                        Spacer(Modifier.height(4.dp))
                        Text("این نقش در تمام نوبت‌ها ثابت است و داور عضو هیچ تیمی نیست.", color = RbTextMuted, fontSize = 12.sp)
                    } else {
                        Text("هنوز انتخاب نشده است.", color = RbRed, fontSize = 12.sp)
                    }
                }
            } else {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("⚖️ روش انتخاب داور", color = RbTextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(Modifier.height(4.dp))
                    Text("داور هر نوبت از میان اعضای تیم‌های غیرفعال انتخاب می‌شود.", color = RbTextMuted, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GhostButton(
                            text = if (session.judgeSelectionMode == JudgeSelectionMode.MutualAgreement) "✓ توافق جمعی" else "توافق جمعی",
                            onClick = { onSetJudgeMode(JudgeSelectionMode.MutualAgreement) },
                            modifier = Modifier.weight(1f),
                        )
                        GhostButton(
                            text = if (session.judgeSelectionMode == JudgeSelectionMode.Random) "✓ انتخاب تصادفی" else "انتخاب تصادفی",
                            onClick = { onSetJudgeMode(JudgeSelectionMode.Random) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // ── Game Length Configuration ──────────────────────────────────────
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("⏱️ تعداد دورهای بازی", color = RbTextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    "هر دور شامل یک نوبت بازی برای تمام تیم‌ها است.",
                    color = RbTextMuted,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GameRules.roundsPerTeamOptions.forEach { rounds ->
                        val selected = session.totalRoundsPerTeam == rounds
                        GhostButton(
                            text = if (selected) "✓ $rounds دور" else "$rounds دور",
                            onClick = { onSetRoundsPerTeam(rounds) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "مجموع نوبت‌های بازی: ${session.totalRoundsPerTeam * session.teams.size} نوبت",
                    color = RbAccentPurple,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.height(12.dp))

            // ── Validation Status Card ─────────────────────────────────────────
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (session.isLobbyValid) RbGreen.copy(alpha = 0.5f) else RbRed.copy(alpha = 0.5f),
            ) {
                Text(
                    if (session.isLobbyValid) "✓ آمادهٔ شروع بازی" else "⚠️ ترکیب هنوز آماده نیست",
                    color = if (session.isLobbyValid) RbGreen else RbRed,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                )
                if (validationErrors.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    validationErrors.forEach { error ->
                        Text("• $error", color = RbTextMuted, fontSize = 12.sp)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }

        // ── Sticky Persistent Bottom Action Bar ─────────────────────────────────
        PersistentBottomBar(
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            GhostButton(
                text = "← ویرایش",
                onClick = onBackToSetup,
                modifier = Modifier.weight(1f),
            )
            PrimaryButton(
                text = "شروع بازی 🎵",
                onClick = { onStartGame() },
                enabled = session.isLobbyValid,
                modifier = Modifier.weight(2f),
            )
        }
    }
}

@Composable
private fun registrationFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = RbAccentPurple,
    unfocusedBorderColor = RbBorder,
    cursorColor = RbAccentPurple,
    focusedTextColor = RbTextPrimary,
    unfocusedTextColor = RbTextPrimary,
)
