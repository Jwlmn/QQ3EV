package io.github.qq3.shared.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 自绘 Q 萌线条图标。
 *
 * 设计原则：
 * - 全部用**圆头粗线**（StrokeCap.Round），呼应车身圆润造型
 * - 统一 24×24 画布、2.2 线宽，保证视觉重量一致
 * - 不用 emoji：emoji 在不同设备与字体下渲染差异大，且风格不可控
 *
 * 所有图标都通过 [QQ3Icon] 统一入口调用，方便后续换风格。
 */
enum class IconKind {
    Lock, Unlock, Window, Vent, WindowOpen,
    Snowflake, Wind, Hood, Trunk, Plug, Tyre, Thermometer,
    Fan,
    Fire, Refresh, ChevronDown, ChevronUp, Car, Location,
    ChevronRight, Back, User, Settings, Gauge, Info,
    Power, Horn, Navigate, Logout, Shield, Bolt, Clock,
}

@Composable
fun QQ3Icon(
    kind: IconKind,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val stroke = Stroke(width = this.size.minDimension * 0.092f, cap = StrokeCap.Round)
        when (kind) {
            IconKind.Lock -> drawLock(this, tint, stroke, open = false)
            IconKind.Unlock -> drawLock(this, tint, stroke, open = true)
            IconKind.Window -> drawWindow(this, tint, stroke)
            IconKind.Vent -> drawVent(this, tint, stroke)
            IconKind.WindowOpen -> drawWindowOpen(this, tint, stroke)
            IconKind.Snowflake -> drawSnowflake(this, tint, stroke)
            IconKind.Wind -> drawWind(this, tint, stroke)
            IconKind.Hood -> drawHood(this, tint, stroke)
            IconKind.Trunk -> drawTrunk(this, tint, stroke)
            IconKind.Plug -> drawPlug(this, tint, stroke)
            IconKind.Tyre -> drawTyre(this, tint, stroke)
            IconKind.Thermometer -> drawThermometer(this, tint, stroke)
            IconKind.Fan -> drawFan(this, tint, stroke)
            IconKind.Fire -> drawFire(this, tint, stroke)
            IconKind.Refresh -> drawRefresh(this, tint, stroke)
            IconKind.ChevronDown -> drawChevron(this, tint, stroke, up = false)
            IconKind.ChevronUp -> drawChevron(this, tint, stroke, up = true)
            IconKind.Car -> drawCar(this, tint, stroke)
            IconKind.Location -> drawLocation(this, tint, stroke)
            IconKind.ChevronRight -> drawChevronRight(this, tint, stroke)
            IconKind.Back -> drawBack(this, tint, stroke)
            IconKind.User -> drawUser(this, tint, stroke)
            IconKind.Settings -> drawSettings(this, tint, stroke)
            IconKind.Gauge -> drawGauge(this, tint, stroke)
            IconKind.Info -> drawInfo(this, tint, stroke)
            IconKind.Power -> drawPower(this, tint, stroke)
            IconKind.Horn -> drawHorn(this, tint, stroke)
            IconKind.Navigate -> drawNavigate(this, tint, stroke)
            IconKind.Logout -> drawLogout(this, tint, stroke)
            IconKind.Shield -> drawShield(this, tint, stroke)
            IconKind.Bolt -> drawBolt(this, tint, stroke)
            IconKind.Clock -> drawClock(this, tint, stroke)
        }
    }
}

private fun DrawScope.px(v: Float) = size.minDimension * v / 24f

private fun drawLock(d: DrawScope, c: Color, s: Stroke, open: Boolean) {
    with(d) {
        // 锁体
        drawRoundRect(
            color = c,
            topLeft = Offset(px(5f), px(11f)),
            size = Size(px(14f), px(10f)),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(px(3f)),
            style = s,
        )
        val path = if (open) {
            // 解锁：锁梁左侧立柱立起，右端翘起悬空，形成明显开口
            Path().apply {
                moveTo(px(8f), px(11f))
                lineTo(px(8f), px(7f))
                quadraticBezierTo(px(8f), px(3.2f), px(11.5f), px(3.2f))
                quadraticBezierTo(px(15f), px(3.2f), px(15f), px(6.4f))
            }
        } else {
            // 上锁：完整闭合的锁梁
            Path().apply {
                moveTo(px(8f), px(11f))
                lineTo(px(8f), px(7f))
                quadraticBezierTo(px(8f), px(3.2f), px(12f), px(3.2f))
                quadraticBezierTo(px(16f), px(3.2f), px(16f), px(7f))
                lineTo(px(16f), px(11f))
            }
        }
        drawPath(path, c, style = s)
        // 钥匙孔
        drawCircle(c, radius = px(1.1f), center = Offset(px(12f), px(16f)))
    }
}

