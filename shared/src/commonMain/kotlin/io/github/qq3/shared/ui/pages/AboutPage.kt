package io.github.qq3.shared.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.ui.components.PageTopBar
import io.github.qq3.shared.ui.components.SectionTitle
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/**
 * 关于页：协议来源、安全边界、已知限制。
 *
 * 把边界写清楚，避免用户误以为这是官方产品，
 * 或误以为所有车控都已验证。
 */
@Composable
fun AboutPage(onBack: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(QQ3Colors.Cream)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = QQ3Spacing.md),
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
    ) {
        PageTopBar(title = "关于", onBack = onBack)

        SectionTitle("项目性质")
        InfoBlock(
            "本项目是非官方客户端，与奇瑞汽车无隶属关系，未获其授权或认可。\n\n" +
                "仅限用于本人拥有或已合法获授权的账号和车辆。请勿用于商业倒卖或转售。"
        )

        SectionTitle("协议来源")
        InfoBlock(
            "云端协议实现基于开源项目 chery-cloud-sdk（MIT 许可）。\n\n" +
                "该许可仅覆盖独立实现，不授予奇瑞接口、数据、商标或原厂软件的任何权利。"
        )

        SectionTitle("已验证的功能")
        BulletBlock(
            listOf(
                "QQ 短信验证码登录（图片验证码 + 短信）",
                "车辆自动发现",
                "车况查询（电量 / 续航 / 里程 / 门窗 / 空调 / 充电 / 胎压告警）",
                "预约充电查询",
            )
        )

        SectionTitle("未验证 / 不可用")
        BulletBlock(
            listOf(
                "远程控制（锁车 / 车窗 / 空调）—— 代码就绪，尚未实车验证",
                "鸣笛闪灯寻车 —— 服务端返回无操作权限",
                "天窗控制 —— 本车无天窗",
                "立即开始充电 —— 服务端返回无操作权限",
                "胎压具体数值 —— 车辆只上报告警标志，无压力值",
            )
        )

        SectionTitle("安全说明")
        BulletBlock(
            listOf(
                "控制指令提交后不会自动重发",
                "回执超时表示结果未知，请刷新车况确认，不要重复操作",
                "「已受理」不等于「已执行」，以最终回执为准",
                "解锁、全开车窗等高危动作需二次确认",
                "Android 端会话使用 AES-GCM + Keystore 加密存储",
            )
        )

        SectionTitle("已知限制")
        BulletBlock(
            listOf(
                "QQ 登录令牌无刷新机制，过期后需重新完成验证码登录",
                "车况为云端快照，可能滞后于实车状态",
                "车辆离线时指令可能无响应",
                "服务端接口与风控策略可能随时变化",
            )
        )

        Spacer(Modifier.height(QQ3Spacing.xl))
    }
}

@Composable
private fun InfoBlock(text: String) {
    Text(
        text,
        fontSize = 12.sp,
        color = QQ3Colors.InkSecondary,
        lineHeight = 19.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(QQ3Shapes.Card))
            .background(QQ3Colors.Card)
            .padding(QQ3Spacing.md),
    )
}

@Composable
private fun BulletBlock(items: List<String>) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(QQ3Shapes.Card))
            .background(QQ3Colors.Card)
            .padding(QQ3Spacing.md),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items.forEach { item ->
            Text(
                "· $item",
                fontSize = 12.sp,
                color = QQ3Colors.InkSecondary,
                lineHeight = 18.sp,
            )
        }
    }
}
