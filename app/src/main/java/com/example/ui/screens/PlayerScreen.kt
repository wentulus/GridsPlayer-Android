package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import android.view.WindowManager
import android.widget.Toast
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import com.example.R
import com.example.util.AnimatedImageView
import com.example.util.SubtitleResolver
import com.example.util.showAppToast
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.ChangeCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.VolumeMute
import androidx.compose.material.icons.filled.VolumeUp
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.model.GridPane
import com.example.model.MediaItem
import com.example.model.MediaKind
import com.example.model.Playlist
import com.example.model.mediaKind
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.GridLayoutSelectorDialog
import com.example.ui.components.formatDuration
import com.example.viewmodel.GridsPlayerUiState
import com.example.viewmodel.GridsPlayerViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.roundToInt

/** 播放进度落盘间隔：UI 按 200ms 刷新，持久化降频到 2 秒一次 */
private const val PROGRESS_SAVE_INTERVAL_MS = 2_000L

/**
 * 分帧释放播放器：退出网格播放时多个 ExoPlayer 若在同一帧集中 release()，
 * 会因停止渲染线程、销毁硬件解码器造成明显卡顿，这里按固定间隔逐个释放。
 */
private object PlayerReleaseQueue {
    private val handler = Handler(Looper.getMainLooper())
    private val pending = ArrayDeque<ExoPlayer>()
    private var scheduled = false

    fun release(player: ExoPlayer) {
        pending.addLast(player)
        if (!scheduled) {
            scheduled = true
            handler.postDelayed({ drainOne() }, 48L)
        }
    }

    private fun drainOne() {
        val player = pending.removeFirstOrNull()
        if (player == null) {
            scheduled = false
            return
        }
        runCatching { player.release() }
        if (pending.isNotEmpty()) {
            handler.postDelayed({ drainOne() }, 32L)
        } else {
            scheduled = false
        }
    }
}

enum class DragGestureAction {
    NONE,
    SEEK,
    BRIGHTNESS,
    VOLUME,
    PREV_NEXT
}