/**
 * 关窗：方形车窗框 + 中竖梃。
 *
 * 三个车窗图标统一用**等边方形窗框**（14×14，圆角 2.5）：
 * 原来窗框是 16×14 / 16×13 / 16×11 的横向矩形，三个放在一排时
 * 宽高比各不相同，视觉上像三种不同的东西；统一成方形后同组感更强，
 * 也把「车窗」这个方形物体本身画准了。
 *
 * 三者靠**窗框下方的附加符号**区分，不靠窗框比例：
 * 关窗无附加符号（窗是完整的），留缝是三条短横，开窗是向下箭头。
 * 带符号的两个窗框上移到 y=1.5，给符号让出下方空间；关窗无符号，
 * 窗框在 y=5 垂直居中。三者窗框尺寸一致，只是位置不同。
 */
private fun drawWindow(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        drawRoundRect(
            color = c,
            topLeft = Offset(px(5f), px(5f)),
            size = Size(px(14f), px(14f)),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(px(2.5f)),
            style = s,
        )
        // 中竖梃：分左右两块玻璃，和「一扇窗」的日常印象一致
        drawLine(c, Offset(px(12f), px(5f)), Offset(px(12f), px(19f)), s.width, StrokeCap.Round)
    }
}

/** 留缝：方形车窗 + 下方三条短横表示缝隙 */
private fun drawVent(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        drawRoundRect(
            color = c,
            topLeft = Offset(px(5f), px(1.5f)),
            size = Size(px(14f), px(14f)),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(px(2.5f)),
            style = s,
        )
        // 三条短横表示缝隙：压在窗框下沿外侧，不侵入窗内
        for (i in 0..2) {
            val y = px(18f) + i * px(2f)
            drawLine(c, Offset(px(7f), y), Offset(px(17f), y), s.width * 0.8f, StrokeCap.Round)
        }
    }
}

/** 全开：方形车窗 + 向下箭头 */
private fun drawWindowOpen(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        drawRoundRect(
            color = c,
            topLeft = Offset(px(5f), px(1.5f)),
            size = Size(px(14f), px(14f)),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(px(2.5f)),
            style = s,
        )
        // 箭头指向窗外下方：表达「玻璃降下去」而不是「窗户被移动」
        val path = Path().apply {
            moveTo(px(12f), px(17.5f))
            lineTo(px(12f), px(22f))
            moveTo(px(9.5f), px(19.5f))
            lineTo(px(12f), px(22f))
            lineTo(px(14.5f), px(19.5f))
        }
        drawPath(path, c, style = s)
    }
}

private fun drawSnowflake(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        val cx = px(12f); val cy = px(12f); val r = px(9.5f)
        // 三根主轴
        for (i in 0..2) {
            val a = Math.PI.toFloat() * i / 3f
            val dx = kotlin.math.cos(a) * r
            val dy = kotlin.math.sin(a) * r
            drawLine(c, Offset(cx - dx, cy - dy), Offset(cx + dx, cy + dy), s.width, StrokeCap.Round)
        }
        // 六处分叉（每根轴两端各一处）
        for (i in 0..5) {
            val a = Math.PI.toFloat() * i / 3f
            val ex = cx + kotlin.math.cos(a) * r * 0.72f
            val ey = cy + kotlin.math.sin(a) * r * 0.72f
            for (sign in listOf(-1f, 1f)) {
                val a2 = a + sign * 0.62f
                drawLine(
                    c,
                    Offset(ex, ey),
                    Offset(ex + kotlin.math.cos(a2) * r * 0.42f, ey + kotlin.math.sin(a2) * r * 0.42f),
                    s.width * 0.78f, StrokeCap.Round,
                )
            }
        }
    }
}

/** 风：两条波浪线 */
private fun drawWind(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        fun wave(y: Float, startX: Float, endX: Float) {
            val p = Path().apply {
                moveTo(px(startX), px(y))
                quadraticBezierTo(px((startX + endX) / 2), px(y - 3f), px(endX), px(y))
            }
            drawPath(p, c, style = s)
        }
        wave(9f, 3f, 21f)
        wave(15f, 5f, 18f)
    }
}

