package com.pinkshare.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pinkshare.ui.theme.Ink
import com.pinkshare.util.asHumanSize

@Composable
fun StatsRow(
    fileCount: Int,
    visitors: Int,
    traffic: Long,
    modifier: Modifier = Modifier
) {
    Box(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(30.dp))
                .background(MaterialTheme.colorScheme.inverseSurface)
                .padding(vertical = 15.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatCell(label = "文件", value = "$fileCount", animated = true, modifier = Modifier.weight(1f))
            Divider()
            StatCell(label = "在线访客", value = "$visitors", animated = true, modifier = Modifier.weight(1f))
            Divider()
            StatCell(
                label = "已传输",
                value = traffic.asHumanSize(),
                animated = false,
                modifier = Modifier.weight(1f)
            )
        }
        LiveBadge(modifier = Modifier.align(Alignment.TopCenter).offset(y = (-10).dp))
    }
}

@Composable
private fun StatCell(
    label: String,
    value: String,
    animated: Boolean,
    modifier: Modifier = Modifier
) {
    val number by animateIntAsState(
        targetValue = if (animated) value.toIntOrNull() ?: 0 else 0,
        animationSpec = tween(520),
        label = "stat"
    )
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (animated) {
            Text(
                text = "$number",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.inverseOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            AnimatedContent(
                targetState = value,
                transitionSpec = {
                    (fadeIn(tween(220)) + slideInVertically { it / 2 })
                        .togetherWith(fadeOut(tween(160)) + slideOutVertically { -it / 2 })
                },
                label = "statText"
            ) { target ->
                Text(
                    text = target,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.62f)
        )
    }
}

@Composable
private fun Divider() {
    Box(
        Modifier
            .width(1.dp)
            .height(28.dp)
            .background(MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.16f))
    )
}

@Composable
private fun LiveBadge(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "live")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .softShadow(shape, blur = 10.dp, inset = 2.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(Ink.copy(alpha = pulse))
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = "实时",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
