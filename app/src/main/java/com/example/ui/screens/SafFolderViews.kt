@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BrowseLibraryFolder
import com.example.model.FolderItem
import com.example.model.MediaItem
import com.example.model.MediaKind
import com.example.model.ThumbnailCardStyle
import com.example.model.ViewDisplayMode
import com.example.ui.components.MediaCard
import com.example.ui.components.MediaGridSpacing
import com.example.ui.components.listThumbnailEdge
import com.example.ui.components.rememberGridZoomVisual
import com.example.ui.components.rememberMediaPinchZoomState
import com.example.util.VideoThumbnailView
import com.example.viewmodel.GridsPlayerUiState
import com.example.viewmodel.GridsPlayerViewModel

/** 文件夹库页面：收藏文件夹（SAF，标题右侧「添加文件夹」）+ 本地媒体文件夹 */
@Composable
fun FolderLibraryPage(
    viewModel: GridsPlayerViewModel,
    uiState: GridsPlayerUiState,
    kind: MediaKind,
    mediaFolders: List<FolderItem>,
    emptyText: String,
    onFolderClick: (FolderItem) -> Unit
) {
    val opened = uiState.openedBrowseFolder
    if (opened != null && opened.kind == kind) {
        BrowseFolderDetailView(viewModel = viewModel, uiState = uiState, folder = opened)
        return
    }

    val safFolders = uiState.browseLibraryFolders.filter { it.kind == kind }
    val unit = when (kind) {
        MediaKind.VIDEO -> "个视频"
        MediaKind.AUDIO -> "个音频"
        MediaKind.IMAGE -> "张图片"
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 收藏文件夹（通过 SAF 添加、应用内持久化）
        item(key = "saf_header") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "收藏文件夹",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { viewModel.requestAddFavoriteFolder(kind) },
                    modifier = Modifier.testTag("btn_add_folder")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("添加文件夹", fontSize = 13.sp)
                }
            }
        }
        if (safFolders.isEmpty()) {
            item(key = "saf_empty") {
                Text(
                    text = "暂无收藏文件夹",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        } else {
            items(safFolders, key = { "${it.treeUri}_${it.kind}" }) { folder ->
                SafFolderCard(viewModel = viewModel, folder = folder, unit = unit)
            }
        }

        // 本地文件夹（设备扫描结果）
        item(key = "local_header") {
            Text(
                text = "本地文件夹",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        if (mediaFolders.isEmpty()) {
            item(key = "local_empty") {
                Text(
                    text = emptyText,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        } else {
            items(mediaFolders, key = { it.path }) { folder ->
                MediaFolderCard(
                    folder = folder,
                    unit = unit,
                    onClick = { onFolderClick(folder) },
                    onWaterfallClick = { viewModel.startWaterfallForFolder(folder, kind) }
                )
            }
        }
    }
}

@Composable
private fun SafFolderCard(
    viewModel: GridsPlayerViewModel,
    folder: BrowseLibraryFolder,
    unit: String
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = { viewModel.openBrowseFolder(folder) },
                onLongClick = { viewModel.requestGridPlayForFolder(folder) }
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                val preview = folder.items.firstOrNull()
                if (preview != null) {
                    VideoThumbnailView(
                        uriString = preview.uri,
                        path = preview.path,
                        isVideo = preview.isVideo,
                        isImage = preview.isImage,
                        isImageAnimation = preview.isImageAnimation,
                        contentDescription = folder.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Default.Folder, contentDescription = null, tint = Color.White)
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folder.name,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = if (folder.isLoading) "正在加载…" else "${folder.items.size} $unit",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { viewModel.startWaterfallForSafFolder(folder) }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                    contentDescription = "瀑布流连播",
                    tint = MaterialTheme.colorScheme.secondary
                )
            }
            IconButton(onClick = { viewModel.removeFavoriteFolder(folder.treeUri, folder.kind) }) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "移除收藏",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MediaFolderCard(
    folder: FolderItem,
    unit: String,
    onClick: () -> Unit,
    onWaterfallClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(onClick = onClick, onLongClick = {})
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folder.name,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = folder.path,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "${folder.count} $unit",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(onClick = onWaterfallClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                    contentDescription = "瀑布流连播",
                    tint = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

/** SAF 收藏目录详情（按目录类型展示对应媒体） */
@Composable
fun BrowseFolderDetailView(
    viewModel: GridsPlayerViewModel,
    uiState: GridsPlayerUiState,
    folder: BrowseLibraryFolder
) {
    val unit = when (folder.kind) {
        MediaKind.VIDEO -> "个视频"
        MediaKind.AUDIO -> "个音频"
        MediaKind.IMAGE -> "张图片"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            IconButton(onClick = { viewModel.closeBrowseFolder() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
            Text(
                text = folder.name,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (folder.isLoading) "加载中…" else "${folder.items.size} $unit",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // 网格 / 列表缩略图连续缩放（松手后提交最近档位）
        val zoomState = rememberMediaPinchZoomState(
            // 列表 1–6 档等价于网格 3–8 列，两种模式共用列数档位
            currentTier = if (uiState.currentDisplayMode == ViewDisplayMode.GRID) {
                uiState.currentGridColumns
            } else {
                uiState.currentSubViewSettings.listTier + 2
            },
            tierRange = 3..8,
            onTierCommit = { columns ->
                viewModel.setZoomTier(
                    if (uiState.currentDisplayMode == ViewDisplayMode.GRID) {
                        columns
                    } else {
                        (columns - 2).coerceIn(1, 6)
                    }
                )
            }
        )

        // 内部卡片与当前选项卡的媒体库共用视图 / 排序 / 列数 / 媒体信息设置
        val displayMode = uiState.currentDisplayMode
        val sortOption = uiState.currentSortOption
        val cardStyle = uiState.currentThumbnailCardStyle

        val sortedItems = remember(folder.items, sortOption) {
            viewModel.sortMediaItems(folder.items, sortOption)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(zoomState.modifier)
                .clipToBounds()
        ) {
            if (displayMode == ViewDisplayMode.GRID) {
                val gridVisual = rememberGridZoomVisual(zoomState)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(gridVisual.columns),
                    contentPadding = PaddingValues(MediaGridSpacing),
                    horizontalArrangement = Arrangement.spacedBy(MediaGridSpacing),
                    verticalArrangement = Arrangement.spacedBy(MediaGridSpacing),
                    modifier = Modifier
                        .fillMaxSize()
                        .then(gridVisual.modifier())
                ) {
                    gridItems(sortedItems, key = { it.id }) { item ->
                        SafMediaCard(viewModel, uiState, item, displayMode, cardStyle, Modifier.fillMaxWidth())
                    }
                    if (folder.isLoading) {
                        item(key = "loading", span = { GridItemSpan(maxLineSpan) }) {
                            LoadingRow()
                        }
                    } else if (folder.hasMore) {
                        item(key = "load_more", span = { GridItemSpan(maxLineSpan) }) {
                            LoadMoreRow(viewModel)
                        }
                    }
                }
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val thumbSize = listThumbnailEdge(
                        availableWidth = this.maxWidth,
                        continuousColumns = zoomState.tier,
                        gridPadding = 6.dp,
                        gridSpacing = 4.dp
                    )
                    LazyColumn(
                        contentPadding = PaddingValues(MediaGridSpacing),
                        verticalArrangement = Arrangement.spacedBy(MediaGridSpacing),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(sortedItems, key = { it.id }) { item ->
                            SafMediaCard(
                                viewModel, uiState, item, displayMode, cardStyle,
                                Modifier.fillMaxWidth(), thumbSize, zoomState.tier - 2f
                            )
                        }
                        if (folder.isLoading) {
                            item(key = "loading") { LoadingRow() }
                        } else if (folder.hasMore) {
                            item(key = "load_more") { LoadMoreRow(viewModel) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SafMediaCard(
    viewModel: GridsPlayerViewModel,
    uiState: GridsPlayerUiState,
    item: MediaItem,
    displayMode: ViewDisplayMode,
    cardStyle: ThumbnailCardStyle,
    modifier: Modifier,
    listThumbnailSize: androidx.compose.ui.unit.Dp = 50.dp,
    listTier: Float = 1f
) {
    val selected = uiState.selectedMediaIds.contains(item.id)
    MediaCard(
        media = item,
        displayMode = displayMode,
        thumbnailCardStyle = cardStyle,
        thumbnailCrop = uiState.currentThumbnailCrop,
        isSelectionMode = uiState.isSelectionMode,
        isSelected = selected,
        onClick = {
            if (uiState.isSelectionMode && !uiState.isSelectingVideoForSlot) {
                viewModel.toggleMediaSelection(item.id)
            } else {
                viewModel.openOrAssignMedia(item)
            }
        },
        onLongClick = {
            if (!uiState.isSelectingVideoForSlot) {
                viewModel.toggleSelectionMode(true)
                viewModel.toggleMediaSelection(item.id)
            }
        },
        modifier = modifier,
        listThumbnailSize = listThumbnailSize,
        listTier = listTier
    )
}

@Composable
private fun LoadingRow() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text("正在加载目录内容…", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LoadMoreRow(viewModel: GridsPlayerViewModel) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        Button(onClick = { viewModel.loadMoreOpenedFolder() }) {
            Text("加载更多", fontSize = 12.sp)
        }
    }
}
