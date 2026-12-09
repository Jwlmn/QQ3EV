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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/**
 * 温度选择器：一排可点的温度值。
 *
 * 用离散按钮而非滑块——空调温度本就是整数档位，
 * 按钮更容易点准，也能一眼看到范围。
 */
@Composable
fun TemperaturePicker(
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                value.toString(),
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                color = QQ3Colors.QQBlue,
            )
            Text(
                "℃",
                fontSize = 16.sp,
                color = QQ3Colors.QQBlue,
                modifier = Modifier.padding(bottom = 5.dp, start = 2.dp),
            )
            Spacer(Modifier.weight(1f))
            Text(
                "${range.first} – ${range.last}℃",
                fontSize = 11.sp,
                color = QQ3Colors.InkSecondary,
            )
        }

        Spacer(Modifier.height(QQ3Spacing.sm))

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            range.forEach { t ->
                val selected = t == value
                Box(
                    Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(QQ3Shapes.Small))
                        .background(if (selected) QQ3Colors.QQBlue else QQ3Colors.CreamSoft)
                        .clickable { onValueChange(t) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        t.toString(),
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) Color.White else QQ3Colors.InkSecondary,
                    )
                }
            }
        }
    }
}

/** 时长选择器：横向按钮组 */
@Composable
fun DurationPicker(
    value: Int,
    options: List<Int>,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
    ) {
        options.forEach { m ->
            val selected = m == value
            Box(
                Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(QQ3Shapes.Small))
                    .background(if (selected) QQ3Colors.QQBlue else QQ3Colors.CreamSoft)
                    .clickable { onValueChange(m) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "$m 分",
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) Color.White else QQ3Colors.InkSecondary,
                )
            }
        }
    }
}
