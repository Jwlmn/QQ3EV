package io.github.qq3.shared.ui.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.qq3.shared.ui.theme.QQ3Colors

/**
 * 统一的下拉刷新容器。
 *
 * 底层用 Material3 的 [PullToRefreshBox] 处理嵌套滚动手势与指示器动画，
 * 这里只统一配色：指示器容器用卡片白、进度用主题强调色，
 * 避免默认的 Material 主题色在液态玻璃界面上显得突兀。
 *
 * 用法：内容必须是可滚动布局（LazyColumn / verticalScroll），
 * 或像爱车页那样挂一个零消耗的 `scrollable` 来产生嵌套滚动事件。
 */
@Composable
fun QQ3PullRefresh(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        state = state,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = state,
                isRefreshing = isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = QQ3Colors.Surface,
                color = QQ3Colors.Accent,
            )
        },
        content = content,
    )
}
