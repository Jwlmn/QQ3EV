package io.github.qq3.shared.ui.nav

import io.github.qq3.shared.ui.components.IconKind

/**
 * 底部导航的三个 Tab。
 *
 * 「爱车」是概览与入口，「车辆」是完整控制与状态，「我的」是账号与设置。
 */
enum class Tab(
    val label: String,
    val icon: IconKind,
) {
    /** 纯展示：车图 + 四轮胎压 + 三指标 */
    HOME("爱车", IconKind.Car),

    /** 6 个控制动作 + 场景 + 充电预约入口 */
    CONTROL("控制", IconKind.Lock),

    /** 完整状态明细 */
    STATUS("状态", IconKind.Gauge),

    PROFILE("我的", IconKind.User),
}

/**
 * 二级页面。
 *
 * 用密封类而非字符串路由：类型安全，且新增页面时编译器会提示补全 when。
 */
sealed interface Route {
    data object Home : Route
    data object Control : Route
    data object Status : Route
    data object Profile : Route

    /** 充电预约（二级页，从控制页进入） */
    data object Charge : Route

    /** 行驶记录列表（二级页，从状态页进入） */
    data object Trip : Route

    /**
     * 单次行程轨迹（三级页，从行驶记录列表点击进入）。
     *
     * [id] 是服务端行程 id；用它定位要展示的那一段。
     * 返回时回到 [Trip] 列表页（见 NavState.back 的两级回退）。
     */
    data class TripTrack(val id: String) : Route

    /** 空调设置（二级页，从控制页进入） */
    data object Air : Route
}

/**
 * 导航状态。
 *
 * 设计取舍：不做完整路由栈（无需返回多级），
 * 只维护「当前 Tab」+「当前二级页」。
 * 进入二级页时记录来源 Tab，返回时回到该 Tab。
 */
data class NavState(
    val tab: Tab = Tab.HOME,
    val route: Route = Route.Home,
) {
    /** 是否处于二级页（需要显示返回按钮、隐藏底部导航） */
    val isSecondary: Boolean
        get() = route !in setOf(Route.Home, Route.Control, Route.Status, Route.Profile)

    /** 点击底部 Tab：切 Tab 并回到该 Tab 的根页面 */
    fun selectTab(target: Tab): NavState = NavState(
        tab = target,
        route = when (target) {
            Tab.HOME -> Route.Home
            Tab.CONTROL -> Route.Control
            Tab.STATUS -> Route.Status
            Tab.PROFILE -> Route.Profile
        },
    )

    /** 进入二级页 */
    fun push(target: Route): NavState = copy(route = target)

    /**
     * 返回。
     *
     * 只有「行程详情」有真正的上级页面（行驶记录列表），单独处理；
     * 其余二级页一律回当前 Tab 的根页面。
     */
    fun back(): NavState = copy(
        route = when (val r = route) {
            is Route.TripTrack -> Route.Trip
            else -> when (tab) {
                Tab.HOME -> Route.Home
                Tab.CONTROL -> Route.Control
                Tab.STATUS -> Route.Status
                Tab.PROFILE -> Route.Profile
            }
        },
    )
}
