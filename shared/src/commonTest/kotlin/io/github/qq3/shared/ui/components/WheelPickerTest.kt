package io.github.qq3.shared.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * 滚轮时间选择器的「中间项即选中项」换算。
 *
 * 选择器用 `LazyColumn` + 居中吸附实现，选中项由
 * 「离视口中心最近的可见项」决定；这里把这段纯逻辑钉住，
 * 避免以后调整内边距/行高时出现差一。
 */
class WheelPickerTest {

    @Test
    fun emptyVisibleItemsYieldNull() {
        assertNull(nearestCenteredIndex(emptyList(), viewportCenter = 20))
    }

    @Test
    fun exactCenterWins() {
        // 每项高 40、内容区高 40：居中项中心恰好在 20
        val items = listOf(
            0 to 20,
            1 to 60,
            2 to 100,
        )
        assertEquals(0, nearestCenteredIndex(items, viewportCenter = 20))
        assertEquals(1, nearestCenteredIndex(items, viewportCenter = 60))
        assertEquals(2, nearestCenteredIndex(items, viewportCenter = 100))
    }

    @Test
    fun nearestItemWinsWhileScrolling() {
        val items = listOf(
            5 to 20,
            6 to 60,
            7 to 100,
        )
        // 滚过一半之前仍算上一项，过一半后算下一项
        assertEquals(5, nearestCenteredIndex(items, viewportCenter = 39))
        assertEquals(6, nearestCenteredIndex(items, viewportCenter = 41))
        assertEquals(6, nearestCenteredIndex(items, viewportCenter = 79))
        assertEquals(7, nearestCenteredIndex(items, viewportCenter = 81))
    }

    @Test
    fun indexIsReturnedNotListPosition() {
        // 滚到末尾时可见项从下标 57 开始，返回的必须是真实下标
        val items = listOf(
            57 to 20,
            58 to 60,
            59 to 100,
        )
        assertEquals(59, nearestCenteredIndex(items, viewportCenter = 100))
    }
}

/** 滚轮可视行数上限与缩放进度换算。 */
class WheelRowsTest {

    @Test
    fun visibleRowsCappedAtThree() {
        assertEquals(3, wheelVisibleRows(requested = 5, itemCount = 24))
        assertEquals(3, wheelVisibleRows(requested = 3, itemCount = 6))
        assertEquals(1, wheelVisibleRows(requested = 0, itemCount = 24))
    }

    @Test
    fun visibleRowsNeverExceedItemCount() {
        assertEquals(2, wheelVisibleRows(requested = 3, itemCount = 2))
        assertEquals(1, wheelVisibleRows(requested = 3, itemCount = 1))
    }

    @Test
    fun edgeFractionClampsBetweenCenterAndAdjacentRow() {
        assertEquals(0f, wheelEdgeFraction(0f))
        assertEquals(0.5f, wheelEdgeFraction(0.5f))
        assertEquals(1f, wheelEdgeFraction(1f))
        // 超过一行后保持满值；不出现负数
        assertEquals(1f, wheelEdgeFraction(2f))
        assertEquals(0f, wheelEdgeFraction(-0.3f))
    }
}
