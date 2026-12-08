package com.example

import android.Manifest
import android.net.Uri
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.model.NavigationTab
import com.example.ui.components.GridLayoutSelectorDialog
import com.example.ui.components.GridBottomNavBar
import com.example.ui.components.GridTopAppBar
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AudioTabScreen
import com.example.ui.screens.BrowseTabScreen
import com.example.ui.screens.GridTabScreen
import com.example.ui.screens.ImageTabScreen
import com.example.ui.screens.ImageViewerScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.VideoTabScreen
import com.example.ui.screens.WaterfallScreen
import com.example.ui.theme.GridsPlayerTheme
import com.example.viewmodel.GridsPlayerViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: GridsPlayerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val uiState by viewModel.uiState.collectAsState()

            // Handle back navigation step by step
            BackHandler(enabled = true) {
                val handled = viewModel.handleBackPressed()
                if (!handled) {
                    finish()
                }
            }

            // Permissions launcher
            var hasPartialAccess by remember { mutableStateOf(hasPartialVisualAccess()) }
            var canReadMedia by remember { mutableStateOf(hasMediaAccess()) }
            // 关于页：仅在用户主动点击溢出菜单中的「关于」时展示
            var showAbout by remember { mutableStateOf(false) }
            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { _ ->
                // 部分授权场景下 READ_MEDIA_VIDEO 仍为拒绝，不能据此视为无权限：重新计算并刷新 MediaStore
                hasPartialAccess = hasPartialVisualAccess()
                val access = hasMediaAccess()
                canReadMedia = access
                if (!access) {
                    Toast.makeText(
                        this@MainActivity,
                        "未授予媒体权限，可在系统设置中开启",
                        Toast.LENGTH_LONG
                    ).show()
                }
                // 权限授予属于进入流程，保留一次全量加载，但不重复弹提示
                viewModel.refreshMedia(showToast = false)
            }

            // MediaStore 系统删除确认框：用户同意后才删除
            val deleteRequestLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartIntentSenderForResult()
            ) { result ->
                viewModel.onMediaDeleteResult(result.resultCode == Activity.RESULT_OK)
            }
            val pendingDeleteIntent by viewModel.pendingDeleteIntent.collectAsState()
            LaunchedEffect(pendingDeleteIntent) {
                val intentSender = pendingDeleteIntent ?: return@LaunchedEffect
                try {
                    deleteRequestLauncher.launch(
                        IntentSenderRequest.Builder(intentSender).build()
                    )
                    viewModel.onDeleteIntentLaunched()
                } catch (e: Exception) {
                    e.printStackTrace()
                    viewModel.onMediaDeleteResult(false)
                }
            }

            // 收藏页「添加文件夹」：系统目录选择器（持久化只读权限）
            val addFavoriteTreeLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocumentTree()
            ) { uri ->
                viewModel.onFavoriteTreePicked(uri)
            }
            val addFavoriteTreeRequested by viewModel.addFavoriteTreeRequest.collectAsState()
            LaunchedEffect(addFavoriteTreeRequested) {
                if (addFavoriteTreeRequested) {
                    // 尽量定位到内置存储根目录；部分机型仍会恢复上次位置，属已知限制
                    val rootUri = Uri.parse("content://com.android.externalstorage.documents/root/primary")
                    try {
                        addFavoriteTreeLauncher.launch(rootUri)
                    } catch (e: Exception) {
                        addFavoriteTreeLauncher.launch(null)
                    }
                    viewModel.consumeAddFavoriteTreeRequest()
                }
            }

            LaunchedEffect(Unit) {
                // Android 14 部分授权：已能读取用户选中的媒体，不再每次启动重复弹权限
                if (hasPartialVisualAccess()) {
                    hasPartialAccess = true
                    return@LaunchedEffect
                }
                val permissionsToRequest = mutableListOf<String>()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.READ_MEDIA_VIDEO)
                        != PackageManager.PERMISSION_GRANTED) {
                        permissionsToRequest.add(Manifest.permission.READ_MEDIA_VIDEO)
                    }
                    if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.READ_MEDIA_IMAGES)
                        != PackageManager.PERMISSION_GRANTED) {
                        permissionsToRequest.add(Manifest.permission.READ_MEDIA_IMAGES)
                    }
                    if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.READ_MEDIA_AUDIO)
                        != PackageManager.PERMISSION_GRANTED) {
                        permissionsToRequest.add(Manifest.permission.READ_MEDIA_AUDIO)
                    }
                    // Android 14：一并申请部分授权权限，系统才会提供「选择部分照片/视频」入口
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        permissionsToRequest.add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                    }
                } else {
                    if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.READ_EXTERNAL_STORAGE)
                        != PackageManager.PERMISSION_GRANTED) {
                        permissionsToRequest.add(Manifest.permission.READ_EXTERNAL_STORAGE)
                    }
                    // Android 10 及以下删除媒体需要写权限（11+ 走 MediaStore.createDeleteRequest）
                    if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q &&
                        ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        != PackageManager.PERMISSION_GRANTED) {
                        permissionsToRequest.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    }
                }
                if (permissionsToRequest.isNotEmpty()) {
                    permissionLauncher.launch(permissionsToRequest.toTypedArray())
                }
            }

            // 回前台只更新部分授权状态，不再全量重扫媒体库
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        hasPartialAccess = hasPartialVisualAccess()
                        // 在系统设置中授权或撤销后回到前台：权限状态变化时重新扫描媒体库
                        val access = hasMediaAccess()
                        if (access != canReadMedia) {
                            canReadMedia = access
                            viewModel.refreshMedia(showToast = false)
                        }
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            GridsPlayerTheme(
                themeMode = uiState.currentTheme,
                displayMode = uiState.displayMode
            ) {
                if (uiState.isPlayingState) {
                    // Playback State
                    if (uiState.isImageWaterfall) {
                        ImageViewerScreen(
                            viewModel = viewModel,
                            uiState = uiState
                        )
                    } else if (uiState.isWaterfallMode) {
                        WaterfallScreen(
                            viewModel = viewModel,
                            uiState = uiState
                        )
                    } else {
                        PlayerScreen(
                            viewModel = viewModel,
                            uiState = uiState
                        )
                    }
                } else {
                    // Browsing & Management State
                    Scaffold(
                        topBar = {
                            GridTopAppBar(
                                onReturnToPlayingClick = { viewModel.resumePlaybackScreen() },
                                onWaterfallClick = { viewModel.startWaterfallMode() },
                                currentTheme = uiState.currentTheme,
                                onThemeSelect = { viewModel.setTheme(it) },
                                displayMode = uiState.displayMode,
                                onDisplayModeSelect = { viewModel.setDisplayMode(it) },
                                thumbnailCardStyle = uiState.currentThumbnailCardStyle,
                                thumbnailCrop = uiState.currentThumbnailCrop,
                                currentDisplayMode = uiState.currentDisplayMode,
                                currentSortOption = uiState.currentSortOption,
                                onViewSettingsChange = { mode, sort, showInfo, crop ->
                                    viewModel.setViewSettingsForCurrentTab(mode, sort, showInfo, crop)
                                },
                                onRefreshMedia = { viewModel.refreshMedia() },
                                onAboutClick = { showAbout = true },
                                isWaterfallEnabled = viewModel.isWaterfallAvailable()
                            )
                        },
                        bottomBar = {
                            GridBottomNavBar(
                                currentTab = uiState.currentTab,
                                onTabSelected = { viewModel.selectTab(it) }
                            )
                        },
                        modifier = Modifier.fillMaxSize()
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .background(MaterialTheme.colorScheme.background)
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                if (hasPartialAccess &&
                                    (uiState.currentTab == NavigationTab.VIDEO ||
                                        uiState.currentTab == NavigationTab.IMAGES ||
                                        uiState.currentTab == NavigationTab.AUDIO)
                                ) {
                                    PartialMediaAccessBanner(
                                        onReselect = {
                                            val perms = mutableListOf(
                                                Manifest.permission.READ_MEDIA_VIDEO,
                                                Manifest.permission.READ_MEDIA_IMAGES
                                            )
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                                perms.add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                                            }
                                            permissionLauncher.launch(perms.toTypedArray())
                                        }
                                    )
                                }
                                Box(modifier = Modifier.weight(1f)) {
                                    when (uiState.currentTab) {
                                        NavigationTab.VIDEO -> VideoTabScreen(viewModel = viewModel, uiState = uiState)
                                        NavigationTab.IMAGES -> ImageTabScreen(viewModel = viewModel, uiState = uiState)
                                        NavigationTab.AUDIO -> AudioTabScreen(viewModel = viewModel, uiState = uiState)
                                        NavigationTab.BROWSE -> BrowseTabScreen(viewModel = viewModel, uiState = uiState)
                                        NavigationTab.GRID -> GridTabScreen(viewModel = viewModel, uiState = uiState)
                                    }
                                }
                            }
                        }
                    }
                }

                if (showAbout) {
                    AboutScreen(onClose = { showAbout = false })
                }

                // Grid layout picker dialog when selection finishes
                if (uiState.showGridPickerForSelection) {
                    GridLayoutSelectorDialog(
                        mediaAspectRatios = viewModel.pendingGridPlayAspectRatios(),
                        customGrids = uiState.customGrids,
                        onLayoutSelect = { layout ->
                            viewModel.confirmGridPlaySelection(layout)
                        },
                        onDismiss = { viewModel.dismissGridPicker() }
                    )
                }

                // Player Delete confirmation dialog
                if (uiState.showPlayerDeleteDialog && uiState.playerDeleteTargetMedia != null) {
                    var doNotPromptAgain by remember { mutableStateOf(false) }
                    AlertDialog(
                        onDismissRequest = { viewModel.dismissPlayerDeleteDialog() },
                        title = { Text("确认删除当前视频", fontWeight = FontWeight.Bold) },
                        text = {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    "确定要从手机存储中删除《${uiState.playerDeleteTargetMedia?.title}》吗？删除后将自动播放下一个视频。",
                                    fontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { doNotPromptAgain = !doNotPromptAgain }
                                ) {
                                    Checkbox(
                                        checked = doNotPromptAgain,
                                        onCheckedChange = { doNotPromptAgain = it }
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("以后不再提示", fontSize = 13.sp)
                                }
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    viewModel.executePlayerDelete(
                                        uiState.playerDeleteTargetMedia!!,
                                        uiState.playerDeleteSlotIndex,
                                        doNotPromptAgain
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            ) {
                                Text("删除", color = MaterialTheme.colorScheme.onError)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { viewModel.dismissPlayerDeleteDialog() }) {
                                Text("取消")
                            }
                        }
                    )
                }

                // Video Trimmer Export Progress Dialog
                if (uiState.isExporting) {
                    AlertDialog(
                        onDismissRequest = { /* Non-cancellable during export */ },
                        title = { Text("正在源码无损导出视频", fontWeight = FontWeight.Bold) },
                        text = {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    "正在截取 A-B 循环片段并以无损源码重新封装为 MP4 文件...",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                LinearProgressIndicator(
                                    progress = { uiState.exportProgress },
                                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "${(uiState.exportProgress * 100).toInt()}%",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.align(Alignment.End)
                                )
                            }
                        },
                        confirmButton = {},
                        dismissButton = {
                            TextButton(onClick = { viewModel.cancelExport() }) {
                                Text("取消导出")
                            }
                        }
                    )
                }
            }
        }
    }

    /**
     * Android 14 起用户可只授予部分照片/视频访问：此时 READ_MEDIA_VIDEO 仍为拒绝，
     * 但 READ_MEDIA_VISUAL_USER_SELECTED 为已授予，MediaStore 可读到用户选中的内容。
     */
    private fun hasPartialVisualAccess(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        val visualSelected = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        ) == PackageManager.PERMISSION_GRANTED
        val fullVideo = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.READ_MEDIA_VIDEO
        ) == PackageManager.PERMISSION_GRANTED
        val fullImages = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.READ_MEDIA_IMAGES
        ) == PackageManager.PERMISSION_GRANTED
        return visualSelected && !(fullVideo && fullImages)
    }

    /** 当前是否至少能读取一种媒体（含 Android 14 的部分授权） */
    private fun hasMediaAccess(): Boolean {
        if (hasPartialVisualAccess()) return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }
}

@Composable
private fun PartialMediaAccessBanner(onReselect: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(start = 12.dp, end = 4.dp)
    ) {
        Text(
            text = "当前仅能访问部分媒体",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onReselect) {
            Text("重新选择", fontSize = 12.sp)
        }
    }
}