/** 前备箱：引擎盖轮廓 */
private fun drawHood(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        val p = Path().apply {
            moveTo(px(3f), px(16f))
            quadraticBezierTo(px(7f), px(8f), px(13f), px(8f))
            lineTo(px(19f), px(8f))
            quadraticBezierTo(px(21f), px(8f), px(21f), px(11f))
            lineTo(px(21f), px(16f))
        }
        drawPath(p, c, style = s)
        drawLine(c, Offset(px(3f), px(16f)), Offset(px(21f), px(16f)), s.width, StrokeCap.Round)
    }
}

/** 后备箱：掀背尾门 + 箱体 */
private fun drawTrunk(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        // 箱体
        drawRoundRect(
            color = c,
            topLeft = Offset(px(5f), px(11f)),
            size = Size(px(14f), px(8f)),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(px(2f)),
            style = s,
        )
        // 掀起的尾门
        val lid = Path().apply {
            moveTo(px(5f), px(11f))
            lineTo(px(7f), px(5f))
            lineTo(px(17f), px(5f))
            lineTo(px(19f), px(11f))
        }
        drawPath(lid, c, style = s)
    }
}

/** 充电枪 */
private fun drawPlug(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        drawRoundRect(
            color = c,
            topLeft = Offset(px(8f), px(9f)),
            size = Size(px(8f), px(11f)),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(px(2f)),
            style = s,
        )
        // 两个插脚
        drawLine(c, Offset(px(10f), px(5f)), Offset(px(10f), px(9f)), s.width, StrokeCap.Round)
        drawLine(c, Offset(px(14f), px(5f)), Offset(px(14f), px(9f)), s.width, StrokeCap.Round)
    }
}

/** 轮胎：圆 + 内圆 */
private fun drawTyre(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        drawCircle(c, radius = px(9f), center = Offset(px(12f), px(12f)), style = s)
        drawCircle(c, radius = px(3.5f), center = Offset(px(12f), px(12f)), style = s)
    }
}

/** 温度计 */
private fun drawThermometer(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        drawRoundRect(
            color = c,
            topLeft = Offset(px(9.5f), px(3f)),
            size = Size(px(5f), px(12f)),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(px(2.5f)),
            style = s,
        )
        drawCircle(c, radius = px(3.2f), center = Offset(px(12f), px(18f)), style = s)
    }
}

/**
 * 风扇：三片带弧度的扇叶 + 中心轴点。
 *
 * 扇叶做成弯曲的镰刀形（而非直叶片），旋转时轮廓变化更明显；
 * 三片按 120° 均布，整体非中心对称，匀速转动时不会被看成静止。
 */
private fun drawFan(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        val cx = px(12f)
        val cy = px(12f)
        fun pt(angle: Float, r: Float) =
            Offset(cx + kotlin.math.cos(angle) * px(r), cy + kotlin.math.sin(angle) * px(r))
        for (i in 0..2) {
            val a = Math.PI.toFloat() * 2f * i / 3f
            val blade = Path().apply {
                // 叶根 → 叶尖：前缘向内收，形成弯钩
                moveTo(pt(a, 2.2f).x, pt(a, 2.2f).y)
                quadraticBezierTo(
                    pt(a + 0.6f, 4.5f).x, pt(a + 0.6f, 4.5f).y,
                    pt(a + 1.0f, 9.5f).x, pt(a + 1.0f, 9.5f).y,
                )
                // 叶尖 → 叶根：后缘向外鼓，撑出叶宽
                quadraticBezierTo(
                    pt(a + 1.9f, 6.0f).x, pt(a + 1.9f, 6.0f).y,
                    pt(a + 0.75f, 2.2f).x, pt(a + 0.75f, 2.2f).y,
                )
                close()
            }
            drawPath(blade, c, style = s)
        }
        drawCircle(c, radius = px(1.3f), center = Offset(cx, cy))
    }
}

