// ─────────────────────────────────────────────────────────────────────────────
// ui/components/ReusableComponents.kt
// Shared Compose building blocks & UI components for Reverse Beat
// ─────────────────────────────────────────────────────────────────────────────
package com.reversebeat.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reversebeat.domain.model.ClipInfo
import com.reversebeat.domain.model.Player
import com.reversebeat.domain.model.Team
import com.reversebeat.ui.theme.PlayerColors
import com.reversebeat.ui.theme.RbAccentCyan
import com.reversebeat.ui.theme.RbAccentPurple
import com.reversebeat.ui.theme.RbBackground
import com.reversebeat.ui.theme.RbBorder
import com.reversebeat.ui.theme.RbCard
import com.reversebeat.ui.theme.RbCardElevated
import com.reversebeat.ui.theme.RbGold
import com.reversebeat.ui.theme.RbGreen
import com.reversebeat.ui.theme.RbPrimaryGradient
import com.reversebeat.ui.theme.RbRadius
import com.reversebeat.ui.theme.RbRed
import com.reversebeat.ui.theme.RbSpacing
import com.reversebeat.ui.theme.RbTextHint
import com.reversebeat.ui.theme.RbTextMuted
import com.reversebeat.ui.theme.RbTextPrimary
import com.reversebeat.ui.theme.TeamColors
import kotlin.math.PI
import kotlin.math.sin

// ── Primary Action Button ──────────────────────────────────────────────────────
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: String? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp),
        shape = RoundedCornerShape(RbRadius.lg),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
        ),
        contentPadding = PaddingValues(0.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(RbRadius.lg))
                .background(
                    if (enabled) {
                        RbPrimaryGradient
                    } else {
                        Brush.linearGradient(listOf(RbBorder, RbBorder))
                    }
                ),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) {
                    Text(text = icon, fontSize = 18.sp)
                }
                Text(
                    text = text,
                    color = if (enabled) Color.White else RbTextHint,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

// ── Ghost / Secondary Button ───────────────────────────────────────────────────
@Composable
fun GhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: String? = null,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = RoundedCornerShape(RbRadius.md),
        border = BorderStroke(1.dp, if (enabled) RbAccentPurple.copy(alpha = 0.4f) else RbBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = RbAccentPurple.copy(alpha = if (enabled) 0.10f else 0.03f),
            contentColor = if (enabled) RbAccentPurple else RbTextHint,
        ),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Text(text = icon, fontSize = 16.sp)
            }
            Text(text = text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

// ── Persistent Bottom Action Bar Container ────────────────────────────────────
@Composable
fun PersistentBottomBar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding(),
        color = RbBackground.copy(alpha = 0.95f),
        tonalElevation = 8.dp,
        shadowElevation = 12.dp,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(RbBorder.copy(alpha = 0.6f), Color.Transparent)
                    ),
                    shape = RectangleShapeBorder
                )
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

private val RectangleShapeBorder = RoundedCornerShape(0.dp)

// ── Glassmorphism Card ────────────────────────────────────────────────────────
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    borderColor: Color = RbBorder,
    elevated: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val backgroundColor = if (elevated) RbCardElevated else RbCard
    val shape = RoundedCornerShape(RbRadius.lg)
    val baseModifier = modifier
        .fillMaxWidth()
        .clip(shape)
        .background(backgroundColor)
        .border(1.dp, borderColor, shape)
        .padding(RbSpacing.lg)

    Column(
        modifier = if (onClick != null) baseModifier.clickable(onClick = onClick) else baseModifier,
        content = content,
    )
}

// ── Screen Header ─────────────────────────────────────────────────────────────
@Composable
fun ScreenHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = title,
            color = RbTextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = subtitle,
            color = RbTextMuted,
            fontSize = 13.sp,
            lineHeight = 18.sp,
        )
    }
}

