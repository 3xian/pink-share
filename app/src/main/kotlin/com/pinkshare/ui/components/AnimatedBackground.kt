package com.pinkshare.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.pinkshare.ui.theme.Silver
import com.pinkshare.ui.theme.Fog
import com.pinkshare.ui.theme.Mist
import com.pinkshare.ui.theme.Steel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun AnimatedBackground(
    running: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "background")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(30000, easing = LinearEasing), RepeatMode.Restart),
        label = "drift"
    )
    val rise by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(22000, easing = LinearEasing), RepeatMode.Restart),
        label = "rise"
    )
    val energy by animateFloatAsState(
        targetValue = if (running) 1f else 0f,
        animationSpec = tween(1200, easing = FastOutSlowInEasing),
        label = "energy"
    )

    val colors = MaterialTheme.colorScheme

    Box(modifier.background(colors.background)) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                Brush.verticalGradient(
                    listOf(colors.background, Color(0xFFFFFFFF), colors.background)
                )
            )
            val min = size.minDimension
            val blobs = listOf(
                Triple(Mist, Offset(0.14f, 0.12f), 0.66f),
                Triple(Color.White, Offset(0.92f, 0.30f), 0.52f),
                Triple(Silver, Offset(0.24f, 0.82f), 0.50f),
                Triple(Fog, Offset(0.88f, 0.88f), 0.40f)
            )
            blobs.forEachIndexed { index, (color, anchor, scale) ->
                val offset = Offset(
                    x = size.width * anchor.x + cosF(drift + index * 1.7f) * min * 0.10f,
                    y = size.height * anchor.y + sinF(drift * 0.8f + index * 2.1f) * min * 0.08f
                )
                val radius = min * scale * (0.92f + 0.14f * energy)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            color.copy(alpha = 0.2f + 0.10f * energy),
                            color.copy(alpha = 0f)
                        ),
                        center = offset,
                        radius = radius
                    ),
                    radius = radius,
                    center = offset
                )
            }

            for (index in 0 until 16) {
                val random = Random(index * 97 + 13)
                val baseX = random.nextFloat()
                val baseY = random.nextFloat()
                val speed = 0.25f + random.nextFloat() * 0.75f
                val progress = (baseY - rise * speed * 0.9f).let { it - floor(it) }
                val y = progress * size.height
                val x = (baseX + sinF(drift * 1.5f + index) * 0.03f) * size.width
                val twinkle = 0.35f + 0.65f * (0.5f + 0.5f * sinF(drift * 3f + index * 1.3f))
                val radius = (1.4f + random.nextFloat() * 2.8f).dp.toPx()
                val color = when (index % 4) {
                    0 -> Steel
                    1 -> Mist
                    2 -> Silver
                    else -> Mist
                }
                drawCircle(
                    color = color.copy(alpha = 0.2f * twinkle * (0.6f + 0.4f * energy)),
                    radius = radius,
                    center = Offset(x, y)
                )
            }
        }
    }
}

private fun sinF(value: Float): Float = sin(value.toDouble()).toFloat()

private fun cosF(value: Float): Float = cos(value.toDouble()).toFloat()
