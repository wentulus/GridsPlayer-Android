package com.example.ui.screens

import android.app.Activity
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.example.model.NavigationTab
import com.example.model.mediaKind
import com.example.ui.components.AddToPlaylistDialog
import com.example.viewmodel.GridsPlayerUiState
import com.example.viewmodel.GridsPlayerViewModel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 瀑布流全屏滑动播放
 * - 上下滑动切换上一个/下一个视频
 * - 默认隐藏系统状态栏，暂停时才显示
 * - 暂停时显示顶端“瀑布流自动联播”标题条，并与状态栏保持像素间距
 * - 暂停时底部浮现可拖动控件栏（网格-保存到播放列表-锁定-退出）
 * - 内存管理：仅活动页实例化播放器，滑动切换时自动释放上一页
 */
@Composable
fun WaterfallScreen(
    viewModel: GridsPlayerViewModel,
    uiState: GridsPlayerUiState,
    modifier: Modifier = Modifier
) {
    val mediaList = uiState.waterfallMediaList
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    var isPausedState by remember { mutableStateOf(false) }

    var barOffsetX by remember { mutableFloatStateOf(0f) }
    var barOffsetY by remember { mutableFloatStateOf(0f) }
    var showSaveToPlaylistDialog by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }

    // 系统状态栏联动：播放时隐藏，暂停时显示
    val activity = context as? Activity
    DisposableEffect(isPausedState) {
        val insetsController = activity?.let { WindowCompat.getInsetsController(it.window, it.window.decorView) }
        if (isPausedState) {
            insetsController?.show(WindowInsetsCompat.Type.statusBars())
        } else {
            insetsController?.hide(WindowInsetsCompat.Type.statusBars())
        }
        onDispose {
            insetsController?.show(WindowInsetsCompat.Type.statusBars())
        }
    }

    BackHandler {
        viewModel.exitPlayback()
    }

    // 连播期间保持屏幕常亮，避免息屏中断播放
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    if (mediaList.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize().background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("暂无可用视频", color = Color.White)
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = { viewModel.exitPlayback() }) {
                    Text("返回")
                }
            }
        }
        return
    }

    val pagerState = rememberPagerState(
        initialPage = uiState.waterfallInitialIndex.coerceIn(0, mediaList.lastIndex),
        pageCount = { mediaList.size }
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val screenHeightPx = with(LocalDensity.current) { maxHeight.toPx() }
        val defaultBottomOffsetPx = screenHeightPx / 6f
        VerticalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            key = { mediaList[it].id }
        ) { page ->
            // 内存管理优化：仅活动页运行播放器，离开页面后自动销毁 ExoPlayer 释放内存
            if (page == pagerState.currentPage) {
                SinglePlayerCell(
                    media = mediaList[page],
                    slotIndex = 0,
                    totalSlots = 1,
                    isSynced = uiState.isSyncedControls,
                    syncVolume = uiState.syncVolume,
                    syncBrightness = uiState.syncBrightness,
                    resetTrigger = uiState.resetSlotsTrigger,
                    slotSwapSource = null,
                    availablePlaylists = uiState.playlists,
                    onSyncVolume = { viewModel.setSyncVolume(it) },
                    onSyncBrightness = { viewModel.setSyncBrightness(it) },
                    onControlsStateChanged = { isPaused ->
                        isPausedState = isPaused
                    },
                    onReplaceRequested = {
                        viewModel.openVideoPickerForSlot(0)
                    },
                    onRequestSwap = {
                        Toast.makeText(context, "瀑布流模式下不支持交换窗口", Toast.LENGTH_SHORT).show()
                    },
                    onDeleteSlot = {
                        viewModel.exitPlayback()
                    },
                    onSaveLoopToPlaylist = { m, a, b, plName, kind ->
                        viewModel.saveLoopToPlaylist(m, a, b, plName, kind)
                    },
                    onExportLoop = { m, a, b ->
                        viewModel.exportVideoClip(m.uri, a, b)
                    },
                    onSaveProgress = { uri, pos ->
                        // 瀑布流只保留当前与上一个视频的进度，退出时销毁
                        viewModel.saveWaterfallProgress(uri, pos)
                    },
                    getInitialProgress = { uri ->
                        viewModel.getProgress(uri)
                    },
                    onExitPlayer = {
                        viewModel.exitPlayback()
                    },
                    onDeleteMedia = { m ->
                        viewModel.requestPlayerDelete(m, 0)
                    },
                    onNextMedia = {
                        // Pager 已接管本次拖动时不再重复翻页，避免一次滑动跳过多个视频；
                        // Pager 未接管（例如手势先于拖动生效）时才主动翻一页
                        if (!pagerState.isScrollInProgress && pagerState.currentPage < mediaList.size - 1) {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage + 1)
                            }
                        }
                    },
                    onPrevMedia = {
                        if (!pagerState.isScrollInProgress && pagerState.currentPage > 0) {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage - 1)
                            }
                        }
                    },
                    onMediaEnded = {
                        // 连播下一个视频
                        if (pagerState.currentPage < mediaList.size - 1) {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage + 1)
                            }
                        } else {
                            Toast.makeText(context, "已播放完瀑布流全部视频", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize().background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mediaList[page].title,
                        color = Color.White.copy(alpha = 0.5f),
                        fontSize = 14.sp
                    )
                }
            }
        }

        // 顶部标题栏：仅在暂停时显示，且与状态栏保持像素间距，下移 4dp（不占满宽度，居中）
        AnimatedVisibility(
            visible = isPausedState,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(top = 30.dp)
                    .background(Color.Transparent)
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                    contentDescription = "瀑布流连播",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "联播 (${pagerState.currentPage + 1}/${mediaList.size})",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }

        // 底部浮现可拖动的控件栏（与单个视频播放时一致：网格-保存到播放列表-锁定-倒计时关闭-退出）
        // 出现位置设为屏幕底部 1/6 处，保持与普通模式完全一致，保留倒计时按钮
        AnimatedVisibility(
            visible = isPausedState,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .offset { IntOffset(barOffsetX.roundToInt(), (barOffsetY - defaultBottomOffsetPx).roundToInt()) }
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        barOffsetX += dragAmount.x
                        barOffsetY += dragAmount.y
                    }
                }
        ) {
            Card(
                shape = CircleShape,
                colors = CardDefaults.cardColors(containerColor = Color(0xEE121824)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x44FFFFFF)),
                modifier = Modifier.testTag("waterfall_floating_bar")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    // 1. [网格]：直接跳转到网格标签页去选
                    IconButton(
                        onClick = {
                            viewModel.selectTab(NavigationTab.GRID)
                            viewModel.exitPlayback()
                        },
                        modifier = Modifier.size(40.dp).testTag("btn_waterfall_grid_selector")
                    ) {
                        Icon(Icons.Default.GridView, contentDescription = "网格", tint = Color.White)
                    }

                    // 2. [保存到播放列表]
                    IconButton(
                        onClick = { showSaveToPlaylistDialog = true },
                        modifier = Modifier.size(40.dp).testTag("btn_waterfall_save_to_playlist")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.PlaylistAdd,
                            contentDescription = "保存到播放列表",
                            tint = Color.White
                        )
                    }

                    // 3. [锁定/联动]
                    IconButton(
                        onClick = { viewModel.toggleSyncControls() },
                        modifier = Modifier.size(40.dp).testTag("btn_waterfall_sync_lock")
                    ) {
                        Icon(
                            imageVector = if (uiState.isSyncedControls) Icons.Default.Lock else Icons.Default.LockOpen,
                            contentDescription = "锁定",
                            tint = if (uiState.isSyncedControls) MaterialTheme.colorScheme.primary else Color.White
                        )
                    }

                    // 4. [倒计时关闭]：与普通播放模式保持一致，不删倒计时
                    IconButton(
                        onClick = { showSleepTimerDialog = true },
                        modifier = Modifier.size(40.dp).testTag("btn_waterfall_sleep_timer")
                    ) {
                        Icon(
                            Icons.Default.Timer,
                            contentDescription = "倒计时关闭",
                            tint = if (uiState.sleepTimerMinutes > 0) MaterialTheme.colorScheme.secondary else Color.White
                        )
                    }

                    // 5. [退出]
                    IconButton(
                        onClick = { viewModel.exitPlayback() },
                        modifier = Modifier.size(40.dp).testTag("btn_waterfall_exit")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "退出", tint = Color(0xFFFF5252))
                    }
                }
            }
        }

        // 保存当前媒体到播放列表：统一使用公共弹窗
        if (showSaveToPlaylistDialog) {
            val currentMedia = mediaList.getOrNull(pagerState.currentPage)
            AddToPlaylistDialog(
                playlists = uiState.playlists,
                title = "添加到播放列表",
                confirmLabel = "保存",
                hint = "将当前媒体【${currentMedia?.title ?: ""}】存入所选列表。",
                onConfirm = { name, _ ->
                    currentMedia?.let {
                        viewModel.saveLoopToPlaylist(it, null, null, name, it.mediaKind)
                    }
                    showSaveToPlaylistDialog = false
                },
                onDismiss = { showSaveToPlaylistDialog = false }
            )
        }

        // 定时关闭倒计时选择弹窗
        if (showSleepTimerDialog) {
            var minutes by remember { mutableStateOf(30) }
            AlertDialog(
                onDismissRequest = { showSleepTimerDialog = false },
                title = { Text("定时关闭", fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text("选择播放自动停止时间：", fontSize = 13.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        listOf(15, 30, 45, 60).forEach { option ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { minutes = option }
                                    .padding(vertical = 4.dp)
                            ) {
                                RadioButton(
                                    selected = (minutes == option),
                                    onClick = { minutes = option }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("$option 分钟", fontSize = 14.sp)
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.setSleepTimer(minutes)
                            showSleepTimerDialog = false
                        }
                    ) {
                        Text("开启定时")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            viewModel.setSleepTimer(0)
                            showSleepTimerDialog = false
                        }
                    ) {
                        Text(if (uiState.sleepTimerMinutes > 0) "取消定时" else "取消")
                    }
                }
            )
        }
    }
}
