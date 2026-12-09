package io.github.qq3.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.ui.nav.Tab
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/**
 * 底部导航栏。
 *
 * 选中态用 QQ 蓝 + 加粗，未选中用灰色。整条栏用白底 + 上圆角，
 * 与奶油白页面形成层次，不抢内容注意力。
 */
@Composable
fun BottomNav(
    current: Tab,
    onSelect: (Tab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = QQ3Shapes.Card, topEnd = QQ3Shapes.Card))
            .background(QQ3Colors.Card)
            .padding(vertical = QQ3Spacing.sm),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tab.entries.forEach { tab ->
            val selected = tab == current
            val tint = if (selected) QQ3Colors.QQBlue else QQ3Colors.InkSecondary
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(QQ3Shapes.Small))
                    .clickable { onSelect(tab) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                QQ3Icon(tab.icon, tint, size = 22.dp)
                Spacer(Modifier.height(3.dp))
                Text(
                    tab.label,
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = tint,
                )
            }
        }
    }
}

/**
 * 二级页顶栏：可选返回按钮 + 标题 + 可选右侧操作。
 *
 * [showBack] 由调用方按平台传入：Android 用系统边缘内滑手势返回
 * （按钮多余，还占视觉空间），macOS 没有手势必须保留显式按钮。
 * [onBack] 无论按钮显隐都照常传入——系统返回桥（Android）与
 * 按钮点击（桌面）最终走同一个回调。
 */
@Composable
fun PageTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    showBack: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = QQ3Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showBack) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(QQ3Shapes.Small))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                QQ3Icon(IconKind.Back, QQ3Colors.Ink, size = 20.dp)
            }
            Spacer(Modifier.size(QQ3Spacing.sm))
        }
        Column {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = QQ3Colors.Ink)
            subtitle?.let {
                Text(it, fontSize = 11.sp, color = QQ3Colors.InkSecondary)
            }
        }
        Spacer(Modifier.weight(1f))
        trailing?.invoke()
    }
}

/**
 * 入口行：一行摘要 + 右箭头，点击进入二级页。
 *
 * 用于把「车辆状态」「快捷场景」等区块从首页收起。
 */
@Composable
fun EntryRow(
    icon: IconKind,
    title: String,
    summary: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: androidx.compose.ui.graphics.Color = QQ3Colors.QQBlue,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(QQ3Shapes.Card))
            .background(QQ3Colors.Card)
            .shadow(
                elevation = 2.dp,
                shape = RoundedCornerShape(QQ3Shapes.Card),
                ambientColor = QQ3Colors.Ink.copy(alpha = 0.06f),
                spotColor = QQ3Colors.Ink.copy(alpha = 0.08f),
            )
            .clickable(onClick = onClick)
            .padding(QQ3Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(QQ3Shapes.Small))
                .background(QQ3Colors.QQBlueSoft),
            contentAlignment = Alignment.Center,
        ) {
            QQ3Icon(icon, accent, size = 20.dp)
        }
        Spacer(Modifier.size(QQ3Spacing.sm))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = QQ3Colors.Ink)
            Text(summary, fontSize = 11.sp, color = QQ3Colors.InkSecondary)
        }
        QQ3Icon(IconKind.ChevronRight, QQ3Colors.Neutral, size = 18.dp)
    }
}