// ── Step Progress Indicator ──────────────────────────────────────────────────
@Composable
fun StepProgressIndicator(
    currentStep: Int,
    totalSteps: Int,
    stepTitles: List<String>,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        stepTitles.forEachIndexed { index, title ->
            val isPassed = index + 1 < currentStep
            val isCurrent = index + 1 == currentStep
            val stepColor = when {
                isPassed -> RbGreen
                isCurrent -> RbAccentPurple
                else -> RbBorder
            }

            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(
                            if (isCurrent || isPassed) stepColor.copy(alpha = 0.2f) else RbCard
                        )
                        .border(1.dp, stepColor, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isPassed) "✓" else "${index + 1}",
                        color = if (isCurrent || isPassed) stepColor else RbTextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = title,
                    color = if (isCurrent) RbTextPrimary else RbTextMuted,
                    fontSize = 11.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}

// ── Team Badge ────────────────────────────────────────────────────────────────
@Composable
fun TeamBadge(team: Team, roundNumber: Int? = null, totalTurns: Int? = null) {
    val color = TeamColors[team.color] ?: RbAccentPurple
    val roundLabel = when {
        roundNumber != null && totalTurns != null -> "دور $roundNumber از $totalTurns"
        roundNumber != null -> "دور $roundNumber"
        else -> "دور"
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(RbRadius.sm))
            .background(color.copy(alpha = 0.15f))
            .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(RbRadius.sm))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = "${team.displayName} · $roundLabel",
            color = color,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

// ── Team Card ─────────────────────────────────────────────────────────────────
@Composable
fun TeamCard(team: Team, players: List<Player>, modifier: Modifier = Modifier) {
    val color = TeamColors[team.color] ?: RbAccentPurple
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(RbRadius.md))
            .background(color.copy(alpha = 0.08f))
            .border(1.dp, color.copy(alpha = 0.3f), RoundedCornerShape(RbRadius.md))
            .padding(RbSpacing.md),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = team.displayName,
                color = color,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(8.dp))
        players.forEach { player ->
            PlayerIdentityLabel(player, modifier = Modifier.padding(vertical = 2.dp))
        }
    }
}

// ── Player Avatar ─────────────────────────────────────────────────────────────
@Composable
fun PlayerAvatar(player: Player, size: Dp = 36.dp) {
    val color = PlayerColors[player.color] ?: RbAccentPurple
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.20f))
            .border(1.5.dp, color, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(player.avatar.glyph, fontSize = (size.value * 0.5f).sp)
    }
}

// ── Player Identity Label ─────────────────────────────────────────────────────
@Composable
fun PlayerIdentityLabel(player: Player, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerAvatar(player)
        Text(
            text = player.name,
            color = RbTextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

// ── Compact Player Row with Contextual Menu ──────────────────────────────────
@Composable
fun PlayerRow(
    player: Player,
    isJudge: Boolean,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    onSetJudge: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(RbRadius.md))
            .background(
                if (isJudge) RbGold.copy(alpha = 0.10f) else RbCard
            )
            .border(
                1.dp,
                if (isJudge) RbGold.copy(alpha = 0.40f) else RbBorder,
                RoundedCornerShape(RbRadius.md),
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PlayerAvatar(player, size = 36.dp)

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = player.name,
                    color = RbTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (isJudge) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(RbGold.copy(alpha = 0.2f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text("👑 داور مستقل", color = RbGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "گزینه‌های بازیکن ${player.name}",
                    tint = RbTextMuted,
                )
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text("✏️ ویرایش نام، آواتار و رنگ") },
                    onClick = {
                        menuExpanded = false
                        onEdit()
                    },
                )
                if (!isJudge) {
                    DropdownMenuItem(
                        text = { Text("👑 انتخاب به عنوان داور مستقل") },
                        onClick = {
                            menuExpanded = false
                            onSetJudge()
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text("❌ حذف بازیکن", color = RbRed) },
                    onClick = {
                        menuExpanded = false
                        onRemove()
                    },
                )
            }
        }
    }
}

// ── Legacy PlayerChip (maintained for backwards compatibility) ────────────────
@Composable
fun PlayerChip(
    player: Player,
    isJudge: Boolean,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    onSetJudge: () -> Unit,
) {
    PlayerRow(
        player = player,
        isJudge = isJudge,
        onEdit = onEdit,
        onRemove = onRemove,
        onSetJudge = onSetJudge,
    )
}

