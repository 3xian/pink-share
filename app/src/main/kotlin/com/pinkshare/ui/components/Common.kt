package com.pinkshare.ui.components

import android.graphics.BlurMaskFilter
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pinkshare.ui.theme.Silver
import com.pinkshare.ui.theme.Slate
import com.pinkshare.ui.theme.Graphite
import com.pinkshare.ui.theme.Ink
import com.pinkshare.ui.theme.Steel

data class FileVisual(val icon: ImageVector, val tint: Color, val label: String)

fun fileVisual(mime: String, name: String): FileVisual {
    val lower = name.lowercase()
    return when {
        mime.startsWith("image/") -> FileVisual(Icons.Rounded.Image, Ink, "图片")
        mime.startsWith("video/") -> FileVisual(Icons.Rounded.Movie, Graphite, "视频")
        mime.startsWith("audio/") -> FileVisual(Icons.Rounded.MusicNote, Slate, "音频")
        mime == "application/pdf" || lower.endsWith(".pdf") -> FileVisual(Icons.Rounded.PictureAsPdf, Steel, "PDF")
        mime == "application/vnd.android.package-archive" || lower.endsWith(".apk") ->
            FileVisual(Icons.Rounded.Android, Graphite, "安装包")
        mime.contains("zip") || mime.contains("compressed") || mime.contains("tar") ||
            lower.endsWith(".rar") || lower.endsWith(".7z") -> FileVisual(Icons.Rounded.FolderZip, Slate, "压缩包")
        mime.startsWith("text/") || lower.endsWith(".md") || lower.endsWith(".json") ->
            FileVisual(Icons.Rounded.Description, Slate, "文档")
        else -> FileVisual(Icons.Rounded.InsertDriveFile, Steel, "文件")
    }
}

/**
 * 白卡片 + 只画在卡片外圈的柔和投影。
 * 不用 Surface 的 shadowElevation：半透明卡片会把阴影透进内部，并在子图层边界留下硬边矩形。
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(32.dp),
    color: Color = MaterialTheme.colorScheme.surface,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = PaddingValues(22.dp),
    shadowColor: Color = Ink.copy(alpha = 0.08f),
    content: @Composable () -> Unit
) {
    Box(modifier.softShadow(shape, shadowColor)) {
        Surface(
            shape = shape,
            color = color,
            border = border,
            shadowElevation = 0.dp,
            tonalElevation = 0.dp
        ) {
            Box(Modifier.padding(contentPadding)) { content() }
        }
    }
}

/** 只在形状外侧绘制模糊投影，内部留空，避免把半透明内容压暗。 */
fun Modifier.softShadow(
    shape: RoundedCornerShape,
    color: Color = Ink.copy(alpha = 0.08f),
    blur: androidx.compose.ui.unit.Dp = 22.dp,
    inset: androidx.compose.ui.unit.Dp = 6.dp
): Modifier = drawBehind {
    val insetPx = inset.toPx()
    val outline = shape.createOutline(size, layoutDirection, this)
    val path = Path()
    if (outline is Outline.Rounded) {
        path.addRoundRect(outline.roundRect)
    } else {
        path.addRect(size.toRect())
    }
    clipPath(path, ClipOp.Difference) {
        drawIntoCanvas { canvas ->
            val paint = Paint().apply {
                this.color = color
                asFrameworkPaint().maskFilter =
                    BlurMaskFilter(blur.toPx(), BlurMaskFilter.Blur.NORMAL)
            }
            canvas.drawRoundRect(
                left = insetPx,
                top = insetPx,
                right = size.width - insetPx,
                bottom = size.height - insetPx,
                radiusX = 22.dp.toPx(),
                radiusY = 22.dp.toPx(),
                paint = paint
            )
        }
    }
}

@Composable
fun Pill(
    text: String,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    filled: Boolean = false
) {
    val content = if (filled) MaterialTheme.colorScheme.inverseOnSurface else color
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (filled) color else color.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(13.dp))
            Box(Modifier.size(5.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 圆角方块图标底座，参考图里每个图标都垫一块浅灰圆角底。 */
@Composable
fun IconTile(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 44.dp,
    radius: androidx.compose.ui.unit.Dp = 15.dp,
    background: Color = MaterialTheme.colorScheme.surfaceVariant,
    iconSize: androidx.compose.ui.unit.Dp = 22.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(radius))
            .background(background),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/** 参考图右上角的 2×3 圆点菜单图标。 */
@Composable
fun DotsMenuIcon(
    tint: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier
) {
    Canvas(modifier.size(20.dp)) {
        val dot = size.width * 0.105f
        val gapX = size.width * 0.34f
        val gapY = size.height * 0.32f
        val centerX = size.width / 2f
        val centerY = size.height / 2f
        for (column in -1..1 step 2) {
            for (row in -1..1) {
                drawCircle(
                    color = tint,
                    radius = dot,
                    center = androidx.compose.ui.geometry.Offset(
                        centerX + column * gapX / 2f,
                        centerY + row * gapY
                    )
                )
            }
        }
    }
}

/** 参考图 “Start” 按钮：浅灰胶囊 + 黑色圆形图标 + 文案。 */
@Composable
fun PrimaryAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.inverseSurface,
    onAccent: Color = MaterialTheme.colorScheme.inverseOnSurface
) {
    val interaction = rememberInteraction()
    Row(
        modifier = modifier
            .pressScale(interaction)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(start = 6.dp, end = 20.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(50))
                .background(accent),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = onAccent, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/** 次级按钮：浅灰胶囊 + 灰色图标 + 文案。 */
@Composable
fun SecondaryPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = rememberInteraction()
    Row(
        modifier = modifier
            .pressScale(interaction)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(17.dp)
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressed: Float = 0.96f
): Modifier {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressed else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "pressScale"
    )
    return this.then(Modifier.graphicsScale(scale))
}

private fun Modifier.graphicsScale(scale: Float): Modifier = graphicsLayer(scaleX = scale, scaleY = scale)

@Composable
fun rememberInteraction(): MutableInteractionSource = remember { MutableInteractionSource() }
