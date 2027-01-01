// ─────────────────────────────────────────────────────────────────────────────
// ui/components/ReusableComponents.kt
// Shared Compose building blocks for Reverse Beat
// ─────────────────────────────────────────────────────────────────────────────
package com.reversebeat.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reversebeat.domain.model.ClipInfo
import com.reversebeat.domain.model.Player
import com.reversebeat.domain.model.Team
import com.reversebeat.ui.theme.RbAccentPurple
import com.reversebeat.ui.theme.RbBorder
import com.reversebeat.ui.theme.RbCard
import com.reversebeat.ui.theme.RbAccentCyan
import com.reversebeat.ui.theme.RbAccentAmber
import com.reversebeat.ui.theme.RbGreen
import com.reversebeat.ui.theme.RbGold
import com.reversebeat.ui.theme.RbRed
import com.reversebeat.ui.theme.RbTextHint
import com.reversebeat.ui.theme.RbTextMuted
import com.reversebeat.ui.theme.RbTextPrimary
import com.reversebeat.ui.theme.PlayerColors
import com.reversebeat.ui.theme.TeamColors
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(54.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
        ),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (enabled) {
                        Brush.linearGradient(listOf(RbAccentPurple, Color(0xFF7C3AED)))
                    } else {
                        Brush.linearGradient(listOf(RbBorder, RbBorder))
                    }
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                color = if (enabled) Color.White else RbTextHint,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
fun GhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(48.dp),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (enabled) RbAccentPurple.copy(alpha = 0.4f) else RbBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = RbAccentPurple.copy(alpha = if (enabled) 0.10f else 0.03f),
            contentColor = if (enabled) RbAccentPurple else RbTextHint,
        ),
    ) {
        Text(text = text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    borderColor: Color = RbBorder,
    content: @Composable ColumnScope.() -> Unit,
) {
    val baseModifier = modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(RbCard)
        .border(1.dp, borderColor, RoundedCornerShape(14.dp))
        .padding(16.dp)

    Column(
        modifier = if (onClick != null) baseModifier.clickable(onClick = onClick) else baseModifier,
        content = content,
    )
}

@Composable
fun ScreenHeader(title: String, subtitle: String) {
    Column {
        Text(title, color = RbTextPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(2.dp))
        Text(subtitle, color = RbTextMuted, fontSize = 13.sp)
    }
}

@Composable
fun TeamBadge(team: Team, roundNumber: Int? = null, totalTurns: Int? = null) {
    val color = TeamColors[team.color] ?: RbAccentPurple
    val roundLabel = when {
        roundNumber != null && totalTurns != null -> "دور $roundNumber از $totalTurns"
        roundNumber != null -> "دور $roundNumber"
        else -> "دور"
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        Text(
            text = "${team.displayName} · $roundLabel",
            color = color,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
fun TeamCard(team: Team, players: List<Player>, modifier: Modifier = Modifier) {
    val color = TeamColors[team.color] ?: RbAccentPurple
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.08f))
            .border(1.dp, color.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            .padding(12.dp),
    ) {
        Text(
            text = "⬤ ${team.displayName}",
            color = color,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(4.dp))
        players.forEach { player -> PlayerIdentityLabel(player) }
    }
}

@Composable
fun PlayerAvatar(player: Player, size: androidx.compose.ui.unit.Dp = 34.dp) {
    val color = PlayerColors[player.color] ?: RbAccentPurple
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.18f))
            .border(1.dp, color.copy(alpha = 0.65f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(player.avatar.glyph, fontSize = (size.value * 0.5f).sp)
    }
}

@Composable
fun PlayerIdentityLabel(player: Player, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerAvatar(player)
        Text(player.name, color = RbTextPrimary, fontSize = 13.sp)
    }
}

@Composable
fun PlayerChip(
    player: Player,
    isJudge: Boolean,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    onSetJudge: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(
                if (isJudge) RbGold.copy(alpha = 0.12f) else RbAccentPurple.copy(alpha = 0.10f)
            )
            .border(
                1.dp,
                if (isJudge) RbGold.copy(alpha = 0.35f) else RbBorder,
                RoundedCornerShape(20.dp),
            )
            .clickable(onClick = onEdit)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = if (isJudge) "👑" else "⬤",
            fontSize = if (isJudge) 14.sp else 10.sp,
            color = if (isJudge) RbGold else RbAccentPurple,
            modifier = Modifier.clickable(onClick = onSetJudge),
        )
        Text(player.name, color = RbTextPrimary, fontSize = 13.sp)
        Text(
            text = "✕",
            color = RbTextMuted,
            fontSize = 11.sp,
            modifier = Modifier.clickable(onClick = onRemove),
        )
    }
}

