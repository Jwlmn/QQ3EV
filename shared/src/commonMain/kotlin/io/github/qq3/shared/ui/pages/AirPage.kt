package io.github.qq3.shared.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.AirMode
import io.github.qq3.shared.ui.components.DurationPicker
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.PageTopBar
import io.github.qq3.shared.ui.components.QQ3Icon
import io.github.qq3.shared.ui.components.SectionTitle
import io.github.qq3.shared.ui.components.TemperaturePicker
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/** 温度可选范围（协议未定义，取常见车型区间） */
private val TEMP_RANGE = 16..30

/** 时长可选值 */
private val DURATION_OPTIONS = listOf(5, 10, 15, 20, 30)

/**
 * 空调设置页。
 *
 * 只提供协议支持的参数：模式、温度、时长、开关。
 * **不提供风量**——NTSP 空调接口没有风量字段。
 */
@Composable
fun AirPage(
    airOn: Boolean,
    busy: Boolean,
    onBack: () -> Unit,
    showBack: Boolean,
    onTurnOn: (mode: AirMode, temperature: Int, minutes: Int) -> Unit,
    onTurnOff: () -> Unit,
) {
    // 默认 24℃，比原先写死的 25℃ 更接近舒适区中点
    var temperature by remember { mutableIntStateOf(24) }
    var minutes by remember { mutableIntStateOf(10) }
    // 默认制冷：airType="0" 是上游实测验证过的值，制热语义尚待实车验证
    var mode by remember { mutableStateOf(AirMode.COOL) }

    Column(
        Modifier
            .fillMaxSize()
            .background(QQ3Colors.Cream)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = QQ3Spacing.md),
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
    ) {
        PageTopBar(
            title = "空调",
            subtitle = if (airOn) "当前：已开启" else "当前：已关闭",
            onBack = onBack,
        )

        // ---- 当前状态 ----
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(QQ3Shapes.Card))
                .background(QQ3Colors.Card)
                .padding(QQ3Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QQ3Icon(
                if (airOn) IconKind.Snowflake else IconKind.Wind,
                if (airOn) QQ3Colors.QQBlue else QQ3Colors.InkSecondary,
                size = 24.dp,
            )
            Spacer(Modifier.size(QQ3Spacing.sm))
            Column(Modifier.weight(1f)) {
                Text(
                    if (airOn) "空调运行中" else "空调已关闭",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = QQ3Colors.Ink,
                )
                Text(
                    if (airOn) "可关闭或重新设置参数" else "设置参数后开启",
                    fontSize = 11.sp,
                    color = QQ3Colors.InkSecondary,
                )
            }
        }

        // ---- 模式（制冷/制热）----
        SectionTitle("模式")
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(QQ3Shapes.Card))
                .background(QQ3Colors.Card)
                .padding(QQ3Spacing.md),
            verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm)) {
                AirMode.entries.forEach { m ->
                    val selected = mode == m
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(QQ3Shapes.Button))
                            .background(if (selected) QQ3Colors.QQBlueSoft else QQ3Colors.CreamSoft)
                            .then(
                                if (busy) Modifier
                                else Modifier.clickable { mode = m }
                            )
                            .padding(vertical = QQ3Spacing.md),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            m.label,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) QQ3Colors.QQBlueDark else QQ3Colors.InkSecondary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            m.hint,
                            fontSize = 10.sp,
                            color = QQ3Colors.InkSecondary,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
            }
            Text(
                "无热泵车型：暖风走 PTC 不需要压缩机；制冷才开 AC",
                fontSize = 10.sp,
                color = QQ3Colors.InkSecondary,
            )
        }

        // ---- 温度 ----
        SectionTitle("温度")
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(QQ3Shapes.Card))
                .background(QQ3Colors.Card)
                .padding(QQ3Spacing.md),
        ) {
            TemperaturePicker(
                value = temperature,
                range = TEMP_RANGE,
                onValueChange = { temperature = it },
            )
        }

        // ---- 时长 ----
        SectionTitle("运行时长")
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(QQ3Shapes.Card))
                .background(QQ3Colors.Card)
                .padding(QQ3Spacing.md),
            verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
        ) {
            DurationPicker(
                value = minutes,
                options = DURATION_OPTIONS,
                onValueChange = { minutes = it },
            )
            Text(
                "到达时长后空调自动关闭",
                fontSize = 11.sp,
                color = QQ3Colors.InkSecondary,
            )
        }

        // ---- 操作按钮 ----
        Spacer(Modifier.height(QQ3Spacing.sm))

        Box(
            Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(RoundedCornerShape(QQ3Shapes.Button))
                .background(if (busy) QQ3Colors.CreamSoft else QQ3Colors.QQBlue)
                .then(
                    if (busy) Modifier
                    else Modifier.clickable { onTurnOn(mode, temperature, minutes) }
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (busy) "执行中…" else "开启空调：${mode.label} $temperature℃ · $minutes 分钟",
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = if (busy) QQ3Colors.InkSecondary else Color.White,
            )
        }

        if (airOn) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .clip(RoundedCornerShape(QQ3Shapes.Button))
                    .background(QQ3Colors.CreamSoft)
                    .then(if (busy) Modifier else Modifier.clickable { onTurnOff() }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "关闭空调",
                    fontSize = 14.sp,
                    color = QQ3Colors.Danger,
                )
            }
        }

        Spacer(Modifier.height(QQ3Spacing.xl))
    }
}
