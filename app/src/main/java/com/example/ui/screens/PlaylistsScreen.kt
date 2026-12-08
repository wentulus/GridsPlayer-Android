package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.PRESET_AB_ID
import com.example.model.PRESET_LIKE_ID
import com.example.model.PRESET_SPLIT_ID
import com.example.model.Playlist
import com.example.model.PlaylistItem
import com.example.util.VideoThumbnailView
import com.example.viewmodel.GridsPlayerUiState
import com.example.viewmodel.GridsPlayerViewModel

/**
 * 播放列表页（「列表」选项卡的第一页）：
 * - 展示全部播放列表，跨类型混排的列表也在这里统一呈现，不做类型分类
 * - 页面标题右侧「新建列表」
 * - 每个列表右侧提供「重命名」「删除」
 * - 点击列表进入详情，可播放单条记录或从列表移除
 */
@Composable
fun PlaylistsScreen(
    viewModel: GridsPlayerViewModel,
    uiState: GridsPlayerUiState,
    modifier: Modifier = Modifier
) {
    var openedId by remember { mutableStateOf<String?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Playlist?>(null) }
    var deleteTarget by remember { mutableStateOf<Playlist?>(null) }

    val opened = openedId?.let { id -> uiState.playlists.find { it.id == id } }
    BackHandler(enabled = opened != null) { openedId = null }

    if (opened != null) {
        PlaylistDetailScreen(
            playlist = opened,
            viewModel = viewModel,
            onBack = { openedId = null },
            modifier = modifier
        )
        return
    }

    val playlists = uiState.playlists
        .sortedWith(compareBy({ presetOrder(it.id) }, { it.createdAt }))

    Column(modifier = modifier.fillMaxSize()) {
        // 与「串流列表」头部保持一致的样式与位置关系
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = "播放列表",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = { showCreateDialog = true },
                modifier = Modifier.testTag("btn_create_playlist")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("新建列表")
            }
        }

        if (playlists.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "暂无播放列表，点击右上角新建",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(playlists, key = { it.id }) { playlist ->
                    val canWaterfall = playlist.items.isNotEmpty() && playlist.items.none { (it.loopA != null && it.loopB != null) || !it.layoutId.isNullOrBlank() || it.slotMediaUris.size > 1 }
                    PlaylistCard(
                        playlist = playlist,
                        canWaterfall = canWaterfall,
                        onOpen = { openedId = playlist.id },
                        onPlay = { viewModel.startWaterfallForPlaylist(playlist) },
                        onRename = { renameTarget = playlist },
                        onDelete = { deleteTarget = playlist }
                    )
                }
                item { Spacer(modifier = Modifier.height(12.dp)) }
            }
        }
    }

    if (showCreateDialog) {
        PlaylistNameDialog(
            title = "新建列表",
            confirmLabel = "创建",
            initialName = "",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                viewModel.createPlaylist(name)
                showCreateDialog = false
            }
        )
    }

    renameTarget?.let { target ->
        PlaylistNameDialog(
            title = "重命名列表",
            confirmLabel = "保存",
            initialName = target.name,
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                viewModel.renamePlaylist(target.id, name)
                renameTarget = null
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("删除列表", fontWeight = FontWeight.Bold) },
            text = { Text("确定删除「${target.name}」？列表内的 ${target.items.size} 条记录将一并移除。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deletePlaylist(target.id)
                        deleteTarget = null
                    }
                ) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun PlaylistCard(
    playlist: Playlist,
    canWaterfall: Boolean,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clickable(onClick = onOpen)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = playlist.name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (isPreset(playlist.id)) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "预设",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "共 ${playlist.items.size} 项",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onPlay, enabled = canWaterfall) {
                Icon(
                    Icons.AutoMirrored.Filled.PlaylistPlay,
                    contentDescription = "瀑布流连播",
                    tint = if (canWaterfall) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Color.Gray.copy(alpha = 0.4f)
                    }
                )
            }
            IconButton(onClick = onRename) {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = "重命名",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "删除",
                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun PlaylistNameDialog(
    title: String,
    confirmLabel: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("列表名称") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onConfirm(name.trim()) },
                enabled = name.isNotBlank()
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun PlaylistDetailScreen(
    playlist: Playlist,
    viewModel: GridsPlayerViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回列表")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "共 ${playlist.items.size} 项",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val canWaterfall = playlist.items.isNotEmpty() && playlist.items.none { (it.loopA != null && it.loopB != null) || !it.layoutId.isNullOrBlank() || it.slotMediaUris.size > 1 }
            IconButton(
                onClick = { viewModel.startWaterfallForPlaylist(playlist) },
                enabled = canWaterfall
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.PlaylistPlay,
                    contentDescription = "瀑布流连播",
                    tint = if (canWaterfall) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.4f)
                )
            }
        }

        if (playlist.items.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "列表为空",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(playlist.items, key = { it.id }) { item ->
                    PlaylistItemRow(
                        item = item,
                        onPlay = { viewModel.playPlaylistItem(item) },
                        onRemove = { viewModel.removeItemFromPlaylist(playlist.id, item.id) }
                    )
                }
                item { Spacer(modifier = Modifier.height(12.dp)) }
            }
        }
    }
}

@Composable
private fun PlaylistItemRow(
    item: PlaylistItem,
    onPlay: () -> Unit,
    onRemove: () -> Unit
) {
    Card(
        shape = RectangleShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .clickable(onClick = onPlay)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .background(Color.Transparent)
            ) {
                VideoThumbnailView(
                    uriString = item.uri,
                    path = item.uri,
                    isVideo = item.isVideo,
                    isImage = item.isImage,
                    contentDescription = item.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                if (item.durationMs > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(2.dp)
                    ) {
                        Text(
                            text = formatDuration(item.durationMs),
                            fontSize = 9.sp,
                            color = Color.White
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = itemSubtitle(item),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(onClick = onRemove) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "从列表移除",
                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private fun isPreset(id: String): Boolean =
    id == PRESET_LIKE_ID || id == PRESET_AB_ID || id == PRESET_SPLIT_ID

private fun presetOrder(id: String): Int = when (id) {
    PRESET_LIKE_ID -> 0
    PRESET_AB_ID -> 1
    PRESET_SPLIT_ID -> 2
    else -> 3
}

private fun itemSubtitle(item: PlaylistItem): String {
    if (!item.layoutId.isNullOrBlank()) {
        return "分屏布局 · ${item.slotMediaUris.size} 窗口"
    }
    val kind = when {
        item.isImage -> "图片"
        item.isVideo -> "视频"
        else -> "音频"
    }
    val duration = if (item.durationMs > 0) " · ${formatDuration(item.durationMs)}" else ""
    val loop = if (item.loopA != null && item.loopB != null) {
        " · A-B ${formatDuration(item.loopA)}-${formatDuration(item.loopB)}"
    } else {
        ""
    }
    return kind + duration + loop
}

private fun formatDuration(ms: Long?): String {
    val total = ((ms ?: 0L) / 1000).coerceAtLeast(0)
    val minutes = total / 60
    val seconds = total % 60
    return "%d:%02d".format(minutes, seconds)
}
