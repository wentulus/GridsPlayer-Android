package com.example.model

/**
 * 网格中的一个窗口区域。
 * 坐标与尺寸均为相对值（0f..1f），方便按任意屏幕宽高比等比渲染。
 */
data class GridPane(
    val id: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float
) {
    val right: Float get() = x + width
    val bottom: Float get() = y + height
}

data class GridLayoutDef(
    val id: String,
    val name: String,
    val isCustom: Boolean = false,
    val category: String = "GENERAL", // "PORTRAIT", "LANDSCAPE", "GENERAL"
    val panes: List<GridPane>,
    // 仅自动布局在开启“微裁剪填充”时为 true：播放端用 centerCrop 填满格子
    val cropToFill: Boolean = false
) {
    val totalSlots: Int
        get() = panes.size
}

object PresetGridLayouts {

    /** 生成 rows x cols 的等分网格 */
    fun uniformPanes(rows: Int, cols: Int): List<GridPane> {
        val safeRows = rows.coerceAtLeast(1)
        val safeCols = cols.coerceAtLeast(1)
        val cellWidth = 1f / safeCols
        val cellHeight = 1f / safeRows
        return buildList {
            for (r in 0 until safeRows) {
                for (c in 0 until safeCols) {
                    add(
                        GridPane(
                            id = "p_${r}_$c",
                            x = c * cellWidth,
                            y = r * cellHeight,
                            width = cellWidth,
                            height = cellHeight
                        )
                    )
                }
            }
        }
    }

    private fun preset(
        id: String,
        name: String,
        category: String,
        rows: Int,
        cols: Int
    ) = GridLayoutDef(
        id = id,
        name = name,
        category = category,
        panes = uniformPanes(rows, cols)
    )

    // --- 竖屏预设 (Portrait) ---
    val Portrait2Rows = preset("portrait_2rows", "上下2层", "PORTRAIT", rows = 2, cols = 1)
    val Portrait3Rows = preset("portrait_3rows", "上下3层", "PORTRAIT", rows = 3, cols = 1)
    val Portrait4Rows = preset("portrait_4rows", "上下4层", "PORTRAIT", rows = 4, cols = 1)
    val Portrait2Rows2Cols = preset("portrait_2rows_2cols", "2层2列", "PORTRAIT", rows = 2, cols = 2)
    val Portrait3Rows3Cols = preset("portrait_3rows_3cols", "3层3列", "PORTRAIT", rows = 3, cols = 3)
    val Portrait4Rows4Cols = preset("portrait_4rows_4cols", "4层4列", "PORTRAIT", rows = 4, cols = 4)
    val Portrait8Rows2Cols = preset("portrait_8rows_2cols", "8层2列", "PORTRAIT", rows = 8, cols = 2)

    // --- 横屏预设 (Landscape) ---
    val Landscape2Cols = preset("landscape_2cols", "左右2列", "LANDSCAPE", rows = 1, cols = 2)
    val Landscape3Cols = preset("landscape_3cols", "左右3列", "LANDSCAPE", rows = 1, cols = 3)
    val Landscape4Cols = preset("landscape_4cols", "左右4列", "LANDSCAPE", rows = 1, cols = 4)
    val Landscape2Rows2Cols = preset("landscape_2rows_2cols", "2层2列", "LANDSCAPE", rows = 2, cols = 2)
    val Landscape3Rows3Cols = preset("landscape_3rows_3cols", "3层3列", "LANDSCAPE", rows = 3, cols = 3)
    val Landscape4Rows4Cols = preset("landscape_4rows_4cols", "4层4列", "LANDSCAPE", rows = 4, cols = 4)
    val Landscape2Rows8Cols = preset("landscape_2rows_8cols", "2层8列", "LANDSCAPE", rows = 2, cols = 8)

    // --- 单屏（默认播放布局）---
    val Single = preset("preset_single", "单屏", "GENERAL", rows = 1, cols = 1)
    val Grid2x2 = preset("preset_4grid", "4宫格", "GENERAL", rows = 2, cols = 2)
    val Grid3x3 = preset("preset_9grid", "9宫格", "GENERAL", rows = 3, cols = 3)