@Composable
fun InfoChip(text: String, color: Color = RbAccentPurple) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.3f), RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(text, color = color, fontSize = 12.sp)
    }
}

@Composable
fun SuccessBadge(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(RbGreen.copy(alpha = 0.12f))
            .border(1.dp, RbGreen.copy(alpha = 0.3f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(text, color = RbGreen, fontSize = 11.sp)
    }
}

@Composable
fun ErrorCard(message: String, onRetry: () -> Unit) {
    GlassCard(borderColor = RbRed.copy(alpha = 0.3f)) {
        Text("❌ خطا: $message", color = RbRed, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        GhostButton(text = "🔄 تلاش مجدد", onClick = onRetry)
    }
}

@Composable
fun AlternativeClipRow(
    clip: ClipInfo,
    isSelected: Boolean,
    displayLabel: String? = null,
    onPreview: () -> Unit,
    onSelect: () -> Unit,
) {
    val scoreParts = buildList {
        clip.singingScore?.let {
            add("وکال ${String.format(java.util.Locale.ROOT, "%.2f", it)}")
        }
        clip.qualityScore?.let {
            add("رتبه ${String.format(java.util.Locale.ROOT, "%.2f", it)}")
        }
    }
    val scoreLabel = if (scoreParts.isEmpty()) {
        "${clip.confidencePercent}%"
    } else {
        "${scoreParts.joinToString(" · ")} (غیرکالیبره)"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSelected) RbAccentPurple.copy(alpha = 0.12f) else Color.Transparent)
            .border(
                1.dp,
                if (isSelected) RbAccentPurple.copy(alpha = 0.4f) else RbBorder,
                RoundedCornerShape(8.dp),
            )
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(displayLabel ?: clip.timestampLabel, color = RbTextPrimary, fontSize = 13.sp)
            Spacer(Modifier.height(2.dp))
            Text(scoreLabel, color = RbTextMuted, fontSize = 12.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onPreview) {
                Text("پخش", fontSize = 12.sp)
            }
            OutlinedButton(onClick = onSelect) {
                Text(if (isSelected) "انتخاب‌شده" else "انتخاب", fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun LeaderboardRow(
    rank: Int,
    team: Team,
    players: List<Player>,
    score: Int,
    supportingText: String? = null,
) {
    val medal = when (rank) { 1 -> "🥇"; 2 -> "🥈"; 3 -> "🥉"; else -> "#$rank" }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(medal, fontSize = 20.sp)
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(TeamColors[team.color] ?: RbAccentPurple),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(team.displayName, color = RbTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                players.forEach { PlayerIdentityLabel(it) }
                supportingText?.let {
                    Text(it, color = RbTextMuted, fontSize = 11.sp)
                }
            }
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(RbGold.copy(alpha = 0.12f))
                .border(1.dp, RbGold.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 5.dp),
        ) {
            Text("$score", color = RbGold, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}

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
        val barCount = 28
        repeat(barCount) { index ->
            val heightFraction = if (isActive) {
                val base = if (waveformData.isNotEmpty()) waveformData.getOrElse(index) { 0.2f } else 0.2f
                val animated = (
                    sin((animProgress + index * 0.4f).toDouble()).toFloat() * 0.3f + 0.3f
                ).coerceIn(0f, 1f)
                (base * 0.5f + animated * 0.5f).coerceIn(0.05f, 1f)
            } else {
                0.08f
            }
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight(heightFraction)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (isActive) RbAccentPurple else RbBorder)
            )
        }
    }
}

@Composable
fun ConfettiOverlay() {
    val colors = listOf(RbAccentPurple, RbAccentCyan, RbGold, RbGreen, RbRed)
    val infiniteTransition = rememberInfiniteTransition(label = "confetti")
    val animProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2000, easing = LinearEasing)),
        label = "fall",
    )

    Canvas(modifier = Modifier.fillMaxWidth().height(120.dp)) {
        repeat(25) { i ->
            val x = (i * 73 % size.width.toInt()).toFloat()
            val y = ((animProgress + i * 0.04f) % 1f) * size.height
            val color = colors[i % colors.size]
            drawRoundRect(
                color = color,
                topLeft = androidx.compose.ui.geometry.Offset(x, y),
                size = androidx.compose.ui.geometry.Size(8f, 8f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f),
                alpha = (1f - ((animProgress + i * 0.04f) % 1f)).coerceIn(0f, 1f),
            )
        }
    }
}
