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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.hazeGlass
import io.github.qq3.shared.ui.nav.Tab
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Glass
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/** 底部导航栏内容区高度（不含系统手势条留白）。 */
val BottomNavHeight = 64.dp

/**
 * 底部导航栏：带**液态玻璃**材质的常驻栏。
 *
 * 布局上是「占位」而不是「覆盖」：它和内容区是同级子项，各自占各自的高度。
 * 这样内容不会滚到它下面，也就不存在「最后一行被盖住」或「文字透过玻璃
 * 若隐若现」的问题——车况数字的可读性优先于玻璃观感。
 *
 * 玻璃仍然保留：它采样的是页面底层的环境渐变（[PageBackdrop]），
 * 因此栏体本身有材质层次与轻微折射，而不是一块死白板。
 *
 * 手势条适配（关键）：现代 Android 都有底部小白条。做法是
 * - 玻璃背景**铺满到屏幕最下沿**（含手势条区域），视觉上是一个整体
 * - 图标与文字用 [navigationBarsPadding] 抬到小白条上方，避免被压住
 *
 * 注意：传入的 hazeState 必须是**环境底**的采样源，不能是内容区自己的。
 * 若采样内容区，栏体下方已经没有任何内容（内容止于栏上方），
 * 采样结果为空，玻璃会退化成纯半透明。
 *
 * 选中态用 [QQ3Colors.Accent] + 加粗，未选中用次级灰：
 * 颜色之外还有字重差异，色弱用户也能分辨。
 */
@OptIn(dev.chrisbanes.haze.ExperimentalHazeApi::class)
@Composable
fun BottomNav(
    current: Tab,
    onSelect: (Tab) -> Unit,
    hazeState: HazeState,
    disabledTabs: Set<Tab> = emptySet(),
    modifier: Modifier = Modifier,
) {
    val style = QQ3Glass.navBarStyle()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .hazeGlass(input = HazeInput.Sources(hazeState), style = style),
    ) {
        // 顶部发丝线：玻璃边缘需要一条明确的界线，
        // 否则在浅色内容上「玻璃到哪结束」会看不出来。
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(QQ3Colors.Hairline),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // 背景已铺到最底部，内容再让出手势条高度
                .navigationBarsPadding()
                .height(BottomNavHeight)
                .padding(horizontal = QQ3Spacing.sm),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab.entries.forEach { tab ->
                val selected = tab == current
                val disabled = tab in disabledTabs
                val tint = when {
                    disabled -> QQ3Colors.Neutral.copy(alpha = 0.45f)
                    selected -> QQ3Colors.Accent
                    else -> QQ3Colors.InkSecondary
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(QQ3Shapes.Small))
                        .clickable { onSelect(tab) }
                        // 最小触控高度 48dp：图标 + 文字合计不到 48dp 时靠内边距补足
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    QQ3Icon(tab.icon, tint, size = 22.dp)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        tab.label,
                        fontSize = QQ3Type.Micro,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = tint,
                    )
                }
            }
        }
    }
}

/**
 * 二级页顶栏：可选返回按钮 + 标题 + 可选右侧操作。
 *
 * [showBack] 由调用方按平台传入：Android 用系统边缘内滑手势返回
 * （按钮多余，还占视觉空间）。
 * [onBack] 无论按钮显隐都照常传入——系统返回手势最终走同一个回调。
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
                    .size(40.dp)
                    .clip(RoundedCornerShape(QQ3Shapes.Small))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                QQ3Icon(IconKind.Back, QQ3Colors.Ink, size = 20.dp)
            }
            Spacer(Modifier.size(QQ3Spacing.xs))
        }
        Column {
            Text(title, fontSize = QQ3Type.PageTitle, fontWeight = FontWeight.Bold, color = QQ3Colors.Ink)
            subtitle?.let {
                Text(it, fontSize = QQ3Type.Meta, color = QQ3Colors.InkSecondary)
            }
        }
        Spacer(Modifier.weight(1f))
        trailing?.invoke()
    }
}

/**
 * 入口行：一行摘要 + 右箭头，点击进入二级页。
 *
 * 用于把「车辆状态」「电量管理」等区块从首页收起。
 *
 * 用 1dp 发丝描边代替上一版的 2dp 投影：白卡压在浅灰画布上，
 * 描边已经足够表达层次，投影反而让浅色界面显脏。
 */
@Composable
fun EntryRow(
    icon: IconKind,
    title: String,
    summary: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: androidx.compose.ui.graphics.Color = QQ3Colors.Accent,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(QQ3Shapes.Card))
            .background(QQ3Colors.Surface)
            .hairlineBorder(RoundedCornerShape(QQ3Shapes.Card))
            .clickable(onClick = onClick)
            .padding(QQ3Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(QQ3Shapes.Small))
                .background(QQ3Colors.AccentSoft),
            contentAlignment = Alignment.Center,
        ) {
            QQ3Icon(icon, accent, size = 20.dp)
        }
        Spacer(Modifier.size(QQ3Spacing.sm))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = QQ3Type.Value, fontWeight = FontWeight.Medium, color = QQ3Colors.Ink)
            Text(summary, fontSize = QQ3Type.Meta, color = QQ3Colors.InkSecondary)
        }
        QQ3Icon(IconKind.ChevronRight, QQ3Colors.Neutral, size = 18.dp)
    }
}
