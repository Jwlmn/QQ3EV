package io.github.qq3.shared.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/** 四轮位置，顺序与 VehicleSnapshot.tyreAlarms 一致：左前/右前/左后/右后。 */
enum class WheelPos(val label: String) {
    FRONT_LEFT("左前"),
    FRONT_RIGHT("右前"),
    REAR_LEFT("左后"),
    REAR_RIGHT("右后"),
}

/**
 * 车图 + 四轮胎压状态。
 *
 * 官方只提供**一张侧面图**，侧视只能看到近侧两个轮子，无法在图上准确标出
 * 四个轮子，所以胎压单独排成一行，不往车图上叠标记。
 *
 * ## 布局：一行四格（2026-12-11 重排）
 *
 * 上一版是「左侧 78×118dp 俯视小车示意图 + 右侧 2×2 标签」。真机上俯视示意图
 * 又小又空，只画得出四个色块；右侧每格只有约 120dp，却塞了「圆点 + 位置 + 状态」
 * 三样东西，文字被挤得很碎。而示意图和标签表达的是同一份信息。
 *
 * 现在改成**一行四格**，每格「● 位置 / 状态」两行居中，由上往下读，
 * 格宽 (屏宽 − 边距 − 间距) / 4 ≈ 74dp，足够容纳两字位置名与状态词。
 * 胎压只有三态、没有数值，一行就够，不必占掉首页一屏预算里的两行高度。
 * 格子样式（高度 / 圆角 / 底色）与首页读数格完全一致，见 [TyreCell]。
 *
 * 重要：QQ3 只上报 `*TyreLowCall` 告警标志，**没有胎压数值**，
 * 因此只表达「正常 / 告警 / 未知」三态，不编造 bar 值。
 *
 * @param carImage 车辆侧面图。来源由调用方决定（本地资源或网络），
 * 本组件不关心怎么拿到；为 null 时显示占位。
 * @param imageAspectRatio 车图宽高比，决定图框高度。必须与 [carImage] 的实际比例
 * 一致，否则 Fit 会留白、Crop 会裁车。见 [DEFAULT_CAR_IMAGE_ASPECT]。
 */
@Composable
fun CarTyreView(
    carImage: ImageBitmap?,
    tyreAlarms: List<Boolean?>,
    modifier: Modifier = Modifier,
    imageAspectRatio: Float = DEFAULT_CAR_IMAGE_ASPECT,
) {
    Column(modifier) {
        // ---- 侧面图 ----
        //
        // 图框比例贴合图片，ContentScale.Fit 不裁切。曾试过固定高度 + Crop 想裁掉
        // 素材自带的留白，真机实测会裁掉车顶，已回退——留白要在素材层面裁，
        // 不能在显示层裁。当前的 PNG 已在打包前裁到车身内容边界（见
        // composeResources/drawable/car_qq3_side.png）。
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(imageAspectRatio),
            contentAlignment = Alignment.Center,
        ) {
            if (carImage != null) {
                Image(
                    bitmap = carImage,
                    contentDescription = "车辆外观",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            } else {
                // 降级占位：用 Q 字呼应车型标识
                Box(
                    Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(QQ3Colors.AccentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Q", fontSize = QQ3Type.Display, fontWeight = FontWeight.Bold, color = QQ3Colors.Accent)
                }
            }
        }

        Spacer(Modifier.height(QQ3Spacing.sm))

        // ---- 四轮胎压：一行四格 ----
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
        ) {
            WheelPos.entries.forEachIndexed { i, pos ->
                TyreCell(
                    pos = pos,
                    state = tyreAlarms.getOrNull(i),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * 只渲染四轮胎压告警行，不带车图。
 *
 * 首页 Hero 已经有一张车图，胎压卡再放一张车图会重复；安全页/健康页
 * 也只关心四轮状态。QQ3 只有告警标志，没有胎压/胎温数值，因此这里
 * 只显示「正常 / 告警 / 未知」三态。
 */
@Composable
fun TyreAlarmRow(
    tyreAlarms: List<Boolean?>,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
    ) {
        WheelPos.entries.forEachIndexed { i, pos ->
            TyreCell(
                pos = pos,
                state = tyreAlarms.getOrNull(i),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * 内置车图 `car_qq3_side.png` 的宽高比：1220 / 450。
 * 传给 [CarTyreView] 的 [imageAspectRatio] 时图框刚好贴合，不产生留白。
 */
const val DEFAULT_CAR_IMAGE_ASPECT = 1220f / 450f

/**
 * 单个轮胎格：「● 位置」在上、状态在下，居中排布。
 *
 * 容器语言与首页读数格（电量 / 续航 / 车门）一致：同样高度、同样圆角、
 * 同样浅灰底——同一张卡里两行并排格子若一种左对齐一种居中，会显得杂乱。
 * 状态由圆点颜色 + 文字颜色 + 文字本身三重表达，不依赖单一颜色。
 */
@Composable
private fun TyreCell(
    pos: WheelPos,
    state: Boolean?,
    modifier: Modifier = Modifier,
) {
    val (text, color) = when (state) {
        true -> "告警" to QQ3Colors.Danger
        false -> "正常" to QQ3Colors.Success
        null -> "未知" to QQ3Colors.Neutral
    }
    StateCell(label = pos.label, text = text, color = color, modifier = modifier)
}

/**
 * 「● 标签 / 状态」两行格：胎压行与首页开关状态行共用。
 *
 * 两行并排格子若一种左对齐一种居中、一种有圆点一种没有，会显得杂乱，
 * 所以标签在上、状态在下、圆点颜色与状态文字同色的结构只写这一份。
 */
@Composable
internal fun StateCell(
    label: String,
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .height(56.dp)
            .clip(RoundedCornerShape(QQ3Shapes.Button))
            .background(QQ3Colors.SurfaceMuted),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color),
            )
            Spacer(Modifier.size(4.dp))
            Text(label, fontSize = QQ3Type.Meta, color = QQ3Colors.InkSecondary, maxLines = 1)
        }
        Spacer(Modifier.height(2.dp))
        // 状态值是这一格的主信息，比位置标签高一档
        Text(text, fontSize = QQ3Type.Label, fontWeight = FontWeight.Medium, color = color, maxLines = 1)
    }
}
