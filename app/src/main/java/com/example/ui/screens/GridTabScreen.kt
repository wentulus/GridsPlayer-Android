package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.GridLayoutDef
import com.example.model.GridPane
import com.example.model.PresetGridLayouts
import com.example.ui.components.pagerChainBoundary
import com.example.viewmodel.GridsPlayerUiState
import com.example.viewmodel.GridsPlayerViewModel
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.abs

/**
 * 根据当前设备屏幕计算（竖屏比例，横屏比例）。
 * 竖屏比例 = 短边 / 长边（< 1）；横屏比例 = 长边 / 短边（> 1）。
 */
@Composable
fun rememberScreenRatios(): Pair<Float, Float> {
    val configuration = LocalConfiguration.current
    return remember(configuration.screenWidthDp, configuration.screenHeightDp) {
        val width = configuration.screenWidthDp.toFloat()
        val height = configuration.screenHeightDp.toFloat()
        if (width <= 0f || height <= 0f) {
            9f / 16f to 16f / 9f
        } else {
            minOf(width, height) / maxOf(width, height) to maxOf(width, height) / minOf(width, height)
        }
    }
}

@Composable
fun GridTabScreen(
    viewModel: GridsPlayerViewModel,
    uiState: GridsPlayerUiState,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    var showEditor by remember { mutableStateOf(false) }
    var editorCategory by remember { mutableStateOf("PORTRAIT") }
    val (portraitRatio, landscapeRatio) = rememberScreenRatios()

    val pageCount = 2
    val pagerState = rememberPagerState(
        initialPage = uiState.gridSubTab.coerceIn(0, pageCount - 1),
        pageCount = { pageCount }
    )
    val currentPage = pagerState.currentPage

    // 外部（底部导航 / 跨选项卡链）改变子页时同步分页
    LaunchedEffect(uiState.gridSubTab) {
        val target = uiState.gridSubTab.coerceIn(0, pageCount - 1)
        if (pagerState.currentPage != target) {
            pagerState.scrollToPage(target)
        }
    }
    LaunchedEffect(pagerState.currentPage) {
        if (uiState.gridSubTab != pagerState.currentPage) {
            viewModel.selectGridSubTab(pagerState.currentPage)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // 二级选项卡：竖屏 | 横屏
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
                    viewModel.selectGridSubTab(0)
                },
                text = {
                    Text(
                        "竖屏",
                        fontWeight = if (currentPage == 0) FontWeight.Bold else FontWeight.Normal
                    )
                },
                modifier = Modifier.testTag("grid_tab_portrait")
            )
            Tab(
                selected = currentPage == 1,
                onClick = {
                    coroutineScope.launch { pagerState.animateScrollToPage(1) }
                    viewModel.selectGridSubTab(1)
                },
                text = {
                    Text(
                        "横屏",
                        fontWeight = if (currentPage == 1) FontWeight.Bold else FontWeight.Normal
                    )
                },
                modifier = Modifier.testTag("grid_tab_landscape")
            )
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
                        // 竖屏页面：画布按手机屏幕竖向比例显示
                        val portraitLayouts = PresetGridLayouts.portraitPresets +
                                uiState.customGrids.filter { it.category == "PORTRAIT" }

                        GridLayoutSubTabContent(
                            layouts = portraitLayouts,
                            previewAspectRatio = portraitRatio,
                            columns = 3,
                            onCreateLayout = {
                                editorCategory = "PORTRAIT"
                                showEditor = true
                            },
                            onSelectLayout = { layout ->
                                // 点击任意布局 → 弹出网格播放界面，每个网格中心显示加号
                                viewModel.startGridPlayback(layout, emptyList())
                            },
                            onDeleteCustom = { viewModel.deleteCustomGrid(it) }
                        )
                    }
                    1 -> {
                        // 横屏页面：画布按手机屏幕横向比例显示
                        val landscapeLayouts = PresetGridLayouts.landscapePresets +
                                uiState.customGrids.filter { it.category == "LANDSCAPE" }

                        GridLayoutSubTabContent(
                            layouts = landscapeLayouts,
                            previewAspectRatio = landscapeRatio,
                            columns = 2,
                            onCreateLayout = {
                                editorCategory = "LANDSCAPE"
                                showEditor = true
                            },
                            onSelectLayout = { layout ->
                                viewModel.startGridPlayback(layout, emptyList())
                            },
                            onDeleteCustom = { viewModel.deleteCustomGrid(it) }
                        )
                    }
                }
            }
        }
    }

    if (showEditor) {
        CustomGridEditorDialog(
            initialCategory = editorCategory,
            onSave = { layout ->
                viewModel.saveCustomGrid(layout)
                showEditor = false
            },
            onDismiss = { showEditor = false }
        )
    }
}

