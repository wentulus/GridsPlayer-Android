@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PhotoLibrary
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.FolderItem
import com.example.model.MediaItem
import com.example.model.MediaKind
import com.example.model.Playlist
import com.example.model.SubTab
import com.example.model.ViewDisplayMode
import com.example.ui.components.MediaCard
import com.example.ui.components.MediaGridSpacing
import com.example.ui.components.listThumbnailEdge
import com.example.ui.components.pagerChainBoundary
import com.example.ui.components.rememberGridZoomVisual
import com.example.ui.components.rememberMediaPinchZoomState
import com.example.viewmodel.GridsPlayerUiState
import com.example.viewmodel.GridsPlayerViewModel
import com.example.viewmodel.toMediaItem
import kotlinx.coroutines.launch

@Composable
fun ImageTabScreen(
    viewModel: GridsPlayerViewModel,
    uiState: GridsPlayerUiState,
    modifier: Modifier = Modifier
) {
    var showNewPlaylistDialog by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    val pageCount = SubTab.entries.size
    val pagerState = rememberPagerState(
        initialPage = uiState.imageSubTab.ordinal.coerceIn(0, pageCount - 1),
        pageCount = { pageCount }
    )
    val currentPage = pagerState.currentPage

    LaunchedEffect(uiState.imageSubTab) {
        val target = uiState.imageSubTab.ordinal.coerceIn(0, pageCount - 1)
        if (pagerState.currentPage != target) {
            pagerState.scrollToPage(target)
        }
    }
    LaunchedEffect(pagerState.currentPage) {
        val sub = SubTab.entries.getOrElse(pagerState.currentPage) { SubTab.FILES }
        if (uiState.imageSubTab != sub) viewModel.selectImageSubTab(sub)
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
                        "正在为分屏窗口 #$slotNum 选择媒体",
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
                    viewModel.selectImageSubTab(SubTab.FILES)
                },
                text = {
                    Text(
                        "图片 (${uiState.images.size})",
                        fontWeight = if (currentPage == 0) FontWeight.Bold else FontWeight.Normal
                    )
                }
            )
            Tab(
                selected = currentPage == 1,
                onClick = {
                    coroutineScope.launch { pagerState.animateScrollToPage(1) }
                    viewModel.selectImageSubTab(SubTab.FOLDERS)
                },
                text = {
                    Text(
                        "图片文件夹 (${uiState.imageFolders.size})",
                        fontWeight = if (currentPage == 1) FontWeight.Bold else FontWeight.Normal
                    )
                }
            )
        }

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
                    text = "已选 ${uiState.selectedMediaIds.size} 张图片",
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
                    )
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("删除")
                }
                Button(
                    onClick = { viewModel.requestGridPlayForSelection() },
                    enabled = uiState.selectedMediaIds.isNotEmpty()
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
                    0 -> ImageFilesView(viewModel = viewModel, uiState = uiState)
                    1 -> {
                        if (uiState.selectedFolder != null) {
                            ImageFolderDetailView(
                                folder = uiState.selectedFolder,
                                viewModel = viewModel,
                                uiState = uiState
                            )
                        } else {
                            FolderLibraryPage(
                                viewModel = viewModel,
                                uiState = uiState,
                                kind = MediaKind.IMAGE,
                                mediaFolders = uiState.imageFolders,
                                emptyText = "未找到包含图片的文件夹",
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
            title = { Text("新建图片播放列表") },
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
                            viewModel.createPlaylist(
                                newName.trim(),
                                isVideo = false,
                                mediaKind = MediaKind.IMAGE
                            )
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
private fun ImageFilesView(
    viewModel: GridsPlayerViewModel,
    uiState: GridsPlayerUiState
) {
    // 列表内容只在数据源/子页/排序变化时重算：连续缩放与选中操作不会触发全量筛选 / 排序
    val images = remember(
        uiState.imageSubTab,
        uiState.openedBrowseFolder,
        uiState.selectedPlaylist,
        uiState.selectedFolder,
        uiState.currentSortOption,
        uiState.images
    ) { viewModel.getCurrentMediaList().filter { it.isImage } }

    if (images.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Default.PhotoLibrary,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "暂无图片文件",
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(onClick = { viewModel.refreshImages(showToast = true) }) {
                    Text("重新加载图片")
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
                    gridItems(images, key = { it.id }) { image ->
                        val isSelected = uiState.selectedMediaIds.contains(image.id)
                        MediaCard(
                            media = image,
                            displayMode = ViewDisplayMode.GRID,
                            thumbnailCardStyle = uiState.currentThumbnailCardStyle,
                            thumbnailCrop = uiState.currentThumbnailCrop,
                            isSelectionMode = uiState.isSelectionMode,
                            isSelected = isSelected,
                            onClick = {
                                if (uiState.isSelectingVideoForSlot && uiState.slotTargetForNewVideo != null) {
                                    viewModel.assignMediaToSlot(uiState.slotTargetForNewVideo, image)
                                } else if (uiState.isSelectionMode) {
                                    viewModel.toggleMediaSelection(image.id)
                                } else {
                                    viewModel.startWaterfallMode(image)
                                }
                            },
                            onLongClick = {
                                if (!uiState.isSelectingVideoForSlot) {
                                    viewModel.toggleSelectionMode(true)
                                    viewModel.toggleMediaSelection(image.id)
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
                        gridPadding = 1.dp
                    )
                    LazyColumn(
                        contentPadding = PaddingValues(MediaGridSpacing),
                        verticalArrangement = Arrangement.spacedBy(MediaGridSpacing),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(images, key = { it.id }) { image ->
                            val isSelected = uiState.selectedMediaIds.contains(image.id)
                            MediaCard(
                                media = image,
                                displayMode = ViewDisplayMode.LIST,
                                thumbnailCardStyle = uiState.currentThumbnailCardStyle,
                            thumbnailCrop = uiState.currentThumbnailCrop,
                                isSelectionMode = uiState.isSelectionMode,
                                isSelected = isSelected,
                                listThumbnailSize = thumbSize,
                                listTier = zoomState.tier - 2f,
                                onClick = {
                                    if (uiState.isSelectingVideoForSlot && uiState.slotTargetForNewVideo != null) {
                                        viewModel.assignMediaToSlot(uiState.slotTargetForNewVideo, image)
                                    } else if (uiState.isSelectionMode) {
                                        viewModel.toggleMediaSelection(image.id)
                                    } else {
                                        viewModel.startWaterfallMode(image)
                                    }
                                },
                                onLongClick = {
                                    if (!uiState.isSelectingVideoForSlot) {
                                        viewModel.toggleSelectionMode(true)
                                        viewModel.toggleMediaSelection(image.id)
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
private fun ImageFolderDetailView(
    folder: FolderItem,
    viewModel: GridsPlayerViewModel,
    uiState: GridsPlayerUiState
) {
    // 列表内容只在图片数据或排序变化时重算
    val folderImages = remember(folder.path, uiState.images, uiState.currentSortOption) {
        viewModel.sortMediaItems(
            uiState.images.filter { it.folderPath == folder.path },
            uiState.currentSortOption
        )
    }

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
                    text = "${folderImages.size} 张图片",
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
                    gridItems(folderImages, key = { it.id }) { image ->
                        val isSelected = uiState.selectedMediaIds.contains(image.id)
                        MediaCard(
                            media = image,
                            displayMode = ViewDisplayMode.GRID,
                            thumbnailCardStyle = uiState.currentThumbnailCardStyle,
                            thumbnailCrop = uiState.currentThumbnailCrop,
                            isSelectionMode = uiState.isSelectionMode,
                            isSelected = isSelected,
                            onClick = {
                                if (uiState.isSelectingVideoForSlot && uiState.slotTargetForNewVideo != null) {
                                    viewModel.assignMediaToSlot(uiState.slotTargetForNewVideo, image)
                                } else if (uiState.isSelectionMode) {
                                    viewModel.toggleMediaSelection(image.id)
                                } else {
                                    viewModel.startWaterfallMode(image)
                                }
                            },
                            onLongClick = {
                                if (!uiState.isSelectingVideoForSlot) {
                                    viewModel.toggleSelectionMode(true)
                                    viewModel.toggleMediaSelection(image.id)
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
                        items(folderImages, key = { it.id }) { image ->
                            val isSelected = uiState.selectedMediaIds.contains(image.id)
                            MediaCard(
                                media = image,
                                displayMode = ViewDisplayMode.LIST,
                                thumbnailCardStyle = uiState.currentThumbnailCardStyle,
                            thumbnailCrop = uiState.currentThumbnailCrop,
                                isSelectionMode = uiState.isSelectionMode,
                                isSelected = isSelected,
                                listThumbnailSize = thumbSize,
                                listTier = zoomState.tier - 2f,
                                onClick = {
                                    if (uiState.isSelectingVideoForSlot && uiState.slotTargetForNewVideo != null) {
                                        viewModel.assignMediaToSlot(uiState.slotTargetForNewVideo, image)
                                    } else if (uiState.isSelectionMode) {
                                        viewModel.toggleMediaSelection(image.id)
                                    } else {
                                        viewModel.startWaterfallMode(image)
                                    }
                                },
                                onLongClick = {
                                    if (!uiState.isSelectingVideoForSlot) {
                                        viewModel.toggleSelectionMode(true)
                                        viewModel.toggleMediaSelection(image.id)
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
private fun ImagePlaylistDetailView(
    playlist: Playlist,
    viewModel: GridsPlayerViewModel,
    uiState: GridsPlayerUiState
) {
    val items = playlist.items.map { it.toMediaItem() }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 8.dp, vertical = 8.dp)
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
                    text = "${items.size} 张图片",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(uiState.currentGridColumns),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(4.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            gridItems(items, key = { it.id }) { item ->
                MediaCard(
                    media = item,
                    displayMode = ViewDisplayMode.GRID,
                    thumbnailCardStyle = uiState.currentThumbnailCardStyle,
                            thumbnailCrop = uiState.currentThumbnailCrop,
                    isSelectionMode = false,
                    isSelected = false,
                    onClick = {
                        if (uiState.isSelectingVideoForSlot && uiState.slotTargetForNewVideo != null) {
                            viewModel.assignMediaToSlot(uiState.slotTargetForNewVideo, item)
                        } else {
                            viewModel.startWaterfallMode(item)
                        }
                    },
                    onLongClick = {}
                )
            }
        }
    }
}

@Composable
private fun ImagePlaylistsView(
    playlists: List<Playlist>,
    onPlaylistClick: (Playlist) -> Unit,
    onCreatePlaylistClick: () -> Unit,
    onRenamePlaylist: (Playlist, String) -> Unit,
    onDeletePlaylist: (String) -> Unit
) {
    var editingPlaylist by remember { mutableStateOf<Playlist?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = "图片播放列表",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = onCreatePlaylistClick) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("新建")
            }
        }

        if (playlists.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "暂无图片播放列表",
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(playlists, key = { it.id }) { playlist ->
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .combinedClickable(
                                onClick = { onPlaylistClick(playlist) },
                                onLongClick = { editingPlaylist = playlist }
                            )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playlist.name,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${playlist.items.size} 张图片",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { editingPlaylist = playlist }) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "重命名",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onDeletePlaylist(playlist.id) }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "删除",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val target = editingPlaylist
    if (target != null) {
        var newName by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { editingPlaylist = null },
            title = { Text("重命名播放列表") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newName.isNotBlank()) onRenamePlaylist(target, newName.trim())
                        editingPlaylist = null
                    }
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingPlaylist = null }) {
                    Text("取消")
                }
            }
        )
    }
}
