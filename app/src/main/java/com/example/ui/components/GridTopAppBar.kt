package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SubtitlesOff
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.example.model.AppThemeMode
import com.example.model.DisplayMode
import com.example.model.SortOption
import com.example.model.ThumbnailCardStyle
import com.example.model.ViewDisplayMode

/** 溢出菜单中可展开的二级选项 */
private enum class OverflowSection { NONE, BACKGROUND, THEME }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GridsTopAppBar(
    onReturnToPlayingClick: () -> Unit,
    onWaterfallClick: () -> Unit,
    currentTheme: AppThemeMode,
    onThemeSelect: (AppThemeMode) -> Unit,
    displayMode: DisplayMode,
    onDisplayModeSelect: (DisplayMode) -> Unit,
    thumbnailCardStyle: ThumbnailCardStyle,
    thumbnailCrop: Boolean,
    currentDisplayMode: ViewDisplayMode,
    currentSortOption: SortOption,
    onViewSettingsChange: (ViewDisplayMode, SortOption, Boolean, Boolean) -> Unit,
    onRefreshMedia: () -> Unit,
    onAboutClick: () -> Unit,
    isWaterfallEnabled: Boolean = true
) {
    var showMenu by remember { mutableStateOf(false) }
    var expandedSection by remember { mutableStateOf(OverflowSection.NONE) }
    var showViewDialog by remember { mutableStateOf(false) }

    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            titleContentColor = MaterialTheme.colorScheme.onBackground
        ),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 4.dp)
            ) {
                Text(
                    text = "Grids",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = (-0.5).sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("app_title")
                )
            }
        },
        actions = {
            // [播放] 回到正在播放的内容
            IconButton(
                onClick = onReturnToPlayingClick,
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    .size(40.dp)
                    .testTag("btn_return_to_playing")
            ) {
                // 固定主题色，不随播放状态变化
                GridPlayIcon(
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // [瀑布流]
            IconButton(
                onClick = onWaterfallClick,
                enabled = isWaterfallEnabled,
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        if (isWaterfallEnabled) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    )
                    .size(40.dp)
                    .testTag("waterfall_mode_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                    contentDescription = "瀑布流连播",
                    tint = if (isWaterfallEnabled) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.4f),
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // [视图] 点击弹出供选择视图模式（网格/列表）和排序方式的页面
            IconButton(
                onClick = { showViewDialog = true },
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    .size(40.dp)
                    .testTag("view_mode_button")
            ) {
                Icon(
                    // 用「调节」图标区分于网格视图图标，表示视图与排序设置
                    imageVector = Icons.Default.Tune,
                    contentDescription = "视图与排序",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // [溢出菜单]
            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.testTag("overflow_menu_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "溢出菜单",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (showMenu) {
                    val density = LocalDensity.current
                    Popup(
                        alignment = Alignment.TopEnd,
                        offset = IntOffset(
                            x = 0,
                            y = with(density) { 56.dp.roundToPx() }
                        ),
                        onDismissRequest = {
                            showMenu = false
                            expandedSection = OverflowSection.NONE
                        },
                        properties = PopupProperties(focusable = true)
                    ) {
                        Row(verticalAlignment = Alignment.Top) {
                            // 左侧：展开的二级选项（背景 / 主题），在菜单列的左侧展开
                            if (expandedSection != OverflowSection.NONE) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 3.dp,
                                    shadowElevation = 3.dp,
                                    modifier = Modifier
                                        .padding(end = 6.dp)
                                        .widthIn(max = 220.dp)
                                ) {
                                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                        when (expandedSection) {
                                            OverflowSection.BACKGROUND -> {
                                                DisplayMode.entries.forEach { mode ->
                                                    OverflowOptionRow(
                                                        label = mode.title,
                                                        selected = mode == displayMode,
                                                        leading = {
                                                            RadioButton(
                                                                selected = mode == displayMode,
                                                                onClick = null
                                                            )
                                                        },
                                                        onClick = { onDisplayModeSelect(mode) }
                                                    )
                                                }
                                            }
                                            OverflowSection.THEME -> {
                                                AppThemeMode.entries.forEach { mode ->
                                                    OverflowOptionRow(
                                                        label = mode.title,
                                                        selected = mode == currentTheme,
                                                        leading = {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(20.dp)
                                                                    .clip(CircleShape)
                                                                    .background(mode.primary)
                                                            )
                                                        },
                                                        onClick = { onThemeSelect(mode) }
                                                    )
                                                }
                                            }
                                            OverflowSection.NONE -> Unit
                                        }
                                    }
                                }
                            }

                            // 右侧：主菜单列（背景 / 主题 / 刷新媒体库 / 关于）
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 3.dp,
                                shadowElevation = 3.dp
                            ) {
                                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                    OverflowMenuRow(
                                        label = "背景",
                                        icon = Icons.Default.Brightness6,
                                        iconTint = MaterialTheme.colorScheme.primary,
                                        showArrow = true,
                                        expanded = expandedSection == OverflowSection.BACKGROUND,
                                        onClick = {
                                            expandedSection = if (expandedSection == OverflowSection.BACKGROUND) {
                                                OverflowSection.NONE
                                            } else {
                                                OverflowSection.BACKGROUND
                                            }
                                        }
                                    )
                                    OverflowMenuRow(
                                        label = "主题",
                                        icon = Icons.Default.ColorLens,
                                        iconTint = MaterialTheme.colorScheme.primary,
                                        showArrow = true,
                                        expanded = expandedSection == OverflowSection.THEME,
                                        onClick = {
                                            expandedSection = if (expandedSection == OverflowSection.THEME) {
                                                OverflowSection.NONE
                                            } else {
                                                OverflowSection.THEME
                                            }
                                        }
                                    )
                                    OverflowMenuRow(
                                        label = "刷新媒体库",
                                        icon = Icons.Default.Refresh,
                                        iconTint = MaterialTheme.colorScheme.primary,
                                        onClick = {
                                            showMenu = false
                                            expandedSection = OverflowSection.NONE
                                            onRefreshMedia()
                                        }
                                    )
                                    OverflowMenuRow(
                                        label = "关于",
                                        icon = Icons.Default.Info,
                                        iconTint = MaterialTheme.colorScheme.primary,
                                        onClick = {
                                            showMenu = false
                                            expandedSection = OverflowSection.NONE
                                            onAboutClick()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    )

    // View & Sort Dialog（媒体信息开关并入此处，仅在网格模式下可选）
    if (showViewDialog) {
        ViewAndSortDialog(
            currentMode = currentDisplayMode,
            currentSort = currentSortOption,
            showMediaInfo = thumbnailCardStyle == ThumbnailCardStyle.FULL_INFO,
            cropThumbnail = thumbnailCrop,
            onApply = { mode, sort, showInfo, crop ->
                onViewSettingsChange(mode, sort, showInfo, crop)
                showViewDialog = false
            },
            onDismiss = { showViewDialog = false }
        )
    }

    // Theme / Display 选项已合并进溢出菜单的展开区域，不再弹出对话框
}

/**
 * 「网格播放」图标：2x2 网格，右下角替换为播放三角，固定单色绘制。
 */
@Composable
private fun GridPlayIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val gap = size.width * 0.12f
        val cell = (size.width - gap) / 2f
        val radius = CornerRadius(cell * 0.22f)
        drawRoundRect(tint, Offset(0f, 0f), Size(cell, cell), radius)
        drawRoundRect(tint, Offset(cell + gap, 0f), Size(cell, cell), radius)
        drawRoundRect(tint, Offset(0f, cell + gap), Size(cell, cell), radius)

        val left = cell + gap
        val top = cell + gap
        val inset = cell * 0.14f
        val path = Path().apply {
            moveTo(left + inset, top + inset)
            lineTo(left + inset, top + cell - inset)
            lineTo(left + cell - inset, top + cell / 2f)
            close()
        }
        drawPath(path, tint)
    }
}

/**
 * 溢出菜单主列的一行：图标 + 标签，背景 / 主题行额外显示展开箭头。
 */
@Composable
private fun OverflowMenuRow(
    label: String,
    icon: ImageVector,
    iconTint: Color = MaterialTheme.colorScheme.onSurface,
    showArrow: Boolean = false,
    expanded: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.widthIn(min = 84.dp)
        )
        if (showArrow) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = if (expanded) {
                    Icons.Default.KeyboardArrowUp
                } else {
                    Icons.Default.KeyboardArrowDown
                },
                contentDescription = null,
                tint = if (expanded) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

/**
 * 溢出菜单左侧展开的二级选项行（背景 / 主题的候选项）。
 */
@Composable
private fun OverflowOptionRow(
    label: String,
    selected: Boolean,
    leading: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        leading()
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            }
        )
    }
}

