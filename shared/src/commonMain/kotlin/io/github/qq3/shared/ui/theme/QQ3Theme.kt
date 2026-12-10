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
 * QQ3 主题：白底黑字 + 近黑主色，蓝作点缀。
 *
 * 上一版是「奶油白 + QQ 蓝」，暖色调在长时间使用下偏黄、也让白卡缺少层次。
 * 现在改为经典的浅灰画布 + 纯白卡片：卡片靠 1dp 发丝描边浮起来，
 * 不再依赖投影，既更干净也更省 GPU。
 *
 * 语义分层（从底到顶）：
 * [Canvas] 页面画布 → [Surface] 卡片/浮层 → [SurfaceMuted] 卡内嵌套面。
 * 组件里请只引用语义名，不要直接写十六进制——换肤时只改这一处。
 */
object QQ3Colors {
    // ---- 层次面 ----
    /** 页面画布：浅灰。纯白卡片压在上面才分得出层次 */
    val Canvas = Color(0xFFF7F8FA)
    /** 卡片与浮层底：纯白 */
    val Surface = Color(0xFFFFFFFF)
    /** 卡内嵌套面：输入框底、进度槽、图标底片 */
    val SurfaceMuted = Color(0xFFF2F4F7)
    /** 发丝描边与分隔线：替代上一版的投影 */
    val Hairline = Color(0xFFE4E7EC)

    // ---- 文字与中性 ----
    /** 主文字 / 主按钮底：近黑而非纯黑，纯黑在浅灰底上过于刺眼 */
    val Ink = Color(0xFF111318)
    /** 次文字：仍满足 4.5:1 正文对比 */
    val InkSecondary = Color(0xFF667085)
    /** 中性灰：未知态圆点、箭头、图形轮廓 */
    val Neutral = Color(0xFFD0D5DD)

    // ---- 点缀色 ----
    /**
     * 点缀蓝。白底黑字下蓝色只用于「选中 / 链接 / 进度」，
     * 不再是主按钮色——主操作交给 [Ink]，视觉重心才落得下来。
     */
    val Accent = Color(0xFF2563EB)
    val AccentStrong = Color(0xFF1D4ED8)
    /** 选中态浅底。注意：仅作背景衬托，选中必须另有实心或描边表达 */
    val AccentSoft = Color(0xFFEFF4FF)

    // ---- 语义色 ----
    val Success = Color(0xFF12B76A)
    val Warning = Color(0xFFF79009)
    val Danger = Color(0xFFF04438)

    /** 电量渐变的三个区间色 */
    val BatteryHigh = Color(0xFF12B76A)
    val BatteryMid = Color(0xFFF79009)
    val BatteryLow = Color(0xFFF04438)
}

/**
 * 统一圆角。
 *
 * 从 24/20/14 收敛到 16/12/10/8：上一版的大圆角偏「卡通」，
 * 收敛后更接近系统级工具的克制感，也让发丝描边更容易贴合。
 */
object QQ3Shapes {
    val Card = 16.dp
    val Button = 12.dp
    val Chip = 10.dp
    val Small = 8.dp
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
    primary = QQ3Colors.Ink,
    onPrimary = Color.White,
    primaryContainer = QQ3Colors.SurfaceMuted,
    onPrimaryContainer = QQ3Colors.Ink,
    secondary = QQ3Colors.Accent,
    onSecondary = Color.White,
    secondaryContainer = QQ3Colors.AccentSoft,
    onSecondaryContainer = QQ3Colors.AccentStrong,
    background = QQ3Colors.Canvas,
    onBackground = QQ3Colors.Ink,
    surface = QQ3Colors.Surface,
    onSurface = QQ3Colors.Ink,
    surfaceVariant = QQ3Colors.SurfaceMuted,
    onSurfaceVariant = QQ3Colors.InkSecondary,
    error = QQ3Colors.Danger,
    onError = Color.White,
    outline = QQ3Colors.Neutral,
    outlineVariant = QQ3Colors.Hairline,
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
