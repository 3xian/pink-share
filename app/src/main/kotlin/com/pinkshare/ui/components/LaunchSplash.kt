package com.pinkshare.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.pinkshare.R
import com.pinkshare.ui.theme.Ink

/**
 * 启动页：黑底 + 白色盒子标志。
 * 入场用弹簧把标志弹出来，同时放出一圈光环；[exit] 从 0 走到 1 时整层淡出，标志略微放大后消失。
 * 入场结束后回调 [onSettled]，外部可以趁停留的空档去组合更重的界面。
 */
@Composable
fun LaunchSplash(exit: Float, onSettled: () -> Unit, modifier: Modifier = Modifier) {
    val fade = remember { Animatable(0f) }
    val pop = remember { Animatable(0f) }
    val pulse = remember { Animatable(0f) }
    LaunchedEffect(Unit) { fade.animateTo(1f, tween(260, easing = FastOutSlowInEasing)) }
    LaunchedEffect(Unit) { pulse.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    LaunchedEffect(Unit) {
        pop.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 240f))
        onSettled()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Ink.copy(alpha = 1f - exit)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(280.dp)) {
            drawCircle(
                color = Color.White.copy(alpha = 0.26f * fade.value * (1f - pulse.value)),
                radius = size.minDimension / 2f * (0.4f + 0.6f * pulse.value),
                style = Stroke(width = 1.5.dp.toPx())
            )
        }
        Image(
            painter = painterResource(R.drawable.ic_splash_mark),
            contentDescription = null,
            modifier = Modifier
                .size(108.dp)
                .graphicsLayer {
                    val scale = (0.7f + 0.3f * pop.value) * (1f + 0.14f * exit)
                    scaleX = scale
                    scaleY = scale
                    alpha = (fade.value * (1f - exit)).coerceIn(0f, 1f)
                }
        )
    }
}
