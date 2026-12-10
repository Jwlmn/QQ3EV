package io.github.qq3.shared.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.Vehicle
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.PageTopBar
import io.github.qq3.shared.ui.components.PageTitle
import io.github.qq3.shared.ui.components.QQ3Icon
import io.github.qq3.shared.ui.components.SectionCard
import io.github.qq3.shared.ui.components.StatusGrid
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/**
 * 车辆状态页：状态网格 + 车辆档案。
 *
 * 电量、续航、电池温度与充电详情已归入「电量管理」二级页
 * （控制 Tab → 电量管理），本页只保留开关状态与车辆档案，避免两处重复。
 */
@Composable
fun StatusPage(
    vehicle: Vehicle,
    snapshot: VehicleSnapshot,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(QQ3Colors.Canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = QQ3Spacing.md),
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
    ) {
        // 大标题：标「我在哪一页」，与各小节的标题分层。
        // 原来这里有一行「数据约 N 分钟前」，已按用户要求去掉——
        // 状态页的价值在「现在是什么状态」，单独一行时效既不改判断也不便操作，
        // 属于噪音。车况是否偏旧，由首页车况卡与控制页空调区块各自标注。
        PageTitle("车辆状态")

        // 二级标题画在卡内：标题与卡片合为一个物件，归属由卡片边界表达。
        StatusGrid(snapshot, title = "开关状态")

        // 电量、续航、充电枪与充电状态已归入「电量管理」页（控制 Tab 进入），
        // 这里不再重复展示；只保留属于「车辆档案」的累计里程。
        SectionCard(title = "车辆") {
            // 行间 8dp：SectionCard 只负责标题与内容的间隔，行距由调用方给，
            // 因为不同卡的行间距并不一致（明细行要松、操作行要紧）。
            Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm)) {
                DetailRow("名称", vehicle.name)
                DetailRow("车型", vehicle.model)
                DetailRow("VIN", vehicle.maskedVin)
                DetailRow("累计里程", snapshot.odometerKm?.let { "${it.toInt()} km" })
                DetailRow(
                    "在线状态",
                    when (snapshot.online) {
                        true -> "在线"
                        false -> "离线"
                        null -> null
                    },
                )
                DetailRow(
                    "驻车状态",
                    when (snapshot.parking) {
                        true -> "驻车中"
                        false -> "非驻车"
                        null -> null
                    },
                )
            }
        }
        // 尾部不留白，理由同 ControlPage。
    }
}

/**
 * 明细行。
 *
 * [value] 为 null 时显示「—」——未知绝不显示成 0 或"正常"。
 */
@Composable
private fun DetailRow(label: String, value: String?) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = QQ3Type.Label, color = QQ3Colors.InkSecondary)
        Spacer(Modifier.weight(1f))
        Text(
            value ?: "—",
            fontSize = QQ3Type.Value,
            fontWeight = FontWeight.Medium,
            color = if (value == null) QQ3Colors.InkSecondary else QQ3Colors.Ink,
        )
    }
}
