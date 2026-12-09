package io.github.qq3.shared.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * QQ3 主题：奶油白 + QQ 蓝。
 *
 * 配色取自官方车漆「云粉米 / 翎羽白」的暖白基调，
 * 点缀色用 QQ 蓝呼应车身 C 柱的「Q」标识。
 */
object QQ3Colors {
    /** 车漆奶油白，作主背景 */
    val Cream = Color(0xFFFDF8F3)
    /** 卡片底：比背景再亮一点，形成层次 */
    val Card = Color(0xFFFFFFFF)
    /** 浅奶油：用于内嵌区域、输入框底 */
    val CreamSoft = Color(0xFFF7EFE6)

    /** QQ 蓝：主色 */
    val QQBlue = Color(0xFF3B82F6)
    val QQBlueDark = Color(0xFF2563EB)
    val QQBlueSoft = Color(0xFFEAF2FE)

    /** 文字 */
    val Ink = Color(0xFF2A2A33)
    val InkSecondary = Color(0xFF8A8A99)

    /** 语义色 */
    val Success = Color(0xFF34C759)
    val Warning = Color(0xFFFF9F0A)
    val Danger = Color(0xFFFF453A)
    val Neutral = Color(0xFFC7C7CC)

    /** 电量渐变的三个区间色 */
    val BatteryHigh = Color(0xFF34C759)
    val BatteryMid = Color(0xFFFF9F0A)
    val BatteryLow = Color(0xFFFF453A)
}

/** 统一圆角：呼应车身圆润线条 */
object QQ3Shapes {
    val Card = 24.dp
    val Button = 20.dp
    val Chip = 14.dp
    val Small = 12.dp
}

/** 间距刻度 */
object QQ3Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
}

private val qq3ColorScheme = lightColorScheme(
    primary = QQ3Colors.QQBlue,
    onPrimary = Color.White,
    primaryContainer = QQ3Colors.QQBlueSoft,
    onPrimaryContainer = QQ3Colors.QQBlueDark,
    secondary = QQ3Colors.QQBlueDark,
    onSecondary = Color.White,
    background = QQ3Colors.Cream,
    onBackground = QQ3Colors.Ink,
    surface = QQ3Colors.Card,
    onSurface = QQ3Colors.Ink,
    surfaceVariant = QQ3Colors.CreamSoft,
    onSurfaceVariant = QQ3Colors.InkSecondary,
    error = QQ3Colors.Danger,
    onError = Color.White,
    outline = QQ3Colors.Neutral,
)

private val qq3Typography = Typography(
    // 大数字（电量）需要极强对比
    displayLarge = TextStyle(fontSize = 52.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
    headlineMedium = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun QQ3Theme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = qq3ColorScheme,
        typography = qq3Typography,
        content = content,
    )
}
