package com.example.ui.screens

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.MediaItem
import com.example.model.mediaKind
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.GridLayoutSelectorDialog
import com.example.util.AnimatedImageView
import com.example.viewmodel.GridsPlayerUiState
import com.example.viewmodel.GridsPlayerViewModel
import kotlin.math.abs

/**
 * 图片播放页：左右滑动切换、上下滑动亮度、双指缩放 1–4 倍、单击显隐浮动控件。
 * 不做自动翻页，翻页完全由手势驱动；离屏页面随 Pager 销毁释放动图解码资源。
 */
@Composable
fun ImageViewerScreen(
    viewModel: GridsPlayerViewModel,
    uiState: GridsPlayerUiState,
    modifier: Modifier = Modifier
) {
    val images = uiState.waterfallMediaList
    if (images.isEmpty()) {
        BackHandler { viewModel.exitPlayback() }
        return
    }

    val pagerState = rememberPagerState(
        initialPage = uiState.waterfallInitialIndex.coerceIn(0, images.lastIndex),
        pageCount = { images.size }
    )

    var showControls by remember { mutableStateOf(false) }
    var showPlaylistDialog by remember { mutableStateOf(false) }
    var showTimerDialog by remember { mutableStateOf(false) }
    var showLayoutPicker by remember { mutableStateOf(false) }
    var brightness by remember { mutableFloatStateOf(1f) }

    BackHandler { viewModel.exitPlayback() }

    // 查看图片期间保持屏幕常亮
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            ImageViewerPage(
                media = images[page],
                brightness = brightness,
                onBrightnessChange = { brightness = it },
                onTap = { showControls = !showControls }
            )
        }

        // 顶部信息与返回
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .statusBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                IconButton(onClick = { viewModel.exitPlayback() }) {
                    Icon(Icons.Default.Close, contentDescription = "退出", tint = Color.White)
                }
                Text(
                    text = "${pagerState.currentPage + 1} / ${images.size}",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = images.getOrNull(pagerState.currentPage)?.title.orEmpty(),
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
        }

        // 底部浮动控件组：与网格播放一致的 5 项（换布局 / 存播放列表 / 联动 / 倒计时 / 退出）
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(bottom = 28.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(28.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                // 1. 换网格布局：把当前图片带入所选布局播放
                IconButton(onClick = { showLayoutPicker = true }) {
                    Icon(Icons.Default.GridView, contentDescription = "换网格布局", tint = Color.White)
                }
                // 2. 存储当前布局为播放列表（单图播放时保存当前图片）
                IconButton(onClick = { showPlaylistDialog = true }) {
                    Icon(
                        Icons.AutoMirrored.Filled.PlaylistAdd,
                        contentDescription = "存储当前布局为播放列表",
                        tint = Color.White
                    )
                }
                // 3. 联动：亮度-音量联动开关
                IconButton(onClick = { viewModel.toggleSyncControls() }) {
                    Icon(
                        imageVector = if (uiState.isSyncedControls) Icons.Default.Lock else Icons.Default.LockOpen,
                        contentDescription = "联动",
                        tint = if (uiState.isSyncedControls) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            Color.White
                        }
                    )
                }
                // 4. 倒计时关闭
                IconButton(onClick = { showTimerDialog = true }) {
                    Icon(
                        Icons.Default.Timer,
                        contentDescription = "倒计时关闭",
                        tint = if (uiState.sleepTimerMinutes > 0) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            Color.White
                        }
                    )
                }
                // 5. 退出
                IconButton(onClick = { viewModel.exitPlayback() }) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "退出",
                        tint = Color(0xFFFF5252)
                    )
                }
            }
        }
    }

    if (showLayoutPicker) {
        GridLayoutSelectorDialog(
            mediaAspectRatios = listOf(
                images.getOrNull(pagerState.currentPage)?.aspectRatio ?: (16f / 9f)
            ),
            customGrids = uiState.customGrids,
            onLayoutSelect = { layout ->
                val current = images.getOrNull(pagerState.currentPage)
                if (current != null) {
                    viewModel.startGridPlayback(layout, listOf(current))
                }
                showLayoutPicker = false
            },
            onDismiss = { showLayoutPicker = false }
        )
    }

    if (showPlaylistDialog) {
        val current = images.getOrNull(pagerState.currentPage)
        AddToPlaylistDialog(
            playlists = uiState.playlists,
            title = "添加到播放列表",
            confirmLabel = "保存",
            hint = current?.let { "保存「${it.title}」到所选列表，或新建列表。" },
            allowCreate = true,
            onConfirm = { name, _ ->
                if (current != null) {
                    viewModel.saveLoopToPlaylist(current, null, null, name, current.mediaKind)
                }
                showPlaylistDialog = false
            },
            onDismiss = { showPlaylistDialog = false }
        )
    }

    if (showTimerDialog) {
        AlertDialog(
            onDismissRequest = { showTimerDialog = false },
            title = { Text("定时关闭") },
            text = {
                Column {
                    listOf(0, 15, 30, 60, 90).forEach { minutes ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            RadioButton(
                                selected = uiState.sleepTimerMinutes == minutes,
                                onClick = {
                                    viewModel.setSleepTimer(minutes)
                                    showTimerDialog = false
                                }
                            )
                            Text(if (minutes == 0) "关闭" else "$minutes 分钟", fontSize = 14.sp)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showTimerDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun ImageViewerPage(
    media: MediaItem,
    brightness: Float,
    onBrightnessChange: (Float) -> Unit,
    onTap: () -> Unit
) {
    var zoom by remember(media.uri) { mutableFloatStateOf(1f) }
    var lastPinchDistance by remember(media.uri) { mutableFloatStateOf(0f) }
    val latestBrightness by rememberUpdatedState(brightness)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .pointerInput(media.uri) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startY = down.position.y
                    val startBrightness = latestBrightness
                    var verticalMode: Boolean? = null
                    var moved = false
                    lastPinchDistance = 0f
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size >= 2) {
                            val distance = (pressed[0].position - pressed[1].position).getDistance()
                            if (lastPinchDistance > 0f) {
                                zoom = (zoom * distance / lastPinchDistance).coerceIn(1f, 4f)
                            }
                            lastPinchDistance = distance
                            moved = true
                            pressed.forEach { it.consume() }
                        } else if (pressed.size == 1) {
                            lastPinchDistance = 0f
                            val change = pressed[0]
                            val dx = change.position.x - down.position.x
                            val dy = change.position.y - down.position.y
                            if (verticalMode == null &&
                                (abs(dx) > viewConfiguration.touchSlop || abs(dy) > viewConfiguration.touchSlop)
                            ) {
                                verticalMode = abs(dy) > abs(dx)
                            }
                            if (verticalMode == true) {
                                val delta = -(change.position.y - startY) / size.height * 1.6f
                                onBrightnessChange((startBrightness + delta).coerceIn(0.1f, 1f))
                                change.consume()
                                moved = true
                            } else if (verticalMode == false) {
                                moved = true
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    // 松手时接近 1 倍则吸附回 1 倍
                    if (zoom < 1.08f && zoom != 1f) zoom = 1f
                    if (!moved) onTap()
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
                    scaleX = zoom
                    scaleY = zoom
                }
        )

        // 亮度遮罩（上下滑动调节）
        val dim = ((1f - brightness).coerceIn(0f, 1f)) * 0.6f
        if (dim > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dim))
            )
        }
    }
}
