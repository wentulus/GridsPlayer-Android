package com.example.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.MediaItem
import com.example.model.ThumbnailCardStyle
import com.example.model.ViewDisplayMode
import com.example.util.VideoThumbnailView
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaCard(
    media: MediaItem,
    displayMode: ViewDisplayMode,
    thumbnailCardStyle: ThumbnailCardStyle = ThumbnailCardStyle.FULL_INFO,
    /** 网格模式缩略图裁切：开启后居中裁成正方形铺满格子 */
    thumbnailCrop: Boolean = false,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    listThumbnailSize: Dp = 50.dp,
    listTier: Float = 1f
) {
    // 媒体文件默认放置在 1:1 正方形框内，居中保持原始比例显示
    val squareShape = RectangleShape
    // 选中时的底衬基色；未选中不绘制底衬
    val cardBase = MaterialTheme.colorScheme.primary
    // 时长文字：背景色反色 + 背景色投影，保证在任何缩略图上都清晰
    val durationColor = MaterialTheme.colorScheme.onBackground
    val durationShadow = Shadow(
        color = MaterialTheme.colorScheme.background.copy(alpha = 1f),
        offset = Offset(0f, 1f),
        blurRadius = 4f
    )

    if (displayMode == ViewDisplayMode.GRID) {
        val isThumbOnly = (thumbnailCardStyle == ThumbnailCardStyle.THUMB_ONLY)

        Card(
            shape = squareShape,
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            modifier = modifier
                .fillMaxWidth()
                .clip(squareShape)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick
                )
                .testTag("media_card_${media.id}")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isSelected) {
                            Modifier.background(cardBase.copy(alpha = 0.5f))
                        } else {
                            Modifier
                        }
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .background(Color.Transparent)
                ) {
                    // Extract real video frame thumbnail or animated image preview (Centered, Fit scale)
                    VideoThumbnailView(
                        uriString = media.uri,
                        path = media.path,
                        isVideo = media.isVideo,
                        isImageAnimation = media.isImageAnimation,
                        isImage = media.isImage,
                        contentDescription = if (isThumbOnly) media.title else null,
                        contentScale = if (thumbnailCrop) ContentScale.Crop else ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Selection checkbox
                    if (isSelectionMode) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                        ) {
                            Icon(
                                imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Outlined.Circle,
                                contentDescription = if (isSelected) "已选中" else "未选中",
                                tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // A-B loop indicator
                    if (media.loopA != null && media.loopB != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(4.dp)
                                .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.85f))
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Repeat,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(10.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = "A-B",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    // Duration badge (always shown)
                    if (media.durationMs > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                        ) {
                            Text(
                                text = formatDuration(media.durationMs),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = durationColor,
                                style = TextStyle(shadow = durationShadow)
                            )
                        }
                    }
                }

                // Info section (Hidden in 模式2: THUMB_ONLY for videos)
                if (!isThumbOnly) {
                    Column(modifier = Modifier.padding(6.dp)) {
                        Text(
                            text = media.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (!media.isVideo && !media.artist.isNullOrBlank()) {
                                "${media.artist} • ${formatFileSize(media.sizeBytes)}"
                            } else {
                                "${formatFileSize(media.sizeBytes)} • ${media.folderName}"
                            },
                            maxLines = 1,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    } else {

        // List mode (Always shows full info, with square corners)
        Card(
            shape = squareShape,
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            modifier = modifier
                .fillMaxWidth()
                .clip(squareShape)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick
                )
                .testTag("media_card_${media.id}")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isSelected) {
                            Modifier.background(cardBase.copy(alpha = 0.5f))
                        } else {
                            Modifier
                        }
                    )
                    .padding(6.dp)
            ) {
                // Leading thumbnail inside 1:1 square box
                Box(
                    modifier = Modifier
                        .size(listThumbnailSize)
                        .background(Color.Transparent)
                ) {
                    // 图片解码尺寸按 64px 分桶：连续缩放时尺寸逐帧变化，
                    // 若按布局尺寸请求，Coil 缓存键会每帧失效并重复解码
                    val imageRequestSizePx = with(LocalDensity.current) {
                        val px = listThumbnailSize.roundToPx().coerceAtLeast(1)
                        ((px + 63) / 64) * 64
                    }
                    VideoThumbnailView(
                        uriString = media.uri,
                        path = media.path,
                        isVideo = media.isVideo,
                        isImageAnimation = media.isImageAnimation,
                        isImage = media.isImage,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                        imageRequestSizePx = imageRequestSizePx
                    )

                    if (media.durationMs > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(2.dp)
                        ) {
                            Text(
                                text = formatDuration(media.durationMs),
                                fontSize = 9.sp,
                                color = durationColor,
                                style = TextStyle(shadow = durationShadow)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    val dynamicFontSize = (15f - (listTier.coerceIn(1f, 6f) - 1f)).sp
                    Text(
                        text = media.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = dynamicFontSize,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (isSelectionMode) {
                    Icon(
                        imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Outlined.Circle,
                        contentDescription = if (isSelected) "已选中" else "未选中",
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

/**
 * 列表缩略图边长：与网格使用同一套尺寸语义。
 *
 * [continuousColumns] 为「列数等价档位」：3 列 = 列表最大缩略图，8 列 = 最小缩略图，
 * 计算公式与网格格子视觉宽度完全一致（布局格宽 × 列数补偿），
 * 因此连续缩放时尺寸与网格一样随捏合倍率线性变化。
 */
fun listThumbnailEdge(
    availableWidth: Dp,
    continuousColumns: Float,
    gridPadding: Dp = 1.dp,
    gridSpacing: Dp = gridPadding
): Dp {
    val columnsContinuous = continuousColumns.coerceIn(3f, 8f)
    val layoutColumns = columnsContinuous.roundToInt()
    val usableWidth = (availableWidth - gridPadding * 2).coerceAtLeast(32.dp)
    val layoutCell = ((usableWidth - gridSpacing * (layoutColumns - 1)) / layoutColumns)
        .coerceAtLeast(16.dp)
    // 与网格的补偿缩放同式，保证视觉尺寸等于连续列数下的格子尺寸
    return layoutCell * (layoutColumns / columnsContinuous)
}

fun formatDuration(ms: Long): String {
    if (ms <= 0) return "00:00"
    val totalSec = ms / 1000
    val hours = totalSec / 3600
    val minutes = (totalSec % 3600) / 60
    val seconds = totalSec % 60
    return if (hours > 0) {
        String.format("%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format("%.1f GB", gb)
        mb >= 1.0 -> String.format("%.1f MB", mb)
        kb >= 1.0 -> String.format("%.1f KB", kb)
        else -> "$bytes B"
    }
}
