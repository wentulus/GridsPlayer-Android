package com.example.ui.components

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.GridAutoLayout
import com.example.model.GridLayoutDef
import com.example.model.PresetGridLayouts
import com.example.ui.screens.GridDiagramCard
import com.example.ui.screens.rememberScreenRatios

/**
 * 网格选择页，分三组并用分割线区分：
 * 1. 自动模式：按各视频宽高比自动计算最佳布局，可选“微裁剪填充”；
 * 2. 自定义：行数 / 列数两行显示，调整其一时另一个自动补足；
 * 3. 预设：竖屏 / 横屏布局用标签页左右切换。
 */
@Composable
fun GridLayoutSelectorDialog(
    mediaAspectRatios: List<Float>,
    customGrids: List<GridLayoutDef>,
    onLayoutSelect: (GridLayoutDef) -> Unit,
    onDismiss: () -> Unit
) {
    val mediaCount = mediaAspectRatios.size
    val (portraitRatio, landscapeRatio) = rememberScreenRatios()
    val configuration = LocalConfiguration.current
    val screenAspect = remember(configuration.screenWidthDp, configuration.screenHeightDp) {
        val width = configuration.screenWidthDp.toFloat()
        val height = configuration.screenHeightDp.toFloat()
        if (width > 0f && height > 0f) width / height else portraitRatio
    }

    val total = mediaCount.coerceAtLeast(1)
    // 自定义组默认行数、列数均为 1
    var rows by remember { mutableIntStateOf(1) }
    var cols by remember { mutableIntStateOf(1) }
    var cropToFill by remember { mutableStateOf(false) }
    var presetTab by remember { mutableIntStateOf(0) }

    fun updateRows(target: Int) {
        val newRows = target.coerceIn(1, total)
        rows = newRows
        // 用媒体数除以用户调整的值，动态补足另一个值
        cols = ((total + newRows - 1) / newRows).coerceAtLeast(1)
    }

    fun updateCols(target: Int) {
        val newCols = target.coerceIn(1, total)
        cols = newCols
        rows = ((total + newCols - 1) / newCols).coerceAtLeast(1)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.86f)
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text(
                    text = "选择分屏网格布局",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (mediaCount > 0) {
                    Text(
                        text = "已选 $mediaCount 个媒体，将按所选网格同屏同步播放",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    // ---------- 1. 自动模式 ----------
                    SectionTitle("自动模式")
                    Text(
                        text = "最多支持 16 个视频（当前 $mediaCount 个），按各视频宽高比自动计算最佳布局",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Switch(
                                checked = cropToFill,
                                onCheckedChange = { cropToFill = it }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text("微裁剪填充", fontSize = 12.sp)
                                Text(
                                    text = if (cropToFill) "铺满屏幕，边缘少量裁切" else "保持完整画面，可能有黑边",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        PlayButton(
                            enabled = mediaCount in 1..16,
                            onClick = {
                                onLayoutSelect(
                                    GridAutoLayout.build(
                                        aspectRatios = mediaAspectRatios,
                                        screenAspect = screenAspect,
                                        cropToFill = cropToFill
                                    )
                                )
                            }
                        )
                    }

                    GroupDivider()

                    // ---------- 2. 自定义 ----------
                    SectionTitle("自定义")
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            CounterRow(
                                label = "行数",
                                value = rows,
                                canDecrease = rows > 1,
                                canIncrease = rows < total,
                                onDecrease = { updateRows(rows - 1) },
                                onIncrease = { updateRows(rows + 1) }
                            )
                            CounterRow(
                                label = "列数",
                                value = cols,
                                canDecrease = cols > 1,
                                canIncrease = cols < total,
                                onDecrease = { updateCols(cols - 1) },
                                onIncrease = { updateCols(cols + 1) }
                            )
                        }
                        PlayButton(
                            onClick = {
                                onLayoutSelect(
                                    GridLayoutDef(
                                        id = "custom_quick_${rows}x$cols",
                                        name = "自定义 ${rows}×$cols",
                                        category = "GENERAL",
                                        panes = PresetGridLayouts.uniformPanes(rows, cols)
                                    )
                                )
                            }
                        )
                    }

                    GroupDivider()

                    // ---------- 3. 预设 ----------
                    SectionTitle("预设")
                    Spacer(modifier = Modifier.height(6.dp))
                    TabRow(
                        selectedTabIndex = presetTab,
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Tab(
                            selected = presetTab == 0,
                            onClick = { presetTab = 0 },
                            text = { Text("竖屏布局", fontSize = 13.sp) }
                        )
                        Tab(
                            selected = presetTab == 1,
                            onClick = { presetTab = 1 },
                            text = { Text("横屏布局", fontSize = 13.sp) }
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    // 支持左右划动切换竖屏 / 横屏预设
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(Unit) {
                                var dragTotal = 0f
                                val threshold = 56.dp.toPx()
                                detectHorizontalDragGestures(
                                    onDragStart = { dragTotal = 0f },
                                    onHorizontalDrag = { _, dragAmount -> dragTotal += dragAmount },
                                    onDragCancel = { dragTotal = 0f },
                                    onDragEnd = {
                                        if (dragTotal <= -threshold) {
                                            presetTab = 1
                                        } else if (dragTotal >= threshold) {
                                            presetTab = 0
                                        }
                                    }
                                )
                            }
                    ) {
                        if (presetTab == 0) {
                            PresetRowGroup(
                                layouts = PresetGridLayouts.portraitPresets +
                                    customGrids.filter { it.category == "PORTRAIT" },
                                columns = 3,
                                aspectRatio = portraitRatio,
                                onSelect = onLayoutSelect
                            )
                        } else {
                            PresetRowGroup(
                                layouts = PresetGridLayouts.landscapePresets +
                                    customGrids.filter { it.category == "LANDSCAPE" },
                                columns = 2,
                                aspectRatio = landscapeRatio,
                                onSelect = onLayoutSelect
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("取消")
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun GroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 12.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    )
}

/** 自动模式与自定义共用的播放按钮，保证大小、样式、水平位置完全一致 */
@Composable
private fun PlayButton(
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.size(40.dp)
    ) {
        Icon(
            imageVector = Icons.Default.PlayArrow,
            contentDescription = "播放",
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun CounterRow(
    label: String,
    value: Int,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            modifier = Modifier.width(34.dp)
        )
        StepButton(
            icon = Icons.Default.Remove,
            contentDescription = "减少$label",
            enabled = canDecrease,
            onClick = onDecrease
        )
        Text(
            text = "$value",
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(24.dp)
        )
        StepButton(
            icon = Icons.Default.Add,
            contentDescription = "增加$label",
            enabled = canIncrease,
            onClick = onIncrease
        )
    }
}

@Composable
private fun StepButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    FilledTonalIconButton(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        modifier = Modifier.size(30.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun PresetRowGroup(
    layouts: List<GridLayoutDef>,
    columns: Int,
    aspectRatio: Float,
    onSelect: (GridLayoutDef) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        layouts.chunked(columns).forEach { rowLayouts ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowLayouts.forEach { layout ->
                    Box(modifier = Modifier.weight(1f)) {
                        GridDiagramCard(
                            layout = layout,
                            aspectRatio = aspectRatio,
                            onClick = { onSelect(layout) }
                        )
                    }
                }
                repeat(columns - rowLayouts.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