@Composable
fun PlayerScreen(
    viewModel: GridsPlayerViewModel,
    uiState: GridsPlayerUiState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showLayoutSelector by remember { mutableStateOf(false) }
    var showSaveToPlaylistDialog by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }

    // Floating draggable control bar position
    var barOffsetX by remember { mutableFloatStateOf(0f) }
    var barOffsetY by remember { mutableFloatStateOf(0f) }

    // Track how many cells currently have controls open (paused)
    var pausedSlotsCount by remember { mutableIntStateOf(0) }

    // 空网格空白处单击：独立切换底部控件组的显隐（不触发添加媒体）
    var emptyCellBarVisible by remember { mutableStateOf(false) }

    // Status bar controller: hide when playing, show when paused
    val activity = context as? Activity
    DisposableEffect(pausedSlotsCount, emptyCellBarVisible) {
        val insetsController = activity?.let { WindowCompat.getInsetsController(it.window, it.window.decorView) }
        if (pausedSlotsCount > 0 || emptyCellBarVisible) {
            insetsController?.show(WindowInsetsCompat.Type.statusBars())
        } else {
            insetsController?.hide(WindowInsetsCompat.Type.statusBars())
        }
        onDispose {
            insetsController?.show(WindowInsetsCompat.Type.statusBars())
        }
    }

    // Keep screen on during playback
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    BackHandler {
        viewModel.exitPlayback()
    }

    val gridLayout = uiState.activeGridLayout
    val slots = uiState.activeMediaSlots

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("player_screen_root")
    ) {
        val screenHeightPx = with(LocalDensity.current) { maxHeight.toPx() }
        val defaultBottomOffsetPx = screenHeightPx / 6f
        // Multi-Window Grid Cells：按矩形区域绝对定位
        val gridWidth = maxWidth
        val gridHeight = maxHeight
        Box(modifier = Modifier.fillMaxSize()) {
            val focusedIndex = uiState.focusedSlotIndex?.takeIf { slots.getOrNull(it) != null }
            // 全屏时优先拦截系统返回（含侧边滑动返回），恢复原网格布局
            if (focusedIndex != null) {
                BackHandler { viewModel.exitSlotFullscreen() }
            }
            // 单格全屏：只渲染聚焦窗口，占据整个播放区域
            val panesToRender = if (focusedIndex != null) {
                listOf(focusedIndex to GridPane("focused", 0f, 0f, 1f, 1f))
            } else {
                gridLayout.panes.mapIndexed { index, pane -> index to pane }
            }
            panesToRender.forEach { (slotIndex, pane) ->
                        val media = slots.getOrNull(slotIndex)

                        Box(
                            modifier = Modifier
                                .offset(x = gridWidth * pane.x, y = gridHeight * pane.y)
                                .size(width = gridWidth * pane.width, height = gridHeight * pane.height)
                                .padding(0.5.dp)
                                .background(Color.Black)
                                .border(0.5.dp, Color(0xFF1E1E1E))
                        ) {
                            if (media != null) {
                                SinglePlayerCell(
                                    media = media,
                                    slotIndex = slotIndex,
                                    totalSlots = if (focusedIndex != null) 1 else slots.size,
                                    isSlotFocused = focusedIndex == slotIndex,
                                    onToggleFullscreen = { viewModel.toggleSlotFullscreen(slotIndex) },
                                    cropToFill = uiState.activeGridLayout.cropToFill,
                                    isSynced = uiState.isSyncedControls,
                                    syncVolume = uiState.syncVolume,
                                    syncBrightness = uiState.syncBrightness,
                                    resetTrigger = uiState.resetSlotsTrigger,
                                    slotSwapSource = uiState.slotSwapSourceIndex,
                                    availablePlaylists = uiState.playlists,
                                    onSyncVolume = { viewModel.setSyncVolume(it) },
                                    onSyncBrightness = { viewModel.setSyncBrightness(it) },
                                    onControlsStateChanged = { isPaused ->
                                        if (isPaused) pausedSlotsCount++ else pausedSlotsCount = (pausedSlotsCount - 1).coerceAtLeast(0)
                                    },
                                    onReplaceRequested = {
                                        viewModel.openVideoPickerForSlot(slotIndex)
                                    },
                                    onRequestSwap = {
                                        if (slots.size <= 1) {
                                            showAppToast(context, "单视频播放无法交换位置")
                                        } else if (uiState.slotSwapSourceIndex == null) {
                                            viewModel.setSlotSwapSource(slotIndex)
                                        } else {
                                            viewModel.swapMediaSlots(uiState.slotSwapSourceIndex!!, slotIndex)
                                        }
                                    },
                                    onDeleteSlot = {
                                        viewModel.clearSlot(slotIndex)
                                    },
                                    onSaveLoopToPlaylist = { m, a, b, plName, kind ->
                                        viewModel.saveLoopToPlaylist(m, a, b, plName, kind)
                                    },
                                    onExportLoop = { m, a, b ->
                                        viewModel.exportVideoClip(m.uri, a, b)
                                    },
                                    onSaveProgress = { uri, pos ->
                                        viewModel.saveProgress(uri, pos)
                                    },
                                    getInitialProgress = { uri ->
                                        viewModel.getProgress(uri)
                                    },
                                    onExitPlayer = {
                                        viewModel.exitPlayback()
                                    },
                                    onDeleteMedia = { m ->
                                        viewModel.deleteMediaAndClearSlot(m, slotIndex)
                                    },
                                    onNextMedia = {
                                        viewModel.playNextInSlot(slotIndex)
                                    },
                                    onPrevMedia = {
                                        viewModel.playPrevInSlot(slotIndex)
                                    }
                                )
                            } else {
                                // 空网格：空白处单击只切换底部控件组显隐，添加媒体仍只响应中心加号
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    // 覆盖整格的透明点击层，位于加号控件之下
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null
                                            ) { emptyCellBarVisible = !emptyCellBarVisible }
                                    )
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF222834))
                                                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), CircleShape)
                                                .clickable { viewModel.openVideoPickerForSlot(slotIndex) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Add,
                                                contentDescription = "添加媒体播放",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(32.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "添加媒体",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                                        )

                                        if (uiState.slotSwapSourceIndex != null) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Button(
                                                onClick = { viewModel.swapMediaSlots(uiState.slotSwapSourceIndex!!, slotIndex) }
                                            ) {
                                                Text("换到这里", fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                }
        }

        // 底部浮现可拖动的控件栏（换网格布局-存储当前布局为播放列表-联动-倒计时关闭-退出）
        // 出现位置距离屏幕底部 1/6 处，视频/图片格子点击暂停，或空网格空白处单击时浮现
        AnimatedVisibility(
            visible = pausedSlotsCount > 0 || emptyCellBarVisible,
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
                modifier = Modifier.testTag("player_floating_bar")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    // 1. [换网格布局]：为当前播放内容选择新布局，当前媒体继续在新布局中播放
                    IconButton(
                        onClick = { showLayoutSelector = true },
                        modifier = Modifier.size(40.dp).testTag("btn_player_grid_selector")
                    ) {
                        Icon(Icons.Default.GridView, contentDescription = "换网格布局", tint = Color.White)
                    }

                    // 2. [存储当前布局为播放列表]：保存当前分屏记录（布局 + 各窗口媒体）到播放列表
                    IconButton(
                        onClick = { showSaveToPlaylistDialog = true },
                        modifier = Modifier.size(40.dp).testTag("btn_player_save_layout_to_playlist")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                            contentDescription = "存储当前布局为播放列表",
                            tint = Color.White
                        )
                    }

                    // 3. [联动]：亮度-音量联动开关，开启后各窗口同步调节
                    IconButton(
                        onClick = { viewModel.toggleSyncControls() },
                        modifier = Modifier.size(40.dp).testTag("btn_player_sync_controls")
                    ) {
                        Icon(
                            imageVector = if (uiState.isSyncedControls) Icons.Default.Lock else Icons.Default.LockOpen,
                            contentDescription = "联动",
                            // 开启时显示主题色，关闭时保持白色
                            tint = if (uiState.isSyncedControls) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color.White
                            }
                        )
                    }

                    // 4. [倒计时关闭]：倒计时结束后自动退出播放
                    IconButton(
                        onClick = { showSleepTimerDialog = true },
                        modifier = Modifier.size(40.dp).testTag("btn_player_sleep_timer")
                    ) {
                        Icon(
                            Icons.Default.Timer,
                            contentDescription = "倒计时关闭",
                            // 未开启定时关闭时保持白色，开启后显示倒计时主题色
                            tint = if (uiState.sleepTimerMinutes > 0) MaterialTheme.colorScheme.secondary else Color.White
                        )
                    }

                    // 5. [退出]：返回播放前的app页面
                    IconButton(
                        onClick = { viewModel.exitPlayback() },
                        modifier = Modifier.size(40.dp).testTag("btn_player_exit")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "退出", tint = Color(0xFFFF5252))
                    }
                }
            }
        }

        // 定时关闭倒计时选择弹窗
        if (showSleepTimerDialog) {
            var minutes by remember { mutableStateOf(30) }
            AlertDialog(
                onDismissRequest = { showSleepTimerDialog = false },
                title = { Text("定时关闭", fontWeight = FontWeight.Bold) },
                text = {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "倒计时结束后将自动关闭播放器",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            IconButton(
                                onClick = { if (minutes > 5) minutes -= 5 },
                                enabled = minutes > 5
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "减少 5 分钟")
                            }
                            Text(
                                text = "$minutes 分钟",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 18.dp)
                            )
                            IconButton(
                                onClick = { if (minutes < 180) minutes += 5 },
                                enabled = minutes < 180
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "增加 5 分钟")
                            }
                        }
                        if (uiState.sleepTimerMinutes > 0) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "当前已设置：${uiState.sleepTimerMinutes} 分钟后关闭",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.setSleepTimer(minutes)
                        showSleepTimerDialog = false
                    }) {
                        Text("确认")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showSleepTimerDialog = false }) {
                        Text("取消")
                    }
                }
            )
        }

        // 存储当前布局：与视频「添加到播放列表」共用同一个弹窗，可自由选择或新建列表
        if (showSaveToPlaylistDialog) {
            AddToPlaylistDialog(
                playlists = uiState.playlists,
                title = "存储当前布局为播放列表",
                confirmLabel = "保存",
                hint = "将当前分屏布局与各窗口媒体保存到所选列表。",
                allowCreate = true,
                onConfirm = { name, _ ->
                    viewModel.saveCurrentLayoutToPlaylist(name)
                    showSaveToPlaylistDialog = false
                },
                onDismiss = { showSaveToPlaylistDialog = false }
            )
        }

        // 播放中选择分屏网格布局：当前媒体保留，切换到所选布局
        if (showLayoutSelector) {
            GridLayoutSelectorDialog(
                mediaAspectRatios = uiState.activeMediaSlots.filterNotNull().map { it.aspectRatio },
                customGrids = uiState.customGrids,
                onLayoutSelect = { layout ->
                    viewModel.applyGridLayout(layout)
                    showLayoutSelector = false
                },
                onDismiss = { showLayoutSelector = false }
            )
        }
    }
}

