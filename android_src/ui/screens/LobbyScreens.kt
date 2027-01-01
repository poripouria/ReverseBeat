package com.reversebeat.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reversebeat.domain.model.GameSession
import com.reversebeat.domain.model.GameRules
import com.reversebeat.domain.model.JudgeSelectionMode
import com.reversebeat.domain.model.Player
import com.reversebeat.domain.model.PlayerAvatar
import com.reversebeat.domain.model.PlayerColor
import com.reversebeat.domain.model.Team
import com.reversebeat.domain.model.TeamAssignmentMode
import com.reversebeat.ui.components.GhostButton
import com.reversebeat.ui.components.GlassCard
import com.reversebeat.ui.components.PlayerAvatar as PlayerAvatarView
import com.reversebeat.ui.components.PlayerIdentityLabel
import com.reversebeat.ui.components.PrimaryButton
import com.reversebeat.ui.components.ScreenHeader
import com.reversebeat.ui.theme.PlayerColors
import com.reversebeat.ui.theme.RbAccentPurple
import com.reversebeat.ui.theme.RbBackground
import com.reversebeat.ui.theme.RbBorder
import com.reversebeat.ui.theme.RbCard
import com.reversebeat.ui.theme.RbGold
import com.reversebeat.ui.theme.RbGreen
import com.reversebeat.ui.theme.RbRed
import com.reversebeat.ui.theme.RbTextMuted
import com.reversebeat.ui.theme.RbTextPrimary
import com.reversebeat.ui.theme.TeamColors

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
    var editingPlayerId by remember { mutableStateOf<String?>(null) }
    var editingName by remember { mutableStateOf("") }
    var editError by remember { mutableStateOf(false) }
    var assignmentError by remember { mutableStateOf(false) }
    val oddRoster = players.size % 2 == 1

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RbBackground)
            .padding(horizontal = 20.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.height(24.dp))
        ScreenHeader(
            title = "👥 بازیکنان و تیم‌ها",
            subtitle = "${players.size} نفر · هویت بازیکن‌ها و ترکیب تیم را انتخاب کنید",
        )
        Text(
            if (players.size >= 4) "حداقل بازیکن‌ها تأمین است."
            else "برای شروع بازی حداقل ۴ بازیکن لازم است؛ ${4 - players.size} نفر دیگر اضافه کنید.",
            color = if (players.size >= 4) RbGreen else RbGold,
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(16.dp))

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("بازیکنان (${players.size})", color = RbTextMuted, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            players.forEach { player ->
                val isJudge = player.id == judgeId
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PlayerAvatarView(player)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(player.name, color = RbTextPrimary, fontSize = 14.sp)
                        Text(
                            if (isJudge) "داور مستقل" else "بازیکن",
                            color = if (isJudge) RbGold else RbTextMuted,
                            fontSize = 11.sp,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    if (oddRoster && !isJudge) {
                        OutlinedButton(
                            onClick = {
                                onSetJudge(player.id)
                                assignmentError = assignmentMode == TeamAssignmentMode.Random &&
                                    !onAutoAssign()
                            },
                        ) {
                            Text("داور", fontSize = 12.sp)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            editingPlayerId = player.id
                            editingName = player.name
                            editError = false
                        },
                    ) {
                        Text("ویرایش", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { onRemovePlayer(player.id) }) {
                        Text("حذف", fontSize = 12.sp)
                    }
                }
                if (editingPlayerId == player.id) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(start = 42.dp, bottom = 8.dp),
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
                        Text("آواتار", color = RbTextMuted, fontSize = 12.sp)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            PlayerAvatar.values().forEach { avatar ->
                                val selected = player.avatar == avatar
                                Text(
                                    avatar.glyph,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) RbAccentPurple.copy(alpha = 0.2f) else RbCard)
                                        .border(
                                            1.dp,
                                            if (selected) RbAccentPurple else RbBorder,
                                            RoundedCornerShape(10.dp),
                                        )
                                        .clickable { onSetAvatar(player.id, avatar) }
                                        .padding(8.dp),
                                    fontSize = 20.sp,
                                )
                            }
                        }
                        Text("رنگ بازیکن", color = RbTextMuted, fontSize = 12.sp)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PlayerColor.values().forEach { color ->
                                val selected = player.color == color
                                val swatch = PlayerColors[color] ?: RbAccentPurple
                                androidx.compose.foundation.layout.Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                        .border(
                                            if (selected) 3.dp else 1.dp,
                                            if (selected) RbTextPrimary else RbBorder,
                                            CircleShape,
                                        )
                                        .clickable { onSetColor(player.id, color) },
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GhostButton(
                                "انصراف",
                                onClick = { editingPlayerId = null },
                                modifier = Modifier.weight(1f),
                            )
                            PrimaryButton(
                                "ذخیره",
                                onClick = {
                                    if (onRenamePlayer(player.id, editingName)) {
                                        editingPlayerId = null
                                    } else {
                                        editError = true
                                    }
                                },
                                enabled = editingName.isNotBlank(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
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
                    modifier = Modifier.size(56.dp),
                ) {
                    Text("+", fontSize = 22.sp)
                }
            }
            if (addError) {
                Text("برای افزودن بازیکن، نام وارد کنید.", color = RbRed, fontSize = 12.sp)
            }
            Text(
                "نام‌های تکراری مجازند؛ آواتار، رنگ و شناسهٔ هر نفر او را مشخص می‌کند.",
                color = RbTextMuted,
                fontSize = 12.sp,
            )
        }

        Spacer(Modifier.height(14.dp))
        ScreenHeader(title = "🤝 تشکیل تیم", subtitle = "هر تیم دقیقاً دو بازیکن دارد")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostButton(
                "🎲 تقسیم تصادفی",
                onClick = {
                    assignmentError = !onAutoAssign()
                },
                modifier = Modifier.weight(1f),
            )
            GhostButton(
                "✋ انتخاب دستی",
                onClick = { onManualAssignment(); assignmentError = false },
                modifier = Modifier.weight(1f),
            )
        }
        if (assignmentError) {
            Text(
                "تقسیم ممکن نیست: حداقل ۴ بازیکن لازم است؛ در تعداد فرد داور انتخاب کنید و رنگ اعضای هر تیم را متفاوت نگه دارید.",
                color = RbRed,
                fontSize = 12.sp,
            )
        }
        Text(
            if (assignmentMode == TeamAssignmentMode.Random) {
                "روش فعلی: تصادفی · هر زمان می‌توانید دوباره قرعه‌کشی کنید."
            } else {
                "روش فعلی: دستی · بازیکن را از فهرست تیم کنار نامش جابه‌جا کنید."
            },
            color = RbTextMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(vertical = 8.dp),
        )

        if (oddRoster) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (judgeId == null) {
                        "تعداد نفرات فرد است؛ یک داور مستقل انتخاب کنید."
                    } else {
                        "داور مستقل: ${players.firstOrNull { it.id == judgeId }?.name ?: "نامشخص"}"
                    },
                    color = RbGold,
                    fontSize = 13.sp,
                )
            }
            Spacer(Modifier.height(8.dp))
        }

        players.filterNot { it.id == judgeId }.forEach { player ->
            PlayerTeamAssignment(
                player = player,
                teams = teams,
                onAssign = { teamId -> onAssignPlayer(player.id, teamId) },
                enabled = assignmentMode == TeamAssignmentMode.Manual,
            )
        }

        teams.forEachIndexed { index, team ->
            val teamColor = TeamColors[team.color] ?: RbAccentPurple
            val members = team.playerIds.mapNotNull { id -> players.firstOrNull { it.id == id } }
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = teamColor.copy(alpha = 0.55f),
            ) {
                Text(
                    "نوبت ${index + 1} · ${team.displayName}",
                    color = teamColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                OutlinedTextField(
                    value = team.name,
                    onValueChange = { onRenameTeam(team.id, it) },
                    label = { Text("نام تیم") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = registrationFieldColors(),
                )
                members.forEach { PlayerIdentityLabel(it) }
                if (members.size != 2) {
                    Text("تیم ${members.size} از ۲ عضو دارد.", color = RbRed, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = "بررسی ترکیب در لابی ←",
            onClick = onNext,
        )
        Spacer(Modifier.height(24.dp))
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
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PlayerAvatarView(player, size = 30.dp)
        Text(player.name, modifier = Modifier.weight(1f), color = RbTextPrimary, fontSize = 13.sp)
        androidx.compose.material3.TextButton(
            onClick = { expanded = true },
            enabled = enabled,
        ) {
            Text(currentTeam?.let { "تیم ${it.name}" } ?: "بدون تیم")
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RbBackground)
            .padding(horizontal = 20.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.height(24.dp))
        ScreenHeader(
            title = "🎉 لابی بازی",
            subtitle = "ترکیب و نوبت‌ها را با هم مرور کنید",
        )
        Spacer(Modifier.height(14.dp))

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("${session.players.size} بازیکن · ${session.teams.size} تیم", color = RbTextPrimary, fontSize = 16.sp)
            Text(
                if (isOdd) "داور مستقل در تمام بازی ثابت می‌ماند."
                else "در هر نوبت، یکی از بازیکنان تیم‌های دیگر داوری می‌کند.",
                color = RbTextMuted,
                fontSize = 13.sp,
            )
        }
        Spacer(Modifier.height(12.dp))

        session.teams.forEachIndexed { index, team ->
            val members = session.playersFor(team)
            val color = TeamColors[team.color] ?: RbAccentPurple
            GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = color.copy(alpha = 0.55f)) {
                Text(
                    "نوبت ${index + 1} · ${team.displayName}",
                    color = color,
                    fontWeight = FontWeight.SemiBold,
                )
                members.forEach { PlayerIdentityLabel(it) }
                if (members.size != 2) {
                    Text("ترکیب ناقص · ${members.size} از ۲ بازیکن", color = RbRed, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        if (isOdd) {
            val judge = session.playerById(session.judgePlayerId ?: "")
            GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = RbGold.copy(alpha = 0.5f)) {
                Text("داور مستقل", color = RbGold, fontWeight = FontWeight.SemiBold)
                if (judge != null) {
                    PlayerIdentityLabel(judge)
                    Text("این نقش در تمام نوبت‌ها ثابت است و داور عضو هیچ تیمی نیست.", color = RbTextMuted, fontSize = 12.sp)
                } else {
                    Text("هنوز انتخاب نشده است.", color = RbRed, fontSize = 12.sp)
                }
            }
        } else {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("داوری نوبت‌ها", color = RbTextPrimary, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text("داور نوبت جاری از بازیکنان تیم‌های دیگر انتخاب می‌شود؛ اعضای تیم فعال حذف می‌شوند.", color = RbTextMuted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton(
                        "توافق جمعی",
                        onClick = { onSetJudgeMode(JudgeSelectionMode.MutualAgreement) },
                        modifier = Modifier.weight(1f),
                    )
                    GhostButton(
                        "انتخاب تصادفی",
                        onClick = { onSetJudgeMode(JudgeSelectionMode.Random) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    if (session.judgeSelectionMode == JudgeSelectionMode.MutualAgreement) {
                        "روش انتخاب: توافق جمعی؛ پیش از ادامهٔ هر نوبت باید یک داور واجد شرایط انتخاب شود."
                    } else {
                        "روش انتخاب: تصادفی؛ در هر نوبت قرعه‌کشی صریح انجام می‌شود و نتیجه نمایش داده خواهد شد."
                    },
                    color = RbTextMuted,
                    fontSize = 12.sp,
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("تعداد دورهای بازی", color = RbTextPrimary, fontWeight = FontWeight.SemiBold)
            Text(
                "هر دور زمانی کامل می‌شود که همهٔ تیم‌ها یک نوبت بازی کرده باشند.",
                color = RbTextMuted,
                fontSize = 12.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GameRules.roundsPerTeamOptions.forEach { rounds ->
                    GhostButton(
                        text = if (session.totalRoundsPerTeam == rounds) "✓ $rounds دور" else "$rounds دور",
                        onClick = { onSetRoundsPerTeam(rounds) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("ترتیب تیم‌ها در هر دور", color = RbTextPrimary, fontWeight = FontWeight.SemiBold)
            session.teams.forEachIndexed { index, team ->
                Text("${index + 1}. ${team.displayName}", color = RbTextMuted, fontSize = 13.sp)
            }
            Text(
                "در مجموع ${session.totalRoundsPerTeam} دور کامل و ${session.totalRoundsPerTeam * session.teams.size} نوبت بازی می‌شود.",
                color = RbTextMuted,
                fontSize = 12.sp,
            )
        }
        Spacer(Modifier.height(12.dp))

        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = if (session.isLobbyValid) RbGreen.copy(alpha = 0.45f) else RbRed.copy(alpha = 0.5f),
        ) {
            Text(
                if (session.isLobbyValid) "✓ آمادهٔ شروع" else "ترکیب هنوز آماده نیست",
                color = if (session.isLobbyValid) RbGreen else RbRed,
                fontWeight = FontWeight.SemiBold,
            )
            validationErrors.forEach { error ->
                Text("• $error", color = RbTextMuted, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        GhostButton("← ویرایش بازیکنان و تیم‌ها", onClick = onBackToSetup)
        PrimaryButton(
            "شروع بازی 🎵",
            onClick = { onStartGame() },
            enabled = session.isLobbyValid,
        )
        Spacer(Modifier.height(24.dp))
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