/** 火苗：暖风相关图标。内焰用实心小三角，外焰用圆润曲线。 */
private fun drawFire(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        val outer = Path().apply {
            moveTo(px(12f), px(2.5f))
            // 右侧上冲
            cubicTo(px(14.5f), px(6.5f), px(18.5f), px(9f), px(18.5f), px(14f))
            cubicTo(px(18.5f), px(18.2f), px(15.6f), px(21.5f), px(12f), px(21.5f))
            cubicTo(px(8.4f), px(21.5f), px(5.5f), px(18.2f), px(5.5f), px(14f))
            cubicTo(px(5.5f), px(10.5f), px(8f), px(8.5f), px(9.5f), px(6f))
            // 左侧小回勾，制造火苗层次
            cubicTo(px(10f), px(8.5f), px(11f), px(9.5f), px(12f), px(10.5f))
            cubicTo(px(12f), px(7.5f), px(12f), px(4.5f), px(12f), px(2.5f))
        }
        drawPath(outer, c, style = s)
        // 内焰：实心水滴
        val inner = Path().apply {
            moveTo(px(12f), px(13f))
            cubicTo(px(13.4f), px(15f), px(14.2f), px(16f), px(14.2f), px(17.4f))
            cubicTo(px(14.2f), px(19.2f), px(13.2f), px(20.2f), px(12f), px(20.2f))
            cubicTo(px(10.8f), px(20.2f), px(9.8f), px(19.2f), px(9.8f), px(17.4f))
            cubicTo(px(9.8f), px(16f), px(10.6f), px(15f), px(12f), px(13f))
        }
        drawPath(inner, c.copy(alpha = 0.35f))
    }
}

/** 刷新：圆弧 + 箭头 */
private fun drawRefresh(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        drawArc(
            color = c,
            startAngle = -50f,
            sweepAngle = 280f,
            useCenter = false,
            topLeft = Offset(px(4f), px(4f)),
            size = Size(px(16f), px(16f)),
            style = s,
        )
        // 箭头
        val p = Path().apply {
            moveTo(px(18f), px(3.5f))
            lineTo(px(19.5f), px(8f))
            lineTo(px(15f), px(8.5f))
        }
        drawPath(p, c, style = s)
    }
}

private fun drawChevron(d: DrawScope, c: Color, s: Stroke, up: Boolean) {
    with(d) {
        val p = Path().apply {
            if (up) {
                moveTo(px(6f), px(15f))
                lineTo(px(12f), px(9f))
                lineTo(px(18f), px(15f))
            } else {
                moveTo(px(6f), px(9f))
                lineTo(px(12f), px(15f))
                lineTo(px(18f), px(9f))
            }
        }
        drawPath(p, c, style = s)
    }
}

/** 车：简化的侧影 */
private fun drawCar(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        val body = Path().apply {
            moveTo(px(3f), px(15f))
            lineTo(px(4.5f), px(11f))
            quadraticBezierTo(px(5.5f), px(8f), px(9f), px(8f))
            lineTo(px(15f), px(8f))
            quadraticBezierTo(px(18f), px(8f), px(19f), px(11f))
            lineTo(px(21f), px(15f))
        }
        drawPath(body, c, style = s)
        drawLine(c, Offset(px(3f), px(15f)), Offset(px(21f), px(15f)), s.width, StrokeCap.Round)
        drawCircle(c, radius = px(2f), center = Offset(px(8f), px(16.5f)), style = s)
        drawCircle(c, radius = px(2f), center = Offset(px(16f), px(16.5f)), style = s)
    }
}

/** 定位：水滴 + 圆点 */
private fun drawLocation(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        val p = Path().apply {
            moveTo(px(12f), px(21f))
            cubicTo(px(6f), px(14f), px(5f), px(11f), px(5f), px(9f))
            cubicTo(px(5f), px(5f), px(8f), px(3f), px(12f), px(3f))
            cubicTo(px(16f), px(3f), px(19f), px(5f), px(19f), px(9f))
            cubicTo(px(19f), px(11f), px(18f), px(14f), px(12f), px(21f))
        }
        drawPath(p, c, style = s)
        drawCircle(c, radius = px(2.2f), center = Offset(px(12f), px(9f)), style = s)
    }
}

private fun drawChevronRight(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        val p = Path().apply {
            moveTo(px(9f), px(6f))
            lineTo(px(15f), px(12f))
            lineTo(px(9f), px(18f))
        }
        drawPath(p, c, style = s)
    }
}

private fun drawBack(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        val p = Path().apply {
            moveTo(px(15f), px(5f))
            lineTo(px(8f), px(12f))
            lineTo(px(15f), px(19f))
        }
        drawPath(p, c, style = s)
    }
}

