package com.pinkshare.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pinkshare.R
import com.pinkshare.data.LanUrl
import com.pinkshare.data.ShareState
import com.pinkshare.model.SharedFile
import com.pinkshare.ui.components.DotsMenuIcon
import com.pinkshare.ui.components.GlassCard
import com.pinkshare.ui.components.HeroSwitch
import com.pinkshare.ui.components.Pill
import com.pinkshare.ui.components.PrimaryAction
import com.pinkshare.ui.components.StatsRow
import com.pinkshare.ui.components.SwipeableFileRow
import com.pinkshare.ui.components.AddressBar
import com.pinkshare.ui.components.softShadow
import com.pinkshare.ui.theme.Ink
import com.pinkshare.ui.theme.Graphite

private enum class StatusKind { OFF, STARTING, ON }

@Composable
fun ShareScreen(
    state: ShareState,
    files: List<SharedFile>,
    listState: LazyListState,
    onToggle: (Boolean) -> Unit,
    onCopy: (String) -> Unit,
    onQr: (String) -> Unit,
    onShare: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
    onAdd: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val status = when {
        state.running -> StatusKind.ON
        state.starting -> StatusKind.STARTING
        else -> StatusKind.OFF
    }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "header") {
            BrandHeader(running = state.running, onOpenSettings = onOpenSettings)
        }
        item(key = "hero") {
            ShareCard(
                status = status,
                error = state.error,
                urls = state.urls,
                onToggle = onToggle,
                onCopy = onCopy,
                onQr = onQr,
                onShare = onShare
            )
        }
        item(key = "stats") {
            AnimatedVisibility(
                visible = state.running,
                enter = fadeIn(tween(420, delayMillis = 90)) +
                    expandVertically(tween(460, delayMillis = 90, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(200)) + shrinkVertically(tween(260))
            ) {
                StatsRow(
                    fileCount = files.size,
                    visitors = state.stats?.activeVisitors ?: 0,
                    traffic = (state.stats?.bytesSent ?: 0L) + (state.stats?.bytesReceived ?: 0L)
                )
            }
        }
        item(key = "files-title") {
            SectionTitle(
                title = "分享中的文件",
                count = files.size,
                onClear = onClear,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        if (files.isEmpty()) {
            item(key = "empty") {
                EmptyFiles(onAdd = onAdd)
            }
        } else {
            items(files, key = { it.id }) { file ->
                SwipeableFileRow(
                    file = file,
                    onRemove = { onRemove(file.id) },
                    modifier = Modifier.animateItem(
                        fadeInSpec = tween(260),
                        placementSpec = androidx.compose.animation.core.spring(
                            dampingRatio = 0.8f,
                            stiffness = 320f
                        ),
                        fadeOutSpec = tween(200)
                    )
                )
            }
        }
    }
}

@Composable
private fun BrandHeader(running: Boolean, onOpenSettings: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "PinkShare",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = if (running) "局域网直连 · 免审核 · 分享中" else "局域网直连 · 免审核",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        val buttonShape = RoundedCornerShape(16.dp)
        Box(
            modifier = Modifier
                .size(46.dp)
                .softShadow(buttonShape, blur = 12.dp, inset = 3.dp)
                .clip(buttonShape)
                .background(MaterialTheme.colorScheme.surface)
                .clickable(onClick = onOpenSettings),
            contentAlignment = Alignment.Center
        ) {
            DotsMenuIcon(tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun ShareCard(
    status: StatusKind,
    error: String?,
    urls: List<LanUrl>,
    onToggle: (Boolean) -> Unit,
    onCopy: (String) -> Unit,
    onQr: (String) -> Unit,
    onShare: (String) -> Unit
) {
    val running = status == StatusKind.ON
    val glow by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.onSurface.copy(alpha = if (running) 0.16f else 0.08f),
        animationSpec = tween(700),
        label = "heroGlow"
    )
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(30.dp),
        contentPadding = PaddingValues(18.dp, 10.dp, 18.dp, 14.dp),
        shadowColor = glow
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "局域网分享",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.width(8.dp))
                        AnimatedContent(
                            targetState = status,
                            transitionSpec = {
                                (fadeIn(tween(220)) + slideInVertically { it / 2 })
                                    .togetherWith(fadeOut(tween(160)) + slideOutVertically { -it / 2 })
                            },
                            label = "statusPill"
                        ) { current ->
                            when (current) {
                                StatusKind.ON -> Box(Modifier.size(0.dp))
                                StatusKind.STARTING -> Pill("启动中", MaterialTheme.colorScheme.onSurface)
                                StatusKind.OFF -> Pill("未开启")
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    AnimatedContent(
                        targetState = status,
                        transitionSpec = {
                            (fadeIn(tween(260)) + slideInVertically { it / 3 })
                                .togetherWith(fadeOut(tween(180)) + slideOutVertically { -it / 3 })
                        },
                        label = "statusText"
                    ) { current ->
                        Text(
                            text = when (current) {
                                StatusKind.ON -> "同一网络，打开地址即可下载"
                                StatusKind.STARTING -> "正在启动本地服务…"
                                StatusKind.OFF -> "打开开关，把手机变成文件站"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                HeroSwitch(
                    // 光环只是动画留白，右移同样的宽度，让轨道右边距与地址栏的 18dp 对齐。
                    modifier = Modifier.offset(x = 14.dp),
                    checked = running || status == StatusKind.STARTING,
                    onCheckedChange = onToggle,
                    enabled = status != StatusKind.STARTING,
                    trackWidth = 118.dp,
                    trackHeight = 54.dp,
                    halo = 14.dp
                )
            }
            AnimatedVisibility(
                visible = running,
                enter = fadeIn(tween(320)) +
                    expandVertically(tween(420, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(200)) + shrinkVertically(tween(260))
            ) {
                Column {
                    Spacer(Modifier.height(10.dp))
                    AddressBar(urls = urls, onCopy = onCopy, onQr = onQr, onShare = onShare)
                }
            }
            AnimatedVisibility(
                visible = error != null,
                enter = fadeIn(tween(240)) + expandVertically(tween(280)),
                exit = fadeOut(tween(160)) + shrinkVertically(tween(220))
            ) {
                Row(
                    modifier = Modifier
                        .padding(top = 10.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.1f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = error.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(
    title: String,
    count: Int,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.weight(1f))
        AnimatedVisibility(
            visible = count > 0,
            enter = fadeIn(tween(200)) + scaleIn(tween(220), initialScale = 0.7f),
            exit = fadeOut(tween(160)) + scaleOut(tween(160))
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(onClick = onClear)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteSweep,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "清空",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun EmptyFiles(onAdd: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "empty")
    val float by transition.animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "emptyFloat"
    )
    val tilt by transition.animateFloat(
        initialValue = -3f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(3200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "emptyTilt"
    )
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(vertical = 24.dp, horizontal = 22.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(R.drawable.ic_brand),
                contentDescription = null,
                modifier = Modifier
                    .size(96.dp)
                    .graphicsLayer {
                        translationY = float
                        rotationZ = tilt
                    }
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "还没有文件",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "添加后，局域网内的任何人无需审核即可下载；访客上传的文件也会出现在这里。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(14.dp))
            PrimaryAction(
                icon = Icons.Rounded.Add,
                label = "添加文件",
                onClick = onAdd
            )
        }
    }
}
