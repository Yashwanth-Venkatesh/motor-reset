package com.test.motorReset.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.test.motorReset.data.ResetData
import com.test.motorReset.ui.theme.LocalDarkTheme
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StatusCard(resetData: ResetData?, modifier: Modifier = Modifier) {
    val isReset = resetData != null
    val isDark = LocalDarkTheme.current

    // Two-tone gradient: both colors animate independently
    val topColor by animateColorAsState(
        targetValue = when {
            isReset && isDark -> Color(0xFF34D399) // emerald-400
            isReset           -> Color(0xFF22C55E) // green-500
            isDark            -> Color(0xFFF87171) // red-400 — brighter in dark for visibility
            else              -> Color(0xFFEF4444) // red-500
        },
        animationSpec = tween(700),
        label = "topColor"
    )
    val bottomColor by animateColorAsState(
        targetValue = when {
            isReset && isDark -> Color(0xFF059669) // emerald-600
            isReset           -> Color(0xFF15803D) // green-700
            isDark            -> Color(0xFFDC2626) // red-600
            else              -> Color(0xFFB91C1C) // red-700
        },
        animationSpec = tween(700),
        label = "bottomColor"
    )

    // Shadow tint matches the card color for a "glow" effect
    val shadowTint = if (isReset) Color(0xFF22C55E) else Color(0xFFEF4444)

    // Icon bounces whenever the reset state changes
    val iconScale = remember { Animatable(1f) }
    LaunchedEffect(isReset) {
        iconScale.snapTo(0.72f)
        iconScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            )
        )
    }

    // Ticker: updates relative time every minute while reset is shown
    var currentTime by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(resetData) {
        if (resetData != null) {
            while (true) {
                delay(60_000)
                currentTime = System.currentTimeMillis()
            }
        }
    }

    // Subtle breathing glow on the not-reset icon to draw attention
    val pulseAlpha by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0.85f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 12.dp,
                shape = RoundedCornerShape(28.dp),
                spotColor = shadowTint.copy(alpha = 0.45f),
                ambientColor = shadowTint.copy(alpha = 0.15f)
            )
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(listOf(topColor, bottomColor)))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
                .padding(horizontal = 32.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = if (isReset) Icons.Filled.CheckCircle else Icons.Filled.Cancel,
                contentDescription = if (isReset) "Reset" else "Not reset",
                tint = Color.White.copy(alpha = if (isReset) 0.95f else pulseAlpha),
                modifier = Modifier
                    .size(64.dp)
                    .scale(iconScale.value)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = if (isReset) "Motor Reset Today" else "Not Reset Yet",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center
            )

            if (resetData != null) {
                Spacer(modifier = Modifier.height(20.dp))

                HorizontalDivider(
                    modifier = Modifier.fillMaxWidth(0.45f),
                    thickness = 1.dp,
                    color = Color.White.copy(alpha = 0.25f)
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.82f),
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = resetData.resetBy,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.95f)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccessTime,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = buildTimeLabel(resetData.resetAt, currentTime),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Tap the button below to log a reset",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.62f),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

private fun buildTimeLabel(timestamp: Long, now: Long): String {
    val absolute = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(timestamp))
    val diff = now - timestamp
    val relative = when {
        diff < 60_000L       -> "just now"
        diff < 3_600_000L    -> "${diff / 60_000L}m ago"
        diff < 86_400_000L   -> {
            val h = diff / 3_600_000L
            if (h == 1L) "1 hr ago" else "${h}h ago"
        }
        else -> null
    }
    return if (relative != null) "$absolute  ·  $relative" else absolute
}
