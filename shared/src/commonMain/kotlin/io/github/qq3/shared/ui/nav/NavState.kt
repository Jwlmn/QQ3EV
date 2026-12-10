package io.github.qq3.shared.ui.nav

import io.github.qq3.shared.ui.components.IconKind

/**
 * 底部导航的 Tab。
 *
 * 「爱车」是概览与入口，「控制」是操作，「状态」是明细，「行程」是行驶记录，
 * 「我的」是账号与设置。
 */
enum class Tab(
    val label: String,
    val icon: IconKind,
) {
    /** 纯展示：车图 + 四轮胎压 + 三指标 + 当前位置 */
    HOME("爱车", IconKind.Car),

    /** 6 个控制动作 + 电量管理入口 */
    CONTROL("控制", IconKind.Lock),

    /** 完整状态明细 */
    STATUS("状态", IconKind.Gauge),

    /** 行驶记录：行程列表 + 单次轨迹（三级页） */
    TRIP("行程", IconKind.Location),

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

    /** 电量管理（二级页，从控制页进入）：电量信息 + 充电预约 */
    data object Battery : Route

    /** 行驶记录列表（Tab 根页面，见 [Tab.TRIP]） */
    data object Trip : Route

    /**
     * 单次行程轨迹（三级页，从行驶记录列表点击进入）。
     *
     * [id] 是服务端行程 id；用它定位要展示的那一段。
     * 返回时回到 [Trip] 列表页（见 NavState.back 的两级回退）。
     */
    data class TripTrack(val id: String) : Route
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
    /**
     * 是否处于二级页（需要拦截系统返回、回到上级页面）。
     *
     * ⚠️ 这个属性**只**管返回语义，不要用它决定底部导航显隐——见 [showsBottomNav]。
     */
    val isSecondary: Boolean
        get() = route !in TAB_ROOTS

    /**
     * 是否显示底部导航。
     *
     * 与 [isSecondary] 分开，是因为两者在「行程轨迹」页上诉求相反：
     * - 导航要显示（用户希望从轨迹页也能切 Tab）
     * - 返回仍要回列表（不能把三级页当根页，否则系统返回会退出应用）
     *
     * 若直接把它加进 [TAB_ROOTS]，`isSecondary` 会连带变 false，
     * 返回手势就失效了——这是拆成两个属性的唯一原因。
     */
    val showsBottomNav: Boolean
        get() = !isSecondary || route is Route.TripTrack

    /** 点击底部 Tab：切 Tab 并回到该 Tab 的根页面 */
    fun selectTab(target: Tab): NavState = NavState(
        tab = target,
        route = rootRouteOf(target),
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
        route = when (route) {
            is Route.TripTrack -> Route.Trip
            else -> rootRouteOf(tab)
        },
    )

    private companion object {
        /** 各 Tab 的根页面。判断「是否二级页」与「返回去哪」都以它为准。 */
        val TAB_ROOTS: Set<Route> = setOf(
            Route.Home, Route.Control, Route.Status, Route.Trip, Route.Profile,
        )

        fun rootRouteOf(tab: Tab): Route = when (tab) {
            Tab.HOME -> Route.Home
            Tab.CONTROL -> Route.Control
            Tab.STATUS -> Route.Status
            Tab.TRIP -> Route.Trip
            Tab.PROFILE -> Route.Profile
        }
    }
}