/** 用户头像轮廓 */
private fun drawUser(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        drawCircle(c, radius = px(4f), center = Offset(px(12f), px(8f)), style = s)
        val p = Path().apply {
            moveTo(px(4.5f), px(20f))
            quadraticBezierTo(px(4.5f), px(14f), px(12f), px(14f))
            quadraticBezierTo(px(19.5f), px(14f), px(19.5f), px(20f))
        }
        drawPath(p, c, style = s)
    }
}

/**
 * 退出登录：左侧门框 + 向右箭头。
 *
 * 门框右侧不封口，箭头从门内穿出指向右侧，是「离开 / 退出」最通用的语义。
 */
private fun drawLogout(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        val door = Path().apply {
            moveTo(px(10f), px(4f))
            lineTo(px(5f), px(4f))
            lineTo(px(5f), px(20f))
            lineTo(px(10f), px(20f))
        }
        drawPath(door, c, style = Stroke(width = s.width, cap = s.cap, join = StrokeJoin.Round))
        drawLine(c, Offset(px(10f), px(12f)), Offset(px(20f), px(12f)), s.width, StrokeCap.Round)
        val arrow = Path().apply {
            moveTo(px(16f), px(8f))
            lineTo(px(20f), px(12f))
            lineTo(px(16f), px(16f))
        }
        drawPath(arrow, c, style = Stroke(width = s.width, cap = s.cap, join = StrokeJoin.Round))
    }
}

/** 齿轮：外圈 + 六个齿 */
private fun drawSettings(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        drawCircle(c, radius = px(5f), center = Offset(px(12f), px(12f)), style = s)
        drawCircle(c, radius = px(1.6f), center = Offset(px(12f), px(12f)), style = s)
        for (i in 0..5) {
            val a = Math.PI.toFloat() * i / 3f
            val x1 = px(12f) + kotlin.math.cos(a) * px(5f)
            val y1 = px(12f) + kotlin.math.sin(a) * px(5f)
            val x2 = px(12f) + kotlin.math.cos(a) * px(9f)
            val y2 = px(12f) + kotlin.math.sin(a) * px(9f)
            drawLine(c, Offset(x1, y1), Offset(x2, y2), s.width * 1.15f, StrokeCap.Round)
        }
    }
}

/** 仪表盘：半圆 + 指针，用于车况指标入口 */
private fun drawGauge(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        drawArc(
            color = c,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(px(3f), px(6f)),
            size = Size(px(18f), px(18f)),
            style = s,
        )
        drawLine(c, Offset(px(12f), px(15f)), Offset(px(16f), px(9.5f)), s.width, StrokeCap.Round)
        drawCircle(c, radius = px(1.3f), center = Offset(px(12f), px(15f)))
    }
}

/** 信息：圆 + i */
private fun drawInfo(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        drawCircle(c, radius = px(9f), center = Offset(px(12f), px(12f)), style = s)
        drawCircle(c, radius = px(0.9f), center = Offset(px(12f), px(7.5f)))
        drawLine(c, Offset(px(12f), px(11f)), Offset(px(12f), px(16.5f)), s.width, StrokeCap.Round)
    }
}

/**
 * 电源：开口朝上的圆环 + 竖杠。
 *
 * ⚠️ Compose 的 drawArc 角度约定：0° = 3 点钟方向，**顺时针**为正。
 * 所以 90°=正下、180°=正左、270°=正上。
 *
 * 缺口必须落在**正上方**（270°），竖杠才能嵌进去：
 * 弧线从 310° 顺时针扫 280° 到 230°，缺口即 230°→310°，
 * 中心正好是 270°（正上），左右各留 40°。
 *
 * 曾经写成 startAngle=230 / sweep=280，缺口落在左侧（中心 180°），
 * 竖杠却画在正上方，视觉上是一段开口朝左的 C 被一条竖线横穿——
 * 不像电源符号，像半个箭头。
 */
private fun drawPower(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        drawArc(
            color = c,
            startAngle = 310f,
            sweepAngle = 280f,
            useCenter = false,
            topLeft = Offset(px(3f), px(4.5f)),
            size = Size(px(18f), px(18f)),
            style = s,
        )
        // 竖杠：从圆环缺口上方一直落到圆心（圆心 y=13.5），
        // 长度约占整幅高度的 44%，与常见电源图标比例一致。
        drawLine(c, Offset(px(12f), px(2.5f)), Offset(px(12f), px(13f)), s.width, StrokeCap.Round)
    }
}

