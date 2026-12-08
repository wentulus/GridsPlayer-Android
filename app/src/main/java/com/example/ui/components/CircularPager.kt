package com.example.ui.components

import android.os.SystemClock
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.PagerState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll

/**
 * 循环分页辅助：用超大虚拟页数承载 HorizontalPager，逻辑页 = 绝对页 % 页数，
 * 划到首尾后继续划动即可回到另一端。
 */
private const val VIRTUAL_PAGE_CENTER = Int.MAX_VALUE / 2

/** 初始绝对页：保证 absolutePage % pageCount == index */
fun circularInitialPage(index: Int, pageCount: Int): Int {
    if (pageCount <= 1) return 0
    val base = VIRTUAL_PAGE_CENTER - VIRTUAL_PAGE_CENTER % pageCount
    return base + index.mod(pageCount)
}

/** 绝对页 → 逻辑页 */
fun circularPageIndex(page: Int, pageCount: Int): Int =
    if (pageCount <= 1) 0 else page.mod(pageCount)

/** 求离当前绝对页最近、逻辑页为 index 的目标页，保证循环方向最短 */
fun nearestCircularPage(current: Int, index: Int, pageCount: Int): Int {
    if (pageCount <= 1) return 0
    val currentIndex = circularPageIndex(current, pageCount)
    var diff = index.mod(pageCount) - currentIndex
    if (diff > pageCount / 2) diff -= pageCount
    if (diff < -(pageCount / 2)) diff += pageCount
    return current + diff
}

/** 同一次手势触发跨选项卡切换后的冷却时间，避免逐帧重复切换 */
private const val CHAIN_SWITCH_COOLDOWN_MS = 400L

/**
 * 固定页数 Pager 的边界外划检测：不设距离阈值，
 * 页面到达首 / 尾后仍有未被 Pager 消耗的横向拖动量时立即回调。
 * 需挂载在 Pager 的父容器上（Pager 通过 nestedScroll 向上派发剩余位移）。
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.pagerChainBoundary(
    pagerState: PagerState,
    pageCount: Int,
    onForward: () -> Unit,
    onBackward: () -> Unit
): Modifier = nestedScroll(object : NestedScrollConnection {
    private var lastSwitchAt = 0L

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: androidx.compose.ui.input.nestedscroll.NestedScrollSource
    ): Offset {
        if (available.x == 0f) return Offset.Zero
        val now = SystemClock.uptimeMillis()
        if (now - lastSwitchAt < CHAIN_SWITCH_COOLDOWN_MS) return Offset.Zero
        // 正位移 = 向左滑（下一页方向）；负位移 = 向右滑（上一页方向）
        if (available.x > 0f && pagerState.currentPage >= pageCount - 1) {
            lastSwitchAt = now
            onForward()
        } else if (available.x < 0f && pagerState.currentPage <= 0) {
            lastSwitchAt = now
            onBackward()
        }
        return Offset.Zero
    }
})
