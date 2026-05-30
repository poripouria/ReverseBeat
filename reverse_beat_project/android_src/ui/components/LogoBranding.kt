package com.reversebeat.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reversebeat.ui.theme.RbAccentCyan
import com.reversebeat.ui.theme.RbAccentPurple
import com.reversebeat.ui.theme.RbBackground
import com.reversebeat.ui.theme.RbTextMuted
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun LogoBranding(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        LogoIcon(modifier = Modifier.size(280.dp, 120.dp))
        
        Spacer(modifier = Modifier.height(32.dp))
        
        Text(
            text = "REVERSE",
            style = TextStyle(
                brush = Brush.linearGradient(
                    colors = listOf(RbAccentPurple, RbAccentCyan)
                ),
                fontSize = 48.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 4.sp
            )
        )
        
        Text(
            text = "B E A T",
            color = RbTextMuted,
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 8.sp
        )
    }
}

@Composable
private fun LogoIcon(modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvasWidth = size.width
            val canvasHeight = size.height
            val centerX = canvasWidth / 2
            val centerY = canvasHeight / 2
            
            val gradient = Brush.linearGradient(
                colors = listOf(RbAccentPurple, RbAccentCyan),
                start = Offset(0f, centerY),
                end = Offset(canvasWidth, centerY)
            )
            
            // Left Waveform
            val barWidth = 10f
            val spacing = 12f
            val leftWaveCenter = centerX - 80f
            val barHeights = listOf(30f, 50f, 80f, 100f, 80f, 50f, 30f)
            
            barHeights.forEachIndexed { index, height ->
                val x = leftWaveCenter - (barHeights.size / 2 - index) * (barWidth + spacing)
                drawRoundRect(
                    brush = gradient,
                    topLeft = Offset(x - barWidth / 2, centerY - height / 2),
                    size = Size(barWidth, height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2)
                )
            }
            
            // Right Waveform
            val rightWaveCenter = centerX + 80f
            barHeights.forEachIndexed { index, height ->
                val x = rightWaveCenter + (index - barHeights.size / 2) * (barWidth + spacing)
                drawRoundRect(
                    brush = gradient,
                    topLeft = Offset(x - barWidth / 2, centerY - height / 2),
                    size = Size(barWidth, height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2)
                )
            }
            
            // Center Circle with Arrow
            val circleRadius = 45f
            drawCircle(
                brush = gradient,
                radius = circleRadius,
                center = Offset(centerX, centerY),
                style = Stroke(width = 6f, cap = StrokeCap.Round)
            )
            
            // Arrowhead on the circle
            val arrowAngle = -PI.toFloat() / 2 - 0.5f // Positioned at the top-left-ish
            val arrowX = centerX + circleRadius * cos(arrowAngle)
            val arrowY = centerY + circleRadius * sin(arrowAngle)
            
            val arrowPath = Path().apply {
                moveTo(arrowX, arrowY)
                lineTo(arrowX - 15f, arrowY + 5f)
                lineTo(arrowX - 5f, arrowY + 15f)
                close()
            }
            drawPath(path = arrowPath, brush = gradient)
            
            // Thin inner circle
            drawCircle(
                color = RbAccentCyan.copy(alpha = 0.3f),
                radius = circleRadius + 15f,
                center = Offset(centerX, centerY),
                style = Stroke(width = 1f)
            )

            // Central Dot
            drawCircle(
                brush = gradient,
                radius = 8f,
                center = Offset(centerX, centerY)
            )
        }
    }
}

@Composable
fun LogoBrandingScreen(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(RbBackground),
        contentAlignment = Alignment.Center
    ) {
        // Decorative Orbs (reusing pattern from HomeScreen)
        Box(
            modifier = Modifier
                .size(300.dp)
                .offset(x = (-100).dp, y = (-100).dp)
                .blur(100.dp)
                .clip(CircleShape)
                .background(RbAccentPurple.copy(alpha = 0.15f))
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(350.dp)
                .offset(x = 100.dp, y = 100.dp)
                .blur(120.dp)
                .clip(CircleShape)
                .background(RbAccentCyan.copy(alpha = 0.12f))
        )
        
        LogoBranding()
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0D0D1A)
@Composable
private fun LogoBrandingPreview() {
    LogoBrandingScreen()
}