/**
 * 按可用宽度自动排列的横向容器：
 * 1. 宽度充裕时单行等距分散（空隙均匀铺开）；
 * 2. 仅当分散后的最小间隙小于 [minSpacing] 时折行，按 [maxItemsPerRow] 分组（5 个图标即 3+2）。
 * 子项尺寸保持不变，不压缩、不裁切。
 */
@Composable
private fun WrappingRow(
    modifier: Modifier = Modifier,
    minSpacing: Dp = 6.dp,
    maxItemsPerRow: Int = 3,
    verticalSpacing: Dp = 0.dp,
    content: @Composable () -> Unit
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val vGap = verticalSpacing.roundToPx()
        val minGap = minSpacing.roundToPx()
        val placeables = measurables.map { it.measure(Constraints()) }
        val totalWidth = placeables.sumOf { it.width }

        val layoutWidth = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            totalWidth + minGap * (placeables.size + 1)
        }

        // 单行等距分散时每个空隙的宽度；小于可接受最小间隙才折行
        val dispersedGap = if (placeables.size > 1) {
            (layoutWidth - totalWidth) / (placeables.size + 1)
        } else {
            layoutWidth
        }
        val rows: List<List<Placeable>> = if (dispersedGap >= minGap) {
            listOf(placeables)
        } else {
            placeables.chunked(maxItemsPerRow.coerceAtLeast(1))
        }

        val contentHeight = rows.sumOf { row -> row.maxOf { it.height } } + vGap * (rows.size - 1).coerceAtLeast(0)

        layout(layoutWidth, contentHeight) {
            var y = 0
            rows.forEach { row ->
                val rowWidth = row.sumOf { it.width }
                // 每行同样按剩余空间等距分散
                val gap = if (row.size > 1) (layoutWidth - rowWidth) / (row.size + 1) else (layoutWidth - rowWidth) / 2
                var x = gap.coerceAtLeast(0)
                row.forEach { placeable ->
                    placeable.placeRelative(x, y)
                    x += placeable.width + gap.coerceAtLeast(0)
                }
                y += row.maxOf { it.height } + vGap
            }
        }
    }
}

/**
 * 单个视频播放单元格
 */