// ── Chips & Badges ────────────────────────────────────────────────────────────
@Composable
fun InfoChip(text: String, color: Color = RbAccentPurple) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(RbRadius.sm))
            .background(color.copy(alpha = 0.15f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(RbRadius.sm))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun SuccessBadge(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(RbRadius.sm))
            .background(RbGreen.copy(alpha = 0.15f))
            .border(1.dp, RbGreen.copy(alpha = 0.35f), RoundedCornerShape(RbRadius.sm))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(text, color = RbGreen, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun ErrorCard(message: String, onRetry: () -> Unit) {
    GlassCard(borderColor = RbRed.copy(alpha = 0.4f)) {
        Text("❌ خطا: $message", color = RbRed, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(10.dp))
        GhostButton(text = "🔄 تلاش مجدد", onClick = onRetry)
    }
}

// ── Alternative Clip Row ──────────────────────────────────────────────────────
@Composable
fun AlternativeClipRow(
    clip: ClipInfo,
    isSelected: Boolean,
    displayLabel: String? = null,
    onPreview: () -> Unit,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(RbRadius.md))
            .background(if (isSelected) RbAccentPurple.copy(alpha = 0.15f) else RbCard)
            .border(
                1.dp,
                if (isSelected) RbAccentPurple else RbBorder,
                RoundedCornerShape(RbRadius.md),
            )
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayLabel ?: clip.timestampLabel,
                color = RbTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "مدت: ${clip.durationSec.toInt()}s · شانس: ${clip.confidencePercent}%",
                color = RbTextMuted,
                fontSize = 12.sp,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onPreview) {
                Text("▶ پخش", fontSize = 12.sp)
            }
            OutlinedButton(onClick = onSelect) {
                Text(if (isSelected) "✓ انتخاب" else "انتخاب", fontSize = 12.sp)
            }
        }
    }
}

// ── Leaderboard Row ───────────────────────────────────────────────────────────
@Composable
fun LeaderboardRow(
    rank: Int,
    team: Team,
    players: List<Player>,
    score: Int,
    supportingText: String? = null,
) {
    val medal = when (rank) { 1 -> "🥇"; 2 -> "🥈"; 3 -> "🥉"; else -> "#$rank" }
    val teamColor = TeamColors[team.color] ?: RbAccentPurple

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(RbRadius.md))
            .background(
                if (rank == 1) RbGold.copy(alpha = 0.08f) else Color.Transparent
            )
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = medal,
                fontSize = if (rank <= 3) 24.sp else 16.sp,
                fontWeight = FontWeight.Bold,
                color = if (rank > 3) RbTextMuted else Color.Unspecified
            )
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(teamColor),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = team.displayName,
                    color = RbTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    players.forEach { PlayerIdentityLabel(it) }
                }
                supportingText?.let {
                    Spacer(Modifier.height(2.dp))
                    Text(it, color = RbTextMuted, fontSize = 11.sp)
                }
            }
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(RbRadius.sm))
                .background(RbGold.copy(alpha = 0.15f))
                .border(1.dp, RbGold.copy(alpha = 0.4f), RoundedCornerShape(RbRadius.sm))
                .padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Text("$score امتیاز", color = RbGold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// ── Waveform Visualizer ───────────────────────────────────────────────────────
@Composable
fun WaveformVisualizer(
    waveformData: List<Float>,
    isActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "wave")
    val animProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2 * PI.toFloat(),
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing)),
        label = "waveAnim",
    )

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val barCount = 32
        repeat(barCount) { index ->
            val heightFraction = if (isActive) {
                val base = if (waveformData.isNotEmpty()) waveformData.getOrElse(index) { 0.2f } else 0.2f
                val animated = (
                    sin((animProgress + index * 0.4f).toDouble()).toFloat() * 0.35f + 0.35f
                ).coerceIn(0f, 1f)
                (base * 0.5f + animated * 0.5f).coerceIn(0.08f, 1f)
            } else {
                0.08f
            }
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight(heightFraction)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        if (isActive) {
                            Brush.verticalGradient(listOf(RbAccentPurple, RbAccentCyan))
                        } else {
                            Brush.verticalGradient(listOf(RbBorder, RbBorder))
                        }
                    )
            )
        }
    }
}

// ── Confetti Overlay ──────────────────────────────────────────────────────────
@Composable
fun ConfettiOverlay() {
    val colors = listOf(RbAccentPurple, RbAccentCyan, RbGold, RbGreen, RbRed)
    val infiniteTransition = rememberInfiniteTransition(label = "confetti")
    val animProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing)),
        label = "fall",
    )

    Canvas(modifier = Modifier.fillMaxWidth().height(140.dp)) {
        repeat(30) { i ->
            val x = (i * 73 % size.width.toInt()).toFloat()
            val y = ((animProgress + i * 0.035f) % 1f) * size.height
            val color = colors[i % colors.size]
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(8f, 8f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f),
                alpha = (1f - ((animProgress + i * 0.035f) % 1f)).coerceIn(0f, 1f),
            )
        }
    }
}
