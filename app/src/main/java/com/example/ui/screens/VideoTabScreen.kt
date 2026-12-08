package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import com.example.util.VideoThumbnailView
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.FolderItem
import com.example.model.MediaItem
import com.example.model.MediaKind
import com.example.model.Playlist
import com.example.model.PresetGridLayouts
import com.example.model.SubTab
import com.example.model.ViewDisplayMode
import com.example.ui.components.MediaCard
import com.example.ui.components.MediaGridSpacing
import com.example.ui.components.formatDuration
import com.example.ui.components.listThumbnailEdge
import com.example.ui.components.pagerChainBoundary
import com.example.ui.components.rememberGridZoomVisual
import com.example.ui.components.rememberMediaPinchZoomState
import com.example.viewmodel.GridsPlayerUiState
import com.example.viewmodel.GridsPlayerViewModel
import com.example.viewmodel.toMediaItem
import kotlinx.coroutines.launch

@Composable
fun VideoTabScreen(
    viewModel: GridsPlayerViewModel,
    uiState: GridsPlayerUiState,
    modifier: Modifier = Modifier
) {
    var showNewPlaylistDialog by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    val pageCount = SubTab.entries.size
    val pagerState = rememberPagerState(
        initialPage = uiState.videoSubTab.ordinal.coerceIn(0, pageCount - 1),
        pageCount = { pageCount }
    )
    val currentPage = pagerState.currentPage

    // 外部（底部导航 / 跨选项卡链）改变子页时同步分页
    LaunchedEffect(uiState.videoSubTab) {
        val target = uiState.videoSubTab.ordinal.coerceIn(0, pageCount - 1)
        if (pagerState.currentPage != target) {
            pagerState.scrollToPage(target)
        }
    }
    LaunchedEffect(pagerState.currentPage) {
        val sub = SubTab.entries.getOrElse(pagerState.currentPage) { SubTab.FILES }
        if (uiState.videoSubTab != sub) viewModel.selectVideoSubTab(sub)
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (uiState.isSelectingVideoForSlot) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Icon(
                        Icons.Default.GridView,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val slotNum = (uiState.slotTargetForNewVideo ?: 0) + 1
                    Text(
                        "正在为分屏窗口 #$slotNum 选择视频",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { viewModel.dismissVideoPickerForSlot() }) {
                        Text("取消")
                    }
                }
            }
        }

        // 二级选项卡：媒体库 (All Videos) | 文件夹库 (Folders)
        TabRow(
            selectedTabIndex = currentPage,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth()
        ) {
            Tab(
                selected = currentPage == 0,
                onClick = {
                    coroutineScope.launch { pagerState.animateScrollToPage(0) }
                    viewModel.selectVideoSubTab(SubTab.FILES)
                },
                text = {
                    Text(
                        "视频 (${uiState.videos.size})",
                        fontWeight = if (currentPage == 0) FontWeight.Bold else FontWeight.Normal
                    )
                },
                modifier = Modifier.testTag("video_subtab_files")
            )
            Tab(
                selected = currentPage == 1,
                onClick = {
                    coroutineScope.launch { pagerState.animateScrollToPage(1) }
                    viewModel.selectVideoSubTab(SubTab.FOLDERS)
                },
                text = {
                    Text(
                        "视频文件夹 (${uiState.videoFolders.size})",
                        fontWeight = if (currentPage == 1) FontWeight.Bold else FontWeight.Normal
                    )
                },
                modifier = Modifier.testTag("video_subtab_folders")
            )
        }

        // Selection Action Bar when multiple videos selected
        if (uiState.isSelectionMode) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                IconButton(onClick = { viewModel.clearSelection() }) {
                    Icon(Icons.Default.Close, contentDescription = "取消选择")
                }
                Text(
                    text = "已选 ${uiState.selectedMediaIds.size} 个视频",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { viewModel.requestDeleteSelected() },
                    enabled = uiState.selectedMediaIds.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    modifier = Modifier.testTag("btn_delete_selection")
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("删除")
                }
                Button(
                    onClick = { viewModel.requestGridPlayForSelection() },
                    enabled = uiState.selectedMediaIds.isNotEmpty(),
                    modifier = Modifier.testTag("btn_grid_play_selection")
                ) {
                    Icon(Icons.Default.GridView, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("网格播放")
                }
            }
        }

        // 左右划动切换子页；到达首 / 尾页后继续外划切入相邻选项卡
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pagerChainBoundary(
                    pagerState = pagerState,
                    pageCount = pageCount,
                    onForward = { viewModel.switchTabInChain(true) },
                    onBackward = { viewModel.switchTabInChain(false) }
                )
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (page) {
                    0 -> {
                        VideoFilesView(
                            viewModel = viewModel,
                            uiState = uiState
                        )
                    }
                    1 -> {
                        if (uiState.selectedFolder != null) {
                            FolderDetailView(
                                folder = uiState.selectedFolder,
                                viewModel = viewModel,
                                uiState = uiState
                            )
                        } else {
                            FolderLibraryPage(
                                viewModel = viewModel,
                                uiState = uiState,
                                kind = MediaKind.VIDEO,
                                mediaFolders = uiState.videoFolders,
                                emptyText = "未找到包含视频的文件夹",
                                onFolderClick = { viewModel.openFolder(it) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNewPlaylistDialog) {
        var newName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewPlaylistDialog = false },
            title = { Text("新建视频播放列表") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("播放列表名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newName.isNotBlank()) {
                            viewModel.createPlaylist(newName.trim(), isVideo = true)
                            showNewPlaylistDialog = false
                        }
                    }
                ) {
                    Text("创建")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewPlaylistDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
fun VideoFilesView(
    viewModel: GridsPlayerViewModel,
    uiState: GridsPlayerUiState
) {
    // 只在数据源/子页/排序变化时重算，避免选中、缩放等重组触发全量排序
    val currentVideos = remember(
        uiState.videoSubTab,
        uiState.openedBrowseFolder,
        uiState.selectedFolder,
        uiState.currentSortOption,
        uiState.videos
    ) { viewModel.getCurrentMediaList().filter { it.isVideo } }

    if (currentVideos.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Default.VideoLibrary,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "暂无视频文件",
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(onClick = { viewModel.refreshVideos(showToast = true) }) {
                    Text("重新加载视频")
                }
            }
        }
    } else {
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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(zoomState.modifier)
                .clipToBounds()
        ) {
            Box(
                modifier = Modifier.fillMaxSize()
            ) {
                if (uiState.currentDisplayMode == ViewDisplayMode.GRID) {
                    val gridVisual = rememberGridZoomVisual(zoomState)
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(gridVisual.columns),
                        horizontalArrangement = Arrangement.spacedBy(MediaGridSpacing),
                        verticalArrangement = Arrangement.spacedBy(MediaGridSpacing),
                        contentPadding = PaddingValues(MediaGridSpacing),
                        modifier = Modifier
                            .fillMaxSize()
                            .then(gridVisual.modifier())
                    ) {
                        items(currentVideos, key = { it.id }) { video ->
                            val isSelected = uiState.selectedMediaIds.contains(video.id)
                            MediaCard(
                                media = video,
                                displayMode = ViewDisplayMode.GRID,
                                thumbnailCardStyle = uiState.currentThumbnailCardStyle,
                                thumbnailCrop = uiState.currentThumbnailCrop,
                                isSelectionMode = uiState.isSelectionMode,
                                isSelected = isSelected,
                                onClick = {
                                    if (uiState.isSelectingVideoForSlot && uiState.slotTargetForNewVideo != null) {
                                        viewModel.assignMediaToSlot(uiState.slotTargetForNewVideo, video)
                                    } else if (uiState.isSelectionMode) {
                                        viewModel.toggleMediaSelection(video.id)
                                    } else {
                                        viewModel.startSinglePlayback(video)
                                    }
                                },
                                onLongClick = {
                                    if (!uiState.isSelectingVideoForSlot) {
                                        viewModel.toggleSelectionMode(true)
                                        viewModel.toggleMediaSelection(video.id)
                                    }
                                }
                            )
                        }
                    }
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val thumbSize = listThumbnailEdge(
                            availableWidth = this.maxWidth,
                            continuousColumns = zoomState.tier
                        )
                        LazyColumn(
                            contentPadding = PaddingValues(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(currentVideos, key = { it.id }) { video ->
                                val isSelected = uiState.selectedMediaIds.contains(video.id)
                                MediaCard(
                                    media = video,
                                    displayMode = ViewDisplayMode.LIST,
                                    thumbnailCardStyle = uiState.currentThumbnailCardStyle,
                                thumbnailCrop = uiState.currentThumbnailCrop,
                                    isSelectionMode = uiState.isSelectionMode,
                                    isSelected = isSelected,
                                    listThumbnailSize = thumbSize,
                                    listTier = zoomState.tier - 2f,
                                    onClick = {
                                        if (uiState.isSelectingVideoForSlot && uiState.slotTargetForNewVideo != null) {
                                            viewModel.assignMediaToSlot(uiState.slotTargetForNewVideo, video)
                                        } else if (uiState.isSelectionMode) {
                                            viewModel.toggleMediaSelection(video.id)
                                        } else {
                                            viewModel.startSinglePlayback(video)
                                        }
                                    },
                                    onLongClick = {
                                        if (!uiState.isSelectingVideoForSlot) {
                                            viewModel.toggleSelectionMode(true)
                                            viewModel.toggleMediaSelection(video.id)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VideoFoldersView(
    folders: List<FolderItem>,
    onFolderClick: (FolderItem) -> Unit
) {
    if (folders.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text("未找到包含视频的文件夹", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        LazyColumn(
            contentPadding = PaddingValues(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(folders, key = { it.path }) { folder ->
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onFolderClick(folder) }
                        .testTag("folder_card_${folder.name}")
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
                                text = "${folder.count} 个视频",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FolderDetailView(
    folder: FolderItem,
    viewModel: GridsPlayerViewModel,
    uiState: GridsPlayerUiState
) {
    val folderVideos = viewModel.sortMediaItems(
        uiState.videos.filter { it.folderPath == folder.path },
        uiState.currentSortOption
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            IconButton(onClick = { viewModel.closeFolder() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folder.name,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${folderVideos.size} 个视频",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(zoomState.modifier)
                .clipToBounds()
        ) {
            if (uiState.currentDisplayMode == ViewDisplayMode.GRID) {
                val gridVisual = rememberGridZoomVisual(zoomState)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(gridVisual.columns),
                    horizontalArrangement = Arrangement.spacedBy(MediaGridSpacing),
                    verticalArrangement = Arrangement.spacedBy(MediaGridSpacing),
                    contentPadding = PaddingValues(MediaGridSpacing),
                    modifier = Modifier
                        .fillMaxSize()
                        .then(gridVisual.modifier())
                ) {
                    items(folderVideos, key = { it.id }) { video ->
                        MediaCard(
                            media = video,
                            displayMode = ViewDisplayMode.GRID,
                            thumbnailCardStyle = uiState.currentThumbnailCardStyle,
                                thumbnailCrop = uiState.currentThumbnailCrop,
                            isSelectionMode = uiState.isSelectionMode,
                            isSelected = uiState.selectedMediaIds.contains(video.id),
                            onClick = {
                                if (uiState.isSelectingVideoForSlot && uiState.slotTargetForNewVideo != null) {
                                    viewModel.assignMediaToSlot(uiState.slotTargetForNewVideo, video)
                                } else if (uiState.isSelectionMode) {
                                    viewModel.toggleMediaSelection(video.id)
                                } else {
                                    viewModel.startSinglePlayback(video)
                                }
                            },
                            onLongClick = {
                                if (!uiState.isSelectingVideoForSlot) {
                                    viewModel.toggleSelectionMode(true)
                                    viewModel.toggleMediaSelection(video.id)
                                }
                            }
                        )
                    }
                }
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val thumbSize = listThumbnailEdge(
                        availableWidth = this.maxWidth,
                        continuousColumns = zoomState.tier,
                        gridPadding = 6.dp
                    )
                    LazyColumn(
                        contentPadding = PaddingValues(MediaGridSpacing),
                        verticalArrangement = Arrangement.spacedBy(MediaGridSpacing),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(folderVideos, key = { it.id }) { video ->
                            MediaCard(
                                media = video,
                                displayMode = ViewDisplayMode.LIST,
                                thumbnailCardStyle = uiState.currentThumbnailCardStyle,
                                thumbnailCrop = uiState.currentThumbnailCrop,
                                isSelectionMode = uiState.isSelectionMode,
                                isSelected = uiState.selectedMediaIds.contains(video.id),
                                listThumbnailSize = thumbSize,
                                listTier = zoomState.tier - 2f,
                                onClick = {
                                    if (uiState.isSelectingVideoForSlot && uiState.slotTargetForNewVideo != null) {
                                        viewModel.assignMediaToSlot(uiState.slotTargetForNewVideo, video)
                                    } else if (uiState.isSelectionMode) {
                                        viewModel.toggleMediaSelection(video.id)
                                    } else {
                                        viewModel.startSinglePlayback(video)
                                    }
                                },
                                onLongClick = {
                                    if (!uiState.isSelectingVideoForSlot) {
                                        viewModel.toggleSelectionMode(true)
                                        viewModel.toggleMediaSelection(video.id)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VideoPlaylistsView(
    playlists: List<Playlist>,
    onPlaylistClick: (Playlist) -> Unit,
    onCreatePlaylistClick: () -> Unit,
    onRenamePlaylist: (Playlist, String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onWaterfallPlay: (Playlist) -> Unit = {}
) {
    var playlistToRename by remember { mutableStateOf<Playlist?>(null) }
    var renameInput by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = "视频播放列表",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = onCreatePlaylistClick,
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
                Text("暂无播放列表，点击右上角新建", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(playlists, key = { it.id }) { pl ->
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onPlaylistClick(pl) }
                            .testTag("playlist_card_${pl.id}")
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
                                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pl.name,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                val abCount = pl.items.count { it.loopA != null && it.loopB != null }
                                val layoutDesc = if (!pl.layoutId.isNullOrBlank()) " • 含分屏网格布局" else ""
                                Text(
                                    text = if (abCount > 0) "${pl.items.size} 个视频 • $abCount 个A-B循环$layoutDesc" else "${pl.items.size} 个视频$layoutDesc",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            val canWaterfall = pl.items.isNotEmpty() && pl.items.none { (it.loopA != null && it.loopB != null) || !it.layoutId.isNullOrBlank() || it.slotMediaUris.size > 1 }
                            IconButton(
                                onClick = { onWaterfallPlay(pl) },
                                enabled = canWaterfall
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                                    contentDescription = "瀑布流连播",
                                    tint = if (canWaterfall) MaterialTheme.colorScheme.secondary else Color.Gray.copy(alpha = 0.4f)
                                )
                            }
                            IconButton(onClick = {
                                playlistToRename = pl
                                renameInput = pl.name
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = "重命名", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = {
                                onDeletePlaylist(pl.id)
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "删除", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    playlistToRename?.let { pl ->
        AlertDialog(
            onDismissRequest = { playlistToRename = null },
            title = { Text("重命名播放列表") },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("播放列表名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (renameInput.isNotBlank()) {
                            onRenamePlaylist(pl, renameInput.trim())
                            playlistToRename = null
                        }
                    }
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { playlistToRename = null }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
fun PlaylistDetailView(
    playlist: Playlist,
    viewModel: GridsPlayerViewModel,
    uiState: GridsPlayerUiState
) {
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameInput by remember { mutableStateOf(playlist.name) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            IconButton(onClick = { viewModel.closePlaylist() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${playlist.items.size} 个项目",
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
                Text("列表中无视频", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(playlist.items, key = { it.id }) { item ->
                    Card(
                        shape = RectangleShape,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                            .clickable {
                                viewModel.playPlaylistItem(item)
                            }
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
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (!item.layoutId.isNullOrBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "分屏布局 (${item.slotMediaTitles.size} 个视频)",
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    } else if (item.loopA != null && item.loopB != null) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "A-B 循环 (${formatDuration(item.loopA)} - ${formatDuration(item.loopB)})",
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.tertiary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = formatDuration(item.durationMs),
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            IconButton(onClick = { viewModel.removeItemFromPlaylist(playlist.id, item.id) }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "从列表移除",
                                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("重命名播放列表") },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("新名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (renameInput.isNotBlank()) {
                            viewModel.renamePlaylist(playlist.id, renameInput.trim())
                            showRenameDialog = false
                        }
                    }
                ) {
                    Text("确认")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}