/**
 * 视图与排序对话框
 * 供选择视图模式（网格/列表）、排序方式，以及网格模式下的媒体信息显示开关；
 * 列表模式始终显示媒体信息，不提供该开关。
 */
@Composable
fun ViewAndSortDialog(
    currentMode: ViewDisplayMode,
    currentSort: SortOption,
    showMediaInfo: Boolean,
    cropThumbnail: Boolean,
    onApply: (ViewDisplayMode, SortOption, Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var tempMode by remember { mutableStateOf(currentMode) }
    var tempSort by remember { mutableStateOf(currentSort) }
    var tempShowInfo by remember { mutableStateOf(showMediaInfo) }
    var tempCrop by remember { mutableStateOf(cropThumbnail) }

    val sortItems = listOf(
        SortOption.NAME_ASC to "名称升序 (A - Z)",
        SortOption.NAME_DESC to "名称降序 (Z - A)",
        SortOption.DURATION_DESC to "时长最长优先",
        SortOption.DURATION_ASC to "时长最短优先",
        SortOption.DATE_DESC to "添加日期 (最新优先)",
        SortOption.DATE_ASC to "添加日期 (最旧优先)"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("视图与排序设置", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 1. 视图模式
                Text("视图模式", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { tempMode = ViewDisplayMode.GRID }
                            .padding(vertical = 6.dp)
                    ) {
                        RadioButton(
                            selected = tempMode == ViewDisplayMode.GRID,
                            onClick = { tempMode = ViewDisplayMode.GRID }
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(Icons.Default.GridView, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("网格", fontSize = 14.sp)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { tempMode = ViewDisplayMode.LIST }
                            .padding(vertical = 6.dp)
                    ) {
                        RadioButton(
                            selected = tempMode == ViewDisplayMode.LIST,
                            onClick = { tempMode = ViewDisplayMode.LIST }
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(Icons.Default.ViewList, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("列表", fontSize = 14.sp)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 网格模式子选项：是否显示媒体信息；列表模式始终显示，不提供开关
                if (tempMode == ViewDisplayMode.GRID) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { tempShowInfo = !tempShowInfo }
                            .padding(vertical = 2.dp)
                    ) {
                        Checkbox(
                            checked = tempShowInfo,
                            onCheckedChange = { tempShowInfo = it }
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            if (tempShowInfo) Icons.Default.Subtitles else Icons.Default.SubtitlesOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text("显示媒体信息", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "关闭后网格卡片仅显示缩略图",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { tempCrop = !tempCrop }
                            .padding(vertical = 2.dp)
                    ) {
                        Checkbox(
                            checked = tempCrop,
                            onCheckedChange = { tempCrop = it }
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            Icons.Default.CropSquare,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text("缩略图裁切", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "开启后缩略图居中裁成正方形铺满格子",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    Text(
                        "列表模式始终显示媒体信息",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 2. 排序方式
                Text("排序方式", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(6.dp))

                Column {
                    sortItems.forEach { (option, label) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { tempSort = option }
                                .padding(vertical = 6.dp)
                        ) {
                            RadioButton(
                                selected = (tempSort == option),
                                onClick = { tempSort = option }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    // 列表模式强制显示媒体信息
                    val showInfo = if (tempMode == ViewDisplayMode.GRID) tempShowInfo else true
                    onApply(tempMode, tempSort, showInfo, tempCrop)
                }
            ) {
                Text("确定", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

@Composable
fun GridTopAppBar(
    onReturnToPlayingClick: () -> Unit,
    onWaterfallClick: () -> Unit,
    currentTheme: AppThemeMode,
    onThemeSelect: (AppThemeMode) -> Unit,
    displayMode: DisplayMode,
    onDisplayModeSelect: (DisplayMode) -> Unit,
    thumbnailCardStyle: ThumbnailCardStyle,
    thumbnailCrop: Boolean,
    currentDisplayMode: ViewDisplayMode,
    currentSortOption: SortOption,
    onViewSettingsChange: (ViewDisplayMode, SortOption, Boolean, Boolean) -> Unit,
    onRefreshMedia: () -> Unit,
    onAboutClick: () -> Unit,
    isWaterfallEnabled: Boolean = true
) {
    GridsTopAppBar(
        onReturnToPlayingClick = onReturnToPlayingClick,
        onWaterfallClick = onWaterfallClick,
        currentTheme = currentTheme,
        onThemeSelect = onThemeSelect,
        displayMode = displayMode,
        onDisplayModeSelect = onDisplayModeSelect,
        thumbnailCardStyle = thumbnailCardStyle,
        thumbnailCrop = thumbnailCrop,
        currentDisplayMode = currentDisplayMode,
        currentSortOption = currentSortOption,
        onViewSettingsChange = onViewSettingsChange,
        onRefreshMedia = onRefreshMedia,
        onAboutClick = onAboutClick,
        isWaterfallEnabled = isWaterfallEnabled
    )
}
