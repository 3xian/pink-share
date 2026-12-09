package com.pinkshare.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pinkshare.data.LanUrl
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun AddressBar(
    urls: List<LanUrl>,
    onCopy: (String) -> Unit,
    onQr: (String) -> Unit,
    onShare: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = urls.firstOrNull()
    Column(modifier.fillMaxWidth()) {
        if (primary == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.WifiOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "未检测到局域网连接",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Column
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CopyButton(url = primary.url, onCopy = onCopy)
            AddressText(
                url = primary.url,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .clickable { onCopy(primary.url) }
                    .padding(horizontal = 8.dp)
            )
            CircleAction(icon = Icons.Rounded.QrCode2, label = "二维码", onClick = { onQr(primary.url) })
            CircleAction(icon = Icons.Rounded.Share, label = "分享", onClick = { onShare(primary.url) })
        }
        if (urls.size > 1) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                urls.drop(1).forEach { extra ->
                    Pill(
                        text = displayOf(extra.url),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.clickable { onCopy(extra.url) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CopyButton(url: String, onCopy: (String) -> Unit) {
    var copied by remember(url) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1700)
            copied = false
        }
    }
    val interaction = rememberInteraction()
    val scale by animateFloatAsState(
        targetValue = if (copied) 1.12f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 500f),
        label = "copyScale"
    )
    val circle by animateColorAsState(
        targetValue = if (copied) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.inverseSurface,
        animationSpec = tween(220),
        label = "copyCircle"
    )
    val iconTint by animateColorAsState(
        targetValue = if (copied) MaterialTheme.colorScheme.inverseSurface else MaterialTheme.colorScheme.inverseOnSurface,
        animationSpec = tween(220),
        label = "copyIconTint"
    )
    Box(
        modifier = Modifier
            .size(40.dp)
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clip(CircleShape)
            .background(circle)
            .border(1.5.dp, MaterialTheme.colorScheme.inverseSurface.copy(alpha = if (copied) 1f else 0f), CircleShape)
            .clickable(interactionSource = interaction, indication = null) {
                onCopy(url)
                copied = true
            },
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = copied,
            transitionSpec = {
                (fadeIn(tween(160)) + scaleIn(tween(240), initialScale = 0.4f))
                    .togetherWith(fadeOut(tween(120)))
            },
            label = "copyIcon"
        ) { done ->
            Icon(
                imageVector = if (done) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                contentDescription = "复制地址",
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun CircleAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    val interaction = rememberInteraction()
    Box(
        modifier = Modifier
            .size(40.dp)
            .pressScale(interaction)
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(19.dp)
        )
    }
}

/** 地址栏里只展示 host:port，复制、二维码、分享出去的仍是完整链接。 */
private fun displayOf(url: String): String = url.removePrefix("http://")

@Composable
private fun AddressText(url: String, color: Color, modifier: Modifier = Modifier) {
    val text = displayOf(url)
    BoxWithConstraints(modifier) {
        val base = MaterialTheme.typography.titleMedium
        val style = fittedStyle(text, base, maxWidth - 6.dp)
        TypewriterText(
            text = text,
            style = style,
            color = color,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** 空间不够时按比例缩小字号，缩到下限后再交给省略号。 */
@Composable
private fun fittedStyle(text: String, base: TextStyle, maxWidth: Dp): TextStyle {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(text, base, maxWidth) {
        val available = with(density) { maxWidth.roundToPx() }
        val needed = measurer.measure(text, base, softWrap = false, maxLines = 1).size.width
        if (needed <= available || needed == 0 || !base.fontSize.isSp) {
            base
        } else {
            val scaled = base.fontSize.value * available.toFloat() / needed
            base.copy(fontSize = scaled.coerceAtLeast(11f).sp)
        }
    }
}

@Composable
private fun TypewriterText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    val reveal = remember(text) { Animatable(0f) }
    LaunchedEffect(text) {
        reveal.snapTo(0f)
        reveal.animateTo(1f, tween(700, easing = LinearEasing))
    }
    val shown = text.take((text.length * reveal.value).roundToInt())
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = shown,
            style = style,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (reveal.value < 1f) {
            Box(
                Modifier
                    .padding(start = 2.dp)
                    .width(2.5.dp)
                    .height(style.fontSize.value.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}
