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

    // ---- Hero 渐变 ----
    /**
     * 车图/空调页顶部的柔光渐变。
     *
     * 爱车首页用淡蓝 → 雾白 → 暖光的浅色渐变托住车外观图与玻璃卡片；
     * 空调页同一套渐变托住座舱俯视图（透明底 PNG/WebP，自带淡紫光晕），
     * 两者共用同一底色，切 Tab 时顶部不会跳色。所有颜色都保持高亮度，
     * 确保叠在上面的 [Ink] 文字仍有足够对比度。
     */
    val HeroTop = Color(0xFFE7EEFF)
    val HeroMid = Color(0xFFF4F7FF)
    val HeroWarm = Color(0xFFFFEFE4)
    val HeroBottom = Color(0xFFF7F8FA)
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
    /** 顶部 Hero 与浮层大卡：比普通卡片更圆，参考图的大圆角语言。 */
    val Hero = 24.dp
    /** 快捷磁贴：介于卡片与按钮之间的圆角。 */
    val Tile = 18.dp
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
    // Material3 的 AlertDialog 默认使用 surfaceContainerHigh，不覆盖会落到
    // 默认紫色调，和本项目的浅灰白卡不搭。这里把容器层级全部收成白色。
    surfaceContainerLowest = QQ3Colors.Surface,
    surfaceContainerLow = QQ3Colors.Surface,
    surfaceContainer = QQ3Colors.Surface,
    surfaceContainerHigh = QQ3Colors.Surface,
    surfaceContainerHighest = QQ3Colors.Surface,
    surfaceTint = QQ3Colors.Accent,
    error = QQ3Colors.Danger,
    onError = Color.White,
    outline = QQ3Colors.Neutral,
    outlineVariant = QQ3Colors.Hairline,
)

/**
 * 字号阶梯：**全 App 只有这 9 档**（其中 [Glyph] 仅用于「+ / −」符号字形，不属文字层级）。
 *
 * ## 为什么要收敛
 *
 * 2026-12 盘点时全项目有 17 种字号（9 / 10 / 11 / 12 / 13 / 14 / 15 / 16 / 18 / 20 /
 * 22 / 28 / 32 / 36 / 40 / 44 / 52sp）。差异不是「层级不够」，而是**同一区域内部
 * 各写各的**：三处「明细行」两种规格（13/13 与 12/13）、页面大标题 18/20/22 三档、
 * 极小注脚 9 与 10 混用、页面级按钮 13/14/15 三档。这种紧邻档（13 与 14、15 与 16）
 * 在手机上和系统字体缩放下几乎分辨不出，只会让界面「说不出的不齐」。
 *
 * 收敛原则是**按语义区域对齐，而不是全用同一个号**：
 * - 同一区域（明细行、卡内标题、状态格、按钮）必须同号
 * - 跨区域保留层级差，且差值足够大到能一眼分出主次
 *
 * ## 档位与用途
 *
 * | 档位 | 字号 | 用途 |
 * | --- | --- | --- |
 * | [Hero] | 40 | 页面顶部大号读数（电量百分比、空调目标温度） |
 * | [Display] | 32 | 页面级大号读数（电量百分比、车图占位字） |
 * | [Metric] | 28 | 卡内中号读数（空调温度） |
 * | [PageTitle] | 20 | 页面大标题：Tab 根页、登录页、全屏错误页 |
 * | [BarTitle] | 18 | 二级页顶栏标题、弹窗标题、轨迹页中号数值 |
 * | [Glyph] | 16 | 「+ / −」符号字形，**不是文字层级** |
 * | [Value] | 14 | 值 / 主文字：明细值、列表行主文字、成句正文、页面级按钮文字 |
 * | [Label] | 12 | 标签 / 卡内标题：卡内标题、明细标签、框内说明、卡内小按钮 |
 * | [Meta] | 11 | 元信息：状态行、副标题、单位、胶囊标签、行内次要文字 |
 * | [Micro] | 10 | 极小注脚：底部导航标签、状态格文字、时效提示 |
 *
 * ⚠️ 新增文字时**只能从这 9 档里取**，不要再写 13 / 15 / 16 这类紧邻档。
 * 确实需要新档位时，先确认现有档位的层级差不够用，再一次性加进本表。
 *
 * ⚠️ 区域内的取舍规则（历史踩坑，勿凭直觉改）：
 * - 卡内行内操作（「保存」与时长同行）用 [Label] 而不是 [Value]：预约卡与空调卡
 *   并排后单行只剩约 150dp，14sp 会把「7 小时 30 分」裁掉。
 * - 预约时间框的数字用 [Value]：它曾在 18sp、后降到 15sp 才能不折行，
 *   统一到 14sp 后仍有余量，**不要回升**。
 */
object QQ3Type {
    /** 40 — 页面顶部 Hero 读数 */
    val Hero = 40.sp
    /** 32 — 页面级大号读数 */
    val Display = 32.sp
    /** 28 — 卡内中号读数 */
    val Metric = 28.sp
    /** 20 — 页面大标题 */
    val PageTitle = 20.sp
    /** 18 — 顶栏标题 / 弹窗标题 / 中号数值 */
    val BarTitle = 18.sp
    /** 16 — 「+ / −」符号字形（非文字层级） */
    val Glyph = 16.sp
    /** 14 — 值 / 主文字 */
    val Value = 14.sp
    /** 12 — 标签 / 卡内标题 */
    val Label = 12.sp
    /** 11 — 元信息（副标题 / 单位 / 状态行） */
    val Meta = 11.sp
    /** 10 — 极小注脚 */
    val Micro = 10.sp
}

/**
 * Material 槽位映射到 [QQ3Type]。
 *
 * 为什么要把用不到的槽位也填上：本项目大量文字是直接写 `fontSize` 的，但
 * **Material 组件自带的文字**不受控——`AlertDialog` 的标题走 `headlineSmall`
 * （默认 24sp），`TextButton` 走 `labelLarge`（默认 14sp），输入框标签走
 * `bodySmall`。不覆盖它们，就会出现「卡内标题 12sp、弹窗标题 24sp」这种
 * 明显不属于同一套阶梯的地方。全部映射后，弹窗标题落到 [QQ3Type.BarTitle]。
 */
private val qq3Typography = Typography(
    displayLarge = TextStyle(fontSize = QQ3Type.Display, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
    displayMedium = TextStyle(fontSize = QQ3Type.Metric, fontWeight = FontWeight.Bold),
    displaySmall = TextStyle(fontSize = QQ3Type.Display, fontWeight = FontWeight.Bold),
    headlineLarge = TextStyle(fontSize = QQ3Type.PageTitle, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontSize = QQ3Type.PageTitle, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontSize = QQ3Type.BarTitle, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = QQ3Type.BarTitle, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = QQ3Type.Value, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = QQ3Type.Label, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = QQ3Type.Value, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = QQ3Type.Value, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = QQ3Type.Label, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = QQ3Type.Value, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = QQ3Type.Label, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = QQ3Type.Meta, fontWeight = FontWeight.Medium),
)

@Composable
fun QQ3Theme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = qq3ColorScheme,
        typography = qq3Typography,
        content = content,
    )
}