@OptIn(UnstableApi::class)
@Composable
fun SinglePlayerCell(
    media: MediaItem,
    slotIndex: Int,
    totalSlots: Int,
    isSlotFocused: Boolean = false,
    onToggleFullscreen: () -> Unit = {},
    cropToFill: Boolean = false,
    isSynced: Boolean,
    syncVolume: Float,
    syncBrightness: Float,
    resetTrigger: Int,
    slotSwapSource: Int?,
    availablePlaylists: List<Playlist>,
    onSyncVolume: (Float) -> Unit,
    onSyncBrightness: (Float) -> Unit,
    onControlsStateChanged: (Boolean) -> Unit,
    onReplaceRequested: () -> Unit,
    onRequestSwap: () -> Unit,
    onDeleteSlot: () -> Unit,
    onSaveLoopToPlaylist: (MediaItem, Long?, Long?, String, MediaKind) -> Unit,
    onExportLoop: (MediaItem, Long, Long) -> Unit,
    onSaveProgress: (String, Long) -> Unit,
    getInitialProgress: (String) -> Long,
    onExitPlayer: () -> Unit,
    onDeleteMedia: (MediaItem) -> Unit,
    onNextMedia: (() -> Unit)? = null,
    onPrevMedia: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    onMediaEnded: (() -> Unit)? = null
) {
    // 图片格子：用 ImageDecoder / AnimatedImageDrawable 渲染，不创建 ExoPlayer
    if (media.isImage) {
        ImagePlayerCell(
            media = media,
            slotIndex = slotIndex,
            totalSlots = totalSlots,
            slotSwapSource = slotSwapSource,
            onControlsStateChanged = onControlsStateChanged,
            onReplaceRequested = onReplaceRequested,
            onRequestSwap = onRequestSwap,
            modifier = modifier
        )
        return
    }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    // 媒体相关状态都以 media.uri 为 key：同一窗口切换到下一个视频时必须重置，
    // 否则会沿用上一个视频的时长、进度和 A-B 循环区间
    var isPlaying by remember { mutableStateOf(true) }
    var durationMs by remember(media.uri) { mutableLongStateOf(media.durationMs.coerceAtLeast(1L)) }
    var currentPosMs by remember(media.uri) { mutableLongStateOf(0L) }
    var playbackSpeed by remember(media.uri) { mutableFloatStateOf(1.0f) }

    var videoWidth by remember(media.uri) { mutableIntStateOf(media.width) }
    var videoHeight by remember(media.uri) { mutableIntStateOf(media.height) }

    // 点击暂停，出现控件；再次播放隐藏控件
    var showControls by remember { mutableStateOf(false) }

    // 独立亮度与音量
    var localBrightness by remember { mutableFloatStateOf(1.0f) }
    var localVolume by remember { mutableFloatStateOf(1.0f) }

    // 手势 HUD
    var hudIcon by remember { mutableStateOf<androidx.compose.ui.graphics.vector.ImageVector?>(null) }
    var hudText by remember { mutableStateOf("") }
    var hudVisible by remember { mutableStateOf(false) }

    // A-B 循环
    var loopA by remember(media.uri) { mutableStateOf<Long?>(media.loopA) }
    var loopB by remember(media.uri) { mutableStateOf<Long?>(media.loopB) }

    // 溢出菜单 (倍速 - 删除)
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showSpeedSubDialog by remember { mutableStateOf(false) }
    // 三处「存入列表」共用同一个弹窗，用 intent 区分保存内容
    var playlistSaveIntent by remember { mutableStateOf<PlaylistSaveIntent?>(null) }

    // 串流播放失败信息（本地文件不展示错误浮层）
    var streamError by remember(media.uri) { mutableStateOf<String?>(null) }

    // 播放器重建计数：多窗口下解码器被抢占或初始化失败时自动重建重试
    var playerAttempt by remember(media.uri) { mutableIntStateOf(0) }
    // 是否已渲染首帧：用于识别“无错误回调但一直黑屏”的情况
    var hasRenderedFirstFrame by remember(media.uri, playerAttempt) { mutableStateOf(false) }

    val exoPlayer = remember(media.uri, playerAttempt) {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                500,  // min buffer (调低，适配超短音频)
                3000, // max buffer
                250,  // buffer for playback
                500   // buffer for rebuffer
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        // 设备可用解码器实例有限：主解码器初始化失败时自动回退到备用解码器（含软件解码）
        val renderersFactory = DefaultRenderersFactory(context).setEnableDecoderFallback(true)
        val extractorsFactory = DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true)
        val mediaSourceFactory = DefaultMediaSourceFactory(context, extractorsFactory)

        ExoPlayer.Builder(context)
            .setRenderersFactory(renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            // 来电等音频焦点丢失、耳机拔出时自动暂停；恢复后不自动续播
            // 分屏多窗口不各自抢占焦点，避免窗口之间互相打断
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                totalSlots == 1
            )
            .setHandleAudioBecomingNoisy(true)
            .build().apply {
                try {
                    val uri = Uri.parse(media.uri)
                    val itemBuilder = ExoMediaItem.Builder().setUri(uri)
                    streamMimeType(media.uri)?.let { itemBuilder.setMimeType(it) }
                    val item = itemBuilder.build()
                    val scheme = uri.scheme?.lowercase()
                    if (scheme == "rtsp" || scheme == "rtsps") {
                        setMediaSource(RtspMediaSource.Factory().createMediaSource(item))
                    } else {
                        setMediaItem(item)
                    }
                    repeatMode = if (onMediaEnded != null) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
                    // prepare 交由 LaunchedEffect 错峰执行，避免多窗口同时抢占解码器
                } catch (e: Exception) {
                    showAppToast(context, "播放器初始化异常: ${e.localizedMessage}")
                }
            }
    }

    LaunchedEffect(media.uri, playerAttempt) {
        isPlaying = true
        showControls = false
        streamError = null
        onControlsStateChanged(false)
        // 多窗口错峰初始化：窗口序号越靠后越晚 prepare，降低解码器同时初始化失败的概率
        if (totalSlots > 1 && slotIndex > 0) {
            delay(slotIndex * 180L)
        }
        val rawStartPos = media.loopA ?: getInitialProgress(media.uri)
        val duration = media.durationMs
        // 短音频（<= 3秒）或历史进度接近片尾（距片尾 < 500ms）时设为 0，避免 seek 到 EOF 触发 source error
        val startPos = if (duration in 1..3000L || (duration > 0 && rawStartPos >= duration - 500L)) 0L else rawStartPos
        // 收藏文件夹（SAF）视频：加载同目录外挂字幕；找不到或失败时静默降级
        val subtitle = SubtitleResolver.resolve(context, media)
        try {
            if (subtitle != null) {
                val uri = Uri.parse(media.uri)
                val itemBuilder = ExoMediaItem.Builder().setUri(uri)
                streamMimeType(media.uri)?.let { itemBuilder.setMimeType(it) }
                itemBuilder.setSubtitleConfigurations(listOf(subtitle))
                exoPlayer.setMediaItem(itemBuilder.build())
            }
            exoPlayer.prepare()
            if (startPos > 0) exoPlayer.seekTo(startPos)
            exoPlayer.playWhenReady = true
        } catch (_: Exception) {
            // 字幕挂载失败不影响原播放
        }
        exoPlayer.play()
    }

    // 看门狗：多窗口下长时间未出画且没有错误回调时（解码器被抢占/卡死），自动重建播放器重试
    LaunchedEffect(exoPlayer, playerAttempt) {
        if (totalSlots <= 1 || isStreamUri(media.uri)) return@LaunchedEffect
        delay(12_000)
        val stuckWithoutFrame = !hasRenderedFirstFrame &&
            (exoPlayer.playbackState == Player.STATE_IDLE || exoPlayer.playbackState == Player.STATE_BUFFERING)
        if (stuckWithoutFrame && playerAttempt < 2) {
            playerAttempt++
        }
    }

    // 重置触发
    LaunchedEffect(resetTrigger) {
        if (resetTrigger > 0) {
            // reset action
        }
    }

    // 多屏锁定联动
    LaunchedEffect(isSynced, syncVolume) {        if (isSynced) {
            localVolume = syncVolume
            exoPlayer.volume = syncVolume
        }
    }

    LaunchedEffect(isSynced, syncBrightness) {
        if (isSynced) {
            localBrightness = syncBrightness
        }
    }

    // 播放进度与 A-B 循环监视
    LaunchedEffect(exoPlayer, loopA, loopB) {
        var lastPersistAt = 0L
        while (true) {
            if (exoPlayer.isPlaying) {
                currentPosMs = exoPlayer.currentPosition
                if (exoPlayer.duration > 0) {
                    durationMs = exoPlayer.duration
                }
                // 进度不会每 200ms 写一次磁盘；暂停/销毁时会补一次，避免丢失最后位置
                val now = System.currentTimeMillis()
                if (now - lastPersistAt >= PROGRESS_SAVE_INTERVAL_MS) {
                    onSaveProgress(media.uri, currentPosMs)
                    lastPersistAt = now
                }

                if (loopA != null && loopB != null && loopB!! > loopA!!) {
                    if (currentPosMs >= loopB!!) {
                        exoPlayer.seekTo(loopA!!)
                    }
                }
            }
            delay(200)
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                // 暂停时立即落盘，补上降频保存可能丢失的最后几秒
                if (!playing && exoPlayer.playbackState != Player.STATE_ENDED) {
                    runCatching { exoPlayer.currentPosition }
                        .getOrNull()
                        ?.takeIf { it > 0 }
                        ?.let { onSaveProgress(media.uri, it) }
                }
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    streamError = null
                }
                if (playbackState == Player.STATE_ENDED) {
                    onMediaEnded?.invoke()
                }
            }
            override fun onRenderedFirstFrame() {
                hasRenderedFirstFrame = true
            }
            override fun onPlayerError(error: PlaybackException) {
                if (isStreamUri(media.uri)) {
                    // 串流失败给出明确原因与重试入口，避免只显示黑屏
                    streamError = describeStreamError(error)
                    return
                }
                // 清理保存的进度，防止异常 Seek 导致的重复报错
                onSaveProgress(media.uri, 0L)
                // 本地文件：多窗口解码器被抢占/初始化失败时自动重建播放器重试，最多两次
                if (playerAttempt < 2) {
                    coroutineScope.launch {
                        delay(600L * (playerAttempt + 1))
                        playerAttempt++
                    }
                } else {
                    showAppToast(context, "播放失败: ${error.localizedMessage ?: "网络连接或文件读取异常"}", Toast.LENGTH_LONG)
                }
            }
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val width = if (videoSize.unappliedRotationDegrees % 180 != 0) videoSize.height else videoSize.width
                    val height = if (videoSize.unappliedRotationDegrees % 180 != 0) videoSize.width else videoSize.height
                    videoWidth = width
                    videoHeight = height
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            // 离开播放页/切换视频前保存当前位置（此时的播放器尚未释放）
            if (exoPlayer.playbackState != Player.STATE_IDLE &&
                exoPlayer.playbackState != Player.STATE_ENDED
            ) {
                runCatching { exoPlayer.currentPosition }
                    .getOrNull()
                    ?.takeIf { it > 0 }
                    ?.let { onSaveProgress(media.uri, it) }
            }
            exoPlayer.removeListener(listener)
            // 先暂停静音，再交给分帧队列释放：界面先切换，释放动作分散到后续帧
            runCatching { exoPlayer.pause() }
            PlayerReleaseQueue.release(exoPlayer)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            // 缩放后的画面不得溢出到相邻格子
            .clipToBounds()
            // exoPlayer 参与 key：自动重试重建播放器后手势必须重新绑定，避免操作已释放的旧实例
            .pointerInput(exoPlayer, isSynced) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // 触摸落在按钮/进度条等控件上时由控件自行处理，不触发整屏单击暂停
                    if (down.isConsumed) {
                        return@awaitEachGesture
                    }
                    val startTime = System.currentTimeMillis()

                    // 等待 1.5 秒（1500ms）长按触发删除
                    val longPressTimeout = 1500L
                    val upOrCancel = withTimeoutOrNull(longPressTimeout) {
                        while (true) {
                            val event = awaitPointerEvent()
                            // 第二根手指落下即退出长按判定，交给双指缩放
                            if (event.changes.count { it.pressed } >= 2) {
                                return@withTimeoutOrNull false
                            }
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) {
                                break
                            }
                            if ((change.position - down.position).getDistance() > 25f) {
                                return@withTimeoutOrNull false
                            }
                        }
                        true
                    }

                    if (upOrCancel == true) {
                        // 手指在 1.5 秒内抬起且未拖动：这是一次单击，直接切换暂停/播放与控件显隐
                        if (System.currentTimeMillis() - startTime < 350L) {
                            if (isPlaying) {
                                exoPlayer.pause()
                                showControls = true
                                onControlsStateChanged(true)
                            } else {
                                exoPlayer.play()
                                showControls = false
                                onControlsStateChanged(false)
                            }
                        }
                        return@awaitEachGesture
                    }

                    if (upOrCancel == null) {
                        // 1.5秒长按触发！暂停并弹出删除确认框
                        exoPlayer.pause()
                        showControls = true
                        onControlsStateChanged(true)
                        onDeleteMedia(media)
                        return@awaitEachGesture
                    }

                    val startX = down.position.x
                    val startY = down.position.y
                    val initialSeekPos = exoPlayer.currentPosition
                    val initialBrightness = localBrightness
                    val initialVolume = localVolume

                    var gestureAction = DragGestureAction.NONE

                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }

                        if (pressed.size == 1) {
                            val current = pressed[0].position
                            val deltaX = current.x - startX
                            val deltaY = current.y - startY
                            val absX = kotlin.math.abs(deltaX)
                            val absY = kotlin.math.abs(deltaY)

                            if (gestureAction == DragGestureAction.NONE) {
                                val dist = kotlin.math.sqrt(deltaX * deltaX + deltaY * deltaY)
                                if (dist > 45f) {
                                    if (absX >= absY) {
                                        gestureAction = DragGestureAction.SEEK
                                    } else if (absX <= 0.577f * absY) {
                                        if (startX < size.width * 0.333f) {
                                            gestureAction = DragGestureAction.BRIGHTNESS
                                        } else if (startX > size.width * 0.666f) {
                                            gestureAction = DragGestureAction.VOLUME
                                        } else {
                                            gestureAction = DragGestureAction.PREV_NEXT
                                        }
                                    }
                                }
                            }

                            when (gestureAction) {
                                DragGestureAction.SEEK -> {
                                    pressed[0].consume()
                                    val widthPx = size.width.toFloat().coerceAtLeast(1f)
                                    val maxSeekWindow = 90000L.coerceAtMost(durationMs)
                                    val seekDeltaMs = (deltaX / widthPx * maxSeekWindow).toLong()
                                    val targetPos = (initialSeekPos + seekDeltaMs).coerceIn(0L, durationMs)
                                    exoPlayer.seekTo(targetPos)
                                    currentPosMs = targetPos

                                    val deltaSec = (seekDeltaMs / 1000)
                                    val sign = if (deltaSec >= 0) "+${deltaSec}s" else "${deltaSec}s"
                                    hudIcon = if (deltaSec >= 0) Icons.Default.FastForward else Icons.Default.FastRewind
                                    hudText = "${formatDuration(targetPos)} / ${formatDuration(durationMs)} ($sign)"
                                    hudVisible = true
                                }
                                DragGestureAction.BRIGHTNESS -> {
                                    pressed[0].consume()
                                    val heightPx = size.height.toFloat().coerceAtLeast(1f)
                                    val delta = -deltaY / (heightPx * 0.25f)
                                    localBrightness = (initialBrightness + delta).coerceIn(0.2f, 1.8f)
                                    if (isSynced) onSyncBrightness(localBrightness)
                                    hudIcon = Icons.Default.Brightness6
                                    hudText = "亮度: ${(localBrightness * 100).roundToInt()}%"
                                    hudVisible = true
                                }
                                DragGestureAction.VOLUME -> {
                                    pressed[0].consume()
                                    val heightPx = size.height.toFloat().coerceAtLeast(1f)
                                    val deltaVol = -deltaY / (heightPx * 0.25f)
                                    localVolume = (initialVolume + deltaVol).coerceIn(0f, 1f)
                                    exoPlayer.volume = localVolume
                                    if (isSynced) onSyncVolume(localVolume)
                                    hudIcon = if (localVolume > 0) Icons.Default.VolumeUp else Icons.Default.VolumeMute
                                    hudText = "音量: ${(localVolume * 100).roundToInt()}%"
                                    hudVisible = true
                                }
                                DragGestureAction.PREV_NEXT -> {
                                    if (deltaY < -80f) {
                                        loopA = null
                                        loopB = null
                                        onNextMedia?.invoke()
                                        return@awaitEachGesture
                                    } else if (deltaY > 80f) {
                                        loopA = null
                                        loopB = null
                                        onPrevMedia?.invoke()
                                        return@awaitEachGesture
                                    }
                                }
                                DragGestureAction.NONE -> {}
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (gestureAction == DragGestureAction.NONE) {
                        val elapsed = System.currentTimeMillis() - startTime
                        if (elapsed < 350f) {
                            if (isPlaying) {
                                exoPlayer.pause()
                                showControls = true
                                onControlsStateChanged(true)
                            } else {
                                exoPlayer.play()
                                showControls = false
                                onControlsStateChanged(false)
                            }
                        }
                    }

                    if (gestureAction != DragGestureAction.NONE) {
                        coroutineScope.launch {
                            delay(600)
                            hudVisible = false
                        }
                    }
                }
            }
    )
    {
        // 先在 BoxWithConstraints 作用域内取成局部变量，避免嵌套 lambda 中隐式接收者被遮蔽
        val cellMaxWidth = this.maxWidth

        Box(
            modifier = Modifier
                .fillMaxSize()
                .align(Alignment.Center)
        ) {
            // Player surface
            key(cropToFill) {
            AndroidView(
                factory = { ctx ->
                    // 微裁剪需要 Zoom，SurfaceView 的独立图层不受父级裁剪，改用 TextureView 避免溢出到相邻格子；
                    // 其余模式仍用 SurfaceView，渲染路径保持不变
                    val layoutRes = if (cropToFill) {
                        R.layout.player_view_texture
                    } else {
                        R.layout.player_view
                    }
                    (LayoutInflater.from(ctx).inflate(layoutRes, null) as PlayerView).apply {
                        player = exoPlayer
                        // 自动布局的微裁剪填充：用 centerCrop 铺满格子，其余布局保持 fit
                        resizeMode = if (cropToFill) {
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        } else {
                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                        // 外挂字幕交给 PlayerView 内置 SubtitleView 渲染，每格 PlayerView 各自独立
                        subtitleView?.apply {
                            visibility = View.VISIBLE
                            setApplyEmbeddedStyles(false)
                            setApplyEmbeddedFontSizes(false)
                            setStyle(
                                CaptionStyleCompat(
                                    android.graphics.Color.WHITE,
                                    android.graphics.Color.TRANSPARENT,
                                    android.graphics.Color.TRANSPARENT,
                                    CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                                    android.graphics.Color.BLACK,
                                    null
                                )
                            )
                            setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                            setBottomPaddingFraction(0.08f)
                        }
                    }
                },
                update = { playerView ->
                    playerView.player = exoPlayer
                    playerView.resizeMode = if (cropToFill) {
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    } else {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .align(Alignment.Center)
            )
            }

            // Local Brightness Overlay
            if (localBrightness < 1.0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = (1.0f - localBrightness) * 0.85f))
                )
            } else if (localBrightness > 1.0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = (localBrightness - 1.0f) * 0.35f))
                )
            }

            // 暂停播放时内部浮层控件
            if (showControls) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x55000000))
                ) {
                    // 1. 紧贴视频画面顶边内部显示”截图-添加到播放列表-ab循环-交换位置-替换新视频-倍速“ 按钮
                    // 无背景；图标间距随画面宽度收紧，宽度不足时自动换行，换行后不裁切、不压缩图标尺寸
                    // 添加 statusBarsPadding 保持与系统状态栏的安全像素间隔，绝不遮挡
                    WrappingRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(horizontal = 2.dp)
                            .padding(vertical = 0.dp),
                        minSpacing = 6.dp,
                        maxItemsPerRow = 3,
                        verticalSpacing = 0.dp
                    ) {
                        // 按钮 0: 单格全屏 / 恢复网格（仅多窗口网格播放时显示）
                        if (totalSlots > 1 || isSlotFocused) {
                            IconButton(
                                onClick = {
                                    onToggleFullscreen()
                                    showControls = false
                                    onControlsStateChanged(false)
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSlotFocused) {
                                        Icons.Default.FullscreenExit
                                    } else {
                                        Icons.Default.Fullscreen
                                    },
                                    contentDescription = if (isSlotFocused) "恢复网格布局" else "单格全屏",
                                    tint = Color.White
                                )
                            }
                        }

                        // 按钮 1: 添加到播放列表（保存整段媒体，不做 AB 优先）
                        IconButton(
                            onClick = { playlistSaveIntent = PlaylistSaveIntent.WHOLE_MEDIA },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = "添加到播放列表", tint = Color.White)
                        }

                        // 按钮 3: ab循环
                        IconButton(
                            onClick = {
                                if (loopA == null) {
                                    loopA = exoPlayer.currentPosition
                                    showAppToast(context, "已设置A点: ${formatDuration(loopA!!)}")
                                } else if (loopB == null) {
                                    val current = exoPlayer.currentPosition
                                    if (current > loopA!!) {
                                        loopB = current
                                        showAppToast(context, "已设置B点: ${formatDuration(loopB!!)}")
                                    } else {
                                        loopB = (loopA!! + 10000L).coerceAtMost(durationMs)
                                    }
                                } else {
                                    loopA = null
                                    loopB = null
                                    showAppToast(context, "已清除A-B循环")
                                }
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Default.Repeat,
                                contentDescription = "ab循环",
                                tint = if (loopA != null && loopB != null) MaterialTheme.colorScheme.primary else Color.White
                            )
                        }

                        // 按钮 4: 交换位置 (仅分屏网格多窗口播放时有效并展示)
                        if (totalSlots > 1) {
                            IconButton(
                                onClick = { onRequestSwap() },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Default.SwapHoriz,
                                    contentDescription = "交换位置",
                                    tint = if (slotSwapSource == slotIndex) MaterialTheme.colorScheme.primary else Color.White
                                )
                            }
                        }

                        // 按钮 5: 替换新视频 (直接跳转到视频媒体库去选)
                        IconButton(
                            onClick = { onReplaceRequested() },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.ChangeCircle, contentDescription = "替换新视频", tint = Color.White)
                        }

                        // 按钮 6: 倍速功能按钮 (取代原溢出菜单，直接呼出倍速选择)
                        IconButton(
                            onClick = { showSpeedSubDialog = true },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Speed, contentDescription = "倍速", tint = Color.White)
                        }
                    }

                    // 画面中央显示”播放“按钮
                    IconButton(
                        onClick = {
                            exoPlayer.play()
                            showControls = false
                            onControlsStateChanged(false)
                        },
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(36.dp)
                            .background(Color(0xCC000000), CircleShape)
                            .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "播放",
                            tint = Color.White
                        )
                    }

                    // 紧贴视频画面底边内部（非网格底边）显示等同视频宽度的超简约进度条
                    // 超简约进度条（位于视频底部 1/8 位置，无背景条，时间文本显示在进度条上方）
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 0.dp)
                    ) {
                        // 只有开启 A-B 循环（选定了 A 点与 B 点）时，才显示“存入列表-导出”辅助按钮
                        if (loopA != null && loopB != null) {
                            val abIconSpacing = if (cellMaxWidth < 132.dp) 4.dp else 16.dp
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(abIconSpacing, Alignment.CenterHorizontally),
                                modifier = Modifier.fillMaxWidth().padding(bottom = 1.dp)
                            ) {
                                IconButton(
                                    onClick = { playlistSaveIntent = PlaylistSaveIntent.AB_CLIP },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.PlaylistAdd,
                                        contentDescription = "存入列表",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }

                                IconButton(
                                    onClick = { onExportLoop(media, loopA!!, loopB!!) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Download,
                                        contentDescription = "导出",
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }

                        // 时间文本显示在进度条上方（始终显示）
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)
                        ) {
                            Text(
                                text = formatDuration(currentPosMs),
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                            Text(
                                text = formatDuration(durationMs),
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        }

                        // 纯净极简细线进度条 + A-B循环标记点位 + 播放前端小球 (Canvas 渲染，始终显示)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(28.dp)
                                .pointerInput(exoPlayer, durationMs) {
                                    detectTapGestures { offset ->
                                        if (durationMs > 0) {
                                            val fraction = (offset.x / size.width).coerceIn(0f, 1f)
                                            val newPos = (fraction * durationMs).toLong()
                                            exoPlayer.seekTo(newPos)
                                            currentPosMs = newPos
                                        }
                                    }
                                }
                                .pointerInput(exoPlayer, durationMs) {
                                    detectDragGestures { change, _ ->
                                        change.consume()
                                        if (durationMs > 0) {
                                            val fraction = (change.position.x / size.width).coerceIn(0f, 1f)
                                            val newPos = (fraction * durationMs).toLong()
                                            exoPlayer.seekTo(newPos)
                                            currentPosMs = newPos
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            val progress = if (durationMs > 0) (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                            val progressAccent = MaterialTheme.colorScheme.primary

                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(16.dp)
                                    .padding(horizontal = 2.dp)
                            ) {
                                val width = size.width
                                val centerY = size.height / 2f
                                val trackHeight = 3.dp.toPx()

                                // 1. 未播放背景线
                                drawLine(
                                    color = progressAccent.copy(alpha = 0.35f),
                                    start = Offset(width * progress, centerY),
                                    end = Offset(width, centerY),
                                    strokeWidth = trackHeight,
                                    cap = StrokeCap.Round
                                )

                                // 2. 已播放进度条
                                drawLine(
                                    color = progressAccent,
                                    start = Offset(0f, centerY),
                                    end = Offset(width * progress, centerY),
                                    strokeWidth = trackHeight,
                                    cap = StrokeCap.Round
                                )

                                // 3. A点标记（设置了 A 点即显示）
                                if (loopA != null && durationMs > 0) {
                                    val fA = (loopA!!.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                                    drawCircle(
                                        color = Color(0xFFFF5252),
                                        radius = 3.5.dp.toPx(),
                                        center = Offset(width * fA, centerY)
                                    )
                                }

                                // 4. B点标记（设置了 B 点即显示）
                                if (loopB != null && durationMs > 0) {
                                    val fB = (loopB!!.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                                    drawCircle(
                                        color = Color(0xFFFF5252),
                                        radius = 3.5.dp.toPx(),
                                        center = Offset(width * fB, centerY)
                                    )
                                }

                                // 5. 播放前端小球 (Thumb)
                                drawCircle(
                                    color = progressAccent,
                                    radius = 4.dp.toPx(),
                                    center = Offset(width * progress, centerY)
                                )
                            }
                        }
                    }
                }
            }

            // 串流失败提示与重试入口（本地文件路径不会进入这里）
            streamError?.let { message ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xCC000000)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = message,
                            color = Color.White,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(onClick = {
                            streamError = null
                            exoPlayer.prepare()
                            exoPlayer.play()
                        }) {
                            Text("重试")
                        }
                    }
                }
            }

            // 交换位置：如果是网格播放，其它音视频画面中心会出现”换到这里“，点击后两个网格交换视频内容
            if (slotSwapSource != null && slotSwapSource != slotIndex) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.9f))
                        .clickable { onRequestSwap() }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("换到这里", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }

        // Gesture HUD feedback
        AnimatedVisibility(
            visible = hudVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xDD000000)),
                modifier = Modifier.padding(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    hudIcon?.let { icon ->
                        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(hudText, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // 倍速选择弹窗
    if (showSpeedSubDialog) {
        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        AlertDialog(
            onDismissRequest = { showSpeedSubDialog = false },
            title = { Text("选择播放倍速") },
            text = {
                Column {
                    speeds.forEach { sp ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    playbackSpeed = sp
                                    exoPlayer.setPlaybackSpeed(sp)
                                    showSpeedSubDialog = false
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp)
                        ) {
                            RadioButton(
                                selected = (playbackSpeed == sp),
                                onClick = {
                                    playbackSpeed = sp
                                    exoPlayer.setPlaybackSpeed(sp)
                                    showSpeedSubDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("${sp}x", fontSize = 14.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSpeedSubDialog = false }) { Text("关闭") }
            }
        )
    }

    // 视频卡片与 A-B 工具栏共用同一个弹窗，仅保存内容不同
    playlistSaveIntent?.let { intent ->
        val isAbClip = intent == PlaylistSaveIntent.AB_CLIP && loopA != null && loopB != null
        AddToPlaylistDialog(
            playlists = availablePlaylists,
            title = "添加到播放列表",
            confirmLabel = "保存",
            hint = if (isAbClip) {
                "保存 A-B 片段【${media.title}】到所选列表。"
            } else {
                "保存整段内容【${media.title}】到所选列表。"
            },
            allowCreate = true,
            onConfirm = { name, _ ->
                if (isAbClip) {
                    onSaveLoopToPlaylist(media, loopA, loopB, name, media.mediaKind)
                } else {
                    onSaveLoopToPlaylist(media, null, null, name, media.mediaKind)
                }
                playlistSaveIntent = null
            },
            onDismiss = { playlistSaveIntent = null }
        )
    }
}

/** 三处保存入口中，单窗口内两种保存内容的区分 */
private enum class PlaylistSaveIntent {
    /** 视频卡片上的「添加到播放列表」：保存整段媒体，即使存在 A-B 循环也不截取 */
    WHOLE_MEDIA,
    /** A-B 工具栏里的「存入列表」：保存 A-B 循环片段 */
    AB_CLIP
}

/** 是否为网络串流地址（本地文件与 SAF 媒体不展示串流错误浮层） */
private fun isStreamUri(uri: String): Boolean {
    val scheme = uri.substringBefore("://", "").lowercase()
    return scheme == "http" || scheme == "https" || scheme == "rtsp" || scheme == "rtsps"
}

/** 将播放错误映射为可读的失败原因 */
private fun describeStreamError(error: PlaybackException): String = when (error.errorCode) {
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "连接超时，请检查网络或稍后重试"
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED -> "无法连接到该地址，可能已失效"
    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "服务器返回 HTTP 错误，地址可能不可用"
    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "地址不可用（流或文件不存在）"
    PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE -> "服务器返回了无法识别的内容类型"
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
    PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED -> "串流格式不受支持"
    else -> "串流播放失败（${error.errorCodeName}）"
}

/** 根据链接后缀推断 HLS / DASH 类型，便于 ExoPlayer 正确选择媒体源 */
private fun streamMimeType(url: String): String? {
    val lower = url.substringBefore('?').lowercase()
    return when {
        lower.endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
        lower.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
        else -> null
    }
}

/**
 * 图片格子：ImageDecoder / AnimatedImageDrawable 渲染（API 28+，低版本 BitmapFactory 回退）。
 * 不创建 ExoPlayer，因此不会占用解码器或音频输出；离开组合时释放动图解码资源。
 */
@Composable
private fun ImagePlayerCell(
    media: MediaItem,
    slotIndex: Int,
    totalSlots: Int,
    slotSwapSource: Int?,
    onControlsStateChanged: (Boolean) -> Unit,
    onReplaceRequested: () -> Unit,
    onRequestSwap: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showControls by remember(media.uri) { mutableStateOf(false) }
    var zoomScale by remember(media.uri) { mutableFloatStateOf(1f) }
    var lastPinchDistance by remember(media.uri) { mutableFloatStateOf(0f) }

    fun toggleControls() {
        showControls = !showControls
        onControlsStateChanged(showControls)
    }

    DisposableEffect(media.uri) {
        onDispose { onControlsStateChanged(false) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clipToBounds()
            .pointerInput(media.uri) {
                detectTapGestures { toggleControls() }
            }
            .pointerInput(media.uri) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    lastPinchDistance = 0f
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size >= 2) {
                            val distance = (pressed[0].position - pressed[1].position).getDistance()
                            if (lastPinchDistance > 0f) {
                                zoomScale = (zoomScale * distance / lastPinchDistance).coerceIn(1f, 4f)
                            }
                            lastPinchDistance = distance
                            pressed.forEach { it.consume() }
                        } else {
                            lastPinchDistance = 0f
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        AnimatedImageView(
            uriString = media.uri,
            path = media.path,
            contentDescription = media.title,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoomScale
                    scaleY = zoomScale
                }
        )

        if (showControls) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 换位置：与视频格子上的交换按钮一致
                if (totalSlots > 1) {
                    IconButton(onClick = {
                        showControls = false
                        onControlsStateChanged(false)
                        onRequestSwap()
                    }) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = "换位置", tint = Color.White)
                    }
                }
                // 替换：与视频格子上的替换按钮一致
                IconButton(onClick = {
                    showControls = false
                    onControlsStateChanged(false)
                    onReplaceRequested()
                }) {
                    Icon(Icons.Default.ChangeCircle, contentDescription = "替换媒体", tint = Color.White)
                }
            }
        }

        // 换位置目标提示：绘制在图片之上，避免被图片遮挡
        if (slotSwapSource != null && slotSwapSource != slotIndex) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(22.dp))
                    .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(22.dp))
                    .clickable {
                        onControlsStateChanged(false)
                        onRequestSwap()
                    }
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "换到这里",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        }
    }
}