    val portraitPresets = listOf(
        Portrait2Rows,
        Portrait3Rows,
        Portrait4Rows,
        Portrait2Rows2Cols,
        Portrait3Rows3Cols,
        Portrait4Rows4Cols,
        Portrait8Rows2Cols
    )

    val landscapePresets = listOf(
        Landscape2Cols,
        Landscape3Cols,
        Landscape4Cols,
        Landscape2Rows2Cols,
        Landscape3Rows3Cols,
        Landscape4Rows4Cols,
        Landscape2Rows8Cols
    )

    val allPresets = portraitPresets + landscapePresets + listOf(Single, Grid2x2, Grid3x3)

    fun findLayoutById(id: String?): GridLayoutDef? {
        if (id == null) return null
        return allPresets.find { it.id == id }
    }
}

/**
 * 自动布局：先按宽高比从大到小排序，再把排序后的序列切成若干连续行
 * （每行等高、行内按宽高比分配宽度），用 Loss 函数选出屏幕填充率最高、画面最均衡的切分方案。
 * N ≤ 16、行数 ≤ 8 时切分方案最多约 1.6 万种，配合前缀和递归枚举即可毫秒级取到全局最优。
 */
object GridAutoLayout {

    private const val MAX_ROWS = 8
    private const val EPSILON = 1e-5f

    fun build(aspectRatios: List<Float>, screenAspect: Float): GridLayoutDef =
        build(aspectRatios, screenAspect, cropToFill = false)

