// ─────────────────────────────────────────────────────────────────────────────
// ui/theme/RbTheme.kt
// Design tokens and color system for Reverse Beat
// ─────────────────────────────────────────────────────────────────────────────
package com.reversebeat.ui.theme

import androidx.compose.ui.graphics.Color
import com.reversebeat.domain.model.PlayerColor
import com.reversebeat.domain.model.TeamColor

// ── Color Palette ─────────────────────────────────────────────────────────────
val RbBackground     = Color(0xFF0D0D1A)
val RbCard           = Color(0xFF16162A)
val RbCardLight      = Color(0xFF1E1E32)
val RbBorder         = Color(0xFF2A2A42)

val RbAccentPurple   = Color(0xFFA855F7)
val RbAccentCyan     = Color(0xFF06B6D4)
val RbAccentAmber    = Color(0xFFF59E0B)

val RbGreen          = Color(0xFF10B981)
val RbRed            = Color(0xFFEF4444)
val RbGold           = Color(0xFFF59E0B)

val RbTextPrimary    = Color(0xFFF1F0FF)
val RbTextMuted      = Color(0xFF8B8BA7)
val RbTextHint       = Color(0xFF4A4A6A)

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
