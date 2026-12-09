package io.github.qq3.shared

import io.github.qq3.shared.ui.components.resolveWheelIndex
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * 滚轮拖动后的落点计算。
 *
 * 首版用 LazyColumn + snap fling，靠 firstVisibleItemIndex 换算选中项，
 * 因 contentPadding 的偏移导致差一，实测把 22:00 显示成 21:00 / 22:05。
 * 改为纯函数后，这些边界行为可以被测试钉住。
 */
class WheelIndexTest {

    private val itemPx = 40f

    @Test
    fun noDragKeepsIndex() {
        assertEquals(22, resolveWheelIndex(22, 0f, itemPx, 23))
    }

    @Test
    fun dragUpIncreasesIndex() {
        // 向上拖一行（dragPx 为负）→ 选中项 +1
        assertEquals(23, resolveWheelIndex(22, -itemPx, itemPx, 23))
        assertEquals(12, resolveWheelIndex(10, -itemPx * 2, itemPx, 23))
    }

    @Test
    fun dragDownDecreasesIndex() {
        assertEquals(21, resolveWheelIndex(22, itemPx, itemPx, 23))
        assertEquals(8, resolveWheelIndex(10, itemPx * 2, itemPx, 23))
    }

    @Test
    fun halfRowDoesNotChangeIndex() {
        // 拖不到半行 → 回弹到原值
        assertEquals(22, resolveWheelIndex(22, itemPx * 0.4f, itemPx, 23))
        assertEquals(22, resolveWheelIndex(22, -itemPx * 0.4f, itemPx, 23))
        // 过半行才跳
        assertEquals(23, resolveWheelIndex(22, -itemPx * 0.6f, itemPx, 23))
    }

    @Test
    fun clampsAtBounds() {
        // 顶部不可越界
        assertEquals(0, resolveWheelIndex(0, itemPx * 5, itemPx, 23))
        assertEquals(0, resolveWheelIndex(1, itemPx * 9, itemPx, 23))
        // 底部不可越界
        assertEquals(23, resolveWheelIndex(23, -itemPx * 5, itemPx, 23))
        assertEquals(23, resolveWheelIndex(22, -itemPx * 9, itemPx, 23))
    }

    @Test
    fun zeroItemHeightIsSafe() {
        // 防御：非法行高不应崩溃或改变选中项
        assertEquals(5, resolveWheelIndex(5, -100f, 0f, 23))
    }

    @Test
    fun minuteWheelHasTwelveSteps() {
        // 分钟滚轮 0..11 对应 00..55
        assertEquals(11, resolveWheelIndex(10, -itemPx, itemPx, 11))
        assertEquals(0, resolveWheelIndex(1, itemPx, itemPx, 11))
    }
}