@Composable
fun GridLayoutSubTabContent(
    layouts: List<GridLayoutDef>,
    previewAspectRatio: Float,
    columns: Int,
    onCreateLayout: () -> Unit,
    onSelectLayout: (GridLayoutDef) -> Unit,
    onDeleteCustom: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(14.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(layouts, key = { it.id }) { layout ->
                Box {
                    GridDiagramCard(
                        layout = layout,
                        aspectRatio = previewAspectRatio,
                        onClick = { onSelectLayout(layout) }
                    )

                    if (layout.isCustom) {
                        IconButton(
                            onClick = { onDeleteCustom(layout.id) },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(28.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "删除",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // 底部“创建布局”按钮
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Button(
                onClick = onCreateLayout,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("btn_create_layout")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("创建布局", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * 按相对坐标绘制分屏预览。
 */
@Composable
fun GridPanePreview(
    panes: List<GridPane>,
    modifier: Modifier = Modifier,
    selectedPaneId: String? = null,
    showAddIcon: Boolean = false,
    showIndex: Boolean = false,
    onPaneClick: ((GridPane) -> Unit)? = null
) {
    BoxWithConstraints(modifier = modifier) {
        val containerWidth = maxWidth
        val containerHeight = maxHeight
        panes.forEachIndexed { index, pane ->
            val isSelected = pane.id == selectedPaneId
            Box(
                modifier = Modifier
                    .offset(x = containerWidth * pane.x, y = containerHeight * pane.y)
                    .size(width = containerWidth * pane.width, height = containerHeight * pane.height)
                    .padding(1.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                    )
                    .border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(3.dp)
                    )
                    .then(
                        if (onPaneClick != null) {
                            Modifier.clickable { onPaneClick(pane) }
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (showIndex) {
                    Text(
                        text = "${index + 1}",
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.White
                    )
                } else if (showAddIcon) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

/**
 * 屏幕示意图卡片：按传入的屏幕比例呈现竖向/横向屏幕示意图
 */
@Composable
fun GridDiagramCard(
    layout: GridLayoutDef,
    aspectRatio: Float,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .testTag("grid_diagram_${layout.id}")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(10.dp)
        ) {
            // 屏幕示意图框
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspectRatio)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF141923))
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                    .padding(3.dp)
            ) {
                GridPanePreview(
                    panes = layout.panes,
                    modifier = Modifier.fillMaxSize(),
                    showAddIcon = true
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = layout.name,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = "${layout.totalSlots} 窗口分屏",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** 编辑器快照，用于撤销 */
private data class GridEditorSnapshot(
    val rows: Int,
    val cols: Int,
    val panes: List<GridPane>,
    val selectedPaneId: String?
)

private fun newPaneId(): String = "pane_${UUID.randomUUID().toString().take(8)}"

/**
 * 布局编辑页面：
 * 先选择横屏 / 竖屏，画布按手机屏幕宽高比显示；
 * 操作按钮：行数±、列数±、横向拆分、纵向拆分、向右合并、向下合并、撤销、删除单元格；
 * 底部取消 / 保存（保存到所选方向对应的标签页）。
 */
@Composable
fun CustomGridEditorDialog(
    initialCategory: String,
    onSave: (GridLayoutDef) -> Unit,
    onDismiss: () -> Unit
) {
    val (portraitRatio, landscapeRatio) = rememberScreenRatios()

    var category by remember {
        mutableStateOf(if (initialCategory == "LANDSCAPE") "LANDSCAPE" else "PORTRAIT")
    }
    val initialRows = if (category == "LANDSCAPE") 1 else 2
    val initialCols = if (category == "LANDSCAPE") 2 else 1

    var rows by remember { mutableIntStateOf(initialRows) }
    var cols by remember { mutableIntStateOf(initialCols) }
    var panes by remember { mutableStateOf(PresetGridLayouts.uniformPanes(initialRows, initialCols)) }
    var selectedPaneId by remember { mutableStateOf(panes.firstOrNull()?.id) }
    var history by remember { mutableStateOf<List<GridEditorSnapshot>>(emptyList()) }
    var layoutName by remember { mutableStateOf("") }

    val categoryLabel = if (category == "PORTRAIT") "竖屏" else "横屏"
    val previewRatio = if (category == "PORTRAIT") portraitRatio else landscapeRatio
    val selectedPane = panes.find { it.id == selectedPaneId }
    val canMergeRight = selectedPane != null && panes.any { other ->
        other.id != selectedPane.id &&
            abs(other.y - selectedPane.y) < 0.001f &&
            abs(other.height - selectedPane.height) < 0.001f &&
            abs(other.x - selectedPane.right) < 0.001f &&
            abs(other.width - selectedPane.width) < 0.001f
    }
    val canMergeDown = selectedPane != null && panes.any { other ->
        other.id != selectedPane.id &&
            abs(other.x - selectedPane.x) < 0.001f &&
            abs(other.width - selectedPane.width) < 0.001f &&
            abs(other.y - selectedPane.bottom) < 0.001f &&
            abs(other.height - selectedPane.height) < 0.001f
    }

    fun pushHistory() {
        history = history + GridEditorSnapshot(rows, cols, panes, selectedPaneId)
    }

    fun rebuildGrid(newRows: Int, newCols: Int) {
        if (newRows == rows && newCols == cols) return
        pushHistory()
        rows = newRows
        cols = newCols
        panes = PresetGridLayouts.uniformPanes(newRows, newCols)
        selectedPaneId = panes.firstOrNull()?.id
    }

    fun switchCategory(newCategory: String) {
        if (newCategory == category) return
        val newRows = if (newCategory == "LANDSCAPE") 1 else 2
        val newCols = if (newCategory == "LANDSCAPE") 2 else 1
        category = newCategory
        rows = newRows
        cols = newCols
        panes = PresetGridLayouts.uniformPanes(newRows, newCols)
        selectedPaneId = panes.firstOrNull()?.id
        history = emptyList()
    }

    fun splitHorizontal() {
        val target = panes.find { it.id == selectedPaneId } ?: return
        pushHistory()
        val newPane = GridPane(
            id = newPaneId(),
            x = target.x + target.width / 2f,
            y = target.y,
            width = target.width / 2f,
            height = target.height
        )
        panes = (panes.map {
            if (it.id == target.id) it.copy(width = target.width / 2f) else it
        } + newPane).sortedWith(compareBy({ it.y }, { it.x }))
    }

    fun splitVertical() {
        val target = panes.find { it.id == selectedPaneId } ?: return
        pushHistory()
        val newPane = GridPane(
            id = newPaneId(),
            x = target.x,
            y = target.y + target.height / 2f,
            width = target.width,
            height = target.height / 2f
        )
        panes = (panes.map {
            if (it.id == target.id) it.copy(height = target.height / 2f) else it
        } + newPane).sortedWith(compareBy({ it.y }, { it.x }))
    }

    fun mergeRight() {
        val target = panes.find { it.id == selectedPaneId } ?: return
        val right = panes.firstOrNull { other ->
            other.id != target.id &&
                abs(other.y - target.y) < 0.001f &&
                abs(other.height - target.height) < 0.001f &&
                abs(other.x - target.right) < 0.001f &&
                abs(other.width - target.width) < 0.001f
        } ?: return
        pushHistory()
        panes = panes.filter { it.id != right.id }.map {
            if (it.id == target.id) it.copy(width = target.width + right.width) else it
        }
    }

    fun mergeDown() {
        val target = panes.find { it.id == selectedPaneId } ?: return
        val bottom = panes.firstOrNull { other ->
            other.id != target.id &&
                abs(other.x - target.x) < 0.001f &&
                abs(other.width - target.width) < 0.001f &&
                abs(other.y - target.bottom) < 0.001f &&
                abs(other.height - target.height) < 0.001f
        } ?: return
        pushHistory()
        panes = panes.filter { it.id != bottom.id }.map {
            if (it.id == target.id) it.copy(height = target.height + bottom.height) else it
        }
    }

    fun undo() {
        val last = history.lastOrNull() ?: return
        history = history.dropLast(1)
        rows = last.rows
        cols = last.cols
        panes = last.panes
        selectedPaneId = last.selectedPaneId
    }

    fun deleteSelected() {
        if (panes.size <= 1) return
        val target = panes.find { it.id == selectedPaneId } ?: return
        pushHistory()
        panes = panes.filter { it.id != target.id }
        selectedPaneId = panes.firstOrNull()?.id
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.GridView, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("创建网格布局", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // 1. 选择横屏 / 竖屏
                Text("1. 选择屏幕方向", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (category == "PORTRAIT") {
                        Button(
                            onClick = { switchCategory("PORTRAIT") },
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp)
                        ) { Text("竖屏", fontSize = 13.sp) }
                    } else {
                        OutlinedButton(
                            onClick = { switchCategory("PORTRAIT") },
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp)
                        ) { Text("竖屏", fontSize = 13.sp) }
                    }
                    if (category == "LANDSCAPE") {
                        Button(
                            onClick = { switchCategory("LANDSCAPE") },
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp)
                        ) { Text("横屏", fontSize = 13.sp) }
                    } else {
                        OutlinedButton(
                            onClick = { switchCategory("LANDSCAPE") },
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp)
                        ) { Text("横屏", fontSize = 13.sp) }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = layoutName,
                    onValueChange = { layoutName = it },
                    label = { Text("布局名称（可选）") },
                    placeholder = { Text("我的${categoryLabel}布局") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                // 2. 画布：按手机屏幕宽高比显示
                Text(
                    text = "2. 编辑网格（点击选中格子，共 ${panes.size} 窗口，当前 $categoryLabel）",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF121721))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    val canvasModifier = if (previewRatio < 1f) {
                        Modifier
                            .height(maxHeight)
                            .width(maxHeight * previewRatio)
                    } else {
                        Modifier
                            .width(maxWidth)
                            .height(maxWidth / previewRatio)
                    }
                    Box(
                        modifier = canvasModifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF0B0F16))
                            .padding(2.dp)
                    ) {
                        GridPanePreview(
                            panes = panes,
                            modifier = Modifier.fillMaxSize(),
                            selectedPaneId = selectedPaneId,
                            showIndex = true,
                            onPaneClick = { selectedPaneId = it.id }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 3. 行数 / 列数
                Text("3. 布局编辑", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text("行数", fontSize = 12.sp, modifier = Modifier.width(40.dp))
                    IconButton(
                        onClick = { rebuildGrid(rows - 1, cols) },
                        enabled = rows > 1,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "减少行数", modifier = Modifier.size(16.dp))
                    }
                    Text("$rows", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    IconButton(
                        onClick = { rebuildGrid(rows + 1, cols) },
                        enabled = rows < 8,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "增加行数", modifier = Modifier.size(16.dp))
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text("列数", fontSize = 12.sp, modifier = Modifier.width(40.dp))
                    IconButton(
                        onClick = { rebuildGrid(rows, cols - 1) },
                        enabled = cols > 1,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "减少列数", modifier = Modifier.size(16.dp))
                    }
                    Text("$cols", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    IconButton(
                        onClick = { rebuildGrid(rows, cols + 1) },
                        enabled = cols < 8,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "增加列数", modifier = Modifier.size(16.dp))
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { splitHorizontal() },
                        enabled = selectedPane != null,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text("横向拆分", fontSize = 12.sp) }

                    OutlinedButton(
                        onClick = { splitVertical() },
                        enabled = selectedPane != null,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text("纵向拆分", fontSize = 12.sp) }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { mergeRight() },
                        enabled = canMergeRight,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text("向右合并", fontSize = 12.sp) }

                    OutlinedButton(
                        onClick = { mergeDown() },
                        enabled = canMergeDown,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text("向下合并", fontSize = 12.sp) }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { undo() },
                        enabled = history.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text("撤销", fontSize = 12.sp) }

                    OutlinedButton(
                        onClick = { deleteSelected() },
                        enabled = panes.size > 1 && selectedPane != null,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        Text("删除单元格", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val label = if (category == "PORTRAIT") "竖屏" else "横屏"
                    onSave(
                        GridLayoutDef(
                            id = "custom_${UUID.randomUUID()}",
                            name = layoutName.ifBlank { "我的${label}布局" },
                            isCustom = true,
                            category = category,
                            panes = panes
                        )
                    )
                }
            ) {
                Text("保存到${categoryLabel}页")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