/**
 * 喇叭（寻车 / 鸣笛）：左侧音箱 + 向右张开的喇叭口，右侧两道声波弧。
 *
 * 用一笔折线画出喇叭轮廓而不是拆成矩形加梯形：圆头粗线在拐角处自然衔接，
 * 不会出现两个图形拼接时的接缝或粗细突变。
 */
private fun drawHorn(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        // 喇叭轮廓：小音箱（左）→ 上沿外扩到喇叭口 → 口部竖线 → 下沿收回音箱
        val body = Path().apply {
            moveTo(px(4f), px(9.5f))
            lineTo(px(7.5f), px(9.5f))
            lineTo(px(13f), px(5.5f))
            lineTo(px(13f), px(18.5f))
            lineTo(px(7.5f), px(14.5f))
            lineTo(px(4f), px(14.5f))
            close()
        }
        drawPath(body, c, style = s)

        // 声波：两道同心弧，靠外的一道更短、更淡不到需要换色的程度，用长度区分层次
        drawArc(
            color = c,
            startAngle = -50f,
            sweepAngle = 100f,
            useCenter = false,
            topLeft = Offset(px(11.5f), px(6f)),
            size = Size(px(10f), px(12f)),
            style = s,
        )
        drawArc(
            color = c,
            startAngle = -42f,
            sweepAngle = 84f,
            useCenter = false,
            topLeft = Offset(px(13.5f), px(3f)),
            size = Size(px(15f), px(18f)),
            style = s,
        )
    }
}

/**
 * 导航：指向右上方的箭头（纸飞机 / 导航指针）。
 *
 * 与其它图标同一套圆头粗线，但拐角用 [StrokeJoin.Round]：箭头的三个尖角
 * 如果按默认尖角拼接，粗线会在顶点处挤出小毛刺；圆角更贴合本项目的圆润风格。
 */
private fun drawNavigate(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        val p = Path().apply {
            moveTo(px(3f), px(11f))
            lineTo(px(21f), px(3f))
            lineTo(px(13f), px(21f))
            lineTo(px(11f), px(13f))
            close()
        }
        drawPath(p, c, style = Stroke(width = s.width, cap = s.cap, join = StrokeJoin.Round))
    }
}

/** 盾牌：车身状态等状态展示使用。 */
private fun drawShield(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        val p = Path().apply {
            moveTo(px(12f), px(2.5f))
            lineTo(px(20f), px(6f))
            lineTo(px(20f), px(12f))
            cubicTo(px(20f), px(17f), px(16.5f), px(20f), px(12f), px(21.5f))
            cubicTo(px(7.5f), px(20f), px(4f), px(17f), px(4f), px(12f))
            lineTo(px(4f), px(6f))
            close()
        }
        drawPath(p, c, style = Stroke(width = s.width, cap = s.cap, join = StrokeJoin.Round))
        // 盾内对勾
        val check = Path().apply {
            moveTo(px(8.5f), px(12f))
            lineTo(px(11f), px(14.5f))
            lineTo(px(15.5f), px(9.5f))
        }
        drawPath(check, c, style = Stroke(width = s.width, cap = s.cap, join = StrokeJoin.Round))
    }
}

/** 闪电：电量/充电相关入口使用。 */
private fun drawBolt(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        val p = Path().apply {
            moveTo(px(13.5f), px(2f))
            lineTo(px(5.5f), px(13.5f))
            lineTo(px(11f), px(13.5f))
            lineTo(px(10f), px(22f))
            lineTo(px(18.5f), px(10f))
            lineTo(px(13f), px(10f))
            close()
        }
        drawPath(p, c, style = Stroke(width = s.width, cap = s.cap, join = StrokeJoin.Round))
    }
}

/** 时钟：近期指令使用。 */
private fun drawClock(d: DrawScope, c: Color, s: Stroke) {
    with(d) {
        drawCircle(c, radius = px(9f), center = Offset(px(12f), px(12f)), style = s)
        drawLine(c, Offset(px(12f), px(7f)), Offset(px(12f), px(12f)), s.width, StrokeCap.Round)
        drawLine(c, Offset(px(12f), px(12f)), Offset(px(15.5f), px(14f)), s.width, StrokeCap.Round)
    }
}
