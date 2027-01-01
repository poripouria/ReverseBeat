// ─────────────────────────────────────────────────────────────────────────────
// ui/theme/RbTheme.kt
// Design tokens, spacing system, typography scale, and color palette for Reverse Beat
// ─────────────────────────────────────────────────────────────────────────────
package com.reversebeat.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.reversebeat.domain.model.PlayerColor
import com.reversebeat.domain.model.TeamColor

// ── Base Spacing System (4dp grid) ──────────────────────────────────────────
object RbSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val xxxl = 48.dp
}

// ── Corner Radii Tokens ───────────────────────────────────────────────────────
object RbRadius {
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val full = 999.dp
}

// ── Touch Targets & Heights ───────────────────────────────────────────────────
object RbDimensions {
    val minTouchTarget = 48.dp
    val primaryButtonHeight = 54.dp
    val ghostButtonHeight = 48.dp
    val avatarSizeSm = 32.dp
    val avatarSizeMd = 40.dp
    val avatarSizeLg = 56.dp
}

// ── Color Palette ─────────────────────────────────────────────────────────────
val RbBackground     = Color(0xFF0B0B18)
val RbCard           = Color(0xFF151528)
val RbCardElevated   = Color(0xFF1E1E38)
val RbCardLight      = Color(0xFF262645)
val RbBorder         = Color(0xFF2E2E4A)
val RbBorderSubtle   = Color(0xFF22223B)

val RbAccentPurple   = Color(0xFFA855F7)
val RbAccentCyan     = Color(0xFF06B6D4)
val RbAccentAmber    = Color(0xFFF59E0B)

val RbGreen          = Color(0xFF10B981)
val RbRed            = Color(0xFFEF4444)
val RbGold           = Color(0xFFF59E0B)

val RbTextPrimary    = Color(0xFFF8FAFC)
val RbTextSecondary  = Color(0xFFCBD5E1)
val RbTextMuted      = Color(0xFF94A3B8)
val RbTextHint       = Color(0xFF64748B)

// ── Gradients ─────────────────────────────────────────────────────────────────
val RbPrimaryGradient = Brush.linearGradient(
    colors = listOf(Color(0xFFA855F7), Color(0xFF7C3AED))
)

val RbAccentGradient = Brush.linearGradient(
    colors = listOf(Color(0xFFA855F7), Color(0xFF06B6D4))
)

val RbGoldGradient = Brush.linearGradient(
    colors = listOf(Color(0xFFF59E0B), Color(0xFFD97706))
)

val RbDisabledGradient = Brush.linearGradient(
    colors = listOf(Color(0xFF2E2E4A), Color(0xFF2E2E4A))
)

// ── Player & Team Color Maps ──────────────────────────────────────────────────
val PlayerColors = mapOf(
    PlayerColor.Purple to RbAccentPurple,
    PlayerColor.Cyan to RbAccentCyan,
    PlayerColor.Amber to RbAccentAmber,
    PlayerColor.Green to RbGreen,
    PlayerColor.Pink to Color(0xFFEC4899),
    PlayerColor.Blue to Color(0xFF3B82F6),
    PlayerColor.Red to RbRed,
    PlayerColor.Teal to Color(0xFF14B8A6),
)

val TeamColors = mapOf(
    TeamColor.Purple to RbAccentPurple,
    TeamColor.Cyan to RbAccentCyan,
    TeamColor.Amber to RbAccentAmber,
    TeamColor.Green to RbGreen,
    TeamColor.Pink to Color(0xFFEC4899),
    TeamColor.Blue to Color(0xFF3B82F6),
    TeamColor.Red to RbRed,
    TeamColor.Teal to Color(0xFF14B8A6),
)

private val DarkColorScheme = darkColorScheme(
    primary = RbAccentPurple,
    secondary = RbAccentCyan,
    tertiary = RbAccentAmber,
    background = RbBackground,
    surface = RbCard,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = RbTextPrimary,
    onSurface = RbTextPrimary,
    outline = RbBorder,
)

@Composable
fun RbTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        content = content
    )
}
