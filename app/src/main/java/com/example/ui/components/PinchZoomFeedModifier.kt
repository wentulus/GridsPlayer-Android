package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 媒体网格统一间距：媒体库与文件夹共用，避免再次分叉 */
val MediaGridSpacing = 2.dp

private const val ZOOM_SETTLE_DURATION_MS = 160
private const val ZOOM_FADE_DURATION_MS = 170
private const val ZOOM_FADE_START_ALPHA = 0.45f
private const val GRID_MIN_COLUMNS = 3
private const val GRID_MAX_COLUMNS = 8

/**
 * 网格 / 列表缩略图的连续双指缩放状态。
 *
 * 手势过程中 [tier] 实时跟随手指，两种模式统一使用「列数等价档位」：
 * 网格直接对应列数，列表的 1–6 档对应 3–8 列，因此缩略图尺寸与手感完全一致。
 * 松手后提交最近的整数档位并淡入落位，不使用弹簧动画。
 * 单指滑动与点击不受影响。
 */
@Stable
class MediaPinchZoomState(
    private val tierMin: Float,
    private val tierMax: Float,
    private val onCommit: (Int) -> Unit,
    private val scope: CoroutineScope
) {
    /** 连续档位，手势中随手指变化 */
    var tier by mutableFloatStateOf(tierMin)
        private set

    private var startTier = tierMin
    private var gesturing = false
    private var externalTier = tierMin.roundToInt()
    private var settleJob: Job? = null

    val modifier: Modifier = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            startTier = tier
            var accumulated = 1f
            var zoomed = false

            do {
                val event = awaitPointerEvent()
                val pressedCount = event.changes.count { it.pressed }
                if (pressedCount >= 2) {
                    val zoom = event.calculateZoom()
                    if (zoom > 0f && zoom.isFinite() && zoom != 1f) {
                        accumulated *= zoom
                        zoomed = true
                        gesturing = true
                        settleJob?.cancel()
                        event.changes.forEach { it.consume() }
                        tier = (startTier / accumulated).coerceIn(tierMin, tierMax)
                    }
                }
            } while (event.changes.any { it.pressed })

            if (zoomed) {
                gesturing = false
                val target = tier.roundToInt().coerceIn(tierMin.toInt(), tierMax.toInt())
                onCommit(target)
                settleJob = scope.launch {
                    animate(
                        initialValue = tier,
                        targetValue = target.toFloat(),
                        animationSpec = tween(ZOOM_SETTLE_DURATION_MS)
                    ) { value, _ -> tier = value }
                    // 落位期间若外部档位已变化（如切换选项卡 / 子页），以外部值为准
                    if (externalTier != target) tier = externalTier.toFloat()
                }
            }
        }
    }

    /** 外部（持久化设置）档位变化时同步，手势与落位动画期间不打断 */
    fun syncTo(externalTier: Int) {
        this.externalTier = externalTier
        if (gesturing || settleJob?.isActive == true) return
        if (abs(tier - externalTier) > 0.01f) tier = externalTier.toFloat()
    }
}

/**
 * @param currentTier 当前「选项卡 + 子页」已持久化的档位，统一为列数等价档位（3..8）
 * @param tierRange 列数等价档位范围，两种模式均为 3..8
 */
@Composable
fun rememberMediaPinchZoomState(
    currentTier: Int,
    tierRange: IntRange,
    onTierCommit: (Int) -> Unit
): MediaPinchZoomState {
    val scope = rememberCoroutineScope()
    val commit by rememberUpdatedState(onTierCommit)
    val state = remember(tierRange) {
        MediaPinchZoomState(
            tierMin = tierRange.first.toFloat(),
            tierMax = tierRange.last.toFloat(),
            onCommit = { commit(it) },
            scope = scope
        ).also { created ->
            created.syncTo(currentTier)
        }
    }
    LaunchedEffect(currentTier) { state.syncTo(currentTier) }
    return state
}

/**
 * 网格连续缩放的视觉状态。
 *
 * 每层网格仍按整数列数布局，通过一个补偿缩放让格子的视觉宽度等于「连续列数」下的尺寸，
 * 因此缩略图尺寸随捏合连续变化；跨列时整层从 0.45 淡入到 1，遮住重排的瞬间。
 */
@Stable
class GridZoomVisual(
    val columns: Int,
    private val compensationScale: () -> Float,
    private val fadeAlpha: () -> Float
) {
    fun modifier(): Modifier = Modifier.graphicsLayer {
        val scale = compensationScale()
        scaleX = scale
        scaleY = scale
        alpha = fadeAlpha()
    }
}

/**
 * 连续列数只在跨过整数列时触发重组，其余时间只在绘制阶段读取，
 * 避免连续缩放时逐帧重组列表内容与缩略图请求。
 */
@Composable
fun rememberGridZoomVisual(zoomState: MediaPinchZoomState): GridZoomVisual {
    val columnsState = remember(zoomState) {
        derivedStateOf {
            zoomState.tier.roundToInt().coerceIn(GRID_MIN_COLUMNS, GRID_MAX_COLUMNS)
        }
    }
    val columns = columnsState.value

    val fade = remember { Animatable(1f) }
    var lastColumns by remember { mutableIntStateOf(columns) }
    LaunchedEffect(columns) {
        if (columns == lastColumns) return@LaunchedEffect
        lastColumns = columns
        fade.snapTo(ZOOM_FADE_START_ALPHA)
        fade.animateTo(1f, tween(ZOOM_FADE_DURATION_MS))
    }

    return GridZoomVisual(
        columns = columns,
        compensationScale = { columns / zoomState.tier.coerceAtLeast(1f) },
        fadeAlpha = { fade.value }
    )
}