    /**
     * @param aspectRatios 每个待播放视频的宽高比（按媒体原始顺序）
     * @param screenAspect 屏幕宽高比（宽 / 高）
     * @param cropToFill   是否开启微裁剪填充：行高拉伸铺满屏幕，播放端用 centerCrop 裁掉少量边缘
     */
    fun build(aspectRatios: List<Float>, screenAspect: Float, cropToFill: Boolean): GridLayoutDef {
        val mediaCount = aspectRatios.size
        val screenW = if (screenAspect.isFinite() && screenAspect > 0.05f) screenAspect else 16f / 9f
        val screenH = 1f

        if (mediaCount <= 1) {
            return GridLayoutDef(
                id = "auto_single",
                name = "自动布局",
                category = "GENERAL",
                panes = listOf(GridPane("auto_0", 0f, 0f, 1f, 1f)),
                cropToFill = cropToFill
            )
        }

        val ratios = FloatArray(mediaCount) { index ->
            val ratio = aspectRatios[index]
            if (ratio.isFinite() && ratio > 0.05f) ratio else 16f / 9f
        }

        // 先按宽高比从大到小排序（横屏在前、竖屏在后），再按连续区间切分成行
        val sortedOrder = (0 until mediaCount).sortedByDescending { ratios[it] }
        val sortedRatios = FloatArray(mediaCount) { ratios[sortedOrder[it]] }
        // 前缀和：任意区间的宽高比之和 O(1) 取到，避免递归切分时重复累加
        val prefixSum = FloatArray(mediaCount + 1)
        for (i in 0 until mediaCount) {
            prefixSum[i + 1] = prefixSum[i] + sortedRatios[i]
        }

        var bestLoss = Float.MAX_VALUE
        var bestEnds = IntArray(1) { mediaCount }
        var bestRowCount = 1

        val maxRows = minOf(MAX_ROWS, mediaCount)
        for (rowCount in 1..maxRows) {
            // ends[r] 表示第 r 行在排序序列中的结束下标（不包含）
            val ends = IntArray(rowCount) { mediaCount }

            fun evaluate() {
                var naturalHeight = 0f
                var segStart = 0
                for (r in 0 until rowCount) {
                    val segEnd = ends[r]
                    val ratioSum = prefixSum[segEnd] - prefixSum[segStart]
                    naturalHeight += screenW / ratioSum
                    segStart = segEnd
                }

                val scale = minOf(1f, screenH / naturalHeight)
                val blank = (1f - naturalHeight * scale * scale / screenH).coerceIn(0f, 1f)

                val minSide = 0.15f * minOf(screenW, screenH)
                var minPenalty = 0f
                var minArea = Float.MAX_VALUE
                var maxArea = 0f

                segStart = 0
                for (r in 0 until rowCount) {
                    val segEnd = ends[r]
                    val ratioSum = prefixSum[segEnd] - prefixSum[segStart]
                    val cellHeight = screenW / ratioSum * scale
                    for (i in segStart until segEnd) {
                        val cellWidth = cellHeight * sortedRatios[i]
                        val smallSide = minOf(cellWidth, cellHeight)
                        if (smallSide < minSide) {
                            val diff = (minSide - smallSide) / minSide
                            minPenalty += diff * diff
                        }
                        val area = cellWidth * cellHeight
                        if (area < minArea) minArea = area
                        if (area > maxArea) maxArea = area
                    }
                    segStart = segEnd
                }

                val balance = if (minArea > 0f) maxArea / minArea else 100f
                val loss = 10f * blank + 5f * minPenalty + 0.5f * balance
                if (loss < bestLoss - EPSILON) {
                    bestLoss = loss
                    bestEnds = ends.copyOf()
                    bestRowCount = rowCount
                }
            }

            fun dfs(row: Int, start: Int) {
                if (row == rowCount - 1) {
                    ends[row] = mediaCount
                    evaluate()
                    return
                }
                val remainingRows = rowCount - row - 1
                val maxEnd = mediaCount - remainingRows
                for (end in start + 1..maxEnd) {
                    ends[row] = end
                    dfs(row + 1, end)
                }
            }

            dfs(0, 0)
        }

        val rowRatioSum = FloatArray(bestRowCount)
        var naturalHeight = 0f
        var segStart = 0
        for (r in 0 until bestRowCount) {
            val segEnd = bestEnds[r]
            rowRatioSum[r] = prefixSum[segEnd] - prefixSum[segStart]
            naturalHeight += screenW / rowRatioSum[r]
            segStart = segEnd
        }

        val panes = arrayOfNulls<GridPane>(mediaCount)
        if (cropToFill) {
            // 行高整体拉伸到铺满屏幕，行内宽度仍按宽高比分配，播放端 centerCrop 消除边角黑边
            val heightFactor = screenH / naturalHeight
            var y = 0f
            segStart = 0
            for (r in 0 until bestRowCount) {
                val segEnd = bestEnds[r]
                val rowHeight = (screenW / rowRatioSum[r]) * heightFactor
                var x = 0f
                for (i in segStart until segEnd) {
                    val cellWidth = screenW * sortedRatios[i] / rowRatioSum[r]
                    val originalIndex = sortedOrder[i]
                    panes[originalIndex] = GridPane(
                        id = "auto_$originalIndex",
                        x = x / screenW,
                        y = y / screenH,
                        width = cellWidth / screenW,
                        height = rowHeight / screenH
                    )
                    x += cellWidth
                }
                y += rowHeight
                segStart = segEnd
            }
        } else {
            // 等比缩放后居中，保证不变形
            val scale = minOf(1f, screenH / naturalHeight)
            val blockWidth = screenW * scale
            val blockHeight = naturalHeight * scale
            val offsetX = (screenW - blockWidth) / 2f
            var y = (screenH - blockHeight) / 2f
            segStart = 0
            for (r in 0 until bestRowCount) {
                val segEnd = bestEnds[r]
                val rowHeight = (screenW / rowRatioSum[r]) * scale
                var x = offsetX
                for (i in segStart until segEnd) {
                    val cellWidth = rowHeight * sortedRatios[i]
                    val originalIndex = sortedOrder[i]
                    panes[originalIndex] = GridPane(
                        id = "auto_$originalIndex",
                        x = x / screenW,
                        y = y / screenH,
                        width = cellWidth / screenW,
                        height = rowHeight / screenH
                    )
                    x += cellWidth
                }
                y += rowHeight
                segStart = segEnd
            }
        }

        return GridLayoutDef(
            id = "auto_${mediaCount}_${if (cropToFill) "crop" else "fit"}",
            name = "自动布局",
            category = "GENERAL",
            panes = panes.filterNotNull(),
            cropToFill = cropToFill
        )
    }
}
