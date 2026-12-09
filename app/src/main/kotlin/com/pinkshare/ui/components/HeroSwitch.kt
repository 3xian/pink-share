package com.pinkshare.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.pinkshare.ui.theme.Silver
import com.pinkshare.ui.theme.Graphite
import com.pinkshare.ui.theme.Ink
import com.pinkshare.ui.theme.Steel
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun HeroSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    trackWidth: Dp = 164.dp,
    trackHeight: Dp = 72.dp,
    halo: Dp = 28.dp
) {
    val progress = remember { Animatable(if (checked) 1f else 0f) }
    LaunchedEffect(checked) {
        progress.animateTo(
            targetValue = if (checked) 1f else 0f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
        )
    }
    val burst = remember { Animatable(1f) }
    LaunchedEffect(checked) {
        if (checked) {
            burst.snapTo(0f)
            burst.animateTo(1f, tween(950, easing = FastOutSlowInEasing))
        }
    }

    val interaction = remember { MutableInteractionSource() }
    val view = LocalView.current
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "pressScale"
    )
    val transition = rememberInfiniteTransition(label = "switch")
    val ringPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "ring"
    )
    val shimmerPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3200, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmer"
    )

    val unit = trackHeight.value / 72f
    val padding = 7.dp * unit
    val thumbSize = trackHeight - padding * 2
    val stretch = 1f - abs(progress.value * 2f - 1f)
    val thumbWidth = thumbSize + 18.dp * unit * stretch + if (pressed) 10.dp * unit else 0.dp
    val density = LocalDensity.current
    val offTrack = MaterialTheme.colorScheme.surfaceVariant
    val onTrack = MaterialTheme.colorScheme.inverseSurface
    val iconOff = MaterialTheme.colorScheme.onSurfaceVariant
    val palette = listOf(Ink, Graphite, Silver, Steel)

    Box(
        modifier = modifier.size(trackWidth + halo * 2, trackHeight + halo * 2),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val active = progress.value
            if (active > 0.01f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Ink.copy(alpha = 0.10f * active), Color.Transparent),
                        center = center,
                        radius = size.minDimension * 0.62f
                    ),
                    radius = size.minDimension * 0.62f,
                    center = center
                )
                val ringSpan = halo.toPx() * 0.95f
                val baseRadius = trackHeight.toPx() * 0.5f
                for (index in 0 until 3) {
                    val phase = (ringPhase + index / 3f) % 1f
                    val radius = baseRadius + phase * ringSpan
                    drawCircle(
                        color = Ink,
                        radius = radius,
                        center = center,
                        style = Stroke(width = 2.dp.toPx()),
                        alpha = (1f - phase) * 0.2f * active
                    )
                }
            }
            val b = burst.value
            if (b < 1f) {
                val eased = 1f - (1f - b) * (1f - b)
                for (index in 0 until 18) {
                    val random = Random(index * 31 + 7)
                    val angle = (index / 18f) * 2f * PI.toFloat() + random.nextFloat() * 0.5f
                    val distance = eased * (70f + random.nextFloat() * 70f).dp.toPx() * unit
                    val point = center + Offset(cosF(angle) * distance, sinF(angle) * distance * 0.8f)
                    val dot = (2.2f + random.nextFloat() * 2.8f).dp.toPx()
                    val color = palette[index % palette.size]
                    drawCircle(color = color, radius = dot, center = point, alpha = (1f - b) * 0.95f)
                    if (index % 2 == 0) {
                        val tail = point - Offset(cosF(angle), sinF(angle) * 0.8f) * dot * 3.2f
                        drawLine(
                            color = color,
                            start = point,
                            end = tail,
                            strokeWidth = dot * 0.9f,
                            alpha = (1f - b) * 0.7f
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .size(trackWidth, trackHeight)
                .graphicsLayer(scaleX = pressScale, scaleY = pressScale)
                .clip(RoundedCornerShape(50))
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    role = Role.Switch,
                    onClick = {
                        view.performHapticFeedback(toggleFeedback(!checked))
                        onCheckedChange(!checked)
                    }
                )
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val radius = CornerRadius(size.height / 2f, size.height / 2f)
                val shift = (shimmerPhase * 2.4f - 0.7f) * size.width
                drawRoundRect(color = offTrack, cornerRadius = radius)
                drawRoundRect(color = onTrack, cornerRadius = radius, alpha = progress.value)
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0f),
                            Color.White.copy(alpha = 0.16f),
                            Color.White.copy(alpha = 0.16f),
                            Color.White.copy(alpha = 0f)
                        ),
                        start = Offset(shift - size.width * 0.5f, 0f),
                        end = Offset(shift + size.width * 0.5f, size.height)
                    ),
                    cornerRadius = radius,
                    alpha = progress.value
                )
                if (progress.value > 0.02f) {
                    val sweep = (shimmerPhase * 2.4f - 0.7f) * size.width
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0f),
                                Color.White.copy(alpha = 0.16f),
                                Color.White.copy(alpha = 0f)
                            ),
                            start = Offset(sweep, 0f),
                            end = Offset(sweep + size.width * 0.45f, size.height)
                        ),
                        cornerRadius = radius,
                        alpha = progress.value
                    )
                }
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.55f),
                    cornerRadius = radius,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset {
                        val travel = trackWidth - padding * 2 - thumbWidth
                        IntOffset(with(density) { (padding + travel * progress.value).roundToPx() }, 0)
                    }
                    .size(thumbWidth, thumbSize)
                    .shadow(12.dp, RoundedCornerShape(50), clip = false)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PowerSettingsNew,
                    contentDescription = null,
                    tint = iconOff,
                    modifier = Modifier
                        .size(24.dp * unit)
                        .graphicsLayer(
                            rotationZ = (1f - progress.value) * -120f,
                            alpha = (1f - progress.value).coerceIn(0f, 1f)
                        )
                )
                Icon(
                    imageVector = Icons.Rounded.WifiTethering,
                    contentDescription = null,
                    tint = lerp(iconOff, Ink, progress.value),
                    modifier = Modifier
                        .size(26.dp * unit)
                        .graphicsLayer(
                            rotationZ = (1f - progress.value) * 120f,
                            alpha = progress.value.coerceIn(0f, 1f)
                        )
                )
            }
        }
    }
}

private fun toggleFeedback(turningOn: Boolean): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        if (turningOn) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF
    } else {
        HapticFeedbackConstants.KEYBOARD_TAP
    }

private fun sinF(value: Float): Float = sin(value.toDouble()).toFloat()

private fun cosF(value: Float): Float = cos(value.toDouble()).toFloat()
